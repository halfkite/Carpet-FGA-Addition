package carpet.fga;

import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.ShulkerBoxBlock;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntUnaryOperator;
import java.util.function.ToIntFunction;

import carpet.fga.QuickCraftCrossBoxSortPayloads.Contribution;
import carpet.fga.QuickCraftCrossBoxSortPayloads.Request;
import carpet.fga.QuickCraftCrossBoxSortPayloads.Result;
import carpet.fga.QuickCraftCrossBoxSortPayloads.Target;

import static carpet.fga.QuickCraftCrossBoxSortPayloads.BOX_SIZE;

final class QuickCraftCrossBoxSort {
    private QuickCraftCrossBoxSort() {
    }

    static Result apply(List<ItemStack> inventory, Request request) {
        return apply(inventory, request.targets(), FGASettings::effectiveInventoryStackLimit);
    }

    static Result apply(List<ItemStack> inventory, List<Target> targets, ToIntFunction<ItemStack> stackLimit) {
        return apply(inventory, targets, stackLimit, slot -> 0);
    }

    static Result apply(
            List<ItemStack> inventory, List<Target> targets, ToIntFunction<ItemStack> stackLimit,
            IntUnaryOperator lockedCells
    ) {
        int size = inventory.size();
        if (targets.isEmpty()) {
            int repaired = normalizeEmptyBoxes(inventory, lockedCells);
            if (repaired > 0) {
                mergeEmptyBoxes(inventory, stackLimit, lockedCells);
            }
            return new Result(Result.OK, 0, 0, repaired);
        }

        ItemStack[] sources = new ItemStack[size * BOX_SIZE];
        int[] remaining = new int[sources.length];
        boolean[] sortable = new boolean[size];
        readSources(inventory, sources, remaining, sortable, lockedCells);

        boolean[] targeted = new boolean[size];
        int[] splits = new int[size];
        List<ItemContainerContents> layouts = new ArrayList<>(targets.size());
        int emptied = 0;
        int filled = 0;
        int moves = 0;
        for (Target target : targets) {
            int slot = target.slot();
            int splitFrom = target.splitFrom();
            if (slot < 0 || slot >= size || targeted[slot] || splitFrom < -1 || splitFrom >= size) {
                return Result.status(Result.INVALID);
            }
            targeted[slot] = true;
            ItemStack current = inventory.get(slot);
            if (splitFrom < 0) {
                if (!sortable[slot] && (current.getCount() != 1 || !isEmptyBox(current))) {
                    return Result.status(Result.MISMATCH);
                }
            } else {
                ItemStack spare = inventory.get(splitFrom);
                if (lockedCells.applyAsInt(splitFrom) != 0 || !current.isEmpty() || !isEmptyBox(spare) || spare.getCount() <= 1
                        || ++splits[splitFrom] > spare.getCount()) {
                    return Result.status(Result.MISMATCH);
                }
            }

            List<ItemStack> layout = new ArrayList<>(BOX_SIZE);
            boolean empty = true;
            int mask = lockedCells.applyAsInt(slot);
            var original = mask == 0 ? List.<ItemStack>of() : readCells(current);
            for (int index = 0; index < BOX_SIZE; index++) {
                List<Contribution> cell = target.cells().get(index);
                if ((mask & (1 << index)) != 0) {
                    if (!cell.isEmpty()) {
                        return Result.status(Result.INVALID);
                    }
                    ItemStack stack = original.get(index);
                    layout.add(stack);
                    empty &= stack.isEmpty();
                    continue;
                }
                ItemStack template = ItemStack.EMPTY;
                int count = 0;
                for (Contribution part : cell) {
                    int source = part.source();
                    if (source < 0 || source >= sources.length || part.count() <= 0) {
                        return Result.status(Result.INVALID);
                    }
                    if (part.count() > remaining[source]) {
                        return Result.status(Result.MISMATCH);
                    }
                    ItemStack sourceStack = sources[source];
                    if (template.isEmpty()) {
                        template = sourceStack;
                    } else if (!ItemStack.isSameItemSameComponents(template, sourceStack)) {
                        return Result.status(Result.INVALID);
                    }
                    if (part.count() > template.getMaxStackSize() - count) {
                        return Result.status(Result.INVALID);
                    }
                    remaining[source] -= part.count();
                    count += part.count();
                    if (source / BOX_SIZE != slot) {
                        moves++;
                    }
                }
                if (count > 0) {
                    empty = false;
                    layout.add(template.copyWithCount(count));
                } else {
                    layout.add(ItemStack.EMPTY);
                }
            }
            if (!empty) {
                filled++;
            } else if (splitFrom < 0) {
                emptied++;
            }
            layouts.add(empty ? ItemContainerContents.EMPTY : ItemContainerContents.fromItems(layout));
        }

        // v1 只携带槽号和数量。每个扫描到的盒子及每份物品都必须在服务端对账。
        for (int slot = 0; slot < inventory.size(); slot++) {
            if (sortable[slot] && !targeted[slot]) {
                return Result.status(Result.MISMATCH);
            }
        }
        for (int count : remaining) {
            if (count != 0) {
                return Result.status(Result.MISMATCH);
            }
        }
        if (filled == 0) {
            return Result.status(Result.MISMATCH);
        }

        for (int index = 0; index < layouts.size(); index++) {
            Target target = targets.get(index);
            ItemStack box = inventory.get(target.slot());
            if (target.splitFrom() >= 0) {
                ItemStack spare = inventory.get(target.splitFrom());
                box = spare.copyWithCount(1);
                spare.shrink(1);
                inventory.set(target.slot(), box);
            }
            box.set(DataComponents.CONTAINER, layouts.get(index));
        }
        normalizeEmptyBoxes(inventory, lockedCells);
        mergeEmptyBoxes(inventory, stackLimit, lockedCells);
        return new Result(Result.OK, emptied, filled, moves);
    }

    private static void readSources(
            List<ItemStack> inventory, ItemStack[] sources, int[] remaining, boolean[] sortable,
            IntUnaryOperator lockedCells
    ) {
        for (int slot = 0; slot < inventory.size(); slot++) {
            ItemStack box = inventory.get(slot);
            if (box.getCount() != 1 || !isOrdinaryBox(box)) {
                continue;
            }
            ItemContainerContents contents = box.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
            if (!contents.nonEmptyItems().iterator().hasNext()
                    || hasOverflow(contents)) {
                continue;
            }
            List<ItemStack> cells = readCells(box);
            if (isFullSingleItemBox(cells)) {
                continue;
            }
            sortable[slot] = true;
            int mask = lockedCells.applyAsInt(slot);
            for (int cell = 0; cell < BOX_SIZE; cell++) {
                ItemStack stack = cells.get(cell);
                if (!stack.isEmpty() && (mask & (1 << cell)) == 0) {
                    int source = slot * BOX_SIZE + cell;
                    sources[source] = stack;
                    remaining[source] = stack.getCount();
                }
            }
        }
    }

    private static List<ItemStack> readCells(ItemStack box) {
        var cells = NonNullList.withSize(BOX_SIZE, ItemStack.EMPTY);
        box.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(cells);
        return cells;
    }

    private static boolean hasOverflow(ItemContainerContents contents) {
        //#if MC >= 26.3
        //$$ return contents.itemCopies().skip(BOX_SIZE).anyMatch(stack -> !stack.isEmpty());
        //#elseif MC >= 26.1.2
        //$$ return contents.allItemsCopyStream().skip(BOX_SIZE).anyMatch(stack -> !stack.isEmpty());
        //#else
        return contents.stream().skip(BOX_SIZE).anyMatch(stack -> !stack.isEmpty());
        //#endif
    }

    private static boolean isFullSingleItemBox(List<ItemStack> cells) {
        ItemStack first = cells.getFirst();
        for (ItemStack stack : cells) {
            if (stack.isEmpty() || stack.getCount() != stack.getMaxStackSize()
                    || !ItemStack.isSameItemSameComponents(first, stack)) {
                return false;
            }
        }
        return true;
    }

    private static boolean isOrdinaryBox(ItemStack box) {
        if (box.isEmpty() || !(box.getItem() instanceof BlockItem item) || !(item.getBlock() instanceof ShulkerBoxBlock)
                || box.has(DataComponents.CUSTOM_NAME) || box.has(DataComponents.CONTAINER_LOOT)
                || box.has(DataComponents.BLOCK_ENTITY_DATA)) {
            return false;
        }
        Component name = box.get(DataComponents.ITEM_NAME);
        return name == null || name.equals(Component.translatable(item.getDescriptionId()));
    }

    private static boolean isEmptyBox(ItemStack box) {
        return isOrdinaryBox(box)
                && !box.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyItems().iterator().hasNext();
    }

    private static int normalizeEmptyBoxes(List<ItemStack> inventory, IntUnaryOperator lockedCells) {
        int repaired = 0;
        for (int slot = 0; slot < inventory.size(); slot++) {
            ItemStack box = inventory.get(slot);
            if (lockedCells.applyAsInt(slot) == 0 && isEmptyBox(box)
                    && !ItemContainerContents.EMPTY.equals(box.get(DataComponents.CONTAINER))) {
                box.set(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
                repaired++;
            }
        }
        return repaired;
    }

    private static void mergeEmptyBoxes(
            List<ItemStack> inventory, ToIntFunction<ItemStack> stackLimit, IntUnaryOperator lockedCells
    ) {
        for (int slot = 0; slot < inventory.size(); slot++) {
            ItemStack box = inventory.get(slot);
            if (lockedCells.applyAsInt(slot) != 0 || !isEmptyBox(box)) {
                continue;
            }
            int limit = stackLimit.applyAsInt(box);
            for (int source = slot + 1; source < inventory.size() && box.getCount() < limit; source++) {
                ItemStack spare = inventory.get(source);
                if (lockedCells.applyAsInt(source) == 0 && isEmptyBox(spare)
                        && ItemStack.isSameItemSameComponents(box, spare)) {
                    int count = Math.min(limit - box.getCount(), spare.getCount());
                    box.grow(count);
                    spare.shrink(count);
                }
            }
        }
    }
}

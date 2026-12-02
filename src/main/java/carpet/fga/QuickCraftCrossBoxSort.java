//#if MC == 26.2
//$$ package carpet.fga;
//$$
//$$ import net.minecraft.core.NonNullList;
//$$ import net.minecraft.core.component.DataComponents;
//$$ import net.minecraft.network.chat.Component;
//$$ import net.minecraft.world.item.BlockItem;
//$$ import net.minecraft.world.item.ItemStack;
//$$ import net.minecraft.world.item.component.ItemContainerContents;
//$$ import net.minecraft.world.level.block.ShulkerBoxBlock;
//$$
//$$ import java.util.ArrayList;
//$$ import java.util.List;
//$$
//$$ import carpet.fga.QuickCraftCrossBoxSortPayloads.Contribution;
//$$ import carpet.fga.QuickCraftCrossBoxSortPayloads.Request;
//$$ import carpet.fga.QuickCraftCrossBoxSortPayloads.Result;
//$$ import carpet.fga.QuickCraftCrossBoxSortPayloads.Target;
//$$
//$$ import static carpet.fga.QuickCraftCrossBoxSortPayloads.BOX_SIZE;
//$$ import static carpet.fga.QuickCraftCrossBoxSortPayloads.INVENTORY_SIZE;
//$$
//$$ final class QuickCraftCrossBoxSort {
//$$     private QuickCraftCrossBoxSort() {
//$$     }
//$$
//$$     static Result apply(List<ItemStack> inventory, Request request) {
//$$         if (request.targets().isEmpty()) {
//$$             int repaired = normalizeEmptyBoxes(inventory);
//$$             if (repaired > 0) {
//$$                 mergeEmptyBoxes(inventory);
//$$             }
//$$             return new Result(Result.OK, 0, 0, repaired);
//$$         }
//$$
//$$         ItemStack[] sources = new ItemStack[INVENTORY_SIZE * BOX_SIZE];
//$$         int[] remaining = new int[sources.length];
//$$         boolean[] sortable = new boolean[INVENTORY_SIZE];
//$$         readSources(inventory, sources, remaining, sortable);
//$$
//$$         boolean[] targeted = new boolean[INVENTORY_SIZE];
//$$         int[] splits = new int[INVENTORY_SIZE];
//$$         List<ItemContainerContents> layouts = new ArrayList<>(request.targets().size());
//$$         int emptied = 0;
//$$         int filled = 0;
//$$         int moves = 0;
//$$         for (Target target : request.targets()) {
//$$             int slot = target.slot();
//$$             int splitFrom = target.splitFrom();
//$$             if (slot < 0 || slot >= INVENTORY_SIZE || targeted[slot] || splitFrom < -1 || splitFrom >= INVENTORY_SIZE) {
//$$                 return Result.status(Result.INVALID);
//$$             }
//$$             targeted[slot] = true;
//$$             ItemStack current = inventory.get(slot);
//$$             if (splitFrom < 0) {
//$$                 if (!sortable[slot] && (current.getCount() != 1 || !isEmptyBox(current))) {
//$$                     return Result.status(Result.MISMATCH);
//$$                 }
//$$             } else {
//$$                 ItemStack spare = inventory.get(splitFrom);
//$$                 if (!current.isEmpty() || !isEmptyBox(spare) || spare.getCount() <= 1
//$$                         || ++splits[splitFrom] > spare.getCount()) {
//$$                     return Result.status(Result.MISMATCH);
//$$                 }
//$$             }
//$$
//$$             List<ItemStack> layout = new ArrayList<>(BOX_SIZE);
//$$             boolean empty = true;
//$$             for (List<Contribution> cell : target.cells()) {
//$$                 ItemStack template = ItemStack.EMPTY;
//$$                 int count = 0;
//$$                 for (Contribution part : cell) {
//$$                     int source = part.source();
//$$                     if (source < 0 || source >= sources.length || part.count() <= 0) {
//$$                         return Result.status(Result.INVALID);
//$$                     }
//$$                     if (part.count() > remaining[source]) {
//$$                         return Result.status(Result.MISMATCH);
//$$                     }
//$$                     ItemStack sourceStack = sources[source];
//$$                     if (template.isEmpty()) {
//$$                         template = sourceStack;
//$$                     } else if (!ItemStack.isSameItemSameComponents(template, sourceStack)) {
//$$                         return Result.status(Result.INVALID);
//$$                     }
//$$                     if (part.count() > template.getMaxStackSize() - count) {
//$$                         return Result.status(Result.INVALID);
//$$                     }
//$$                     remaining[source] -= part.count();
//$$                     count += part.count();
//$$                     if (source / BOX_SIZE != slot) {
//$$                         moves++;
//$$                     }
//$$                 }
//$$                 if (count > 0) {
//$$                     empty = false;
//$$                     layout.add(template.copyWithCount(count));
//$$                 } else {
//$$                     layout.add(ItemStack.EMPTY);
//$$                 }
//$$             }
//$$             if (!empty) {
//$$                 filled++;
//$$             } else if (splitFrom < 0) {
//$$                 emptied++;
//$$             }
//$$             layouts.add(empty ? ItemContainerContents.EMPTY : ItemContainerContents.fromItems(layout));
//$$         }
//$$
//$$         // v1 只携带槽号和数量。每个扫描到的盒子及每份物品都必须在服务端对账。
//$$         for (int slot = 0; slot < INVENTORY_SIZE; slot++) {
//$$             if (sortable[slot] && !targeted[slot]) {
//$$                 return Result.status(Result.MISMATCH);
//$$             }
//$$         }
//$$         for (int count : remaining) {
//$$             if (count != 0) {
//$$                 return Result.status(Result.MISMATCH);
//$$             }
//$$         }
//$$         if (filled == 0) {
//$$             return Result.status(Result.MISMATCH);
//$$         }
//$$
//$$         for (int index = 0; index < layouts.size(); index++) {
//$$             Target target = request.targets().get(index);
//$$             ItemStack box = inventory.get(target.slot());
//$$             if (target.splitFrom() >= 0) {
//$$                 ItemStack spare = inventory.get(target.splitFrom());
//$$                 box = spare.copyWithCount(1);
//$$                 spare.shrink(1);
//$$                 inventory.set(target.slot(), box);
//$$             }
//$$             box.set(DataComponents.CONTAINER, layouts.get(index));
//$$         }
//$$         normalizeEmptyBoxes(inventory);
//$$         mergeEmptyBoxes(inventory);
//$$         return new Result(Result.OK, emptied, filled, moves);
//$$     }
//$$
//$$     private static void readSources(List<ItemStack> inventory, ItemStack[] sources, int[] remaining, boolean[] sortable) {
//$$         for (int slot = 0; slot < INVENTORY_SIZE; slot++) {
//$$             ItemStack box = inventory.get(slot);
//$$             if (box.getCount() != 1 || !isOrdinaryBox(box)) {
//$$                 continue;
//$$             }
//$$             ItemContainerContents contents = box.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
//$$             if (!contents.nonEmptyItems().iterator().hasNext()
//$$                     || contents.allItemsCopyStream().skip(BOX_SIZE).anyMatch(stack -> !stack.isEmpty())) {
//$$                 continue;
//$$             }
//$$             NonNullList<ItemStack> cells = NonNullList.withSize(BOX_SIZE, ItemStack.EMPTY);
//$$             contents.copyInto(cells);
//$$             if (isFullSingleItemBox(cells)) {
//$$                 continue;
//$$             }
//$$             sortable[slot] = true;
//$$             for (int cell = 0; cell < BOX_SIZE; cell++) {
//$$                 ItemStack stack = cells.get(cell);
//$$                 if (!stack.isEmpty()) {
//$$                     int source = slot * BOX_SIZE + cell;
//$$                     sources[source] = stack;
//$$                     remaining[source] = stack.getCount();
//$$                 }
//$$             }
//$$         }
//$$     }
//$$
//$$     private static boolean isFullSingleItemBox(List<ItemStack> cells) {
//$$         ItemStack first = cells.getFirst();
//$$         for (ItemStack stack : cells) {
//$$             if (stack.isEmpty() || stack.getCount() != stack.getMaxStackSize()
//$$                     || !ItemStack.isSameItemSameComponents(first, stack)) {
//$$                 return false;
//$$             }
//$$         }
//$$         return true;
//$$     }
//$$
//$$     private static boolean isOrdinaryBox(ItemStack box) {
//$$         if (box.isEmpty() || !(box.getItem() instanceof BlockItem item) || !(item.getBlock() instanceof ShulkerBoxBlock)
//$$                 || box.has(DataComponents.CUSTOM_NAME) || box.has(DataComponents.CONTAINER_LOOT)
//$$                 || box.has(DataComponents.BLOCK_ENTITY_DATA)) {
//$$             return false;
//$$         }
//$$         Component name = box.get(DataComponents.ITEM_NAME);
//$$         return name == null || name.equals(Component.translatable(item.getDescriptionId()));
//$$     }
//$$
//$$     private static boolean isEmptyBox(ItemStack box) {
//$$         return isOrdinaryBox(box)
//$$                 && !box.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyItems().iterator().hasNext();
//$$     }
//$$
//$$     private static int normalizeEmptyBoxes(List<ItemStack> inventory) {
//$$         int repaired = 0;
//$$         for (ItemStack box : inventory) {
//$$             if (isEmptyBox(box) && !ItemContainerContents.EMPTY.equals(box.get(DataComponents.CONTAINER))) {
//$$                 box.set(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
//$$                 repaired++;
//$$             }
//$$         }
//$$         return repaired;
//$$     }
//$$
//$$     private static void mergeEmptyBoxes(List<ItemStack> inventory) {
//$$         for (int slot = 0; slot < INVENTORY_SIZE; slot++) {
//$$             ItemStack box = inventory.get(slot);
//$$             if (!isEmptyBox(box)) {
//$$                 continue;
//$$             }
//$$             int limit = FGASettings.effectiveInventoryStackLimit(box);
//$$             for (int source = slot + 1; source < INVENTORY_SIZE && box.getCount() < limit; source++) {
//$$                 ItemStack spare = inventory.get(source);
//$$                 if (isEmptyBox(spare) && ItemStack.isSameItemSameComponents(box, spare)) {
//$$                     int count = Math.min(limit - box.getCount(), spare.getCount());
//$$                     box.grow(count);
//$$                     spare.shrink(count);
//$$                 }
//$$             }
//$$         }
//$$     }
//$$ }
//#endif

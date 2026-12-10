//#if MC == 26.3 || MC == 26.4
//$$ package carpet.fga.drop;
//$$
//$$ import java.util.function.Predicate;
//$$ import net.minecraft.core.component.DataComponents;
//$$ import net.minecraft.world.entity.player.Inventory;
//$$ import net.minecraft.world.item.BlockItem;
//$$ import net.minecraft.world.item.ItemStack;
//$$ import net.minecraft.world.item.ItemStackTemplate;
//$$ import net.minecraft.world.item.component.ItemContainerContents;
//$$ import net.minecraft.world.level.block.ShulkerBoxBlock;
//$$ import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
//$$
//$$ public record DropFilter(Predicate<ItemStack> predicate, BoxState boxState) {
//$$     public enum BoxState { ANY, EMPTY, FILLED, FULL }
//$$
//$$     public int findSlot(Inventory inventory) {
//$$         int selected = inventory.getSelectedSlot();
//$$         if (matches(inventory.getItem(selected))) return selected;
//$$         for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
//$$             if (slot != selected && matches(inventory.getItem(slot))) return slot;
//$$         }
//$$         return matches(inventory.getItem(Inventory.SLOT_OFFHAND)) ? Inventory.SLOT_OFFHAND : -1;
//$$     }
//$$
//$$     public boolean matches(ItemStack stack) {
//$$         if (stack.isEmpty() || !predicate.test(stack)) return false;
//$$         if (boxState == BoxState.ANY) return true;
//$$         if (!(stack.getItem() instanceof BlockItem item && item.getBlock() instanceof ShulkerBoxBlock)
//$$                 || stack.has(DataComponents.CONTAINER_LOOT)) {
//$$             return false;
//$$         }
//$$         ItemContainerContents contents = stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
//$$         var items = contents.nonEmptyItems();
//$$         return switch (boxState) {
//$$             case ANY -> true;
//$$             case EMPTY -> !items.iterator().hasNext();
//$$             case FILLED -> items.iterator().hasNext();
//$$             case FULL -> isFull(items);
//$$         };
//$$     }
//$$
//$$     private static boolean isFull(Iterable<ItemStackTemplate> items) {
//$$         int occupied = 0;
//$$         for (ItemStackTemplate item : items) {
//$$             if (item.count() < item.getMaxStackSize()) return false;
//$$             occupied++;
//$$         }
//$$         return occupied == ShulkerBoxBlockEntity.CONTAINER_SIZE;
//$$     }
//$$ }
//#endif

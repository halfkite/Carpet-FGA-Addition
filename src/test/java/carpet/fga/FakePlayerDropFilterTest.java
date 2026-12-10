//#if MC == 26.3 || MC == 26.4
//$$ package carpet.fga;
//$$
//$$ import carpet.fga.drop.DropFilter;
//$$ import carpet.fga.drop.DropFilter.BoxState;
//$$ import net.minecraft.SharedConstants;
//$$ import net.minecraft.core.NonNullList;
//$$ import net.minecraft.core.component.DataComponents;
//$$ import net.minecraft.core.registries.Registries;
//$$ import net.minecraft.resources.Identifier;
//$$ import net.minecraft.resources.ResourceKey;
//$$ import net.minecraft.server.Bootstrap;
//$$ import net.minecraft.world.item.ItemStack;
//$$ import net.minecraft.world.item.Items;
//$$ import net.minecraft.world.item.component.ItemContainerContents;
//$$ import net.minecraft.world.item.component.SeededContainerLoot;
//$$ import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
//$$ import org.junit.jupiter.api.BeforeAll;
//$$ import org.junit.jupiter.api.Test;
//$$
//$$ import static org.junit.jupiter.api.Assertions.assertFalse;
//$$ import static org.junit.jupiter.api.Assertions.assertTrue;
//$$
//$$ final class FakePlayerDropFilterTest {
//$$     @BeforeAll
//$$     static void bootstrap() {
//$$         SharedConstants.tryDetectVersion();
//$$         Bootstrap.bootStrap();
//$$         var registries = net.minecraft.data.registries.VanillaRegistries.createWorldLookup();
//$$         net.minecraft.core.registries.BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(registries)
//$$                 .forEach(initializer -> initializer.apply());
//$$     }
//$$
//$$     @Test
//$$     void matchesOnlyKnownShulkerBoxContents() {
//$$         ItemStack box = new ItemStack(Items.SHULKER_BOX);
//$$         assertTrue(matches(box, BoxState.EMPTY));
//$$         assertFalse(matches(box, BoxState.FILLED));
//$$         assertFalse(matches(box, BoxState.FULL));
//$$         assertFalse(matches(ItemStack.EMPTY, BoxState.ANY));
//$$         assertFalse(matches(new ItemStack(Items.STONE), BoxState.EMPTY));
//$$
//$$         box.set(DataComponents.CONTAINER_LOOT, new SeededContainerLoot(
//$$                 ResourceKey.create(Registries.LOOT_TABLE, Identifier.withDefaultNamespace("chests/simple_dungeon")), 0L));
//$$         assertTrue(matches(box, BoxState.ANY));
//$$         assertFalse(matches(box, BoxState.EMPTY));
//$$         assertFalse(matches(box, BoxState.FILLED));
//$$         assertFalse(matches(box, BoxState.FULL));
//$$     }
//$$
//$$     @Test
//$$     void fullRequiresEverySlotAtItsOwnStackLimit() {
//$$         ItemStack box = new ItemStack(Items.SHULKER_BOX);
//$$         var slots = NonNullList.withSize(ShulkerBoxBlockEntity.CONTAINER_SIZE, ItemStack.EMPTY);
//$$         slots.set(0, new ItemStack(Items.ENDER_PEARL, 16));
//$$         setContents(box, slots);
//$$         assertTrue(matches(box, BoxState.FILLED));
//$$         assertFalse(matches(box, BoxState.FULL));
//$$         assertFalse(matches(box, BoxState.EMPTY));
//$$
//$$         for (int slot = 1; slot < slots.size(); slot++) {
//$$             slots.set(slot, new ItemStack(Items.DIAMOND_PICKAXE));
//$$         }
//$$         setContents(box, slots);
//$$         assertTrue(matches(box, BoxState.FULL));
//$$         assertTrue(matches(box, BoxState.FILLED));
//$$         assertFalse(new DropFilter(stack -> stack.is(Items.STONE), BoxState.FULL).matches(box));
//$$
//$$         slots.set(0, new ItemStack(Items.ENDER_PEARL, 15));
//$$         setContents(box, slots);
//$$         assertFalse(matches(box, BoxState.FULL));
//$$     }
//$$
//$$     private static boolean matches(ItemStack stack, BoxState state) {
//$$         return new DropFilter(item -> true, state).matches(stack);
//$$     }
//$$
//$$     private static void setContents(ItemStack box, NonNullList<ItemStack> slots) {
//$$         box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(slots));
//$$     }
//$$ }
//#endif

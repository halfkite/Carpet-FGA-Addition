package carpet.fga;

import io.netty.buffer.Unpooled;
import net.minecraft.SharedConstants;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
//#if MC >= 26.1.2
//$$ import net.minecraft.core.registries.BuiltInRegistries;
//$$ import net.minecraft.data.registries.VanillaRegistries;
//#endif
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import carpet.fga.QuickCraftCrossBoxSortPayloads.ContainerRequest;
import carpet.fga.QuickCraftCrossBoxSortPayloads.Contribution;
import carpet.fga.QuickCraftCrossBoxSortPayloads.InventoryRequest;
import carpet.fga.QuickCraftCrossBoxSortPayloads.ProtectedInventoryRequest;
import carpet.fga.QuickCraftCrossBoxSortPayloads.Request;
import carpet.fga.QuickCraftCrossBoxSortPayloads.Result;
import carpet.fga.QuickCraftCrossBoxSortPayloads.Target;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class QuickCraftCrossBoxSortTest {
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        //#if MC >= 26.3
        //$$ BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(VanillaRegistries.createWorldLookup())
        //$$         .forEach(pending -> pending.apply());
        //#elseif MC >= 26.1.2
        //$$ BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(VanillaRegistries.createLookup())
        //$$         .forEach(pending -> pending.apply());
        //#endif
    }

    @Test
    void wireLayoutMatchesServerSortV1() {
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            buffer.writeVarInt(1).writeVarInt(2).writeVarInt(4);
            buffer.writeVarInt(1).writeVarInt(27).writeVarInt(12);
            for (int cell = 1; cell < 27; cell++) {
                buffer.writeVarInt(0);
            }
            assertEquals(new Request(List.of(target(2, 3, new Contribution(27, 12)))), Request.CODEC.decode(buffer));
            assertEquals(0, buffer.readableBytes());

            Result.CODEC.encode(buffer, new Result(Result.OK, 1, 2, 128));
            assertEquals(0, buffer.readUnsignedByte());
            assertEquals(1, buffer.readVarInt());
            assertEquals(2, buffer.readVarInt());
            assertEquals(128, buffer.readVarInt());
            assertEquals(0, buffer.readableBytes());
        } finally {
            buffer.release();
        }
    }

    @Test
    void containerPacketKeepsTheMenuRevisionAndHighSlotBits() {
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            long slots = (1L << 53) | 1L;
            var request = new ContainerRequest(13, 42, slots, List.of(target(1, -1, new Contribution(0, 12))));
            ContainerRequest.CODEC.encode(buffer, request);
            assertEquals(request, ContainerRequest.CODEC.decode(buffer));
            assertEquals(0, buffer.readableBytes());
        } finally {
            buffer.release();
        }
    }

    @Test
    void inventoryPacketKeepsItsScopeAndDenseLayout() {
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            long slots = (1L << 35) | 1L;
            buffer.writeVarInt(13).writeVarInt(42).writeLong(slots);
            Request.CODEC.encode(buffer, new Request(List.of(target(1, -1, new Contribution(0, 12)))));

            var expected = new InventoryRequest(new ContainerRequest(
                    13, 42, slots, List.of(target(1, -1, new Contribution(0, 12)))
            ));
            assertEquals(expected, InventoryRequest.CODEC.decode(buffer));
            assertEquals(0, buffer.readableBytes());
        } finally {
            buffer.release();
        }
    }

    @Test
    void inventoryScopeSkipsProtectedBoxesAndUsesPlayerSlotOrder() {
        var inventory = new SimpleContainer(36);
        var chest = new SimpleContainer(54);
        var first = slot(inventory, 0);
        var protectedSlot = slot(inventory, 9);
        var last = slot(inventory, 35);
        var menuSlots = List.of(slot(chest, 0), last, protectedSlot, first);

        first.set(box(new ItemStack(Items.STONE, 1)));
        last.set(box(new ItemStack(Items.STONE, 2)));
        ItemStack protectedBox = box(new ItemStack(Items.STONE, 3));
        protectedSlot.set(protectedBox.copy());

        var slots = QuickCraftCrossBoxSortServer.selectedInventorySlots(menuSlots, inventory, (1L << 35) | 1L);
        assertEquals(List.of(first, last), slots);
        var snapshot = new ArrayList<>(slots.stream().map(slot -> slot.getItem().copy()).toList());
        var layout = List.of(target(0, -1, new Contribution(0, 1), new Contribution(27, 2)), target(1, -1));
        assertEquals(Result.OK, QuickCraftCrossBoxSort.apply(snapshot, layout, ItemStack::getMaxStackSize).status());
        for (int index = 0; index < slots.size(); index++) {
            slots.get(index).set(snapshot.get(index));
        }
        assertEquals(3, first.getItem().get(DataComponents.CONTAINER).copyOne().getCount());
        assertTrue(ItemStack.matches(protectedBox, protectedSlot.getItem()));
    }

    private static Slot slot(Container inventory, int index) {
        //#if MC >= 26.4
        //$$ return new Slot(inventory, index, 0, 0, Slot.Section.CONTAINER);
        //#else
        return new Slot(inventory, index, 0, 0);
        //#endif
    }

    @Test
    void doubleChestSortCanSplitFromLastSlot() {
        var inventory = NonNullList.withSize(54, ItemStack.EMPTY);
        inventory.set(0, box(new ItemStack(Items.STONE, 12), new ItemStack(Items.DIRT, 8)));
        inventory.set(53, new ItemStack(Items.SHULKER_BOX, 5));
        var layout = List.of(target(0, -1, new Contribution(0, 12)), target(52, 53, new Contribution(1, 8)));

        assertEquals(new Result(Result.OK, 0, 2, 1), QuickCraftCrossBoxSort.apply(inventory, layout, ItemStack::getMaxStackSize));
        assertEquals(12, inventory.get(0).get(DataComponents.CONTAINER).copyOne().getCount());
        assertEquals(8, inventory.get(52).get(DataComponents.CONTAINER).copyOne().getCount());
        assertEquals(4, inventory.get(53).getCount());
    }

    @Test
    void pureLayoutSplitsAnExistingStackAndKeepsItemCounts() {
        var inventory = NonNullList.withSize(36, ItemStack.EMPTY);
        inventory.set(0, box(new ItemStack(Items.STONE, 12), new ItemStack(Items.DIRT, 8)));
        inventory.set(9, new ItemStack(Items.SHULKER_BOX, 5));
        Request layout = new Request(List.of(
                target(0, -1, new Contribution(0, 12)),
                target(10, 9, new Contribution(1, 8))
        ));

        assertEquals(new Result(Result.OK, 0, 2, 1), QuickCraftCrossBoxSort.apply(inventory, layout));
        assertEquals(12, inventory.get(0).get(DataComponents.CONTAINER).copyOne().getCount());
        ItemStack dirt = inventory.get(10).get(DataComponents.CONTAINER).copyOne();
        assertTrue(dirt.is(Items.DIRT));
        assertEquals(8, dirt.getCount());
        assertEquals(4, inventory.get(9).getCount());
    }

    @Test
    void emptyBoxesOnlyMergeUpToTheServerItemLimit() {
        for (int limit : new int[]{1, 2}) {
            var inventory = NonNullList.withSize(36, ItemStack.EMPTY);
            for (int slot = 0; slot < 3; slot++) {
                ItemStack box = box(new ItemStack(Items.STONE, 1));
                box.set(DataComponents.MAX_STACK_SIZE, limit);
                inventory.set(slot, box);
            }
            Request layout = new Request(List.of(
                    target(0, -1, new Contribution(0, 1), new Contribution(27, 1), new Contribution(54, 1)),
                    target(1, -1),
                    target(2, -1)
            ));

            assertEquals(new Result(Result.OK, 2, 1, 2), QuickCraftCrossBoxSort.apply(inventory, layout));
            assertEquals(limit, inventory.get(1).getCount());
            assertEquals(2 - limit, inventory.get(2).getCount());
        }
    }

    @Test
    void preservesBoxesWithItemsBeyondTheV1Layout() {
        var inventory = NonNullList.withSize(36, ItemStack.EMPTY);
        var extendedContents = NonNullList.withSize(54, ItemStack.EMPTY);
        extendedContents.set(27, new ItemStack(Items.STONE));
        ItemStack extended = box(extendedContents.toArray(ItemStack[]::new));
        inventory.set(0, extended.copy());
        inventory.set(1, box(new ItemStack(Items.DIRT)));
        Request layout = new Request(List.of(target(0, -1, new Contribution(27, 1)), target(1, -1)));

        assertEquals(Result.MISMATCH, QuickCraftCrossBoxSort.apply(inventory, layout).status());
        assertTrue(ItemStack.matches(extended, inventory.get(0)));
        assertEquals(1, inventory.get(1).get(DataComponents.CONTAINER).copyOne().getCount());
    }

    @Test
    void protectedInventoryPacketCarriesDenseCellMasks() {
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            var selection = new ContainerRequest(8, 42, (1L << 35) | 1L, List.of(target(1, -1)));
            var request = new ProtectedInventoryRequest(selection, List.of(1 << 26, 0));

            ContainerRequest.CODEC.encode(buffer, selection);
            buffer.writeVarInt(1 << 26).writeVarInt(0);
            assertEquals(request, ProtectedInventoryRequest.CODEC.decode(buffer));
            assertEquals(0, buffer.readableBytes());

            ProtectedInventoryRequest.CODEC.encode(buffer, request);
            assertEquals(selection, ContainerRequest.CODEC.decode(buffer));
            assertEquals(1 << 26, buffer.readVarInt());
            assertEquals(0, buffer.readVarInt());
            assertEquals(0, buffer.readableBytes());
        } finally {
            buffer.release();
        }
    }

    @Test
    void movesOnlyUnlockedContentsAndPreservesBothKindsOfLockedCells() {
        var inventory = new ArrayList<>(List.of(
                box(new ItemStack(Items.STONE, 3), new ItemStack(Items.STONE, 7)),
                box(new ItemStack(Items.STONE, 4))
        ));
        var cells = new ArrayList<List<Contribution>>(Collections.nCopies(27, List.of()));
        cells.set(1, List.of(new Contribution(1, 7), new Contribution(27, 4)));
        var targets = List.of(new Target(0, -1, cells), target(1, -1));

        assertEquals(Result.OK, QuickCraftCrossBoxSort.apply(
                inventory, targets, ItemStack::getMaxStackSize, slot -> slot == 0 ? 5 : 0
        ).status());

        var stored = NonNullList.withSize(27, ItemStack.EMPTY);
        inventory.getFirst().get(DataComponents.CONTAINER).copyInto(stored);
        assertEquals(3, stored.get(0).getCount());
        assertEquals(11, stored.get(1).getCount());
        assertTrue(stored.get(2).isEmpty());
    }

    @Test
    void rejectsPlansThatTakeFromOrWriteIntoLockedCells() {
        ItemStack original = box(new ItemStack(Items.STONE, 3), new ItemStack(Items.DIRT, 7));
        var inventory = new ArrayList<>(List.of(original.copy()));
        var takesFromLocked = new ArrayList<List<Contribution>>(Collections.nCopies(27, List.of()));
        takesFromLocked.set(1, List.of(new Contribution(0, 3)));
        assertEquals(Result.MISMATCH, QuickCraftCrossBoxSort.apply(
                inventory, List.of(new Target(0, -1, takesFromLocked)), ItemStack::getMaxStackSize, slot -> 1
        ).status());
        assertEquals(Result.INVALID, QuickCraftCrossBoxSort.apply(
                inventory, List.of(target(0, -1, new Contribution(1, 7))), ItemStack::getMaxStackSize, slot -> 1
        ).status());
        assertTrue(ItemStack.matches(original, inventory.getFirst()));
    }

    private static Target target(int slot, int splitFrom, Contribution... firstCell) {
        List<List<Contribution>> cells = new ArrayList<>(Collections.nCopies(27, List.of()));
        cells.set(0, List.of(firstCell));
        return new Target(slot, splitFrom, cells);
    }

    private static ItemStack box(ItemStack... cells) {
        ItemStack box = new ItemStack(Items.SHULKER_BOX);
        box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(cells)));
        return box;
    }
}

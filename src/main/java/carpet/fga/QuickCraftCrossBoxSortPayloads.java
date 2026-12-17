package carpet.fga;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
//#if MC >= 1.21.11
//$$ import net.minecraft.resources.Identifier;
//#else
import net.minecraft.resources.ResourceLocation;
//#endif
import net.minecraft.world.entity.player.Inventory;

import java.util.ArrayList;
import java.util.List;

final class QuickCraftCrossBoxSortPayloads {
    static final int BOX_SIZE = 27;
    static final int INVENTORY_SIZE = Inventory.INVENTORY_SIZE;
    static final int MAX_CONTAINER_SIZE = 54;
    private static final int MAX_PARTS_PER_CELL = 64;

    private QuickCraftCrossBoxSortPayloads() {
    }

    record Target(int slot, int splitFrom, List<List<Contribution>> cells) {
    }

    record Contribution(int source, int count) {
    }

    record Request(List<Target> targets) implements CustomPacketPayload {
        //#if MC >= 1.21.11
        //$$ static final Type<Request> TYPE = new Type<>(Identifier.fromNamespaceAndPath("serversort", "sort_v1"));
        //#else
        static final Type<Request> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("serversort", "sort_v1"));
        //#endif
        static final StreamCodec<FriendlyByteBuf, Request> CODEC = StreamCodec.of(Request::write, Request::read);

        private static void write(FriendlyByteBuf buffer, Request request) {
            writeTargets(buffer, request.targets);
        }

        private static Request read(FriendlyByteBuf buffer) {
            return new Request(readTargets(buffer, INVENTORY_SIZE));
        }

        @Override
        public Type<Request> type() {
            return TYPE;
        }
    }

    record ContainerRequest(int menuId, int stateId, long slots, List<Target> targets) implements CustomPacketPayload {
        //#if MC >= 1.21.11
        //$$ static final Type<ContainerRequest> TYPE = new Type<>(Identifier.fromNamespaceAndPath("serversort", "container_sort_v1"));
        //#else
        static final Type<ContainerRequest> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("serversort", "container_sort_v1"));
        //#endif
        static final StreamCodec<FriendlyByteBuf, ContainerRequest> CODEC = StreamCodec.of(
                ContainerRequest::write, buffer -> read(buffer, MAX_CONTAINER_SIZE)
        );

        private static void write(FriendlyByteBuf buffer, ContainerRequest request) {
            buffer.writeVarInt(request.menuId);
            buffer.writeVarInt(request.stateId);
            buffer.writeLong(request.slots);
            writeTargets(buffer, request.targets);
        }

        private static ContainerRequest read(FriendlyByteBuf buffer, int maxBoxes) {
            return new ContainerRequest(
                    buffer.readVarInt(), buffer.readVarInt(), buffer.readLong(), readTargets(buffer, maxBoxes)
            );
        }

        @Override
        public Type<ContainerRequest> type() {
            return TYPE;
        }
    }

    record InventoryRequest(ContainerRequest selection) implements CustomPacketPayload {
        //#if MC >= 1.21.11
        //$$ static final Type<InventoryRequest> TYPE = new Type<>(Identifier.fromNamespaceAndPath("serversort", "inventory_sort_v1"));
        //#else
        static final Type<InventoryRequest> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("serversort", "inventory_sort_v1"));
        //#endif
        static final StreamCodec<FriendlyByteBuf, InventoryRequest> CODEC = StreamCodec.of(
                (buffer, request) -> ContainerRequest.write(buffer, request.selection),
                buffer -> new InventoryRequest(ContainerRequest.read(buffer, INVENTORY_SIZE))
        );

        @Override
        public Type<InventoryRequest> type() {
            return TYPE;
        }
    }

    record ProtectedInventoryRequest(ContainerRequest selection, List<Integer> lockedCells) implements CustomPacketPayload {
        //#if MC >= 1.21.11
        //$$ static final Type<ProtectedInventoryRequest> TYPE = new Type<>(Identifier.fromNamespaceAndPath("serversort", "inventory_sort_v2"));
        //#else
        static final Type<ProtectedInventoryRequest> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("serversort", "inventory_sort_v2"));
        //#endif
        static final StreamCodec<FriendlyByteBuf, ProtectedInventoryRequest> CODEC = StreamCodec.of(
                (buffer, request) -> {
                    ContainerRequest.write(buffer, request.selection);
                    request.lockedCells.forEach(buffer::writeVarInt);
                },
                buffer -> {
                    var selection = ContainerRequest.read(buffer, INVENTORY_SIZE);
                    int size = Long.bitCount(selection.slots());
                    List<Integer> lockedCells = new ArrayList<>(size);
                    for (int index = 0; index < size; index++) {
                        lockedCells.add(buffer.readVarInt());
                    }
                    return new ProtectedInventoryRequest(selection, lockedCells);
                }
        );

        @Override
        public Type<ProtectedInventoryRequest> type() {
            return TYPE;
        }
    }

    // 掩码中的置位按槽号从小到大组成整理区，布局使用整理区内的连续下标。
    private static void writeTargets(FriendlyByteBuf buffer, List<Target> targets) {
        buffer.writeVarInt(targets.size());
        for (Target target : targets) {
            buffer.writeVarInt(target.slot);
            buffer.writeVarInt(target.splitFrom + 1);
            for (List<Contribution> cell : target.cells) {
                buffer.writeVarInt(cell.size());
                for (Contribution part : cell) {
                    buffer.writeVarInt(part.source);
                    buffer.writeVarInt(part.count);
                }
            }
        }
    }

    private static List<Target> readTargets(FriendlyByteBuf buffer, int maxBoxes) {
        int boxCount = readSize(buffer, maxBoxes);
        List<Target> targets = new ArrayList<>(boxCount);
        for (int box = 0; box < boxCount; box++) {
            int slot = buffer.readVarInt();
            int splitFrom = buffer.readVarInt() - 1;
            List<List<Contribution>> cells = new ArrayList<>(BOX_SIZE);
            for (int cell = 0; cell < BOX_SIZE; cell++) {
                int partCount = readSize(buffer, MAX_PARTS_PER_CELL);
                if (partCount == 0) {
                    cells.add(List.of());
                    continue;
                }
                List<Contribution> parts = new ArrayList<>(partCount);
                for (int part = 0; part < partCount; part++) {
                    parts.add(new Contribution(buffer.readVarInt(), buffer.readVarInt()));
                }
                cells.add(parts);
            }
            targets.add(new Target(slot, splitFrom, cells));
        }
        return targets;
    }

    private static int readSize(FriendlyByteBuf buffer, int max) {
        int size = buffer.readVarInt();
        if (size < 0 || size > max) {
            throw new IllegalArgumentException("Invalid serversort v1 list length: " + size);
        }
        return size;
    }

    record Result(byte status, int emptied, int remaining, int moves) implements CustomPacketPayload {
        static final byte OK = 0;
        static final byte MISMATCH = 1;
        static final byte INVALID = 2;
        static final byte BUSY = 3;
        //#if MC >= 1.21.11
        //$$ static final Type<Result> TYPE = new Type<>(Identifier.fromNamespaceAndPath("serversort", "result_v1"));
        //#else
        static final Type<Result> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("serversort", "result_v1"));
        //#endif
        static final StreamCodec<FriendlyByteBuf, Result> CODEC = StreamCodec.of((buffer, result) -> {
            buffer.writeByte(result.status);
            buffer.writeVarInt(result.emptied);
            buffer.writeVarInt(result.remaining);
            buffer.writeVarInt(result.moves);
        }, buffer -> new Result(buffer.readByte(), buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt()));

        static Result status(byte status) {
            return new Result(status, 0, 0, 0);
        }

        @Override
        public Type<Result> type() {
            return TYPE;
        }
    }
}

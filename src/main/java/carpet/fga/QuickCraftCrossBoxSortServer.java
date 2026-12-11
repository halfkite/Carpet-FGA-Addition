package carpet.fga;

import carpet.api.settings.SettingsManager;
import net.fabricmc.api.EnvType;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
//#if MC >= 1.21.11
//$$ import net.minecraft.world.entity.vehicle.minecart.MinecartChest;
//#else
import net.minecraft.world.entity.vehicle.MinecartChest;
//#endif
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.PlayerEnderChestContainer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.IntUnaryOperator;
import java.util.function.ToIntFunction;

import carpet.fga.QuickCraftCrossBoxSortPayloads.ContainerRequest;
import carpet.fga.QuickCraftCrossBoxSortPayloads.InventoryRequest;
import carpet.fga.QuickCraftCrossBoxSortPayloads.ProtectedInventoryRequest;
import carpet.fga.QuickCraftCrossBoxSortPayloads.Request;
import carpet.fga.QuickCraftCrossBoxSortPayloads.Result;

final class QuickCraftCrossBoxSortServer {
    private static final Logger LOGGER = LoggerFactory.getLogger(QuickCraftCrossBoxSortServer.class);
    private static final long COOLDOWN = TimeUnit.MILLISECONDS.toNanos(500);
    private static final Map<UUID, Long> LAST_REQUEST = new HashMap<>();
    private static boolean receiverRegistered;
    private static boolean containerReceiverRegistered;
    private static boolean inventoryReceiverRegistered;
    private static boolean protectedInventoryReceiverRegistered;

    private QuickCraftCrossBoxSortServer() {
    }

    static void register() {
        FabricLoader loader = FabricLoader.getInstance();
        // 客户端所在进程已有 QuickCraft 的 codec。独立服共装原模组时由原模组接管相同通道。
        if (loader.getEnvironmentType() != EnvType.SERVER || loader.isModLoaded("serversortserver")) {
            return;
        }
        //#if MC >= 26.1.2
        //$$ PayloadTypeRegistry.serverboundPlay().register(Request.TYPE, Request.CODEC);
        //$$ PayloadTypeRegistry.serverboundPlay().register(ContainerRequest.TYPE, ContainerRequest.CODEC);
        //$$ PayloadTypeRegistry.serverboundPlay().register(InventoryRequest.TYPE, InventoryRequest.CODEC);
        //$$ PayloadTypeRegistry.serverboundPlay().register(ProtectedInventoryRequest.TYPE, ProtectedInventoryRequest.CODEC);
        //$$ PayloadTypeRegistry.clientboundPlay().register(Result.TYPE, Result.CODEC);
        //#else
        PayloadTypeRegistry.playC2S().register(Request.TYPE, Request.CODEC);
        PayloadTypeRegistry.playC2S().register(ContainerRequest.TYPE, ContainerRequest.CODEC);
        PayloadTypeRegistry.playC2S().register(InventoryRequest.TYPE, InventoryRequest.CODEC);
        PayloadTypeRegistry.playC2S().register(ProtectedInventoryRequest.TYPE, ProtectedInventoryRequest.CODEC);
        PayloadTypeRegistry.playS2C().register(Result.TYPE, Result.CODEC);
        //#endif
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> LAST_REQUEST.remove(handler.player.getUUID()));
        SettingsManager.registerGlobalRuleObserver((source, rule, input) -> {
            if (rule.name().equals("quickCraftCrossBoxSort")) {
                updateReceiver();
            }
        });
    }

    private static void updateReceiver() {
        // 规则关闭时撤下通道，客户端通过 Fabric 自动选择旧流程。
        if (FGASettings.quickCraftCrossBoxSort) {
            if (!receiverRegistered) {
                receiverRegistered = ServerPlayNetworking.registerGlobalReceiver(
                        Request.TYPE, QuickCraftCrossBoxSortServer::receive
                );
            }
            if (!containerReceiverRegistered) {
                containerReceiverRegistered = ServerPlayNetworking.registerGlobalReceiver(
                        ContainerRequest.TYPE, QuickCraftCrossBoxSortServer::receiveContainer
                );
            }
            if (!inventoryReceiverRegistered) {
                inventoryReceiverRegistered = ServerPlayNetworking.registerGlobalReceiver(
                        InventoryRequest.TYPE, QuickCraftCrossBoxSortServer::receiveInventory
                );
            }
            if (!protectedInventoryReceiverRegistered) {
                protectedInventoryReceiverRegistered = ServerPlayNetworking.registerGlobalReceiver(
                        ProtectedInventoryRequest.TYPE, QuickCraftCrossBoxSortServer::receiveProtectedInventory
                );
            }
        } else {
            if (receiverRegistered) {
                ServerPlayNetworking.unregisterGlobalReceiver(Request.TYPE.id());
                receiverRegistered = false;
            }
            if (containerReceiverRegistered) {
                ServerPlayNetworking.unregisterGlobalReceiver(ContainerRequest.TYPE.id());
                containerReceiverRegistered = false;
            }
            if (inventoryReceiverRegistered) {
                ServerPlayNetworking.unregisterGlobalReceiver(InventoryRequest.TYPE.id());
                inventoryReceiverRegistered = false;
            }
            if (protectedInventoryReceiverRegistered) {
                ServerPlayNetworking.unregisterGlobalReceiver(ProtectedInventoryRequest.TYPE.id());
                protectedInventoryReceiverRegistered = false;
            }
            LAST_REQUEST.clear();
        }
    }

    private static void receive(Request request, ServerPlayNetworking.Context context) {
        ServerPlayer player = context.player();
        if (!ServerPlayNetworking.canSend(player, Result.TYPE)) {
            return;
        }
        Result result = process(player, request);
        ServerPlayNetworking.send(player, result);
    }

    private static boolean canSort(ServerPlayer player) {
        return FGASettings.quickCraftCrossBoxSort && !player.hasDisconnected() && !player.isDeadOrDying()
                && !player.isSpectator() && player.containerMenu.getCarried().isEmpty();
    }

    private static boolean takeRequest(ServerPlayer player) {
        UUID playerId = player.getUUID();
        long now = System.nanoTime();
        Long previous = LAST_REQUEST.get(playerId);
        if (previous != null && now - previous < COOLDOWN) {
            return false;
        }
        LAST_REQUEST.put(playerId, now);
        return true;
    }

    private static void receiveContainer(ContainerRequest request, ServerPlayNetworking.Context context) {
        ServerPlayer player = context.player();
        if (ServerPlayNetworking.canSend(player, Result.TYPE)) {
            ServerPlayNetworking.send(player, processContainer(player, request));
        }
    }

    private static void receiveInventory(InventoryRequest request, ServerPlayNetworking.Context context) {
        ServerPlayer player = context.player();
        if (ServerPlayNetworking.canSend(player, Result.TYPE)) {
            ServerPlayNetworking.send(player, processInventory(player, request.selection(), List.of()));
        }
    }

    private static void receiveProtectedInventory(ProtectedInventoryRequest request, ServerPlayNetworking.Context context) {
        ServerPlayer player = context.player();
        if (ServerPlayNetworking.canSend(player, Result.TYPE)) {
            ServerPlayNetworking.send(player, processInventory(player, request.selection(), request.lockedCells()));
        }
    }

    private static Result processInventory(ServerPlayer player, ContainerRequest request, List<Integer> lockedCells) {
        var menu = player.containerMenu;
        if (!canSort(player) || menu.containerId != request.menuId() || !menu.stillValid(player)) {
            return Result.status(Result.MISMATCH);
        }
        long selected = request.slots();
        int size = QuickCraftCrossBoxSortPayloads.INVENTORY_SIZE;
        if (selected == 0 || selected >>> size != 0
                || !lockedCells.isEmpty() && (lockedCells.size() != Long.bitCount(selected)
                || lockedCells.stream().anyMatch(mask -> mask >>> QuickCraftCrossBoxSortPayloads.BOX_SIZE != 0))) {
            return Result.status(Result.INVALID);
        }

        List<Slot> slots = selectedInventorySlots(menu.slots, player.getInventory(), selected);
        if (slots.isEmpty()) {
            return Result.status(Result.MISMATCH);
        }
        return sortSlots(player, menu, request, slots, FGASettings::effectiveInventoryStackLimit,
                lockedCells.isEmpty() ? slot -> 0 : lockedCells::get
        );
    }

    static List<Slot> selectedInventorySlots(List<Slot> menuSlots, Container inventory, long selected) {
        int size = QuickCraftCrossBoxSortPayloads.INVENTORY_SIZE;
        Slot[] inventorySlots = new Slot[size];
        for (Slot slot : menuSlots) {
            int index = slot.getContainerSlot();
            // 从当前菜单反查背包下标，只接收主背包和快捷栏中被请求的槽。
            if (slot.container != inventory || index < 0 || index >= size || (selected & (1L << index)) == 0) {
                continue;
            }
            if (inventorySlots[index] != null) {
                return List.of();
            }
            inventorySlots[index] = slot;
        }
        List<Slot> slots = new ArrayList<>(Long.bitCount(selected));
        for (int index = 0; index < size; index++) {
            if ((selected & (1L << index)) != 0) {
                Slot slot = inventorySlots[index];
                if (slot == null) {
                    return List.of();
                }
                slots.add(slot);
            }
        }
        return slots;
    }

    private static Result processContainer(ServerPlayer player, ContainerRequest request) {
        var current = player.containerMenu;
        if (!canSort(player) || current.containerId != request.menuId()
                || current.getClass() != ChestMenu.class || !current.stillValid(player)) {
            return Result.status(Result.MISMATCH);
        }
        ChestMenu menu = (ChestMenu) current;
        var container = menu.getContainer();
        // 通用九列菜单也可能是插件界面，只接受对应原版实体库存。
        if (!(container instanceof ChestBlockEntity || container instanceof BarrelBlockEntity
                || container instanceof CompoundContainer || container instanceof PlayerEnderChestContainer
                || container instanceof MinecartChest)) {
            return Result.status(Result.MISMATCH);
        }
        int size = menu.getRowCount() * 9;
        long selected = request.slots();
        if (size > QuickCraftCrossBoxSortPayloads.MAX_CONTAINER_SIZE || selected == 0 || selected >>> size != 0
                || request.targets().isEmpty()) {
            return Result.status(Result.INVALID);
        }
        List<Slot> slots = new ArrayList<>(Long.bitCount(selected));
        for (int index = 0; index < size; index++) {
            if ((selected & (1L << index)) == 0) {
                continue;
            }
            Slot slot = menu.getSlot(index);
            if (slot.container != container || slot.getContainerSlot() != index) {
                return Result.status(Result.MISMATCH);
            }
            slots.add(slot);
        }
        return sortSlots(player, menu, request, slots, FGASettings::effectiveContainerStackLimit, slot -> 0);
    }

    private static Result sortSlots(
            ServerPlayer player, AbstractContainerMenu menu, ContainerRequest request, List<Slot> slots,
            ToIntFunction<ItemStack> stackLimit, IntUnaryOperator lockedCells
    ) {
        if (!takeRequest(player)) {
            return Result.status(Result.BUSY);
        }
        // 先同步未发送的改动，再核对客户端的菜单修订号，避免按过时布局写回。
        menu.broadcastChanges();
        if (player.containerMenu != menu || menu.getStateId() != request.stateId()) {
            return Result.status(Result.MISMATCH);
        }

        List<ItemStack> snapshot = new ArrayList<>(slots.size());
        for (Slot slot : slots) {
            if (!slot.isActive() || !slot.mayPickup(player)) {
                return Result.status(Result.MISMATCH);
            }
            snapshot.add(slot.getItem().copy());
        }
        Result result;
        try {
            result = QuickCraftCrossBoxSort.apply(snapshot, request.targets(), stackLimit, lockedCells);
        } catch (RuntimeException exception) {
            LOGGER.warn("Could not validate QuickCraft menu cross-box sort", exception);
            return Result.status(Result.INVALID);
        }
        if (result.status() != Result.OK) {
            return result;
        }
        List<Integer> changed = new ArrayList<>();
        for (int index = 0; index < slots.size(); index++) {
            Slot slot = slots.get(index);
            ItemStack stack = snapshot.get(index);
            if (ItemStack.matches(slot.getItem(), stack)) {
                continue;
            }
            if (!stack.isEmpty() && (!slot.mayPlace(stack) || stack.getCount() > slot.getMaxStackSize(stack))) {
                return Result.status(Result.MISMATCH);
            }
            changed.add(index);
        }
        for (int index : changed) {
            Slot slot = slots.get(index);
            ItemStack stack = snapshot.get(index);
            slot.set(stack.isEmpty() ? ItemStack.EMPTY : stack);
        }
        if (!changed.isEmpty()) {
            menu.broadcastChanges();
        }
        return result;
    }

    private static Result process(ServerPlayer player, Request request) {
        if (!canSort(player) || player.containerMenu != player.inventoryMenu) {
            return Result.status(Result.MISMATCH);
        }
        if (!takeRequest(player)) {
            return Result.status(Result.BUSY);
        }

        Inventory inventory = player.getInventory();
        List<ItemStack> snapshot = new ArrayList<>(QuickCraftCrossBoxSortPayloads.INVENTORY_SIZE);
        Result result;
        try {
            for (int slot = 0; slot < QuickCraftCrossBoxSortPayloads.INVENTORY_SIZE; slot++) {
                snapshot.add(inventory.getItem(slot).copy());
            }
            result = QuickCraftCrossBoxSort.apply(snapshot, request);
        } catch (RuntimeException exception) {
            LOGGER.warn("Could not validate QuickCraft cross-box sort", exception);
            return Result.status(Result.INVALID);
        }
        if (result.status() == Result.OK) {
            boolean changed = false;
            for (int slot = 0; slot < snapshot.size(); slot++) {
                if (!ItemStack.matches(inventory.getItem(slot), snapshot.get(slot))) {
                    inventory.setItem(slot, snapshot.get(slot));
                    changed = true;
                }
            }
            if (changed) {
                inventory.setChanged();
                player.inventoryMenu.broadcastChanges();
            }
        }
        return result;
    }
}

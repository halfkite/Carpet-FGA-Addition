//#if MC == 26.2
//$$ package carpet.fga;
//$$
//$$ import carpet.api.settings.SettingsManager;
//$$ import net.fabricmc.api.EnvType;
//$$ import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
//$$ import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
//$$ import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
//$$ import net.fabricmc.loader.api.FabricLoader;
//$$ import net.minecraft.server.level.ServerPlayer;
//$$ import net.minecraft.world.entity.player.Inventory;
//$$ import net.minecraft.world.item.ItemStack;
//$$ import org.slf4j.Logger;
//$$ import org.slf4j.LoggerFactory;
//$$
//$$ import java.util.ArrayList;
//$$ import java.util.HashMap;
//$$ import java.util.List;
//$$ import java.util.Map;
//$$ import java.util.UUID;
//$$ import java.util.concurrent.TimeUnit;
//$$
//$$ import carpet.fga.QuickCraftCrossBoxSortPayloads.Request;
//$$ import carpet.fga.QuickCraftCrossBoxSortPayloads.Result;
//$$
//$$ final class QuickCraftCrossBoxSortServer {
//$$     private static final Logger LOGGER = LoggerFactory.getLogger(QuickCraftCrossBoxSortServer.class);
//$$     private static final long COOLDOWN = TimeUnit.MILLISECONDS.toNanos(500);
//$$     private static final Map<UUID, Long> LAST_REQUEST = new HashMap<>();
//$$     private static boolean receiverRegistered;
//$$
//$$     private QuickCraftCrossBoxSortServer() {
//$$     }
//$$
//$$     static void register() {
//$$         FabricLoader loader = FabricLoader.getInstance();
//$$         // 客户端所在进程已有 QuickCraft 的 codec。独立服共装原模组时由原模组接管相同通道。
//$$         if (loader.getEnvironmentType() != EnvType.SERVER || loader.isModLoaded("serversortserver")) {
//$$             return;
//$$         }
//$$         PayloadTypeRegistry.serverboundPlay().register(Request.TYPE, Request.CODEC);
//$$         PayloadTypeRegistry.clientboundPlay().register(Result.TYPE, Result.CODEC);
//$$         ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> LAST_REQUEST.remove(handler.player.getUUID()));
//$$         SettingsManager.registerGlobalRuleObserver((source, rule, input) -> {
//$$             if (rule.name().equals("quickCraftCrossBoxSort")) {
//$$                 updateReceiver();
//$$             }
//$$         });
//$$     }
//$$
//$$     private static void updateReceiver() {
//$$         // QuickCraft v1 用 canSend 判断是否回退到旧路径，因此规则关闭时撤下接收通道。
//$$         if (FGASettings.quickCraftCrossBoxSort && !receiverRegistered) {
//$$             receiverRegistered = ServerPlayNetworking.registerGlobalReceiver(Request.TYPE, QuickCraftCrossBoxSortServer::receive);
//$$         } else if (!FGASettings.quickCraftCrossBoxSort && receiverRegistered) {
//$$             ServerPlayNetworking.unregisterGlobalReceiver(Request.TYPE.id());
//$$             receiverRegistered = false;
//$$             LAST_REQUEST.clear();
//$$         }
//$$     }
//$$
//$$     private static void receive(Request request, ServerPlayNetworking.Context context) {
//$$         ServerPlayer player = context.player();
//$$         if (!ServerPlayNetworking.canSend(player, Result.TYPE)) {
//$$             return;
//$$         }
//$$         Result result = process(player, request);
//$$         ServerPlayNetworking.send(player, result);
//$$     }
//$$
//$$     private static Result process(ServerPlayer player, Request request) {
//$$         if (!FGASettings.quickCraftCrossBoxSort || player.hasDisconnected() || player.isDeadOrDying()
//$$                 || player.isSpectator() || player.containerMenu != player.inventoryMenu
//$$                 || !player.inventoryMenu.getCarried().isEmpty()) {
//$$             return Result.status(Result.MISMATCH);
//$$         }
//$$         UUID playerId = player.getUUID();
//$$         long now = System.nanoTime();
//$$         Long previous = LAST_REQUEST.get(playerId);
//$$         if (previous != null && now - previous < COOLDOWN) {
//$$             return Result.status(Result.BUSY);
//$$         }
//$$         LAST_REQUEST.put(playerId, now);
//$$
//$$         Inventory inventory = player.getInventory();
//$$         List<ItemStack> snapshot = new ArrayList<>(QuickCraftCrossBoxSortPayloads.INVENTORY_SIZE);
//$$         Result result;
//$$         try {
//$$             for (int slot = 0; slot < QuickCraftCrossBoxSortPayloads.INVENTORY_SIZE; slot++) {
//$$                 snapshot.add(inventory.getItem(slot).copy());
//$$             }
//$$             result = QuickCraftCrossBoxSort.apply(snapshot, request);
//$$         } catch (RuntimeException exception) {
//$$             LOGGER.warn("Could not validate QuickCraft cross-box sort", exception);
//$$             return Result.status(Result.INVALID);
//$$         }
//$$         if (result.status() == Result.OK) {
//$$             boolean changed = false;
//$$             for (int slot = 0; slot < snapshot.size(); slot++) {
//$$                 if (!ItemStack.matches(inventory.getItem(slot), snapshot.get(slot))) {
//$$                     inventory.setItem(slot, snapshot.get(slot));
//$$                     changed = true;
//$$                 }
//$$             }
//$$             if (changed) {
//$$                 inventory.setChanged();
//$$                 player.inventoryMenu.broadcastChanges();
//$$             }
//$$         }
//$$         return result;
//$$     }
//$$ }
//#endif

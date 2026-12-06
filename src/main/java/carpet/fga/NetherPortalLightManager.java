//#if MC >= 1.21 && MC <= 26.3
package carpet.fga;

import carpet.fga.mixin.ChunkMapLoadedChunksAccessor;
import net.minecraft.core.BlockPos;
//#if MC == 1.21.1
import net.minecraft.core.HolderLookup;
//#endif
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.protocol.game.ClientboundLightUpdatePacket;
//#if MC == 1.21.1
import net.minecraft.util.datafix.DataFixTypes;
//#endif
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
//#if MC == 1.21.1
import net.minecraft.world.level.saveddata.SavedData;
//#endif

import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
//#if MC == 26.3
//$$ import java.util.concurrent.CompletableFuture;
//#endif

/** Tracks portals created while the feature is active and queues light refreshes only when enabled. */
public final class NetherPortalLightManager {
    private static final String DATA_NAME = "carpet_fga_nether_portal_light";
    private static final String MODE_FALSE = "false";
    private static final String MODE_TRUE = "true";
    //#if MC == 1.21.1
    private static final SavedData.Factory<PortalData> FACTORY = new SavedData.Factory<>(
            PortalData::new, PortalData::load, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);
    //#else
    //$$ private static final Map<ServerLevel, PortalData> NEW_API_DATA = new IdentityHashMap<>();
    //#endif
    private static final Map<ServerLevel, Set<Long>> PENDING_CLIENT_REFRESHES = new ConcurrentHashMap<>();
    /**
     * Concurrent packed-position snapshots per level. The main thread updates the set in place
     * for each portal transition, while the async light worker only performs contains lookups.
     * This avoids rebuilding and parsing the complete saved-data set during large pastes.
     */
    private static final Map<ServerLevel, Set<Long>> PORTAL_SNAPSHOTS = new ConcurrentHashMap<>();
    //#if MC == 26.3
    //$$ private static final Map<ServerLevel, CompletableFuture<Set<Long>>> LIGHT_BATCHES = new IdentityHashMap<>();
    //#else
    private static boolean clientRefreshArmed;
    //#endif

    private NetherPortalLightManager() {
    }

    public static boolean isActive() {
        return !MODE_FALSE.equals(FGASettings.netherPortalNoLight);
    }

    public static boolean shouldSuppress(ServerLevel level, long packedPosition, BlockState state) {
        if (!isActive() || !state.is(Blocks.NETHER_PORTAL)) return false;
        if (MODE_TRUE.equals(FGASettings.netherPortalNoLight)) return true;
        Set<Long> snapshot = PORTAL_SNAPSHOTS.get(level);
        return snapshot != null && snapshot.contains(packedPosition);
    }

    public static void onBlockStateChange(ServerLevel level, BlockPos position,
                                           BlockState oldState, BlockState newState) {
        //#if MC == 26.3
        //$$ // 2026-12-06T14:46+08:00 重构：关规则期间拆门也要清掉旧坐标标记，避免原址重建后被当作新门
        //$$ boolean active = isActive();
        //$$ boolean wasPortal = oldState.is(Blocks.NETHER_PORTAL);
        //$$ if (!active && (!wasPortal || !PORTAL_SNAPSHOTS.containsKey(level))) return;
        //#else
        if (!isActive()) return;
        boolean wasPortal = oldState.is(Blocks.NETHER_PORTAL);
        //#endif
        boolean isPortal = newState.is(Blocks.NETHER_PORTAL);
        if (wasPortal == isPortal) return;

        PortalData portalData = data(level);
        String portalKey = key(level, position);
        boolean changed = isPortal ? portalData.portals.add(portalKey) : portalData.portals.remove(portalKey);
        //#if MC == 1.21.1
        if (changed) portalData.setDirty();
        //#endif
        if (changed) {
            updateSnapshot(level, position, isPortal);
            //#if MC == 26.3
            //$$ if (!active) return;
            //#endif
            level.getChunkSource().getLightEngine().checkBlock(position);
            //#if MC >= 26.1
            //$$ queueClientRefresh(level, ChunkPos.containing(position));
            //#else
            queueClientRefresh(level, new ChunkPos(position));
            //#endif
        }
    }

    /** Called after startup or an active rule change; false intentionally has no corresponding path. */
    public static void activate(MinecraftServer server) {
        if (!isActive()) return;
        for (ServerLevel level : server.getAllLevels()) refreshLoaded(level);
    }

    /** Sends vanilla light packets after the threaded server light engine has applied queued checks. */
    public static void tick(MinecraftServer server) {
        //#if MC == 26.3
        //$$ // 2026-12-06T15:00+08:00 重构：等方块更新经过一次服务端广播且该批光照计算完成，再发光照包
        //$$ if (!isActive()) {
        //$$     PENDING_CLIENT_REFRESHES.clear();
        //$$     LIGHT_BATCHES.clear();
        //$$     return;
        //$$ }
        //$$ if (PENDING_CLIENT_REFRESHES.isEmpty() && LIGHT_BATCHES.isEmpty()) return;
        //$$ for (ServerLevel level : server.getAllLevels()) {
        //$$     var previous = LIGHT_BATCHES.get(level);
        //$$     if (previous != null) {
        //$$         if (!previous.isDone()) continue;
        //$$         LIGHT_BATCHES.remove(level);
        //$$         Set<Long> neighbors = new HashSet<>();
        //$$         for (long source : previous.join()) addLightNeighbors(neighbors, ChunkPos.unpack(source));
        //$$         for (long neighbor : neighbors) sendBlockLightUpdate(level, ChunkPos.unpack(neighbor));
        //$$     }
        //$$     Set<Long> sources = PENDING_CLIENT_REFRESHES.remove(level);
        //$$     if (sources == null) continue;
        //$$     var engine = level.getChunkSource().getLightEngine();
        //$$     var checks = sources.stream().map(ChunkPos::unpack)
        //$$             .filter(chunk -> level.hasChunk(chunk.x(), chunk.z()))
        //$$             .map(chunk -> engine.waitForPendingTasks(chunk.x(), chunk.z()))
        //$$             .toArray(CompletableFuture<?>[]::new);
        //$$     LIGHT_BATCHES.put(level, CompletableFuture.allOf(checks).thenApply(ignored -> sources));
        //$$ }
        //#else
        if (!isActive()) {
            PENDING_CLIENT_REFRESHES.clear();
            clientRefreshArmed = false;
            return;
        }

        if (!clientRefreshArmed) {
            if (!PENDING_CLIENT_REFRESHES.isEmpty()) clientRefreshArmed = true;
            return;
        }

        for (Map.Entry<ServerLevel, Set<Long>> entry : PENDING_CLIENT_REFRESHES.entrySet()) {
            ServerLevel level = entry.getKey();
            for (long packedChunk : entry.getValue()) {
                //#if MC >= 26.1
                //$$ sendBlockLightUpdate(level, ChunkPos.unpack(packedChunk));
                //#else
                sendBlockLightUpdate(level, new ChunkPos(packedChunk));
                //#endif
            }
        }
        PENDING_CLIENT_REFRESHES.clear();
        clientRefreshArmed = false;
        //#endif
    }

    //#if MC < 26.3
    public static boolean hasPendingClientRefreshes(ServerLevel level) {
        return isActive() && PENDING_CLIENT_REFRESHES.containsKey(level);
    }

    /** Called from the async light worker; dispatches pending packet refreshes to the server thread. */
    public static void schedulePendingClientRefreshes() {
        if (!isActive()) return;
        for (ServerLevel level : PENDING_CLIENT_REFRESHES.keySet()) {
            if (hasPendingClientRefreshes(level)) {
                level.getServer().execute(() -> flushClientRefreshes(level));
            }
        }
    }

    /** Flushes after the threaded light engine has finished the queued recalculation. */
    public static void flushClientRefreshes(ServerLevel level) {
        if (!isActive()) return;
        Set<Long> pending = PENDING_CLIENT_REFRESHES.remove(level);
        if (pending == null) return;
        for (long packedChunk : pending) {
            //#if MC >= 26.1
            //$$ sendBlockLightUpdate(level, ChunkPos.unpack(packedChunk));
            //#else
            sendBlockLightUpdate(level, new ChunkPos(packedChunk));
            //#endif
        }
        clientRefreshArmed = false;
    }

    //#endif

    public static void clear() {
        PENDING_CLIENT_REFRESHES.clear();
        PORTAL_SNAPSHOTS.clear();
        //#if MC == 26.3
        //$$ LIGHT_BATCHES.clear();
        //#else
        clientRefreshArmed = false;
        //#endif
        //#if MC != 1.21.1
        //$$ NEW_API_DATA.clear();
        //#endif
    }

    private static void refreshLoaded(ServerLevel level) {
        ChunkMapLoadedChunksAccessor chunks = (ChunkMapLoadedChunksAccessor) level.getChunkSource().chunkMap;
        Set<Long> seen = new HashSet<>();
        //#if MC >= 1.21.10
        //$$ for (ChunkHolder holder : chunks.carpetFga$getVisibleChunkMap().values()) {
        //#else
        for (ChunkHolder holder : chunks.carpetFga$getLoadedChunks()) {
        //#endif
            LevelChunk chunk = holder.getTickingChunk();
            if (chunk == null) chunk = holder.getChunkToSend();
            //#if MC >= 26.1
            //$$ if (chunk == null || !seen.add(chunk.getPos().pack())) continue;
            //#else
            if (chunk == null || !seen.add(chunk.getPos().toLong())) continue;
            //#endif
            boolean[] hasPortal = {false};
            chunk.findBlockLightSources((position, state) -> {
                if (state.is(Blocks.NETHER_PORTAL)) {
                    hasPortal[0] = true;
                    level.getChunkSource().getLightEngine().checkBlock(position);
                }
            });
            if (hasPortal[0]) queueClientRefresh(level, chunk.getPos());
        }
        publishSnapshot(level);
    }

    /** Rebuilds a level snapshot once, such as during startup or rule activation. */
    private static void publishSnapshot(ServerLevel level) {
        PortalData portalData = data(level);
        String prefix = level.dimension().location() + "|";
        Set<Long> packed = PORTAL_SNAPSHOTS.computeIfAbsent(level,
                ignored -> ConcurrentHashMap.newKeySet());
        packed.clear();
        for (String entry : portalData.portals) {
            if (!entry.startsWith(prefix)) continue;
            try {
                packed.add(Long.parseLong(entry.substring(prefix.length())));
            } catch (NumberFormatException ignored) {
            }
        }
    }

    /** Updates one position without scanning or parsing the complete saved-data set. */
    private static void updateSnapshot(ServerLevel level, BlockPos position, boolean isPortal) {
        Set<Long> snapshot = PORTAL_SNAPSHOTS.computeIfAbsent(level,
                ignored -> ConcurrentHashMap.newKeySet());
        long packedPosition = position.asLong();
        if (isPortal) snapshot.add(packedPosition);
        else snapshot.remove(packedPosition);
    }

    private static void queueClientRefresh(ServerLevel level, ChunkPos chunkPos) {
        Set<Long> pending = PENDING_CLIENT_REFRESHES.computeIfAbsent(level, ignored -> ConcurrentHashMap.newKeySet());
        //#if MC == 26.3
        //$$ pending.add(chunkPos.pack());
        //#else
        addLightNeighbors(pending, chunkPos);
        //#endif
    }

    private static void addLightNeighbors(Set<Long> pending, ChunkPos chunkPos) {
        // Portal light can cross a chunk boundary. Refresh the source chunk and
        // its immediate neighbors without forcing an unloaded chunk to load.
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                //#if MC >= 26.1
                //$$ pending.add(ChunkPos.pack(chunkPos.x() + dx, chunkPos.z() + dz));
                //#else
                pending.add(ChunkPos.asLong(chunkPos.x + dx, chunkPos.z + dz));
                //#endif
            }
        }
    }

    private static void sendBlockLightUpdate(ServerLevel level, ChunkPos chunkPos) {
        //#if MC >= 26.1
        //$$ if (!level.hasChunk(chunkPos.x(), chunkPos.z())) return;
        //#else
        if (!level.hasChunk(chunkPos.x, chunkPos.z)) return;
        //#endif
        // Send every block-light section. A portal's light may have spread into
        // neighboring sections/chunks, so a portal-section-only packet leaves
        // stale client light data behind.
        ClientboundLightUpdatePacket packet = new ClientboundLightUpdatePacket(
                chunkPos, level.getChunkSource().getLightEngine(), new java.util.BitSet(), null);
        for (ServerPlayer player : level.getChunkSource().chunkMap.getPlayers(chunkPos, false)) {
            player.connection.send(packet);
        }
    }

    private static PortalData data(ServerLevel level) {
        //#if MC == 1.21.1
        return level.getServer().overworld().getDataStorage().computeIfAbsent(FACTORY, DATA_NAME);
        //#else
        //$$ return NEW_API_DATA.computeIfAbsent(level.getServer().overworld(), ignored -> new PortalData());
        //#endif
    }

    private static String key(ServerLevel level, BlockPos position) {
        return level.dimension().location() + "|" + position.asLong();
    }

    private static final class PortalData
            //#if MC == 1.21.1
            extends SavedData
            //#endif
    {
        private final Set<String> portals = new HashSet<>();

        //#if MC == 1.21.1
        private static PortalData load(CompoundTag tag, HolderLookup.Provider provider) {
            PortalData data = new PortalData();
            ListTag list = tag.getList("portals", 8);
            for (int index = 0; index < list.size(); index++) {
                String value = list.getString(index);
                if (!value.isBlank()) data.portals.add(value);
            }
            return data;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
            ListTag list = new ListTag();
            for (String portal : portals) list.add(StringTag.valueOf(portal));
            tag.put("portals", list);
            return tag;
        }
        //#endif
    }
}
//#endif

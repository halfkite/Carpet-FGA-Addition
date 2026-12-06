//#if MC == 1.20.1 || MC >= 1.21 && MC <= 26.3
package carpet.fga;

import com.google.gson.*;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import carpet.CarpetServer;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
//#if MC >= 1.21
import net.minecraft.world.level.chunk.status.ChunkStatus;
//#else
//$$ import net.minecraft.world.level.chunk.ChunkStatus;
//#endif
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelResource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** Persistent multi-task queue for destructive terrain regeneration and fast void clearing. */
public final class TerrainRegenerationManager {
    private static final int FLUID_BORDER = 8;
    /** Upper bound of chunks per task; keeps startup regeneration and fluid-border clearing bounded. */
    private static final long MAX_TASK_CHUNKS = 16384;
    private static final String CHUNK_LIMIT_MESSAGE =
            "task exceeds the " + MAX_TASK_CHUNKS + " chunk limit / 任务超出 " + MAX_TASK_CHUNKS + " 区块上限";
    private static final Logger LOGGER = LoggerFactory.getLogger("carpet-fga-addition/terrain-regeneration");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final List<Task> TASKS = new ArrayList<>();
    private static final Map<UUID, Task> DRAFTS = new LinkedHashMap<>();
    /** Live runs: confirmed tasks being applied right now, no restart needed. Chunk generation reads
     * this from worker threads, so it has to be concurrent. */
    private static final Map<UUID, LiveState> LIVE = new ConcurrentHashMap<>();
    //#if MC == 26.3
    //$$ // 2026-12-06T16:26+08:00 重构：运行中失败的清除任务复用首次完整快照，避免以部分清除后的地形重新拍摄备份
    //$$ private static final Map<UUID, Path> CLEAR_RETRY_BACKUPS = new HashMap<>();
    //#endif
    /** Chunks that generate from scratch the next time they are loaded, per dimension. Filled by a
     * regeneration task and consumed by the chunk load hook. */
    private static final Map<String, Set<Long>> REGENERATE_ON_LOAD = new ConcurrentHashMap<>();
    /** Chunks the load hook generated again and whose floating mushrooms still have to be removed. */
    private static final Map<String, Set<Long>> CLEANUP_AFTER_LOAD = new ConcurrentHashMap<>();
    /** Chunks asked for per tick and chunks generating at once, so a live run stays smooth. */
    private static final int LIVE_TICKETS_PER_TICK = 8;
    private static final int LIVE_IN_FLIGHT = 64;
    /** How long a chunk that was not really regenerated is left alone before it is tried again. */
    private static final int REGENERATE_RETRY_TICKS = 100;
    /** Chunks cleared per tick; clearing one chunk writes a lot of blocks. */
    private static final int LIVE_CLEAR_PER_TICK = 4;
    //#if MC >= 1.21.5
    //#if MC >= 1.21.10
    //$$ private static final TicketType LIVE_TICKET =
    //$$         new TicketType(TicketType.NO_TIMEOUT, TicketType.FLAG_LOADING);
    //#else
    //$$ private static final TicketType LIVE_TICKET =
    //$$         new TicketType(TicketType.NO_TIMEOUT, false, TicketType.TicketUse.LOADING);
    //#else
    //#endif
    //#else
    private static final TicketType<ChunkPos> LIVE_TICKET =
            TicketType.create("carpet_fga_terrain_regeneration", Comparator.comparingLong(ChunkPos::toLong));
    //#endif
    private static Path configPath;
    private static Path worldRoot;
    private static boolean invalid;

    private TerrainRegenerationManager() {}

    /**
     * True when this chunk belongs to a running regeneration task, so it must be generated
     * normally instead of being voided. A global flag also normalised every other chunk the
     * players walked through while a task was running, which made terrain look like it followed
     * the player.
     */
    public static boolean forceNormalGeneration(net.minecraft.world.level.chunk.ChunkAccess chunk) {
        if (chunk == null) return false;
        return shouldRegenerateFromScratch(chunk.getPos(), dimensionOf(chunk));
    }

    /**
     * True while a live regeneration task still has to regenerate this chunk. A chunk the run already
     * finished must not be answered with an empty chunk again: chunk generation is asynchronous, so a
     * second generation started now can still be running when the run is over, and the void rule
     * would empty the chunk that was just regenerated. {@code dimension} may be null when it cannot
     * be determined, in which case every dimension matches.
     */
    public static boolean shouldRegenerateFromScratch(ChunkPos pos, String dimension) {
        long key = chunkKey(pos);
        for (Map.Entry<String, Set<Long>> entry : REGENERATE_ON_LOAD.entrySet()) {
            if (dimension != null && !entry.getKey().equals(dimension)) continue;
            if (entry.getValue().contains(key)) return true;
        }
        if (LIVE.isEmpty()) return false;
        for (LiveState state : LIVE.values()) {
            Task task = state.task;
            if (task.type != Type.REGENERATE) continue;
            if (dimension != null && !task.dimension.equals(dimension)) continue;
            if (FGACompat.chunkX(pos) < task.minChunkX || FGACompat.chunkX(pos) > task.maxChunkX
                    || FGACompat.chunkZ(pos) < task.minChunkZ || FGACompat.chunkZ(pos) > task.maxChunkZ) continue;
            if (state.pending.contains(key)) return true;
        }
        return false;
    }

    /**
     * Called by the chunk load hook after it answered a load with a fresh empty chunk, so the run
     * knows this chunk was really generated again instead of being reused from memory.
     */
    public static synchronized void markRegenerated(ChunkPos pos, String dimension) {
        long key = chunkKey(pos);
        for (Map.Entry<String, Set<Long>> entry : REGENERATE_ON_LOAD.entrySet()) {
            if (dimension != null && !entry.getKey().equals(dimension)) continue;
            // The mark has to stay until the chunk finished generating: every generation step asks
            // whether this chunk must generate normally, and dropping the mark here would let the void
            // rule empty the chunk again.
            if (entry.getValue().contains(key)) {
                CLEANUP_AFTER_LOAD.computeIfAbsent(entry.getKey(), k -> ConcurrentHashMap.newKeySet()).add(key);
            }
        }
        if (LIVE.isEmpty()) return;
        for (LiveState state : LIVE.values()) {
            Task task = state.task;
            if (task.type != Type.REGENERATE) continue;
            if (dimension != null && !task.dimension.equals(dimension)) continue;
            if (FGACompat.chunkX(pos) >= task.minChunkX && FGACompat.chunkX(pos) <= task.maxChunkX
                    && FGACompat.chunkZ(pos) >= task.minChunkZ && FGACompat.chunkZ(pos) <= task.maxChunkZ) state.regenerated.add(key);
        }
    }

    /** Dimension a chunk is generated in, or null when the chunk does not expose it. */
    private static String dimensionOf(net.minecraft.world.level.chunk.ChunkAccess chunk) {
        //#if MC >= 1.21 && MC <= 26.3
        Object accessor = ((carpet.fga.mixin.ChunkAccessLevelAccessor) chunk).carpetFga$levelHeightAccessor();
        return accessor instanceof ServerLevel level ? level.dimension().location().toString() : null;
        //#else
        //$$ return null;
        //#endif
    }

    /** Tasks only live for the current run: a restart starts with an empty list. */
    public static synchronized void beforeWorldLoad(MinecraftServer server) {
        clearMemory();
        worldRoot = server.getWorldPath(LevelResource.ROOT);
    }

    public static synchronized void onServerLoaded(MinecraftServer server) {
        // Nothing to resume: tasks are not persisted and no longer wait for a restart.
    }

    private static final class LiveState {
        final Task task;
        final Path backup;
        /** Chunks not handed to the chunk pipeline yet. */
        final Set<Long> remaining = new HashSet<>();
        /** Chunks currently ticketed and still generating or loading. */
        final Set<Long> ticketed = new LinkedHashSet<>();
        /** Chunks the load hook really generated again; written from chunk worker threads. */
        final Set<Long> regenerated = ConcurrentHashMap.newKeySet();
        /** Chunks of this run that are not finished yet, so their loads must not read stored data.
         * Read from chunk worker threads, written by the run. */
        final Set<Long> pending = ConcurrentHashMap.newKeySet();
        /** Chunks whose ticket did not regenerate anything, and the tick they may be tried again. */
        final Map<Long, Integer> retryAfter = new HashMap<>();
        /** Ticks this run has been alive, used to space out retries. */
        int ticks;
        /** Chunks that are still in memory right now, so they cannot be regenerated yet. */
        int loadedNow;
        /** Region files already copied into the backup folder. */
        final Set<String> copied = new HashSet<>();
        /** Progress bar shown to the player who started the task. */
        net.minecraft.server.level.ServerBossEvent bossBar;
        ServerPlayer owner;
        final long startedAtNanos = System.nanoTime();
        int ticksSinceReport;

        LiveState(Task task, Path backup) {
            this.task = task;
            this.backup = backup;
        }
    }

    /**
     * Applies a confirmed task right away instead of at the next restart. Every chunk of the task is
     * loaded as a fresh empty chunk and generated from scratch (see
     * {@link #shouldRegenerateFromScratch}), so chunks that are in memory right now are waited for
     * and reported instead of being force unloaded.
     */
    //#if MC == 26.3
    //$$ private static Task confirmedTask(UUID id) throws IOException {
    //#else
    public static synchronized Task run(UUID id) throws IOException {
    //#endif
        ensureWritable();
        Task task = TASKS.stream().filter(t -> t.id.equals(id)).findFirst().orElse(null);
        if (task == null) throw new IllegalArgumentException("task not found / 任务不存在");
        if (LIVE.containsKey(id)) throw new IllegalArgumentException("task is already running / 任务正在执行");
        if (task.status != Status.CONFIRMED) {
            throw new IllegalArgumentException("only a confirmed task can run / 只有已确认的任务可以执行");
        }
        //#if MC == 26.3
    //$$     return task;
    //$$ }
    //$$
    //$$ // 2026-12-06T16:26+08:00 重构：仅在状态切换时持有管理器锁，维度刷盘期间区块工作线程仍可登记重生成结果
    //$$ public static Task run(UUID id) throws IOException {
    //$$     Task task;
    //$$     Task preparing;
    //$$     Path backup;
    //$$     synchronized (TerrainRegenerationManager.class) {
    //$$         task = confirmedTask(id);
    //$$         if (task.type == Type.REGENERATE) return startTask(task, null);
    //$$         preparing = task.withStatus(Status.PREPARED, null);
    //$$         replace(preparing);
    //$$         backup = CLEAR_RETRY_BACKUPS.get(id);
    //$$     }
    //$$     try {
    //$$         if (backup == null) {
    //$$             backup = snapshotClear(task);
    //$$         } else if (!Files.isDirectory(backup)) {
    //$$             throw new IOException("original backup unavailable / 原备份不可用: " + backup);
    //$$         }
    //$$     } catch (IOException | RuntimeException failure) {
    //$$         synchronized (TerrainRegenerationManager.class) {
    //$$             if (TASKS.contains(preparing)) replace(task.withStatus(Status.FAILED, failure.toString()));
    //$$         }
    //$$         throw failure;
    //$$     }
    //$$     synchronized (TerrainRegenerationManager.class) {
    //$$         if (!TASKS.contains(preparing)) throw new IOException("task no longer prepared / 任务已结束");
    //$$         return startTask(task, backup);
    //$$     }
    //$$ }
    //$$
    //$$ private static Task startTask(Task task, Path backup) throws IOException {
    //$$     UUID id = task.id;
        //#endif
        if (task.type == Type.REGENERATE) {
            // Lazy mode: only mark the chunks. They generate from scratch the next time they are loaded,
            // which is the same generation a player triggers by walking in, so nothing is loaded or
            // generated by the server here and no chunk data has to be deleted: the load hook answers
            // those loads with a fresh empty chunk instead of the stored one.
            Set<Long> marks = REGENERATE_ON_LOAD.computeIfAbsent(task.dimension, key -> ConcurrentHashMap.newKeySet());
            forEachChunk(task, pos -> marks.add(chunkKey(pos)));
            Task marked = task.withStatus(Status.COMPLETE, null);
            replace(marked);
            save();
            ServerPlayer owner = onlineCreator(CarpetServer.minecraft_server, task.creator);
            if (owner != null) {
                owner.sendSystemMessage(FGAText.text("carpet.fga.terrain_regeneration.marked", marked.chunks()));
            }
            LOGGER.info("Terrain task {} marked {} chunks in {} to regenerate when they are loaded",
                    shortId(task.id), marked.chunks(), task.dimension);
            return marked;
        }
        //#if MC < 26.3
        Path backup = worldRoot.resolve("config/carpetfgaaddition/terrain-regeneration-backups")
                .resolve(LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")))
                .resolve(task.id.toString());
        Files.createDirectories(backup);
        //#endif
        LiveState state = new LiveState(task, backup);
        if (task.type == Type.CLEAR) {
            // Clearing also touches the fluid border just outside the box, so those chunks load too.
            forEachClearAffectedChunk(task, pos -> state.remaining.add(chunkKey(pos)));
        } else {
            forEachChunk(task, pos -> state.remaining.add(chunkKey(pos)));
        }
        state.pending.addAll(state.remaining);
        LIVE.put(id, state);
        state.owner = onlineCreator(CarpetServer.minecraft_server, task.creator);
        state.bossBar =
                //#if MC >= 26.1.2
                //$$ new net.minecraft.server.level.ServerBossEvent(task.id,
                //#else
                new net.minecraft.server.level.ServerBossEvent(
                //#endif
                        Component.literal(bossTitle(task)), net.minecraft.world.BossEvent.BossBarColor.GREEN,
                        net.minecraft.world.BossEvent.BossBarOverlay.PROGRESS);
        if (state.owner != null) {
            state.bossBar.addPlayer(state.owner);
            state.owner.sendSystemMessage(FGAText.text("carpet.fga.terrain_regeneration.started", shortId(task.id)));
        }
        replace(task.withStatus(Status.RUNNING, null));
        save();
        return task;
    }

    /** Advances every live run; called from the server tick. */
    public static synchronized void tick(MinecraftServer server) {
        tickCleanupAfterLoad(server);
        if (LIVE.isEmpty()) return;
        for (LiveState state : LIVE.values()) {
            state.ticks++;
            ServerLevel level = level(server, state.task.dimension);
            if (level == null) {
                finishLive(server, state, Status.FAILED, "dimension is not loaded");
                LIVE.remove(state.task.id);
                continue;
            }
            try {
                updateBossBar(state);
                boolean done = state.task.type == Type.CLEAR ? tickClear(level, state) : tickRegenerate(level, state);
                if (done) {
                    finishLive(server, state, Status.COMPLETE, null);
                    LIVE.remove(state.task.id);
                }
            } catch (Exception exception) {
                LOGGER.error("Terrain task {} failed while running live", state.task.id, exception);
                finishLive(server, state, Status.FAILED, exception.toString());
                LIVE.remove(state.task.id);
            }
        }
    }

    /** Removes the floating mushrooms of the chunks the load hook generated again. */
    /** Clears the mark of a chunk the load hook generated again once it is complete. */
    private static void tickCleanupAfterLoad(MinecraftServer server) {
        if (CLEANUP_AFTER_LOAD.isEmpty()) return;
        for (Map.Entry<String, Set<Long>> entry : CLEANUP_AFTER_LOAD.entrySet()) {
            ServerLevel level = level(server, entry.getKey());
            if (level == null) continue;
            Iterator<Long> iterator = entry.getValue().iterator();
            while (iterator.hasNext()) {
                long key = iterator.next();
                ChunkPos pos = unpackChunk(key);
                if (level.getChunkSource().getChunkNow(FGACompat.chunkX(pos), FGACompat.chunkZ(pos)) == null) continue;
                // The chunk is complete, so its mark has done its job and the next load may read the
                // generated terrain instead of generating it again.
                Set<Long> marks = REGENERATE_ON_LOAD.get(entry.getKey());
                if (marks != null) marks.remove(key);
                iterator.remove();
            }
        }
    }

    private static void addLiveTicket(ServerLevel level, ChunkPos pos) {
        //#if MC >= 1.21.5
        //$$ level.getChunkSource().addTicketWithRadius(LIVE_TICKET, pos, 0);
        //#else
        level.getChunkSource().addRegionTicket(LIVE_TICKET, pos, 0, pos);
        //#endif
    }

    private static void removeLiveTicket(ServerLevel level, ChunkPos pos) {
        //#if MC >= 1.21.5
        //$$ level.getChunkSource().removeTicketWithRadius(LIVE_TICKET, pos, 0);
        //#else
        level.getChunkSource().removeRegionTicket(LIVE_TICKET, pos, 0, pos);
        //#endif
    }

    private static boolean tickRegenerate(ServerLevel level, LiveState state) throws IOException {
        state.loadedNow = 0;
        int budget = Math.min(LIVE_TICKETS_PER_TICK, LIVE_IN_FLIGHT - state.ticketed.size());
        Iterator<Long> iterator = state.remaining.iterator();
        while (iterator.hasNext() && budget > 0) {
            long key = iterator.next();
            ChunkPos pos = unpackChunk(key);
            Integer retryAt = state.retryAfter.get(key);
            if (retryAt != null && state.ticks < retryAt) continue;
            if (level.getChunkSource().getChunkNow(FGACompat.chunkX(pos), FGACompat.chunkZ(pos)) != null) {
                // Still in memory: wait for it to unload instead of touching it. Deleting its
                // data now would be undone by the save on unload, and forcing the unload by hand
                // broke vanilla's chunk bookkeeping and crashed the world tick.
                state.loadedNow++;
                continue;
            }
            state.retryAfter.remove(key);
            prepareChunkData(state, pos);
            addLiveTicket(level, pos);
            state.ticketed.add(key);
            iterator.remove();
            budget--;
        }
        releaseGenerated(level, state);
        return state.remaining.isEmpty() && state.ticketed.isEmpty();
    }

    private static boolean tickClear(ServerLevel level, LiveState state) throws IOException {
        state.loadedNow = 0;
        int cleared = 0;
        int budget = Math.min(LIVE_TICKETS_PER_TICK, LIVE_IN_FLIGHT - state.ticketed.size());
        Iterator<Long> iterator = state.remaining.iterator();
        while (iterator.hasNext() && budget > 0) {
            long key = iterator.next();
            ChunkPos pos = unpackChunk(key);
            addLiveTicket(level, pos);
            state.ticketed.add(key);
            iterator.remove();
            budget--;
        }
        Iterator<Long> tickets = state.ticketed.iterator();
        while (tickets.hasNext() && cleared < LIVE_CLEAR_PER_TICK) {
            long key = tickets.next();
            ChunkPos pos = unpackChunk(key);
            LevelChunk chunk = level.getChunkSource().getChunkNow(FGACompat.chunkX(pos), FGACompat.chunkZ(pos));
            if (chunk == null) continue;
            if (isTaskChunk(state.task, pos)) {
                //#if MC < 26.3
                backupChunkFiles(state, pos);
                //#endif
                clearEntireChunk(chunk, level);
                clearChunkPoi(level, pos);
                removeEntities(level, pos);
                cleared++;
            }
            removeLiveTicket(level, pos);
            tickets.remove();
        }
        if (state.remaining.isEmpty() && state.ticketed.isEmpty()) {
            clearBoundaryFluids(level, state.task);
            level.getChunkSource().save(true);
            return true;
        }
        return false;
    }

    private static void releaseGenerated(ServerLevel level, LiveState state) {
        Iterator<Long> tickets = state.ticketed.iterator();
        while (tickets.hasNext()) {
            long key = tickets.next();
            ChunkPos pos = unpackChunk(key);
            if (level.getChunkSource().getChunkNow(FGACompat.chunkX(pos), FGACompat.chunkZ(pos)) == null) continue;
            removeLiveTicket(level, pos);
            tickets.remove();
            if (state.regenerated.remove(key)) {
                state.pending.remove(key);
                continue;
            }
            // The ticket brought back the chunk that was already in memory instead of generating it
            // again: vanilla keeps unloading chunks in a queue and revives them from there when a new
            // ticket arrives, so the old data is reused without any load. Let the unload finish and
            // try again, which this time goes through the load hook and regenerates the chunk.
            state.remaining.add(key);
            state.retryAfter.put(key, state.ticks + REGENERATE_RETRY_TICKS);
        }
    }


    
    
    
    private static boolean isTaskChunk(Task task, ChunkPos pos) {
        return FGACompat.chunkX(pos) >= task.minChunkX && FGACompat.chunkX(pos) <= task.maxChunkX
                && FGACompat.chunkZ(pos) >= task.minChunkZ && FGACompat.chunkZ(pos) <= task.maxChunkZ;
    }

    private static void removeEntities(ServerLevel level, ChunkPos pos) {
        net.minecraft.world.phys.AABB box = new net.minecraft.world.phys.AABB(
                pos.getMinBlockX(), level.getMinBuildHeight(), pos.getMinBlockZ(),
                pos.getMaxBlockX() + 1.0D, level.getMaxBuildHeight(), pos.getMaxBlockZ() + 1.0D);
        for (var entity : level.getEntities((net.minecraft.world.entity.Entity) null, box, e -> true)) {
            if (!(entity instanceof net.minecraft.server.level.ServerPlayer)) entity.discard();
        }
    }

    //#if MC == 26.3
    //$$ private static final java.util.regex.Pattern EXTERNAL_CHUNK_FILE =
    //$$         java.util.regex.Pattern.compile("c\\.(-?[0-9]{1,10})\\.(-?[0-9]{1,10})\\.mcc");
    //$$
    //$$ // 2026-12-06T16:26+08:00 重构：将维度的区块、实体和 POI 刷盘，所有文件复制完成后才发布该次备份
    //$$ private static Path snapshotClear(Task task) throws IOException {
    //$$     MinecraftServer server = serverOrNull();
    //$$     ServerLevel level = server == null ? null : level(server, task.dimension);
    //$$     if (level == null) throw new IOException("dimension is not loaded / 维度未加载: " + task.dimension);
    //$$     level.save(null, true, false);
    //$$     Path dimension = DimensionType.getStorageFolder(level.dimension(), worldRoot);
    //$$     Path backup = worldRoot.resolve("config/carpetfgaaddition/terrain-regeneration-backups")
    //$$             .resolve(LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")))
    //$$             .resolve(task.id.toString());
    //$$     Path parent = Files.createDirectories(backup.getParent());
    //$$     if (!Files.notExists(backup)) throw new FileAlreadyExistsException(backup.toString());
    //$$     Path staging = Files.createTempDirectory(parent, ".partial-");
    //$$     try {
    //$$         int padding = Math.ceilDiv(FLUID_BORDER, SectionPos.SECTION_SIZE);
    //$$         ChunkPos first = new ChunkPos(task.minChunkX - padding, task.minChunkZ - padding);
    //$$         ChunkPos last = new ChunkPos(task.maxChunkX + padding, task.maxChunkZ + padding);
    //$$         for (String type : List.of("region", "entities", "poi")) {
    //$$             Path source = dimension.resolve(type);
    //$$             if (!Files.notExists(source)) copyClearRegions(source, staging.resolve(type), first, last);
    //$$         }
    //$$         return Files.move(staging, backup, StandardCopyOption.ATOMIC_MOVE);
    //$$     } catch (IOException | RuntimeException failure) {
    //$$         try {
    //$$             org.apache.commons.io.file.PathUtils.deleteDirectory(staging);
    //$$         } catch (IOException cleanup) {
    //$$             failure.addSuppressed(cleanup);
    //$$         }
    //$$         throw failure;
    //$$     }
    //$$ }
    //$$
    //$$ // 2026-12-06T16:26+08:00 重构：逐个复制受影响的 Region，每个目录只扫描一次外置数据，保留同 Region 范围外的区块
    //$$ private static void copyClearRegions(Path source, Path target, ChunkPos first, ChunkPos last) throws IOException {
    //$$     if (!Files.isDirectory(source)) throw new IOException("unreadable region directory / 无法读取区域目录: " + source);
    //$$     Set<String> regions = new HashSet<>();
    //$$     for (int x = first.getRegionX(); x <= last.getRegionX(); x++) {
    //$$         for (int z = first.getRegionZ(); z <= last.getRegionZ(); z++) {
    //$$             String name = "r." + x + "." + z + ".mca";
    //$$             Path file = source.resolve(name);
    //$$             if (Files.notExists(file)) continue;
    //$$             if (regions.isEmpty()) Files.createDirectory(target);
    //$$             copyClearFile(file, target);
    //$$             regions.add(name);
    //$$         }
    //$$     }
    //$$     if (regions.isEmpty()) return;
    //$$     try (DirectoryStream<Path> files = Files.newDirectoryStream(source, "c.*.*.mcc")) {
    //$$         for (Path file : files) {
    //$$             var match = EXTERNAL_CHUNK_FILE.matcher(file.getFileName().toString());
    //$$             if (!match.matches()) continue;
    //$$             long x = Math.floorDiv(Long.parseLong(match.group(1)), ChunkPos.REGION_SIZE);
    //$$             long z = Math.floorDiv(Long.parseLong(match.group(2)), ChunkPos.REGION_SIZE);
    //$$             if (regions.contains("r." + x + "." + z + ".mca")) copyClearFile(file, target);
    //$$         }
    //$$     }
    //$$ }
    //$$
    //$$ private static void copyClearFile(Path file, Path target) throws IOException {
    //$$     if (!Files.isRegularFile(file)) throw new IOException("unreadable region data / 无法读取区域文件: " + file);
    //$$     Files.copy(file, target.resolve(file.getFileName()), StandardCopyOption.COPY_ATTRIBUTES);
    //$$ }
    //#else
    /** Copies the stored data of one chunk into the live run's backup folder, without deleting it. */
    private static void backupChunkFiles(LiveState state, ChunkPos pos) throws IOException {
        ResourceKey<Level> key = ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION,
                //#if MC >= 1.21
                ResourceLocation.parse(state.task.dimension));
                //#else
                //$$ new ResourceLocation(state.task.dimension));
                //#endif
        Path dimensionPath = DimensionType.getStorageFolder(key, worldRoot);
        for (String type : List.of("region", "entities", "poi")) {
            Path folder = dimensionPath.resolve(type);
            if (!Files.isDirectory(folder)) continue;
            Path region = regionFile(folder, pos);
            if (!Files.isRegularFile(region)) continue;
            copyRegionFile(folder, type, pos, state.backup, state.copied);
        }
    }

    //#endif

    /** Drops every point of interest of one chunk, so a cleared area keeps no stale village data. */
    private static void clearChunkPoi(ServerLevel level, ChunkPos pos) {
        var poiManager = level.getPoiManager();
        List<BlockPos> points = poiManager
                .getInChunk(type -> true, pos, net.minecraft.world.entity.ai.village.poi.PoiManager.Occupancy.ANY)
                .map(net.minecraft.world.entity.ai.village.poi.PoiRecord::getPos)
                .toList();
        for (BlockPos point : points) poiManager.remove(point);
    }

    /** Backs up and clears the stored data of one chunk so the next load regenerates it. */
    private static void prepareChunkData(LiveState state, ChunkPos pos) throws IOException {
        ResourceKey<Level> key = ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION,
                //#if MC >= 1.21
                ResourceLocation.parse(state.task.dimension));
                //#else
                //$$ new ResourceLocation(state.task.dimension));
                //#endif
        Path dimensionPath = DimensionType.getStorageFolder(key, worldRoot);
        for (String type : List.of("region", "entities", "poi")) {
            Path folder = dimensionPath.resolve(type);
            if (!Files.isDirectory(folder)) continue;
            Path region = regionFile(folder, pos);
            if (!Files.isRegularFile(region)) continue;
            copyRegionFile(folder, type, pos, state.backup, state.copied);
            //#if MC >= 1.21 && MC <= 26.2
            // The stored region data stays untouched: the load is answered with a fresh empty chunk
            // instead (ChunkMapRegenerationMixin), which is what forces a real regeneration. Clearing
            // the region file here would fight the server's own cached region header, and any write
            // through that copy puts the cleared entries back.
            if (type.equals("region")) continue;
            //#endif
            try (net.minecraft.world.level.chunk.storage.RegionFile file =
                         new net.minecraft.world.level.chunk.storage.RegionFile(
                                 //#if MC >= 1.21
                                 new net.minecraft.world.level.chunk.storage.RegionStorageInfo("fga", key, type),
                                 //#endif
                                 region, folder, false)) {
                file.clear(pos);
            }
        }
    }

    private static MinecraftServer serverOrNull() {
        return CarpetServer.minecraft_server;
    }

    private static String shortId(UUID id) {
        return id.toString().substring(0, 8);
    }

    private static String bossTitle(Task task) {
        return "地形任务 " + shortId(task.id) + " / terrain task";
    }

    /** The player who created the task, when they are still online. */
    private static ServerPlayer onlineCreator(MinecraftServer server, String name) {
        if (server == null || name == null) return null;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player.getGameProfile().getName().equalsIgnoreCase(name)) return player;
        }
        return null;
    }

    /** Progress bar plus a chat line every five seconds, so the executor can follow the task. */
    private static void updateBossBar(LiveState state) {
        int total = (int) state.task.chunks();
        int done = total - state.remaining.size() - state.ticketed.size();
        int percent = total <= 0 ? 100 : done * 100 / total;
        if (state.bossBar != null) {
            state.bossBar.setProgress(total <= 0 ? 1.0F : Math.min(1.0F, (float) done / total));
            state.bossBar.setName(Component.literal(bossTitle(state.task) + "  " + done + "/" + total + " (" + percent + "%)"));
        }
        if (state.owner == null || state.owner.isRemoved()) return;
        if (state.ticksSinceReport++ % 100 != 0) return;
        long seconds = Math.max(1L, (System.nanoTime() - state.startedAtNanos) / 1_000_000_000L);
        if (state.loadedNow > 0) {
            // Waiting on chunks that are still in memory: tell the executor how to unblock it.
            state.owner.sendSystemMessage(FGAText.text("carpet.fga.terrain_regeneration.leave_area",
                    state.loadedNow));
        }
        state.owner.sendSystemMessage(FGAText.text("carpet.fga.terrain_regeneration.progress",
                shortId(state.task.id), done, total, percent, seconds / 60L, seconds % 60L));
    }

    private static void finishLive(MinecraftServer server, LiveState state, Status status, String error) {
        //#if MC == 26.3
        //$$ ServerLevel level = server == null ? null : level(server, state.task.dimension);
        //#else
        ServerLevel level = level(server, state.task.dimension);
        //#endif
        if (level != null) {
            for (long key : state.ticketed) {
                ChunkPos pos = unpackChunk(key);
                removeLiveTicket(level, pos);
            }
        }
        state.ticketed.clear();
        long seconds = Math.max(1L, (System.nanoTime() - state.startedAtNanos) / 1_000_000_000L);
        if (state.bossBar != null) {
            state.bossBar.setProgress(1.0F);
            state.bossBar.removeAllPlayers();
            state.bossBar = null;
        }
        if (state.owner != null && !state.owner.isRemoved() && state.loadedNow > 0) {
            state.owner.sendSystemMessage(FGAText.text("carpet.fga.terrain_regeneration.skipped_loaded",
                    state.loadedNow));
        }
        //#if MC == 26.3
        //$$ if (status != Status.CANCELLED && state.owner != null && !state.owner.isRemoved()) {
        //#else
        if (state.owner != null && !state.owner.isRemoved()) {
        //#endif
            state.owner.sendSystemMessage(FGAText.text(
                    status == Status.COMPLETE
                            ? "carpet.fga.terrain_regeneration.complete"
                            : "carpet.fga.terrain_regeneration.failed_done",
                    shortId(state.task.id), state.task.chunks(), seconds / 60L, seconds % 60L));
        }
        LOGGER.info("Terrain task {} {}: {} chunks [{}]..[{}] dim={}, {} still loaded, {} s",
                shortId(state.task.id), status, state.task.chunks(),
                state.task.minChunkX + "," + state.task.minChunkZ,
                state.task.maxChunkX + "," + state.task.maxChunkZ,
                state.task.dimension, state.loadedNow, seconds);
        //#if MC == 26.3
        //$$ if (state.task.type == Type.CLEAR && status == Status.FAILED) {
        //$$     CLEAR_RETRY_BACKUPS.put(state.task.id, state.backup);
        //$$ } else {
        //$$     CLEAR_RETRY_BACKUPS.remove(state.task.id);
        //$$ }
        //#endif
        replace(state.task.withStatus(status, error));
        markSources(state.task.sources, status, error);
        try { save(); } catch (IOException exception) { LOGGER.error("Failed to save terrain task result", exception); }
    }

    private static void replace(Task task) {
        for (int i = 0; i < TASKS.size(); i++) {
            if (TASKS.get(i).id.equals(task.id)) { TASKS.set(i, task); return; }
        }
        TASKS.add(task);
    }

    private static long chunkKey(ChunkPos pos) {
        //#if MC >= 26.1.2
        //$$ return pos.pack();
        //#else
        return pos.toLong();
        //#endif
    }

    private static ChunkPos unpackChunk(long key) {
        //#if MC >= 26.1.2
        //$$ return new ChunkPos(ChunkPos.getX(key), ChunkPos.getZ(key));
        //#else
        return new ChunkPos(key);
        //#endif
    }

    public static synchronized Task draft(Type type, ResourceLocation dimension, int minX, int minZ, int maxX, int maxZ,
                                          String creator) throws IOException {
        ensureWritable();
        int minChunkX = Math.floorDiv(Math.min(minX, maxX), 16);
        int maxChunkX = Math.floorDiv(Math.max(minX, maxX), 16);
        int minChunkZ = Math.floorDiv(Math.min(minZ, maxZ), 16);
        int maxChunkZ = Math.floorDiv(Math.max(minZ, maxZ), 16);
        if (spanExceedsLimit(minChunkX, minChunkZ, maxChunkX, maxChunkZ)) {
            throw new IllegalArgumentException(CHUNK_LIMIT_MESSAGE);
        }
        Task task = new Task(UUID.randomUUID(), type, dimension.toString(), minChunkX, minChunkZ, maxChunkX, maxChunkZ,
                Status.DRAFT, creator, System.currentTimeMillis(), List.of(), null);
        DRAFTS.put(task.id, task);
        save();
        return task;
    }

    public static synchronized Task confirm(UUID id) throws IOException {
        ensureWritable();
        Task draft = DRAFTS.remove(id);
        if (draft == null) throw new IllegalArgumentException("draft not found / 未找到草稿");
        if (draft.exceedsLimit()) {
            DRAFTS.put(id, draft);
            throw new IllegalArgumentException(CHUNK_LIMIT_MESSAGE);
        }
        Task confirmed = draft.withStatus(Status.CONFIRMED, null);
        TASKS.add(confirmed);
        save();
        return confirmed;
    }

    //#if MC == 26.3
    //$$ enum Cancellation { RUNNING, PENDING, NOT_FOUND }
    //$$
    //$$ public static boolean cancel(UUID id) throws IOException {
    //$$     return cancel(id, null) != Cancellation.NOT_FOUND;
    //$$ }
    //$$
    //$$ // 2026-12-06T16:33+08:00 重构：取消运行中的任务统一释放区块票和进度条，并按实际命令接收者通知在线创建者
    //$$ static synchronized Cancellation cancel(UUID id, net.minecraft.commands.CommandSourceStack source) throws IOException {
    //$$     LiveState live = LIVE.remove(id);
    //$$     if (live != null) {
    //$$         MinecraftServer server = serverOrNull();
    //$$         finishLive(server, live, Status.CANCELLED, null);
    //$$         ServerPlayer owner = onlineCreator(server, live.task.creator);
    //$$         // Vanilla withSource returns the original stack when this player already receives its command output.
    //$$         if (owner != null && (source == null || source.withSource(owner.commandSource()) != source)) {
    //$$             owner.sendSystemMessage(FGAText.text("carpet.fga.terrain_regeneration.message.cancelled"));
    //$$         }
    //$$         return Cancellation.RUNNING;
    //$$     }
    //#else
    public static synchronized boolean cancel(UUID id) throws IOException {
        LiveState live = LIVE.remove(id);
        if (live != null) {
            MinecraftServer server = CarpetServer.minecraft_server;
            if (server != null) finishLive(server, live, Status.CANCELLED, null);
        }
    //#endif
        ensureWritable();
        boolean removed = DRAFTS.remove(id) != null;
        removed |= TASKS.removeIf(task -> task.id.equals(id)
                && (task.status == Status.CONFIRMED || task.status == Status.DRAFT));
        if (removed) save();
        //#if MC == 26.3
        //$$ return removed ? Cancellation.PENDING : Cancellation.NOT_FOUND;
        //#else
        return removed;
        //#endif
    }

    /** Puts a failed task back to confirmed so it can run again from its existing backup. */
    public static synchronized Task retry(UUID id) throws IOException {
        ensureWritable();
        for (int i = 0; i < TASKS.size(); i++) {
            Task task = TASKS.get(i);
            if (task.id.equals(id) && task.status == Status.FAILED) {
                Task retried = task.withStatus(Status.CONFIRMED, null);
                TASKS.set(i, retried);
                save();
                return retried;
            }
        }
        throw new IllegalArgumentException("failed task not found / 未找到失败任务");
    }

    /** Progress of a live run: cleared/generated chunks, chunks in flight, chunks still in memory. */
    public static synchronized int[] liveProgress(UUID id) {
        LiveState state = LIVE.get(id);
        if (state == null) return null;
        int total = (int) state.task.chunks();
        return new int[]{total - state.remaining.size() - state.ticketed.size(), total,
                state.ticketed.size(), state.loadedNow};
    }

    public static synchronized List<Task> tasks() {
        List<Task> result = new ArrayList<>(DRAFTS.values());
        result.addAll(TASKS);
        return List.copyOf(result);
    }

    public static synchronized void clear() { clearMemory(); }

    private static void regenerate(ServerLevel level, Task task, Set<Long> processed) {
        forEachChunk(task, pos -> {
            if (processed.add(
                    //#if MC >= 26.1.2
                    //$$ pos.pack()
                    //#else
                    pos.toLong()
                    //#endif
            )) level.getChunk(
                    //#if MC >= 26.1.2
                    //$$ pos.x(), pos.z(),
                    //#else
                    pos.x, pos.z,
                    //#endif
                    ChunkStatus.FULL, true);
        });
        level.getChunkSource().save(true);
    }

    private static void clear(ServerLevel level, Task task, Set<Long> processed) {
        forEachChunk(task, pos -> {
            if (!processed.add(
                    //#if MC >= 26.1.2
                    //$$ pos.pack()
                    //#else
                    pos.toLong()
                    //#endif
            )) return;
            LevelChunk chunk = level.getChunk(
                    //#if MC >= 26.1.2
                    //$$ pos.x(), pos.z()
                    //#else
                    pos.x, pos.z
                    //#endif
            );
            clearEntireChunk(chunk, level);
        });
        clearBoundaryFluids(level, task);
        level.getChunkSource().save(true);
    }

    private static boolean spanExceedsLimit(int minChunkX, int minChunkZ, int maxChunkX, int maxChunkZ) {
        long spanX = (long) maxChunkX - minChunkX + 1;
        long spanZ = (long) maxChunkZ - minChunkZ + 1;
        return spanX <= 0 || spanZ <= 0 || spanX * spanZ > MAX_TASK_CHUNKS;
    }

    private static void clearBoundaryFluids(ServerLevel level, Task task) {
        int minX = task.minBlockX();
        int maxX = task.maxBlockX();
        int minZ = task.minBlockZ();
        int maxZ = task.maxBlockZ();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = level.getMinBuildHeight(); y < level.getMaxBuildHeight(); y++) {
            // Walk only the border ring: two full-width z strips plus two x strips
            // inside the task area, instead of scanning the whole padded rectangle.
            for (int z = minZ - FLUID_BORDER; z < minZ; z++) {
                for (int x = minX - FLUID_BORDER; x <= maxX + FLUID_BORDER; x++) clearFluidAt(level, pos.set(x, y, z));
            }
            for (int z = maxZ + 1; z <= maxZ + FLUID_BORDER; z++) {
                for (int x = minX - FLUID_BORDER; x <= maxX + FLUID_BORDER; x++) clearFluidAt(level, pos.set(x, y, z));
            }
            for (int x = minX - FLUID_BORDER; x < minX; x++) {
                for (int z = minZ; z <= maxZ; z++) clearFluidAt(level, pos.set(x, y, z));
            }
            for (int x = maxX + 1; x <= maxX + FLUID_BORDER; x++) {
                for (int z = minZ; z <= maxZ; z++) clearFluidAt(level, pos.set(x, y, z));
            }
        }
    }

    private static void clearFluidAt(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.getFluidState().isEmpty()) return;
        BlockState replacement = state.hasProperty(BlockStateProperties.WATERLOGGED)
                ? state.setValue(BlockStateProperties.WATERLOGGED, false)
                : Blocks.AIR.defaultBlockState();
        level.setBlock(pos, replacement, Block.UPDATE_CLIENTS | Block.UPDATE_SUPPRESS_DROPS);
    }

    private static void clearEntireChunk(LevelChunk chunk, ServerLevel level) {
        for (LevelChunkSection section : chunk.getSections()) {
            forceClearContainer(section.getStates());
            section.recalcBlockCounts();
        }
        chunk.clearAllBlockEntities();
        if (chunk.getBlockTicks() instanceof net.minecraft.world.ticks.LevelChunkTicks<?> ticks) {
            ticks.removeIf(tick -> true);
        }
        if (chunk.getFluidTicks() instanceof net.minecraft.world.ticks.LevelChunkTicks<?> ticks) {
            ticks.removeIf(tick -> true);
        }
        for (var entry : chunk.getHeightmaps()) {
            entry.getValue().setRawData(chunk, entry.getKey(), new long[entry.getValue().getRawData().length]);
        }
        chunk.initializeLightSources();
        //#if MC >= 1.21.3
        //$$ chunk.markUnsaved();
        //#else
        chunk.setUnsaved(true);
        //#endif
        chunk.setLightCorrect(false);
        for (int sectionY = level.getMinSection(); sectionY < level.getMaxSection(); sectionY++) {
            level.getLightEngine().updateSectionStatus(SectionPos.of(chunk.getPos(), sectionY), true);
        }
        level.getLightEngine().setLightEnabled(chunk.getPos(), true);
        level.getLightEngine().propagateLightSources(chunk.getPos());
        syncChunkToPlayers(chunk, level);
    }

    private static void forceClearContainer(PalettedContainer<net.minecraft.world.level.block.state.BlockState> container) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeByte(0);
        buf.writeVarInt(Block.BLOCK_STATE_REGISTRY.getId(Blocks.AIR.defaultBlockState()));
        buf.writeVarInt(0);
        try { container.read(buf); } finally { buf.release(); }
    }

    private static void syncChunkToPlayers(LevelChunk chunk, ServerLevel level) {
        ClientboundLevelChunkWithLightPacket packet = new ClientboundLevelChunkWithLightPacket(
                chunk, level.getLightEngine(), null, null);
        level.getChunkSource().chunkMap.getPlayers(chunk.getPos(), false)
                .forEach(player -> player.connection.send(packet));
    }

    private static void prepareStorage(Task task, Path backup) throws IOException {
        ResourceKey<Level> key = ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION,
                //#if MC >= 1.21
                ResourceLocation.parse(task.dimension));
                //#else
                //$$ new ResourceLocation(task.dimension));
                //#endif
        Path dimensionPath = DimensionType.getStorageFolder(key, worldRoot);
        Files.createDirectories(backup);
        Set<String> copied = new HashSet<>();
        for (String type : List.of("region", "entities", "poi")) {
            Path folder = dimensionPath.resolve(type);
            if (!Files.isDirectory(folder)) continue;
            if (task.type == Type.CLEAR && type.equals("region")) {
                forEachClearAffectedChunk(task, pos -> copyRegionFile(folder, type, pos, backup, copied));
            }
            forEachChunk(task, pos -> {
                try {
                    Path region = regionFile(folder, pos);
                    if (!Files.isRegularFile(region)) return;
                    copyRegionFile(folder, type, pos, backup, copied);
                    if (task.type == Type.CLEAR && type.equals("region")) return;
                    try (net.minecraft.world.level.chunk.storage.RegionFile file =
                                 new net.minecraft.world.level.chunk.storage.RegionFile(
                                         //#if MC >= 1.21
                                         new net.minecraft.world.level.chunk.storage.RegionStorageInfo("fga", key, type),
                                         //#endif
                                         region, folder, false)) {
                        file.clear(pos);
                    }
                } catch (IOException exception) { throw new StorageException(exception); }
            });
        }
    }

    private static void copyRegionFile(Path folder, String type, ChunkPos pos, Path backup, Set<String> copied) {
        try {
            Path region = regionFile(folder, pos);
            if (!Files.isRegularFile(region)) return;
            String keyName = type + "/" + region.getFileName();
            if (!copied.add(keyName)) return;
            Path target = backup.resolve(keyName);
            Files.createDirectories(target.getParent());
            Files.copy(region, target, StandardCopyOption.COPY_ATTRIBUTES);
        } catch (IOException exception) {
            throw new StorageException(exception);
        }
    }

    private static Path regionFile(Path folder, ChunkPos pos) {
        int regionX = Math.floorDiv(
                //#if MC >= 26.1.2
                //$$ pos.x(),
                //#else
                pos.x,
                //#endif
                32);
        int regionZ = Math.floorDiv(
                //#if MC >= 26.1.2
                //$$ pos.z(),
                //#else
                pos.z,
                //#endif
                32);
        return folder.resolve("r." + regionX + "." + regionZ + ".mca");
    }

    private static void forEachClearAffectedChunk(Task task, java.util.function.Consumer<ChunkPos> action) {
        for (int x = task.minChunkX - 1; x <= task.maxChunkX + 1; x++) {
            for (int z = task.minChunkZ - 1; z <= task.maxChunkZ + 1; z++) {
                action.accept(new ChunkPos(x, z));
            }
        }
    }

    private static void markSources(List<UUID> sources, Status status, String error) {
        for (int i = 0; i < TASKS.size(); i++) {
            Task task = TASKS.get(i);
            if (sources.contains(task.id)) TASKS.set(i, task.withStatus(status, error));
        }
    }

    private static ServerLevel level(MinecraftServer server, String id) {
        return server.getLevel(ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION,
                //#if MC >= 1.21
                ResourceLocation.parse(id)));
                //#else
                //$$ new ResourceLocation(id)));
                //#endif
    }

    private static void forEachChunk(Task task, java.util.function.Consumer<ChunkPos> action) {
        try {
            for (int x = task.minChunkX; x <= task.maxChunkX; x++)
                for (int z = task.minChunkZ; z <= task.maxChunkZ; z++) action.accept(new ChunkPos(x, z));
        } catch (StorageException exception) { throw exception; }
    }

    private static void load() {
        TASKS.clear(); DRAFTS.clear(); invalid = false;
        if (!Files.isRegularFile(configPath)) return;
        try {
            JsonObject root = JsonParser.parseString(Files.readString(configPath, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonArray entries = root.has("tasks") ? root.getAsJsonArray("tasks") : new JsonArray();
            for (JsonElement element : entries) {
                Task task = Task.fromJson(element.getAsJsonObject());
                if (task.exceedsLimit()) {
                    if (task.status == Status.DRAFT) continue;
                    task = task.withStatus(Status.FAILED, CHUNK_LIMIT_MESSAGE);
                    LOGGER.error("Terrain task {} covers {} chunks and will not run", task.id, task.chunks());
                }
                if (task.status == Status.DRAFT) DRAFTS.put(task.id, task); else TASKS.add(task);
            }
        } catch (Exception exception) {
            invalid = true;
            LOGGER.error("Invalid terrain regeneration configuration {}; preserving it", configPath, exception);
        }
    }

    /** Tasks are not persisted any more: a restart starts with an empty list. */
    private static void save() throws IOException {
    }

    /** Tasks are not persisted any more, so there is no configuration file to check. */
    private static void ensureWritable() throws IOException {
    }

    private static void clearMemory() {
        // Closed worlds own their tickets; discard every task and player reference before
        // another integrated server can reuse the same dimensions and chunk coordinates.
        for (LiveState state : LIVE.values()) {
            if (state.bossBar != null) state.bossBar.removeAllPlayers();
            state.bossBar = null;
            state.owner = null;
        }
        //#if MC == 26.3
        //$$ CLEAR_RETRY_BACKUPS.clear();
        //#endif
        LIVE.clear();
        REGENERATE_ON_LOAD.clear();
        CLEANUP_AFTER_LOAD.clear();
        TASKS.clear(); DRAFTS.clear(); configPath = null; worldRoot = null;
        invalid = false;
    }

    public enum Type { REGENERATE, CLEAR }
    public enum Status { DRAFT, CONFIRMED, PREPARED, RUNNING, COMPLETE, FAILED, CANCELLED }

    public record Task(UUID id, Type type, String dimension, int minChunkX, int minChunkZ, int maxChunkX, int maxChunkZ,
                       Status status, String creator, long createdAt, List<UUID> sources, String error) {
        long chunks() {
            long spanX = (long) maxChunkX - minChunkX + 1;
            long spanZ = (long) maxChunkZ - minChunkZ + 1;
            return spanX * spanZ;
        }
        boolean exceedsLimit() { return spanExceedsLimit(minChunkX, minChunkZ, maxChunkX, maxChunkZ); }
        int minBlockX() { return minChunkX << 4; } int minBlockZ() { return minChunkZ << 4; }
        int maxBlockX() { return (maxChunkX << 4) + 15; } int maxBlockZ() { return (maxChunkZ << 4) + 15; }
        Task withStatus(Status value, String failure) { return new Task(id,type,dimension,minChunkX,minChunkZ,maxChunkX,maxChunkZ,value,creator,createdAt,sources,failure); }
        Task withSources(List<UUID> value) { return new Task(id,type,dimension,minChunkX,minChunkZ,maxChunkX,maxChunkZ,status,creator,createdAt,value,error); }
        boolean mergeable(Task other) {
            if(type!=other.type||!dimension.equals(other.dimension)||minChunkX>other.maxChunkX+1||maxChunkX+1<other.minChunkX||minChunkZ>other.maxChunkZ+1||maxChunkZ+1<other.minChunkZ)return false;
            if(chunks()+other.chunks()>MAX_TASK_CHUNKS)return false;
            long overlapX=Math.max(0,Math.min(maxChunkX,other.maxChunkX)-Math.max(minChunkX,other.minChunkX)+1L);
            long overlapZ=Math.max(0,Math.min(maxChunkZ,other.maxChunkZ)-Math.max(minChunkZ,other.minChunkZ)+1L);
            long union=chunks()+other.chunks()-overlapX*overlapZ;
            long bound=(long)(Math.max(maxChunkX,other.maxChunkX)-Math.min(minChunkX,other.minChunkX)+1)*(Math.max(maxChunkZ,other.maxChunkZ)-Math.min(minChunkZ,other.minChunkZ)+1L);
            return union==bound;
        }
        Task merge(Task other) { List<UUID> ids=new ArrayList<>(sources);ids.addAll(other.sources);return new Task(id,type,dimension,Math.min(minChunkX,other.minChunkX),Math.min(minChunkZ,other.minChunkZ),Math.max(maxChunkX,other.maxChunkX),Math.max(maxChunkZ,other.maxChunkZ),status,creator,createdAt,List.copyOf(ids),null); }
        JsonObject toJson(){JsonObject o=new JsonObject();o.addProperty("id",id.toString());o.addProperty("type",type.name().toLowerCase());o.addProperty("dimension",dimension);o.addProperty("minChunkX",minChunkX);o.addProperty("minChunkZ",minChunkZ);o.addProperty("maxChunkX",maxChunkX);o.addProperty("maxChunkZ",maxChunkZ);o.addProperty("status",status.name().toLowerCase());o.addProperty("creator",creator);o.addProperty("createdAt",createdAt);if(error!=null)o.addProperty("error",error);return o;}
        static Task fromJson(JsonObject o){return new Task(UUID.fromString(o.get("id").getAsString()),Type.valueOf(o.get("type").getAsString().toUpperCase()),o.get("dimension").getAsString(),o.get("minChunkX").getAsInt(),o.get("minChunkZ").getAsInt(),o.get("maxChunkX").getAsInt(),o.get("maxChunkZ").getAsInt(),Status.valueOf(o.get("status").getAsString().toUpperCase()),o.has("creator")?o.get("creator").getAsString():"unknown",o.has("createdAt")?o.get("createdAt").getAsLong():0,List.of(),o.has("error")?o.get("error").getAsString():null);}
    }

    private static final class StorageException extends RuntimeException { StorageException(IOException cause){super(cause);} }

}
//#endif

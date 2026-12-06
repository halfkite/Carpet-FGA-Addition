//#if MC >= 1.20.1 && MC <= 26.3
package carpet.fga;

import carpet.CarpetSettings;
import carpet.patches.EntityPlayerMPFake;
import com.google.gson.*;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
//#if MC >= 1.21.10
//$$ import net.minecraft.server.players.NameAndId;
//#endif
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
//#if MC >= 1.20.5
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.ItemContainerContents;
//#endif
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.storage.LevelResource;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 1.21.1 fake-player sorter. Worker threads only compute stable target names; all inventory and
 * playerdata mutation stays on the server thread.
 */
public final class FakePlayerItemSortManager {
    private static final String BOX_ROUTE_PREFIX = "@fga:full-box:";
    private static final String MIXED_BOX_ROUTE_KEY = "@fga:mixed-boxes";
    // Inventory access is not thread-safe. Keep only one short commit on the server thread per tick.
    private static final long ALL_REBUILD_INTERVAL_TICKS = 100L;
    private static final int MAIN_SIZE = 36;
    private static final int SOURCE_ARMOR_START = MAIN_SIZE;
    private static final int SOURCE_OFFHAND_SLOT = SOURCE_ARMOR_START + 4;
    private static final int SOURCE_SLOT_COUNT = SOURCE_OFFHAND_SLOT + 1;
    private static final int PRIMARY_HOTBAR_END = 8;
    private static final int PRIMARY_LOOSE_START = 9;
    private static final int SHULKER_SIZE = 27;
    private static final int DEPOT_RESTOCK_AT = 10;
    private static final int DEPOT_TARGET_BOXES = 20;
    private static final int DEPOT_MATERIAL_TARGET = 128;
    private static final int DEPOT_MATERIAL_RESTOCK_AT = 64;
    private static final int OFFHAND_NBT_SLOT = -106;
    private static final long RESTOCK_RETRY_MS = 30_000L;
    private static final long NOTICE_THROTTLE_MS = 10_000L;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Map<UUID, Job> JOBS = new HashMap<>();
    private static final Queue<PlannedMove> READY = new ConcurrentLinkedQueue<>();
    private static final Queue<RebuildRequest> REBUILD_QUEUE = new ArrayDeque<>();
    private static final Map<String, String> ROUTES = new ConcurrentHashMap<>();
    // Never call Minecraft's profile cache lookup from a server tick: it may synchronously query Mojang.
    private static final Map<String, UUID> LOCAL_PROFILE_UUIDS = new ConcurrentHashMap<>();
    // Target names already seeded with a deterministic offline profile in this server session.
    private static final Set<String> SEEDED_SORTER_TARGETS = ConcurrentHashMap.newKeySet();
    //#if MC >= 1.21.1 && MC <= 26.3
    // Carpet FGA profile preloading can finish asynchronously. Keep a single in-flight spawn per name.
    private static final Map<String, Long> PENDING_SORTER_SPAWNS = new HashMap<>();
    private static final long SORTER_SPAWN_RETRY_TICKS = 1_800L;
    //#endif
    private static final Map<String, Set<String>> AUTO_SPAWNED_BY_BATCH = new HashMap<>();
    private static final Set<UUID> AUTO_SPAWNED_DEPOTS = new HashSet<>();
    private static final Set<String> AUTO_SPAWNED_DEPOT_NAMES = ConcurrentHashMap.newKeySet();
    private static final Set<String> DEPOT_CLOSE_AFTER_LOGIN = ConcurrentHashMap.newKeySet();
    private static final Map<String, Long> SORTER_FAKE_NOTICE_NAMES = new ConcurrentHashMap<>();
    private static final Map<String, Long> NOTICE_TIMES = new HashMap<>();
    private static final Set<String> OPEN_TARGET_CLEANUPS = new HashSet<>();
    private static final Map<String, String> CHINESE_TRANSLATIONS = loadChineseTranslations();
    private static final AtomicInteger MISS = new AtomicInteger(), HIT = new AtomicInteger();
    private static volatile ExecutorService workers;
    private static volatile MinecraftServer server;
    private static volatile Path cachePath;
    private static volatile String lastError = "";
    private static volatile long nextDepotRestockAttemptMs = 0L;
    private static volatile String dashboardSnapshot = "{\"items\":[]}";
    private static boolean dashboardRunning;
    private static long dashboardRefreshTicks;
    private static long nextDashboardRefreshTick;
    private static String activeCpuPreset = "";
    private static long nextAllRebuildTick;
    private static boolean dashboardDirty = true;

    private FakePlayerItemSortManager() {}

    private static boolean supportsExtendedFeatures() {
        //#if MC >= 1.21 && MC <= 26.3
        return true;
        //#else
        //$$ return false;
        //#endif
    }

    private static boolean supportsPlayersortRefactor() {
        //#if MC == 26.3
        return true;
        //#else
        //$$ return false;
        //#endif
    }

    public static void enableFromLegacyMigration() {
        FGASettings.fakePlayerItemSort = true;
    }

    private enum MoveKind {
        NORMAL,
        WHOLE_SHULKER,
        SPLIT_SHULKER,
        RAW_SHULKER
    }

    public static void load(MinecraftServer value) {
        server = value;
        loadLocalProfileUuids(value);
        if (!supportsExtendedFeatures()) {
            cachePath = null;
            ROUTES.clear();
            recreateWorkers();
            return;
        }
        Path currentCache = FGAWorldConfigPaths.current(value, "fake-player-item-sort-cache.json");
        Path legacyCache = FGAWorldConfigPaths.legacy(value, "fake-player-item-sort-cache.json");
        try {
            cachePath = FGAWorldConfigPaths.migrate(currentCache, legacyCache, FakePlayerItemSortManager::validCacheFile);
        } catch (IOException exception) {
            cachePath = legacyCache;
        }
        try {
            if (Files.exists(cachePath)) {
                @SuppressWarnings("unchecked")
                Map<String, String> map = GSON.fromJson(Files.readString(cachePath, StandardCharsets.UTF_8), Map.class);
                if (map != null) map.forEach((k, v) -> ROUTES.put(k, v));
            }
        } catch (Exception e) {
            lastError = "cache ignored: " + e.getMessage();
        }
        recreateWorkers();
        if (!supportsPlayersortRefactor() || FakePlayerItemSortConfig.snapshot().dashboard()) refreshDashboardSnapshot(value);
        syncDashboard(value);
    }

    private static boolean validCacheFile(Path candidate) {
        try {
            Map<?, ?> map = GSON.fromJson(Files.readString(candidate, StandardCharsets.UTF_8), Map.class);
            return map == null || map.keySet().stream().allMatch(key -> key instanceof String);
        } catch (Exception exception) {
            return false;
        }
    }

    public static void close() {
        JOBS.clear();
        READY.clear();
        REBUILD_QUEUE.clear();
        AUTO_SPAWNED_BY_BATCH.clear();
        AUTO_SPAWNED_DEPOTS.clear();
        AUTO_SPAWNED_DEPOT_NAMES.clear();
        DEPOT_CLOSE_AFTER_LOGIN.clear();
        SORTER_FAKE_NOTICE_NAMES.clear();
        //#if MC >= 1.21.1 && MC <= 26.3
        PENDING_SORTER_SPAWNS.clear();
        //#endif
        LOCAL_PROFILE_UUIDS.clear();
        SEEDED_SORTER_TARGETS.clear();
        dashboardDirty = true;
        if (workers != null) workers.shutdownNow();
        workers = null;
        if (supportsExtendedFeatures()) FakePlayerItemSortDashboard.stop();
        dashboardRunning = false;
        if (supportsExtendedFeatures()) persistCache();
        server = null;
    }

    public static void recreateWorkers() {
        ExecutorService old = workers;
        FakePlayerItemSortConfig.State config = FakePlayerItemSortConfig.snapshot();
        int cpu = Math.max(1, Runtime.getRuntime().availableProcessors());
        int size;
        if (!supportsExtendedFeatures()) size = 1;
        else if (!supportsPlayersortRefactor()) {
            size = switch (config.cpuThreads()) {
                case "1" -> 1;
                case "2" -> cpu;
                default -> Math.max(1, cpu / 2);
            };
        } else {
            int configuredThreads = Integer.parseInt(config.cpuThreads());
            size = configuredThreads == 0 ? Math.max(1, cpu / 2) : Math.min(configuredThreads, cpu);
        }
        workers = Executors.newFixedThreadPool(size, r -> {
            Thread t = new Thread(r, "carpet-fga-item-sort");
            t.setDaemon(true);
            return t;
        });
        activeCpuPreset = config.cpuThreads();
        if (old != null) {
            // Let already submitted plans finish; cancelling them would strand their pending jobs.
            if (supportsPlayersortRefactor()) old.shutdown(); else old.shutdownNow();
        }
    }

    public static boolean start(ServerPlayer player, boolean continuous, UUID initiator, StringBuilder error) {
        //#if MC >= 1.21 && MC <= 26.3
        if (PlayerPossessionManager.isParticipant(player)) {
            error.append(PlayerPossessionManager.text(player, "busy").getString());
            return false;
        }
        //#endif
        if (!preconditions(error)) return false;
        JOBS.put(player.getUUID(), new Job(player.getUUID(), continuous, initiator));
        return true;
    }

    public static boolean stop(ServerPlayer player) {
        return JOBS.remove(player.getUUID()) != null;
    }

    private static boolean preconditions(StringBuilder error) {
        if (!FGASettings.isFakePlayerItemSortEnabled()) {
            error.append("enable /carpet fakePlayerItemSort true");
            return false;
        }
        if (FGASettings.fakePlayerNameLength < 64) {
            error.append("set /carpet fakePlayerNameLength 64 or higher");
            return false;
        }
        if (!"quickopen".equals(FakePlayerItemSortConfig.snapshot().mode())
                && !"always".equals(FGASettings.fakePlayerProfilePreload)
                && !"adaptive".equals(FGASettings.fakePlayerProfilePreload)) {
            error.append("set /carpet fakePlayerProfilePreload always or adaptive");
            return false;
        }
        if (("chinese".equals(FakePlayerItemSortConfig.snapshot().targetLanguage())
                || "custom".equals(FakePlayerItemSortConfig.snapshot().targetLanguage()))
                && !FGASettings.fgaUnicodeArgumentsSupport) {
            error.append("set /carpet fgaUnicodeArgumentsSupport true for Chinese/custom target names");
            return false;
        }
        return true;
    }

    public static void tick(MinecraftServer value) {
        if (supportsExtendedFeatures()
                && !Objects.equals(activeCpuPreset, FakePlayerItemSortConfig.snapshot().cpuThreads())) recreateWorkers();
        if (supportsExtendedFeatures()) syncDashboard(value);
        dashboardRefreshTicks++;
        SORTER_FAKE_NOTICE_NAMES.entrySet().removeIf(entry -> entry.getValue() != Long.MAX_VALUE
                && entry.getValue() < dashboardRefreshTicks
                && value.getPlayerList().getPlayerByName(entry.getKey()) == null);
        if (!FGASettings.isFakePlayerItemSortEnabled()) {
            JOBS.clear();
            READY.clear();
            REBUILD_QUEUE.clear();
            AUTO_SPAWNED_BY_BATCH.clear();
            closeRoundDepot(value);
            refreshDashboardIfDue(value);
            return;
        }
        int budget = 1;
        while (budget-- > 0) {
            PlannedMove move = READY.poll();
            if (move == null) break;
            if (supportsPlayersortRefactor()) {
                // A stopped/restarted job must never commit an old worker's plan.
                if (JOBS.get(move.source()) != move.owner()) continue;
                try {
                    apply(move);
                } finally {
                    // Keep ownership through queueing and commit. Failed moves also back off:
                    // missing box material/offline targets must not trigger disk I/O every tick.
                    move.owner().pauseUntil(dashboardRefreshTicks + sorterMoveIntervalTicks());
                    move.owner().pending(false);
                }
            } else {
                apply(move);
            }
        }
        RebuildRequest request = supportsExtendedFeatures() ? REBUILD_QUEUE.peek() : null;
        if (request != null && (!request.all() || dashboardRefreshTicks >= nextAllRebuildTick)) {
            REBUILD_QUEUE.poll();
            rebuildRoute(value, request);
            if (request.all()) nextAllRebuildTick = dashboardRefreshTicks + ALL_REBUILD_INTERVAL_TICKS;
        }
        boolean depotJobFinished = false;
        for (Iterator<Job> it = JOBS.values().iterator(); it.hasNext();) {
            Job job = it.next();
            ServerPlayer player = value.getPlayerList().getPlayer(job.player());
            if (!(player instanceof EntityPlayerMPFake)) {
                it.remove();
                continue;
            }
            if (!job.pending() && !job.coolingDown(dashboardRefreshTicks)) plan(player, job);
            if (!job.continuous() && !job.pending() && !hasSortableSourceItems(player, job)) {
                // The depot cleanup job finishing is not the end of its round; finishDepotUse
                // below decides whether the round it serves is over.
                if (job.depotCleanup()) depotJobFinished = true;
                it.remove();
            }
        }
        if (depotJobFinished || !sortingRoundActive()) finishDepotUse(value);
        refreshDashboardIfDue(value);
    }

    private static void syncDashboard(MinecraftServer minecraftServer) {
        boolean enabled = supportsExtendedFeatures() && FGASettings.isFakePlayerItemSortEnabled()
                && FakePlayerItemSortConfig.snapshot().dashboard();
        if (enabled == dashboardRunning) return;
        if (enabled) FakePlayerItemSortDashboard.start(minecraftServer, FakePlayerItemSortConfig.snapshot().dashboardPort());
        else {
            FakePlayerItemSortDashboard.stop();
            if (supportsPlayersortRefactor()) dashboardSnapshot = "{\"items\":[]}";
        }
        if (enabled && !dashboardRunning) markDashboardDirty();
        dashboardRunning = enabled;
    }

    public static int queueRebuild(ServerPlayer source, String displayedItem, UUID initiator, StringBuilder error) {
        if (!isInventoryRebuildEnabled()) {
            error.append("set inventoryRebuild to true or opall with /fakePlayerItemSort");
            return 0;
        }
        List<Map.Entry<String, String>> matches = new ArrayList<>();
        String needle = normalizeLookup(displayedItem);
        for (Map.Entry<String, String> route : ROUTES.entrySet()) {
            if (normalizeLookup(serverDisplayName(route.getKey())).equals(needle)) matches.add(route);
        }
        if (matches.isEmpty()) { error.append("no cached sorter item named ").append(displayedItem); return 0; }
        if (matches.size() > 1) {
            error.append("ambiguous item: ");
            matches.forEach(match -> error.append(serverDisplayName(match.getKey())).append(" [").append(match.getValue()).append("] "));
            return 0;
        }
        Map.Entry<String, String> route = matches.get(0);
        REBUILD_QUEUE.add(new RebuildRequest(route.getKey(), route.getValue(), source.getUUID(), initiator, false));
        return 1;
    }

    public static int queueRebuildAll(ServerPlayer source, UUID initiator, StringBuilder error) {
        if (!isInventoryRebuildEnabled()) {
            error.append("set inventoryRebuild to true or opall with /fakePlayerItemSort");
            return 0;
        }
        List<Map.Entry<String, String>> routes = new ArrayList<>(ROUTES.entrySet());
        routes.sort(Map.Entry.comparingByValue());
        for (Map.Entry<String, String> route : routes) {
            REBUILD_QUEUE.add(new RebuildRequest(route.getKey(), route.getValue(), source.getUUID(), initiator, true));
        }
        return routes.size();
    }

    public static int stopRebuild(ServerPlayer source) {
        if (source == null) return 0;
        int before = REBUILD_QUEUE.size();
        REBUILD_QUEUE.removeIf(request -> source.getUUID().equals(request.source()));
        return before - REBUILD_QUEUE.size();
    }

    public static boolean isInventoryRebuildEnabled() {
        return supportsExtendedFeatures()
                && !"false".equals(FakePlayerItemSortConfig.snapshot().inventoryRebuild());
    }

    public static boolean canRebuildAll(boolean isOp) {
        if (!supportsExtendedFeatures()) return false;
        String value = FakePlayerItemSortConfig.snapshot().inventoryRebuild();
        return "true".equals(value) || ("opall".equals(value) && isOp);
    }

    /** Called by explicit lifecycle and sorter inventory-access paths; never scans inventories in tick(). */
    public static void markDashboardDirty() {
        dashboardDirty = true;
    }

    public static void onSorterPlayerLoggedIn(ServerPlayer player) {
        if (!(player instanceof EntityPlayerMPFake)) return;
        String key = player.getGameProfile().getName().toLowerCase(Locale.ROOT);
        if (SORTER_FAKE_NOTICE_NAMES.containsKey(key)) SORTER_FAKE_NOTICE_NAMES.put(key, Long.MAX_VALUE);
        if (!AUTO_SPAWNED_DEPOT_NAMES.contains(key)) return;
        AUTO_SPAWNED_DEPOTS.add(player.getUUID());
        if (DEPOT_CLOSE_AFTER_LOGIN.contains(key) && server != null) finishDepotUse(server);
    }

    public static void onSorterPlayerLoggedOut(ServerPlayer player) {
        if (!(player instanceof EntityPlayerMPFake)) return;
        String key = player.getGameProfile().getName().toLowerCase(Locale.ROOT);
        //#if MC != 26.3 && MC != 1.21.1
        //$$ SORTER_FAKE_NOTICE_NAMES.remove(key);
        //#endif
        if (AUTO_SPAWNED_DEPOTS.remove(player.getUUID())) {
            AUTO_SPAWNED_DEPOT_NAMES.remove(key);
            DEPOT_CLOSE_AFTER_LOGIN.remove(key);
        }
    }

    public static boolean shouldSuppressSorterFakeNotice(ServerPlayer player) {
        if (!supportsPlayersortRefactor() || !(player instanceof EntityPlayerMPFake)
                || FakePlayerItemSortConfig.snapshot().summonNotices()) return false;
        Long expiry = SORTER_FAKE_NOTICE_NAMES.get(player.getGameProfile().getName().toLowerCase(Locale.ROOT));
        return expiry != null && (expiry == Long.MAX_VALUE || expiry >= dashboardRefreshTicks);
    }

    //#if MC == 1.21.1 || MC == 26.3
    // 2026-12-06T18:04+08:00 重构：断开连接的公告发出后才清理分类标记，仓库假人的清理仍在 Carpet 回调执行
    public static void clearSorterFakeNotice(ServerPlayer player) {
        if (player instanceof EntityPlayerMPFake) {
            SORTER_FAKE_NOTICE_NAMES.remove(PlayerPossessionManager.profileName(player.getGameProfile()).toLowerCase(Locale.ROOT));
        }
    }
    //#endif

    private static void refreshDashboardIfDue(MinecraftServer minecraftServer) {
        if (!dashboardRunning || !dashboardDirty || dashboardRefreshTicks < nextDashboardRefreshTick) return;
        refreshDashboardSnapshot(minecraftServer);
        nextDashboardRefreshTick = dashboardRefreshTicks + 400L;
    }

    // 2026-12-06T17:42+08:00 重构：姓名缓存跟随原版解析器的实际文件，支持嵌套世界、自定义目录和映射后的字段名
    static Path vanillaCacheFile(
            //#if MC >= 1.21.10
            //$$ net.minecraft.server.players.UserNameToIdResolver cache
            //#else
            net.minecraft.server.players.GameProfileCache cache
            //#endif
    ) throws IOException {
        //#if MC >= 1.21.10
        //$$ Class<?> owner = net.minecraft.server.players.CachedUserNameToIdResolver.class;
        //#else
        Class<?> owner = net.minecraft.server.players.GameProfileCache.class;
        //#endif
        if (!owner.isInstance(cache)) throw new IOException("The name resolver has no vanilla backing cache");
        // The vanilla owner declares a single instance File in every supported mapping.
        java.lang.reflect.Field backingFile = null;
        for (var field : owner.getDeclaredFields()) {
            if (field.getType() != File.class || java.lang.reflect.Modifier.isStatic(field.getModifiers())) continue;
            if (backingFile != null) throw new IOException("Ambiguous vanilla name cache file");
            backingFile = field;
        }
        if (backingFile == null || !backingFile.trySetAccessible()) throw new IOException("Cannot access vanilla name cache file");
        try {
            if (backingFile.get(cache) instanceof File file) return file.toPath();
        } catch (IllegalAccessException ex) {
            throw new IOException("Cannot read vanilla name cache file", ex);
        }
        throw new IOException("The vanilla name cache has no backing file");
    }

    private static void loadLocalProfileUuids(MinecraftServer minecraftServer) {
        //#if MC >= 1.21.10
        //$$ var cache = minecraftServer.services().nameToIdCache();
        //#else
        var cache = minecraftServer.getProfileCache();
        //#endif
        try (Reader reader = Files.newBufferedReader(vanillaCacheFile(cache), StandardCharsets.UTF_8)) {
            JsonElement parsed = JsonParser.parseReader(reader);
            if (!parsed.isJsonArray()) return;
            for (JsonElement element : parsed.getAsJsonArray()) {
                if (!element.isJsonObject()) continue;
                JsonObject entry = element.getAsJsonObject();
                if (!entry.has("name") || !entry.has("uuid")) continue;
                try { LOCAL_PROFILE_UUIDS.put(entry.get("name").getAsString().toLowerCase(Locale.ROOT), UUID.fromString(entry.get("uuid").getAsString())); }
                catch (IllegalArgumentException ignored) { }
            }
        } catch (NoSuchFileException ignored) {
            // A fresh server has not written a name cache yet.
        } catch (IOException | RuntimeException ex) {
            org.slf4j.LoggerFactory.getLogger("carpet-fga-addition/playersort")
                    .warn("Cannot read the vanilla name cache; unknown names will use their offline UUID", ex);
        }
    }

    private static boolean hasSortableSourceItems(ServerPlayer player, Job job) {
        for (int i = 0; i < SOURCE_SLOT_COUNT; i++) {
            if (job.depotCleanup() && !isDepotCleanupSlot(i)) continue;
            ItemStack stack = sourceStack(player.getInventory(), i);
            if (isSortableSourceStack(stack) && (!job.depotCleanup() || !isDepotAllowed(stack))) return true;
        }
        return false;
    }

    private static void plan(ServerPlayer player, Job job) {
        for (int slot = 0; slot < SOURCE_SLOT_COUNT; slot++) {
            if (job.depotCleanup() && !isDepotCleanupSlot(slot)) continue;
            ItemStack stack = sourceStack(player.getInventory(), slot);
            // Do not deserialize shulker contents on the server thread. The worker performs the
            // expensive eligibility check and routing from this immutable snapshot.
            if (stack.isEmpty()) continue;
            // Depot cleanup retains only its workbench, logs, shells, and plain empty boxes.
            // Skip those slots here so a retained item cannot starve foreign-item cleanup.
            if (job.depotCleanup() && isDepotAllowed(stack)) continue;
            ItemStack copy = stack.copy();
            job.pending(true);
            int sourceSlot = slot;
            workers.submit(() -> {
                boolean queued = false;
                try {
                    if (!isSortableSourceStack(copy)) return;
                    if (job.depotCleanup() && isDepotAllowed(copy)) return;
                    SourceMove sourceMove = sourceMove(copy);
                    String itemKey = sourceMove.itemKey();
                    if (ROUTES.containsKey(itemKey)) HIT.incrementAndGet(); else MISS.incrementAndGet();
                    String target = route(sourceMove.routeStack(), sourceMove.routeKey(), sourceMove.kind());
                    String batch = batchKey(job.player(), itemKey, target);
                    READY.add(new PlannedMove(job.player(), job.initiator(), sourceSlot, target, sourceMove.sourceKey(), itemKey, batch, sourceMove.kind(), job, copy));
                    queued = true;
                } catch (Exception e) {
                    lastError = e.getMessage();
                } finally {
                    if (!supportsPlayersortRefactor() || !queued) job.pending(false);
                }
            });
            break;
        }
    }

    private static String route(ItemStack stack) {
        SourceMove move = sourceMove(stack);
        return route(move.routeStack(), move.routeKey(), move.kind());
    }

    private static String route(ItemStack stack, String routeKey, MoveKind kind) {
        String cached = ROUTES.get(routeKey);
        if (cached != null) return cached;
        String name = computedRoute(stack, routeKey, kind);
        ROUTES.put(routeKey, name);
        dashboardDirty = true;
        return name;
    }

    private static String computedRoute(ItemStack stack, String routeKey, MoveKind kind) {
        FakePlayerItemSortConfig.State cfg = FakePlayerItemSortConfig.snapshot();
        if (!supportsPlayersortRefactor()) {
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
            String base = displayName(stack, id.toString());
            String logical = cfg.quickShulker() ? base : "bulk_" + base;
            return switch (cfg.nameFormat()) {
                case "prefix" -> cfg.prefix() + logical;
                case "suffix" -> logical + cfg.suffix();
                default -> logical;
            };
        }
        String logical;
        if (MIXED_BOX_ROUTE_KEY.equals(routeKey)) {
            logical = mixedBoxName();
        } else if (kind == MoveKind.WHOLE_SHULKER && !stack.isEmpty()) {
            logical = displayName(stack, BuiltInRegistries.ITEM.getKey(stack.getItem()).toString()) + "_box";
        } else if (kind == MoveKind.RAW_SHULKER && !stack.isEmpty()) {
            logical = displayName(stack, BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        } else {
            logical = displayName(stack, BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        }
        return cfg.prefix() + logical + cfg.suffix();
    }

    private static String computedRouteForKey(String routeKey) {
        if (!supportsPlayersortRefactor()) {
            ItemStack stack = stackForKey(routeKey);
            return stack.isEmpty() ? ROUTES.get(routeKey) : computedRoute(stack, routeKey, MoveKind.NORMAL);
        }
        if (MIXED_BOX_ROUTE_KEY.equals(routeKey)) {
            FakePlayerItemSortConfig.State cfg = FakePlayerItemSortConfig.snapshot();
            return cfg.prefix() + mixedBoxName() + cfg.suffix();
        }
        if (routeKey.startsWith(BOX_ROUTE_PREFIX)) {
            String contentsKey = routeKey.substring(BOX_ROUTE_PREFIX.length());
            ItemStack contents = stackForKey(contentsKey);
            return contents.isEmpty() ? ROUTES.get(routeKey)
                    : computedRoute(contents, routeKey, MoveKind.WHOLE_SHULKER);
        }
        ItemStack stack = stackForKey(routeKey);
        return stack.isEmpty() ? ROUTES.get(routeKey) : computedRoute(stack, routeKey, MoveKind.NORMAL);
    }

    private static String displayName(ItemStack stack, String id) {
        FakePlayerItemSortConfig.State cfg = FakePlayerItemSortConfig.snapshot();
        String custom = cfg.names().get(id);
        if ("custom".equals(cfg.targetLanguage()) && custom != null) return normalize(custom);
        if ("chinese".equals(cfg.targetLanguage())
                || "custom".equals(cfg.targetLanguage())) {
            String localized = CHINESE_TRANSLATIONS.get(stack.getItem().getDescriptionId());
            return normalize(localized == null ? stack.getHoverName().getString() : localized);
        }
        ResourceLocation key = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return normalize("minecraft".equals(key.getNamespace()) ? key.getPath() : key.getNamespace() + "_" + key.getPath());
    }

    private static String serverDisplayName(String key) {
        if (MIXED_BOX_ROUTE_KEY.equals(key)) {
            return "english".equals(FakePlayerItemSortConfig.snapshot().targetLanguage()) ? "mixed boxes" : "杂盒";
        }
        boolean boxed = key.startsWith(BOX_ROUTE_PREFIX);
        ItemStack stack = stackForKey(key);
        String name = stack.isEmpty() ? cleanItemKey(key) : cleanDisplayName(stack, FakePlayerItemSortConfig.snapshot().targetLanguage());
        if (boxed) return name + ("chinese".equals(FakePlayerItemSortConfig.snapshot().targetLanguage()) ? "（盒装）" : " box");
        return name;
    }

    private static String cleanDisplayName(ItemStack stack, String mode) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        String custom = FakePlayerItemSortConfig.snapshot().names().get(id.toString());
        if ("custom".equals(mode) && custom != null) return custom;
        if ("chinese".equals(mode) || "custom".equals(mode)) {
            String translated = CHINESE_TRANSLATIONS.get(stack.getItem().getDescriptionId());
            if (translated != null) return translated;
        }
        return id.getPath().replace('_', ' ');
    }

    private static ItemStack stackForKey(String key) {
        if (key.startsWith(BOX_ROUTE_PREFIX)) return stackForKey(key.substring(BOX_ROUTE_PREFIX.length()));
        if (MIXED_BOX_ROUTE_KEY.equals(key)) return ItemStack.EMPTY;
        int separator = key.indexOf('|');
        ResourceLocation id = ResourceLocation.tryParse(separator < 0 ? key : key.substring(0, separator));
        Item item = itemAt(id);
        return item == null ? ItemStack.EMPTY : new ItemStack(item);
    }

    private static Item itemAt(ResourceLocation id) {
        if (id == null || !BuiltInRegistries.ITEM.containsKey(id)) return null;
        //#if MC >= 1.21.3
        //$$ return BuiltInRegistries.ITEM.get(id).map(holder -> holder.value()).orElse(null);
        //#else
        return BuiltInRegistries.ITEM.get(id);
        //#endif
    }

    private static void stopFake(ServerPlayer player) {
        //#if MC >= 1.21.3
        //$$ player.kill(player.serverLevel());
        //#else
        player.kill();
        //#endif
    }

    private static String mixedBoxName() {
        return "english".equals(FakePlayerItemSortConfig.snapshot().targetLanguage()) ? "mixed_box" : "杂盒";
    }

    //#if MC >= 1.21.1 && MC <= 26.3
    private static void resolvePendingSorterSpawn(String name, String batch) {
        if (PENDING_SORTER_SPAWNS.remove(name.toLowerCase(Locale.ROOT)) != null) {
            AUTO_SPAWNED_BY_BATCH.computeIfAbsent(batch, ignored -> new LinkedHashSet<>()).add(name);
        }
    }
    //#endif

    private static String cleanItemKey(String key) {
        int separator = key.indexOf('|');
        String id = separator < 0 ? key : key.substring(0, separator);
        return id.startsWith("minecraft:") ? id.substring("minecraft:".length()).replace('_', ' ') : id;
    }

    private static String normalizeLookup(String value) {
        return value.trim().replace('_', ' ').replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    private static String normalize(String value) {
        return value.trim().replaceAll("\\s+", "_").replaceAll("[^\\p{L}\\p{N}_-]", "_");
    }

    private static String itemKey(ItemStack stack) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return id + "|" +
                //#if MC >= 1.20.5
                stack.getComponentsPatch();
                //#else
                //$$ stack.save(new CompoundTag());
                //#endif
    }

    private static boolean createFake(String name, MinecraftServer minecraftServer, net.minecraft.world.phys.Vec3 position,
                                      float yaw, float pitch, ResourceKey<Level> dimension,
                                      GameType gameMode, boolean flying) {
        //#if MC == 26.3
        //$$ if (PlayerSortOfflineWithdrawal.isLocked(name)) return false;
        //#endif
        //#if MC >= 1.21.1 && MC <= 26.3
        String key = name.toLowerCase(Locale.ROOT);
        ServerPlayer online = minecraftServer.getPlayerList().getPlayerByName(name);
        if (online != null) {
            PENDING_SORTER_SPAWNS.remove(key);
            return online instanceof EntityPlayerMPFake;
        }
        Long retryAt = PENDING_SORTER_SPAWNS.get(key);
        if (retryAt != null && dashboardRefreshTicks < retryAt) return true;
        PENDING_SORTER_SPAWNS.remove(key);
        //#endif
        if (supportsPlayersortRefactor()) SORTER_FAKE_NOTICE_NAMES.put(key, dashboardRefreshTicks + 1_800L);
        seedSorterTargetProfile(minecraftServer, name);
        //#if MC >= 1.20.2
        boolean created = EntityPlayerMPFake.createFake(name, minecraftServer, position, yaw, pitch, dimension, gameMode, flying);
        //#else
        //$$ boolean created = EntityPlayerMPFake.createFake(name, minecraftServer, position, yaw, pitch, dimension, gameMode, flying) != null;
        //#endif
        //#if MC >= 1.21.1 && MC <= 26.3
        if (!created) {
            SORTER_FAKE_NOTICE_NAMES.remove(key);
            return false;
        }
        ServerPlayer spawned = minecraftServer.getPlayerList().getPlayerByName(name);
        if (spawned instanceof EntityPlayerMPFake) {
            if (supportsPlayersortRefactor()) SORTER_FAKE_NOTICE_NAMES.put(key, Long.MAX_VALUE);
            return true;
        }
        PENDING_SORTER_SPAWNS.put(key, dashboardRefreshTicks + SORTER_SPAWN_RETRY_TICKS);
        return true;
        //#else
        //$$ return created;
        //#endif
    }

    /**
     * Seeds the server profile cache with the deterministic offline identity before carpet resolves the
     * name. {@code OldUsersConverter.convertMobOwnerIfNecessary}, which carpet's createFake calls first,
     * synchronously queries the Mojang profile service whenever the cache misses on an online-mode server.
     * Sorter targets are localized container names that always miss and always fail there, and nothing
     * caches a failed lookup, so every new route or overflow name stalled the server thread for seconds.
     * Writing the offline entry first turns that lookup into a cache hit; it also keeps summon and
     * quickopen mode on the same target identity, because offline playerdata resolution already uses it.
     */
    private static void seedSorterTargetProfile(MinecraftServer minecraftServer, String name) {
        if (!CarpetSettings.allowSpawningOfflinePlayers) return;
        String key = name.toLowerCase(Locale.ROOT);
        if (!SEEDED_SORTER_TARGETS.add(key)) return;
        UUID offline = UUIDUtil.createOfflinePlayerUUID(name);
        UUID known = LOCAL_PROFILE_UUIDS.get(key);
        // A name already owned by a real account keeps vanilla resolution instead of being pinned offline.
        if (known != null && !known.equals(offline)) return;
        //#if MC >= 1.21.10
        //$$ minecraftServer.services().nameToIdCache().add(NameAndId.createOffline(name));
        //#else
        minecraftServer.getProfileCache().add(new GameProfile(offline, name));
        //#endif
    }

    private static void rebuildRoute(MinecraftServer minecraftServer, RebuildRequest request) {
        try {
            String desiredTarget = computedRouteForKey(request.itemKey());
            if (!request.target().equals(desiredTarget)) {
                migrateRebuildRoute(minecraftServer, request, desiredTarget);
                ROUTES.put(request.itemKey(), desiredTarget);
            }
            if (supportsPlayersortRefactor() && isRawBoxRoute(request.itemKey())) {
                dashboardDirty = true;
                return;
            }
            List<ManagedInventory> targets = openRebuildTargets(minecraftServer, desiredTarget);
            if (targets.isEmpty()) return;
            TargetInventory primary = targets.get(0).inventory();
            normalizePrimaryTarget(desiredTarget, primary, request.itemKey(), request.source(), request.initiator(), new OverflowContext(null, null));
            compactLoosePrimary(primary, request.itemKey());
            if (!primary.save()) return;
            if (isShulkerTarget(request.itemKey())) compactRawShulkerOverflow(targets, request.itemKey());
            else compactBoxOverflow(targets, request.itemKey(), request.source(), request.initiator());
            dashboardDirty = true;
        } catch (IOException exception) {
            notice(request.source(), request.initiator(), "sorter rebuild skipped for " + request.target() + ": " + exception.getMessage(), "notice_rebuild_failed", request.target());
        }
    }

    private static void migrateRebuildRoute(MinecraftServer minecraftServer, RebuildRequest request, String destinationName) throws IOException {
        List<ManagedInventory> sources = openRebuildTargets(minecraftServer, request.target());
        if (sources.isEmpty()) return;
        if (supportsPlayersortRefactor() && isRawBoxRoute(request.itemKey())) {
            migrateRawBoxRoute(sources, request, destinationName);
            return;
        }
        TargetInventory destination = quickopenPrimaryTarget(minecraftServer, destinationName);
        if (destination == null) throw new IOException("new language target is protected or occupied by a real player");
        for (ManagedInventory source : sources) {
            TargetInventory inventory = source.inventory();
            for (int slot = 0; slot < MAIN_SIZE; slot++) {
                ItemStack stack = inventory.main(slot);
                if (migrateRebuildStack(stack, destinationName, destination, request)) inventory.setMain(slot, ItemStack.EMPTY);
            }
            ItemStack offhand = inventory.offhand();
            if (migrateRebuildStack(offhand, destinationName, destination, request)) inventory.setOffhand(ItemStack.EMPTY);
            if (!inventory.save()) throw new IOException("could not save old language target " + source.name());
        }
        if (!destination.save()) throw new IOException("could not save new language target " + destinationName);
    }

    private static boolean isRawBoxRoute(String routeKey) {
        return MIXED_BOX_ROUTE_KEY.equals(routeKey) || routeKey.startsWith(BOX_ROUTE_PREFIX)
                || isShulkerBox(stackForKey(routeKey));
    }

    private static boolean belongsToRawBoxRoute(ItemStack stack, String routeKey) {
        if (!isShulkerBox(stack)) return false;
        if (MIXED_BOX_ROUTE_KEY.equals(routeKey)) return hasShulkerContents(stack) && !isFullSingleItemShulker(stack);
        if (routeKey.startsWith(BOX_ROUTE_PREFIX)) {
            if (!isFullSingleItemShulker(stack)) return false;
            return itemKey(firstShulkerContent(stack)).equals(routeKey.substring(BOX_ROUTE_PREFIX.length()));
        }
        return itemKey(stack).equals(routeKey);
    }

    private static void migrateRawBoxRoute(List<ManagedInventory> sources, RebuildRequest request,
                                           String destinationName) throws IOException {
        for (ManagedInventory source : sources) {
            TargetInventory inventory = source.inventory();
            for (int slot = 0; slot < MAIN_SIZE; slot++) {
                ItemStack stack = inventory.main(slot);
                if (!belongsToRawBoxRoute(stack, request.itemKey())) continue;
                int moved = moveRawShulkerQuickopen(stack, destinationName, itemKey(stack), request.source(), request.initiator());
                if (moved != stack.getCount()) throw new IOException("could not move every box from " + source.name());
                stack.shrink(moved);
                if (stack.isEmpty()) inventory.setMain(slot, ItemStack.EMPTY);
            }
            ItemStack offhand = inventory.offhand();
            if (belongsToRawBoxRoute(offhand, request.itemKey())) {
                int moved = moveRawShulkerQuickopen(offhand, destinationName, itemKey(offhand), request.source(), request.initiator());
                if (moved != offhand.getCount()) throw new IOException("could not move every box from " + source.name());
                offhand.shrink(moved);
                if (offhand.isEmpty()) inventory.setOffhand(ItemStack.EMPTY);
            }
            if (!inventory.save()) throw new IOException("could not save old box target " + source.name());
        }
    }

    private static boolean migrateRebuildStack(ItemStack stack, String destinationName, TargetInventory destination, RebuildRequest request) {
        if (stack.isEmpty()) return false;
        if (itemKey(stack).equals(request.itemKey())) {
            int moved = moveLooseIntoPrimary(stack, destinationName, destination, request.itemKey(), request.source(), request.initiator(), new OverflowContext(null, null));
            stack.shrink(moved);
            return stack.isEmpty();
        }
        if (!isShulkerTarget(request.itemKey()) && isShulkerBox(stack) && shulkerContainsItem(stack, request.itemKey())) {
            return storeBoxInOverflow(stack, destinationName, request.itemKey(), request.source(), request.initiator(), new OverflowContext(null, null));
        }
        return false;
    }

    private static List<ManagedInventory> openRebuildTargets(MinecraftServer minecraftServer, String base) throws IOException {
        List<ManagedInventory> result = new ArrayList<>();
        for (int index = 0; index < 1000; index++) {
            String name = index == 0 ? base : base + "_" + index;
            if (skipped(minecraftServer, name)) break;
            ServerPlayer online = minecraftServer.getPlayerList().getPlayerByName(name);
            if (online != null) {
                if (!(online instanceof EntityPlayerMPFake)) break;
                result.add(new ManagedInventory(name, new OnlineInventory(online)));
                continue;
            }
            OfflineInventory offline = OfflineInventory.openExisting(minecraftServer, name);
            if (offline == null) break;
            result.add(new ManagedInventory(name, offline));
        }
        return result;
    }

    private static void compactLoosePrimary(TargetInventory primary, String itemKey) {
        ItemStack template = ItemStack.EMPTY;
        long total = 0;
        for (int slot = PRIMARY_LOOSE_START; slot < MAIN_SIZE; slot++) {
            ItemStack stack = primary.main(slot);
            if (!stack.isEmpty() && itemKey(stack).equals(itemKey)) {
                if (template.isEmpty()) template = stack.copyWithCount(1);
                total += stack.getCount();
                primary.setMain(slot, ItemStack.EMPTY);
            }
        }
        if (template.isEmpty()) return;
        int slot = PRIMARY_LOOSE_START;
        while (total > 0 && slot < MAIN_SIZE) {
            int count = (int) Math.min(total, template.getMaxStackSize());
            primary.setMain(slot++, template.copyWithCount(count));
            total -= count;
        }
    }

    private static void compactRawShulkerOverflow(List<ManagedInventory> targets, String itemKey) {
        List<ItemStack> boxes = new ArrayList<>();
        for (int target = 1; target < targets.size(); target++) {
            TargetInventory inventory = targets.get(target).inventory();
            for (int slot = 0; slot < MAIN_SIZE; slot++) {
                ItemStack stack = inventory.main(slot);
                if (!stack.isEmpty() && itemKey(stack).equals(itemKey)) { boxes.add(stack.copy()); inventory.setMain(slot, ItemStack.EMPTY); }
            }
        }
        int cursor = 0;
        for (int target = 1; target < targets.size() && cursor < boxes.size(); target++) {
            TargetInventory inventory = targets.get(target).inventory();
            for (int slot = 0; slot < MAIN_SIZE && cursor < boxes.size(); slot++) {
                if (inventory.main(slot).isEmpty()) inventory.setMain(slot, boxes.get(cursor++));
            }
            inventory.save();
        }
    }

    private static void compactBoxOverflow(List<ManagedInventory> targets, String itemKey, UUID source, UUID initiator) {
        List<ItemStack> completed = new ArrayList<>();
        for (int target = 1; target < targets.size(); target++) {
            TargetInventory inventory = targets.get(target).inventory();
            normalizeOverflowTarget(inventory, itemKey, source, initiator);
        }
        TargetInventory receiver = null;
        for (int target = 1; target < targets.size(); target++) {
            TargetInventory inventory = targets.get(target).inventory();
            ItemStack partial = inventory.offhand();
            if (!isUsableShulkerFor(partial, itemKey)) continue;
            if (receiver == null) { receiver = inventory; continue; }
            if (receiver == inventory) continue;
            ItemStack destination = receiver.offhand();
            int moved = mergeShulkerContents(destination, partial, itemKey);
            if (moved > 0) {
                receiver.setOffhand(destination);
                inventory.setOffhand(partial);
                if (isOrdinaryEmptyShulker(partial) && returnEmptyShulkerToDepot(partial)) inventory.setOffhand(ItemStack.EMPTY);
            }
            if (isCompletedBoxFor(destination, itemKey)) {
                for (int earlier = 1; earlier < targets.size(); earlier++) {
                    int empty = firstEmptyMainSlot(targets.get(earlier).inventory());
                    if (empty >= 0) {
                        targets.get(earlier).inventory().setMain(empty, destination);
                        receiver.setOffhand(ItemStack.EMPTY);
                        break;
                    }
                }
                receiver = null;
            }
        }
        for (int target = 1; target < targets.size(); target++) {
            TargetInventory inventory = targets.get(target).inventory();
            for (int slot = 0; slot < MAIN_SIZE; slot++) {
                ItemStack stack = inventory.main(slot);
                if (isCompletedBoxFor(stack, itemKey)) { completed.add(stack.copyWithCount(1)); inventory.setMain(slot, ItemStack.EMPTY); }
            }
        }
        int cursor = 0;
        for (int target = 1; target < targets.size(); target++) {
            TargetInventory inventory = targets.get(target).inventory();
            for (int slot = 0; slot < MAIN_SIZE && cursor < completed.size(); slot++) {
                if (inventory.main(slot).isEmpty()) inventory.setMain(slot, completed.get(cursor++));
            }
            inventory.save();
        }
    }

    private static ItemStack sourceStack(Inventory inventory, int slot) {
        return inventory.getItem(slot);
    }

    private static void setSourceStack(Inventory inventory, int slot, ItemStack stack) {
        inventory.setItem(slot, stack);
    }

    private static boolean isSortableSourceStack(ItemStack stack) {
        if (!supportsPlayersortRefactor()) {
            if (stack.isEmpty()) return false;
            if (!isShulkerBox(stack) || !hasShulkerContents(stack)) return true;
            return isFullSingleItemShulker(stack) || FakePlayerItemSortConfig.snapshot().quickShulker();
        }
        return !stack.isEmpty();
    }

    private static SourceMove sourceMove(ItemStack stack) {
        String sourceKey = itemKey(stack);
        if (!supportsPlayersortRefactor()) {
            if (isShulkerBox(stack) && hasShulkerContents(stack)) {
                ItemStack first = firstShulkerContent(stack);
                if (!first.isEmpty() && isFullSingleItemShulker(stack)) {
                    String innerKey = itemKey(first);
                    return new SourceMove(sourceKey, innerKey, innerKey, first.copyWithCount(1), MoveKind.WHOLE_SHULKER);
                }
                if (!first.isEmpty() && FakePlayerItemSortConfig.snapshot().quickShulker()) {
                    String innerKey = itemKey(first);
                    return new SourceMove(sourceKey, innerKey, innerKey, first.copyWithCount(1), MoveKind.SPLIT_SHULKER);
                }
            }
            return new SourceMove(sourceKey, sourceKey, sourceKey, stack, MoveKind.NORMAL);
        }
        if (isShulkerBox(stack)) {
            if (!hasShulkerContents(stack)) {
                return new SourceMove(sourceKey, sourceKey, sourceKey, stack.copy(), MoveKind.RAW_SHULKER);
            }
            ItemStack first = firstShulkerContent(stack);
            if (FakePlayerItemSortConfig.snapshot().quickShulker()) {
                return new SourceMove(sourceKey, itemKey(first), itemKey(first), first.copyWithCount(1), MoveKind.SPLIT_SHULKER);
            }
            if (isFullSingleItemShulker(stack)) {
                String contentsKey = itemKey(first);
                return new SourceMove(sourceKey, sourceKey, BOX_ROUTE_PREFIX + contentsKey,
                        first.copyWithCount(1), MoveKind.WHOLE_SHULKER);
            }
            return new SourceMove(sourceKey, sourceKey, MIXED_BOX_ROUTE_KEY, stack.copyWithCount(1), MoveKind.RAW_SHULKER);
        }
        return new SourceMove(sourceKey, sourceKey, sourceKey, stack, MoveKind.NORMAL);
    }

    private static String batchKey(UUID source, String itemKey, String target) {
        return source + "|" + itemKey + "|" + target;
    }

    private static void apply(PlannedMove move) {
        MinecraftServer minecraftServer = server;
        if (minecraftServer == null) return;
        ServerPlayer source = minecraftServer.getPlayerList().getPlayer(move.source());
        if (!(source instanceof EntityPlayerMPFake)) return;
        ItemStack current = sourceStack(source.getInventory(), move.slot());
        if (current.isEmpty()) return;
        if (supportsPlayersortRefactor()) {
            // Compare immutable component values, without formatting a whole container as text.
            if (!FGACompat.isSameItemSameTags(current, move.snapshot())) return;
        } else if (!itemKey(current).equals(move.sourceKey())) return;

        ItemStack moveStack = current;
        if (supportsPlayersortRefactor() && move.kind() == MoveKind.NORMAL) {
            int maxLooseItemsPerMove = Math.max(1, 64 / (int) sorterMoveIntervalTicks());
            if (current.getCount() > maxLooseItemsPerMove) {
                moveStack = current.copyWithCount(maxLooseItemsPerMove);
            }
        }

        int moved;
        if ("quickopen".equals(FakePlayerItemSortConfig.snapshot().mode())) {
            moved = moveQuickopen(moveStack, move.target(), move.itemKey(), move.kind(), move.source(), move.initiator());
        } else {
            moved = moveSummon(moveStack, source, move.target(), move.batch(), move.itemKey(), move.kind(), move.initiator());
        }
        if (moved <= 0) return;

        markDashboardDirty();

        // Spread work smoothly across ticks instead of processing a burst in a single tick.
        Job job = JOBS.get(move.source());
        if (job != null) job.pauseUntil(dashboardRefreshTicks + sorterMoveIntervalTicks());

        if (move.kind() == MoveKind.SPLIT_SHULKER) {
            source.getInventory().setChanged();
        } else {
            current.shrink(moved);
            if (current.isEmpty()) setSourceStack(source.getInventory(), move.slot(), ItemStack.EMPTY);
            source.getInventory().setChanged();
        }
        finishAutoSpawnedBatchIfComplete(source, move.batch(), move.itemKey());
    }

    private static int moveQuickopen(ItemStack current, String baseTarget, String itemKey, MoveKind kind, UUID sourceId, UUID initiator) {
        MinecraftServer minecraftServer = server;
        if (minecraftServer == null) return 0;
        if (supportsPlayersortRefactor() && (kind == MoveKind.WHOLE_SHULKER || kind == MoveKind.RAW_SHULKER))
            return moveRawShulkerQuickopen(current, baseTarget, itemKey, sourceId, initiator);
        if (!supportsPlayersortRefactor() && kind == MoveKind.WHOLE_SHULKER) {
            try {
                TargetInventory primary = quickopenPrimaryTarget(minecraftServer, baseTarget);
                if (primary == null) return 0;
                cleanOpenedTarget(primary, baseTarget, itemKey, sourceId, initiator, new OverflowContext(null, null), true);
                normalizePrimaryTarget(baseTarget, primary, itemKey, sourceId, initiator, new OverflowContext(null, null));
                if (!primary.save()) return 0;
                int moved = moveFullBoxIntoOfflineOverflow(current, baseTarget, itemKey);
                if (moved <= 0) lastError = "no quickopen overflow room for " + baseTarget;
                return moved;
            } catch (IOException e) {
                lastError = "quickopen overflow failed for " + baseTarget + ": " + e.getMessage();
                return 0;
            }
        }
        try {
            TargetInventory primary = quickopenPrimaryTarget(minecraftServer, baseTarget);
            if (primary == null) return 0;
            OverflowContext overflow = new OverflowContext(null, null);
            cleanOpenedTarget(primary, baseTarget, itemKey, sourceId, initiator, overflow, true);
            normalizePrimaryTarget(baseTarget, primary, itemKey, sourceId, initiator, overflow);
            ItemStack sourceForMove = kind == MoveKind.SPLIT_SHULKER ? current.copy() : current;
            int moved = kind == MoveKind.SPLIT_SHULKER
                    ? moveShulkerContentsIntoPrimary(sourceForMove, baseTarget, primary, itemKey, sourceId, initiator, overflow)
                    : moveLooseIntoPrimary(current, baseTarget, primary, itemKey, sourceId, initiator, overflow);
            if (moved > 0) {
                if (!primary.save()) return 0;
                if (kind == MoveKind.SPLIT_SHULKER) copyShulkerContents(current, sourceForMove);
                return moved;
            }
            if (primary.save()) return 0;
            return 0;
        } catch (IOException e) {
            lastError = "quickopen failed for " + baseTarget + ": " + e.getMessage();
            return 0;
        }
    }

    private static TargetInventory quickopenPrimaryTarget(MinecraftServer minecraftServer, String name) throws IOException {
        markDashboardDirty();
        ServerPlayer online = minecraftServer.getPlayerList().getPlayerByName(name);
        if (online != null) {
            if (online instanceof EntityPlayerMPFake) return new OnlineInventory(online);
            lastError = "quickopen target is a real online player, skipped: " + name;
            return null;
        }
        return OfflineInventory.open(minecraftServer, name);
    }

    private static int moveRawShulkerQuickopen(ItemStack source, String baseTarget, String itemKey,
                                               UUID sourceId, UUID initiator) {
        MinecraftServer minecraftServer = server;
        if (minecraftServer == null) return 0;
        OverflowContext context = new OverflowContext(null, null);
        for (int index = 0; index < 1000; index++) {
            TargetInventory target;
            try {
                if (index == 0) {
                    target = quickopenPrimaryTarget(minecraftServer, baseTarget);
                    if (target == null) return 0;
                } else {
                    target = openOverflowTarget(baseTarget, index, context);
                }
            } catch (IOException exception) {
                lastError = "quickopen shulker target read failed for " + baseTarget + ": " + exception.getMessage();
                return 0;
            }
            if (target == null) continue;
            int moved = moveLoose(source, target, itemKey);
            if (moved > 0) {
                if (!target.save()) return 0;
                return moved;
            }
        }
        notice(sourceId, initiator, "no quickopen shulker inventory room for " + baseTarget,
                "notice_raw_box_no_room", baseTarget);
        return 0;
    }

    /** Runs only for an inventory opened by an active sort. Target armor is never read or changed. */
    private static void cleanOpenedTarget(TargetInventory target, String currentTarget, String expectedItemKey,
                                          UUID sourceId, UUID initiator, OverflowContext context, boolean primary) {
        if (!FakePlayerItemSortConfig.snapshot().cleanOpenedTarget() || !OPEN_TARGET_CLEANUPS.add(currentTarget)) return;
        try {
            for (int slot = 0; slot <= MAIN_SIZE; slot++) {
                ItemStack stack = slot == MAIN_SIZE ? target.offhand() : target.main(slot);
                if (stack.isEmpty() || belongsToOpenedTarget(stack, expectedItemKey, primary, slot == MAIN_SIZE)) continue;
                SourceMove move = sourceMove(stack.copy());
                String destination = route(move.routeStack(), move.routeKey(), move.kind());
                if (destination.equals(currentTarget)) continue;
                int moved = 0;
                if (context.source() == null) {
                    moved = moveQuickopen(stack, destination, move.itemKey(), move.kind(), sourceId, initiator);
                } else if (target instanceof OnlineInventory online) {
                    moved = moveSummon(stack, online.player(), destination, context.batch(), move.itemKey(), move.kind(), initiator);
                }
                if (moved <= 0) continue;
                if (move.kind() != MoveKind.SPLIT_SHULKER) {
                    stack.shrink(moved);
                    if (stack.isEmpty()) {
                        if (slot == MAIN_SIZE) target.setOffhand(ItemStack.EMPTY); else target.setMain(slot, ItemStack.EMPTY);
                    }
                }
            }
        } finally {
            OPEN_TARGET_CLEANUPS.remove(currentTarget);
        }
    }

    private static boolean belongsToOpenedTarget(ItemStack stack, String expectedItemKey, boolean primary, boolean offhand) {
        if (primary) {
            return itemKey(stack).equals(expectedItemKey)
                    || (isShulkerBox(stack) && itemKey(firstShulkerContent(stack)).equals(expectedItemKey));
        }
        if (isShulkerTarget(expectedItemKey)) return itemKey(stack).equals(expectedItemKey);
        return isCompletedBoxFor(stack, expectedItemKey)
                || (offhand && isUsableShulkerFor(stack, expectedItemKey))
                || (isShulkerBox(stack) && shulkerContainsItem(stack, expectedItemKey));
    }

    private static int moveSummon(ItemStack current, ServerPlayer source, String base, String batch, String itemKey,
                                  MoveKind kind, UUID initiator) {
        if (!FakePlayerItemSortConfig.snapshot().quickShulker()) {
            OnlineInventory target = looseTarget(source, base, batch, itemKey);
            if (target == null) return 0;
            int moved = moveLoose(current, target, itemKey);
            if (moved > 0) target.save();
            return moved;
        }
        if (kind == MoveKind.WHOLE_SHULKER || kind == MoveKind.RAW_SHULKER) {
            OnlineInventory target = looseTarget(source, base, batch, itemKey);
            if (target == null) return 0;
            int moved = moveLoose(current, target, itemKey);
            if (moved > 0) target.save();
            return moved;
        }
        OnlineInventory primary = primaryOnlineTarget(source, base, batch);
        if (primary == null) return 0;
        OverflowContext overflow = new OverflowContext(source, batch);
        cleanOpenedTarget(primary, base, itemKey, source.getUUID(), initiator, overflow, true);
        normalizePrimaryTarget(base, primary, itemKey, source.getUUID(), initiator, overflow);
        int moved = kind == MoveKind.SPLIT_SHULKER
                ? moveShulkerContentsIntoPrimary(current, base, primary, itemKey, source.getUUID(), initiator, overflow)
                : moveLooseIntoPrimary(current, base, primary, itemKey, source.getUUID(), initiator, overflow);
        primary.save();
        return moved;
    }

    private static OnlineInventory looseTarget(ServerPlayer source, String base, String batch, String itemKey) {
        MinecraftServer minecraftServer = server;
        if (minecraftServer == null) return null;
        for (int index = 0; index < 1000; index++) {
            String name = index == 0 ? base : base + "_" + index;
            ServerPlayer existing = minecraftServer.getPlayerList().getPlayerByName(name);
            if (existing != null) {
                if (!(existing instanceof EntityPlayerMPFake) || skipped(minecraftServer, name)) continue;
                //#if MC >= 1.21.1 && MC <= 26.3
                resolvePendingSorterSpawn(name, batch);
                OnlineInventory inventory = new OnlineInventory(existing);
                if (hasLooseRoom(inventory, itemKey)) return inventory;
                continue;
                //#else
                //$$ stopFake(existing);
                //#endif
            }
            if (skipped(minecraftServer, name)) continue;
            if (!createFake(name, minecraftServer, source.position(), source.getYRot(), source.getXRot(),
                    source.serverLevel().dimension(), GameType.SURVIVAL, false)) continue;
            ServerPlayer spawned = minecraftServer.getPlayerList().getPlayerByName(name);
            //#if MC >= 1.21.1 && MC <= 26.3
            if (!(spawned instanceof EntityPlayerMPFake)) return null;
            //#else
            //$$ if (!(spawned instanceof EntityPlayerMPFake)) continue;
            //#endif
            AUTO_SPAWNED_BY_BATCH.computeIfAbsent(batch, ignored -> new LinkedHashSet<>()).add(name);
            OnlineInventory inventory = new OnlineInventory(spawned);
            if (hasLooseRoom(inventory, itemKey)) return inventory;
        }
        lastError = "no usable sorter target for " + base;
        return null;
    }

    private static OnlineInventory primaryOnlineTarget(ServerPlayer source, String base, String batch) {
        MinecraftServer minecraftServer = server;
        if (minecraftServer == null || skipped(minecraftServer, base)) return null;
        ServerPlayer existing = minecraftServer.getPlayerList().getPlayerByName(base);
        if (existing != null) {
            if (!(existing instanceof EntityPlayerMPFake)) return null;
            //#if MC >= 1.21.1 && MC <= 26.3
            resolvePendingSorterSpawn(base, batch);
            return new OnlineInventory(existing);
            //#else
            //$$ stopFake(existing);
            //#endif
        }
        if (!createFake(base, minecraftServer, source.position(), source.getYRot(), source.getXRot(),
                source.serverLevel().dimension(), GameType.SURVIVAL, false)) return null;
        ServerPlayer spawned = minecraftServer.getPlayerList().getPlayerByName(base);
        //#if MC >= 1.21.1 && MC <= 26.3
        if (!(spawned instanceof EntityPlayerMPFake)) return null;
        //#else
        //$$ if (!(spawned instanceof EntityPlayerMPFake)) return null;
        //#endif
        AUTO_SPAWNED_BY_BATCH.computeIfAbsent(batch, ignored -> new LinkedHashSet<>()).add(base);
        return new OnlineInventory(spawned);
    }

    private static boolean skipped(MinecraftServer minecraftServer, String name) {
        String mode = FakePlayerItemSortConfig.snapshot().whitelistMode();
        if ("modWhitelist".equals(mode) && FakePlayerItemSortConfig.snapshot().whitelist().contains(name)) return true;
        if (!"vanillaWhitelist".equals(mode)) return false;
        for (String value : minecraftServer.getPlayerList().getWhiteList().getUserList()) {
            if (value.equalsIgnoreCase(name)) return true;
        }
        return false;
    }

    private static boolean hasLooseRoom(TargetInventory inventory, String itemKey) {
        for (int i = 0; i < MAIN_SIZE; i++) {
            ItemStack stack = inventory.main(i);
            if (stack.isEmpty() || (itemKey(stack).equals(itemKey) && stack.getCount() < stack.getMaxStackSize())) return true;
        }
        ItemStack offhand = inventory.offhand();
        return offhand.isEmpty() || (itemKey(offhand).equals(itemKey) && offhand.getCount() < offhand.getMaxStackSize());
    }

    private static int moveLoose(ItemStack from, TargetInventory target, String itemKey) {
        int left = from.getCount();
        for (int i = 0; i < MAIN_SIZE && left > 0; i++) {
            ItemStack dest = target.main(i);
            if (!dest.isEmpty() && itemKey(dest).equals(itemKey) && dest.getCount() < dest.getMaxStackSize()) {
                int n = Math.min(left, dest.getMaxStackSize() - dest.getCount());
                dest.grow(n);
                left -= n;
            }
        }
        ItemStack offhand = target.offhand();
        if (!offhand.isEmpty() && itemKey(offhand).equals(itemKey) && offhand.getCount() < offhand.getMaxStackSize() && left > 0) {
            int n = Math.min(left, offhand.getMaxStackSize() - offhand.getCount());
            offhand.grow(n);
            left -= n;
        }
        for (int i = 0; i < MAIN_SIZE && left > 0; i++) {
            if (target.main(i).isEmpty()) {
                int n = Math.min(left, from.getMaxStackSize());
                target.setMain(i, FGACompat.copyWithCount(from, n));
                left -= n;
            }
        }
        if (target.offhand().isEmpty() && left > 0) {
            int n = Math.min(left, from.getMaxStackSize());
            target.setOffhand(FGACompat.copyWithCount(from, n));
            left -= n;
        }
        return from.getCount() - left;
    }

    private static int moveLooseIntoPrimary(ItemStack from, String baseTarget, TargetInventory target, String itemKey,
                                            UUID sourceId, UUID initiator, OverflowContext overflow) {
        if (!from.getItem().canFitInsideContainerItems() && !isShulkerTarget(itemKey)) {
            lastError = "item cannot be packed into shulker boxes: " + BuiltInRegistries.ITEM.getKey(from.getItem());
            return 0;
        }
        // 26.3 callers normalize once before transferring, not once per inner shulker slot.
        if (!supportsPlayersortRefactor()) normalizePrimaryTarget(baseTarget, target, itemKey, sourceId, initiator, overflow);
        int left = from.getCount();
        for (int i = PRIMARY_LOOSE_START; i < MAIN_SIZE && left > 0; i++) {
            ItemStack dest = target.main(i);
            if (!dest.isEmpty() && itemKey(dest).equals(itemKey) && dest.getCount() < dest.getMaxStackSize()) {
                int n = Math.min(left, dest.getMaxStackSize() - dest.getCount());
                dest.grow(n);
                left -= n;
            }
        }
        for (int i = PRIMARY_LOOSE_START; i < MAIN_SIZE && left > 0; i++) {
            if (target.main(i).isEmpty()) {
                int n = Math.min(left, from.getMaxStackSize());
                target.setMain(i, FGACompat.copyWithCount(from, n));
                left -= n;
            }
        }
        if (left > 0) {
            int boxed = isShulkerTarget(itemKey)
                    ? moveLooseShulkerTargetIntoOverflow(from, left, baseTarget, itemKey, sourceId, initiator, overflow)
                    : moveLooseIntoOverflow(from, left, baseTarget, itemKey, sourceId, initiator, overflow);
            left -= boxed;
        }
        return from.getCount() - left;
    }

    private static void normalizePrimaryTarget(String baseTarget, TargetInventory target, String itemKey,
                                               UUID sourceId, UUID initiator, OverflowContext overflow) {
        for (int i = 0; i < MAIN_SIZE; i++) {
            ItemStack stack = target.main(i);
            if (stack.isEmpty()) continue;
            if (isShulkerBox(stack) && !isShulkerTarget(itemKey)) {
                if (storeBoxInOverflow(stack, baseTarget, itemKey, sourceId, initiator, overflow)) target.setMain(i, ItemStack.EMPTY);
            } else if (i <= PRIMARY_HOTBAR_END && itemKey(stack).equals(itemKey)) {
                int moved;
                if (isShulkerTarget(itemKey)) {
                    moved = moveLooseWithinPrimary(stack, target, itemKey);
                    if (moved < stack.getCount()) {
                        moved += moveLooseShulkerTargetIntoOverflow(stack, stack.getCount() - moved, baseTarget,
                                itemKey, sourceId, initiator, overflow);
                    }
                } else {
                    moved = moveLooseIntoOverflow(stack, stack.getCount(), baseTarget, itemKey, sourceId, initiator, overflow);
                }
                stack.shrink(moved);
                if (stack.isEmpty()) target.setMain(i, ItemStack.EMPTY);
            }
        }
        ItemStack offhand = target.offhand();
        if (!offhand.isEmpty() && ((isShulkerBox(offhand) && !isShulkerTarget(itemKey)) || itemKey(offhand).equals(itemKey))) {
            boolean moved = isShulkerTarget(itemKey)
                    ? moveLooseShulkerTargetIntoOverflow(offhand, offhand.getCount(), baseTarget, itemKey, sourceId, initiator, overflow) == offhand.getCount()
                    : isShulkerBox(offhand)
                            ? storeBoxInOverflow(offhand, baseTarget, itemKey, sourceId, initiator, overflow)
                            : moveLooseIntoOverflow(offhand, offhand.getCount(), baseTarget, itemKey, sourceId, initiator, overflow) == offhand.getCount();
            if (moved) target.setOffhand(ItemStack.EMPTY);
        }
    }

    private static int moveLooseWithinPrimary(ItemStack source, TargetInventory target, String itemKey) {
        int left = source.getCount();
        for (int slot = PRIMARY_LOOSE_START; slot < MAIN_SIZE && left > 0; slot++) {
            ItemStack destination = target.main(slot);
            if (!destination.isEmpty() && itemKey(destination).equals(itemKey) && destination.getCount() < destination.getMaxStackSize()) {
                int moved = Math.min(left, destination.getMaxStackSize() - destination.getCount());
                destination.grow(moved);
                left -= moved;
            }
        }
        for (int slot = PRIMARY_LOOSE_START; slot < MAIN_SIZE && left > 0; slot++) {
            if (target.main(slot).isEmpty()) {
                int moved = Math.min(left, source.getMaxStackSize());
                target.setMain(slot, FGACompat.copyWithCount(source, moved));
                left -= moved;
            }
        }
        return source.getCount() - left;
    }

    private static int moveShulkerContentsIntoPrimary(ItemStack sourceBox, String baseTarget, TargetInventory target,
                                                      String itemKey, UUID sourceId, UUID initiator, OverflowContext overflow) {
        if (!isShulkerBox(sourceBox)) return 0;
        NonNullList<ItemStack> contents = shulkerContents(sourceBox);
        if (supportsPlayersortRefactor()) {
            // One bounded transfer per commit. Combine matching slots before opening overflow
            // inventories, then remove exactly what was accepted. No source mutation on failure.
            ItemStack transfer = ItemStack.EMPTY;
            int available = 0;
            for (ItemStack content : contents) {
                if (content.isEmpty() || !itemKey(content).equals(itemKey)) continue;
                if (transfer.isEmpty()) transfer = content.copy();
                available += Math.min(content.getCount(), 64 - available);
                if (available == 64) break;
            }
            if (available == 0) return 0;
            transfer.setCount(available);
            int accepted = moveLooseIntoPrimary(transfer, baseTarget, target, itemKey, sourceId, initiator, overflow);
            if (accepted <= 0) return 0;
            int remaining = accepted;
            for (int slot = 0; slot < contents.size() && remaining > 0; slot++) {
                ItemStack content = contents.get(slot);
                if (content.isEmpty() || !itemKey(content).equals(itemKey)) continue;
                int removed = Math.min(remaining, content.getCount());
                content.shrink(removed);
                remaining -= removed;
                if (content.isEmpty()) contents.set(slot, ItemStack.EMPTY);
            }
            setShulkerContents(sourceBox, contents);
            return accepted;
        }
        int moved = 0;
        for (int slot = 0; slot < contents.size(); slot++) {
            ItemStack content = contents.get(slot);
            if (content.isEmpty() || !itemKey(content).equals(itemKey)) continue;
            int before = content.getCount();
            int n = moveLooseIntoPrimary(content.copy(), baseTarget, target, itemKey, sourceId, initiator, overflow);
            if (n <= 0) break;
            content.shrink(n);
            if (content.isEmpty()) contents.set(slot, ItemStack.EMPTY);
            moved += n;
            if (n < before) break;
        }
        if (moved > 0) setShulkerContents(sourceBox, contents);
        return moved;
    }

    private static int moveLooseIntoOverflow(ItemStack source, int count, String baseTarget, String itemKey,
                                             UUID sourceId, UUID initiator, OverflowContext context) {
        int moved = 0;
        for (int index = 1; index < 1000 && moved < count; index++) {
            boolean spawnedFake = willSpawnFake(context, baseTarget, index);
            TargetInventory overflow;
            try {
                overflow = openOverflowTarget(baseTarget, index, context);
            } catch (IOException e) {
                notice(sourceId, initiator, "overflow open failed for " + baseTarget + "_" + index + ": " + e.getMessage(), "notice_overflow_open_failed", baseTarget + "_" + index);
                return moved;
            }
            if (overflow == null) {
                // Summon mode: a failed spawn must not trigger a cascade of spawn attempts.
                if (spawnedFake) break;
                continue;
            }
            cleanOpenedTarget(overflow, baseTarget + "_" + index, itemKey, sourceId, initiator, context, false);
            normalizeOverflowTarget(overflow, itemKey, sourceId, initiator);
            int n = fillOverflowOffhand(overflow, source, count - moved, itemKey, sourceId, initiator);
            if (n > 0) {
                moved += n;
                if (!overflow.save()) return moved - n;
            } else if (spawnedFake || (supportsPlayersortRefactor()
                    && overflow instanceof OfflineInventory offline && !offline.existing)) {
                // A freshly spawned fake that accepted nothing means no space or no empty
                // shulker material. The same applies to a new offline target: trying another
                // 998 nonexistent inventories would only repeat the empty-depot scan and I/O.
                break;
            }
        }
        return moved;
    }

    /** Shulker boxes cannot be nested. Their overflow targets therefore store loose boxes directly. */
    private static int moveLooseShulkerTargetIntoOverflow(ItemStack source, int count, String baseTarget, String itemKey,
                                                          UUID sourceId, UUID initiator, OverflowContext context) {
        int moved = 0;
        for (int index = 1; index < 1000 && moved < count; index++) {
            boolean spawnedFake = willSpawnFake(context, baseTarget, index);
            TargetInventory overflow;
            try {
                overflow = openOverflowTarget(baseTarget, index, context);
            } catch (IOException e) {
                notice(sourceId, initiator, "shulker overflow open failed for " + baseTarget + "_" + index + ": " + e.getMessage(), "notice_shulker_overflow_open_failed", baseTarget + "_" + index);
                return moved;
            }
            if (overflow == null) {
                if (spawnedFake) break;
                continue;
            }
            cleanOpenedTarget(overflow, baseTarget + "_" + index, itemKey, sourceId, initiator, context, false);
            int left = count - moved;
            for (int slot = 0; slot < MAIN_SIZE && left > 0; slot++) {
                ItemStack destination = overflow.main(slot);
                if (!destination.isEmpty() && itemKey(destination).equals(itemKey)
                        && destination.getCount() < destination.getMaxStackSize()) {
                    int added = Math.min(left, destination.getMaxStackSize() - destination.getCount());
                    destination.grow(added);
                    left -= added;
                }
            }
            for (int slot = 0; slot < MAIN_SIZE && left > 0; slot++) {
                if (overflow.main(slot).isEmpty()) {
                    int added = Math.min(left, source.getMaxStackSize());
                    overflow.setMain(slot, FGACompat.copyWithCount(source, added));
                    left -= added;
                }
            }
            int added = count - moved - left;
            if (added > 0 && overflow.save()) moved += added;
            else if (added <= 0 && spawnedFake) break;
        }
        return moved;
    }

    private static boolean storeBoxInOverflow(ItemStack box, String baseTarget, String itemKey,
                                              UUID sourceId, UUID initiator, OverflowContext context) {
        if (isCompletedBoxFor(box, itemKey)) return moveFullBoxIntoOverflow(box, baseTarget, itemKey, context);
        for (int index = 1; index < 1000; index++) {
            boolean spawnedFake = willSpawnFake(context, baseTarget, index);
            TargetInventory overflow;
            try {
                overflow = openOverflowTarget(baseTarget, index, context);
            } catch (IOException e) {
                notice(sourceId, initiator, "overflow open failed for " + baseTarget + "_" + index + ": " + e.getMessage(), "notice_overflow_open_failed", baseTarget + "_" + index);
                return false;
            }
            if (overflow == null) {
                if (spawnedFake) break;
                continue;
            }
            cleanOpenedTarget(overflow, baseTarget + "_" + index, itemKey, sourceId, initiator, context, false);
            normalizeOverflowTarget(overflow, itemKey, sourceId, initiator);
            if (isUsableShulkerFor(box, itemKey) && overflow.offhand().isEmpty()) {
                overflow.setOffhand(box.copyWithCount(1));
                return overflow.save();
            }
            int slot = firstEmptyMainSlot(overflow);
            if (slot < 0) {
                if (spawnedFake) break;
                continue;
            }
            overflow.setMain(slot, box.copyWithCount(1));
            return overflow.save();
        }
        return false;
    }

    /**
     * True when summon mode would have to spawn a new fake for this overflow index. A
     * freshly spawned target that yields no progress must terminate the loop instead of
     * cascading into hundreds of spawn attempts within one tick.
     */
    private static boolean willSpawnFake(OverflowContext context, String baseTarget, int index) {
        if (context.source() == null) return false;
        //#if MC >= 1.21.1 && MC <= 26.3
        if (PENDING_SORTER_SPAWNS.containsKey((baseTarget + "_" + index).toLowerCase(Locale.ROOT))) return true;
        //#endif
        Set<String> spawned = AUTO_SPAWNED_BY_BATCH.get(context.batch());
        return spawned == null || !spawned.contains(baseTarget + "_" + index);
    }

    private static TargetInventory openOverflowTarget(String baseTarget, int index, OverflowContext context) throws IOException {
        MinecraftServer minecraftServer = server;
        if (minecraftServer == null) return null;
        String name = baseTarget + "_" + index;
        if (skipped(minecraftServer, name)) return null;
        ServerPlayer existing = minecraftServer.getPlayerList().getPlayerByName(name);
        if (context.source() == null) {
            if (existing != null) return existing instanceof EntityPlayerMPFake ? new OnlineInventory(existing) : null;
            return OfflineInventory.open(minecraftServer, name);
        }
        if (existing != null) {
            if (!(existing instanceof EntityPlayerMPFake)) return null;
            //#if MC >= 1.21.1 && MC <= 26.3
            resolvePendingSorterSpawn(name, context.batch());
            return new OnlineInventory(existing);
            //#else
            //$$ stopFake(existing);
            //#endif
        }
        if (!createFake(name, minecraftServer, context.source().position(), context.source().getYRot(),
                context.source().getXRot(),
                //#if MC >= 1.21.8
                //$$ context.source().level().dimension(),
                //#else
                context.source().serverLevel().dimension(),
                //#endif
                GameType.SURVIVAL, false)) return null;
        ServerPlayer spawned = minecraftServer.getPlayerList().getPlayerByName(name);
        //#if MC >= 1.21.1 && MC <= 26.3
        if (!(spawned instanceof EntityPlayerMPFake)) return null;
        //#else
        //$$ if (!(spawned instanceof EntityPlayerMPFake)) return null;
        //#endif
        AUTO_SPAWNED_BY_BATCH.computeIfAbsent(context.batch(), ignored -> new LinkedHashSet<>()).add(name);
        return new OnlineInventory(spawned);
    }

    private static void normalizeOverflowTarget(TargetInventory target, String itemKey, UUID sourceId, UUID initiator) {
        ItemStack offhand = target.offhand();
        if (isCompletedBoxFor(offhand, itemKey)) {
            int slot = firstEmptyMainSlot(target);
            if (slot >= 0) {
                target.setMain(slot, offhand);
                target.setOffhand(ItemStack.EMPTY);
                offhand = ItemStack.EMPTY;
            }
        }
        for (int slot = 0; slot < MAIN_SIZE; slot++) {
            ItemStack stack = target.main(slot);
            if (stack.isEmpty()) continue;
            if (!isShulkerBox(stack)) {
                if (!itemKey(stack).equals(itemKey)) notice(sourceId, initiator, "other item found in overflow target", "notice_mixed_overflow");
                continue;
            }
            if (!isUsableShulkerFor(stack, itemKey)) continue;
            offhand = target.offhand();
            if (offhand.isEmpty()) {
                target.setOffhand(stack);
                target.setMain(slot, ItemStack.EMPTY);
                continue;
            }
            if (!isUsableShulkerFor(offhand, itemKey)) continue;
            int moved = mergeShulkerContents(offhand, stack, itemKey);
            if (moved <= 0) continue;
            target.setOffhand(offhand);
            if (isOrdinaryEmptyShulker(stack) && returnEmptyShulkerToDepot(stack)) target.setMain(slot, ItemStack.EMPTY);
            if (isCompletedBoxFor(offhand, itemKey)) {
                int empty = firstEmptyMainSlot(target);
                if (empty >= 0) {
                    target.setMain(empty, offhand);
                    target.setOffhand(ItemStack.EMPTY);
                }
            }
        }
    }

    private static int fillOverflowOffhand(TargetInventory target, ItemStack source, int count, String itemKey,
                                           UUID sourceId, UUID initiator) {
        ItemStack offhand = target.offhand();
        if (!isUsableShulkerFor(offhand, itemKey)) {
            if (!offhand.isEmpty()) return 0;
            offhand = takeEmptyShulkerFromDepot(sourceId, initiator);
            if (offhand.isEmpty()) return 0;
            target.setOffhand(offhand);
        }
        int moved = addToShulker(offhand, source, count, itemKey);
        target.setOffhand(offhand);
        if (isCompletedBoxFor(offhand, itemKey)) {
            int slot = firstEmptyMainSlot(target);
            if (slot >= 0) {
                target.setMain(slot, offhand);
                target.setOffhand(ItemStack.EMPTY);
            }
        }
        return moved;
    }

    private static int mergeShulkerContents(ItemStack destination, ItemStack source, String itemKey) {
        NonNullList<ItemStack> contents = shulkerContents(source);
        int moved = 0;
        for (int slot = 0; slot < contents.size(); slot++) {
            ItemStack stack = contents.get(slot);
            if (stack.isEmpty() || !itemKey(stack).equals(itemKey)) continue;
            int n = addToShulker(destination, stack, stack.getCount(), itemKey);
            if (n <= 0) break;
            stack.shrink(n);
            if (stack.isEmpty()) contents.set(slot, ItemStack.EMPTY);
            moved += n;
        }
        if (moved > 0) setShulkerContents(source, contents);
        return moved;
    }

    private static boolean returnEmptyShulkerToDepot(ItemStack box) {
        MinecraftServer minecraftServer = server;
        if (minecraftServer == null || !isOrdinaryEmptyShulker(box)) return false;
        try {
            ManagedInventory depot = openDepot(minecraftServer);
            if (depot == null) return false;
            int slot = firstEmptyMainSlot(depot.inventory());
            if (slot < 0) return false;
            depot.inventory().setMain(slot, box.copyWithCount(1));
            return depot.inventory().save();
        } catch (IOException e) {
            lastError = "empty shulker return failed: " + e.getMessage();
            return false;
        }
    }


    private static int addToShulker(ItemStack shulker, ItemStack source, int count, String itemKey) {
        NonNullList<ItemStack> contents = shulkerContents(shulker);
        int left = count;
        for (int i = 0; i < contents.size() && left > 0; i++) {
            ItemStack dest = contents.get(i);
            if (!dest.isEmpty() && itemKey(dest).equals(itemKey) && dest.getCount() < dest.getMaxStackSize()) {
                int n = Math.min(left, dest.getMaxStackSize() - dest.getCount());
                dest.grow(n);
                left -= n;
            }
        }
        for (int i = 0; i < contents.size() && left > 0; i++) {
            if (contents.get(i).isEmpty()) {
                int n = Math.min(left, source.getMaxStackSize());
                contents.set(i, FGACompat.copyWithCount(source, n));
                left -= n;
            }
        }
        setShulkerContents(shulker, contents);
        return count - left;
    }

    private static int shulkerFreeSpace(ItemStack shulker, String itemKey) {
        if (!isPlainShulker(shulker)) return 0;
        int space = 0;
        for (ItemStack stack : shulkerContents(shulker)) {
            if (stack.isEmpty()) space += 64;
            else if (itemKey(stack).equals(itemKey)) space += stack.getMaxStackSize() - stack.getCount();
            else return 0;
        }
        return space;
    }

    private static NonNullList<ItemStack> shulkerContents(ItemStack shulker) {
        NonNullList<ItemStack> contents = NonNullList.withSize(SHULKER_SIZE, ItemStack.EMPTY);
        //#if MC >= 1.20.5
        ItemContainerContents component = shulker.get(DataComponents.CONTAINER);
        if (component != null) component.copyInto(contents);
        //#else
        //$$ CompoundTag blockEntity = shulker.getTagElement("BlockEntityTag");
        //$$ if (blockEntity != null && blockEntity.contains("Items", Tag.TAG_LIST)) {
        //$$     ListTag items = blockEntity.getList("Items", Tag.TAG_COMPOUND);
        //$$     for (int i = 0; i < items.size(); i++) {
        //$$         CompoundTag entry = items.getCompound(i);
        //$$         int slot = entry.getByte("Slot") & 255;
        //$$         if (slot >= 0 && slot < contents.size()) contents.set(slot, ItemStack.of(entry));
        //$$     }
        //$$ }
        //#endif
        return contents;
    }

    private static void setShulkerContents(ItemStack shulker, NonNullList<ItemStack> contents) {
        //#if MC >= 1.20.5
        shulker.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(contents));
        //#else
        //$$ CompoundTag root = shulker.getOrCreateTag();
        //$$ CompoundTag blockEntity = root.getCompound("BlockEntityTag");
        //$$ ListTag items = new ListTag();
        //$$ for (int slot = 0; slot < contents.size(); slot++) {
        //$$     ItemStack stack = contents.get(slot);
        //$$     if (stack.isEmpty()) continue;
        //$$     CompoundTag entry = new CompoundTag();
        //$$     stack.save(entry);
        //$$     entry.putByte("Slot", (byte) slot);
        //$$     items.add(entry);
        //$$ }
        //$$ blockEntity.put("Items", items);
        //$$ root.put("BlockEntityTag", blockEntity);
        //$$ shulker.setTag(root);
        //#endif
    }

    private static void copyShulkerContents(ItemStack target, ItemStack source) {
        setShulkerContents(target, shulkerContents(source));
    }

    private static boolean isUsableShulkerFor(ItemStack stack, String itemKey) {
        return isPlainShulker(stack) && shulkerFreeSpace(stack, itemKey) > 0;
    }

    private static boolean isOrdinaryEmptyShulker(ItemStack stack) {
        return isPlainShulker(stack) && shulkerContents(stack).stream().allMatch(ItemStack::isEmpty);
    }

    private static boolean isPlainShulker(ItemStack stack) {
        return stack.is(Items.SHULKER_BOX) &&
                //#if MC >= 1.20.5
                stack.get(DataComponents.CUSTOM_NAME) == null;
                //#else
                //$$ !stack.hasCustomHoverName();
                //#endif
    }

    private static boolean isShulkerTarget(String itemKey) {
        int component = itemKey.indexOf('|');
        return "minecraft:shulker_box".equals(component < 0 ? itemKey : itemKey.substring(0, component));
    }

    private static boolean isShulkerBox(ItemStack stack) {
        return stack.getItem() instanceof BlockItem blockItem && blockItem.getBlock() instanceof ShulkerBoxBlock;
    }

    private static boolean hasShulkerContents(ItemStack stack) {
        return shulkerContents(stack).stream().anyMatch(content -> !content.isEmpty());
    }

    private static ItemStack firstShulkerContent(ItemStack stack) {
        for (ItemStack content : shulkerContents(stack)) if (!content.isEmpty()) return content;
        return ItemStack.EMPTY;
    }

    private static boolean isFullSingleItemShulker(ItemStack stack) {
        if (!isShulkerBox(stack)) return false;
        String key = "";
        for (ItemStack content : shulkerContents(stack)) {
            if (content.isEmpty() || content.getCount() < content.getMaxStackSize()) return false;
            String contentKey = itemKey(content);
            if (key.isEmpty()) key = contentKey;
            else if (!key.equals(contentKey)) return false;
        }
        return !key.isEmpty();
    }

    private static boolean isCompletedBoxFor(ItemStack stack, String itemKey) {
        return isFullSingleItemShulker(stack) && itemKey(firstShulkerContent(stack)).equals(itemKey);
    }

    private static boolean moveFullBoxIntoOverflow(ItemStack box, String baseTarget, String itemKey, OverflowContext context) {
        try {
            if (context.source() == null) return moveFullBoxIntoOfflineOverflow(box, baseTarget, itemKey) > 0;
            return moveFullBoxIntoOnlineOverflow(box, context.source(), baseTarget, context.batch(), itemKey) > 0;
        } catch (IOException e) {
            lastError = "overflow write failed for " + baseTarget + ": " + e.getMessage();
            return false;
        }
    }

    private static int moveFullBoxIntoOfflineOverflow(ItemStack box, String baseTarget, String itemKey) throws IOException {
        for (int index = 1; index < 1000; index++) {
            TargetInventory overflow = openOverflowTarget(baseTarget, index, new OverflowContext(null, null));
            if (overflow == null) continue;
            cleanOpenedTarget(overflow, baseTarget + "_" + index, itemKey, null, null, new OverflowContext(null, null), false);
            normalizeOverflowTarget(overflow, itemKey, null, null);
            int slot = firstEmptyMainSlot(overflow);
            if (slot < 0) continue;
            overflow.setMain(slot, box.copyWithCount(1));
            return overflow.save() ? 1 : 0;
        }
        return 0;
    }

    private static int moveFullBoxIntoOnlineOverflow(ItemStack box, ServerPlayer source, String baseTarget, String batch,
                                                     String itemKey) {
        for (int index = 1; index < 1000; index++) {
            OverflowContext context = new OverflowContext(source, batch);
            boolean spawnedFake = willSpawnFake(context, baseTarget, index);
            TargetInventory overflow;
            try {
                overflow = openOverflowTarget(baseTarget, index, context);
            } catch (IOException e) {
                lastError = "overflow write failed for " + baseTarget + "_" + index + ": " + e.getMessage();
                return 0;
            }
            if (overflow == null) {
                if (spawnedFake) break;
                continue;
            }
            cleanOpenedTarget(overflow, baseTarget + "_" + index, itemKey, source.getUUID(), null, context, false);
            normalizeOverflowTarget(overflow, itemKey, source.getUUID(), null);
            int slot = firstEmptyMainSlot(overflow);
            if (slot < 0) {
                if (spawnedFake) break;
                continue;
            }
            overflow.setMain(slot, box.copyWithCount(1));
            return overflow.save() ? 1 : 0;
        }
        return 0;
    }

    private static int firstEmptyMainSlot(TargetInventory inventory) {
        for (int i = 0; i < MAIN_SIZE; i++) if (inventory.main(i).isEmpty()) return i;
        return -1;
    }

    private static String depotName() {
        return "chinese".equals(FakePlayerItemSortConfig.snapshot().targetLanguage()) ? "\u6f5c\u5f71\u76d2\u8865\u8d27" : "box_restock";
    }

    private static ItemStack takeEmptyShulkerFromDepot(UUID sourceId, UUID initiator) {
        MinecraftServer minecraftServer = server;
        if (minecraftServer == null) return ItemStack.EMPTY;
        ItemStack carried = takeEmptyShulkerFromSource(sourceId);
        if (!carried.isEmpty()) return carried;
        if (supportsExtendedFeatures() && FakePlayerItemSortConfig.snapshot().shulkerRestock()) {
            restockDepot(sourceId, initiator);
        }
        try {
            ManagedInventory depot = openDepot(minecraftServer);
            if (depot == null) {
                notice(sourceId, initiator, "box depot is occupied by a real player: " + depotName(), "notice_depot_occupied", depotName());
                return ItemStack.EMPTY;
            }
            for (int slot = 0; slot < MAIN_SIZE; slot++) {
                ItemStack stack = depot.inventory().main(slot);
                if (!isOrdinaryEmptyShulker(stack)) continue;
                depot.inventory().setMain(slot, ItemStack.EMPTY);
                if (depot.inventory().save()) {
                    if (supportsExtendedFeatures() && FakePlayerItemSortConfig.snapshot().shulkerRestock()) {
                        restockDepot(sourceId, initiator);
                    }
                    return stack.copyWithCount(1);
                }
                return ItemStack.EMPTY;
            }
            // The depot holds boxed logs and shells instead of loose material and free slots.
            // Crafting on demand keeps sorting going without needing an output slot, and it obeys the
            // same restock setting as the bulk restock above.
            if (!supportsExtendedFeatures() || !FakePlayerItemSortConfig.snapshot().shulkerRestock()) {
                return ItemStack.EMPTY;
            }
            return craftDepotBox(depot);
        } catch (IOException e) {
            notice(sourceId, initiator, "box depot read failed: " + e.getMessage(), "notice_depot_read_failed");
            return ItemStack.EMPTY;
        } finally { finishDepotUse(minecraftServer); }
    }

    private static ItemStack takeEmptyShulkerFromSource(UUID sourceId) {
        MinecraftServer minecraftServer = server;
        if (minecraftServer == null || sourceId == null) return ItemStack.EMPTY;
        ServerPlayer source = minecraftServer.getPlayerList().getPlayer(sourceId);
        if (source == null) return ItemStack.EMPTY;
        for (int slot = 0; slot < SOURCE_SLOT_COUNT; slot++) {
            ItemStack stack = sourceStack(source.getInventory(), slot);
            if (!isOrdinaryEmptyShulker(stack)) continue;
            setSourceStack(source.getInventory(), slot, ItemStack.EMPTY);
            source.getInventory().setChanged();
            return stack.copyWithCount(1);
        }
        return ItemStack.EMPTY;
    }

    private static ManagedInventory openDepot(MinecraftServer minecraftServer) throws IOException {
        String name = depotName();
        ServerPlayer online = minecraftServer.getPlayerList().getPlayerByName(name);
        if (online != null) return online instanceof EntityPlayerMPFake ? new ManagedInventory(name, new OnlineInventory(online)) : null;
        return new ManagedInventory(name, OfflineInventory.open(minecraftServer, name));
    }

    private static int countDepotBoxes(TargetInventory depot) {
        int count = 0;
        for (int slot = 0; slot < MAIN_SIZE; slot++) if (isOrdinaryEmptyShulker(depot.main(slot))) count++;
        return count;
    }

    private static void legacyRestockPlaceholder(MinecraftServer minecraftServer) {
        restockDepot(null, null);
    }

    private static int restockDepot(UUID sourceId, UUID initiator) {
        MinecraftServer minecraftServer = server;
        if (minecraftServer == null) return 0;
        long now = System.currentTimeMillis();
        if (now < nextDepotRestockAttemptMs) return 0;
        boolean spawnedForRestock = minecraftServer.getPlayerList().getPlayerByName(depotName()) == null;
        try {
            ManagedInventory depot = openOnlineDepotForCraft(minecraftServer, sourceId, initiator);
            if (depot == null) {
                nextDepotRestockAttemptMs = now + RESTOCK_RETRY_MS;
                notice(sourceId, initiator, "box restock failed: depot is occupied by a real player", "notice_restock_depot_occupied");
                return 0;
            }
            int current = countDepotBoxes(depot.inventory());
            if (current >= DEPOT_RESTOCK_AT) return 0;
            int slots = 0;
            for (int slot = 0; slot < MAIN_SIZE; slot++) if (depot.inventory().main(slot).isEmpty()) slots++;
            int wanted = Math.min(DEPOT_TARGET_BOXES - current, slots);
            if (wanted <= 0) return 0;

            List<MaterialSource> logs = materialSources(minecraftServer, true);
            List<MaterialSource> shells = materialSources(minecraftServer, false);
            if (countDepotMaterial(depot.inventory(), true) < DEPOT_MATERIAL_RESTOCK_AT) {
                transferMaterialsToDepot(depot.inventory(), logs, true, DEPOT_MATERIAL_TARGET);
            }
            if (countDepotMaterial(depot.inventory(), false) < DEPOT_MATERIAL_RESTOCK_AT) {
                transferMaterialsToDepot(depot.inventory(), shells, false, DEPOT_MATERIAL_TARGET);
            }
            if (!ensureDepotWorkbench(depot.inventory())) {
                nextDepotRestockAttemptMs = now + RESTOCK_RETRY_MS;
                notice(sourceId, initiator, "box restock failed: no slot available for depot crafting table", "notice_restock_no_workbench_slot");
                return 0;
            }
            int craftable = Math.min(wanted, Math.min(countDepotMaterial(depot.inventory(), true) / 2,
                    countDepotMaterial(depot.inventory(), false) / 2));
            if (craftable <= 0) {
                nextDepotRestockAttemptMs = now + RESTOCK_RETRY_MS;
                notice(sourceId, initiator, "box restock failed: need 2 logs and 2 shulker shells per box", "notice_restock_material_shortage");
                return 0;
            }
            consumeDepotMaterials(depot.inventory(), true, craftable * 2);
            consumeDepotMaterials(depot.inventory(), false, craftable * 2);
            Set<TargetInventory> changed = Collections.newSetFromMap(new IdentityHashMap<>());
            for (MaterialSource source : logs) changed.add(source.inventory());
            for (MaterialSource source : shells) changed.add(source.inventory());
            for (TargetInventory inventory : changed) {
                if (!inventory.save()) {
                    nextDepotRestockAttemptMs = now + RESTOCK_RETRY_MS;
                    notice(sourceId, initiator, "box restock failed while saving materials", "notice_restock_material_save_failed");
                    return 0;
                }
            }
            int placed = 0;
            for (int slot = 0; slot < MAIN_SIZE && placed < craftable; slot++) {
                if (depot.inventory().main(slot).isEmpty()) {
                    depot.inventory().setMain(slot, new ItemStack(Items.SHULKER_BOX));
                    placed++;
                }
            }
            if (!depot.inventory().save()) {
                nextDepotRestockAttemptMs = now + RESTOCK_RETRY_MS;
                notice(sourceId, initiator, "box restock failed while saving depot", "notice_restock_depot_save_failed");
                return 0;
            }
            nextDepotRestockAttemptMs = 0L;
            notice(sourceId, initiator, "box restock crafted " + placed + " plain shulker boxes", "notice_restock_succeeded", placed);
            return placed;
        } catch (IOException e) {
            nextDepotRestockAttemptMs = now + RESTOCK_RETRY_MS;
            notice(sourceId, initiator, "box restock failed: " + e.getMessage(), "notice_restock_failed");
            return 0;
        } finally {
            if (spawnedForRestock) finishDepotUse(minecraftServer);
        }
    }

    private static boolean isDepotCleanupSlot(int slot) {
        return slot < MAIN_SIZE || slot == SOURCE_OFFHAND_SLOT;
    }

    private static boolean isDepotAllowed(ItemStack stack) {
        return stack.isEmpty() || stack.is(Items.CRAFTING_TABLE) || isLog(stack)
                || stack.is(Items.SHULKER_SHELL) || isOrdinaryEmptyShulker(stack) || isDepotMaterialBox(stack);
    }

    /**
     * A shulker box used as depot material storage. A player inventory only holds 36 slots, so logs
     * and shells are normally handed to the depot boxed; such boxes are depot material, not foreign
     * items, and their contents have to count as craftable material.
     */
    private static boolean isDepotMaterialBox(ItemStack stack) {
        if (!isShulkerBox(stack)) return false;
        boolean storage = false;
        for (ItemStack content : shulkerContents(stack)) {
            if (content.isEmpty()) continue;
            if (!isLog(content) && !content.is(Items.SHULKER_SHELL)) return false;
            storage = true;
        }
        return storage;
    }

    /** The depot is a temporary worker: sort its foreign inventory, then always log it out. */
    private static void finishDepotUse(MinecraftServer minecraftServer) {
        String name = depotName();
        String key = name.toLowerCase(Locale.ROOT);
        ServerPlayer depot = minecraftServer.getPlayerList().getPlayerByName(name);
        if (!(depot instanceof EntityPlayerMPFake)) {
            //#if MC >= 1.21.1 && MC <= 26.3
            // A depot whose summon is still in flight must not be marked for closing at login, or the
            // asynchronous spawn would be logged straight back out before it can serve a single box.
            if (supportsPlayersortRefactor() && AUTO_SPAWNED_DEPOT_NAMES.contains(key)
                    && !PENDING_SORTER_SPAWNS.containsKey(key)) {
                DEPOT_CLOSE_AFTER_LOGIN.add(key);
            }
            //#else
            //$$ if (supportsPlayersortRefactor() && AUTO_SPAWNED_DEPOT_NAMES.contains(key)) {
            //$$     DEPOT_CLOSE_AFTER_LOGIN.add(key);
            //$$ }
            //#endif
            return;
        }
        if (!isAutoSpawnedDepot(depot)) return;
        if (supportsPlayersortRefactor()) DEPOT_CLOSE_AFTER_LOGIN.add(key);
        if (JOBS.containsKey(depot.getUUID())) return;
        if (hasDepotForeignItems(depot)) {
            JOBS.put(depot.getUUID(), new Job(depot.getUUID(), false, null, true));
            return;
        }
        // The depot serves the whole sorting round: stay online so boxes can still be crafted when
        // logs and shells arrive later, and only log out once the round has nothing left to sort.
        if (sortingRoundActive()) return;
        closeDepotFake(minecraftServer, depot);
    }

    /** True while a real sorting job, not the depot's own cleanup job, is still running. */
    private static boolean sortingRoundActive() {
        for (Job job : JOBS.values()) if (!job.depotCleanup()) return true;
        return false;
    }

    private static boolean isAutoSpawnedDepot(ServerPlayer depot) {
        return AUTO_SPAWNED_DEPOTS.contains(depot.getUUID())
                || AUTO_SPAWNED_DEPOT_NAMES.contains(depot.getGameProfile().getName().toLowerCase(Locale.ROOT));
    }

    /** Logs out the auto-summoned depot without a cleanup pass; used when sorting is switched off. */
    private static void closeRoundDepot(MinecraftServer minecraftServer) {
        ServerPlayer depot = minecraftServer.getPlayerList().getPlayerByName(depotName());
        if (depot instanceof EntityPlayerMPFake && isAutoSpawnedDepot(depot)) closeDepotFake(minecraftServer, depot);
    }

    private static boolean hasDepotForeignItems(ServerPlayer depot) {
        for (int slot = 0; slot < MAIN_SIZE; slot++) if (!isDepotAllowed(depot.getInventory().getItem(slot))) return true;
        return !isDepotAllowed(sourceStack(depot.getInventory(), SOURCE_OFFHAND_SLOT));
    }

    private static void closeDepotFake(MinecraftServer minecraftServer, ServerPlayer depot) {
        if (depot instanceof EntityPlayerMPFake && depot.getScoreboardName().equals(depotName())) {
            AUTO_SPAWNED_DEPOTS.remove(depot.getUUID());
            String key = depot.getGameProfile().getName().toLowerCase(Locale.ROOT);
            AUTO_SPAWNED_DEPOT_NAMES.remove(key);
            DEPOT_CLOSE_AFTER_LOGIN.remove(key);
            //#if MC >= 1.21.1 && MC <= 26.3
            // A deliberate logout must not leave an in-flight spawn marker behind: the next round has
            // to be able to summon the depot again right away instead of waiting out the retry window.
            PENDING_SORTER_SPAWNS.remove(key);
            //#endif
            stopFake(depot);
        }
    }

    private static int countDepotMaterial(TargetInventory inventory, boolean logs) {
        int total = 0;
        for (int slot = 0; slot < MAIN_SIZE; slot++) {
            ItemStack stack = inventory.main(slot);
            if (stack.isEmpty()) continue;
            if (logs ? isLog(stack) : stack.is(Items.SHULKER_SHELL)) {
                total += stack.getCount();
                continue;
            }
            if (isShulkerBox(stack)) total += countShulkerMaterial(stack, logs);
        }
        return total;
    }

    private static int countShulkerMaterial(ItemStack box, boolean logs) {
        int total = 0;
        for (ItemStack content : shulkerContents(box)) {
            if (content.isEmpty()) continue;
            if (logs ? isLog(content) : content.is(Items.SHULKER_SHELL)) total += content.getCount();
        }
        return total;
    }

    /** Removes material from inside one box and writes the remaining contents back. */
    private static int takeShulkerMaterial(ItemStack box, boolean logs, int count) {
        NonNullList<ItemStack> contents = shulkerContents(box);
        int left = count;
        boolean changed = false;
        for (int index = 0; index < contents.size() && left > 0; index++) {
            ItemStack content = contents.get(index);
            if (content.isEmpty()) continue;
            if (!(logs ? isLog(content) : content.is(Items.SHULKER_SHELL))) continue;
            int used = Math.min(left, content.getCount());
            content.shrink(used);
            left -= used;
            changed = true;
            if (content.isEmpty()) contents.set(index, ItemStack.EMPTY);
        }
        if (changed) setShulkerContents(box, contents);
        return count - left;
    }

    private static void transferMaterialsToDepot(TargetInventory depot, List<MaterialSource> sources, boolean logs, int target) {
        int needed = target - countDepotMaterial(depot, logs);
        for (MaterialSource source : sources) {
            for (int slot = 0; slot < MAIN_SIZE && needed > 0; slot++) {
                ItemStack stack = source.inventory().main(slot);
                if (stack.isEmpty() || !(logs ? isLog(stack) : stack.is(Items.SHULKER_SHELL))) continue;
                int moved = putDepotHotbarMaterial(depot, stack, needed);
                if (moved <= 0) return;
                stack.shrink(moved);
                if (stack.isEmpty()) source.inventory().setMain(slot, ItemStack.EMPTY);
                needed -= moved;
            }
            if (needed <= 0) return;
        }
    }

    private static int putDepotHotbarMaterial(TargetInventory depot, ItemStack source, int count) {
        int left = count;
        for (int slot = 1; slot <= PRIMARY_HOTBAR_END && left > 0; slot++) {
            ItemStack destination = depot.main(slot);
            if (!destination.isEmpty() && ItemStack.isSameItemSameComponents(destination, source)
                    && destination.getCount() < destination.getMaxStackSize()) {
                int moved = Math.min(left, destination.getMaxStackSize() - destination.getCount());
                destination.grow(moved);
                left -= moved;
            }
        }
        for (int slot = 1; slot <= PRIMARY_HOTBAR_END && left > 0; slot++) {
            if (depot.main(slot).isEmpty()) {
                int moved = Math.min(left, source.getMaxStackSize());
                depot.setMain(slot, FGACompat.copyWithCount(source, moved));
                left -= moved;
            }
        }
        return count - left;
    }

    private static void consumeDepotMaterials(TargetInventory depot, boolean logs, int amount) {
        int left = amount;
        for (int slot = 0; slot < MAIN_SIZE && left > 0; slot++) {
            ItemStack stack = depot.main(slot);
            if (stack.isEmpty()) continue;
            if (logs ? isLog(stack) : stack.is(Items.SHULKER_SHELL)) {
                int used = Math.min(left, stack.getCount());
                stack.shrink(used);
                if (stack.isEmpty()) depot.setMain(slot, ItemStack.EMPTY);
                left -= used;
                continue;
            }
            if (!isShulkerBox(stack)) continue;
            // Boxed storage is the normal depot layout. A box that runs empty stays in place and
            // simply becomes another usable empty shulker box.
            left -= takeShulkerMaterial(stack, logs, left);
        }
    }

    /**
     * Crafts one plain shulker box straight out of depot material. A depot handed boxes full of
     * logs and shells has no free slot to stock crafted boxes in, so consume 2 logs and 2 shells
     * at the moment the box is needed instead of pre-crafting into inventory space.
     */
    private static ItemStack craftDepotBox(ManagedInventory depot) {
        if (countDepotMaterial(depot.inventory(), true) < 2 || countDepotMaterial(depot.inventory(), false) < 2) {
            return ItemStack.EMPTY;
        }
        consumeDepotMaterials(depot.inventory(), true, 2);
        consumeDepotMaterials(depot.inventory(), false, 2);
        return depot.inventory().save() ? new ItemStack(Items.SHULKER_BOX) : ItemStack.EMPTY;
    }

    private static boolean ensureDepotWorkbench(TargetInventory depot) {
        for (int slot = 0; slot <= PRIMARY_HOTBAR_END; slot++) {
            if (depot.main(slot).is(Items.CRAFTING_TABLE)) return true;
        }
        for (int slot = PRIMARY_LOOSE_START; slot < MAIN_SIZE; slot++) {
            if (depot.main(slot).is(Items.CRAFTING_TABLE)) {
                ItemStack table = depot.main(slot);
                depot.setMain(slot, depot.main(0));
                depot.setMain(0, table);
                return true;
            }
        }
        // The depot uses its internal crafting-table slot; logs are replenished before this call.
        ItemStack displaced = depot.main(0);
        if (!displaced.isEmpty()) {
            boolean moved = false;
            for (int slot = PRIMARY_LOOSE_START; slot < MAIN_SIZE; slot++) {
                if (depot.main(slot).isEmpty()) { depot.setMain(slot, displaced); moved = true; break; }
            }
            if (!moved) return false;
        }
        depot.setMain(0, new ItemStack(Items.CRAFTING_TABLE));
        return true;
    }

    private static boolean isLog(ItemStack stack) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        String path = id.getPath();
        return path.endsWith("_log") || path.endsWith("_stem") || path.endsWith("_hyphae");
    }

    private static ManagedInventory openOnlineDepotForCraft(MinecraftServer minecraftServer, UUID sourceId, UUID initiator) throws IOException {
        String name = depotName();
        ServerPlayer online = minecraftServer.getPlayerList().getPlayerByName(name);
        if (online != null) return online instanceof EntityPlayerMPFake ? new ManagedInventory(name, new OnlineInventory(online)) : null;
        ServerPlayer reference = sourceId == null ? null : minecraftServer.getPlayerList().getPlayer(sourceId);
        if (reference == null && initiator != null) reference = minecraftServer.getPlayerList().getPlayer(initiator);
        if (reference != null) {
            String key = name.toLowerCase(Locale.ROOT);
            if (supportsPlayersortRefactor()) AUTO_SPAWNED_DEPOT_NAMES.add(key);
            if (createFake(name, minecraftServer, reference.position(), reference.getYRot(), reference.getXRot(),
                    reference.serverLevel().dimension(), GameType.SURVIVAL, false)) {
                ServerPlayer spawned = minecraftServer.getPlayerList().getPlayerByName(name);
                if (spawned instanceof EntityPlayerMPFake) {
                    AUTO_SPAWNED_DEPOTS.add(spawned.getUUID());
                    return new ManagedInventory(name, new OnlineInventory(spawned));
                }
            } else if (supportsPlayersortRefactor()) {
                AUTO_SPAWNED_DEPOT_NAMES.remove(key);
                DEPOT_CLOSE_AFTER_LOGIN.remove(key);
            }
        }
        return new ManagedInventory(name, OfflineInventory.open(minecraftServer, name));
    }

    private static void addOwnMaterialSources(TargetInventory inventory, List<MaterialSource> result, boolean logs) {
        Set<String> keys = new LinkedHashSet<>();
        for (int slot = 0; slot < MAIN_SIZE; slot++) {
            ItemStack stack = inventory.main(slot);
            if (stack.isEmpty()) continue;
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
            String path = id.getPath();
            boolean matches = logs ? path.endsWith("_log") || path.endsWith("_stem") || path.endsWith("_hyphae")
                    : stack.is(Items.SHULKER_SHELL);
            if (matches && keys.add(itemKey(stack))) result.add(new MaterialSource(inventory, itemKey(stack)));
        }
    }

    private static List<MaterialSource> materialSources(MinecraftServer minecraftServer, boolean logs) throws IOException {
        Map<String, OfflineInventory> inventories = new LinkedHashMap<>();
        List<MaterialSource> result = new ArrayList<>();
        for (ResourceLocation id : BuiltInRegistries.ITEM.keySet()) {
            String path = id.getPath();
            boolean matches = logs ? path.endsWith("_log") || path.endsWith("_stem") || path.endsWith("_hyphae")
                    : id.equals(BuiltInRegistries.ITEM.getKey(Items.SHULKER_SHELL));
            if (!matches) continue;
            Item item = itemAt(id);
            if (item == null) continue;
            ItemStack material = new ItemStack(item);
            String name = route(material);
            if (minecraftServer.getPlayerList().getPlayerByName(name) != null) continue;
            OfflineInventory inventory = inventories.get(name);
            if (inventory == null) {
                inventory = OfflineInventory.openExisting(minecraftServer, name);
                if (inventory == null) continue;
                inventories.put(name, inventory);
            }
            result.add(new MaterialSource(inventory, itemKey(material)));
        }
        return result;
    }

    private static int available(List<MaterialSource> sources) {
        int total = 0;
        for (MaterialSource source : sources) {
            for (int slot = 0; slot < MAIN_SIZE; slot++) {
                ItemStack stack = source.inventory().main(slot);
                if (!stack.isEmpty() && itemKey(stack).equals(source.itemKey())) total += stack.getCount();
            }
        }
        return total;
    }

    private static void consume(List<MaterialSource> sources, int amount) {
        int left = amount;
        for (MaterialSource source : sources) {
            for (int slot = 0; slot < MAIN_SIZE && left > 0; slot++) {
                ItemStack stack = source.inventory().main(slot);
                if (stack.isEmpty() || !itemKey(stack).equals(source.itemKey())) continue;
                int used = Math.min(left, stack.getCount());
                stack.shrink(used);
                if (stack.isEmpty()) source.inventory().setMain(slot, ItemStack.EMPTY);
                left -= used;
            }
            if (left == 0) return;
        }
    }

    private static void notice(UUID sourceId, UUID initiator, String diagnostic, String translationKey, Object... args) {
        String translationId = "carpet.fga.fake_player_item_sort." + translationKey;
        String message = FGAText.raw(translationId, args);
        lastError = diagnostic;
        long now = System.currentTimeMillis();
        String key = translationKey + Arrays.deepToString(args) + "|" + sourceId + "|" + initiator;
        Long previous = NOTICE_TIMES.get(key);
        if (previous != null && now - previous < NOTICE_THROTTLE_MS) return;
        NOTICE_TIMES.put(key, now);
        if (NOTICE_TIMES.size() > 128) {
            NOTICE_TIMES.entrySet().removeIf(entry -> now - entry.getValue() > NOTICE_THROTTLE_MS * 6);
        }
        MinecraftServer minecraftServer = server;
        if (minecraftServer == null) return;
        Set<UUID> recipients = new LinkedHashSet<>();
        if (sourceId != null) recipients.add(sourceId);
        if (initiator != null) recipients.add(initiator);
        for (UUID recipient : recipients) {
            ServerPlayer player = minecraftServer.getPlayerList().getPlayer(recipient);
            if (player != null) player.sendSystemMessage(FGAText.text(translationId, args));
        }
    }

    private static void finishAutoSpawnedBatchIfComplete(ServerPlayer source, String batch, String itemKey) {
        Set<String> spawned = AUTO_SPAWNED_BY_BATCH.get(batch);
        if (spawned == null || spawned.isEmpty()) return;
        if (hasSourceItem(source, itemKey) || READY.stream().anyMatch(move -> move.batch().equals(batch))) return;
        MinecraftServer minecraftServer = server;
        if (minecraftServer == null) return;
        for (String name : spawned) {
            ServerPlayer player = minecraftServer.getPlayerList().getPlayerByName(name);
            if (player instanceof EntityPlayerMPFake fake) {
                fake.kill(net.minecraft.network.chat.Component.literal("FGA item sorting batch completed"));
            }
        }
        AUTO_SPAWNED_BY_BATCH.remove(batch);
    }

    private static boolean hasSourceItem(ServerPlayer source, String itemKey) {
        for (int i = 0; i < SOURCE_SLOT_COUNT; i++) {
            ItemStack stack = sourceStack(source.getInventory(), i);
            // Unopened mixed boxes will produce more empty boxes. Keep their auto-summoned
            // collector alive until the last box is processed instead of relogging per box.
            if (supportsPlayersortRefactor() && FakePlayerItemSortConfig.snapshot().quickShulker()
                    && isShulkerTarget(itemKey) && isShulkerBox(stack)) return true;
            if (itemKey(stack).equals(itemKey) || shulkerContainsItem(stack, itemKey)) return true;
        }
        return false;
    }

    private static boolean shulkerContainsItem(ItemStack stack, String itemKey) {
        if (!isShulkerBox(stack)) return false;
        for (ItemStack content : shulkerContents(stack)) {
            if (!content.isEmpty() && itemKey(content).equals(itemKey)) return true;
        }
        return false;
    }

    private static void persistCache() {
        if (!supportsExtendedFeatures() || cachePath == null) return;
        try {
            Files.createDirectories(cachePath.getParent());
            Path temp = cachePath.resolveSibling(cachePath.getFileName() + ".tmp");
            Files.writeString(temp, GSON.toJson(ROUTES), StandardCharsets.UTF_8);
            try {
                Files.move(temp, cachePath, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, cachePath, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            lastError = e.getMessage();
        }
    }

    private static Map<String, String> loadChineseTranslations() {
        try (InputStream input = FakePlayerItemSortManager.class.getClassLoader()
                .getResourceAsStream("assets/carpet-fga-addition/lang/minecraft-1.21.1-zh_cn.json")) {
            if (input == null) return Map.of();
            JsonObject object = JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8)).getAsJsonObject();
            Map<String, String> result = new HashMap<>();
            for (Map.Entry<String, JsonElement> entry : object.entrySet()) result.put(entry.getKey(), entry.getValue().getAsString());
            return Map.copyOf(result);
        } catch (Exception ignored) {
            return Map.of();
        }
    }

    private static void refreshDashboardSnapshot(MinecraftServer minecraftServer) {
        List<Map<String, Object>> items = new ArrayList<>();
        List<Map.Entry<String, String>> routes = new ArrayList<>(ROUTES.entrySet());
        routes.sort(Map.Entry.comparingByValue());
        for (Map.Entry<String, String> route : routes) {
            long count = 0;
            int lastIndex = -1;
            Map<String, Long> mixedContents = new TreeMap<>();
            for (int index = 0; index < 1000; index++) {
                String name = index == 0 ? route.getValue() : route.getValue() + "_" + index;
                TargetInventory inventory;
                ServerPlayer online = minecraftServer.getPlayerList().getPlayerByName(name);
                try {
                    if (online != null) {
                        if (!(online instanceof EntityPlayerMPFake)) break;
                        inventory = new OnlineInventory(online);
                    } else {
                        OfflineInventory offline = OfflineInventory.openExisting(minecraftServer, name);
                        if (offline == null) break;
                        inventory = offline;
                    }
                } catch (IOException ignored) { break; }
                lastIndex = index;
                for (int slot = 0; slot < MAIN_SIZE; slot++) {
                    ItemStack stack = inventory.main(slot);
                    count += countDashboardStack(stack, route.getKey());
                    if (MIXED_BOX_ROUTE_KEY.equals(route.getKey())) accumulateShulkerContents(stack, mixedContents);
                }
                ItemStack offhand = inventory.offhand();
                count += countDashboardStack(offhand, route.getKey());
                if (MIXED_BOX_ROUTE_KEY.equals(route.getKey())) accumulateShulkerContents(offhand, mixedContents);
            }
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("itemKey", route.getKey());
            entry.put("target", route.getValue());
            ItemStack displayStack = stackForKey(route.getKey());
            Map<String, String> names = new LinkedHashMap<>();
            names.put("server", serverDisplayName(route.getKey()));
            names.put("chinese", MIXED_BOX_ROUTE_KEY.equals(route.getKey()) ? "杂盒"
                    : displayStack.isEmpty() ? cleanItemKey(route.getKey()) : cleanDisplayName(displayStack, "chinese"));
            names.put("english", MIXED_BOX_ROUTE_KEY.equals(route.getKey()) ? "mixed shulker boxes"
                    : displayStack.isEmpty() ? cleanItemKey(route.getKey()) : cleanDisplayName(displayStack, "english"));
            String custom = displayStack.isEmpty() ? null : FakePlayerItemSortConfig.snapshot().names()
                    .get(BuiltInRegistries.ITEM.getKey(displayStack.getItem()).toString());
            names.put("custom", custom == null ? names.get("server") : custom);
            entry.put("names", names);
            entry.put("count", count);
            entry.put("lastIndex", lastIndex);
            if (MIXED_BOX_ROUTE_KEY.equals(route.getKey())) {
                List<Map<String, Object>> contents = new ArrayList<>();
                for (Map.Entry<String, Long> content : mixedContents.entrySet()) {
                    ItemStack contentStack = stackForKey(content.getKey());
                    Map<String, Object> contentEntry = new LinkedHashMap<>();
                    contentEntry.put("itemKey", content.getKey());
                    contentEntry.put("itemId", baseItemId(content.getKey()));
                    contentEntry.put("name", contentStack.isEmpty() ? cleanItemKey(content.getKey())
                            : serverDisplayName(content.getKey()));
                    contentEntry.put("count", content.getValue());
                    contents.add(contentEntry);
                }
                entry.put("contents", contents);
            }
            items.add(entry);
        }
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("jobs", JOBS.size()); root.put("queued", READY.size()); root.put("rebuildQueued", REBUILD_QUEUE.size()); root.put("cacheEntries", ROUTES.size());
        root.put("hits", HIT.get()); root.put("misses", MISS.get()); root.put("lastError", lastError); root.put("items", items);
        dashboardSnapshot = GSON.toJson(root);
        dashboardDirty = false;
    }

    private static long countDashboardStack(ItemStack stack, String itemKey) {
        if (stack.isEmpty()) return 0;
        if (MIXED_BOX_ROUTE_KEY.equals(itemKey)) return isShulkerBox(stack) ? stack.getCount() : 0;
        if (itemKey.startsWith(BOX_ROUTE_PREFIX)) itemKey = itemKey.substring(BOX_ROUTE_PREFIX.length());
        if (itemKey(stack).equals(itemKey)) return stack.getCount();
        if (!isShulkerBox(stack)) return 0;
        long count = 0;
        for (ItemStack content : shulkerContents(stack)) if (!content.isEmpty() && itemKey(content).equals(itemKey)) count += content.getCount();
        return count;
    }

    private static void accumulateShulkerContents(ItemStack stack, Map<String, Long> counts) {
        if (!isShulkerBox(stack)) return;
        for (ItemStack content : shulkerContents(stack)) {
            if (!content.isEmpty()) counts.merge(itemKey(content), (long) content.getCount(), Long::sum);
        }
    }

    private static String baseItemId(String key) {
        String itemKey = key.startsWith(BOX_ROUTE_PREFIX) ? key.substring(BOX_ROUTE_PREFIX.length()) : key;
        int separator = itemKey.indexOf('|');
        return separator < 0 ? itemKey : itemKey.substring(0, separator);
    }

    public static List<StockEntry> stockEntries() {
        MinecraftServer current = server;
        if (current != null) refreshDashboardSnapshot(current);
        JsonObject snapshot = JsonParser.parseString(dashboardSnapshot).getAsJsonObject();
        Map<String, MutableStockEntry> grouped = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        JsonArray entries = snapshot.getAsJsonArray("items");
        if (entries == null) return List.of();
        for (JsonElement element : entries) {
            if (!element.isJsonObject()) continue;
            JsonObject item = element.getAsJsonObject();
            String routeKey = item.get("itemKey").getAsString();
            String target = item.get("target").getAsString();
            if (MIXED_BOX_ROUTE_KEY.equals(routeKey)) {
                JsonArray contents = item.has("contents") ? item.getAsJsonArray("contents") : new JsonArray();
                for (JsonElement contentElement : contents) {
                    JsonObject content = contentElement.getAsJsonObject();
                    addStockEntry(grouped, content.get("itemId").getAsString(), content.get("name").getAsString(),
                            target, content.get("count").getAsLong());
                }
                continue;
            }
            String itemId = baseItemId(routeKey);
            ItemStack display = stackForKey(routeKey);
            String name = display.isEmpty() ? serverDisplayName(routeKey)
                    : cleanDisplayName(display, FakePlayerItemSortConfig.snapshot().targetLanguage());
            addStockEntry(grouped, itemId, name, target, item.get("count").getAsLong());
        }
        return grouped.values().stream().filter(entry -> entry.count > 0)
                .map(entry -> new StockEntry(entry.itemId, entry.name,
                        String.join(", ", entry.targets), entry.count))
                .toList();
    }

    private static void addStockEntry(Map<String, MutableStockEntry> grouped, String itemId, String name,
                                      String target, long count) {
        String safeName = name.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ').trim();
        String key = safeName.toLowerCase(Locale.ROOT);
        MutableStockEntry entry = grouped.computeIfAbsent(key, ignored -> new MutableStockEntry(itemId, safeName));
        entry.count += count;
        if (!entry.targets.contains(target)) entry.targets.add(target);
    }

    public static Path writeStockExport() throws IOException {
        List<StockEntry> entries = stockEntries();
        MinecraftServer current = server;
        if (current == null) throw new IOException("server is not loaded");
        String stamp = java.time.LocalDateTime.now()
                .format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS"));
        Path output = FGAWorldConfigPaths.current(current, "exports/playersort-stock-"
                + stamp + "-" + UUID.randomUUID().toString().substring(0, 8) + ".txt");
        StringBuilder text = new StringBuilder("物品\t数量\t分类假人\tID\n");
        for (StockEntry entry : entries) {
            text.append(entry.name()).append('\t').append(entry.count()).append('\t')
                    .append(entry.targets()).append('\t').append(entry.itemId()).append('\n');
        }
        Files.createDirectories(output.getParent());
        Path temp = output.resolveSibling(output.getFileName() + ".tmp");
        Files.writeString(temp, text, StandardCharsets.UTF_8);
        try {
            Files.move(temp, output, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException ignored) {
            Files.move(temp, output, StandardCopyOption.REPLACE_EXISTING);
        }
        return output;
    }

    public static String dashboardStockText() {
        JsonObject snapshot = JsonParser.parseString(dashboardSnapshot).getAsJsonObject();
        StringBuilder text = new StringBuilder("物品\t数量\t分类假人\n");
        JsonArray entries = snapshot.getAsJsonArray("items");
        if (entries == null) return text.toString();
        for (JsonElement element : entries) {
            JsonObject item = element.getAsJsonObject();
            JsonObject names = item.getAsJsonObject("names");
            String name = names.has("server") ? names.get("server").getAsString() : item.get("itemKey").getAsString();
            text.append(name.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ')).append('\t')
                    .append(item.get("count").getAsLong()).append('\t').append(item.get("target").getAsString()).append('\n');
        }
        return text.toString();
    }

    public record StockEntry(String itemId, String name, String targets, long count) {}
    //#if MC == 26.3
    //$$
    //$$     /** API v1: only registered sorter identities; no arbitrary playerdata access. */
    //$$     static Map<String, String> apiRoutes() {
    //$$         Map<String, String> result = new TreeMap<>();
    //$$         ROUTES.forEach((key, target) -> {
    //$$             if (target != null && !target.isBlank() && target.length() <= 64 && baseItemId(key).length() <= 256)
    //$$                 result.put(target, baseItemId(key));
    //$$         });
    //$$         return result;
    //$$     }

    //$$     static String apiChineseMaterialName(String itemId) {
    //$$         ItemStack stack = stackForKey(itemId+"|{}");
    //$$         String name = stack.isEmpty() ? null : CHINESE_TRANSLATIONS.get(stack.getItem().getDescriptionId());
    //$$         if (name == null || name.isBlank()) throw new IllegalArgumentException("INVALID_ITEM");
    //$$         return normalize(name);
    //$$     }
    //$$
    //$$     static List<String> apiMaterialBases(String itemId) {
    //$$         return apiMaterialRoutes(itemId).values().stream()
    //$$                 .filter(base -> base != null && !base.isBlank() && base.length() <= 64).distinct().toList();
    //$$     }
    //$$
    //$$     private static Map<String,String> apiMaterialRoutes(String itemId) {
    //$$         Map<String,String> result = new LinkedHashMap<>();
    //$$         ROUTES.entrySet().stream().filter(entry -> baseItemId(entry.getKey()).equals(itemId)
    //$$                 || entry.getKey().equals(MIXED_BOX_ROUTE_KEY)).sorted(Map.Entry.comparingByKey())
    //$$                 .forEach(entry -> result.put(entry.getKey(),entry.getValue()));
    //$$         // Do not register speculative names. Reuse the sorter's actual naming and box route rules.
    //$$         for (String key : List.of(itemId+"|{}",BOX_ROUTE_PREFIX+itemId+"|{}",MIXED_BOX_ROUTE_KEY)) {
    //$$             String generated = computedRouteForKey(key);
    //$$             if (!result.containsValue(generated)) result.put("generated:"+key,generated);
    //$$         }
    //$$         try {
    //$$             String chinese = apiChineseMaterialName(itemId);
    //$$             if (!result.containsValue(chinese)) result.put("chinese:"+itemId,chinese);
    //$$         } catch (IllegalArgumentException ignored) { /* Modded items may have no Chinese translation. */ }
    //$$         return result;
    //$$     }
    //$$
    //$$     private static boolean apiMatchesFamily(String name,String base) {
    //$$         return base != null && (name.equals(base) || name.startsWith(base+"_")
    //$$                 && name.substring(base.length()+1).matches("[1-9][0-9]{0,2}"));
    //$$     }
    //$$
    //$$     static void apiRememberMaterial(String name,String itemId) {
    //$$         // Called only after identity, equipment and complete snapshot validation. Preserve old routes.
    //$$         for (var entry : apiMaterialRoutes(itemId).entrySet()) {
    //$$             if (!apiMatchesFamily(name,entry.getValue())) continue;
    //$$             String key = entry.getKey();
    //$$             if (key.startsWith("chinese:")) return; // Keep explicit Chinese candidates out of configured routes.
    //$$             if (key.startsWith("generated:")) key = key.substring("generated:".length());
    //$$             if (ROUTES.putIfAbsent(key,entry.getValue()) == null) dashboardDirty = true;
    //$$             return;
    //$$         }
    //$$     }
    //$$
    //$$     static void apiValidateTarget(MinecraftServer current, String name) {
    //$$         apiValidateTarget(current,name,null);
    //$$     }
    //$$
    //$$     static void apiValidateTarget(MinecraftServer current,String name,String materialId) {
    //$$         if (name == null || name.isBlank() || name.length() > 64) throw new IllegalArgumentException("INVALID_TARGET");
    //$$         if (PlayerSortHeadRestock.quarantined(name)) throw new IllegalArgumentException("TRANSFER_FAILED");
    //$$         boolean registered = ROUTES.values().stream().anyMatch(base -> apiMatchesFamily(name,base));
    //$$         if (!registered && materialId != null)
    //$$             registered = apiMaterialBases(materialId).stream().anyMatch(base -> apiMatchesFamily(name,base));
    //$$         if (!registered || skipped(current, name)) throw new IllegalArgumentException("INVALID_TARGET");
    //$$         UUID offline = UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(StandardCharsets.UTF_8));
    //$$         if (!OfflineInventory.uuidFor(current, name).equals(offline)) throw new IllegalArgumentException("PROTECTED_TARGET");
    //$$         ServerPlayer online = current.getPlayerList().getPlayerByName(name);
    //$$         if (online != null && (!(online instanceof EntityPlayerMPFake fake) || fake.isAShadow)) throw new IllegalArgumentException("PROTECTED_TARGET");
    //$$         if (online != null && (JOBS.containsKey(online.getUUID()) || PlayerPossessionManager.isParticipant(online)))
    //$$             throw new IllegalArgumentException("TARGET_BUSY");
    //$$     }
    //$$
    //$$     static Path apiDataPath(MinecraftServer current, String name) throws IOException {
    //$$         return apiDataPath(current,name,null);
    //$$     }
    //$$
    //$$     static Path apiDataPath(MinecraftServer current,String name,String materialId) throws IOException {
    //$$         apiValidateTarget(current,name,materialId);
    //$$         return OfflineInventory.playerDataPath(current, OfflineInventory.uuidFor(current, name));
    //$$     }
    //$$
    //$$     static ItemStack[] apiSnapshot(MinecraftServer current, String name, CompoundTag offlineData) {
    //$$         return apiSnapshot(current,name,offlineData,null);
    //$$     }
    //$$
    //$$     static ItemStack[] apiSnapshot(MinecraftServer current,String name,CompoundTag offlineData,String materialId) {
    //$$         apiValidateTarget(current,name,materialId);
    //$$         ServerPlayer online = current.getPlayerList().getPlayerByName(name);
    //$$         if (online == null && (offlineData == null || !name.equals(offlineData.getStringOr("fgaOfflineSorterName", ""))))
    //$$             throw new IllegalArgumentException("UNVERIFIED_TARGET");
    //$$         TargetInventory inventory = online == null ? null : new OnlineInventory(online);
    //$$         ItemStack[] result = new ItemStack[37];
    //$$         if (online == null) {
    //$$             return PlayerSortInventoryApi.decodeOfflineInventory(current.registryAccess(), offlineData);
    //$$         }
    //$$         for (int i = 0; i < 36; i++) result[i] = inventory.main(i).copy();
    //$$         result[36] = inventory.offhand().copy();
    //$$         return result;
    //$$     }
    //$$
    //$$     static boolean apiSpawn(MinecraftServer current,ServerPlayer actor,String name,String materialId) {
    //$$         apiValidateTarget(current,name,materialId);
    //$$         if (!CarpetSettings.allowSpawningOfflinePlayers) throw new IllegalArgumentException("SPAWN_DISABLED");
    //$$         return createFake(name, current, actor.position(), actor.getYRot(), actor.getXRot(),
    //$$                 actor.level().dimension(), GameType.SPECTATOR, false);
    //$$     }
    //$$
    //$$     static void apiSetSlot(ServerPlayer target, int slot, ItemStack stack) {
    //$$         if (slot == 36) new OnlineInventory(target).setOffhand(stack);
    //$$         else target.getInventory().setItem(slot, stack);
    //$$         target.getInventory().setChanged();
    //$$         markDashboardDirty();
    //$$     }
    //$$
    //$$     static void apiCloseOwned(MinecraftServer current, String name) {
    //$$         ServerPlayer target = current.getPlayerList().getPlayerByName(name);
    //$$         if (!(target instanceof EntityPlayerMPFake fake) || fake.isAShadow || JOBS.containsKey(target.getUUID())
    //$$                 || PlayerPossessionManager.isParticipant(target)
    //$$                 || AUTO_SPAWNED_BY_BATCH.values().stream().anyMatch(names -> names.contains(name))) return;
    //$$         apiSpawnResolved(name);
    //$$         stopFake(target);
    //$$     }
    //$$
    //$$     static String apiMaterialHead(String name,String itemId) {
    //$$         return apiMaterialRoutes(itemId).entrySet().stream().filter(entry->{
    //$$             String key=entry.getKey();
    //$$             if (key.startsWith("generated:")) key=key.substring("generated:".length());
    //$$             return key.startsWith("chinese:") || !isRawBoxRoute(key);
    //$$         }).map(Map.Entry::getValue).filter(base -> apiMatchesFamily(name,base))
    //$$                 .max(Comparator.comparingInt(String::length)).orElseGet(()->computedRouteForKey(itemId+"|{}"));
    //$$     }
    //$$
    //$$     static Map<String,String> apiPrimaryRoutes() {
    //$$         Map<String,String> result=new TreeMap<>();
    //$$         ROUTES.forEach((key,name)->{
    //$$             if (!isRawBoxRoute(key)) result.put(name,baseItemId(key));
    //$$         });
    //$$         return result;
    //$$     }
    //$$
    //$$     static void apiSpawnResolved(String name) {
    //$$         PENDING_SORTER_SPAWNS.remove(name.toLowerCase(Locale.ROOT));
    //$$     }
    //$$
    //#endif

    private static final class MutableStockEntry {
        private final String itemId;
        private final String name;
        private final List<String> targets = new ArrayList<>();
        private long count;

        private MutableStockEntry(String itemId, String name) {
            this.itemId = itemId;
            this.name = name;
        }
    }

    public static String dashboardJson() {
        return dashboardSnapshot;
    }

    public static String status() {
        return "jobs=" + JOBS.size() + ", queue=" + READY.size() + ", cache=" + ROUTES.size()
                + ", hits=" + HIT.get() + ", misses=" + MISS.get();
    }

    public static net.minecraft.network.chat.MutableComponent statusText() {
        return FGAText.text("carpet.fga.fake_player_item_sort.runtime_status",
                JOBS.size(), READY.size(), ROUTES.size(), HIT.get(), MISS.get());
    }

    private static long sorterMoveIntervalTicks() {
        return Long.parseLong(FakePlayerItemSortConfig.snapshot().speed());
    }

    private interface TargetInventory {
        ItemStack main(int slot);
        void setMain(int slot, ItemStack stack);
        ItemStack offhand();
        void setOffhand(ItemStack stack);
        boolean save();
    }

    private static final class OnlineInventory implements TargetInventory {
        private final ServerPlayer player;

        private OnlineInventory(ServerPlayer player) {
            this.player = player;
        }

        private ServerPlayer player() {
            return player;
        }

        @Override
        public ItemStack main(int slot) {
            return player.getInventory().getItem(slot);
        }

        @Override
        public void setMain(int slot, ItemStack stack) {
            player.getInventory().setItem(slot, stack);
        }

        @Override
        public ItemStack offhand() {
            return sourceStack(player.getInventory(), SOURCE_OFFHAND_SLOT);
        }

        @Override
        public void setOffhand(ItemStack stack) {
            setSourceStack(player.getInventory(), SOURCE_OFFHAND_SLOT, stack);
        }

        @Override
        public boolean save() {
            player.getInventory().setChanged();
            return true;
        }
    }

    private static final class OfflineInventory implements TargetInventory {
        private final MinecraftServer server;
        private final Path path;
        private final CompoundTag data;
        private final ItemStack[] main = new ItemStack[MAIN_SIZE];
        private ItemStack offhand = ItemStack.EMPTY;
        private final boolean existing;

        private OfflineInventory(MinecraftServer server, Path path, CompoundTag data, boolean existing) {
            this.server = server;
            this.path = path;
            this.data = data;
            this.existing = existing;
            Arrays.fill(main, ItemStack.EMPTY);
            readInventory();
        }

        private static CompoundTag readCompressed(Path path) throws IOException {
            //#if MC >= 1.20.2
            return NbtIo.readCompressed(path, NbtAccounter.unlimitedHeap());
            //#else
            //$$ return NbtIo.readCompressed(path.toFile());
            //#endif
        }

        private static void writeCompressed(CompoundTag data, Path path) throws IOException {
            //#if MC >= 1.20.2
            NbtIo.writeCompressed(data, path);
            //#else
            //$$ NbtIo.writeCompressed(data, path.toFile());
            //#endif
        }

        private static ItemStack decodeItemStack(HolderLookup.Provider registry, CompoundTag entry) {
            //#if MC >= 1.21.8
            //$$ return ItemStack.OPTIONAL_CODEC
            //$$         .parse(registry.createSerializationContext(NbtOps.INSTANCE), entry)
            //$$         .result().orElse(ItemStack.EMPTY);
            //#elseif MC >= 1.21.5
            //$$ return ItemStack.parse(registry, entry).orElse(ItemStack.EMPTY);
            //#elseif MC >= 1.20.5
            return ItemStack.parseOptional(registry, entry);
            //#else
            //$$ return ItemStack.of(entry);
            //#endif
        }

        private static CompoundTag encodeItemStack(HolderLookup.Provider registry, ItemStack stack) {
            //#if MC >= 1.21.8
            //$$ return ItemStack.OPTIONAL_CODEC
            //$$         .encodeStart(registry.createSerializationContext(NbtOps.INSTANCE), stack)
            //$$         .result().filter(CompoundTag.class::isInstance).map(CompoundTag.class::cast)
            //$$         .orElseThrow(() -> new IllegalStateException("could not encode sorter item stack"));
            //#elseif MC >= 1.20.5
            return (CompoundTag) stack.save(registry);
            //#else
            //$$ return stack.save(new CompoundTag());
            //#endif
        }

        static OfflineInventory open(MinecraftServer server, String name) throws IOException {
            //#if MC == 26.3
            //$$ if (PlayerSortOfflineWithdrawal.isLocked(name)) throw new IOException("inventory withdrawal in progress");
            //#endif
            UUID uuid = uuidFor(server, name);
            Path path = playerDataPath(server, uuid);
            if (Files.exists(path)) return new OfflineInventory(server, path, readCompressed(path), true);
            CompoundTag data = new CompoundTag();
            data.put("Inventory", new ListTag());
            data.putString("fgaOfflineSorterName", name);
            return new OfflineInventory(server, path, data, false);
        }

        static OfflineInventory openExisting(MinecraftServer server, String name) throws IOException {
            //#if MC == 26.3
            //$$ if (PlayerSortOfflineWithdrawal.isLocked(name)) throw new IOException("inventory withdrawal in progress");
            //#endif
            UUID uuid = uuidFor(server, name);
            Path path = playerDataPath(server, uuid);
            if (!Files.exists(path)) return null;
            return new OfflineInventory(server, path, readCompressed(path), true);
        }

        private static Path playerDataPath(MinecraftServer server, UUID uuid) throws IOException {
            Path legacy = server.getWorldPath(LevelResource.ROOT).resolve("playerdata").resolve(uuid + ".dat");
            if (!supportsPlayersortRefactor()) return legacy;
            Path actual = server.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(uuid + ".dat");
            if (!actual.normalize().equals(legacy.normalize()) && Files.exists(legacy)) {
                // Old FGA builds wrote outside 26.3's vanilla players/data directory. Do not
                // overwrite or silently choose between two inventories; preserve both for recovery.
                throw new IOException("legacy sorter playerdata requires recovery before sorting: " + uuid);
            }
            return actual;
        }

        private Path path() { return path; }

        private static UUID uuidFor(MinecraftServer server, String name) {
            ServerPlayer online = server.getPlayerList().getPlayerByName(name);
            if (online != null) {
                LOCAL_PROFILE_UUIDS.put(name.toLowerCase(Locale.ROOT), online.getUUID());
                return online.getUUID();
            }
            UUID cached = LOCAL_PROFILE_UUIDS.get(name.toLowerCase(Locale.ROOT));
            if (cached != null) return cached;
            return UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(StandardCharsets.UTF_8));
        }

        private void readInventory() {
            HolderLookup.Provider registry = server.registryAccess();
            //#if MC >= 1.21.5
            //$$ ListTag inventory = data.getListOrEmpty("Inventory");
            //#else
            ListTag inventory = data.getList("Inventory", Tag.TAG_COMPOUND);
            //#endif
            for (int i = 0; i < inventory.size(); i++) {
                //#if MC >= 1.21.5
                //$$ CompoundTag entry = inventory.getCompoundOrEmpty(i);
                //$$ int slot = entry.getByteOr("Slot", (byte) 0);
                //#if MC >= 1.21.8
                //$$ ItemStack stack = ItemStack.OPTIONAL_CODEC
                //$$         .parse(registry.createSerializationContext(NbtOps.INSTANCE), entry)
                //$$         .result().orElse(ItemStack.EMPTY);
                //#else
                //$$ ItemStack stack = ItemStack.parse(registry, entry).orElse(ItemStack.EMPTY);
                //#endif
                //#else
                CompoundTag entry = inventory.getCompound(i);
                int slot = entry.getByte("Slot");
                ItemStack stack = decodeItemStack(registry, entry);
                //#endif
                if (stack.isEmpty()) continue;
                if (slot >= 0 && slot < MAIN_SIZE) main[slot] = stack;
                else if (slot == OFFHAND_NBT_SLOT) offhand = stack;
            }
        }

        @Override
        public ItemStack main(int slot) {
            return main[slot];
        }

        @Override
        public void setMain(int slot, ItemStack stack) {
            main[slot] = stack;
        }

        @Override
        public ItemStack offhand() {
            return offhand;
        }

        @Override
        public void setOffhand(ItemStack stack) {
            offhand = stack;
        }

        @Override
        public boolean save() {
            try {
                HolderLookup.Provider registry = server.registryAccess();
                ListTag kept = new ListTag();
                //#if MC >= 1.21.5
                //$$ ListTag original = data.getListOrEmpty("Inventory");
                //#else
                ListTag original = data.getList("Inventory", Tag.TAG_COMPOUND);
                //#endif
                for (int i = 0; i < original.size(); i++) {
                    //#if MC >= 1.21.5
                    //$$ CompoundTag entry = original.getCompoundOrEmpty(i);
                    //$$ int slot = entry.getByteOr("Slot", (byte) 0);
                    //#else
                    CompoundTag entry = original.getCompound(i);
                    int slot = entry.getByte("Slot");
                    //#endif
                    if ((slot >= 0 && slot < MAIN_SIZE) || slot == OFFHAND_NBT_SLOT) continue;
                    kept.add(entry.copy());
                }
                for (int slot = 0; slot < MAIN_SIZE; slot++) addStack(kept, registry, slot, main[slot]);
                addStack(kept, registry, OFFHAND_NBT_SLOT, offhand);
                data.put("Inventory", kept);

                Files.createDirectories(path.getParent());
                Path temp = path.resolveSibling(path.getFileName() + ".tmp");
                writeCompressed(data, temp);
                try {
                    Files.move(temp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException e) {
                    Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING);
                }
                return true;
            } catch (IOException | RuntimeException e) {
                lastError = "offline playerdata save failed" + (existing ? "" : " for new target") + ": " + e.getMessage();
                return false;
            }
        }

        private static void addStack(ListTag list, HolderLookup.Provider registry, int slot, ItemStack stack) {
            if (stack.isEmpty()) return;
            //#if MC >= 1.21.8
            //$$ CompoundTag saved = ItemStack.OPTIONAL_CODEC
            //$$         .encodeStart(registry.createSerializationContext(NbtOps.INSTANCE), stack)
            //$$         .result().filter(CompoundTag.class::isInstance).map(CompoundTag.class::cast)
            //$$         .orElseThrow(() -> new IllegalStateException("could not encode sorter item stack"));
            //#else
            CompoundTag saved = encodeItemStack(registry, stack);
            //#endif
            saved.putByte("Slot", (byte) slot);
            list.add(saved);
        }
    }

    private record SourceMove(String sourceKey, String itemKey, String routeKey, ItemStack routeStack, MoveKind kind) {}

    private record OverflowContext(ServerPlayer source, String batch) {}

    private record ManagedInventory(String name, TargetInventory inventory) {}

    private record MaterialSource(TargetInventory inventory, String itemKey) {}

    private record PlannedMove(UUID source, UUID initiator, int slot, String target, String sourceKey, String itemKey,
                               String batch, MoveKind kind, Job owner, ItemStack snapshot) {}

    private record RebuildRequest(String itemKey, String target, UUID source, UUID initiator, boolean all) {}

    private static final class Job {
        private final UUID player;
        private final boolean continuous;
        private final UUID initiator;
        private final boolean depotCleanup;
        private volatile boolean pending;
        private volatile long pauseUntilTick;

        private Job(UUID player, boolean continuous, UUID initiator) {
            this(player, continuous, initiator, false);
        }

        private Job(UUID player, boolean continuous, UUID initiator, boolean depotCleanup) {
            this.player = player;
            this.continuous = continuous;
            this.initiator = initiator;
            this.depotCleanup = depotCleanup;
        }

        UUID player() { return player; }
        boolean continuous() { return continuous; }
        UUID initiator() { return initiator; }
        boolean depotCleanup() { return depotCleanup; }
        boolean pending() { return pending; }
        void pending(boolean value) { pending = value; }
        boolean coolingDown(long tick) { return tick < pauseUntilTick; }
        void pauseUntil(long tick) { pauseUntilTick = Math.max(pauseUntilTick, tick); }
    }
}
//#endif

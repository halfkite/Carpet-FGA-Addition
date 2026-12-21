package carpet.fga.probe;

import carpet.fga.FGASettings;
import carpet.fga.VillagerPerformanceConfig;
import carpet.fga.VillagerPerformanceConfig.Kind;
import carpet.fga.VillagerPerformanceConfig.Target;
import carpet.fga.VillagerPerformanceConfig.TradeMode;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.level.block.Blocks;

import java.util.Arrays;
import java.util.Locale;
import java.util.UUID;

/** Test addon, only run in a new, disposable dedicated server. */
public final class VillagerProbe implements ModInitializer {
    private final Villager[] villagers = new Villager[2000];
    private final long[] samples = new long[600];
    private int tick;
    private long start;
    private boolean done;

    @Override public void onInitialize() {
        if (!Boolean.getBoolean("fga.disposableVillagerTest")) throw new IllegalStateException("Test world required");
        ServerTickEvents.START_SERVER_TICK.register(s -> start = System.nanoTime());
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            long elapsed = System.nanoTime() - start;
            if (done) return;
            try {
                step(server, server.overworld(), elapsed);
            } catch (Throwable failure) {
                failure.printStackTrace();
                System.out.println("VILLAGER_ERROR " + failure);
                done = true;
                server.halt(false);
            }
        });
    }

    private static BlockPos pos(int i) {
        return new BlockPos(i % 50 * 2 - 50, 100, i / 50 * 2 - 40);
    }

    private static void check(boolean success, String message) {
        if (!success) throw new AssertionError(message);
    }

    private void step(MinecraftServer server, ServerLevel level, long elapsed) throws Exception {
        tick++;
        if (tick == 5) {
            FGASettings.villagerPerformanceOptimization = "true";
            VillagerPerformanceConfig.setTradeMode(TradeMode.STATIC);
            VillagerPerformanceConfig.add(Target.TRADE, Kind.BLOCK, "minecraft:emerald_block");
            for (int x = -4; x <= 3; x++) for (int z = -3; z <= 2; z++) level.setChunkForced(x, z, true);
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "time set 3000");
        }
        if (tick == 50) {
            for (int i = 0; i < villagers.length; i++) {
                BlockPos p = pos(i);
                level.setBlock(p.below(), Blocks.EMERALD_BLOCK.defaultBlockState(), 2);
                level.setBlock(p.south(), Blocks.LECTERN.defaultBlockState(), 2);
            }
        }
        if (tick == 90) {
            for (int i = 0; i < villagers.length; i++) {
                BlockPos p = pos(i);
                Villager v = new Villager(EntityTypes.VILLAGER, level);
                v.setUUID(UUID.nameUUIDFromBytes(("fga-villager-" + i).getBytes(java.nio.charset.StandardCharsets.UTF_8)));
                v.setPos(p.getX()+0.5, p.getY(), p.getZ()+0.5);
                v.setVillagerData(v.getVillagerData().withProfession(level.registryAccess(), VillagerProfession.LIBRARIAN));
                v.setVillagerXp(10);
                v.refreshBrain(level);
                var work = level.getPoiManager().take(v.getVillagerData().profession().value().heldJobSite(),
                        (type, at) -> at.equals(p.south()), p.south(), 0).orElseThrow();
                v.getBrain().setMemory(MemoryModuleType.JOB_SITE, GlobalPos.of(level.dimension(), work));
                check(level.addFreshEntity(v), "spawn " + i);
                check(!v.getOffers().isEmpty(), "offers " + i);
                villagers[i] = v;
            }
            System.out.println("VILLAGER_CREATED " + villagers.length);
            server.tickRateManager().requestGameToSprint(4000);
        }
        if (tick < 100) return;
        int phase = (tick - 100) / 1000;
        int index = (tick - 100) % 1000;
        if (index == 0 && phase == 1) {
            VillagerPerformanceConfig.add(Target.TRADE, Kind.NAME, "Bench");
            for (var v : villagers) v.setCustomName(Component.literal("Bench"));
            VillagerPerformanceConfig.remove(Target.TRADE, Kind.BLOCK, "minecraft:emerald_block");
        }
        if (index == 0 && phase == 2) {
            for (var v : villagers) {
                v.releasePoi(MemoryModuleType.JOB_SITE);
                v.getBrain().eraseMemory(MemoryModuleType.JOB_SITE);
                level.setBlock(v.blockPosition().south(), Blocks.AIR.defaultBlockState(), 2);
            }
        }
        if (index < 400) return;
        samples[index - 400] = elapsed;
        if (index != 999) return;
        for (int i = 0; i < villagers.length; i++) {
            var v = villagers[i];
            check(v.isAlive() && v.tickCount >= tick - 92 && v.blockPosition().equals(pos(i)), "not ticking " + i + " " + v.tickCount);
            check(v.getVillagerData().profession().is(VillagerProfession.LIBRARIAN), "lost job " + i);
            check(v.getBrain().hasMemoryValue(MemoryModuleType.JOB_SITE) == (phase != 2), "unexpected binding " + i);
        }
        String mode = new String[]{"block-bound", "name-bound", "name-unbound"}[phase];
        System.out.println("VILLAGER_SAMPLES " + mode + " " + Arrays.toString(samples));
        Arrays.sort(samples);
        System.out.printf(Locale.ROOT, "VILLAGER_RESULT %s count=%d n=%d mean=%.3f p50=%.3f p95=%.3f p99=%.3f max=%.3f%n",
                mode, villagers.length, samples.length, Arrays.stream(samples).average().orElseThrow()/1e6,
                samples[299]/1e6, samples[569]/1e6, samples[593]/1e6, samples[599]/1e6);
        if (phase == 2) {
            done = true;
            System.out.println("VILLAGER_COMPLETE");
            server.halt(false);
        }
    }
}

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

import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.level.block.Block;

/** Behavioral checks run in an isolated server with real villager ticks. */
public final class WorkstationProbe implements ModInitializer {
    private int tick;
    private boolean done;
    private Villager a, b, c, d, e, f, g, h, night, baby, idle;
    private final BlockPos origin = new BlockPos(0, 100, 0);

    @Override public void onInitialize() {
        if (!Boolean.getBoolean("fga.disposableVillagerTest")) throw new IllegalStateException("Test world required");
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (done) return;
            try {
                step(server, server.overworld());
            } catch (Throwable failure) {
                failure.printStackTrace();
                System.out.println("VILLAGER_ERROR " + failure);
                done = true;
                server.halt(false);
            }
        });
    }

    private static void check(boolean ok, String msg) {
        if (!ok) throw new AssertionError(msg);
        System.out.println("VILLAGER_CHECK " + msg);
    }

    private Villager make(ServerLevel level, int x) {
        BlockPos p = origin.offset(x, 0, 0);
        level.setBlock(p.below(), Blocks.EMERALD_BLOCK.defaultBlockState(), 2);
        Villager v = new Villager(EntityTypes.VILLAGER, level);
        v.setPos(x + 0.5, 100, 0.5);
        v.setVillagerData(v.getVillagerData().withProfession(level.registryAccess(), VillagerProfession.LIBRARIAN));
        v.setVillagerXp(10);
        v.refreshBrain(level);
        if (!level.addFreshEntity(v)) throw new AssertionError("spawn");
        return v;
    }

    private void place(ServerLevel level, int x, Block block) {
        level.setBlock(origin.offset(x, 0, 1), block.defaultBlockState(), 3);
    }

    private static boolean bound(Villager v) { return v.getBrain().hasMemoryValue(MemoryModuleType.JOB_SITE); }
    private static void use(Villager v) { v.getOffers().get(0).increaseUses(); }
    private static int uses(Villager v) { return v.getOffers().get(0).getUses(); }
    private static void time(MinecraftServer s, int value) {
        s.getCommands().performPrefixedCommand(s.createCommandSourceStack(), "time set " + value);
    }

    private void step(MinecraftServer s, ServerLevel level) throws Exception {
        if (Boolean.getBoolean("fga.removedSite") && tick >= 45) {
            switch (++tick) {
                case 65 -> {
                    var p = origin.south();
                    a = make(level, 0);
                    level.getPoiManager().take(a.getVillagerData().profession().value().heldJobSite(),
                            (type, at) -> at.equals(p), p, 0).orElseThrow();
                    a.getBrain().setMemory(MemoryModuleType.JOB_SITE, GlobalPos.of(level.dimension(), p));
                    s.tickRateManager().requestGameToSprint(200);
                }
                case 135 -> {
                    check(bound(a) && a.getBrain().isActive(Activity.WORK), "work time with an initial reservation");
                    place(level, 0, Blocks.AIR);
                }
                case 142 -> {
                    use(a);
                    check(uses(a) == 1 && level.getBlockState(origin.south()).isAir(), "trade used without lectern");
                }
                case 210 -> {
                    System.out.println("VILLAGER_RESULT removed-site uses=" + uses(a) + " bound=" + bound(a));
                    done = true;
                    System.out.println("VILLAGER_COMPLETE");
                    s.halt(false);
                }
            }
            return;
        }
        switch (++tick) {
            case 5 -> {
                FGASettings.villagerPerformanceOptimization = "true";
                VillagerPerformanceConfig.setTradeMode(TradeMode.STATIC);
                VillagerPerformanceConfig.add(Target.TRADE, Kind.BLOCK, "minecraft:emerald_block");
                VillagerPerformanceConfig.add(Target.TRADE, Kind.NAME, "Bench");
                for (int x = -1; x <= 3; x++) level.setChunkForced(x, 0, true);
                time(s, 27000);
            }
            case 45 -> {
                place(level, 0, Blocks.LECTERN);
                place(level, 5, Blocks.COMPOSTER);
                place(level, 12, Blocks.LECTERN);
                place(level, 16, Blocks.LECTERN);
                place(level, 20, Blocks.LECTERN);
                place(level, 26, Blocks.LECTERN);
                place(level, 32, Blocks.LECTERN);
            }
            case 65 -> {
                a = make(level, 0); b = make(level, 5); c = make(level, 10);
                d = make(level, 16); e = make(level, 20); f = make(level, 26);
                g = make(level, 32); h = make(level, 33);
                for (var v : new Villager[]{a, b, c, g, h}) use(v);
                s.tickRateManager().requestGameToSprint(800);
            }
            case 106 -> {
                check(bound(a) && bound(d) && bound(e) && bound(f), "bound within 40 ticks");
                check(!bound(b) && !bound(c), "wrong and out-of-reach blocks ignored");
                check(bound(g) != bound(h), "single ticket for two competing villagers");
            }
            case 155 -> {
                check(uses(a) == 0 && a.getBrain().isActive(Activity.WORK), "valid workstation restocked");
                check(uses(b) == 1 && uses(c) == 1, "no free restocks");
                check(uses(g) + uses(h) == 1, "only one trader restocked");
                place(level, 16, Blocks.AIR);
                place(level, 20, Blocks.COMPOSTER);
                place(level, 26, Blocks.AIR);
                place(level, 5, Blocks.LECTERN);
                e.setCustomName(Component.literal("Bench"));
                level.setBlock(e.blockPosition().below(), Blocks.STONE.defaultBlockState(), 3);
                e.setPos(20.75, 100, 0.5);
            }
            case 162 -> {
                check(e.getX() == 20.5, "name survives floor replacement");
                check(bound(d), "removal does not poll idle job site");
                use(d); use(e); use(f);
                time(s, 51000);
            }
            case 240 -> {
                check(!bound(d) && !bound(e) && !bound(f), "removed and replaced sites forgotten");
                check(uses(d) == 1 && uses(e) == 1 && uses(f) == 1, "day change cannot bypass validation");
                check(bound(b) && uses(b) == 0, "reacquired and restocked");
                place(level, 16, Blocks.LECTERN);
                e.setCustomName(Component.literal("Other"));
                e.setPos(20.75, 100, 0.5);
                level.setBlock(a.blockPosition().below(), Blocks.STONE.defaultBlockState(), 3);
                a.setPos(0.75, 100, 0.5);
            }
            case 241 -> {
                check(e.getX() != 20.5, "renaming releases static anchor");
                check(a.getX() != 0.5, "floor replacement releases static anchor");
                a.setCustomName(Component.literal("Bench"));
            }
            case 250 -> {
                a.setPos(0.5, 100, 0.5);
            }
            case 251 -> {
                check(a.getX() != 0.5, "negative name cache invalidated");
                VillagerPerformanceConfig.remove(Target.TRADE, Kind.NAME, "Bench");
                a.setPos(0.5, 100, 0.5);
            }
            case 252 -> {
                check(a.getX() == 0.5, "configuration releases static anchor");
                level.setBlock(a.blockPosition().below(), Blocks.EMERALD_BLOCK.defaultBlockState(), 3);
            }
            case 255 -> a.setPos(0.75, 100, 0.5);
            case 256 -> check(a.getX() == 0.5, "negative floor cache invalidated");
            case 335 -> {
                check(bound(d) && uses(d) == 0, "broken and rebuilt workstation");
                VillagerPerformanceConfig.setTradeMode(TradeMode.AI);
                level.setBlock(origin.offset(16, -1, 4), Blocks.EMERALD_BLOCK.defaultBlockState(), 3);
                d.setPos(16.5, 100, 4.5);
                use(d);
                time(s, 75000);
            }
            case 430 -> {
                check(!bound(d) && uses(d) == 1, "moved away in AI mode");
                check(level.getPoiManager().take(d.getVillagerData().profession().value().heldJobSite(),
                        (type, p) -> p.equals(origin.offset(16, 0, 1)), origin.offset(16, 0, 1), 0).isPresent(),
                        "old reservation released");
                time(s, 90000);
                VillagerPerformanceConfig.setTradeMode(TradeMode.STATIC);
                for (int x : new int[]{40, 44, 48}) place(level, x, Blocks.LECTERN);
            }
            case 440 -> {
                night = make(level, 40);
                use(night);
                baby = make(level, 44);
                baby.setAge(-10000);
                idle = make(level, 48);
                idle.setVillagerData(idle.getVillagerData().withProfession(level.registryAccess(), VillagerProfession.NONE));
            }
            case 530 -> {
                check(bound(night) && uses(night) == 1, "no restock at night");
                check(!bound(baby) && !bound(idle), "baby and unemployed villagers skipped");
                time(s, 99000);
            }
            case 625 -> {
                check(uses(night) == 0, "work resumes in the morning");
                use(night);
            }
            case 700 -> {
                check(uses(night) == 1, "vanilla restock cooldown");
                FGASettings.villagerPerformanceOptimization = "false";
                night.setPos(40.75, 100, 0.5);
            }
            case 701 -> {
                check(night.getX() != 40.5, "disabled rule releases anchor");
                done = true;
                System.out.println("VILLAGER_COMPLETE");
                s.halt(false);
            }
        }
    }
}

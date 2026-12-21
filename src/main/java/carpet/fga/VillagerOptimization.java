//#if MC >= 1.21.1
package carpet.fga;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;

import java.util.Set;

/** Server-only state owned by the villager, never saved or shared across entities. */
public final class VillagerOptimization {
    public interface FloorCache {
        Floor carpetFga$watchFloor(BlockPos pos);
    }

    public static final class Floor {
        private final BlockPos pos;
        private final ResourceLocation block;
        private boolean valid = true;

        public Floor(BlockPos pos, Block block) {
            this.pos = pos;
            this.block = BuiltInRegistries.BLOCK.getKey(block);
        }

        public BlockPos pos() { return pos; }
        public void invalidate() { valid = false; }
    }

    private static final class Match {
        private Set<String> names;
        private Set<ResourceLocation> blocks;
        private Component name;
        private Floor floor;
        private boolean named;
        private boolean onBlock;

        boolean matches(Villager villager, ServerLevel level, Set<String> newNames, Set<ResourceLocation> newBlocks) {
            // Vanilla replaces the synced component on rename. Configuration sets are immutable.
            Component current = newNames.isEmpty() ? null : villager.getCustomName();
            if (name != current || names != newNames) {
                name = current;
                names = newNames;
                named = current != null && names.contains(current.getString());
            }
            if (named || newBlocks.isEmpty()) {
                floor = null;
                return named;
            }
            BlockPos feet = villager.blockPosition();
            if (floor == null || !floor.valid || floor.pos.getX() != feet.getX()
                    || floor.pos.getY() != feet.getY() - 1 || floor.pos.getZ() != feet.getZ()) {
                BlockPos below = feet.below();
                if (level.isOutsideBuildHeight(below) || !level.hasChunkAt(below)) return false;
                floor = ((FloorCache) level.getChunkAt(below)).carpetFga$watchFloor(below);
                blocks = null;
            }
            if (blocks != newBlocks) {
                blocks = newBlocks;
                onBlock = blocks.contains(floor.block);
            }
            return onBlock;
        }
    }

    private final Match trade = new Match();
    private final Match gift = new Match();
    private final VillagerWorkstation station = new VillagerWorkstation();
    private final int phase;
    private Brain<?> stoppedBrain;
    private Vec3 anchor;
    private long nextGift;

    public VillagerOptimization(Villager villager) {
        phase = villager.getUUID().hashCode() & Integer.MAX_VALUE;
    }

    private boolean trading(Villager v, ServerLevel level, VillagerPerformanceConfig.State cfg) {
        return cfg.tradeMode() != VillagerPerformanceConfig.TradeMode.FALSE
                && trade.matches(v, level, cfg.tradeNames(), cfg.tradeBlocks());
    }

    public void tickBrain(ServerLevel level, Villager v, VillagerPerformanceConfig.State cfg) {
        boolean trading = trading(v, level, cfg);
        boolean giving = cfg.giftEnabled() && gift.matches(v, level, cfg.giftNames(), cfg.giftBlocks());
        if (!giving) nextGift = 0;
        else if (level.getGameTime() >= nextGift && level.getGameTime() % 60 == phase % 60) {
            nextGift = VillagerTradeOnlyManager.tryGift(level, v);
        }
        var brain = v.getBrain();
        if (!trading && !giving) {
            stoppedBrain = null;
            brain.tick(level, v);
        } else if (brain != stoppedBrain) {
            for (var behavior : brain.getRunningBehaviors()) behavior.doStop(level, v, level.getGameTime());
            stoppedBrain = brain;
        }
    }

    public void tickEnd(ServerLevel level, Villager v, VillagerPerformanceConfig.State cfg) {
        if (!trading(v, level, cfg)) {
            anchor = null;
            station.clear();
            return;
        }
        if (cfg.tradeMode() == VillagerPerformanceConfig.TradeMode.STATIC) {
            if (anchor == null) anchor = v.position();
            if (!anchor.equals(v.position())) {
                // Never pull a displaced villager back to a floor which is no longer whitelisted.
                if (!trade.named && !v.blockPosition().equals(BlockPos.containing(anchor))
                        && !cfg.tradeBlocks().contains(BuiltInRegistries.BLOCK.getKey(
                                level.getBlockState(BlockPos.containing(anchor).below()).getBlock()))) {
                    anchor = v.position();
                } else {
                    v.setPos(anchor);
                }
            }
            if (v.getDeltaMovement().lengthSqr() != 0) v.setDeltaMovement(Vec3.ZERO);
        } else anchor = null;
        if (level.getGameTime() % 20 == phase % 20) station.tick(level, v, phase);
    }
}
//#endif

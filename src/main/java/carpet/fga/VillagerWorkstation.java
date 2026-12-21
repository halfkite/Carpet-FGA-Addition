//#if MC >= 1.21.1
package carpet.fga;

import carpet.fga.mixin.LoadedPoiStorage;
import carpet.fga.mixin.VillagerPoiSection;
import carpet.fga.mixin.VillagerPoiTicket;
import carpet.fga.mixin.VillagerRestockAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiRecord;
import net.minecraft.world.entity.ai.village.poi.PoiSection;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.schedule.Activity;
//#if MC >= 26.1
//$$ import net.minecraft.world.timeline.Timelines;
//#endif

/** JOB_SITE is authoritative. Keep the original record to distinguish a replacement at the same position. */
final class VillagerWorkstation {
    private static final double WORK_DISTANCE = 1.73; // WorkAtPoi.checkExtraStartConditions
    private static final int SEARCH_INTERVAL = 40;
    private static final long RESTOCK_RESET = 12000; // Villager.shouldRestock
    private GlobalPos bound;
    private PoiRecord ticket;

    void clear() {
        bound = null;
        ticket = null;
    }

    void tick(ServerLevel level, Villager v, int phase) {
        if (v.isBaby()) return;
        //#if MC >= 1.21.5
        //$$ var holder = v.getVillagerData().profession();
        //$$ if (holder.is(VillagerProfession.NONE) || holder.is(VillagerProfession.NITWIT)) return;
        //$$ VillagerProfession profession = holder.value();
        //#else
        VillagerProfession profession = v.getVillagerData().getProfession();
        if (profession == VillagerProfession.NONE || profession == VillagerProfession.NITWIT) return;
        //#endif
        var brain = v.getBrain();
        long now = level.getGameTime();
        GlobalPos site = brain.getMemory(MemoryModuleType.JOB_SITE).orElse(null);
        if (site == null) {
            clear();
            if (now % SEARCH_INTERVAL != phase % SEARCH_INTERVAL) return;
            ticket = claim(level, v, profession);
            if (ticket == null) return;
            site = GlobalPos.of(level.dimension(), ticket.getPos());
            brain.setMemory(MemoryModuleType.JOB_SITE, site);
            bound = site;
        } else if (!site.equals(bound)) {
            // Remember an existing vanilla reservation once, without searching for other POIs.
            bound = site;
            ticket = record(level.getServer().getLevel(site.dimension()), site.pos());
        }

        //#if MC >= 1.21.11
        //$$ brain.updateActivityFromSchedule(level.environmentAttributes(), now, v.position());
        //$$ boolean working = brain.isActive(Activity.WORK);
        //#else
        boolean working = brain.getSchedule().getActivityAt(Math.floorMod(level.getDayTime(), 24000)) == Activity.WORK;
        //#endif
        if (!working || !v.canRestock()) return;

        VillagerRestockAccessor restock = (VillagerRestockAccessor) v;
        if (!restock.carpetFga$allowedToRestock() && !mayReset(level, restock, now)) return;
        // shouldRestock can reset uses inside catchUpDemand even if it then returns false.
        if (restock.carpetFga$needsToRestock() && !validate(level, v, profession, site)) return;
        //#if MC >= 1.21.11
        //$$ if (v.shouldRestock(level)) v.restock();
        //#else
        if (v.shouldRestock()) v.restock();
        //#endif
    }

    private static boolean mayReset(ServerLevel level, VillagerRestockAccessor restock, long now) {
        if (now > restock.carpetFga$lastRestockGameTime() + RESTOCK_RESET) return true;
        long checked = restock.carpetFga$lastRestockCheckDay();
        //#if MC >= 26.1
        //$$ return checked > 0 && level.registryAccess().get(Timelines.OVERWORLD_DAY)
        //$$         .map(day -> day.value().getPeriodCount(level.clockManager())).orElse(0) > checked;
        //#elseif MC >= 1.21.11
        //$$ return checked > 0 && level.getDayCount() > checked;
        //#else
        return checked > 0 && level.getDayTime() / 24000L > checked / 24000L;
        //#endif
    }

    private boolean validate(ServerLevel level, Villager v, VillagerProfession profession, GlobalPos site) {
        ServerLevel owner = level.getServer().getLevel(site.dimension());
        BlockPos pos = site.pos();
        PoiRecord current = record(owner, pos);
        boolean original = current != null && current == ticket && current.isOccupied();
        if (original && owner == level && pos.closerToCenterThan(v.position(), WORK_DISTANCE)
                && validBlock(level, current, profession)) return true;

        // Never release another villager's replacement POI or load a remote chunk.
        if (original && profession.heldJobSite().test(current.getPoiType())) owner.getPoiManager().release(pos);
        v.getBrain().eraseMemory(MemoryModuleType.JOB_SITE);
        clear();
        return false;
    }

    private static boolean validBlock(ServerLevel level, PoiRecord poi, VillagerProfession profession) {
        BlockPos pos = poi.getPos();
        return profession.heldJobSite().test(poi.getPoiType()) && level.hasChunkAt(pos)
                && PoiTypes.forState(level.getBlockState(pos)).orElse(null) == poi.getPoiType();
    }

    private static PoiRecord claim(ServerLevel level, Villager v, VillagerProfession profession) {
        var brain = v.getBrain();
        GlobalPos pending = brain.getMemory(MemoryModuleType.POTENTIAL_JOB_SITE).orElse(null);
        if (pending != null) {
            ServerLevel owner = level.getServer().getLevel(pending.dimension());
            PoiRecord reserved = record(owner, pending.pos());
            brain.eraseMemory(MemoryModuleType.POTENTIAL_JOB_SITE);
            if (reserved != null && reserved.isOccupied()) {
                if (owner == level && pending.pos().closerToCenterThan(v.position(), WORK_DISTANCE)
                        && validBlock(level, reserved, profession)) return reserved;
                owner.getPoiManager().release(pending.pos());
            }
        }

        // Only visit block centers within reach. A radius query via PoiManager.take would
        // traverse adjacent chunks over their full height, even for a tiny radius.
        double x = v.getX() - 0.5, y = v.getY() - 0.5, z = v.getZ() - 0.5;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        PoiRecord nearest = null;
        double best = WORK_DISTANCE * WORK_DISTANCE;
        for (int dy = Mth.ceil(y - WORK_DISTANCE); dy <= y + WORK_DISTANCE; dy++) {
            for (int dx = Mth.ceil(x - WORK_DISTANCE); dx <= x + WORK_DISTANCE; dx++) {
                for (int dz = Mth.ceil(z - WORK_DISTANCE); dz <= z + WORK_DISTANCE; dz++) {
                    pos.set(dx, dy, dz);
                    double distance = pos.distToCenterSqr(v.position());
                    if (distance >= best) continue;
                    PoiRecord candidate = record(level, pos);
                    if (candidate == null || !candidate.hasSpace()
                            || !profession.acquirableJobSite().test(candidate.getPoiType())
                            || !validBlock(level, candidate, profession)) continue;
                    nearest = candidate;
                    best = distance;
                }
            }
        }
        return nearest != null && ((VillagerPoiTicket) nearest).carpetFga$acquire() ? nearest : null;
    }

    private static PoiRecord record(ServerLevel level, BlockPos pos) {
        if (level == null) return null;
        // SectionStorage.get returns null for unloaded sections and Optional.empty for empty ones.
        var section = ((LoadedPoiStorage) level.getPoiManager()).carpetFga$getLoaded(SectionPos.asLong(pos));
        if (section == null || !(section.orElse(null) instanceof PoiSection pois)) return null;
        return ((VillagerPoiSection) pois).carpetFga$record(pos).orElse(null);
    }
}
//#endif

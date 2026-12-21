//#if MC >= 1.21.1
package carpet.fga.mixin;

import carpet.fga.VillagerOptimization.Floor;
import carpet.fga.VillagerOptimization.FloorCache;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import java.lang.ref.WeakReference;
import java.util.WeakHashMap;

@Mixin(LevelChunk.class)
public abstract class VillagerFloorMixin implements FloorCache {
    // A floor is shared by all villagers on the same block. The chunk retains no entities.
    @Unique private WeakHashMap<BlockPos, WeakReference<Floor>> carpetFga$floors;

    @Override
    public Floor carpetFga$watchFloor(BlockPos pos) {
        if (carpetFga$floors == null) carpetFga$floors = new WeakHashMap<>();
        WeakReference<Floor> ref = carpetFga$floors.get(pos);
        Floor floor = ref == null ? null : ref.get();
        if (floor == null) {
            floor = new Floor(pos.immutable(), ((LevelChunk) (Object) this).getBlockState(pos).getBlock());
            carpetFga$floors.put(floor.pos(), new WeakReference<>(floor));
        }
        return floor;
    }

    @ModifyReturnValue(method = "setBlockState", at = @At("RETURN"))
    private BlockState carpetFga$invalidateFloor(BlockState previous, BlockPos pos, BlockState next) {
        if (carpetFga$floors != null && previous != null && previous.getBlock() != next.getBlock()) {
            WeakReference<Floor> ref = carpetFga$floors.remove(pos);
            Floor floor = ref == null ? null : ref.get();
            if (floor != null) floor.invalidate();
            if (carpetFga$floors.isEmpty()) carpetFga$floors = null;
        }
        return previous;
    }
}
//#endif

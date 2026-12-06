//#if MC >= 1.21 && MC <= 26.3
package carpet.fga.mixin;

import carpet.fga.NetherPortalLightManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tracks portal creation while active and removes saved marks when portals are destroyed. */
// 2026-12-06T14:40+08:00 重构：各适配版本在 ServerLevel 重写的 POI 回调中跟踪建门和拆门
@Mixin(ServerLevel.class)
public abstract class NetherPortalStateMixin {
    //#if MC <= 1.21.4
    @Inject(method = "onBlockStateChange", at = @At("HEAD"))
    //#else
    //$$ @Inject(method = "updatePOIOnBlockStateChange", at = @At("HEAD"))
    //#endif
    private void carpetFga$trackPortalState(BlockPos position, BlockState oldState,
                                            BlockState newState, CallbackInfo ci) {
        NetherPortalLightManager.onBlockStateChange((ServerLevel) (Object) this,
                position, oldState, newState);
    }
}
//#endif

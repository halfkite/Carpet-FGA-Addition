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

/** Records portal creation and removal only while the portal-light rule is active. */
// 2026-12-06T14:40+08:00 重构：26.3 在 ServerLevel 重写的 POI 回调中跟踪建门和拆门
//#if MC <= 1.21.4 || MC == 26.3
@Mixin(ServerLevel.class)
//#else
//$$ @Mixin(net.minecraft.world.level.Level.class)
//#endif
public abstract class NetherPortalStateMixin {
    //#if MC <= 1.21.4
    @Inject(method = "onBlockStateChange", at = @At("HEAD"))
    //#else
    //$$ @Inject(method = "updatePOIOnBlockStateChange", at = @At("HEAD"))
    //#endif
    private void carpetFga$trackPortalState(BlockPos position, BlockState oldState,
                                            BlockState newState, CallbackInfo ci) {
        //#if MC <= 1.21.4 || MC == 26.3
        NetherPortalLightManager.onBlockStateChange((ServerLevel) (Object) this,
                position, oldState, newState);
        //#else
        //$$ if ((Object) this instanceof ServerLevel level) {
        //$$     NetherPortalLightManager.onBlockStateChange(level, position, oldState, newState);
        //$$ }
        //#endif
    }
}
//#endif

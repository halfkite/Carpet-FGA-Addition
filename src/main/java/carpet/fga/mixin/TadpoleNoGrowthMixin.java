//#if MC >= 1.20.1 && MC <= 26.3
package carpet.fga.mixin;

import carpet.fga.BabyMobNoGrowth;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.world.entity.animal.frog.Tadpole;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Tadpole.class)
abstract class TadpoleNoGrowthMixin {
    // 2026-12-06T17:39+08:00 重构：只在规则锁龄时跳过自然增长，放行时由原版调用私有 setAge
    @WrapWithCondition(
            method = "aiStep()V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/animal/frog/Tadpole;setAge(I)V")
    )
    private boolean carpetFga$allowNaturalGrowth(Tadpole tadpole, int newAge) {
        return !BabyMobNoGrowth.isLocked(tadpole);
    }

    @Inject(method = "ageUp(I)V", at = @At("HEAD"), cancellable = true)
    private void carpetFga$preventAcceleratedGrowth(int seconds, CallbackInfo callback) {
        if (seconds > 0 && BabyMobNoGrowth.isLocked((Tadpole) (Object) this)) callback.cancel();
    }

}
//#endif

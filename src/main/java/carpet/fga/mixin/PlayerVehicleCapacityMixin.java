//#if MC >= 1.21.1 && MC <= 26.3
package carpet.fga.mixin;

import carpet.fga.FGASettings;
import carpet.fga.NewFeatureOptions;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
//#if MC >= 26.1
//$$ import net.minecraft.world.entity.vehicle.minecart.Minecart;
//#else
import net.minecraft.world.entity.vehicle.Minecart;
//#endif
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public abstract class PlayerVehicleCapacityMixin {
    @Inject(method = "canAddPassenger", at = @At("HEAD"), cancellable = true)
    private void carpetFga$capacity(Entity passenger, CallbackInfoReturnable<Boolean> cir) {
        int limit = NewFeatureOptions.capacity(FGASettings.playerVehicleCapacity);
        if (limit == 0 || !(passenger instanceof Player)) return;
        Entity vehicle = (Entity) (Object) this;
        // 2026-12-06T17:36+08:00 移植：矿车使用 Entity 的判断，各版本的船在自己的载客方法中检查座位数
        if (vehicle instanceof Minecart cart) {
            cir.setReturnValue(cart.getPassengers().size() < limit);
        }
    }
}
//#endif

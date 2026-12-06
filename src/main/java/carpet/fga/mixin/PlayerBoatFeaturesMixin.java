//#if MC >= 1.21.1 && MC <= 26.3
package carpet.fga.mixin;

import carpet.fga.FGASettings;
import carpet.fga.VehicleJumpAccess;
import carpet.fga.NewFeatureOptions;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.injection.At;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerPlayer;
//#if MC >= 1.21.11
//$$ import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
//#elseif MC >= 1.21.3
//$$ import net.minecraft.world.entity.vehicle.AbstractBoat;
//#else
import net.minecraft.world.entity.vehicle.Boat;
//#endif
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

//#if MC >= 1.21.3
//$$ @Mixin(AbstractBoat.class)
//#else
@Mixin(Boat.class)
//#endif
public abstract class PlayerBoatFeaturesMixin implements VehicleJumpAccess {
    @Unique private long carpetFga$lastJump = -20;

    // 2026-12-06T17:36+08:00 移植：在船判断乘客的入口调整玩家座位数，沿用原版水下检查和非玩家座位数
    @ModifyExpressionValue(method = "canAddPassenger", at = @At(value = "INVOKE",
            //#if MC >= 1.21.11
        //$$ target = "Lnet/minecraft/world/entity/vehicle/boat/AbstractBoat;getMaxPassengers()I"))
        //#elseif MC >= 1.21.3
        //$$ target = "Lnet/minecraft/world/entity/vehicle/AbstractBoat;getMaxPassengers()I"))
        //#else
        target = "Lnet/minecraft/world/entity/vehicle/Boat;getMaxPassengers()I"))
        //#endif
    private int carpetFga$playerSeats(int vanillaSeats, Entity passenger) {
        if (!(passenger instanceof Player)) return vanillaSeats;
        int limit = NewFeatureOptions.capacity(FGASettings.playerVehicleCapacity);
        return limit == 0 ? vanillaSeats : limit;
    }

    @Override
    public boolean carpetFga$tryJump() {
        Entity boat = (Entity) (Object) this;
        if (!FGASettings.vehicleJump || !(boat.getFirstPassenger() instanceof ServerPlayer driver)
                || boat.level().getGameTime() - carpetFga$lastJump < 10
                || !boat.onGround() && (!boat.isInWater() || boat.isUnderWater())) return false;
        carpetFga$lastJump = boat.level().getGameTime();
        boat.setDeltaMovement(boat.getDeltaMovement().with(net.minecraft.core.Direction.Axis.Y, 0.42));
        // The driving client simulates boats; use vanilla velocity synchronization to apply its impulse.
        driver.connection.send(new ClientboundSetEntityMotionPacket(boat));
        return true;
    }
}
//#endif

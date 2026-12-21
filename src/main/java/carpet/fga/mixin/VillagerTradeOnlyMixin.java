//#if MC >= 1.20.1
package carpet.fga.mixin;

import carpet.fga.VillagerTradeOnlyManager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.npc.Villager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Villager.class)
public abstract class VillagerTradeOnlyMixin {
    //#if MC >= 1.21.1
    @org.spongepowered.asm.mixin.Unique
    private carpet.fga.VillagerOptimization carpetFga$optimization;

    @org.spongepowered.asm.mixin.Unique
    private carpet.fga.VillagerOptimization carpetFga$state(Villager villager) {
        if (!VillagerTradeOnlyManager.enabled()) return carpetFga$optimization = null;
        var cfg = carpet.fga.VillagerPerformanceConfig.snapshot();
        if (!cfg.giftEnabled() && cfg.tradeMode() == carpet.fga.VillagerPerformanceConfig.TradeMode.FALSE) {
            return carpetFga$optimization = null;
        }
        if (carpetFga$optimization == null) carpetFga$optimization = new carpet.fga.VillagerOptimization(villager);
        return carpetFga$optimization;
    }
    //#endif

    @Redirect(
            method = "customServerAiStep",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/ai/Brain;tick(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/LivingEntity;)V"
            )
    )
    private void carpetFga$disableBrainTick(Brain<LivingEntity> brain, ServerLevel level, LivingEntity entity) {
        //#if MC >= 1.21.1
        Villager villager = (Villager) (Object) this;
        var state = carpetFga$state(villager);
        if (state == null) brain.tick(level, entity);
        else state.tickBrain(level, villager, carpet.fga.VillagerPerformanceConfig.snapshot());
        //#else
        //$$ VillagerTradeOnlyManager.tickBrain(brain, level, (Villager) (Object) this);
        //#endif
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void carpetFga$tickTradeOnlyState(CallbackInfo ci) {
        Villager villager = (Villager) (Object) this;
        //#if MC >= 1.21.1
        if (!(villager.level() instanceof ServerLevel level)) return;
        var state = carpetFga$state(villager);
        if (state != null) state.tickEnd(level, villager, carpet.fga.VillagerPerformanceConfig.snapshot());
        //#else
        //$$ VillagerTradeOnlyManager.tickRestock(villager);
        //$$ VillagerTradeOnlyManager.applyStatic(villager);
        //#endif
    }
}
//#endif

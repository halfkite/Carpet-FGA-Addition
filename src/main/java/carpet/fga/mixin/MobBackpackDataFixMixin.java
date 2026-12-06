//#if MC == 26.3
//$$ package carpet.fga.mixin;
//$$
//$$ import carpet.fga.MobBackpackData;
//$$ import com.mojang.datafixers.DataFixer;
//$$ import net.minecraft.nbt.CompoundTag;
//$$ import net.minecraft.nbt.ListTag;
//$$ import net.minecraft.util.datafix.DataFixTypes;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//$$
//$$ @Mixin(DataFixTypes.class)
//$$ public abstract class MobBackpackDataFixMixin {
//$$     // 2026-12-06T16:11+08:00 重构：原版升级实体区块时提供两个版本号，单个生物读档时已取不到源版本
//$$     @Inject(method = "update(Lcom/mojang/datafixers/DataFixer;Lnet/minecraft/nbt/CompoundTag;II)Lnet/minecraft/nbt/CompoundTag;", at = @At("RETURN"))
//$$     private void carpetFga$upgradeMobBackpacks(DataFixer fixer, CompoundTag input, int fromVersion, int toVersion,
//$$                                               CallbackInfoReturnable<CompoundTag> cir) {
//$$         if ((Object) this == DataFixTypes.ENTITY_CHUNK && fromVersion < toVersion
//$$                 && cir.getReturnValue().get("Entities") instanceof ListTag entities) {
//$$             entities.compoundStream().forEach(entity -> MobBackpackData.upgradeEntity(entity, fixer, fromVersion, toVersion));
//$$         }
//$$     }
//$$ }
//#endif

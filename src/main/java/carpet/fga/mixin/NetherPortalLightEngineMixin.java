//#if MC >= 1.21 && MC <= 26.3
package carpet.fga.mixin;

import carpet.fga.NetherPortalLightManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.lighting.BlockLightEngine;
//#if MC == 26.3
//$$ import net.minecraft.world.level.lighting.DataLayerStorageMap;
//$$ import net.minecraft.world.level.lighting.LayerLightSectionStorage;
//$$ import net.minecraft.world.level.lighting.LightEngine;
//#endif
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.BiConsumer;

/** Removes portal emission from both queued block checks and chunk light-source scans. */
@Mixin(BlockLightEngine.class)
//#if MC == 26.3
//$$ // 2026-12-06T14:31+08:00 重构：两个光照入口直接使用父类的区块来源，按该引擎所属维度判断传送门
//$$ public abstract class NetherPortalLightEngineMixin<M extends DataLayerStorageMap<M>, S extends LayerLightSectionStorage<M>>
//$$         extends LightEngine<M, S> {
//$$     private NetherPortalLightEngineMixin(LightChunkGetter chunkSource, S storage) {
//$$         super(chunkSource, storage);
//$$     }
//#else
public abstract class NetherPortalLightEngineMixin {
//#endif
    @Inject(method = "getEmission", at = @At("HEAD"), cancellable = true)
    private void carpetFga$disablePortalEmission(long packedPosition, BlockState state,
                                                  CallbackInfoReturnable<Integer> cir) {
        //#if MC < 26.3
        LightChunkGetter chunkSource = ((LightEngineAccessor) (Object) this).carpetFga$getChunkSource();
        //#endif
        if (chunkSource.getLevel() instanceof ServerLevel level
                && NetherPortalLightManager.shouldSuppress(level, packedPosition, state)) {
            cir.setReturnValue(0);
        }
    }

    @ModifyArg(
            method = "propagateLightSources",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/level/chunk/LightChunk;findBlockLightSources(Ljava/util/function/BiConsumer;)V"),
            index = 0)
    private BiConsumer<BlockPos, BlockState> carpetFga$filterPortalSources(
            BiConsumer<BlockPos, BlockState> original) {
        //#if MC < 26.3
        LightChunkGetter chunkSource = ((LightEngineAccessor) (Object) this).carpetFga$getChunkSource();
        //#endif
        if (!(chunkSource.getLevel() instanceof ServerLevel level)) return original;
        return (position, state) -> {
            if (!NetherPortalLightManager.shouldSuppress(level, position.asLong(), state)) {
                original.accept(position, state);
            }
        };
    }
}
//#endif

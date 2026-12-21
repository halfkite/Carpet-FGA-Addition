//#if MC >= 1.21.1
package carpet.fga.mixin;

import net.minecraft.world.level.chunk.storage.SectionStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(SectionStorage.class)
public interface LoadedPoiStorage {
    @Invoker("get")
    java.util.Optional<?> carpetFga$getLoaded(long section);
}
//#endif

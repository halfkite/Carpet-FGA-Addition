//#if MC >= 1.21.1
package carpet.fga.mixin;

import net.minecraft.world.entity.ai.village.poi.PoiSection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(PoiSection.class)
public interface VillagerPoiSection {
    @Invoker("getPoiRecord")
    java.util.Optional<net.minecraft.world.entity.ai.village.poi.PoiRecord> carpetFga$record(net.minecraft.core.BlockPos pos);
}
//#endif

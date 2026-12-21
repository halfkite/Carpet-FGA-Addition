//#if MC >= 1.21.1
package carpet.fga.mixin;

import net.minecraft.world.entity.ai.village.poi.PoiRecord;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(PoiRecord.class)
public interface VillagerPoiTicket {
    @Invoker("acquireTicket")
    boolean carpetFga$acquire();
}
//#endif

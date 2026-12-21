//#if MC >= 1.21.1
package carpet.fga.mixin;

import net.minecraft.world.entity.npc.Villager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Villager.class)
public interface VillagerRestockAccessor {
    @Invoker("allowedToRestock")
    boolean carpetFga$allowedToRestock();

    @Invoker("needsToRestock")
    boolean carpetFga$needsToRestock();

    @Accessor("lastRestockGameTime")
    long carpetFga$lastRestockGameTime();

    //#if MC >= 1.21.11
    //$$ @Accessor("lastRestockCheckDay")
    //#else
    @Accessor("lastRestockCheckDayTime")
    //#endif
    long carpetFga$lastRestockCheckDay();
}
//#endif

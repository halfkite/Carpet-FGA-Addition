package carpet.fga.mixin;

// 2026-12-05T21:19+08:00 重构：26.3 从菜单本身取得结果槽
//#if MC >= 1.21 && MC < 26.3
import net.minecraft.world.inventory.ItemCombinerMenu;
import net.minecraft.world.inventory.ResultContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ItemCombinerMenu.class)
public interface ItemCombinerMenuAccessor {
    @Accessor("resultSlots")
    ResultContainer carpetFga$getResultSlots();
}
//#endif

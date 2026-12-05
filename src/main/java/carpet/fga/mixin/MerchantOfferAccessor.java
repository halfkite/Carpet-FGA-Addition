//#if MC >= 1.21 && MC <= 26.3
package carpet.fga.mixin;

import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(MerchantOffer.class)
public interface MerchantOfferAccessor {
    @Accessor("baseCostA")
    @Mutable
    void carpetFga$setBaseCostA(ItemCost value);

    // 2026-12-05T22:57+08:00 重构：26.3 的交易规则只改主价格和结果，第二付款槽保留原版 final
    //#if MC < 26.3
    @Accessor("costB")
    @Mutable
    void carpetFga$setCostB(java.util.Optional<ItemCost> value);
    //#endif

    @Accessor("result")
    @Mutable
    void carpetFga$setResult(ItemStack value);
}
//#endif

//#if MC >= 1.20.1 && MC <= 26.4
package carpet.fga.mixin;

//#if MC >= 1.21
import carpet.fga.FullShulkerBoxCraftingManager;
//#endif
//#if MC <= 26.3
import carpet.fga.WoodStonecuttingRecipes;
//#endif
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(targets = "net.minecraft.world.inventory.StonecutterMenu$2")
abstract class StonecutterResultSlotWoodMixin {
    @Redirect(
            method = "onTake",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/inventory/Slot;remove(I)Lnet/minecraft/world/item/ItemStack;"
            )
    )
    private ItemStack carpetFga$consumeStonecutterInput(Slot inputSlot, int amount,
                                                        Player player, ItemStack takenResult) {
        //#if MC >= 1.21
        FullShulkerBoxCraftingManager.StonecutterCommitResult fullShulker =
                FullShulkerBoxCraftingManager.commitPreparedStonecutterTake(
                        inputSlot, player, takenResult);
        if (fullShulker.intercepted()) return fullShulker.removedInput();
        //#endif
        //#if MC >= 26.4
        //$$ return inputSlot.remove(amount);
        //#else
        int required = WoodStonecuttingRecipes.isTwoInputRecipe(inputSlot)
                ? WoodStonecuttingRecipes.requiredInputCount(inputSlot)
                : amount;
        return inputSlot.remove(required);
        //#endif
    }
}
//#endif

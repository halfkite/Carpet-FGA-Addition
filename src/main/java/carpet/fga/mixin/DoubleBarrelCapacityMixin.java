//#if MC >= 1.21.1 && MC <= 26.3
package carpet.fga.mixin;

import carpet.fga.BarrelCapacityManager;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
//#if MC >= 26.1
//$$ import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
//#else
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
//#endif
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
//#if MC >= 1.21.6
//$$ import net.minecraft.world.level.storage.ValueInput;
//#else
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
//#endif
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BarrelBlockEntity.class)
public abstract class DoubleBarrelCapacityMixin {
    @Shadow private NonNullList<ItemStack> items;
    @Unique private boolean carpetFga$readingItems;
    @Unique private boolean carpetFga$retainStoredOverflow;

    // 2026-12-06T17:35+08:00 重构：旧版 Loader 在原版填充库存时保护槽位，新版沿用完整读档作用域
    //#if MC >= 26.1
    //$$ @WrapMethod(method = "loadAdditional")
    //$$ private void carpetFga$loadBarrelItems(ValueInput input, Operation<Void> original) {
    //#elseif MC >= 1.21.6
    //$$ @WrapOperation(method = "loadAdditional", at = @At(value = "INVOKE", target =
    //$$         "Lnet/minecraft/world/ContainerHelper;loadAllItems(Lnet/minecraft/world/level/storage/ValueInput;Lnet/minecraft/core/NonNullList;)V"))
    //$$ private void carpetFga$loadBarrelItems(ValueInput input, NonNullList<ItemStack> target, Operation<Void> original) {
    //#else
    @WrapOperation(method = "loadAdditional", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/ContainerHelper;loadAllItems(Lnet/minecraft/nbt/CompoundTag;Lnet/minecraft/core/NonNullList;Lnet/minecraft/core/HolderLookup$Provider;)V"))
    private void carpetFga$loadBarrelItems(CompoundTag input, NonNullList<ItemStack> target,
                                          HolderLookup.Provider registries, Operation<Void> original) {
    //#endif
        boolean wasReading = carpetFga$readingItems;
        carpetFga$readingItems = true;
        try {
            //#if MC < 26.1
            items = target;
            //#endif
            carpetFga$expandItems();
            //#if MC >= 26.1
            //$$ original.call(input);
            //#elseif MC >= 1.21.6
            //$$ original.call(input, items);
            //#else
            original.call(input, items, registries);
            //#endif
        } finally {
            carpetFga$readingItems = wasReading;
        }
        if (!wasReading) ((BarrelBlockEntity) (Object) this).getContainerSize();
    }

    @Unique
    private void carpetFga$expandItems() {
        if (items != null && items.size() < 54) {
            NonNullList<ItemStack> expanded = NonNullList.withSize(54, ItemStack.EMPTY);
            for (int i = 0; i < items.size(); i++) expanded.set(i, items.get(i));
            items = expanded;
        }
    }

    @Unique
    private boolean carpetFga$expanded() {
        if (BarrelCapacityManager.active() || carpetFga$retainStoredOverflow) return true;
        if (items == null) return false;
        for (int i = 27; i < items.size(); i++) {
            if (!items.get(i).isEmpty()) {
                // Menus and transfer APIs can retain slot references; keep this capacity for this load lifetime.
                carpetFga$retainStoredOverflow = true;
                BarrelCapacityManager.warnOverflow();
                return true;
            }
        }
        return false;
    }

    @Inject(method = "getContainerSize", at = @At("HEAD"), cancellable = true)
    private void carpetFga$size(CallbackInfoReturnable<Integer> cir) {
        if (!carpetFga$readingItems && !carpetFga$expanded()) return;
        carpetFga$expandItems();
        cir.setReturnValue(54);
    }

    @Inject(method = "getContainerSize", at = @At("RETURN"))
    private void carpetFga$compactEmptyOverflow(CallbackInfoReturnable<Integer> cir) {
        if (carpetFga$readingItems || cir.getReturnValue() != 27 || items == null || items.size() <= 27
                || carpetFga$expanded()) return;
        NonNullList<ItemStack> compact = NonNullList.withSize(27, ItemStack.EMPTY);
        for (int i = 0; i < 27; i++) compact.set(i, items.get(i));
        items = compact;
    }

    @Inject(method = "createMenu", at = @At("HEAD"), cancellable = true)
    private void carpetFga$menu(int id, Inventory inventory, CallbackInfoReturnable<AbstractContainerMenu> cir) {
        if (carpetFga$expanded()) {
            cir.setReturnValue(ChestMenu.sixRows(id, inventory, (BarrelBlockEntity) (Object) this));
        }
    }
}
//#endif

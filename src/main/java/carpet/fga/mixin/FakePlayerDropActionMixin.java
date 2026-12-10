//#if MC == 26.3 || MC == 26.4
//$$ package carpet.fga.mixin;
//$$
//$$ import carpet.fakes.ServerPlayerInterface;
//$$ import carpet.fga.FGASettings;
//$$ import carpet.fga.drop.DropActionAccess;
//$$ import carpet.fga.drop.DropFilter;
//$$ import carpet.fga.drop.DropPackAccess;
//$$ import carpet.fga.drop.FakePlayerDropCommand;
//$$ import carpet.helpers.EntityPlayerActionPack.Action;
//$$ import carpet.helpers.EntityPlayerActionPack.ActionType;
//$$ import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
//$$ import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
//$$ import net.minecraft.server.level.ServerPlayer;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.Unique;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$
//$$ @Mixin(value = Action.class, remap = false)
//$$ public abstract class FakePlayerDropActionMixin implements DropActionAccess {
//$$     @Unique
//$$     private DropFilter fga$dropFilter;
//$$
//$$     @Override
//$$     public void fga$setDropFilter(DropFilter filter) {
//$$         fga$dropFilter = filter;
//$$     }
//$$
//$$     @Override
//$$     public DropFilter fga$getDropFilter() {
//$$         return fga$dropFilter;
//$$     }
//$$
//$$     @WrapOperation(method = "tick", at = @At(value = "INVOKE", target =
//$$             "Lcarpet/helpers/EntityPlayerActionPack$ActionType;execute(Lnet/minecraft/server/level/ServerPlayer;Lcarpet/helpers/EntityPlayerActionPack$Action;)Z"))
//$$     private boolean fga$dropMatchingItem(ActionType type, ServerPlayer player, Action action,
//$$                                         Operation<Boolean> original) {
//$$         if (fga$dropFilter == null) return original.call(type, player, action);
//$$         if (!FGASettings.fakePlayerDropEnhancement || !FakePlayerDropCommand.canDrop(player)) {
//$$             action.done = true;
//$$             return false;
//$$         }
//$$
//$$         int slot = fga$dropFilter.findSlot(player.getInventory());
//$$         if (slot >= 0) {
//$$             player.resetLastActionTime();
//$$             var pack = ((ServerPlayerInterface) player).getActionPack();
//$$             ((DropPackAccess) (Object) pack).fga$dropMatchedSlot(slot, type == ActionType.DROP_STACK);
//$$         }
//$$         // Carpet's drop actions return false even when they drop an item.
//$$         return false;
//$$     }
//$$ }
//#endif

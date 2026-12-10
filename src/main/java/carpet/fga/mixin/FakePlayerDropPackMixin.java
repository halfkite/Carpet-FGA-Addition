//#if MC == 26.3 || MC == 26.4
//$$ package carpet.fga.mixin;
//$$
//$$ import carpet.fga.drop.DropActionAccess;
//$$ import carpet.fga.drop.DropPackAccess;
//$$ import carpet.helpers.EntityPlayerActionPack;
//$$ import carpet.helpers.EntityPlayerActionPack.Action;
//$$ import carpet.helpers.EntityPlayerActionPack.ActionType;
//$$ import java.util.Map;
//$$ import org.spongepowered.asm.mixin.Final;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.Shadow;
//$$ import org.spongepowered.asm.mixin.Unique;
//$$ import org.spongepowered.asm.mixin.gen.Invoker;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//$$
//$$ @Mixin(value = EntityPlayerActionPack.class, remap = false)
//$$ public abstract class FakePlayerDropPackMixin implements DropPackAccess {
//$$     @Shadow @Final private Map<ActionType, Action> actions;
//$$
//$$     @Override
//$$     @Invoker("dropItemFromSlot")
//$$     public abstract void fga$dropMatchedSlot(int slot, boolean wholeStack);
//$$
//$$     @Override
//$$     public void fga$clearFilteredDrops() {
//$$         fga$removeFilteredDrop(ActionType.DROP_ITEM);
//$$         fga$removeFilteredDrop(ActionType.DROP_STACK);
//$$     }
//$$
//$$     @Unique
//$$     private void fga$removeFilteredDrop(ActionType type) {
//$$         Action action = actions.get(type);
//$$         if (action != null && ((DropActionAccess) (Object) action).fga$getDropFilter() != null) {
//$$             actions.remove(type);
//$$         }
//$$     }
//$$
//$$     @Inject(method = "start", at = @At("HEAD"))
//$$     private void fga$replaceDrop(ActionType type, Action action, CallbackInfoReturnable<EntityPlayerActionPack> cir) {
//$$         if (type == ActionType.DROP_ITEM || type == ActionType.DROP_STACK) fga$clearFilteredDrops();
//$$     }
//$$
//$$     @Inject(method = "drop", at = @At("HEAD"))
//$$     private void fga$replaceDropSlot(int slot, boolean wholeStack, CallbackInfo ci) {
//$$         fga$clearFilteredDrops();
//$$     }
//$$
//$$     @Inject(method = "copyFrom", at = @At("RETURN"))
//$$     private void fga$discardCopiedDrops(EntityPlayerActionPack other, CallbackInfo ci) {
//$$         // Carpet copies action references. Remove them from this pack without mutating the source.
//$$         fga$clearFilteredDrops();
//$$     }
//$$ }
//#endif

//#if MC == 26.3 || MC == 26.4
//$$ package carpet.fga.mixin;
//$$
//$$ import carpet.commands.PlayerCommand;
//$$ import carpet.fga.drop.FakePlayerDropCommand;
//$$ import com.mojang.brigadier.CommandDispatcher;
//$$ import com.mojang.brigadier.context.CommandContext;
//$$ import net.minecraft.commands.CommandBuildContext;
//$$ import net.minecraft.commands.CommandSourceStack;
//$$ import net.minecraft.server.level.ServerPlayer;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.Shadow;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//$$
//$$ @Mixin(value = PlayerCommand.class, remap = false)
//$$ public abstract class FakePlayerDropCommandMixin {
//$$     @Shadow
//$$     private static boolean cantManipulate(CommandContext<CommandSourceStack> context) {
//$$         throw new AssertionError();
//$$     }
//$$
//$$     @Shadow
//$$     private static ServerPlayer getPlayer(CommandContext<CommandSourceStack> context) {
//$$         throw new AssertionError();
//$$     }
//$$
//$$     @Inject(method = "register", at = @At("RETURN"))
//$$     private static void fga$registerFilteredDrops(CommandDispatcher<CommandSourceStack> dispatcher,
//$$                                                   CommandBuildContext buildContext, CallbackInfo ci) {
//$$         FakePlayerDropCommand.register(dispatcher, buildContext,
//$$                 context -> cantManipulate(context) ? null : getPlayer(context));
//$$     }
//$$ }
//#endif

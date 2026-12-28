package carpet.fga.mixin;

import carpet.commands.PlayerCommand;
import carpet.fga.FGASettings;
//#if MC == 1.20.1 || MC >= 1.21.1
import carpet.fga.FakePlayerProfilePreloadManager;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
//#endif
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 服务端 Mixin：调整 PlayerCommand.spawn 的名称长度上限，
 * 使用 FGASettings.fakePlayerNameLength 作为假人名字的最大长度。
 */
@Mixin(value = PlayerCommand.class, remap = false)
public class PlayerCommandMixin {

    //#if MC >= 26.4
    //$$ @org.spongepowered.asm.mixin.Shadow
    //$$ private static java.util.Collection<String> getPlayerSuggestions(MinecraftServer server) {
    //$$     throw new AssertionError();
    //$$ }
    //$$
    //$$ @Inject(method = "lambda$register$1", at = @At("HEAD"), cancellable = true)
    //$$ private static void fga$possessionSuggestions(MinecraftServer server,
    //$$         CommandContext<? extends net.minecraft.commands.suggestions.SuggestionContext> context,
    //$$         com.mojang.brigadier.suggestion.SuggestionsBuilder builder,
    //$$         CallbackInfoReturnable<java.util.concurrent.CompletableFuture<com.mojang.brigadier.suggestion.Suggestions>> cir) {
    //$$     var source = context.getSource().entity() instanceof net.minecraft.server.level.ServerPlayer player
    //$$             ? player.createCommandSourceStack() : server.createCommandSourceStack();
    //$$     cir.setReturnValue(net.minecraft.commands.suggestions.SuggestionContext.suggest(
    //$$             carpet.fga.PlayerPossessionCommand.suggestNames(source, getPlayerSuggestions(server)), builder));
    //$$ }
    //#elseif MC >= 1.21
    @Inject(method = "getPlayerSuggestions", at = @At("RETURN"), cancellable = true, remap = false)
    private static void fga$possessionSuggestions(CommandSourceStack source,
            CallbackInfoReturnable<java.util.Collection<String>> cir) {
        cir.setReturnValue(carpet.fga.PlayerPossessionCommand.suggestNames(source, cir.getReturnValue()));
    }
    //#endif

    //#if MC >= 1.21 && MC <= 26.4
    @Inject(method = "cantManipulate", at = @At("HEAD"), cancellable = true, remap = false)
    private static void fga$protectPossession(CommandContext<CommandSourceStack> context, CallbackInfoReturnable<Boolean> cir) {
        var target = context.getSource().getServer().getPlayerList().getPlayerByName(
                //#if MC >= 26.4
                //$$ net.minecraft.commands.arguments.StringArgument.getString(context, "player"));
                //#else
                com.mojang.brigadier.arguments.StringArgumentType.getString(context, "player"));
                //#endif
        if (target != null && carpet.fga.PlayerPossessionManager.isParticipant(target)) {
            context.getSource().sendFailure(carpet.fga.PlayerPossessionManager.text(context.getSource().getPlayer(), "busy"));
            cir.setReturnValue(true);
        }
    }
    //#endif

    //#if MC == 1.20.1 || MC >= 1.21.1
    @Inject(method = "spawn", at = @At("HEAD"), cancellable = true, remap = false)
    private static void carpetFga$preloadCommandFakePlayerProfile(
            CommandContext<CommandSourceStack> context, CallbackInfoReturnable<Integer> cir) {
        if (FakePlayerProfilePreloadManager.interceptCommandSpawn(context)) {
            cir.setReturnValue(1);
        }
        //#if MC == 1.20.1 || MC == 1.21.1
        else {
            FakePlayerProfilePreloadManager.beginCommandPassthrough();
        }
        //#endif
    }

    // 2026-12-05T20:00+08:00 重构：只有同时拦截直接生成的旧路径才需要在命令返回时清理标记
    //#if MC == 1.20.1 || MC == 1.21.1
    @Inject(method = "spawn", at = @At("RETURN"), remap = false)
    private static void carpetFga$finishCommandFakePlayerProfile(
            CommandContext<CommandSourceStack> context, CallbackInfoReturnable<Integer> cir) {
        FakePlayerProfilePreloadManager.endCommandPassthrough();
    }
    //#endif
    //#endif

    //#if MC == 26.4
    //$$ // Carpet v261209 calls maxNameLength, v261219 inlines the limit in spawn.
    //$$ // Require exactly one matching path across both Carpet releases.
    //$$ @org.spongepowered.asm.mixin.injection.Group(name = "fgaNameLimit", min = 1, max = 1)
    //$$ @org.spongepowered.asm.mixin.injection.ModifyConstant(
    //$$         method = "spawn",
    //$$         slice = @org.spongepowered.asm.mixin.injection.Slice(
    //$$                 from = @At(value = "INVOKE", target = "Ljava/lang/String;length()I")),
    //$$         constant = @org.spongepowered.asm.mixin.injection.Constant(intValue = net.minecraft.SharedConstants.MAX_PLAYER_NAME_LENGTH))
    //$$ private static int fga$inlineNameLimit(int original) {
    //$$     return FGASettings.fakePlayerNameLength > 0 ? FGASettings.fakePlayerNameLength : original;
    //$$ }
    //$$
    //$$ @org.spongepowered.asm.mixin.injection.Group(name = "fgaNameLimit", min = 1, max = 1)
    //#endif
    //#if MC >= 1.20
    @Inject(method = "maxNameLength", at = @At("HEAD"), cancellable = true, remap = false)
    private static void overrideMaxNameLength(MinecraftServer server, CallbackInfoReturnable<Integer> cir) {
        if (FGASettings.fakePlayerNameLength > 0) {
            cir.setReturnValue(FGASettings.fakePlayerNameLength);
        }
    }
    //#endif
}

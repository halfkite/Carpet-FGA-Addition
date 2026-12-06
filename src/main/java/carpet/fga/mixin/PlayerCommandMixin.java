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
 * 服务端 Mixin：覆盖 PlayerCommand.maxNameLength 方法，
 * 使用 FGASettings.fakePlayerNameLength 作为假人名字的最大长度。
 */
@Mixin(value = PlayerCommand.class, remap = false)
public class PlayerCommandMixin {

    //#if MC >= 1.21 && MC <= 26.3
    @Inject(method = "getPlayerSuggestions", at = @At("RETURN"), cancellable = true, remap = false)
    private static void fga$possessionSuggestions(CommandSourceStack source,
            CallbackInfoReturnable<java.util.Collection<String>> cir) {
        cir.setReturnValue(carpet.fga.PlayerPossessionCommand.suggestNames(source, cir.getReturnValue()));
    }

    @Inject(method = "cantManipulate", at = @At("HEAD"), cancellable = true, remap = false)
    private static void fga$protectPossession(CommandContext<CommandSourceStack> context, CallbackInfoReturnable<Boolean> cir) {
        var target = context.getSource().getServer().getPlayerList().getPlayerByName(
                com.mojang.brigadier.arguments.StringArgumentType.getString(context, "player"));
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

    // 2026-12-06T17:38+08:00 重构：仅在直接生成钩子生效的版本跟踪命令透传
    //#if MC == 1.20.1 || MC == 1.21.1
    @Inject(method = "spawn", at = @At("RETURN"), remap = false)
    private static void carpetFga$finishCommandFakePlayerProfile(
            CommandContext<CommandSourceStack> context, CallbackInfoReturnable<Integer> cir) {
        FakePlayerProfilePreloadManager.endCommandPassthrough();
    }
    //#endif
    //#endif

    // Carpet 1.20+ 才有 maxNameLength；更早版本保持原版/Carpet 默认名字长度。
    //#if MC >= 1.20
    @Inject(method = "maxNameLength", at = @At("HEAD"), cancellable = true, remap = false)
    private static void overrideMaxNameLength(MinecraftServer server, CallbackInfoReturnable<Integer> cir) {
        if (FGASettings.fakePlayerNameLength > 0) {
            cir.setReturnValue(FGASettings.fakePlayerNameLength);
        }
    }
    //#endif
}

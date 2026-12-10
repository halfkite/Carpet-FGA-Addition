//#if MC >= 1.21 && MC <= 26.4
package carpet.fga.mixin;

//#if MC <= 26.3
import carpet.fga.SpectatorFreeTeleport;
//#endif
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerPlayer.class)
public abstract class ServerPlayerSpectatorTeleportMixin {
    //#if MC == 26.3 || MC == 26.4
    //$$ @Inject(method = "setGameMode", at = @At("RETURN"))
    //$$ private void fga$cancelFilteredDropsOnSpectator(GameType gameType, CallbackInfoReturnable<Boolean> cir) {
    //$$     if (gameType == GameType.SPECTATOR && Boolean.TRUE.equals(cir.getReturnValue())) {
    //$$         carpet.fga.drop.FakePlayerDropCommand.cancel((ServerPlayer) (Object) this);
    //$$     }
    //$$ }
    //#endif

    //#if MC <= 26.3
    @Inject(
            method = "setGameMode",
            at = @At("RETURN"),
            //#if MC < 26.3
            require = 0
            //#else
            //$$ require = 1
            //#endif
    )
    private void carpetFga$refreshCommandsAfterGameModeChange(
            GameType gameType, CallbackInfoReturnable<Boolean> cir) {
        if (!Boolean.TRUE.equals(cir.getReturnValue()) || !SpectatorFreeTeleport.isEnabled()) {
            return;
        }
        ServerPlayer player = (ServerPlayer) (Object) this;
        //#if MC >= 1.21.10
        //$$ player.level().getServer().getCommands().sendCommands(player);
        //#elseif MC >= 1.21.8
        //$$ player.getServer().getCommands().sendCommands(player);
        //#else
        player.server.getCommands().sendCommands(player);
        //#endif
    }
    //#endif
}
//#endif

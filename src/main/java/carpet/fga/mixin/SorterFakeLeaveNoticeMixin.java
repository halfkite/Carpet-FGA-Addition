//#if MC == 26.3
package carpet.fga.mixin;

import carpet.fga.FakePlayerItemSortManager;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(ServerGamePacketListenerImpl.class)
public abstract class SorterFakeLeaveNoticeMixin {
    @Shadow public ServerPlayer player;

    @Redirect(
            method = "removePlayerFromWorld()V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/players/PlayerList;broadcastSystemMessage(Lnet/minecraft/network/chat/Component;Z)V")
    )
    private void carpetFga$hideSorterFakeLeaveFromPlayers(PlayerList playerList, Component message, boolean overlay) {
        if (FakePlayerItemSortManager.shouldSuppressSorterFakeNotice(player)) {
            // 2026-12-05T21:35+08:00 重构：静默离线时通过本次广播的玩家列表将公告写入服务器日志
            playerList.getServer().sendSystemMessage(message);
        } else {
            playerList.broadcastSystemMessage(message, overlay);
        }
    }
}
//#endif

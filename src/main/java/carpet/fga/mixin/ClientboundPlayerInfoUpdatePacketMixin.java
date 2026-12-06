//#if MC >= 1.19.3
package carpet.fga.mixin;

import carpet.fga.FakePlayerNameAlias;
import carpet.CarpetServer;
import carpet.fga.FGASettings;
import carpet.fga.PlayerPossessionManager;
//#if MC >= 1.19.4
import carpet.fga.PlayerHealthDisplay;
//#endif
import com.mojang.authlib.GameProfile;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
//#if MC >= 1.19.4
import net.minecraft.server.level.ServerPlayer;
//#endif
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;

@Mixin(ClientboundPlayerInfoUpdatePacket.class)
public abstract class ClientboundPlayerInfoUpdatePacketMixin {
    @Shadow
    @Final
    @Mutable
    private List<ClientboundPlayerInfoUpdatePacket.Entry> entries;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void replaceLongNames(CallbackInfo ci) {
        // 2026-12-06T17:36+08:00 重构：在一次遍历中先处理附身后缀，再追加接收者可见的血量
        var possessionServer = FGASettings.showControllerPrefix ? CarpetServer.minecraft_server : null;
        boolean changed = false;
        List<ClientboundPlayerInfoUpdatePacket.Entry> aliases = new ArrayList<>(entries.size());
        for (ClientboundPlayerInfoUpdatePacket.Entry entry : entries) {
            GameProfile profile = entry.profile();
            GameProfile networkProfile = profile == null ? null : FakePlayerNameAlias.networkProfile(profile);
            Component displayName = entry.displayName();
            if (possessionServer != null) {
                displayName = PlayerPossessionManager.decoratePlayerInfo(entry.profileId(), displayName,
                        profile == null ? null :
                                //#if MC >= 1.21.10
                                //$$ profile.name(),
                                //#else
                                profile.getName(),
                                //#endif
                        possessionServer);
            }
            //#if MC >= 1.19.4
            ServerPlayer player = PlayerHealthDisplay.getOnlinePlayer(entry.profileId());
            if (player != null) displayName = PlayerHealthDisplay.tabDisplayName(player, displayName);
            //#endif
            if (networkProfile != profile || displayName != entry.displayName()) {
                changed = true;
                aliases.add(new ClientboundPlayerInfoUpdatePacket.Entry(
                        entry.profileId(), networkProfile, entry.listed(), entry.latency(), entry.gameMode(),
                        displayName,
                        //#if MC >= 1.21.4
                        //$$ entry.showHat(),
                        //#endif
                        //#if MC >= 1.21.2
                        //$$ entry.listOrder(),
                        //#endif
                        entry.chatSession()));
            } else {
                aliases.add(entry);
            }
        }
        if (changed) {
            entries = List.copyOf(aliases);
        }
    }

}
//#endif

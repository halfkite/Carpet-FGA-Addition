//#if MC == 26.3
//$$ package carpet.fga.mixin;
//$$
//$$ import carpet.fga.UnicodePlayerComponentSanitizer;
//$$ import net.minecraft.network.chat.Component;
//$$ import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.ModifyVariable;
//$$
//$$ @Mixin(ClientboundOpenScreenPacket.class)
//$$ public abstract class ClientboundOpenScreenPacketUnicodeProfileMixin {
//$$     // 2026-12-05T22:41+08:00 重构：在原版构造器写入 final 字段前处理标题中的玩家头像
//$$     @ModifyVariable(method = "<init>(ILnet/minecraft/world/inventory/MenuType;Lnet/minecraft/network/chat/Component;)V",
//$$             at = @At("LOAD"), argsOnly = true, ordinal = 0)
//$$     private static Component carpetFga$sanitizeUnicodePlayerProfiles(Component title) {
//$$         return UnicodePlayerComponentSanitizer.sanitize(title);
//$$     }
//$$ }
//#endif

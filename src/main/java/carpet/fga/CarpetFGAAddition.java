package carpet.fga;

import carpet.CarpetServer;
//#if MC >= 1.21 && MC <= 26.3
import com.yiyihehe.quickcraft.litematica.QuickLitematicaEntityPlacementPayloads;
//#endif
import net.fabricmc.api.ModInitializer;
//#if MC >= 1.20.5
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
//#endif
//#if MC >= 1.21 && MC <= 26.3
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
//#endif

/**
 * Carpet FGA Addition 模组入口。
 * 在 Fabric ModInitializer 阶段注册 Carpet 扩展。
 */
public class CarpetFGAAddition implements ModInitializer {

    @Override
    public void onInitialize() {
        QuickCraftCrossBoxSortServer.register();
        //#if MC == 26.3
        //$$ PlayerSortInventoryApi.register();
        //#endif
        //#if MC >= 1.21.1
        HalfMasaSupportServer.register();
        //#endif
        //#if MC >= 1.20.5
        // The handshake also has to live in Fabric's payload registry. Vanilla only finds it through the
        // payload list that CustomPacketPayload.codec receives, and another mod rebuilding that list from a
        // copy drops our entry; vanilla then answers with DiscardedPayload, which disconnects the client
        // with "Failed to encode packet 'serverbound/minecraft:custom_payload' (carpet-fga-addition:handshake)".
        // Fabric answers registered channels before vanilla's fallback provider.
        //#if MC >= 26.1.2
        //$$ PayloadTypeRegistry.serverboundPlay().register(
        //#else
        PayloadTypeRegistry.playC2S().register(
        //#endif
                FGAPayloads.HandshakePayload.TYPE,
                FGAPayloads.HandshakePayload.STREAM_CODEC
        );
        //#endif
        //#if MC >= 1.21 && MC <= 26.3
        //#if MC >= 26.1.2
        //$$ PayloadTypeRegistry.serverboundPlay().register(
        //#else
        PayloadTypeRegistry.playC2S().register(
        //#endif
                QuickLitematicaEntityPlacementPayloads.HelloPayload.ID,
                QuickLitematicaEntityPlacementPayloads.HelloPayload.CODEC
        );
        //#if MC >= 26.1.2
        //$$ PayloadTypeRegistry.serverboundPlay().register(
        //#else
        PayloadTypeRegistry.playC2S().register(
        //#endif
                QuickLitematicaEntityPlacementPayloads.RequestPayload.ID,
                QuickLitematicaEntityPlacementPayloads.RequestPayload.CODEC
        );
        //#if MC >= 26.1.2
        //$$ PayloadTypeRegistry.clientboundPlay().register(
        //#else
        PayloadTypeRegistry.playS2C().register(
        //#endif
                QuickLitematicaEntityPlacementPayloads.CapabilityPayload.ID,
                QuickLitematicaEntityPlacementPayloads.CapabilityPayload.CODEC
        );
        //#if MC >= 26.1.2
        //$$ PayloadTypeRegistry.clientboundPlay().register(
        //#else
        PayloadTypeRegistry.playS2C().register(
        //#endif
                QuickLitematicaEntityPlacementPayloads.ResultPayload.ID,
                QuickLitematicaEntityPlacementPayloads.ResultPayload.CODEC
        );
        ServerPlayNetworking.registerGlobalReceiver(
                QuickLitematicaEntityPlacementPayloads.HelloPayload.ID,
                (payload, context) -> context.server().execute(
                        () -> QuickCraftEntityPlacementServer.handleHello(context.player(), payload))
        );
        ServerPlayNetworking.registerGlobalReceiver(
                QuickLitematicaEntityPlacementPayloads.RequestPayload.ID,
                (payload, context) -> context.server().execute(
                        () -> QuickCraftEntityPlacementServer.handleRequest(context.player(), payload))
        );
        //#endif
        CarpetServer.manageExtension(new FGAExtension());
        //#if MC >= 1.21 && MC <= 26.3
        if (net.fabricmc.loader.api.FabricLoader.getInstance().getEnvironmentType() == net.fabricmc.api.EnvType.CLIENT) {
            StonecutterClient.register();
        }
        //#endif
    }

    //#if MC >= 1.21 && MC <= 26.3
    private static final class StonecutterClient {
        static void register() {
            net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
                // Remote Carpet rules can outlive the connection. Never reset a shared integrated server.
                if (!client.hasSingleplayerServer()) FGASettings.fullShulkerBoxCrafting = "false";
            });
        }
    }
    //#endif
}

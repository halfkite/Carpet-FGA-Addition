//#if MC >= 1.21 && MC <= 26.3
package carpet.fga.mixin;

import carpet.fga.DeepslateStonecuttingRecipes;
//#if MC >= 1.21.1
import carpet.CarpetServer;
import net.minecraft.server.MinecraftServer;
//#endif
import net.minecraft.network.protocol.game.ClientboundUpdateRecipesPacket;
//#if MC >= 1.21.3
//$$ import net.minecraft.world.item.crafting.SelectableRecipe;
//$$ import net.minecraft.world.item.crafting.StonecutterRecipe;
//#endif
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
//#if MC == 26.3
//$$ import org.spongepowered.asm.mixin.injection.ModifyVariable;
//#else
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//#if MC < 1.21.3
import java.util.List;
//#endif
//#endif

@Mixin(ClientboundUpdateRecipesPacket.class)
public abstract class ClientboundUpdateRecipesDeepslateMixin {
    //#if MC == 26.3
    //$$ // 2026-12-06T12:48+08:00 重构：仅在服务端线程过滤切石配方，由原版构造器一次写入 final 字段
    //$$ @ModifyVariable(method = "<init>(Ljava/util/Map;Lnet/minecraft/world/item/crafting/SelectableRecipe$SingleInputSet;)V",
    //$$         at = @At("LOAD"), argsOnly = true, ordinal = 0)
    //$$ private static SelectableRecipe.SingleInputSet<StonecutterRecipe> carpetFga$filterServerRecipes(
    //$$         SelectableRecipe.SingleInputSet<StonecutterRecipe> recipes) {
    //$$     MinecraftServer server = CarpetServer.minecraft_server;
    //$$     if (server == null || !server.isSameThread()) return recipes;
    //$$     return DeepslateStonecuttingRecipes.filter(recipes);
    //$$ }
    //#else
    @Shadow
    @Final
    @Mutable
    //#if MC >= 1.21.3
    //$$ private SelectableRecipe.SingleInputSet<StonecutterRecipe> stonecutterRecipes;
    //#else
    private List<?> recipes;
    //#endif

    @Inject(method = "<init>", at = @At("RETURN"))
    private void carpetFga$filterDisabledRecipes(CallbackInfo callback) {
        //#if MC >= 1.21.1
        // A physical client also hosts the integrated server. Only filter outgoing
        // server packets; client decoding must preserve the remote server's rules.
        MinecraftServer server = CarpetServer.minecraft_server;
        if (server == null || !server.isSameThread()) return;
        //#endif
        //#if MC >= 1.21.3
        //$$ stonecutterRecipes = DeepslateStonecuttingRecipes.filter(stonecutterRecipes);
        //#else
        recipes = recipes.stream().filter(recipe -> !DeepslateStonecuttingRecipes.isDisabledFgaRecipe(recipe)).toList();
        //#endif
    }
    //#endif
}
//#endif

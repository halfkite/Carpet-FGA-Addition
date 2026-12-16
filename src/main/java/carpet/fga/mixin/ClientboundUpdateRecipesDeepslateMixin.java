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
import org.spongepowered.asm.mixin.injection.ModifyVariable;
//#if MC < 1.21.3
import java.util.Collection;
//#endif

@Mixin(ClientboundUpdateRecipesPacket.class)
public abstract class ClientboundUpdateRecipesDeepslateMixin {
    // 2026-12-06T17:36+08:00 重构：仅过滤服务端构造器传入的配方，保留客户端解码的服务端配方列表
    // Both LOAD sites follow super(), so Mixin 0.8.5 requires an instance handler.
    //#if MC >= 1.21.3
    //$$ @ModifyVariable(method = "<init>(Ljava/util/Map;Lnet/minecraft/world/item/crafting/SelectableRecipe$SingleInputSet;)V",
    //$$         at = @At("LOAD"), argsOnly = true, ordinal = 0)
    //$$ private SelectableRecipe.SingleInputSet<StonecutterRecipe> carpetFga$filterServerRecipes(
    //$$         SelectableRecipe.SingleInputSet<StonecutterRecipe> recipes) {
    //#else
    @ModifyVariable(method = "<init>(Ljava/util/Collection;)V", at = @At("LOAD"), argsOnly = true, ordinal = 0)
    private Collection<?> carpetFga$filterServerRecipes(Collection<?> recipes) {
    //#endif
        MinecraftServer server = CarpetServer.minecraft_server;
        if (server == null || !server.isSameThread()) return recipes;
        //#if MC >= 1.21.3
        //$$ return DeepslateStonecuttingRecipes.filter(recipes);
        //#else
        return recipes.stream().filter(recipe -> !DeepslateStonecuttingRecipes.isDisabledFgaRecipe(recipe)).toList();
        //#endif
    }
}
//#endif

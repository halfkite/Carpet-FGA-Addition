//#if MC == 26.3 || MC == 26.4
//$$ package carpet.fga.drop;
//$$
//$$ import carpet.CarpetSettings;
//$$ import carpet.fakes.ServerPlayerInterface;
//$$ import carpet.fga.FGASettings;
//$$ import carpet.fga.FGATranslations;
//$$ import carpet.fga.PlayerPossessionManager;
//$$ import carpet.helpers.EntityPlayerActionPack;
//$$ import carpet.helpers.EntityPlayerActionPack.Action;
//$$ import carpet.helpers.EntityPlayerActionPack.ActionType;
//$$ import com.mojang.brigadier.CommandDispatcher;
//#if MC == 26.4
//$$ import carpet.utils.CommandHelper;
//$$ import net.minecraft.commands.arguments.IntegerArgument;
//#else
//$$ import com.mojang.brigadier.arguments.IntegerArgumentType;
//#endif
//$$ import com.mojang.brigadier.context.CommandContext;
//$$ import com.mojang.brigadier.tree.CommandNode;
//$$ import java.util.function.Function;
//$$ import net.minecraft.commands.CommandBuildContext;
//$$ import net.minecraft.commands.CommandSourceStack;
//$$ import net.minecraft.commands.arguments.item.ItemPredicateArgument;
//$$ import net.minecraft.network.chat.Component;
//$$ import net.minecraft.server.level.ServerPlayer;
//$$
//$$ import static net.minecraft.commands.Commands.argument;
//$$ import static net.minecraft.commands.Commands.literal;
//$$
//$$ public final class FakePlayerDropCommand {
//$$     private FakePlayerDropCommand() {
//$$     }
//$$
//$$     private enum Mode { ONCE, CONTINUOUS, INTERVAL }
//$$
//$$     public static void register(CommandDispatcher<CommandSourceStack> dispatcher, CommandBuildContext buildContext,
//$$                                 Function<CommandContext<CommandSourceStack>, ServerPlayer> checkedPlayer) {
//$$         var player = child(child(dispatcher.getRoot(), "player"), "player");
//$$         registerDrop(child(player, "drop"), buildContext, checkedPlayer, ActionType.DROP_ITEM);
//$$         registerDrop(child(player, "dropStack"), buildContext, checkedPlayer, ActionType.DROP_STACK);
//$$     }
//$$
//$$     private static void registerDrop(CommandNode<CommandSourceStack> drop, CommandBuildContext buildContext,
//$$                                      Function<CommandContext<CommandSourceStack>, ServerPlayer> checkedPlayer,
//$$                                      ActionType type) {
//$$         addFilter(drop, buildContext, checkedPlayer, type, Mode.ONCE);
//$$         addFilter(child(drop, "once"), buildContext, checkedPlayer, type, Mode.ONCE);
//$$         addFilter(child(drop, "continuous"), buildContext, checkedPlayer, type, Mode.CONTINUOUS);
//$$         addFilter(child(child(drop, "interval"), "ticks"), buildContext, checkedPlayer, type, Mode.INTERVAL);
//$$     }
//$$
//$$     private static CommandNode<CommandSourceStack> child(CommandNode<CommandSourceStack> node, String name) {
//$$         var result = node.getChild(name);
//$$         if (result == null) {
//$$             throw new IllegalStateException("FGA: missing Carpet command node " + node.getName() + "/" + name);
//$$         }
//$$         return result;
//$$     }
//$$
//$$     private static void addFilter(CommandNode<CommandSourceStack> parent, CommandBuildContext buildContext,
//$$                                   Function<CommandContext<CommandSourceStack>, ServerPlayer> checkedPlayer,
//$$                                   ActionType type, Mode mode) {
//#if MC == 26.4
//$$         var item = argument("fgaItem", ItemPredicateArgument.itemPredicate())
//#else
//$$         var item = argument("fgaItem", ItemPredicateArgument.itemPredicate(buildContext))
//#endif
//$$                 .executes(ctx -> execute(ctx, checkedPlayer, type, mode, DropFilter.BoxState.ANY));
//$$         item.then(literal("empty").executes(ctx -> execute(ctx, checkedPlayer, type, mode, DropFilter.BoxState.EMPTY)));
//$$         item.then(literal("filled").executes(ctx -> execute(ctx, checkedPlayer, type, mode, DropFilter.BoxState.FILLED)));
//$$         item.then(literal("full").executes(ctx -> execute(ctx, checkedPlayer, type, mode, DropFilter.BoxState.FULL)));
//#if MC == 26.4
//$$         var requirement = CommandHelper.requireCondition(() -> FGASettings.fakePlayerDropEnhancement);
//#else
//$$         java.util.function.Predicate<CommandSourceStack> requirement = source -> FGASettings.fakePlayerDropEnhancement;
//#endif
//$$         parent.addChild(literal("item").requires(requirement).then(item).build());
//$$     }
//$$
//$$     private static int execute(CommandContext<CommandSourceStack> ctx,
//$$                                Function<CommandContext<CommandSourceStack>, ServerPlayer> checkedPlayer,
//$$                                ActionType type, Mode mode, DropFilter.BoxState boxState) {
//$$         if (!FGASettings.fakePlayerDropEnhancement) return 0;
//$$         ServerPlayer target = checkedPlayer.apply(ctx);
//$$         if (target == null) return 0;
//$$         if (!canDrop(target)) {
//$$             String language = ctx.getSource().getPlayer() == null
//$$                     ? CarpetSettings.language : ctx.getSource().getPlayer().clientInformation().language();
//$$             String key = "fga.fakePlayerDropEnhancement.unavailable";
//$$             var english = FGATranslations.getTranslations("en_us").get(key);
//$$             ctx.getSource().sendFailure(Component.literal(FGATranslations.getTranslations(language)
//$$                     .getOrDefault(key, english)));
//$$             return 0;
//$$         }
//$$
//$$         Action action = switch (mode) {
//$$             case ONCE -> Action.once();
//$$             case CONTINUOUS -> Action.continuous();
//#if MC == 26.4
//$$             case INTERVAL -> Action.interval(IntegerArgument.getInteger(ctx, "ticks"));
//#else
//$$             case INTERVAL -> Action.interval(IntegerArgumentType.getInteger(ctx, "ticks"));
//#endif
//$$         };
//$$         var predicate = ItemPredicateArgument.getItemPredicate(ctx, "fgaItem");
//$$         ((DropActionAccess) (Object) action).fga$setDropFilter(new DropFilter(predicate, boxState));
//$$
//$$         EntityPlayerActionPack pack = ((ServerPlayerInterface) target).getActionPack();
//$$         pack.start(type == ActionType.DROP_ITEM ? ActionType.DROP_STACK : ActionType.DROP_ITEM, null);
//$$         pack.start(type, action);
//$$         return 1;
//$$     }
//$$
//$$     public static boolean canDrop(ServerPlayer player) {
//$$         return player.isAlive() && !player.isRemoved() && !player.isSpectator()
//$$                 && !PlayerPossessionManager.isParticipant(player);
//$$     }
//$$
//$$     public static void cancel(ServerPlayer player) {
//$$         EntityPlayerActionPack pack = ((ServerPlayerInterface) player).getActionPack();
//$$         ((DropPackAccess) (Object) pack).fga$clearFilteredDrops();
//$$     }
//$$ }
//#endif

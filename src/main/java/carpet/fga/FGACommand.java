package carpet.fga;

import carpet.CarpetSettings;
//#if MC >= 1.19
import carpet.utils.CommandHelper;
//#endif
import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

/** Readable index plus redirects to the FGA-owned root commands. */
public final class FGACommand {
    private FGACommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        var root = Commands.literal("fga")
                .requires(FGACompat.commandRequirement(source -> source.getEntity() instanceof net.minecraft.server.level.ServerPlayer
                        //#if MC >= 1.19
                        || CommandHelper.canUseCommand(source, CarpetSettings.commandPlayer)))
                        //#else
                        //$$ || FGACompat.hasPermission(source, 0)))
                        //#endif
                .executes(FGACommand::help)
                .then(Commands.literal("help").executes(FGACommand::help))
                .then(Commands.literal("status").executes(FGACommand::status));
        //#if MC >= 1.21 && MC <= 26.3
        root.then(JoinNoticeCommand.root("joinNotice"));
        root.then(AnnouncementCommand.root("announcement"));
        //#endif
        redirect(root, "droppedItemStackLimit", dispatcher);
        redirect(root, "dropPreStack", dispatcher);
        //#if MC >= 1.21 && MC <= 26.3
        redirect(root, "entityDropRemoval", dispatcher);
        //#endif
        redirect(root, "villagerPerformance", dispatcher);
        //#if MC >= 1.21 && MC <= 26.3
        redirect(root, "playertpend", dispatcher);
        //#endif
        //#if MC >= 1.20.1 && MC <= 26.3
        redirect(root, "fakePlayerItemSort", dispatcher);
        //#endif
        //#if MC == 26.3
        root.then(FakePlayerItemSortCommand.root("playersort"));
        //#endif
        //#if MC >= 1.21 && MC <= 26.3
        redirect(root, "trialStop", dispatcher);
        //#endif
        //#if MC == 1.20.1 || MC == 1.21.1
        redirect(root, "minecart", dispatcher);
        //#endif
        //#if MC == 1.20.1 || MC == 1.21.1
        redirect(root, "playerLoadDistance", dispatcher);
        //#endif
        //#if MC >= 1.21 && MC <= 26.4
        root.then(PlayerPossessionCommand.fgaNode());
        //#endif
        //#if MC >= 1.21 && MC <= 26.3
        // Register this branch directly instead of looking up the root command
        // during extension registration.  This keeps /fga mapLoad present when
        // the client command tree is rebuilt after its independent permission rule changes.
        root.then(MapLoadCommand.root("mapLoad"));
        //#endif
        redirect(root, "vehicleStop", dispatcher);
        //#if MC == 1.20.1 || MC >= 1.21 && MC <= 26.3
        redirect(root, "regenerateTerrain", dispatcher);
        //#endif
        //#if MC <= 26.3
        redirect(root, "inventoryAdvancementOptimization", dispatcher);
        //#endif
        redirect(root, "player", dispatcher);
        //#if MC >= 1.21 && MC <= 26.3
        redirect(root, "food", dispatcher);
        redirect(root, "piglinBarterItemExclusions", dispatcher);
        //#endif
        //#if MC >= 1.21 && MC <= 26.3
        redirect(root, "controlPlayer", dispatcher);
        //#endif
        dispatcher.register(root);
    }

    private static void redirect(com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> root,
            String name, CommandDispatcher<CommandSourceStack> dispatcher) {
        var target = dispatcher.getRoot().getChild(name);
        if (target != null) root.then(Commands.literal(name).redirect(target));
    }

    private static int help(com.mojang.brigadier.context.CommandContext<CommandSourceStack> context) {
        MutableComponent out = FGACompat.literal("FGA Help / FGA 帮助\n").withStyle(ChatFormatting.GOLD);
        //#if MC >= 1.21 && MC <= 26.3
        line(out, "/fga joinNotice help", "配置进服欢迎语和开服日期提示 / configure join welcome and opening date");
        line(out, "/fga announcement help", "管理服务器公告、时效和触发范围 / manage announcements, expiry and trigger scope");
        //#endif
        line(out, "/fga droppedItemStackLimit help", "地面物品堆叠上限 / ground item stack limit");
        line(out, "/fga dropPreStack help", "掉落物预堆叠 / drop pre-stacking");
        //#if MC >= 1.21 && MC <= 26.3
        if (EntityDropRemovalConfig.canUseCommand(context.getSource())) {
            line(out, "/fga entityDropRemoval help", "生物掉落物自定义去除 / entity drop removal");
        }
        //#endif
        line(out, "/fga villagerPerformance help", "村民性能配置 / villager performance");
        //#if MC >= 1.21 && MC <= 26.3
        if ("control".equals(FGASettings.PlayerTpEndControl)) {
            line(out, "/fga playertpend help", "玩家末地门传送控制 / player End portal control");
        }
        //#endif
        //#if MC >= 1.20.1 && MC <= 26.3
        //#if MC == 26.3
        line(out, "/fga playersort help", "假人物品分类配置与命令 / fake-player sorter setup and commands");
        //#else
        line(out, "/fga fakePlayerItemSort help", "假人物品分类 / fake-player item sorting");
        //#endif
        //#if MC == 1.20.1 || MC == 1.21.1
        if (CommandHelper.canUseCommand(context.getSource(), FGASettings.minecartFeatureCommandPermission)) {
            line(out, "/fga minecart help", "矿车烟花加速与锁链列车 / firework boost and chain trains");
        }
        //#endif
        //#if MC == 1.20.1 || MC >= 1.21 && MC <= 26.3
        line(out, "/fga regenerateTerrain help", "地形重生成与虚空清除 / regenerate or clear terrain");
        //#endif
        //#if MC >= 1.21 && MC <= 26.3
        if (CommandHelper.canUseCommand(context.getSource(), FGASettings.trialStopCommandPermission)) {
            line(out, "/fga trialStop help", "试炼刷怪笼截停并刷新 / stop and refresh trial spawners");
        }
        //#endif
        //#endif
        line(out, "/fga vehicleStop help", "玩家离开载具急停 / stop vehicles when drivers dismount");
        //#if MC == 1.20.1 || MC == 1.21.1
        line(out, "/fga playerLoadDistance help", "玩家加载距离 / per-player chunk loading distance");
        //#endif
        //#if MC >= 1.21 && MC <= 26.3
        if (CommandHelper.canUseCommand(context.getSource(), FGASettings.mapLoadCommandPermission)) {
            line(out, "/fga mapLoad start <smooth|fast|loaded>", "加载手持地图 / refresh the held map");
            line(out, "/fga mapLoad list", "查看进行中的加载任务 / list running map loads");
            line(out, "/fga mapLoad pause|resume|stop [玩家]", "暂停、继续或终止加载 / pause, resume, stop a load");
        }
        //#endif
        //#if MC >= 1.21 && MC <= 26.4
        if (PlayerPossessionManager.isActive()) {
            line(out, "/fga controlPlayer list", "查看夺舍关系 / list possession relationships");
        }
        //#endif
        line(out, "/log playerHealth", "订阅多人列表血量 / subscribe to player-list health");
        //#if MC == 1.21.1
        line(out, "/fga food clear [玩家]", "清空饱食度和饱和度 / clear food and saturation");
        //#endif
        //#if MC >= 1.21 && MC <= 26.3
        if (PiglinBarterCustomizationManager.enabled()) {
            line(out, "/fga piglinBarterItemExclusions list", "猪灵交易物品自定义 / piglin barter customization");
        }
        //#endif
        //#if MC >= 1.20.1 && MC <= 26.3
        line(out, "/fga player <fake> bot_sort help", "假人分类操作 / fake-player sorting actions");
        line(out, "/fga status", "FGA 分类任务状态 / sorter task status");
        //#endif
        FGACompat.sendSuccess(context.getSource(), out, false);
        return 1;
    }

    private static void line(MutableComponent out, String command, String note) {
        out.append(FGACompat.literal(command).withStyle(Style.EMPTY.withColor(ChatFormatting.GRAY)
                        .withClickEvent(FgaClickEvents.suggestCommand(command))))
                .append(FGACompat.literal("  # " + note + "\n").withStyle(ChatFormatting.GOLD));
    }

    private static int status(com.mojang.brigadier.context.CommandContext<CommandSourceStack> context) {
        //#if MC >= 1.20.1 && MC <= 26.3
        FGACompat.sendSuccess(context.getSource(), FakePlayerItemSortManager.statusText().withStyle(ChatFormatting.GRAY), false);
        //#else
        //$$ FGACompat.sendSuccess(context.getSource(), FGACompat.literal("Carpet FGA Addition").withStyle(ChatFormatting.GRAY), false);
        //#endif
        return 1;
    }
}

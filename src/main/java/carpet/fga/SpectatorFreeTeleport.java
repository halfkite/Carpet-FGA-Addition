//#if MC >= 1.21 && MC <= 26.3
package carpet.fga;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
//#if MC >= 1.21.11
//$$ import net.minecraft.server.permissions.Permissions;
//#endif

//#if MC == 26.3
//$$ import carpet.CarpetServer;
//#else
import java.lang.reflect.Field;
//#endif
import java.util.Collection;

/**
 * Adds scoped permission exceptions to the vanilla /tp and /teleport commands.
 * The full mode is limited to player command sources and these teleport roots.
 */
public final class SpectatorFreeTeleport {
    private static final int GAMEMASTER_PERMISSION_LEVEL = 2;
    private static final SimpleCommandExceptionType SELF_ONLY = new SimpleCommandExceptionType(
            Component.translatable("carpet-fga-addition.command.spectatorFreeTeleport.selfOnly")
    );

    private SpectatorFreeTeleport() {
    }

    public static boolean isRealOperator(CommandSourceStack source) {
        //#if MC >= 1.21.11
        //$$ return source.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER);
        //#elseif MC >= 1.21.8
        //$$ return source.hasPermission(GAMEMASTER_PERMISSION_LEVEL);
        //#else
        if (source.hasPermission(GAMEMASTER_PERMISSION_LEVEL)) {
            return true;
        }
        if (source.getEntity() instanceof ServerPlayer player) {
            //#if MC >= 26.2
            //$$ return player.serverLevel().getServer().getProfilePermissions(player.getGameProfile()) >= GAMEMASTER_PERMISSION_LEVEL;
            //#else
            return player.server.getProfilePermissions(player.getGameProfile()) >= GAMEMASTER_PERMISSION_LEVEL;
            //#endif
        }
        return false;
        //#endif
    }

    /**
     * TIS and AMS intentionally remove cheat-command access from operators.
     * When either rule is active, do not turn the spectator convenience rule
     * into a way for operators to regain broader teleport authority.
     */
    public static boolean isOperatorCheatPreventionEnabled() {
        //#if MC == 26.3
        //$$ return isRuleEnabled("opPlayerNoCheat") || isRuleEnabled("preventAdministratorCheat");
        //#else
        return readBooleanRule("carpettisaddition.CarpetTISAdditionSettings", "opPlayerNoCheat")
                || readBooleanRule("club.mcams.carpet.AmsServerSettings", "preventAdministratorCheat");
        //#endif
    }

    //#if MC == 26.3
    //$$ // 2026-12-05T18:51+08:00 重构：从 Carpet 读取规则当前值，兼容 AMS 设置类改名与运行时开关
    //$$ private static boolean isRuleEnabled(String name) {
    //$$     var settings = CarpetServer.settingsManager;
    //$$     var rule = settings == null ? null : settings.getCarpetRule(name);
    //$$     return rule != null && Boolean.TRUE.equals(rule.value());
    //$$ }
    //#else
    private static boolean readBooleanRule(String className, String fieldName) {
        try {
            Class<?> settingsClass = Class.forName(className, false, SpectatorFreeTeleport.class.getClassLoader());
            Field field = settingsClass.getField(fieldName);
            return field.getType() == boolean.class && field.getBoolean(null);
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return false;
        }
    }
    //#endif

    public static boolean isPermissionBypassingSpectator(CommandSourceStack source) {
        if (!"true".equals(FGASettings.spectatorFreeTeleport)) {
            return false;
        }
        if (!(source.getEntity() instanceof ServerPlayer player) || !player.isSpectator()) {
            return false;
        }
        // With TIS/AMS cheat prevention enabled, operators have the same self-only
        // spectator route as non-operators. Otherwise operators retain vanilla /tp.
        return !isRealOperator(source) || isOperatorCheatPreventionEnabled();
    }

    public static boolean isPermissionBypassingSpectator(Object source) {
        return source instanceof CommandSourceStack stack && isPermissionBypassingSpectator(stack);
    }

    public static boolean canUseTeleportCommand(CommandSourceStack source) {
        return (isRealOperator(source) && !isOperatorCheatPreventionEnabled())
                || isFullAccess(source)
                || isPermissionBypassingSpectator(source);
    }

    public static boolean isEnabled() {
        return !"false".equals(FGASettings.spectatorFreeTeleport);
    }

    public static boolean isFullAccess(CommandSourceStack source) {
        return "full".equals(FGASettings.spectatorFreeTeleport)
                && source.getEntity() instanceof ServerPlayer;
    }

    /**
     * Allows entity-selector parsing/suggestions for players granted teleport access.
     */
    public static boolean allowEntitySelectors(Object source) {
        if (source instanceof CommandSourceStack stack && isFullAccess(stack)) {
            return true;
        }
        //#if MC >= 1.21.11
        //$$ if (source instanceof SharedSuggestionProvider provider && provider.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)) {
        //#elseif MC >= 1.21.8
        //$$ if (source instanceof CommandSourceStack stack && stack.hasPermission(GAMEMASTER_PERMISSION_LEVEL)) {
        //#else
        if (source instanceof SharedSuggestionProvider provider && provider.hasPermission(GAMEMASTER_PERMISSION_LEVEL)) {
        //#endif
            return true;
        }
        return isPermissionBypassingSpectator(source);
    }

    /**
     * Runtime selector permission bypass for full-access players and self-only spectators.
     */
    public static boolean bypassSelectorPermissionCheck(CommandSourceStack source) {
        return isFullAccess(source) || isPermissionBypassingSpectator(source);
    }

    public static void ensureSelfOnlyTargets(CommandSourceStack source, Collection<? extends Entity> targets)
            throws CommandSyntaxException {
        if (!isPermissionBypassingSpectator(source)) {
            return;
        }
        Entity self = source.getEntity();
        if (!(self instanceof ServerPlayer)) {
            throw SELF_ONLY.create();
        }
        if (targets.isEmpty()) {
            throw SELF_ONLY.create();
        }
        for (Entity target : targets) {
            if (target != self) {
                throw SELF_ONLY.create();
            }
        }
    }
}
//#endif

//#if MC >= 1.21.1 && MC <= 26.3
package carpet.fga;

import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Capacity is snapshotted after Carpet loads the world rules, never changed live. */
public final class BarrelCapacityManager {
    private static final Logger LOGGER = LoggerFactory.getLogger("carpet-fga-addition");
    private static volatile boolean active;
    private static boolean warnedOverflow;

    private BarrelCapacityManager() { }

    public static void load() {
        active = FGASettings.doubleBarrelCapacity;
        warnedOverflow = false;
        if (!active || !FabricLoader.getInstance().isModLoaded("carpet-tis-addition")) return;
        try {
            //#if MC == 26.3
            //$$ // 2026-12-05T19:16+08:00 重构：启动时读取 Carpet 的布尔规则，无法确认 TIS 状态时关闭 FGA 扩容
            //$$ var settings = carpet.CarpetServer.settingsManager;
            //$$ var rule = settings == null ? null : settings.getCarpetRule("largeBarrel");
            //$$ if (rule == null || !(rule.value() instanceof Boolean largeBarrel)) {
            //$$     active = false;
            //$$     LOGGER.warn("Missing or non-boolean TIS largeBarrel rule; FGA barrel expansion is disabled for this session");
            //$$     return;
            //$$ }
            //$$ if (largeBarrel) {
            //#else
            if (Class.forName("carpettisaddition.CarpetTISAdditionSettings").getField("largeBarrel").getBoolean(null)) {
            //#endif
                active = false;
                LOGGER.warn(FGAText.raw("carpet-fga-addition.features.barrel.tis"));
            }
        //#if MC == 26.3
        //$$ } catch (RuntimeException | LinkageError exception) {
        //#else
        } catch (ReflectiveOperationException | LinkageError exception) {
        //#endif
            active = false;
            LOGGER.warn("Cannot verify TIS largeBarrel; FGA barrel expansion is disabled for this session", exception);
        }
    }

    public static boolean active() { return active; }

    public static synchronized void warnOverflow() {
        if (active || warnedOverflow) return;
        warnedOverflow = true;
        LOGGER.warn(FGAText.raw("carpet-fga-addition.features.barrel.overflow"));
    }

    public static void clear() { active = false; warnedOverflow = false; }
}
//#endif

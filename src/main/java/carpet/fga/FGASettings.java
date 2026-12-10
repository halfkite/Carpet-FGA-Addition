package carpet.fga;

//#if MC >= 1.19
import carpet.api.settings.Validator;
import carpet.api.settings.CarpetRule;
//#else
//$$ import carpet.settings.Validator;
//$$ import carpet.settings.ParsedRule;
//#endif
import carpet.settings.Rule;
import carpet.utils.Messenger;
import net.minecraft.commands.CommandSourceStack;
//#if MC >= 1.19.3
import net.minecraft.core.registries.BuiltInRegistries;
//#else
//$$ import net.minecraft.core.Registry;
//#endif
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
//#if MC >= 1.21.2
//$$ import net.minecraft.world.entity.EntitySpawnReason;
//#endif
//#if MC >= 26.2
//$$ import net.minecraft.world.entity.EntitySpawnRequest;
//#endif
import net.minecraft.world.item.ItemStack;

import java.util.HashSet;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

//#if MC >= 1.19
import static carpet.api.settings.RuleCategory.FEATURE;
//#else
//$$ import static carpet.settings.RuleCategory.FEATURE;
//#endif

/**
 * Carpet FGA Addition 规则定义。
 * 所有规则通过 /carpet 命令管理，归属 FGA 分类。
 */
public class FGASettings {

    /** FGA 自定义分类，会出现在 /carpet 菜单中作为可点击选项 */
    public static final String FGA = "FGA";

    //#if MC == 26.3 || MC == 26.4
    //$$ @carpet.api.settings.Rule(categories = {FGA, FEATURE})
    //$$ public static boolean fakePlayerDropEnhancement = false;
    //#endif

    @carpet.api.settings.Rule(categories = {FGA, FEATURE})
    public static boolean quickCraftCrossBoxSort = false;

    //#if MC >= 1.21.1
    @carpet.api.settings.Rule(categories = {FGA, FEATURE})
    public static boolean silentAutoEat = false;
    //#endif

    //#if MC >= 1.21.1 && MC <= 26.3
    @carpet.api.settings.Rule(categories = {FGA, FEATURE}, options = {"false", "true", "console"})
    public static String abnormalDisconnectNotice = "false";

    @carpet.api.settings.Rule(categories = {FGA, FEATURE})
    public static boolean vehicleJump = false;

    @carpet.api.settings.Rule(categories = {FGA, FEATURE}, validators = RestartBarrelValidator.class)
    public static boolean doubleBarrelCapacity = false;

    @carpet.api.settings.Rule(categories = {FGA, FEATURE}, options = {"false", "4", "8"},
            strict = false, validators = PlayerVehicleCapacityValidator.class)
    public static String playerVehicleCapacity = "false";

    @carpet.api.settings.Rule(categories = {FGA, FEATURE})
    public static boolean vehicleNoCramming = false;

    @carpet.api.settings.Rule(categories = {FGA, FEATURE}, options = {"false", "0,0", "30,10"},
            strict = false, validators = IceFormationChancesValidator.class)
    public static String iceFormationChances = "false";

    @carpet.api.settings.Rule(categories = {FGA, FEATURE})
    public static boolean fastEating = false;

    @carpet.api.settings.Rule(categories = {FGA, FEATURE})
    public static boolean noSnowAccumulation = false;

    @carpet.api.settings.Rule(categories = {FGA, FEATURE}, options = {"false", "true", "1", "2", "3", "4", "5"},
            strict = false, validators = FlatBedrockValidator.class)
    public static String flatBedrock = "false";

    public static class RestartBarrelValidator extends Validator<Boolean> {
        @Override
        public Boolean validate(CommandSourceStack source, CarpetRule<Boolean> rule, Boolean value, String input) {
            if (source != null && value != doubleBarrelCapacity) {
                source.sendSuccess(() -> FGAText.text("carpet-fga-addition.features.barrel.restart"), false);
            }
            return value;
        }
    }

    public static class PlayerVehicleCapacityValidator extends Validator<String> {
        @Override
        public String validate(CommandSourceStack source, CarpetRule<String> rule, String value, String input) {
            if (!NewFeatureOptions.validCapacity(value)) return null;
            if (source != null && NewFeatureOptions.capacity(value) > 24 && !vehicleNoCramming) {
                source.sendSuccess(() -> FGAText.text("carpet-fga-addition.features.vehicle.crammingAdvice"), false);
            }
            return value;
        }
    }

    public static class IceFormationChancesValidator extends Validator<String> {
        @Override
        public String validate(CommandSourceStack source, CarpetRule<String> rule, String value, String input) {
            return NewFeatureOptions.validIce(value) ? value : null;
        }
    }

    public static class FlatBedrockValidator extends Validator<String> {
        @Override
        public String validate(CommandSourceStack source, CarpetRule<String> rule, String value, String input) {
            return NewFeatureOptions.validBedrock(value) ? value : null;
        }
    }
    //#endif

    //#if MC >= 1.21.1 && MC <= 26.3
    @carpet.api.settings.Rule(categories = {FGA, FEATURE}, options = {"false", "true"})
    public static boolean enhancedFakePlayerRejoin = false;
    //#endif

    //#if MC >= 1.21 && MC <= 26.3
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
            options = {"false", "true"})
    public static boolean customJoinNotice = false;

    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
            options = {"false", "true"})
    public static boolean serverAnnouncements = false;
    //#endif

    //#if MC >= 1.21 && MC <= 26.4
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
            options = {"false", "true", "onlyfake", "opreal", "ops"})
    public static String playerPossession = "false";

    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
            options = {"-1", "16", "32", "64", "128", "256", "1024"},
            strict = false,
            validators = FGASettings.PlayerPossessionDistanceValidator.class)
    public static double playerPossessionDistance = -1.0D;

    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
            options = {"false", "true"})
    public static boolean playerPossessionCrossDimension = true;

    //#if MC >= 1.21 && MC <= 26.4
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
            options = {"false", "true"})
    public static boolean showControllerPrefix = false;

    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
            options = {"false", "true"})
    public static boolean permissionSwapsToo = true;
    //#endif
    //#endif

    //#if MC >= 1.21 && MC <= 26.3
    //#if MC >= 1.19
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        options = {"false", "true"},
        strict = false
    )
    //#else
    //$$ @Rule(
        //$$ desc = "允许 QuickCraft 客户端通过服务端校验放置投影实体并扣除材料",
        //$$ category = {FGA, FEATURE},
        //$$ options = {"false", "true"},
        //$$ strict = false
    //$$ )
    //#endif
    public static boolean quickCraftEasyPlaceEntities = false;
    //#endif

    /**
     * 假人玩家名字的最大长度（字符数）。
     * -1 表示不做修改，使用原版/carpet 默认行为（服务器 16，单人 40）。
     * 设为 1-128 之间的值则覆盖原版限制。
     * 客户端通过兼容网络别名显示超过 16 字符的名字，无需安装本模组。
     */
    //#if MC >= 1.19
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        options = {"-1", "16", "32", "64", "128"},
        strict = false,
        validators = FGASettings.NameLengthValidator.class,
        conditions = FGASettings.Minecraft1_18OrNewerCondition.class
    )
    //#else
    //$$ @Rule(
        //$$ desc = "假人名字最大长度，-1=不修改并沿用原版限制，设为 1-128 则覆盖，长名字会以兼容别名发送给客户端",
        //$$ category = {FGA, FEATURE},
        //$$ options = {"-1", "16", "32", "64", "128"},
        //$$ strict = false,
        //$$ validate = FGASettings.NameLengthValidator.class,
        //$$ condition = FGASettings.Minecraft1_18OrNewerCondition.class
    //$$ )
    //#endif
    public static int fakePlayerNameLength = -1;

    //#if MC >= 1.21
    //#if MC >= 1.19
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        options = {"false", "[]", "[bot_,hsds]"},
        strict = false,
        validators = FGASettings.FakePlayerNamePresetsValidator.class,
        conditions = FGASettings.Minecraft1_21_1OrNewerCondition.class
    )
    //#else
    //$$ @Rule(
        //$$ desc = "Customizes the fake-player name suggestions shown by /player",
        //$$ category = {FGA, FEATURE},
        //$$ options = {"false", "[]", "[bot_,hsds]"},
        //$$ strict = false,
        //$$ validate = FGASettings.FakePlayerNamePresetsValidator.class,
        //$$ condition = FGASettings.Minecraft1_21_1OrNewerCondition.class
    //$$ )
    //#endif
    public static String fakePlayerNamePresets = "false";

    public static class FakePlayerNamePresetsValidator extends
            //#if MC >= 1.19
            Validator<String> {
            //#else
            //$$ Validator<String> {
            //#endif
        @Override
        public String validate(CommandSourceStack source,
                               //#if MC >= 1.19
                               CarpetRule<String> currentRule,
                               //#else
                               //$$ ParsedRule<String> currentRule,
                               //#endif
                               String newValue, String userInput) {
            try {
                return normalizeFakePlayerNamePresets(newValue);
            } catch (IllegalArgumentException exception) {
                Messenger.m(source, "r " + exception.getMessage());
                return null;
            }
        }
    }

    public static List<String> fakePlayerNamePresetValues() {
        return parseFakePlayerNamePresets(fakePlayerNamePresets);
    }

    private static String normalizeFakePlayerNamePresets(String raw) {
        String value = raw == null ? "" : raw.trim();
        if (value.equalsIgnoreCase("false")) return "false";
        if (value.length() < 2 || value.charAt(0) != '[' || value.charAt(value.length() - 1) != ']') {
            throw new IllegalArgumentException("fakePlayerNamePresets must be false or [name,name]");
        }
        String body = value.substring(1, value.length() - 1).trim();
        if (body.isEmpty()) return "[]";
        LinkedHashSet<String> names = new LinkedHashSet<>();
        for (String rawName : body.split(",", -1)) {
            String name = rawName.trim();
            if (name.isEmpty()) throw new IllegalArgumentException("fake-player preset names cannot be empty");
            if (name.length() > 128) throw new IllegalArgumentException("fake-player preset names cannot exceed 128 characters");
            for (int i = 0; i < name.length(); i++) {
                char c = name.charAt(i);
                if (Character.isWhitespace(c) || c == '[' || c == ']' || c == ',') {
                    throw new IllegalArgumentException("fake-player preset names cannot contain whitespace, commas, or brackets");
                }
            }
            names.add(name);
        }
        return "[" + String.join(",", names) + "]";
    }

    private static List<String> parseFakePlayerNamePresets(String raw) {
        String normalized;
        try {
            normalized = normalizeFakePlayerNamePresets(raw);
        } catch (IllegalArgumentException ignored) {
            return List.of();
        }
        if (normalized.equalsIgnoreCase("false") || normalized.equals("[]")) return List.of();
        String body = normalized.substring(1, normalized.length() - 1);
        List<String> names = new ArrayList<>();
        for (String name : body.split(",", -1)) names.add(name);
        return List.copyOf(names);
    }
    //#endif

    public static class Minecraft1_18OrNewerCondition implements
            //#if MC >= 1.19
            carpet.api.settings.Rule.Condition {
            //#else
            //$$ carpet.settings.Condition {
            //#endif
        @Override
        public boolean
                //#if MC >= 1.19
                shouldRegister() {
                //#else
                //$$ isTrue() {
                //#endif
            //#if MC >= 1.19
            return true;
            //#else
            //$$ return false;
            //#endif
        }
    }

    //#if MC >= 1.19
    @carpet.api.settings.Rule(categories = {FGA, FEATURE}
    )
    //#else
    //$$ @Rule(
        //$$ desc = "启用假人范围控制命令，可进行区域放置、右键和破坏",
        //$$ category = {FGA, FEATURE}
    //$$ )
    //#endif
    public static boolean fakePlayerRangeControl = false;

    //#if MC >= 1.21 && MC <= 26.4
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        options = {"false", "true"}
    )
    public static boolean unlimitedMultiplayerPlayers = false;
    //#endif

    //#if MC >= 1.19
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        conditions = FGASettings.Minecraft1_16OrNewerCondition.class
    )
    //#else
    //$$ @Rule(
        //$$ desc = "Regenerates destroyed vanilla End gateways without changing surrounding blocks",
        //$$ category = {FGA, FEATURE},
        //$$ condition = FGASettings.Minecraft1_16OrNewerCondition.class
    //$$ )
    //#endif
    public static boolean endGatewayRegeneration = false;

    //#if MC >= 1.19
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        options = {"false", "true", "controlled"},
        strict = false,
        conditions = Minecraft1_16OrNewerCondition.class
    )
    //#else
    //$$ @Rule(
        //$$ desc = "Controls wandering trader despawning: false, true, or controlled",
        //$$ category = {FGA, FEATURE},
        //$$ options = {"false", "true", "controlled"},
        //$$ strict = false,
        //$$ condition = Minecraft1_16OrNewerCondition.class
    //$$ )
    //#endif
    public static String wanderingTraderNoDespawn = "false";

    //#if MC >= 1.19
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        options = {"false", "always", "adaptive"},
        validators = FGASettings.FakePlayerProfilePreloadValidator.class,
        conditions = FGASettings.Minecraft1_20_1OrNewerCondition.class
    )
    //#else
    //$$ @Rule(
        //$$ desc = "Asynchronously preloads fake-player profiles before spawning",
        //$$ category = {FGA, FEATURE},
        //$$ options = {"false", "always", "adaptive"},
        //$$ validate = FGASettings.FakePlayerProfilePreloadValidator.class,
        //$$ condition = FGASettings.Minecraft1_20_1OrNewerCondition.class
    //$$ )
    //#endif
    public static String fakePlayerProfilePreload = "false";

    public static class FakePlayerProfilePreloadValidator extends
            //#if MC >= 1.19
            Validator<String> {
            //#else
            //$$ Validator<String> {
            //#endif
        @Override
        public String validate(CommandSourceStack source,
                               //#if MC >= 1.19
                               CarpetRule<String> currentRule,
                               //#else
                               //$$ ParsedRule<String> currentRule,
                               //#endif
                               String newValue, String userInput) {
            if (!Set.of("false", "always", "adaptive").contains(newValue)) {
                Messenger.m(source, "r fakePlayerProfilePreload must be false, always, or adaptive");
                return null;
            }
            //#if MC == 1.20.1 || MC >= 1.21.1
            FakePlayerProfilePreloadManager.clearAll();
            //#endif
            return newValue;
        }
    }

    public static class Minecraft1_21_1OnlyCondition implements
            //#if MC >= 1.19
            carpet.api.settings.Rule.Condition {
            //#else
            //$$ carpet.settings.Condition {
            //#endif
        @Override
        public boolean
                //#if MC >= 1.19
                shouldRegister() {
                //#else
                //$$ isTrue() {
                //#endif
            //#if MC >= 1.21.1
            return true;
            //#else
            //$$ return false;
            //#endif
        }
    }

    public static class Minecraft1_21_1OrNewerCondition implements
            //#if MC >= 1.19
            carpet.api.settings.Rule.Condition {
            //#else
            //$$ carpet.settings.Condition {
            //#endif
        @Override
        public boolean
                //#if MC >= 1.19
                shouldRegister() {
                //#else
                //$$ isTrue() {
                //#endif
            //#if MC >= 1.21.1
            return true;
            //#else
            //$$ return false;
            //#endif
        }
    }

    public static class Minecraft1_16OrNewerCondition implements
            //#if MC >= 1.19
            carpet.api.settings.Rule.Condition {
            //#else
            //$$ carpet.settings.Condition {
            //#endif
        @Override
        public boolean
                //#if MC >= 1.19
                shouldRegister() {
                //#else
                //$$ isTrue() {
                //#endif
            return true;
        }
    }

    public static class Minecraft1_21OrNewerCondition implements
            //#if MC >= 1.19
            carpet.api.settings.Rule.Condition {
            //#else
            //$$ carpet.settings.Condition {
            //#endif
        @Override
        public boolean
                //#if MC >= 1.19
                shouldRegister() {
                //#else
                //$$ isTrue() {
                //#endif
            //#if MC >= 1.21 && MC <= 26.3
            return true;
            //#else
            //$$ return false;
            //#endif
        }
    }

    public static class WoodStonecuttingRecipesCondition implements
            //#if MC >= 1.19
            carpet.api.settings.Rule.Condition {
            //#else
            //$$ carpet.settings.Condition {
            //#endif
        @Override
        public boolean
                //#if MC >= 1.19
                shouldRegister() {
                //#else
                //$$ isTrue() {
                //#endif
            //#if MC >= 1.20.1 && MC <= 26.3
            return true;
            //#else
            //$$ return false;
            //#endif
        }
    }

    public static class DeepslateStonecuttingRecipesCondition implements
            //#if MC >= 1.19
            carpet.api.settings.Rule.Condition {
            //#else
            //$$ carpet.settings.Condition {
            //#endif
        @Override
        public boolean
                //#if MC >= 1.19
                shouldRegister() {
                //#else
                //$$ isTrue() {
                //#endif
            //#if MC >= 1.21 && MC <= 26.3
            return true;
            //#else
            //$$ return false;
            //#endif
        }
    }

    //#if MC >= 1.19
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        options = {"false", "true"},
        conditions = FGASettings.DeepslateStonecuttingRecipesCondition.class
    )
    //#else
    //$$ @Rule(
        //$$ desc = "Makes deepslate behave in the stonecutter like it does in 26.1+",
        //$$ category = {FGA, FEATURE},
        //$$ options = {"false", "true"},
        //$$ condition = FGASettings.DeepslateStonecuttingRecipesCondition.class
    //$$ )
    //#endif
    public static boolean deepslateStonecuttingRecipes = false;

    //#if MC >= 1.21 && MC <= 26.3
    //#if MC >= 1.19
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        options = {"false", "true"},
        conditions = FGASettings.Minecraft1_20_1OrNewerCondition.class
    )
    //#else
    //$$ @Rule(
        //$$ desc = "Removes the anvil prior-work penalty and the 40-level too-expensive limit",
        //$$ category = {FGA, FEATURE},
        //$$ options = {"false", "true"},
        //$$ condition = FGASettings.Minecraft1_20_1OrNewerCondition.class
    //$$ )
    //#endif
    public static boolean anvilNoPriorWorkPenalty = false;
    //#endif

    //#if MC >= 1.21 && MC <= 26.3
    //#if MC >= 1.19
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        options = {"false", "0", "1"},
        strict = false,
        validators = FGASettings.EnchantmentLevelLimitIncreaseValidator.class,
        conditions = FGASettings.Minecraft1_21OrNewerCondition.class
    )
    //#else
    //$$ @Rule(
        //$$ desc = "Increases every enchantment's vanilla maximum level by the configured amount",
        //$$ category = {FGA, FEATURE},
        //$$ options = {"false", "0", "1"},
        //$$ strict = false,
        //$$ validate = FGASettings.EnchantmentLevelLimitIncreaseValidator.class,
        //$$ condition = FGASettings.Minecraft1_21OrNewerCondition.class
    //$$ )
    //#endif
    public static String enchantmentLevelLimitIncrease = "false";

    //#if MC >= 1.19
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        options = {"false", "true"},
        conditions = FGASettings.Minecraft1_21OrNewerCondition.class
    )
    //#else
    //$$ @Rule(
        //$$ desc = "Adds enchantment levels together when combining items in an anvil",
        //$$ category = {FGA, FEATURE},
        //$$ options = {"false", "true"},
        //$$ condition = FGASettings.Minecraft1_21OrNewerCondition.class
    //$$ )
    //#endif
    public static boolean enchantmentLevelAddition = false;

    //#if MC >= 1.21 && MC <= 26.3
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        options = {"false", "true"}
    )
    public static boolean fireAspectOnTools = false;
    //#endif

    //#if MC >= 1.21 && MC <= 26.3
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        options = {"false", "true"}
    )
    public static boolean soulSpeedNoDurability = false;

    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        options = {"false", "true"}
    )
    public static boolean thornsNoDurability = false;
    //#endif

    public static int enchantmentLevelLimitIncrease() {
        return EnchantmentLevelRules.parseIncrease(enchantmentLevelLimitIncrease);
    }

    public static class EnchantmentLevelLimitIncreaseValidator extends Validator<String> {
        @Override
        public String validate(CommandSourceStack source,
                               CarpetRule<String> currentRule,
                               String newValue,
                               String userInput) {
            String normalized = EnchantmentLevelRules.normalizeIncrease(newValue);
            if (normalized != null) return normalized;
            Messenger.m(source, "r enchantmentLevelLimitIncrease must be false or an integer from 0 to 254");
            return null;
        }
    }
    //#endif

    //#if MC >= 1.21 && MC <= 26.4
    public static final String EXPERIENCE_LEVEL_COST_29_30 = "29-30";
    public static final String EXPERIENCE_LEVEL_COST_0_1 = "0-1";
    private static final String LEGACY_EXPERIENCE_LEVEL_COST_29_30 = "30级后每级升级消耗经验与29到30一样";
    private static final String LEGACY_EXPERIENCE_LEVEL_COST_0_1 = "每级升级消耗经验与0到1一样";

    //#if MC >= 1.19
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        options = {"false", "29-30", "0-1"},
        strict = false,
        validators = FGASettings.ExperienceLevelCostValidator.class,
        conditions = FGASettings.Minecraft1_20_1OrNewerCondition.class
    )
    //#else
    //$$ @Rule(
        //$$ desc = "Flattens experience required for level upgrades",
        //$$ category = {FGA, FEATURE},
        //$$ options = {"false", "29-30", "0-1"},
        //$$ strict = false,
        //$$ validate = FGASettings.ExperienceLevelCostValidator.class,
        //$$ condition = FGASettings.Minecraft1_20_1OrNewerCondition.class
    //$$ )
    //#endif
    public static String experienceLevelCost = "false";

    public static boolean usesExperienceLevelCost29To30() {
        return EXPERIENCE_LEVEL_COST_29_30.equals(experienceLevelCost)
                || LEGACY_EXPERIENCE_LEVEL_COST_29_30.equals(experienceLevelCost);
    }

    public static class Minecraft1_20_1Or1_21_1Condition implements
            //#if MC >= 1.19
            carpet.api.settings.Rule.Condition {
            //#else
            //$$ carpet.settings.Condition {
            //#endif
        @Override
        public boolean
                //#if MC >= 1.19
                shouldRegister() {
                //#else
                //$$ isTrue() {
                //#endif
            //#if MC == 1.20.1
            //$$ return true;
            //#elseif MC == 1.21.1
            return true;
            //#else
            //$$ return false;
            //#endif
        }
    }

    public static boolean usesExperienceLevelCost0To1() {
        return EXPERIENCE_LEVEL_COST_0_1.equals(experienceLevelCost)
                || LEGACY_EXPERIENCE_LEVEL_COST_0_1.equals(experienceLevelCost);
    }

    public static class ExperienceLevelCostValidator extends Validator<String> {
        @Override
        public String validate(CommandSourceStack source,
                               CarpetRule<String> currentRule,
                               String newValue,
                               String userInput) {
            String value = newValue == null ? "" : newValue.trim();
            if (value.length() >= 2) {
                char first = value.charAt(0);
                char last = value.charAt(value.length() - 1);
                if ((first == '"' && last == '"') || (first == '\'' && last == '\'')) {
                    value = value.substring(1, value.length() - 1).trim();
                }
            }
            if (value.equalsIgnoreCase("false")) return "false";
            if (value.equals(EXPERIENCE_LEVEL_COST_29_30)
                    || value.equals("30")
                    || value.equals(LEGACY_EXPERIENCE_LEVEL_COST_29_30)) {
                return EXPERIENCE_LEVEL_COST_29_30;
            }
            if (value.equals(EXPERIENCE_LEVEL_COST_0_1)
                    || value.equals("1")
                    || value.equals(LEGACY_EXPERIENCE_LEVEL_COST_0_1)) {
                return EXPERIENCE_LEVEL_COST_0_1;
            }
            Messenger.m(source, "r experienceLevelCost must be false, 29-30, or 0-1");
            return null;
        }
    }
    //#endif

    //#if MC >= 1.20.1 && MC <= 26.3
    //#if MC >= 1.19
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        options = {"false", "true"},
        conditions = FGASettings.WoodStonecuttingRecipesCondition.class
    )
    //#else
    //$$ @Rule(
        //$$ desc = "Allows wood products to be crafted in the stonecutter",
        //$$ category = {FGA, FEATURE},
        //$$ options = {"false", "true"},
        //$$ condition = FGASettings.WoodStonecuttingRecipesCondition.class
    //$$ )
    //#endif
    public static boolean woodStonecuttingRecipes = false;
    //#endif

    //#if MC >= 1.21 && MC <= 26.3
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        options = {"false", "true"}
    )
    public static boolean lightSourceStonecuttingRecipes = false;

    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        options = {"false", "true", "onlyholding"},
        strict = false,
        validators = FGASettings.LightBlockBreakableValidator.class
    )
    public static String lightBlockBreakable = "false";

    public static class LightBlockBreakableValidator extends Validator<String> {
        @Override
        public String validate(CommandSourceStack source, CarpetRule<String> currentRule,
                               String newValue, String userInput) {
            String value = newValue == null ? "" : newValue.trim().toLowerCase(java.util.Locale.ROOT);
            if ("false".equals(value) || "true".equals(value) || "onlyholding".equals(value)) return value;
            Messenger.m(source, "r lightBlockBreakable must be false, true, or onlyholding");
            return null;
        }
    }
    //#endif

    //#if MC >= 1.20.1 && MC <= 26.3
    //#if MC >= 1.19
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        options = {"false", "true"}
    )
    //#else
    //$$ @Rule(
        //$$ desc = "Prevents villagers from crafting wheat into bread",
        //$$ category = {FGA, FEATURE},
        //$$ options = {"false", "true"}
    //$$ )
    //#endif
    public static boolean villagerDoNotCraftBread = false;

    // 2026-12-06T16:43+08:00 重构：26.3 的交易升级 Mixin 未接入，仅保留兼容字段
    //#if MC != 26.3
    //#if MC >= 1.19
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        options = {"false", "true"}
    )
    //#else
    //$$ @Rule(
        //$$ desc = "Lets villagers finish profession upgrades while trading",
        //$$ category = {FGA, FEATURE},
        //$$ options = {"false", "true"}
    //$$ )
    //#endif
    //#endif
    public static boolean villagerUpgradeWhileTrading = false;
    //#endif

    //#if MC >= 1.21 && MC <= 26.3
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        options = {"false", "true"},
        strict = false,
        validators = FGASettings.VillagerMinimumTradePriceValidator.class
    )
    public static String villagerMinimumTradePrice = "false";

    public static class VillagerMinimumTradePriceValidator extends Validator<String> {
        @Override
        public String validate(CommandSourceStack source,
                               CarpetRule<String> currentRule,
                               String newValue,
                               String userInput) {
            String value = newValue == null ? "" : newValue.trim().toLowerCase(java.util.Locale.ROOT);
            // Keep old worlds readable while removing the legacy option from the rule UI.
            if ("onlynew".equals(value)) value = "true";
            if ("false".equals(value) || "true".equals(value)) return value;
            Messenger.m(source, "r villagerMinimumTradePrice must be false or true");
            return null;
        }
    }

    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        options = {"false", "onlyvanilla", "more"},
        strict = false,
        validators = FGASettings.VillagerMaxEnchantmentTradesValidator.class
    )
    public static String villagerOnlyMaxEnchantmentBooks = "false";

    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        options = {"false", "onlyvanilla", "more"},
        strict = false,
        validators = FGASettings.VillagerMaxEnchantmentTradesValidator.class
    )
    public static String villagerOnlyMaxEnchantmentEquipment = "false";

    public static class VillagerMaxEnchantmentTradesValidator extends Validator<String> {
        @Override
        public String validate(CommandSourceStack source,
                               CarpetRule<String> currentRule,
                               String newValue,
                               String userInput) {
            String value = newValue == null ? "" : newValue.trim().toLowerCase(java.util.Locale.ROOT);
            if (java.util.Set.of("false", "onlyvanilla", "more").contains(value)) return value;
            Messenger.m(source, "r villager max enchantment trades must be false, onlyvanilla, or more");
            return null;
        }
    }
    //#endif

    //#if MC >= 1.20.1 && MC <= 26.3
    // 2026-12-06T16:43+08:00 重构：26.3 未接入玩家加载距离命令和管理器，仅保留兼容字段
    //#if MC == 1.20.1 || MC == 1.21.1
    //#if MC >= 1.19
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        options = {"false", "true", "ops", "0", "1", "2", "3", "4"},
        strict = false,
        validators = FGASettings.PlayerLoadDistanceValidator.class,
        conditions = FGASettings.Minecraft1_20_1OrNewerCondition.class
    )
    //#else
    //$$ @Rule(
        //$$ desc = "Controls per-player chunk loading distance commands",
        //$$ category = {FGA, FEATURE},
        //$$ options = {"false", "true", "ops", "0", "1", "2", "3", "4"},
        //$$ strict = false,
        //$$ validate = FGASettings.PlayerLoadDistanceValidator.class,
        //$$ condition = FGASettings.Minecraft1_20_1OrNewerCondition.class
    //$$ )
    //#endif
    //#endif
    public static String playerLoadDistance = "false";

    public static class PlayerLoadDistanceValidator extends Validator<String> {
        @Override
        public String validate(CommandSourceStack source,
                //#if MC >= 1.19
                CarpetRule<String> currentRule,
                //#else
                //$$ ParsedRule<String> currentRule,
                //#endif
                String newValue, String userInput) {
            String value = newValue == null ? "" : newValue.trim().toLowerCase(java.util.Locale.ROOT);
            if (Set.of("false", "true", "ops", "0", "1", "2", "3", "4").contains(value)) return value;
            Messenger.m(source, "r playerLoadDistance must be false, true, ops, or 0-4");
            return null;
        }
    }
    //#endif

    //#if MC >= 1.21 && MC <= 26.3
    //#if MC >= 1.19
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        options = {"1", "10", "50", "100", "1000", "10000"},
        strict = false,
        validators = FGASettings.TrialSpawnerPlayerMultiplierValidator.class,
        conditions = FGASettings.Minecraft1_21OrNewerCondition.class
    )
    //#else
    //$$ @Rule(
        //$$ desc = "Makes each matching trial-spawner participant count as multiple players",
        //$$ category = {FGA, FEATURE},
        //$$ options = {"1", "10", "50", "100", "1000", "10000"},
        //$$ strict = false,
        //$$ validate = FGASettings.TrialSpawnerPlayerMultiplierValidator.class,
        //$$ condition = FGASettings.Minecraft1_21OrNewerCondition.class
    //$$ )
    //#endif
    public static int trialSpawnerPlayerMultiplier = 100;

    //#if MC >= 1.19
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        options = {"false", "true", "bot_"},
        strict = false,
        validators = FGASettings.TrialSpawnerPlayerFilterValidator.class,
        conditions = FGASettings.Minecraft1_21OrNewerCondition.class
    )
    //#else
    //$$ @Rule(
        //$$ desc = "Selects players affected by the trial-spawner multiplier: false, true, or a name prefix",
        //$$ category = {FGA, FEATURE},
        //$$ options = {"false", "true", "bot_"},
        //$$ strict = false,
        //$$ validate = FGASettings.TrialSpawnerPlayerFilterValidator.class,
        //$$ condition = FGASettings.Minecraft1_21OrNewerCondition.class
    //$$ )
    //#endif
    public static String trialSpawnerPlayerFilter = "false";

    //#if MC >= 1.19
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        options = {"false", "true", "ops", "0", "1", "2", "3", "4"},
        strict = false,
        validators = FGASettings.TrialStopCommandPermissionValidator.class,
        conditions = FGASettings.Minecraft1_21OrNewerCondition.class
    )
    //#else
    //$$ @Rule(
        //$$ desc = "Enables and controls the one-shot /trialStop stop-and-refresh command",
        //$$ category = {FGA, FEATURE},
        //$$ options = {"false", "true", "ops", "0", "1", "2", "3", "4"},
        //$$ strict = false,
        //$$ validate = FGASettings.TrialStopCommandPermissionValidator.class,
        //$$ condition = FGASettings.Minecraft1_21OrNewerCondition.class
    //$$ )
    //#endif
    public static String trialStopCommandPermission = "false";

    public static class TrialSpawnerPlayerMultiplierValidator extends Validator<Integer> {
        @Override
        public Integer validate(CommandSourceStack source, CarpetRule<Integer> currentRule,
                                Integer newValue, String userInput) {
            if (newValue != null && newValue >= 1 && newValue <= 10000) return newValue;
            Messenger.m(source, "r trialSpawnerPlayerMultiplier must be between 1 and 10000");
            return null;
        }
    }

    public static class TrialSpawnerPlayerFilterValidator extends Validator<String> {
        @Override
        public String validate(CommandSourceStack source, CarpetRule<String> currentRule,
                               String newValue, String userInput) {
            String value = newValue == null ? "" : newValue;
            if (value.length() >= 2) {
                char first = value.charAt(0);
                char last = value.charAt(value.length() - 1);
                if ((first == '"' && last == '"') || (first == '\'' && last == '\'')) {
                    value = value.substring(1, value.length() - 1);
                }
            }
            if (value.trim().isEmpty()) {
                Messenger.m(source, "r trialSpawnerPlayerFilter must be false, true, or a non-blank player-name prefix");
                return null;
            }
            if (value.equalsIgnoreCase("false")) return "false";
            if (value.equalsIgnoreCase("true")) return "true";
            return value;
        }
    }

    public static class TrialStopCommandPermissionValidator extends Validator<String> {
        @Override
        public String validate(CommandSourceStack source, CarpetRule<String> currentRule,
                               String newValue, String userInput) {
            String value = newValue == null ? "" : newValue.trim().toLowerCase(java.util.Locale.ROOT);
            if (Set.of("false", "true", "ops", "0", "1", "2", "3", "4").contains(value)) return value;
            Messenger.m(source, "r trialStopCommandPermission must be false, true, ops, or 0-4");
            return null;
        }
    }
    //#endif

    //#if MC >= 1.19
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        options = {"false", "true", "mini"},
        strict = false,
        validators = FGASettings.BabyMobNoGrowthValidator.class,
        conditions = FGASettings.BabyMobNoGrowthBaselineCondition.class
    )
    //#else
    //$$ @Rule(
        //$$ desc = "Prevents baby mobs from growing: false, true, or an exact custom name",
        //$$ category = {FGA, FEATURE},
        //$$ options = {"false", "true", "mini"},
        //$$ strict = false,
        //$$ validate = FGASettings.BabyMobNoGrowthValidator.class,
        //$$ condition = FGASettings.BabyMobNoGrowthBaselineCondition.class
    //$$ )
    //#endif
    public static String babyMobNoGrowth = "false";

    //#if MC >= 26.2 && MC <= 26.3
    //$$ @carpet.api.settings.Rule(categories = {FGA, FEATURE},
    //$$     options = {"-1", "1"},
    //$$     strict = false,
    //$$     validators = FGASettings.SulfurCubeGrowthTimeValidator.class
    //$$ )
    //$$ public static int sulfurCubeGrowthTime = -1;
    //$$
    //$$ public static class SulfurCubeGrowthTimeValidator extends Validator<Integer> {
    //$$     @Override
    //$$     public Integer validate(CommandSourceStack source, CarpetRule<Integer> currentRule,
    //$$                             Integer newValue, String userInput) {
    //$$         if (newValue != null && SulfurCubeGrowthTime.isValid(newValue)) return newValue;
    //$$         Messenger.m(source, "r sulfurCubeGrowthTime must be -1 or between 1 and "
    //$$                 + SulfurCubeGrowthTime.MAX_SECONDS + " seconds");
    //$$         return null;
    //$$     }
    //$$ }
    //#endif

    public static class BabyMobNoGrowthBaselineCondition implements
            //#if MC >= 1.19
            carpet.api.settings.Rule.Condition {
            //#else
            //$$ carpet.settings.Condition {
            //#endif
        @Override
        public boolean
                //#if MC >= 1.19
                shouldRegister() {
                //#else
                //$$ isTrue() {
                //#endif
            //#if MC >= 1.20.1 && MC <= 26.3
            return true;
            //#else
            //$$ return false;
            //#endif
        }
    }

    public static class BabyMobNoGrowthValidator extends
            //#if MC >= 1.19
            Validator<String> {
            //#else
            //$$ Validator<String> {
            //#endif
        @Override
        public String validate(CommandSourceStack source,
                               //#if MC >= 1.19
                               CarpetRule<String> currentRule,
                               //#else
                               //$$ ParsedRule<String> currentRule,
                               //#endif
                               String newValue, String userInput) {
            String unquoted = newValue == null ? "" : newValue;
            if (unquoted.length() >= 2) {
                char first = unquoted.charAt(0);
                char last = unquoted.charAt(unquoted.length() - 1);
                if ((first == '"' && last == '"') || (first == '\'' && last == '\'')) {
                    unquoted = unquoted.substring(1, unquoted.length() - 1);
                }
            }
            if (unquoted.trim().isEmpty()) {
                Messenger.m(source, "r babyMobNoGrowth must be false, true, or a non-blank custom name");
                return null;
            }
            return unquoted;
        }
    }

    //#if MC >= 1.20.1 && MC <= 26.3
    //#if MC >= 1.19
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        options = {"false", "true", "[]"},
        strict = false,
        validators = FGASettings.ResilientPlantsValidator.class,
        conditions = FGASettings.Minecraft1_20_1OrNewerCondition.class
    )
    //#else
    //$$ @Rule(
        //$$ desc = "Allows configured plants to survive without their normal support restrictions",
        //$$ category = {FGA, FEATURE},
        //$$ options = {"false", "true", "[]"},
        //$$ strict = false,
        //$$ validate = FGASettings.ResilientPlantsValidator.class,
        //$$ condition = FGASettings.Minecraft1_20_1OrNewerCondition.class
    //$$ )
    //#endif
    public static String resilientPlants = "false";

    public static class ResilientPlantsValidator extends Validator<String> {
        @Override
        public String validate(CommandSourceStack source,
                               //#if MC >= 1.19
                               CarpetRule<String> currentRule,
                               //#else
                               //$$ ParsedRule<String> currentRule,
                               //#endif
                               String newValue, String userInput) {
            try {
                String normalized = ResilientPlants.validate(newValue);
                ResilientPlants.setConfiguredBlocks(normalized);
                return normalized;
            } catch (IllegalArgumentException exception) {
                Messenger.m(source, "r " + exception.getMessage());
                return null;
            }
        }
    }

    //#if MC >= 1.21
    //#if MC >= 1.19
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        options = {"false", "[]", "[sand,gravel]"},
        strict = false,
        validators = FGASettings.ResilientBlocksValidator.class,
        conditions = FGASettings.Minecraft1_21OrNewerCondition.class
    )
    //#else
    //$$ @Rule(
        //$$ desc = "Configured blocks skip placement support checks and ignore block updates instead of checking themselves",
        //$$ category = {FGA, FEATURE},
        //$$ options = {"false", "[]", "[sand,gravel]"},
        //$$ strict = false,
        //$$ validate = FGASettings.ResilientBlocksValidator.class,
        //$$ condition = FGASettings.Minecraft1_21OrNewerCondition.class
    //$$ )
    //#endif
    public static String resilientBlocks = "false";

    public static class ResilientBlocksValidator extends Validator<String> {
        @Override
        public String validate(CommandSourceStack source,
                               //#if MC >= 1.19
                               CarpetRule<String> currentRule,
                               //#else
                               //$$ ParsedRule<String> currentRule,
                               //#endif
                               String newValue, String userInput) {
            try {
                String normalized = ResilientBlocks.validate(newValue);
                ResilientBlocks.setConfiguredBlocks(normalized);
                return normalized;
            } catch (IllegalArgumentException exception) {
                Messenger.m(source, "r " + exception.getMessage());
                return null;
            }
        }
    }
    //#endif

    //#if MC >= 1.19
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        options = {"false", "[chain]", "[piston]", "[chain,piston]"},
        strict = false,
        validators = FGASettings.ComparatorThroughBlocksValidator.class,
        conditions = FGASettings.Minecraft1_20_1OrNewerCondition.class
    )
    //#else
    //$$ @Rule(
        //$$ desc = "Allows comparators to read container signals through configured blocks",
        //$$ category = {FGA, FEATURE},
        //$$ options = {"false", "[chain]", "[piston]", "[chain,piston]"},
        //$$ strict = false,
        //$$ validate = FGASettings.ComparatorThroughBlocksValidator.class,
        //$$ condition = FGASettings.Minecraft1_20_1OrNewerCondition.class
    //$$ )
    //#endif
    public static String comparatorThroughBlocks = "false";

    public static class ComparatorThroughBlocksValidator extends Validator<String> {
        @Override
        public String validate(CommandSourceStack source,
                               //#if MC >= 1.19
                               CarpetRule<String> currentRule,
                               //#else
                               //$$ ParsedRule<String> currentRule,
                               //#endif
                               String newValue, String userInput) {
            try {
                String normalized = ComparatorThroughBlocks.validate(newValue);
                ComparatorThroughBlocks.setConfiguredBlocks(normalized);
                return normalized;
            } catch (IllegalArgumentException exception) {
                Messenger.m(source, "r " + exception.getMessage());
                return null;
            }
        }
    }
    //#endif

    //#if MC >= 1.21 && MC <= 26.3
    //#if MC >= 1.19
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        options = {"false", "true"},
        conditions = FGASettings.Minecraft1_20_1OrNewerCondition.class
    )
    //#else
    //$$ @Rule(
        //$$ desc = "Shulkers killed by shulker bullets always respawn a new shulker at the death spot, like Bedrock Edition",
        //$$ category = {FGA, FEATURE},
        //$$ options = {"false", "true"},
        //$$ condition = FGASettings.Minecraft1_20_1OrNewerCondition.class
    //$$ )
    //#endif
    public static boolean shulkerBedrockDuplication = false;

    //#if MC >= 1.19
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        options = {"false", "true"},
        conditions = FGASettings.Minecraft1_20_1OrNewerCondition.class
    )
    //#else
    //$$ @Rule(
        //$$ desc = "Shulker shell drops follow Bedrock Edition looting: a flat 50% chance to drop, dropping 1 to 1+Looting shells uniformly",
        //$$ category = {FGA, FEATURE},
        //$$ options = {"false", "true"},
        //$$ condition = FGASettings.Minecraft1_20_1OrNewerCondition.class
    //$$ )
    //#endif
    public static boolean shulkerBedrockLooting = false;

    //#if MC >= 1.19
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        options = {"false", "true", "pumpkin"},
        strict = false,
        validators = FGASettings.ShulkerAttackArmorStandValidator.class,
        conditions = FGASettings.Minecraft1_20_1OrNewerCondition.class
    )
    //#else
    //$$ @Rule(
        //$$ desc = "Allows shulkers to attack armor stands within targeting range",
        //$$ category = {FGA, FEATURE},
        //$$ options = {"false", "true", "pumpkin"},
        //$$ strict = false,
        //$$ validate = FGASettings.ShulkerAttackArmorStandValidator.class,
        //$$ condition = FGASettings.Minecraft1_20_1OrNewerCondition.class
    //$$ )
    //#endif
    public static String shulkerAttackArmorStand = "false";

    public static class ShulkerAttackArmorStandValidator extends
            //#if MC >= 1.19
            Validator<String> {
            //#else
            //$$ Validator<String> {
            //#endif
        @Override
        public String validate(CommandSourceStack source,
                               //#if MC >= 1.19
                               CarpetRule<String> currentRule,
                               //#else
                               //$$ ParsedRule<String> currentRule,
                               //#endif
                               String newValue, String userInput) {
            // Legacy option names from earlier builds normalize to pumpkin so saved configs keep working.
            if ("pumpkin".equals(newValue) || "onlyWithPumpkinHead".equals(newValue) || "onlyWithShulkerShell".equals(newValue)) {
                return "pumpkin";
            }
            if ("false".equals(newValue) || "true".equals(newValue)) {
                return newValue;
            }
            Messenger.m(source, "r shulkerAttackArmorStand must be false, true, or pumpkin");
            return null;
        }
    }
    //#endif

    //#if MC >= 1.19
    @carpet.api.settings.Rule(categories = {FGA, FEATURE}
    )
    //#else
    //$$ @Rule(
        //$$ desc = "Allows unquoted command arguments to contain Unicode characters",
        //$$ category = {FGA, FEATURE}
    //$$ )
    //#endif
    public static boolean fgaUnicodeArgumentsSupport = false;

    /** Category used by the inventory sorter rules so they can be filtered together in /carpet. */
    public static final String FAKE_PLAYER_ITEM_SORT = "假人分类";

    //#if MC >= 1.16.5
    //#if MC >= 1.19
    @carpet.api.settings.Rule(categories = {FGA, FEATURE}
    )
    //#else
    //$$ @Rule(
        //$$ desc = "Gives every player all registered recipes on login, with a one-minute per-player cooldown, without discarding saved recipe unlock data",
        //$$ category = {FGA, FEATURE}
    //$$ )
    //#endif
    public static boolean recipeBookAlwaysUnlocked = false;

    //#if MC >= 1.21 && MC <= 26.3
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        options = {"false", "true"}
    )
    public static boolean enchantedGoldenCarrot = false;

    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        options = {"false", "true"}
    )
    public static boolean craftableEndPortalFrame = false;

    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
            options = {"false", "true"}
    )
    public static boolean craftableBarrier = false;
    //#endif

    // Kept for binary/source compatibility with the disabled progress optimizer; it is not a Carpet rule.
    public static String inventoryAdvancementOptimization = "false";

    //#if MC >= 1.19
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        options = {"true", "false", "nofake"},
        strict = false
    )
    //#else
    //$$ @Rule(
        //$$ desc = "Shows player health at the right side of the player list: true, false, or nofake",
        //$$ category = {FGA, FEATURE},
        //$$ options = {"true", "false", "nofake"},
        //$$ strict = false
    //$$ )
    //#endif
    public static String playerHealthDisplay = "false";

    //#if MC >= 1.19
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        conditions = FGASettings.Minecraft1_20_1Or1_21_1Condition.class
    )
    //#else
    //$$ @Rule(
        //$$ desc = "Removes item frames from server tick scheduling and validates them when support blocks change",
        //$$ category = {FGA, FEATURE},
        //$$ condition = FGASettings.Minecraft1_20_1Or1_21_1Condition.class
    //$$ )
    //#endif
    public static boolean itemFrameBlockification = false;

    //#if MC >= 1.19
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        conditions = FGASettings.Minecraft1_20_1Or1_21_1Condition.class
    )
    //#else
    //$$ @Rule(
        //$$ desc = "Lets players riding normal minecarts use firework rockets for configurable speed boosts",
        //$$ category = {FGA, FEATURE},
        //$$ condition = FGASettings.Minecraft1_20_1Or1_21_1Condition.class
    //$$ )
    //#endif
    public static boolean fireworkMinecartBoost = false;

    //#if MC >= 1.19
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        conditions = FGASettings.Minecraft1_20_1Or1_21_1Condition.class
    )
    //#else
    //$$ @Rule(
        //$$ desc = "Lets normal minecarts form persistent chain-linked trains",
        //$$ category = {FGA, FEATURE},
        //$$ condition = FGASettings.Minecraft1_20_1Or1_21_1Condition.class
    //$$ )
    //#endif
    public static boolean chainMinecartBinding = false;

    //#if MC >= 1.19
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        options = {"false", "true", "ops", "0", "1", "2", "3", "4"},
        strict = false,
        conditions = FGASettings.Minecraft1_20_1Or1_21_1Condition.class
    )
    //#else
    //$$ @Rule(
        //$$ desc = "Controls access to minecart feature configuration commands",
        //$$ category = {FGA, FEATURE},
        //$$ options = {"false", "true", "ops", "0", "1", "2", "3", "4"},
        //$$ strict = false,
        //$$ condition = FGASettings.Minecraft1_20_1Or1_21_1Condition.class
    //$$ )
    //#endif
    public static String minecartFeatureCommandPermission = "false";

    //#if MC >= 1.19
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        options = {"false", "minecart", "boat", "all", "custom"},
        strict = false,
        conditions = FGASettings.Minecraft1_16OrNewerCondition.class
    )
    //#else
    //$$ @Rule(
        //$$ desc = "Stops horizontal vehicle movement when the controlling player dismounts",
        //$$ category = {FGA, FEATURE},
        //$$ options = {"false", "minecart", "boat", "all", "custom"},
        //$$ strict = false,
        //$$ condition = FGASettings.Minecraft1_16OrNewerCondition.class
    //$$ )
    //#endif
    public static String vehicleStopOnDismount = "false";

    //#if MC >= 1.19
    @carpet.api.settings.Rule(categories = {FGA, FEATURE}
    )
    //#else
    //$$ @Rule(
        //$$ desc = "Keeps biome and structure starts, references and bounding boxes in newly generated chunks while placing no blocks, including blocks that form structures",
        //$$ category = {FGA, FEATURE}
    //$$ )
    //#endif
    public static boolean voidWorldGeneration = false;

    //#if MC == 1.20.1 || MC >= 1.21 && MC <= 26.3
    //#if MC >= 1.19
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        options = {"false", "true", "ops", "0", "1", "2", "3", "4"},
        strict = false,
        conditions = FGASettings.Minecraft1_20_1OrNewerCondition.class
    )
    //#else
    //$$ @Rule(
        //$$ desc = "Controls access to terrain regeneration and clearing commands",
        //$$ category = {FGA, FEATURE},
        //$$ options = {"false", "true", "ops", "0", "1", "2", "3", "4"},
        //$$ strict = false,
        //$$ condition = FGASettings.Minecraft1_20_1OrNewerCondition.class
    //$$ )
    //#endif
    public static String terrainRegenerationCommandPermission = "ops";

    //#endif

    //#if MC >= 1.21
    //#if MC >= 1.19
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        options = {"false", "only64", "any"},
        strict = false,
        validators = FGASettings.FullShulkerBoxCraftingValidator.class
    )
    //#else
    //$$ @Rule(
        //$$ desc = "Crafts full single-item shulker boxes through matching ordinary crafting and stonecutter recipes",
        //$$ category = {FGA, FEATURE},
        //$$ options = {"false", "only64", "any"},
        //$$ strict = false,
        //$$ validate = FGASettings.FullShulkerBoxCraftingValidator.class
    //$$ )
    //#endif
    public static String fullShulkerBoxCrafting = "false";

    public static class FullShulkerBoxCraftingValidator extends Validator<String> {
        @Override
        public String validate(CommandSourceStack source,
                               //#if MC >= 1.19
                               CarpetRule<String> currentRule,
                               //#else
                               //$$ ParsedRule<String> currentRule,
                               //#endif
                               String newValue, String userInput) {
            if ("only64".equals(newValue) || "any".equals(newValue)) {
                return newValue;
            }
            // Legacy boolean saves normalize true to the adaptive superset mode.
            if ("true".equals(newValue)) {
                return "any";
            }
            if ("false".equals(newValue)) {
                return newValue;
            }
            Messenger.m(source, "r fullShulkerBoxCrafting must be false, only64, or any");
            return null;
        }
    }
    //#else
    //$$ @Rule(
    //$$     desc = "Crafts full single-item shulker boxes through matching ordinary crafting recipes",
    //$$     category = {FGA, FEATURE}
    //$$ )
    //$$ public static boolean fullShulkerBoxCrafting = false;
    //#endif

    //#if MC >= 1.20.1 && MC <= 26.3
    //#if MC >= 1.19
    @carpet.api.settings.Rule(categories = {FGA, FAKE_PLAYER_ITEM_SORT},
            options = {"false", "true"}, strict = false, conditions = Minecraft1_20_1OrNewerCondition.class)
    //#else
    //$$ @Rule(desc = "Enables fake-player inventory sorting; mode and sorter options are managed by /fakePlayerItemSort", category = {FGA, FAKE_PLAYER_ITEM_SORT},
            //$$ options = {"false", "true"}, strict = false, condition = Minecraft1_20_1OrNewerCondition.class)
    //#endif
    public static boolean fakePlayerItemSort = false;

    public static boolean isFakePlayerItemSortEnabled() {
        return fakePlayerItemSort;
    }
    //#endif
    //#endif

    //#if MC >= 1.21 && MC <= 26.3
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        options = {"false", "true", "onlyself", "ops", "0", "1", "2", "3", "4"},
        strict = false,
        validators = FGASettings.FoodCommandPermissionValidator.class
    )
    public static String foodCommandPermission = "ops";

    public static class FoodCommandPermissionValidator extends Validator<String> {
        @Override
        public String validate(CommandSourceStack source, CarpetRule<String> currentRule,
                               String newValue, String userInput) {
            String value = newValue == null ? "" : newValue.trim().toLowerCase(java.util.Locale.ROOT);
            if (Set.of("false", "true", "onlyself", "ops", "0", "1", "2", "3", "4").contains(value)) {
                return value;
            }
            Messenger.m(source, "r foodCommandPermission must be false, true, onlyself, ops, or 0-4");
            return null;
        }
    }
    //#endif

    //#if MC >= 1.21 && MC <= 26.3
    //#if MC >= 1.19
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        options = {"false", "true", "full"},
        strict = false,
        validators = FGASettings.SpectatorFreeTeleportValidator.class,
        conditions = FGASettings.Minecraft1_20_1OrNewerCondition.class
    )
    //#else
    //$$ @Rule(
        //$$ desc = "Controls free /tp and /teleport access for spectators or all players",
        //$$ category = {FGA, FEATURE},
        //$$ options = {"false", "true", "full"},
        //$$ strict = false,
        //$$ validate = FGASettings.SpectatorFreeTeleportValidator.class,
        //$$ condition = FGASettings.Minecraft1_20_1OrNewerCondition.class
    //$$ )
    //#endif
    public static String spectatorFreeTeleport = "false";

    public static class SpectatorFreeTeleportValidator extends Validator<String> {
        @Override
        public String validate(CommandSourceStack source, CarpetRule<String> currentRule,
                               String newValue, String userInput) {
            String value = newValue == null ? "" : newValue.trim().toLowerCase(java.util.Locale.ROOT);
            if (Set.of("false", "true", "full").contains(value)) return value;
            Messenger.m(source, "r spectatorFreeTeleport must be false, true, or full");
            return null;
        }
    }

    //#if MC >= 1.19
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        options = {"false", "true", "control"},
        strict = false,
        validators = FGASettings.PlayerTpEndControlValidator.class,
        conditions = FGASettings.Minecraft1_20_1OrNewerCondition.class
    )
    //#else
    //$$ @Rule(
        //$$ desc = "Controls whether players may use End portals and End gateways: false, true, or control",
        //$$ category = {FGA, FEATURE},
        //$$ options = {"false", "true", "control"},
        //$$ strict = false,
        //$$ validate = FGASettings.PlayerTpEndControlValidator.class,
        //$$ condition = FGASettings.Minecraft1_20_1OrNewerCondition.class
    //$$ )
    //#endif
    public static String PlayerTpEndControl = "false";

    public static class PlayerTpEndControlValidator extends Validator<String> {
        @Override
        public String validate(CommandSourceStack source, CarpetRule<String> currentRule,
                               String newValue, String userInput) {
            String value = newValue == null ? "" : newValue.trim().toLowerCase(java.util.Locale.ROOT);
            if (Set.of("false", "true", "control").contains(value)) return value;
            Messenger.m(source, "r PlayerTpEndControl must be false, true, or control");
            return null;
        }
    }

    //#if MC >= 1.21 && MC <= 26.3
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        options = {"false", "true", "ops", "0", "1", "2", "3", "4"},
        strict = false,
        validators = FGASettings.MapLoadCommandPermissionValidator.class
    )
    public static String mapLoadCommandPermission = "ops";

    public static class MapLoadCommandPermissionValidator extends Validator<String> {
        @Override
        public String validate(CommandSourceStack source, CarpetRule<String> currentRule,
                               String newValue, String userInput) {
            String value = newValue == null ? "" : newValue.trim().toLowerCase(java.util.Locale.ROOT);
            if (Set.of("false", "true", "ops", "0", "1", "2", "3", "4").contains(value)) return value;
            Messenger.m(source, "r mapLoadCommandPermission must be false, true, ops, or 0-4");
            return null;
        }
    }
    //#endif
    //#endif

    //#if MC >= 1.21 && MC <= 26.3
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        options = {"false", "true"}
    )
    public static boolean namedEnderPearlTeleport = false;
    //#endif

    //#if MC >= 1.21 && MC <= 26.3
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        options = {"false", "true", "onlynew"},
        strict = false,
        validators = FGASettings.NetherPortalNoLightValidator.class
    )
    public static String netherPortalNoLight = "false";

    public static class NetherPortalNoLightValidator extends Validator<String> {
        @Override
        public String validate(CommandSourceStack source, CarpetRule<String> currentRule,
                               String newValue, String userInput) {
            String value = newValue == null ? "" : newValue.trim().toLowerCase(java.util.Locale.ROOT);
            if (Set.of("false", "true", "onlynew").contains(value)) return value;
            Messenger.m(source, "r netherPortalNoLight must be false, true, or onlynew");
            return null;
        }
    }
    //#endif

    //#if MC >= 1.21
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        options = {"false", "true", "all"},
        strict = false,
        validators = FGASettings.GrassBonemealAnyFlowerValidator.class
    )
    public static String grassBonemealAnyFlower = "false";

    public static class GrassBonemealAnyFlowerValidator extends Validator<String> {
        @Override
        public String validate(CommandSourceStack source, CarpetRule<String> currentRule,
                               String newValue, String userInput) {
            String value = newValue == null ? "" : newValue.trim().toLowerCase(java.util.Locale.ROOT);
            if (Set.of("false", "true", "all").contains(value)) return value;
            Messenger.m(source, "r grassBonemealAnyFlower must be false, true, or all");
            return null;
        }
    }
    //#endif

    //#if MC >= 1.21 && MC <= 26.3
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        options = {"false", "true"})
    public static boolean boneMealMaxEfficiency = false;
    //#endif



    //#if MC >= 1.19
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        conditions = FGASettings.Minecraft26_2OrNewerCondition.class
    )
    //#else
    //$$ @Rule(
        //$$ desc = "Restores the bee collision box used before Minecraft 26.2",
        //$$ category = {FGA, FEATURE},
        //$$ condition = FGASettings.Minecraft26_2OrNewerCondition.class
    //$$ )
    //#endif
    public static boolean restorePre26BeeCollisionBox = false;

    //#if MC == 1.20.1 || MC >= 1.21.1
    //#if MC >= 1.19
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        options = {"[overworld,the_nether,the_end]"},
        strict = false,
        validators = FGASettings.ClientDimensionIdsValidator.class
    )
    //#else
    //$$ @Rule(
        //$$ desc = "Maps the client-visible ids for the Overworld, Nether, and End without changing server dimensions",
        //$$ category = {FGA, FEATURE},
        //$$ options = {"[overworld,the_nether,the_end]"},
        //$$ strict = false,
        //$$ validate = FGASettings.ClientDimensionIdsValidator.class
    //$$ )
    //#endif
    public static String clientDimensionIds = ClientDimensionIdMapping.DEFAULT_VALUE;

    public static class ClientDimensionIdsValidator extends Validator<String> {
        @Override
        public String validate(CommandSourceStack source,
                //#if MC >= 1.19
                CarpetRule<String> currentRule,
                //#else
                //$$ ParsedRule<String> currentRule,
                //#endif
                               String newValue, String userInput) {
            try {
                ClientDimensionIdMapping.validateAndApply(newValue, source);
                return newValue;
            } catch (RuntimeException exception) {
                Messenger.m(source, "r " + exception.getMessage());
                return null;
            }
        }
    }
    //#endif

    //#if MC >= 1.19
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        conditions = FGASettings.Minecraft1_21_8OrNewerCondition.class
    )
    //#else
    //$$ @Rule(
        //$$ desc = "Removes the confirmation warning for server-sent run-command actions",
        //$$ category = {FGA, FEATURE},
        //$$ condition = FGASettings.Minecraft1_21_8OrNewerCondition.class
    //$$ )
    //#endif
    public static boolean removeDialogWarning = false;

    public static class Minecraft1_21_8OrNewerCondition implements
            //#if MC >= 1.19
            carpet.api.settings.Rule.Condition {
            //#else
            //$$ carpet.settings.Condition {
            //#endif
        @Override
        public boolean
                //#if MC >= 1.19
                shouldRegister() {
                //#else
                //$$ isTrue() {
                //#endif
            //#if MC >= 1.21.8
            //$$ return true;
            //#else
            return false;
            //#endif
        }
    }

    public static class Minecraft26_2OrNewerCondition implements
            //#if MC >= 1.19
            carpet.api.settings.Rule.Condition {
            //#else
            //$$ carpet.settings.Condition {
            //#endif
        @Override
        public boolean
                //#if MC >= 1.19
                shouldRegister() {
                //#else
                //$$ isTrue() {
                //#endif
            //#if MC >= 26.2
            //$$ return true;
            //#else
            return false;
            //#endif
        }
    }

    //#if MC >= 1.19
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        options = {"false", "true", "only"}
    )
    //#else
    //$$ @Rule(
        //$$ desc = "Allows shift-right-click feeding to give adult villagers breeding willingness and speed up baby growth",
        //$$ category = {FGA, FEATURE},
        //$$ options = {"false", "true", "only"}
    //$$ )
    //#endif
    public static String villagerBreedingAnimalization = "false";

    //#if MC >= 1.20.1
    //#if MC >= 1.19
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        options = {"false", "true", "ops", "1", "2", "3", "4"},
        validators = FGASettings.VillagerPerformanceOptimizationValidator.class,
        conditions = FGASettings.Minecraft1_20_1OrNewerCondition.class
    )
    //#else
    //$$ @Rule(
        //$$ desc = "Enables villager performance optimization and controls access to /villagerPerformance",
        //$$ category = {FGA, FEATURE},
        //$$ options = {"false", "true", "ops", "1", "2", "3", "4"},
        //$$ validate = FGASettings.VillagerPerformanceOptimizationValidator.class,
        //$$ condition = FGASettings.Minecraft1_20_1OrNewerCondition.class
    //$$ )
    //#endif
    public static String villagerPerformanceOptimization = "false";

    public static class VillagerPerformanceOptimizationValidator extends Validator<String> {
        @Override public String validate(CommandSourceStack source,
                //#if MC >= 1.19
                CarpetRule<String> currentRule,
                //#else
                //$$ ParsedRule<String> currentRule,
                //#endif
                               String newValue, String userInput) {
            if (!Set.of("false", "true", "ops", "1", "2", "3", "4").contains(newValue)) {
                Messenger.m(source, "r villagerPerformanceOptimization must be false, true, ops, or 1-4");
                return null;
            }
            VillagerTradeOnlyManager.clear();
            return newValue;
        }
    }
    //#endif

    //#if MC >= 1.19
    @carpet.api.settings.Rule(categories = {FGA, FEATURE}
    )
    //#else
    //$$ @Rule(
        //$$ desc = "Allows opening hostile mob equipment with an empty-handed shift-right-click",
        //$$ category = {FGA, FEATURE}
    //$$ )
    //#endif
    public static boolean hostileMobInventoryAccess = false;

    //#if MC >= 1.20.1
    //#if MC >= 1.19
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        options = {"false", "true", "ops", "0", "1", "2", "3", "4"},
        validators = FGASettings.DroppedItemStackLimitValidator.class,
        conditions = FGASettings.Minecraft1_20_1OrNewerCondition.class
    )
    //#else
    //$$ @Rule(
        //$$ desc = "Enables configurable ground item entity stack limits and controls access to /droppedItemStackLimit",
        //$$ category = {FGA, FEATURE},
        //$$ options = {"false", "true", "ops", "0", "1", "2", "3", "4"},
        //$$ validate = FGASettings.DroppedItemStackLimitValidator.class,
        //$$ condition = FGASettings.Minecraft1_20_1OrNewerCondition.class
    //$$ )
    //#endif
    public static String droppedItemStackLimit = "false";

    public static boolean isDroppedItemStackLimitEnabled() {
        return !"false".equals(droppedItemStackLimit);
    }


    public static class DroppedItemStackLimitValidator extends Validator<String> {
        @Override public String validate(CommandSourceStack source,
                CarpetRule<String> currentRule, String newValue, String userInput) {
            if (!Set.of("false", "true", "ops", "0", "1", "2", "3", "4").contains(newValue)) {
                Messenger.m(source, "r droppedItemStackLimit must be false, true, ops, or 0-4");
                return null;
            }
            return newValue;
        }
    }
    //#else
    //$$ @Rule(
    //$$     desc = "Enables configurable ground item entity stack limits",
    //$$     category = {FGA, FEATURE},
    //$$     condition = FGASettings.Minecraft1_21_1Condition.class
    //$$ )
    //$$ public static boolean droppedItemStackLimit = false;

    //$$ public static boolean isDroppedItemStackLimitEnabled() {
    //$$     return droppedItemStackLimit;
    //$$ }
    //#endif

    //#if MC >= 1.19
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        conditions = FGASettings.Minecraft1_21_8Condition.class
    )
    //#else
    //$$ @Rule(
        //$$ desc = "Removes the volume limit from /fill and /fillbiome while retaining vanilla safety checks",
        //$$ category = {FGA, FEATURE},
        //$$ condition = FGASettings.Minecraft1_21_8Condition.class
    //$$ )
    //#endif
    public static boolean unlimitedFillCommands = false;

    //#if MC >= 1.19
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        options = {"-1", "0", "0.5", "1", "2", "4", "8", "16"},
        strict = false,
        validators = FGASettings.DroppedItemMergeDistanceValidator.class,
        conditions = FGASettings.Minecraft1_21_1Condition.class
    )
    //#else
    //$$ @Rule(
        //$$ desc = "Changes the horizontal search distance for merging ground item entities; -1 keeps vanilla 0.5 blocks",
        //$$ category = {FGA, FEATURE},
        //$$ options = {"-1", "0", "0.5", "1", "2", "4", "8", "16"},
        //$$ strict = false,
        //$$ validate = FGASettings.DroppedItemMergeDistanceValidator.class,
        //$$ condition = FGASettings.Minecraft1_21_1Condition.class
    //$$ )
    //#endif
    public static double droppedItemMergeDistance = -1.0D;

    private static volatile Set<ResourceLocation> preStackMobTypes = Set.of();

    //#if MC >= 1.20.1 && MC <= 26.3
    //#if MC >= 1.19
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        options = {"false", "true"},
        strict = false,
        conditions = FGASettings.Minecraft1_20_1OrNewerCondition.class
    )
    //#else
    //$$ @Rule(
        //$$ desc = "Enables unified entity-death and block-drop pre-stacking configured by /dropPreStack",
        //$$ category = {FGA, FEATURE},
        //$$ options = {"false", "true"},
        //$$ strict = false,
        //$$ condition = FGASettings.Minecraft1_20_1OrNewerCondition.class
    //$$ )
    //#endif
    public static boolean preStackDroppedItems = false;
    //#endif

    //#if MC >= 1.19
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        options = {"false", "[zombified_piglin]"},
        strict = false,
        validators = FGASettings.PreStackMobDeathDropsValidator.class,
        conditions = FGASettings.HiddenLegacyPreStackCondition.class
    )
    //#else
    //$$ @Rule(
        //$$ desc = "Pre-stacks compatible death drops from selected mob entity types",
        //$$ category = {FGA, FEATURE},
        //$$ options = {"false", "[zombified_piglin]"},
        //$$ strict = false,
        //$$ validate = FGASettings.PreStackMobDeathDropsValidator.class,
        //$$ condition = FGASettings.HiddenLegacyPreStackCondition.class
    //$$ )
    //#endif
    public static String preStackMobDeathDrops = "false";

    //#if MC >= 1.19
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        options = {"0", "1", "3", "8", "16"},
        strict = false,
        validators = FGASettings.PreStackMobDeathDropsRangeValidator.class,
        conditions = FGASettings.HiddenLegacyPreStackCondition.class
    )
    //#else
    //$$ @Rule(
        //$$ desc = "Sets the legacy three-dimensional range for same-tick selected mob death drop pre-stacking",
        //$$ category = {FGA, FEATURE},
        //$$ options = {"0", "1", "3", "8", "16"},
        //$$ strict = false,
        //$$ validate = FGASettings.PreStackMobDeathDropsRangeValidator.class,
        //$$ condition = FGASettings.HiddenLegacyPreStackCondition.class
    //$$ )
    //#endif
    public static double preStackMobDeathDropsRange = 1.5D;

    /** Retains the old fields for source/config compatibility without registering old Carpet rules. */
    public static class HiddenLegacyPreStackCondition implements
            //#if MC >= 1.19
            carpet.api.settings.Rule.Condition {
            //#else
            //$$ carpet.settings.Condition {
            //#endif
        @Override
        public boolean
                //#if MC >= 1.19
                shouldRegister() {
                //#else
                //$$ isTrue() {
                //#endif
            return false;
        }
    }

    public static ResourceLocation preStackEntityId(Entity entity) {
        return
                //#if MC >= 1.19.3
                BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
                //#else
                //$$ Registry.ENTITY_TYPE.getKey(entity.getType());
                //#endif
    }

    public static Double preStackEntityRange(Entity entity) {
        ResourceLocation id = preStackEntityId(entity);
        //#if MC >= 1.20.1 && MC <= 26.3
        if (preStackDroppedItems) {
            Double containerConfigured = DropPreStackConfig.containerEntityRange(id);
            if (containerConfigured != null) return containerConfigured;
            Double configured = DropPreStackConfig.entityRange(id);
            if (configured != null) return configured;
        }
        //#endif
        return entity instanceof Mob && preStackMobTypes.contains(id) ? preStackMobDeathDropsRange : null;
    }

    public static boolean hasLegacyPreStackConfiguration() {
        return !preStackMobTypes.isEmpty() || !"false".equalsIgnoreCase(preStackMobDeathDrops);
    }

    public static boolean shouldPreStackDeathDrops(Entity entity) {
        return preStackEntityRange(entity) != null;
    }

    private static Set<ResourceLocation> parsePreStackMobTypes(String value, CommandSourceStack source) {
        if (value.equalsIgnoreCase("false")) {
            return Set.of();
        }
        if (value.length() < 3 || value.charAt(0) != '[' || value.charAt(value.length() - 1) != ']') {
            throw new IllegalArgumentException("format must be false or [entity_id,entity_id]");
        }

        Set<ResourceLocation> result = new HashSet<>();
        for (String rawEntry : value.substring(1, value.length() - 1).split(",", -1)) {
            String entry = rawEntry.trim();
            if (entry.isEmpty()) {
                throw new IllegalArgumentException("entity list cannot contain an empty entry");
            }
            ResourceLocation id = ResourceLocation.tryParse(entry);
            if (id == null || !
                    //#if MC >= 1.19.3
                    BuiltInRegistries.ENTITY_TYPE.containsKey(id)
                    //#else
                    //$$ Registry.ENTITY_TYPE.containsKey(id)
                    //#endif
            ) {
                throw new IllegalArgumentException("unknown entity id: " + entry);
            }
            EntityType<?> type =
                    //#if MC >= 1.21.2
                    //$$ BuiltInRegistries.ENTITY_TYPE.getValue(id);
                    //#else
                    //#if MC >= 1.19.3
                    BuiltInRegistries.ENTITY_TYPE.get(id);
                    //#else
                    //$$ Registry.ENTITY_TYPE.get(id);
                    //#endif
                    //#endif
            if (source != null) {
                Entity entity =
                    //#if MC >= 26.2
                    //$$ type.create(source.getLevel(), new EntitySpawnRequest(EntitySpawnReason.COMMAND, true));
                    //#elseif MC >= 1.21.2
                    //$$ type.create(source.getLevel(), EntitySpawnReason.COMMAND);
                    //#else
                    type.create(source.getLevel());
                    //#endif
                if (!(entity instanceof Mob)) {
                    throw new IllegalArgumentException("entity is not a mob: " + id);
                }
                FGACompat.discard(entity);
            }
            result.add(id);
        }
        return Set.copyOf(result);
    }

    public static class PreStackMobDeathDropsValidator extends Validator<String> {
        @Override
        public String validate(CommandSourceStack source,
                               //#if MC >= 1.19
                               CarpetRule<String> currentRule,
                               //#else
                               //$$ ParsedRule<String> currentRule,
                               //#endif
                               String newValue, String userInput) {
            try {
                Set<ResourceLocation> parsed = parsePreStackMobTypes(newValue, source);
                preStackMobTypes = parsed;
                //#if MC <= 26.3
                DeathDropPreStackManager.clear();
                //#endif
                if (source != null && !parsed.isEmpty()) {
                    Messenger.m(source, "y Legacy preStackMobDeathDrops is configured; migrate to /dropPreStack entity ... / 旧版生物掉落规则已配置，请迁移到 /dropPreStack entity ...");
                }
                return newValue;
            } catch (RuntimeException exception) {
                Messenger.m(source, "r " + exception.getMessage());
                return null;
            }
        }
    }

    public static class PreStackMobDeathDropsRangeValidator extends Validator<Double> {
        @Override
        public Double validate(CommandSourceStack source,
                               //#if MC >= 1.19
                               CarpetRule<Double> currentRule,
                               //#else
                               //$$ ParsedRule<Double> currentRule,
                               //#endif
                               Double newValue, String userInput) {
            if (newValue != null && Double.isFinite(newValue) && newValue >= 0.0D && newValue <= 16.0D) {
                //#if MC <= 26.3
                DeathDropPreStackManager.clear();
                //#endif
                if (source != null) {
                    Messenger.m(source, "y Legacy preStackMobDeathDropsRange is deprecated; migrate to per-entity ranges / 旧版生物掉落范围已弃用，请迁移到逐实体范围配置。");
                }
                return newValue;
            }
            Messenger.m(source, "r preStackMobDeathDropsRange must be between 0 and 16");
            return null;
        }
    }

    public static int effectiveDroppedItemStackLimit(ItemStack stack) {
        //#if MC <= 26.3
        //$$ return DroppedItemStackLimitConfig.effectiveLimit(stack);
        //#elseif MC >= 1.21.4
        //$$ return stack.getMaxStackSize();
        //#else
        return DroppedItemStackLimitConfig.effectiveLimit(stack);
        //#endif
    }

    public static int effectiveInventoryStackLimit(ItemStack stack) {
        //#if MC >= 26.4
        //$$ return stack.getMaxStackSize();
        //#else
        return DroppedItemStackLimitConfig.effectiveInventoryLimit(stack);
        //#endif
    }

    public static int effectiveContainerStackLimit(ItemStack stack) {
        //#if MC >= 26.4
        //$$ return stack.getMaxStackSize();
        //#else
        return DroppedItemStackLimitConfig.effectiveContainerLimit(stack);
        //#endif
    }

    public static double effectiveDroppedItemMergeDistance() {
        return droppedItemMergeDistance == -1.0D ? 0.5D : droppedItemMergeDistance;
    }

    public static class Minecraft1_21_1Condition implements
            //#if MC >= 1.19
            carpet.api.settings.Rule.Condition {
            //#else
            //$$ carpet.settings.Condition {
            //#endif
        @Override
        public boolean
                //#if MC >= 1.19
                shouldRegister() {
                //#else
                //$$ isTrue() {
                //#endif
            //#if MC <= 26.3
            //$$ return true;
            //#elseif MC >= 1.21.4
            //$$ return false;
            //#else
            return true;
            //#endif
        }
    }

    public static class Minecraft1_20_1OrNewerCondition implements
            //#if MC >= 1.19
            carpet.api.settings.Rule.Condition {
            //#else
            //$$ carpet.settings.Condition {
            //#endif
        @Override
        public boolean
                //#if MC >= 1.19
                shouldRegister() {
                //#else
                //$$ isTrue() {
                //#endif
            //#if MC >= 1.20.1
            return true;
            //#else
            //$$ return false;
            //#endif
        }
    }

    public static class Minecraft1_20_5OrNewerCondition implements
            //#if MC >= 1.19
            carpet.api.settings.Rule.Condition {
            //#else
            //$$ carpet.settings.Condition {
            //#endif
        @Override
        public boolean
                //#if MC >= 1.19
                shouldRegister() {
                //#else
                //$$ isTrue() {
                //#endif
            //#if MC >= 1.20.5
            return true;
            //#else
            //$$ return false;
            //#endif
        }
    }

    public static class Minecraft1_21_8Condition implements
            //#if MC >= 1.19
            carpet.api.settings.Rule.Condition {
            //#else
            //$$ carpet.settings.Condition {
            //#endif
        @Override
        public boolean
                //#if MC >= 1.19
                shouldRegister() {
                //#else
                //$$ isTrue() {
                //#endif
            //#if MC <= 26.3
            //$$ return true;
            //#elseif MC >= 1.21.4
            //$$ return false;
            //#else
            return true;
            //#endif
        }
    }

    public static class DroppedItemMergeDistanceValidator extends Validator<Double> {
        @Override
        public Double validate(CommandSourceStack source,
                               //#if MC >= 1.19
                               CarpetRule<Double> currentRule,
                               //#else
                               //$$ ParsedRule<Double> currentRule,
                               //#endif
                               Double newValue, String userInput) {
            if (newValue != null && Double.isFinite(newValue)
                    && (newValue == -1.0D || (newValue >= 0.0D && newValue <= 16.0D))) {
                return newValue;
            }
            Messenger.m(source, "r droppedItemMergeDistance must be -1 or between 0 and 16");
            return null;
        }
    }

    public static class PlayerPossessionDistanceValidator extends Validator<Double> {
        @Override
        public Double validate(CommandSourceStack source,
                               //#if MC >= 1.19
                               CarpetRule<Double> currentRule,
                               //#else
                               //$$ ParsedRule<Double> currentRule,
                               //#endif
                               Double newValue, String userInput) {
            if (newValue != null && Double.isFinite(newValue)
                    && (newValue == -1.0D || (newValue >= 0.0D && newValue <= 1024.0D))) {
                return newValue;
            }
            Messenger.m(source, "r playerPossessionDistance must be -1 or between 0 and 1024");
            return null;
        }
    }

    //#if MC >= 1.19
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        options = {"false", "goldEquipment", "rottenFlesh", "all"}
    )
    //#else
    //$$ @Rule(
        //$$ desc = "自定义去除僵尸猪灵的指定掉落物",
        //$$ category = {FGA, FEATURE},
        //$$ options = {"false", "goldEquipment", "rottenFlesh", "all"}
    //$$ )
    //#endif
    public static String zombifiedPiglinDropReduction = "false";

    private static final Set<ResourceLocation> VANILLA_PIGLIN_BARTER_ITEMS = Set.of(
            FGACompat.vanillaId("enchanted_book"),
            FGACompat.vanillaId("iron_boots"),
            FGACompat.vanillaId("potion"),
            FGACompat.vanillaId("splash_potion"),
            FGACompat.vanillaId("iron_nugget"),
            FGACompat.vanillaId("ender_pearl"),
            FGACompat.vanillaId("string"),
            FGACompat.vanillaId("quartz"),
            FGACompat.vanillaId("obsidian"),
            FGACompat.vanillaId("crying_obsidian"),
            FGACompat.vanillaId("fire_charge"),
            FGACompat.vanillaId("leather"),
            FGACompat.vanillaId("soul_sand"),
            FGACompat.vanillaId("nether_brick"),
            FGACompat.vanillaId("spectral_arrow"),
            FGACompat.vanillaId("gravel"),
            FGACompat.vanillaId("blackstone")
    );

    public static boolean blocksZombifiedPiglinGoldEquipment() {
        return zombifiedPiglinDropReduction.equals("goldEquipment")
                || zombifiedPiglinDropReduction.equals("all");
    }

    public static boolean blocksZombifiedPiglinRottenFlesh() {
        return zombifiedPiglinDropReduction.equals("rottenFlesh")
                || zombifiedPiglinDropReduction.equals("all");
    }

    //#if MC >= 1.21 && MC <= 26.3
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        options = {"false", "true", "ops", "0", "1", "2", "3", "4"},
        strict = false,
        validators = FGASettings.EntityDropRemovalValidator.class
    )
    public static String entityDropRemoval = "false";

    public static class EntityDropRemovalValidator extends Validator<String> {
        @Override
        public String validate(CommandSourceStack source, CarpetRule<String> currentRule,
                               String newValue, String userInput) {
            String value = newValue == null ? "" : newValue.trim().toLowerCase(java.util.Locale.ROOT);
            if (Set.of("false", "true", "ops", "0", "1", "2", "3", "4").contains(value)) return value;
            Messenger.m(source, "r entityDropRemoval must be false, true, ops, or 0-4");
            return null;
        }
    }
    //#endif

    //#if MC >= 1.21 && MC <= 26.3
    @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        options = {"false", "true"},
        strict = false,
        validators = FGASettings.PiglinBarterExclusionsValidator.class
    )
    //#else
    //#if MC >= 1.19
    //$$ @carpet.api.settings.Rule(categories = {FGA, FEATURE},
        //$$ options = {"false", "[ironBoots]", "[potions]", "[ironBoots,potions]"},
        //$$ strict = false,
        //$$ validators = FGASettings.PiglinBarterExclusionsValidator.class
    //$$ )
    //#else
    //$$ @Rule(
        //$$ desc = "自定义去除猪灵交易返回的指定物品",
        //$$ category = {FGA, FEATURE},
        //$$ options = {"false", "[ironBoots]", "[potions]", "[ironBoots,potions]"},
        //$$ strict = false,
    //$$ validate = FGASettings.PiglinBarterExclusionsValidator.class
    //$$ )
    //#endif
    //#endif
    public static String piglinBarterItemExclusions = "false";

    public static Set<ResourceLocation> getPiglinBarterItemExclusions() {
        try {
            return parsePiglinBarterItemExclusions(piglinBarterItemExclusions);
        } catch (IllegalArgumentException ignored) {
            return Set.of();
        }
    }

    static Set<ResourceLocation> parsePiglinBarterItemExclusions(String value) {
        if (value.equalsIgnoreCase("false")) {
            return Set.of();
        }
        if (value.equalsIgnoreCase("true")) {
            return Set.of();
        }
        if (value.length() < 3 || value.charAt(0) != '[' || value.charAt(value.length() - 1) != ']') {
            throw new IllegalArgumentException("格式必须为 false 或 [物品ID,物品ID]");
        }

        Set<ResourceLocation> exclusions = new HashSet<>();
        String[] entries = value.substring(1, value.length() - 1).split(",", -1);
        for (String rawEntry : entries) {
            String entry = rawEntry.trim();
            if (entry.isEmpty()) {
                throw new IllegalArgumentException("物品列表中不能包含空项");
            }
            if (entry.equalsIgnoreCase("ironBoots")) {
                exclusions.add(FGACompat.vanillaId("iron_boots"));
                continue;
            }
            if (entry.equalsIgnoreCase("potions")) {
                exclusions.add(FGACompat.vanillaId("potion"));
                exclusions.add(FGACompat.vanillaId("splash_potion"));
                exclusions.add(FGACompat.vanillaId("lingering_potion"));
                continue;
            }

            ResourceLocation id = ResourceLocation.tryParse(entry);
            if (id == null) {
                throw new IllegalArgumentException("无效的物品 ID：" + entry);
            }
            if (!
                    //#if MC >= 1.19.3
                    BuiltInRegistries.ITEM.containsKey(id)
                    //#else
                    //$$ Registry.ITEM.containsKey(id)
                    //#endif
            ) {
                throw new IllegalArgumentException("未注册的物品 ID：" + id);
            }
            exclusions.add(id);
        }
        return Set.copyOf(exclusions);
    }

    public static class PiglinBarterExclusionsValidator extends Validator<String> {
        @Override
        public String validate(CommandSourceStack source,
                               //#if MC >= 1.19
                               CarpetRule<String> currentRule,
                               //#else
                               //$$ ParsedRule<String> currentRule,
                               //#endif
                               String newValue, String userInput) {
            try {
                if ("true".equalsIgnoreCase(newValue) || "false".equalsIgnoreCase(newValue)) {
                    return newValue.toLowerCase(java.util.Locale.ROOT);
                }
                Set<ResourceLocation> exclusions = parsePiglinBarterItemExclusions(newValue);
                if (exclusions.containsAll(VANILLA_PIGLIN_BARTER_ITEMS)) {
                    Messenger.m(source, "r 不能排除全部原版猪灵交易物品");
                    return null;
                }
                return newValue;
            } catch (IllegalArgumentException exception) {
                Messenger.m(source, "r " + exception.getMessage());
                return null;
            }
        }
    }

    /**
     * 验证假人名字长度值的合法性。
     * -1 表示不做修改，1-128 为有效长度。
     */
    public static class NameLengthValidator extends Validator<Integer> {
        @Override
        public Integer validate(CommandSourceStack source,
                                //#if MC >= 1.19
                                CarpetRule<Integer> currentRule,
                                //#else
                                //$$ ParsedRule<Integer> currentRule,
                                //#endif
                                Integer newValue, String userInput) {
            if (newValue == -1) {
                return newValue; // -1 表示不修改
            }
            if (newValue < 1) {
                Messenger.m(source, "r 假人名字长度不能小于 1（-1 除外）");
                return null;
            }
            if (newValue > 128) {
                Messenger.m(source, "r 假人名字长度不能超过 128");
                return null;
            }
            return newValue;
        }
    }
}

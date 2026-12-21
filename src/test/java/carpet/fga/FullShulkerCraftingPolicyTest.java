package carpet.fga;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FullShulkerCraftingPolicyTest {
    @Test
    void disabledOrUnknownRuleCannotExposeBoxRecipes() {
        assertFalse(FullShulkerCraftingPolicy.ruleEnabled("false"));
        assertFalse(FullShulkerCraftingPolicy.ruleEnabled(null));
        assertFalse(FullShulkerCraftingPolicy.ruleEnabled("unknown"));
    }

    @Test
    void previewAndTakeUseTheSameNormalizedModes() {
        assertTrue(FullShulkerCraftingPolicy.ruleEnabled("only64"));
        assertTrue(FullShulkerCraftingPolicy.only64Mode("only64"));
        assertTrue(FullShulkerCraftingPolicy.ruleEnabled("any"));
        assertFalse(FullShulkerCraftingPolicy.only64Mode("any"));
    }

    @Test
    void heterogeneousPistonRecipeDoesNotMultiplyByItsNineInputSlots() {
        long fullBoxItems = 27L * 64L;
        assertEquals(fullBoxItems,
                FullShulkerCraftingPolicy.totalOutputItems(fullBoxItems, 1));
    }

    @Test
    void recipeOutputCountStillScalesEachCraft() {
        long fullBoxItems = 27L * 64L;
        assertEquals(fullBoxItems * 4L,
                FullShulkerCraftingPolicy.totalOutputItems(fullBoxItems, 4));
    }
}

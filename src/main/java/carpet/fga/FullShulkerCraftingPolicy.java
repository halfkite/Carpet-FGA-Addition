package carpet.fga;

/** Pure rule and quantity calculations shared by full-shulker crafting paths. */
final class FullShulkerCraftingPolicy {
    private FullShulkerCraftingPolicy() {
    }

    // Carpet applies the server's rule to the client. Unknown values must not enable previews.
    static boolean ruleEnabled(String ruleValue) {
        return "any".equals(ruleValue) || only64Mode(ruleValue);
    }

    static boolean only64Mode(String ruleValue) {
        return "only64".equals(ruleValue);
    }

    /**
     * Every occupied crafting-grid slot supplies the same number of items, so that number is the
     * craft count. It must not be multiplied by the number of occupied or repeated ingredient slots.
     */
    static long totalOutputItems(long itemsPerInputSlot, int outputPerCraft) {
        if (itemsPerInputSlot <= 0L || outputPerCraft <= 0) return 0L;
        return Math.multiplyExact(itemsPerInputSlot, (long) outputPerCraft);
    }
}

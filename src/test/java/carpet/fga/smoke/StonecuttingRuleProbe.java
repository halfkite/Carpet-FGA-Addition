//#if MC == 26.3
//$$ package carpet.fga.smoke;
//$$
//$$ import carpet.fga.FGASettings;
//$$ import carpet.patches.EntityPlayerMPFake;
//$$ import io.netty.buffer.Unpooled;
//$$ import net.fabricmc.api.DedicatedServerModInitializer;
//$$ import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
//$$ import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
//$$ import net.minecraft.network.RegistryFriendlyByteBuf;
//$$ import net.minecraft.network.protocol.game.ClientboundUpdateRecipesPacket;
//$$ import net.minecraft.core.registries.BuiltInRegistries;
//$$ import net.minecraft.resources.Identifier;
//$$ import net.minecraft.server.MinecraftServer;
//$$ import net.minecraft.server.level.ServerPlayer;
//$$ import net.minecraft.server.players.NameAndId;
//$$ import net.minecraft.world.inventory.ContainerLevelAccess;
//$$ import net.minecraft.world.inventory.ContainerInput;
//$$ import net.minecraft.world.inventory.StonecutterMenu;
//$$ import net.minecraft.world.item.Item;
//$$ import net.minecraft.world.item.ItemStack;
//$$ import net.minecraft.world.item.Items;
//$$ import net.minecraft.world.level.GameType;
//$$ import net.minecraft.world.level.Level;
//$$ import net.minecraft.world.phys.Vec3;
//$$ import java.util.List;
//$$ import java.util.Map;
//$$ import java.util.concurrent.CompletableFuture;
//$$
//$$ public final class StonecuttingRuleProbe implements DedicatedServerModInitializer {
//$$     private boolean done;
//$$     private int ticks;
//$$     public void onInitializeServer() {
//$$         ServerLifecycleEvents.SERVER_STARTED.register(server -> {
//$$             server.services().nameToIdCache().add(NameAndId.createOffline("FgaRecipeProbe"));
//$$             if (!EntityPlayerMPFake.createFake("FgaRecipeProbe", server, new Vec3(0, 120, 0), 0, 0,
//$$                     Level.OVERWORLD, GameType.SURVIVAL, false)) throw new AssertionError("could not create test player");
//$$         });
//$$         ServerTickEvents.END_SERVER_TICK.register(server -> {
//$$             if (done) return;
//$$             ServerPlayer player = server.getPlayerList().getPlayerByName("FgaRecipeProbe");
//$$             if (player == null && ++ticks < 200) return;
//$$             done = true;
//$$             try {
//$$                 if (player == null) throw new AssertionError("test player did not join");
//$$                 run(server);
//$$                 testMenus(server, player);
//$$                 testNewWoodRecipes(server, player);
//$$                 System.out.println("FGA_ISSUE26_PASS: recipe filtering, packet round trips and live server menus");
//$$             } catch (Throwable error) {
//$$                 System.err.println("FGA_ISSUE26_FAIL: " + error);
//$$                 error.printStackTrace();
//$$             } finally {
//$$                 server.halt(false);
//$$             }
//$$         });
//$$     }
//$$
//$$     private static void testMenus(MinecraftServer server, ServerPlayer player) {
//$$         String[] rules = {"lightSourceStonecuttingRecipes", "woodStonecuttingRecipes"};
//$$         var inputs = new net.minecraft.world.item.Item[]{Items.GLOWSTONE, Items.OAK_LOG};
//$$         var access = ContainerLevelAccess.create(player.level(), player.blockPosition());
//$$         for (int index = 0; index < rules.length; index++) {
//$$             String rule = rules[index];
//$$             var input = inputs[index];
//$$             server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "carpet " + rule + " false");
//$$             var disabled = new StonecutterMenu(10, player.getInventory(), access);
//$$             disabled.getSlot(0).set(new ItemStack(input));
//$$             if (disabled.getVisibleRecipes().size() != 0) throw new AssertionError("disabled server menu still contains " + rule);
//$$             server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "carpet " + rule + " true");
//$$             var enabled = new StonecutterMenu(11, player.getInventory(), access);
//$$             player.containerMenu = enabled;
//$$             enabled.getSlot(0).set(new ItemStack(input));
//$$             if (enabled.getVisibleRecipes().isEmpty()) throw new AssertionError("enabled server menu is empty: " + rule);
//$$             // Pick planks explicitly: barrel/chest recipes can require multiple logs.
//$$             int selection = index == 0 ? 0 : java.util.stream.IntStream.range(0, enabled.getVisibleRecipes().size())
//$$                     .filter(i -> enabled.getVisibleRecipes().entries().get(i).recipe().recipe().orElseThrow()
//$$                             .id().identifier().getPath().contains("_to_oak_planks_"))
//$$                     .findFirst().orElseThrow(() -> new AssertionError("oak plank recipe missing"));
//$$             enabled.clickMenuButton(player, selection);
//$$             if (enabled.getSlot(1).getItem().isEmpty()) throw new AssertionError("enabled recipe has no output: " + rule);
//$$             int before = player.getInventory().countItem(input);
//$$             server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "carpet " + rule + " false");
//$$             if (player.containerMenu != player.inventoryMenu) throw new AssertionError("stale menu after disabling " + rule);
//$$             if (player.getInventory().countItem(input) != before + 1) throw new AssertionError("input was not returned: " + rule);
//$$             if (!enabled.getSlot(0).getItem().isEmpty() || !enabled.getSlot(1).getItem().isEmpty()) throw new AssertionError("stale input or output: " + rule);
//$$             System.out.println("FGA_ISSUE26_CASE: live menu toggle, output cleared and input returned: " + rule);
//$$         }
//$$         var vanilla = new StonecutterMenu(12, player.getInventory(), access);
//$$         vanilla.getSlot(0).set(new ItemStack(Items.STONE));
//$$         if (vanilla.getVisibleRecipes().isEmpty()) throw new AssertionError("vanilla stonecutting disappeared");
//$$         vanilla.clickMenuButton(player, 0);
//$$         if (vanilla.getSlot(1).getItem().isEmpty()) throw new AssertionError("vanilla stonecutting output disappeared");
//$$     }
//$$
//$$     private static void testNewWoodRecipes(MinecraftServer server, ServerPlayer player) {
//$$         var shelfInputs = Map.of("bamboo", "stripped_bamboo_block", "crimson", "stripped_crimson_stem",
//$$                 "warped", "stripped_warped_stem");
//$$         var families = List.of("oak", "spruce", "birch", "jungle", "acacia", "dark_oak", "mangrove",
//$$                 "cherry", "pale_oak", "poplar", "bamboo", "crimson", "warped");
//$$         server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "carpet woodStonecuttingRecipes true");
//$$         for (String family : families) {
//$$             String shelfInput = shelfInputs.getOrDefault(family, "stripped_" + family + "_log");
//$$             testRecipeTake(player, shelfInput, family + "_shelf", 1);
//$$             String unstripped = shelfInput.substring("stripped_".length());
//$$             for (String invalid : List.of(unstripped, family + "_planks")) {
//$$                 var menu = openTestMenu(player, item(invalid), 1);
//$$                 if (hasRecipeFor(menu, family + "_shelf")) throw new AssertionError("shelf accepts " + invalid);
//$$             }
//$$         }
//$$         for (String input : List.of("poplar_log", "poplar_wood", "stripped_poplar_log", "stripped_poplar_wood")) {
//$$             testRecipeTake(player, input, "poplar_planks", 4);
//$$         }
//$$         testRecipeTake(player, "poplar_planks", "poplar_slab", 2);
//$$         server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "carpet woodStonecuttingRecipes false");
//$$         for (String input : List.of("poplar_log", "stripped_poplar_log", "stripped_bamboo_block", "stripped_crimson_stem")) {
//$$             if (!openTestMenu(player, item(input), 1).getVisibleRecipes().isEmpty()) {
//$$                 throw new AssertionError("disabled wood recipes still visible for " + input);
//$$             }
//$$         }
//$$         System.out.println("FGA_ISSUE26_CASE: 13 shelves and 5 poplar recipes passed pickup and quick move; 26 invalid shelf inputs rejected");
//$$     }
//$$
//$$     private static void testRecipeTake(ServerPlayer player, String inputId, String outputId, int countPerCut) {
//$$         Item input = item(inputId);
//$$         Item output = item(outputId);
//$$         var menu = openTestMenu(player, input, 4);
//$$         var recipes = menu.getVisibleRecipes().entries();
//$$         int selection = java.util.stream.IntStream.range(0, recipes.size())
//$$                 .filter(i -> recipes.get(i).recipe().recipe().orElseThrow().id().identifier().getPath()
//$$                         .equals(inputId + "_to_" + outputId + "_from_wood_stonecutting"))
//$$                 .findFirst().orElseThrow(() -> new AssertionError("missing recipe " + inputId + " -> " + outputId));
//$$         menu.clickMenuButton(player, selection);
//$$         if (!menu.getSlot(1).getItem().is(output) || menu.getSlot(1).getItem().getCount() != countPerCut) {
//$$             throw new AssertionError("wrong preview for " + inputId + " -> " + outputId);
//$$         }
//$$         menu.clicked(1, 0, ContainerInput.PICKUP, player);
//$$         if (!menu.getCarried().is(output) || menu.getCarried().getCount() != countPerCut
//$$                 || menu.getSlot(0).getItem().getCount() != 3) {
//$$             throw new AssertionError("incorrect single take for " + inputId + " -> " + outputId);
//$$         }
//$$         menu.setCarried(ItemStack.EMPTY);
//$$         int before = player.getInventory().countItem(output);
//$$         menu.clicked(1, 0, ContainerInput.QUICK_MOVE, player);
//$$         if (player.getInventory().countItem(output) != before + 3 * countPerCut
//$$                 || !menu.getSlot(0).getItem().isEmpty() || !menu.getSlot(1).getItem().isEmpty()) {
//$$             throw new AssertionError("incorrect shift-click take for " + inputId + " -> " + outputId);
//$$         }
//$$     }
//$$
//$$     private static boolean hasRecipeFor(StonecutterMenu menu, String outputId) {
//$$         return menu.getVisibleRecipes().entries().stream().anyMatch(entry -> entry.recipe().recipe().orElseThrow()
//$$                 .id().identifier().getPath().endsWith("_to_" + outputId + "_from_wood_stonecutting"));
//$$     }
//$$
//$$     private static Item item(String path) {
//$$         return BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(path));
//$$     }
//$$
//$$     private static StonecutterMenu openTestMenu(ServerPlayer player, Item item, int count) {
//$$         var menu = new StonecutterMenu(13, player.getInventory(),
//$$                 ContainerLevelAccess.create(player.level(), player.blockPosition()));
//$$         menu.getSlot(0).set(new ItemStack(item, count));
//$$         return menu;
//$$     }
//$$
//$$     private static void run(MinecraftServer server) {
//$$         int disabledSize = -1;
//$$         long vanillaCount = server.getRecipeManager().getSynchronizedStonecutterRecipes().entries().stream()
//$$                 .filter(entry -> entry.recipe().recipe().orElseThrow().id().identifier().getNamespace().equals("minecraft")).count();
//$$         for (boolean enabled : new boolean[]{false, true, false, true, false}) {
//$$             for (String rule : new String[]{"woodStonecuttingRecipes", "lightSourceStonecuttingRecipes"}) {
//$$                 server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "carpet " + rule + " " + enabled);
//$$             }
//$$             if (FGASettings.woodStonecuttingRecipes != enabled || FGASettings.lightSourceStonecuttingRecipes != enabled) {
//$$                 throw new AssertionError("rule observer did not finish");
//$$             }
//$$             var packet = new ClientboundUpdateRecipesPacket(server.getRecipeManager().getSynchronizedItemProperties(),
//$$                     server.getRecipeManager().getSynchronizedStonecutterRecipes());
//$$             int size = packet.stonecutterRecipes().size();
//$$             long packetVanillaCount = packet.stonecutterRecipes().entries().stream()
//$$                     .filter(entry -> entry.recipe().recipe().orElseThrow().id().identifier().getNamespace().equals("minecraft")).count();
//$$             if (packetVanillaCount != vanillaCount) throw new AssertionError("vanilla recipes changed");
//$$             if (disabledSize < 0) disabledSize = size;
//$$             if (enabled ? size <= disabledSize : size != disabledSize) throw new AssertionError("incorrect recipe count " + size);
//$$             var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), server.registryAccess());
//$$             try {
//$$                 ClientboundUpdateRecipesPacket.STREAM_CODEC.encode(buffer, packet);
//$$                 var decoded = CompletableFuture.supplyAsync(() -> ClientboundUpdateRecipesPacket.STREAM_CODEC.decode(buffer)).join();
//$$                 if (decoded.stonecutterRecipes().size() != size || buffer.isReadable()) throw new AssertionError("packet round trip mismatch");
//$$                 if (decoded.stonecutterRecipes().entries().stream().anyMatch(entry -> entry.recipe().recipe().isPresent())) {
//$$                     throw new AssertionError("wire recipes unexpectedly retain server recipe holders");
//$$                 }
//$$             } finally {
//$$                 buffer.release();
//$$             }
//$$             System.out.println("FGA_ISSUE26_CASE: enabled=" + enabled + ", recipes=" + size);
//$$         }
//$$     }
//$$ }
//#endif

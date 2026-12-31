# Carpet FGA Addition Rules

> Documentation version: `1.7.1`

All rules are managed with `/carpet <rule> <value>`. Unless stated otherwise, rules are disabled by default

Tip: use `Ctrl+F` to quickly find a rule

### fakePlayerDropEnhancement

Extends `/player` drop and dropStack with item IDs, tags, vanilla component predicates and shulker box states for single, continuous or interval actions

- Default: `false`
- Options: `false`, `true`
- Categories: FGA, FEATURE
- Supported versions: Minecraft 26.3 and 26.4 preview

### silentAutoEat

Allows halfmasa clients to request immediate consumption of inventory food on the server, preserving vanilla hunger, saturation, food effects and use remainders without use animations, eating sounds or food particles<br>
The server validates the actual stack, inventory state and consumption conditions and prevents duplicate consumption of a request<br>
Clients must enable both Auto Eat and Silent Eating, and fall back to ordinary eating when the rule is disabled or server support is unavailable

- Type: `Boolean`
- Default: `false`
- Options: `false`, `true`
- Categories: `FGA`, `Feature`
- Effective versions: `1.21.1`, `1.21.3`, `1.21.4`, `1.21.5`, `1.21.8`, `1.21.10`, `1.21.11`, `26.1.2`, `26.2`, `26.3`
- Installation: FGA, Carpet and Fabric API on the server, halfmasa supporting the silent eating protocol for the matching game version and Fabric API on the client, client-side FGA optional
- Enable command: `/carpet silentAutoEat true`

### Custom Join Notice(customJoinNotice) · [Related command](commands_en.md#cmd-join-notice)

Sends a configurable welcome message when a player joins and can show the server opening date and elapsed days<br>
The welcome message supports `{player}`, `&#RRGGBB` colors, `&r` to reset the color, and `\n` for a line break<br>
The opening date counts as day `0`; calendar days use the server's local time zone<br>
Manage the content with `/fga joinNotice`

- Type: `Boolean`
- Default: `false`
- Options: `false`, `true`
- Categories: `FGA`, `Feature`
- Effective versions: `1.21.1`, `1.21.3`, `1.21.4`, `1.21.5`, `1.21.8`, `1.21.10`, `1.21.11`, `26.1.2`, `26.2`, `26.3`
- Installation: server-side FGA only

### Server Announcements(serverAnnouncements) · [Related command](commands_en.md#cmd-announcements)

Sends enabled, unexpired announcements when players join; an announcement can instead trigger when a player enters a 3D coordinate cuboid in a selected dimension<br>
Each announcement includes a header, publication time to the minute, publisher and content; `/n` creates a line break<br>
New announcements are permanent by default and can be managed by ID, including expiry, enablement, visibility and trigger scope<br>
Manage announcements with `/fga announcement`

- Type: `Boolean`
- Default: `false`
- Options: `false`, `true`
- Categories: `FGA`, `Feature`
- Effective versions: `1.21.1`, `1.21.3`, `1.21.4`, `1.21.5`, `1.21.8`, `1.21.10`, `1.21.11`, `26.1.2`, `26.2`, `26.3`
- Installation: server-side FGA only

### Player Possession(playerPossession) · [Related command](commands_en.md#cmd-player-possession)

Use `/player <name> possess` to possess an online player or fake player without installing the FGA client<br>
Use `/player <name> possess stop` to end a session for yourself or the possessed player<br>
Possession uses PlayerControl's online entity state swap; the fake player's `kill()` path releases the session and follows vanilla death handling, while FGA ends sessions on disconnect, permission loss or rule shutdown<br>
`false` disables the feature<br>
`true` allows every player to possess fake or real players<br>
`onlyfake` allows every player to possess fake players only<br>
`opreal` allows regular players to possess fake players while operators may possess fake or real players<br>
`ops` allows operators only to possess fake or real players<br>
Servers apply Carpet `commandPlayer` entry permission. In singleplayer, the world owner can use `/fga possess <name>` after enabling this rule, without opening the world to LAN. The FGA entry exposes only possession actions; other Carpet `/player` commands keep their original permissions<br>
The implementation and main code come from the [PlayerControl](https://modrinth.com/mod/playercontrol) mod (CC0-1.0), and it is server-side only

- Type: `Enum`
- Default: `false`
- Options: `false`, `true`, `onlyfake`, `opreal`, `ops`
- Categories: `FGA`, `Feature`, `Command`
- Effective versions: `1.21+`

### Show Possession Names(showControllerPrefix) · [Related command](commands_en.md#cmd-control-player)

Shows [controller] only after the controlled player's name, with red brackets and a light gray controller name

- Type: `Boolean`
- Default: `false`
- Options: `false`, `true`
- Categories: `FGA`, `Feature`
- Effective versions: `1.21+`

### Swap Permissions During Possession(permissionSwapsToo) · [Related command](commands_en.md#cmd-control-player)

true uses the controller's own command permissions<br>
false uses the controlled player's command permissions<br>
This only changes command permissions and does not change possession entry permissions, save ownership, or offline player data

- Type: `Boolean`
- Default: `true`
- Options: `false`, `true`
- Categories: `FGA`, `Feature`
- Effective versions: `1.21+`

### Possession Distance(playerPossessionDistance) · [Related command](commands_en.md#cmd-player-possession)

Limits the maximum distance between the controller and target when starting or keeping a same-dimension possession session; `-1` disables the limit, while cross-dimension sessions are controlled separately by `playerPossessionCrossDimension`

- Type: `Number`
- Default: `-1`
- Options: `-1`, `16`, `32`, `64`, `128`, `256`, `1024`
- Valid range: `-1` or `0-1024`
- Categories: `FGA`, `Feature`
- Effective versions: `1.21+`

### Cross-Dimension Possession(playerPossessionCrossDimension) · [Related command](commands_en.md#cmd-player-possession)

Controls whether a possession session may start or remain active while the controller and target are in different dimensions; defaults to `true` to preserve previous behavior

- Type: `Boolean`
- Default: `true`
- Options: `false`, `true`
- Categories: `FGA`, `Feature`
- Effective versions: `1.21+`

## Fake players and general features

### QuickCraft Cross-Box Sorting(quickCraftCrossBoxSort)

Allows [QuickCraft](https://modrinth.com/mod/quickcraft-yiyihehe) clients that support server-side cross-box sorting to use grouped and pure-box sorting in the player inventory or an open chest, barrel (including TIS largeBarrel), ender chest, or chest minecart. The dedicated server validates the active menu and layout before applying the sort. FGA is optional on the client. Empty boxes respect the stack limit for the selected area, including the `stackableShulkerBoxes` Carpet rule.

- Type: `Boolean`
- Default: `false`
- Options: `false`, `true`
- Categories: `FGA`, `Feature`
- Effective on dedicated servers running `1.21.1`, `1.21.3`, `1.21.4`, `1.21.5`, `1.21.8`, `1.21.10`, `1.21.11`, `26.1.2`, `26.2`, or `26.3`

If Server Sort Server is also installed on the server, it handles the shared channel.

### QuickCraft Easy Place Entities(quickCraftEasyPlaceEntities)

Allows [QuickCraft](https://modrinth.com/mod/quickcraft-yiyihehe) clients to request placement of projected entities; the server validates reach, entity data, and materials, then consumes materials only after a successful spawn

- Type: `Boolean`
- Default: `false`
- Options: `false`, `true`
- Categories: `FGA`, `Feature`
- Effective versions: `1.21+`

### Fake Player Name Length(fakePlayerNameLength)

Sets the maximum fake-player name length to 1-128; clients without FGA receive compatible aliases<br>
From Minecraft 26.3, full names use a separate UTF codec and connection path and require the matching fix on both client and server; old FGA 1.5.15 clients cannot receive full long names<br>
Minecraft versions before 26.3 keep the legacy FriendlyByteBuf codec and connection path; later Minecraft releases still require individual verification

- Type: `Integer`
- Default: `-1`
- Options: `-1`, `1-128`
- Categories: `FGA`, `Feature`
- Effective versions: `1.21+`

### Custom Fake Player Presets(fakePlayerNamePresets)

Customizes the fake-player name suggestions for `/player`<br>
false: keeps Carpet's default Steve and Alex presets<br>
`[name,name]`: replaces the default presets while keeping online players and possession targets in suggestions<br>
Only suggestions are affected; manually entered names are not restricted

- Type: `String`
- Default: `false`
- Options: `false`, `[]`, `[bot_,hsds]`
- Categories: `FGA`, `Feature`
- Effective versions: `1.21+`

### Fake Player Range Control(fakePlayerRangeControl) · [Related command](commands_en.md#cmd-player-range)

Enables area placement, right-click block interaction, area breaking, and related fake-player range features (incomplete and not recommended for general use)

- Type: `Boolean`
- Default: `false`
- Options: `false`, `true`
- Categories: `FGA`, `Feature`
- Effective versions: `1.16.5+`

### Enhanced Fake Player Rejoin(enhancedFakePlayerRejoin) · [Related command](commands_en.md#cmd-player-rejoin)

When enabled, Carpet TIS `/player <name> rejoin` restores the vehicle and non-player passengers saved with the fake player and accepts a target position, facing and dimension via `rejoin at`; when disabled, TIS's original no-argument `rejoin` remains available

- Type: `Boolean`
- Default: `false`
- Options: `false`, `true`
- Categories: `FGA`, `Feature`
- Effective versions: `1.21.1` through `26.3`
- Requires Carpet TIS on the server; no FGA client required
- Uses vanilla single-player vehicle persistence: with multiple players riding, the vehicle is saved only when the last player logs out

### Unlimited Multiplayer Players(unlimitedMultiplayerPlayers)

Allows a multiplayer server to accept players beyond `server.properties` `max-players` without changing ban, whitelist, or IP-ban checks<br>
Automatically becomes effective when GCA is loaded and `fakePlayerResident` is enabled

- Type: `Boolean`
- Default: `false`
- Options: `false`, `true`
- Categories: `FGA`, `feature`
- Effective versions: `1.21.1`, `1.21.3`, `1.21.4`, `1.21.5`, `1.21.8`, `1.21.10`, `1.21.11`, `26.1.2`, `26.2`, `26.3`

### End Gateway Regeneration(endGatewayRegeneration)

Allows destroyed End gateways to regenerate after the Ender Dragon is killed. Only the gateway block and its own data are restored; surrounding blocks are unchanged

- Type: `Boolean`
- Default: `false`
- Options: `false`, `true`
- Categories: `FGA`, `Feature`
- Effective versions: `1.21+`

### Wandering Trader No Despawn(wanderingTraderNoDespawn) · [Related command](commands_en.md#cmd-villager-performance)

`false`: keeps vanilla behavior<br>`true`: prevents all wandering traders from despawning<br>`controlled`: protects only wandering traders matching the name or block lists configured by `/villagerPerformance wanderingTrader`

- Type: `Enum`
- Default: `false`
- Options: `false`, `true`, `controlled`
- Categories: `FGA`, `Feature`
- Effective versions: `1.21+`

### Fake Player Profile Preload(fakePlayerProfilePreload)

On supported Minecraft versions starting with 1.21.2 the rule applies to `/player <name> spawn` commands, while mods that spawn players directly retain their own profile and callback handling

Asynchronously queries a player profile before summoning a fake player so authentication requests do not block the server thread<br>`false`: keeps Carpet’s synchronous profile lookup<br>`always`: asynchronously preloads the profile before every summon<br>`adaptive`: the first summon keeps the original behavior; a second summon within 30 seconds opens a two-minute preload window, and each summon in the window resets its remaining time

Pending preload requests for the same name are merged without regard to case and only the first request spawns a player; before replay, the resolved UUID is checked for an online player and the requested and canonical names are checked without regard to case against pending logins to prevent duplicate creation across dimensions<br>See the [version compatibility record](version_compatibility.md) for each build version's implementation and actual verification status

- Type: `Enum`
- Default: `false`
- Options: `false`, `always`, `adaptive`
- Categories: `FGA`, `Feature`
- Effective versions: `1.21+`

### FGA Unicode Command Argument Support(fgaUnicodeArgumentsSupport)

Allows unquoted command arguments to contain Chinese and other Unicode characters, enabling operations such as Chinese-named fake players<br>Ported from [YACA](https://modrinth.com/mod/yaca), which stopped at 26.1+. The rule was renamed to avoid conflicts with the original YACA rule on older versions

- Type: `Boolean`
- Default: `false`
- Options: `false`, `true`
- Categories: `FGA`, `Feature`
- Effective versions: `1.16.5+`

### Always-Unlocked Recipe Book(recipeBookAlwaysUnlocked)

Automatically grants every registered recipe when a player joins, with a one-minute cooldown per player, while retaining saved recipe unlock data

- Type: `Boolean`
- Default: `false`
- Options: `false`, `true`
- Categories: `FGA`, `Feature`
- Effective versions: `1.21+`

### Enchanted Golden Carrot(enchantedGoldenCarrot)

Adds two shapeless recipes: 8 gold ingots with 1 carrot, or 7 gold ingots with 1 regular golden carrot<br>
The result is an enchanted-looking golden carrot that can be eaten at full hunger and restores hunger and saturation to 20

- Type: `Boolean`
- Default: `false`
- Options: `false`, `true`
- Categories: `FGA`, `Feature`
- Effective versions: `1.21-26.3`

### Craftable End Portal Frame(craftableEndPortalFrame)

Allows crafting one End Portal Frame with eight End Stone around one Eye of Ender

- Type: `Boolean`
- Default: `false`
- Options: `false`, `true`
- Categories: `FGA`, `Feature`
- Effective versions: `1.21.1`, `1.21.3`, `1.21.4`, `1.21.5`, `1.21.8`, `1.21.10`, `1.21.11`, `26.1.2`, `26.2`, `26.3`

### Craftable Barrier(craftableBarrier)

Allows crafting one Barrier with eight Glass around one Obsidian

- Type: `Boolean`
- Default: `false`
- Options: `false`, `true`
- Categories: `FGA`, `Feature`
- Effective versions: `1.21.1`, `1.21.3`, `1.21.4`, `1.21.5`, `1.21.8`, `1.21.10`, `1.21.11`, `26.1.2`, `26.2`, `26.3`

### Inventory Advancement Optimization(inventoryAdvancementOptimization)

Uses an exact item-candidate index for `inventory_changed` advancements; `false` keeps vanilla behavior, while `exact` preserves vanilla matching semantics and safely falls back when an inconsistency is detected

- Type: `String`
- Default: `false`
- Options: `false`, `exact`
- Categories: `FGA`, `Feature`
- Effective versions: `1.21+`

### Player Health Display(playerHealthDisplay) · [Related command](commands_en.md#cmd-player-health)

Shows health in the player list<br>`true` shows all players<br>`false` shows it only to `/log playerHealth` subscribers<br>`nofake` hides fake-player health

- Type: `Enum`
- Default: `false`
- Options: `true`, `false`, `nofake`
- Categories: `FGA`, `Feature`
- Effective versions: `1.21+`

### Item Frame Blockification(itemFrameBlockification)

Removes item frames from server entity tick scheduling and validates them when supporting blocks change, while preserving vanilla rendering, interaction, drops, maps, and comparator output

- Type: `Boolean`
- Default: `false`
- Options: `false`, `true`
- Categories: `FGA`, `Feature`
- Effective versions: `1.21.1`

### Firework Minecart Boost(fireworkMinecartBoost) · [Related command](commands_en.md#cmd-minecart)

Allows players riding normal minecarts to use firework rockets, maintaining a configurable full speed before linear deceleration

- Type: `Boolean`
- Default: `false`
- Options: `false`, `true`
- Categories: `FGA`, `Feature`
- Effective versions: `1.21.1`

### Chain Minecart Binding(chainMinecartBinding) · [Related command](commands_en.md#cmd-minecart)

Allows chains to connect normal minecarts into persistent linear trains (not recommended for general use)

- Type: `Boolean`
- Default: `false`
- Options: `false`, `true`
- Categories: `FGA`, `Feature`
- Effective versions: `1.21.1`

### Minecart Feature Command Permission(minecartFeatureCommandPermission) · [Related command](commands_en.md#cmd-minecart)

Controls permission for minecart firework boosting and chain-train configuration commands<br>`false`: disables the related commands<br>`true`: allows all players<br>`ops`: requires OP level 2 or higher<br>`0-4`: sets the minimum command permission level

- Type: `Permission`
- Default: `false`
- Options: `false`, `true`, `ops`, `0-4`
- Categories: `FGA`, `Feature`, `Command`
- Effective versions: `1.21.1`

### Vehicle Stop On Dismount(vehicleStopOnDismount) · [Related command](commands_en.md#cmd-vehicle-stop)

Immediately clears vehicle speed when the driver leaves a minecart or boat<br>`false`: disables the emergency stop<br>`minecart`: clears horizontal speed when leaving a minecart<br>`boat`: clears horizontal speed when leaving a boat<br>`all`: handles both minecarts and boats<br>`custom`: uses each player’s minecart and boat settings saved by `/vehicleStop`<br>Only horizontal speed is cleared; vertical speed is preserved, and speed is kept when another passenger remains

- Type: `Enum`
- Default: `false`
- Options: `false`, `minecart`, `boat`, `all`, `custom`
- Categories: `FGA`, `Feature`
- Effective versions: `1.21+`

### Void World Generation(voidWorldGeneration) · [Related command](commands_en.md#cmd-regenerate-terrain)

Retains biome data and structure starts, references and bounding boxes in newly generated chunks so structures remain locatable and recognizable, while placing no terrain, flat layers, features or blocks that form structures; terrain can be regenerated with the related command

- Type: `Boolean`
- Default: `false`
- Options: `false`, `true`
- Categories: `FGA`, `Feature`
- Effective versions (current build nodes): `1.21.1`, `1.21.3`, `1.21.4`, `1.21.5`, `1.21.8`, `1.21.10`, `1.21.11`, `26.1.2`, `26.2` and `26.3`

### Terrain Regeneration Command Permission(terrainRegenerationCommandPermission) · [Related command](commands_en.md#cmd-regenerate-terrain)

Controls permission for terrain regeneration and terrain clearing commands<br>`false`: disables the related commands<br>`true`: allows all players<br>`ops`: requires OP level 2 or higher<br>`0-4`: sets the minimum command permission level

- Type: `Permission`
- Default: `ops`
- Options: `false`, `true`, `ops`, `0-4`
- Categories: `FGA`, `Feature`, `Command`
- Effective versions: `1.21+`

### Full Shulker Box Crafting(fullShulkerBoxCrafting)

26.4 and 26.4.1 expose this setting but do not implement box crafting or stonecutting<br>
Allows shulker boxes containing one item type to craft directly through matching crafting or stonecutter recipes<br>`false` disables box crafting and hides recipes for the contents of boxes in the stonecutter<br>`only64`: every slot in each input box must be filled to the vanilla stack limit, and outputs and recipe returns must form whole full boxes<br>`any`: input boxes may contain the same amount from 1 to the container stack limit; the total is crafted in one operation, a final output box may be partial, and leftovers remain in the input boxes<br>Each input box must internally contain one stackable item type; different boxes may contain different recipe-slot ingredients, but every input box must have the same item count and capacity<br>Full-box crafting and stonecutting are disabled when the AMS rule disagrees with the actual shulker capacity, preventing item loss<br>The legacy value `true` is treated as `any`

- Type: `String`
- Default: `false`
- Options: `false`, `only64`, `any`
- Categories: `FGA`, `Feature`
- Effective versions: `1.21+`

### Free Teleport Access(spectatorFreeTeleport)

Controls permission-free `/tp` and `/teleport` access<br>`false`: keeps vanilla permission requirements<br>`true`: spectators may teleport themselves, including across dimensions by following a player or choosing a dimension and position; they cannot teleport other entities, and TIS or AMS cheat prevention also restricts OP spectators<br>`full`: players in every game mode can use complete teleport commands, including cross-dimension teleports, multiple targets, and teleporting other players or entities; bypasses TIS/AMS permission wrappers only for these commands

- Type: `String`
- Default: `false`
- Options: `false`, `true`, `full`
- Categories: `FGA`, `Feature`
- Effective versions: `1.21+`

### Nether Portal No Light(netherPortalNoLight)

Controls Nether portal light emission<br>`false`: keeps vanilla behavior<br>`true`: disables light from all Nether portals<br>`onlynew`: only Nether portals created while the rule is enabled have no light<br>Disabling the rule does not actively refresh portal lighting; the client-side light display of [MiniHUD](https://modrinth.com/mod/minihud) is synchronized automatically

- Type: `Enum`
- Default: `false`
- Options: `false`, `true`, `onlynew`
- Categories: `FGA`, `Feature`
- Effective versions: `1.21.1-26.3`

### Any Flower Bone Meal(grassBonemealAnyFlower)

Lets bone meal grow any flower on grass blocks in any biome; flowers still need enough light to survive, and tall flowers generate both halves<br>`false`: keeps vanilla behavior (only the current biome's flowers)<br>`true`: grows any of the small flowers obtainable through vanilla bonemeal<br>`all`: additionally grows the tall flowers (sunflower, lilac, rose bush, peony)

- Type: `Enum`
- Default: `false`
- Options: `false`, `true`, `all`
- Categories: `FGA`, `Feature`
- Effective versions: `1.21+`
- Client requirements: `None (server-side only)`
- Relations to other rules: `None`

### Maximum Bone Meal Efficiency(boneMealMaxEfficiency)

Fully grows saplings, bamboo, sea pickles, and other plants that can grow through multiple stages from one bone meal

- Type: `Boolean`
- Default value: `false`
- Options: `false`, `true`
- Categories: `FGA`, `Feature`
- Effective versions: `1.21+`
- Client requirements: `None (server-side only)`
- Relations to other rules: independent of `grassBonemealAnyFlower`

### Named Ender Pearl Player Teleport(namedEnderPearlTeleport)

Named ender pearls teleport the online player with the matching custom name; when no matching player is online, the named pearl does not teleport anyone

- Type: `Boolean`
- Default: `false`
- Options: `false`, `true`
- Categories: `FGA`, `Feature`
- Effective versions: `1.21+`
- Client requirements: None (server-side only)

### Player End Portal Teleport Control(PlayerTpEndControl) · [Related command](commands_en.md#cmd-playertpend)

Controls player teleportation through End portals, the End main-island exit portal, and End gateways<br>`false`: keeps vanilla behavior<br>`true`: blocks teleportation for all players<br>`control`: uses each player’s `/playertpend` setting; portals without a setting allow teleportation by default. This server-side rule does not block non-player entities

- Type: `Enum`
- Default: `false`
- Options: `false`, `true`, `control`
- Categories: `FGA`, `Feature`
- Effective versions: `1.21+`

### Client Dimension IDs(clientDimensionIds)

Maps the client-visible IDs of the Overworld, Nether, and End to separate minimap and Voxy data without changing server dimensions<br>Use `[overworld,the_nether,the_end]` or three client dimension IDs in the same order; omitted namespaces default to `minecraft`<br>Reconnect after changing the rule; fake-player summoning, teleportation, server saves, and server-side dimensions are unchanged

- Type: `List`
- Default: `[overworld,the_nether,the_end]`
- Options: `Three client dimension IDs`
- Categories: `FGA`, `Feature`
- Effective versions: `1.21.1`, `1.21.3`, `1.21.4`, `1.21.5`, `26.3`

### Remove Command Confirmation Warning(removeDialogWarning)

Removes the confirmation warning for server-sent run-command clicks and dialog actions; available on current build nodes 1.21.8, 1.21.10, 1.21.11, 26.1.2, 26.2 and 26.3

On these build nodes, chat buttons bypass confirmation only for `/` commands registered in the server command tree; chat instructions such as `!!spbridge` and client commands absent from that tree such as Org `/highlight` keep their native handling; dialogs support server commands with an optional `/` and preserve native client/chat templates; client/server command name conflicts cannot be distinguished on the server

- Type: `Boolean`
- Default: `false`
- Options: `false`, `true`
- Categories: `FGA`, `Feature`
- Effective versions: `1.21.8+`

### Restore Pre-26.2 Bee Collision Box(restorePre26BeeCollisionBox)

Restores the bee collision box from before Minecraft 26.2: 0.7 blocks wide and 0.6 blocks high

- Type: `Boolean`
- Default: `false`
- Options: `false`, `true`
- Categories: `FGA`, `Feature`
- Effective versions: `26.2+`

## Villagers, entities, and drops

### Animalized Villager Breeding(villagerBreedingAnimalization)

Sneak-right-click feeding an adult villager can create breeding willingness; feeding a baby villager can speed growth like other animals<br>`false`: keeps only vanilla villager breeding<br>`true`: keeps both vanilla food pickup and direct player feeding<br>`only`: only direct player feeding can create breeding willingness<br>Each feeding consumes one food item; bread accelerates growth as much as four consecutive carrots, potatoes, or beetroots

- Type: `Enum`
- Default: `false`
- Options: `false`, `true`, `only`
- Categories: `FGA`, `Survival`
- Effective versions: `1.16.5+`

### Baby Mob No Growth(babyMobNoGrowth)

Prevents baby mobs from growing, including tadpoles<br>`false`: disabled<br>`true`: prevents all baby mobs from growing, including tadpoles<br>`mini`: affects only babies whose exact lowercase custom name is `mini`; `Mini` does not match<br>Other values match the entity custom name as complete, case-sensitive text; names containing spaces must be quoted<br>Only natural growth and feeding acceleration are blocked; direct age changes through `/data` or NBT are not blocked

- Type: `String`
- Default: `false`
- Options: `false`, `true`, `mini`, `custom name`
- Categories: `FGA`, `Survival`
- Effective versions: `1.21+`

### Sulfur Cube Growth Time(sulfurCubeGrowthTime)

Sets the game time in seconds for a small Sulfur Cube to grow into a medium one; `-1` keeps the vanilla 20-minute duration, while a positive integer sets the requested number of seconds<br>Only small Sulfur Cubes initialized after the rule is changed use the new duration; existing age countdowns are not reset, and feeding acceleration remains vanilla

- Type: `Integer`
- Default: `-1`
- Options: `-1` or `1–107374182` seconds
- Categories: `FGA`, `Survival`
- Effective versions: `26.2`, `26.3`

### Resilient Plants(resilientPlants)

Makes matching plants ignore vanilla survival restrictions and allows them to be placed in air or on any block<br>`false`: disabled<br>`true`: matches all supported plant candidates<br>`[]`: clears the matching list<br>Block ID list: matches only listed blocks; namespaces may be omitted

All current build nodes preserve vanilla survival checks during terrain generation to prevent naturally floating plants; the isolated server smoke test ran on 1.21.1, while other nodes were build-validated but not individually tested in-game; existing floating plants are not automatically removed

- Type: `String`
- Default: `false`
- Options: `false`, `true`, `[]`, `block ID list`
- Categories: `FGA`, `Survival`
- Effective versions: `1.21+`

### Resilient Blocks(resilientBlocks)

Configured blocks do not check the block below when placed and do not check their own state when updated<br>`false` or `[]`: disabled<br>Block ID list: skips placement support checks, update survival checks, and falling schedules; namespaces may be omitted, and saved values are normalized to a complete sorted ID list

- Type: `String`
- Default: `false`
- Options: `false`, `[]`, `block ID list`
- Categories: `FGA`, `Survival`
- Effective versions: `1.21+`

### Comparator Container Signal Through Blocks(comparatorThroughBlocks)

Allows comparators to read a container signal through configured front blocks such as `[chain,piston]` without changing other redstone behavior<br>`false`: disabled<br>Block ID list: allows reading through listed blocks; namespaces may be omitted

- Type: `Block list`
- Default: `false`
- Options: `false`, `[chain]`, `[piston]`, `[chain,piston]`, `custom block ID list`
- Categories: `FGA`, `Survival`
- Effective versions: `1.21+`

### Shulker Bedrock Duplication(shulkerBedrockDuplication)

A shulker is guaranteed to duplicate when the direct lethal damage source is a shulker bullet. The new shulker spawns at the pre-hit position and inherits color and attachment face; the original still plays its death animation and drops loot, and vanilla hit-based duplication is unchanged

- Type: `Boolean`
- Default: `false`
- Options: `false`, `true`
- Categories: `FGA`, `Survival`
- Effective versions: `1.21+`

### Shulker Bedrock Looting(shulkerBedrockLooting)

Shulker shell drops use the Bedrock formula: a flat 50% chance to drop, with a uniform quantity from 1 to 1 plus the Looting level<br>Without Looting, the expected drop matches Java Edition; when enabled, the loot-table roll uses the Bedrock formula

- Type: `Boolean`
- Default: `false`
- Options: `false`, `true`
- Categories: `FGA`, `Survival`
- Effective versions: `1.21+`

### Shulker Attack Armor Stand(shulkerAttackArmorStand)

Allows shulkers to target and shoot armor stands<br>`false`: keeps vanilla behavior and never targets armor stands<br>`true`: targets all armor stands in range<br>`pumpkin`: targets only armor stands wearing a carved pumpkin on the head

- Type: `Enum`
- Default: `false`
- Options: `false`, `true`, `pumpkin`
- Categories: `FGA`, `Survival`
- Effective versions: `1.21+`

### Remove Anvil Enchantment Penalty(anvilNoPriorWorkPenalty)

Removes the anvil prior-work penalty and the too-expensive limit while retaining enchantment conflict checks and material costs

- Type: `Boolean`
- Default: `false`
- Options: `false`, `true`
- Categories: `FGA`, `Survival`
- Effective versions: `1.21+`

### Increase Enchantment Level Limits(enchantmentLevelLimitIncrease)

`false` or `0` keeps vanilla limits; enter N to add N to enchantment maximums, with the stored level capped at 255. Aqua Affinity, Silk Touch, Flame, Infinity, Channeling, Multishot, Mending, Curse of Binding, and Curse of Vanishing always remain at level I

- Type: `String`
- Default: `false`
- Options: `false`, `0`, `1`, integer `0-254`
- Categories: `FGA`, `Survival`
- Effective versions: `1.21+`

### Add Enchantment Levels(enchantmentLevelAddition)

When an anvil combines matching enchantments, adds their levels directly, so 2+2 becomes 4; an input at the maximum produces no result, and sums above the maximum are capped at the maximum

- Type: `Boolean`
- Default: `false`
- Options: `false`, `true`
- Categories: `FGA`, `Survival`
- Effective versions: `1.21+`

### Fire Aspect Tool Smelting(fireAspectOnTools)

Mining tools can receive Fire Aspect; Fire Aspect I smelts drops once and Fire Aspect II smelts them twice; tools cannot receive Fire Aspect from an enchanting table

- Type: `Boolean`
- Default: `false`
- Options: `false`, `true`
- Categories: `FGA`, `Feature`
- Effective versions: `1.21+`
- Client requirements: None (server-side only)

### Soul Speed No Durability Cost(soulSpeedNoDurability)

Soul Speed no longer damages boots while moving on soul sand, soul soil, or other compatible blocks

- Type: `Boolean`
- Default: `false`
- Options: `false`, `true`
- Categories: `FGA`, `Feature`
- Effective versions: `1.21+`
- Client requirements: None (server-side only)

### Thorns No Durability Cost(thornsNoDurability)

Thorns no longer damages armor when its retaliation effect triggers

- Type: `Boolean`
- Default: `false`
- Options: `false`, `true`
- Categories: `FGA`, `Feature`
- Effective versions: `1.21+`
- Client requirements: None (server-side only)

### Flat Experience Level Costs(experienceLevelCost)

Fixed-cost modes use bounded integer arithmetic on all current build versions; 29-30 keeps the vanilla XP curve below level 30 and costs 107 points per level from level 30 onward, while 0-1 costs 7 points per level at every level; checked ORG experience-transfer implementations are also adapted

`false` uses the vanilla experience curve; `29-30` makes every level after 30 cost the same as levels 29 to 30; `0-1` makes every level cost the same as levels 0 to 1

- Type: `String`
- Default: `false`
- Options: `false`, `29-30`, `0-1`
- Categories: `FGA`, `Survival`
- Effective versions: `1.21+`

### Villagers Do Not Craft Bread(villagerDoNotCraftBread)

Prevents farmer villagers from crafting wheat into bread

- Type: `Boolean`
- Default: `false`
- Options: `false`, `true`
- Categories: `FGA`, `Survival`
- Effective versions: `1.21+`

### Villager Upgrade While Trading(villagerUpgradeWhileTrading)

Upgrades the villager immediately when a trade reaches the experience threshold and synchronizes the trading screen's level, experience, and offers

- Type: `Boolean`
- Default: `false`
- Options: `false`, `true`
- Categories: `FGA`, `Survival`
- Effective versions: `1.21-26.2`

### Minimum Villager Trade Price(villagerMinimumTradePrice)

Uses the minimum vanilla random input price when an unemployed villager gains a profession, while preserving demand, reputation, and Hero of the Village modifiers; legacy `onlynew` values are normalized to `true`

- Type: `Enum`
- Default: `false`
- Options: `false`, `true`
- Categories: `FGA`, `Survival`
- Effective versions: `1.21.1-26.3`

### Villagers Only Sell Max-Level Enchanted Books(villagerOnlyMaxEnchantmentBooks)

Newly generated villager enchanted books raise the rolled enchantment directly to the target level<br>
onlyvanilla: raises it to the highest level reachable by vanilla book trades<br>
more: allows the level configured by `enchantmentLevelLimitIncrease`<br>
Only affects trades newly generated when a villager gains a profession or levels up

- Type: `Enum`
- Default: `false`
- Options: `false`, `onlyvanilla`, `more`
- Categories: `FGA`, `Feature`
- Effective versions: `1.21.1-26.3`

### Villagers Only Sell Max-Level Enchanted Weapons and Equipment(villagerOnlyMaxEnchantmentEquipment)

Newly generated villager enchanted weapons and equipment raise rolled enchantments directly to the target level<br>
onlyvanilla: calculates the highest level from vanilla equipment-trade enchantment strength 5 to 19 and item enchantability, so Efficiency, Sharpness, and similar enchantments are not raised to level V when vanilla equipment trades cannot reach it<br>
more: allows the level configured by `enchantmentLevelLimitIncrease`<br>
Unenchanted equipment and other trades are unchanged; only newly generated trades are affected

- Type: `Enum`
- Default: `false`
- Options: `false`, `onlyvanilla`, `more`
- Categories: `FGA`, `Feature`
- Effective versions: `1.21.1-26.3`

### Villager Performance Optimization(villagerPerformanceOptimization) · [Related command](commands_en.md#cmd-villager-performance)

Enables villager performance optimization and controls `/villagerPerformance` permission<br>
Employed adults on the trade list search for a workstation every 40 game ticks on staggered ticks until bound and only validate it when restocking is needed<br>`false`: disables optimization and the related command<br>`true`: allows all players<br>`ops`: requires OP level 2 or higher<br>`1-4`: sets the minimum command permission level

- Type: `Enum`
- Default: `false`
- Options: `false`, `true`, `ops`, `1-4`
- Categories: `FGA`, `Survival`
- Effective versions: `1.21+`

### Hostile Mob Inventory Access(hostileMobInventoryAccess)

On current build nodes, while holding nothing in either hand, sneak-right-click a hostile mob to open its six equipment slots and eight-slot persistent backpack; backpack contents drop when the mob dies

- Type: `Boolean`
- Default: `false`
- Options: `false`, `true`
- Categories: `FGA`, `Survival`
- Effective versions: `1.16.5+`

### Dropped Item Stack Limit(droppedItemStackLimit) · [Related command](commands_en.md#cmd-dropped-item-stack-limit)

Enables separate server-side stack limits for ground items, player inventories, and containers; configure them with `/droppedItemStackLimit`, up to 1000000000<br>`false`: disables the rule and keeps vanilla limits<br>`true`: lets all players manage the configuration<br>`ops`: only OP level 2 or higher can manage it<br>`0-4`: sets the minimum management-command permission level

- Type: `Enum`
- Default: `false`
- Options: `false`, `true`, `ops`, `0-4`
- Categories: `FGA`, `Survival`
- Effective versions: `1.21+`

### Dropped Item Merge Distance(droppedItemMergeDistance)

Changes the horizontal merge search distance for ground item entities; `-1` keeps the vanilla 0.5-block distance, vertical search is unchanged, and the rule remains registered

- Type: `Decimal`
- Default: `-1`
- Options: `-1`, `0-16`
- Categories: `FGA`, `Survival`
- Effective versions: `1.21+`

### Unlimited Fill Commands(unlimitedFillCommands)

Removes the volume limit from `/fill` and `/fillbiome`; chunks must still be loaded and all other vanilla checks remain active<br>`false`: keeps the vanilla volume limit<br>`true`: removes the volume limit

- Type: `Boolean`
- Default: `false`
- Options: `false`, `true`
- Categories: `FGA`, `Survival`, `Command`
- Effective versions: `1.21+`

### Drop Pre-stacking(preStackDroppedItems) · [Related command](commands_en.md#cmd-drop-pre-stack)

Enables pre-stacking of mob-death and block drops configured by `/dropPreStack`; new command entries default to range 1

- Type: `Boolean`
- Default: `false`
- Options: `false`, `true`
- Categories: `FGA`, `Survival`
- Effective versions: `1.21+`

### Zombified Piglin Drop Reduction(zombifiedPiglinDropReduction)

Customizes removal of selected zombified piglin drops<br>`false`: keeps vanilla drops<br>`goldEquipment`: removes golden armor, golden swords, and golden spears<br>`rottenFlesh`: removes rotten flesh<br>`all`: removes both golden equipment and rotten flesh<br>Gold nuggets and gold ingots are unaffected

- Type: `Enum`
- Default: `false`
- Options: `false`, `goldEquipment`, `rottenFlesh`, `all`
- Categories: `FGA`, `Survival`
- Effective versions: `1.16.5+`

### Custom Entity Drop Removal(entityDropRemoval) · [Related command](commands_en.md#cmd-entity-drop-removal)

Configures death drops to remove per entity<br>`false`: disables the command<br>`true`: lets all players configure it<br>`ops`: requires OP level 2 or higher<br>`0-4`: sets the minimum configuration-command permission level<br>Use `/entityDropRemoval set <entity ID> <item ID>` to add an item, or `allEquipment` to remove drops from six equipment slots<br>A selected item filters loot-table and equipment drops; `allEquipment` filters only the six equipment slots and does not remove an identically named item from the loot table<br>`/entityDropRemoval list <entity id>` also provides buttons to enable all drops for the entity (clearing its removal configuration) or disable all item and equipment drops for the entity

- Type: `Permission`
- Default: `false`
- Options: `false`, `true`, `ops`, `0-4`
- Categories: `FGA`, `Survival`, `Command`
- Effective versions: `1.21+`

### Piglin Barter Item Customization(piglinBarterItemExclusions) · [Related command](commands_en.md#cmd-piglin-barter-customization)

Use `/fga piglinBarterItemExclusions list` to view and edit the current piglin barter loot table<br>
Entries can be edited by clicking the list; totals below 100% leave the remainder as empty trades, while totals above 100% are normalized proportionally

- Type: `Boolean`
- Default: `false`
- Options: `false`, `true`
- Categories: `FGA`, `Survival`, `Command`
- Effective versions: `1.21-26.3`

## Deepslate stonecutting and player loading

### Deepslate Stonecutting Recipes(deepslateStonecuttingRecipes)

Makes deepslate behave in the stonecutter like 26.1+, and allows it to be placed directly into the stonecutter

Changing this rule closes open stonecutter menus and returns their inputs to refresh recipes and clear stale output previews

Minecraft 26.1.2, 26.2 and 26.3 already provide vanilla deepslate stonecutting recipes, which this rule does not disable

- Type: `Boolean`
- Default: `false`
- Options: `false`, `true`
- Categories: `FGA`, `Feature`
- Effective versions: `1.21.1`, `1.21.3`, `1.21.4`, `1.21.5`, `1.21.8`, `1.21.10`, `1.21.11`

### Wood Stonecutting Recipes(woodStonecuttingRecipes)

Allows wood products to be crafted in the stonecutter

From Minecraft `1.21.9`, 1 matching stripped log, stripped stem, or block of stripped bamboo yields 1 shelf, with poplar products available from `26.3`

Changing this rule closes open stonecutter menus and returns their inputs to refresh recipes and clear stale output previews

- Type: `Boolean`
- Default: `false`
- Options: `false`, `true`
- Categories: `FGA`, `Feature`
- Effective versions: `1.21.1`, `1.21.3`, `1.21.4`, `1.21.5`, `1.21.8`, `1.21.10`, `1.21.11`, `26.1.2`, `26.2`, `26.3`

### Light Source Stonecutting Recipes(lightSourceStonecuttingRecipes)

Allows beacons, glowstone, jack-o-lanterns, sea lanterns, frog lights, end rods, torches, candles, and other light-emitting blocks to be placed in the stonecutter and cut into `minecraft:light` blocks with light levels 1 through 15, producing 4 each time; `1.21.9+` also supports copper torches and all oxidized and waxed copper lantern variants<br>
`minecraft:light` blocks of any light level can also be converted between each other at a one-to-one rate

Changing this rule closes open stonecutter menus and returns their inputs to refresh recipes and clear stale output previews

- Type: `Boolean`
- Default: `false`
- Options: `false`, `true`
- Categories: `FGA`, `Feature`
- Effective versions: `1.21.1`, `1.21.3`, `1.21.4`, `1.21.5`, `1.21.8`, `1.21.10`, `1.21.11`, `26.1.2`, `26.2`, `26.3`

### Breakable Light Blocks(lightBlockBreakable)

Survival players holding a light block can break light blocks<br>
The client must have FGA installed to start survival breaking

- Type: `Enum`
- Default: `false`
- Options: `false`, `true`, `onlyholding`
- Categories: `FGA`, `Feature`
- Effective versions: `1.21.1`, `26.3`

### Player Load Distance(playerLoadDistance) · [Related command](commands_en.md#cmd-player-load-distance)

Controls per-player chunk sending and tracking distance without changing simulation distance<br>`false`: disables the commands and leaves vanilla view distance alone, cleaning up applied FGA overrides only when switching from enabled to disabled<br>`true`: allows all players<br>`ops`: requires OP level 2 or higher<br>`0-4`: sets the minimum command permission level<br>Use `/playerLoadDistance help` for command help; append `persistent` to save across restarts<br>A non-op player's setting only affects their own chunk loading and no longer raises the server-wide view distance; raising the global view distance requires an operator<br>`-1` weakly loads only the center chunk, `0` strongly loads the center and keeps a 3x3 weak-loading area, `1-32` sets the chunk radius, and `none` removes the player loading view

- Type: `Permission string`
- Default: `false`
- Options: `false`, `true`, `ops`, `0-4`
- Categories: `FGA`, `Feature`, `Command`
- Effective versions: `1.21.1`

### Map Load Command Permission(mapLoadCommandPermission) · [Related command](commands_en.md#cmd-map-load)

Controls access to `/mapLoad` and `/fga mapLoad`<br>`false`: disables the commands<br>`true`: allows every player to use them<br>`ops`: requires OP level 2 or higher<br>`0-4`: sets the minimum command permission level

- Type: `Permission string`
- Default: `ops`
- Options: `false`, `true`, `ops`, `0-4`
- Categories: `FGA`, `Feature`, `Command`
- Effective versions: `1.21+`
- Client requirements: None (server-side only)
- Relations to other rules: None

### Food Clear Command Permission(foodCommandPermission) · [Related command](commands_en.md#cmd-food)

Controls access to `/food clear` and `/fga food clear`<br>`false`: disables the commands<br>`true`: allows all players to clear their own or specified players' food and saturation<br>`onlyself`: non-OP players can clear only themselves, while OPs can target players<br>`ops`: requires OP level 2 or higher<br>`0-4`: sets the minimum permission level

- Type: `Permission string`
- Default: `ops`
- Options: `false`, `true`, `onlyself`, `ops`, `0-4`
- Categories: `FGA`, `Feature`, `Command`
- Effective versions: `1.21.1`, `1.21.3`, `1.21.4`, `1.21.5`, `1.21.8`, `1.21.10`, `1.21.11`, `26.1.2`, `26.2`, `26.3`
- Client requirements: None (server-side only)
- Relations to other rules: None

### Trial Spawner Equivalent Players(trialSpawnerPlayerMultiplier)

Counts each matching trial participant as the configured number of players, affecting only trial spawning and reward scale<br>The multiplier fully applies to mob spawning, but reward ejection is capped at 64 copies per player per settlement to avoid dropping tens of thousands of items at once<br>Range 1-10000, default 100; setting it to 1 keeps the scale of one vanilla player

- Type: `Integer`
- Default: `100`
- Options: `1-10000`
- Categories: `FGA`, `Feature`, `Command`
- Effective versions: `1.21+`

### Trial Spawner Player Filter(trialSpawnerPlayerFilter)

Selects which players trigger the equivalent-player multiplier: `false`, `true`, `bot_`, or a custom name prefix<br>`false`: disables the multiplier<br>`true`: matches all players<br>Other values match a case-sensitive name prefix

- Type: `String`
- Default: `false`
- Options: `false`, `true`, `bot_`, `custom prefix`
- Categories: `FGA`, `Feature`, `Command`
- Effective versions: `1.21+`

### Trial Stop Command Permission(trialStopCommandPermission) · [Related command](commands_en.md#cmd-trial-stop)

Enables and controls `/trialStop` and `/fga trialStop` stop-and-refresh commands<br>`false`: disables the command<br>`true`: allows all players<br>`ops`: requires OP level 2 or higher<br>`0-4`: sets the minimum permission level; the command handles only trial spawners in loaded chunks and supports reward modes `none`, `reward`, and `fast`

- Type: `Permission string`
- Default: `false`
- Options: `false`, `true`, `ops`, `0-4`
- Categories: `FGA`, `Feature`, `Command`
- Effective versions: `1.21+`

## Fake-player item sorting, Minecraft 1.21+

### Fake Player Item Sorting(fakePlayerItemSort) · [Related command](commands_en.md#cmd-fake-player-item-sort)

Enables fake-player item sorting. On Minecraft 26.3, use `/fga playersort` for first-run setup and sorter management; older versions continue to use `/fakePlayerItemSort`

- Type: `Boolean`
- Default: `false`
- Options: `false`, `true`
- Categories: `FGA`, `Feature`, `Command`
- Effective versions: `1.21+`

Sorter settings are stored in `world/config/carpetfgaaddition/fake-player-item-sort.json`. `summon` uses online Carpet fake players; `quickopen` reads and writes offline playerdata directly. On 26.3, first enablement displays a bilingual setup wizard. Legacy `fakePlayerItemSort*` Carpet settings are migrated to the JSON file on first load and are no longer registered as rules.

## Configuration files


## Player, Vehicle and World Rules

### abnormalDisconnectNotice

Announces identifiable real-player timeouts or connection errors; true broadcasts to chat, console logs only, false disables extra notices; ordinary EOF is not classified as abnormal

- Default: `false`
- Options: `false / true / console`
- Categories: `FGA`, `FEATURE`
- Effective versions: `1.21.1`, `1.21.3`, `1.21.4`, `1.21.5`, `1.21.8`, `1.21.10`, `1.21.11`, `26.1.2`, `26.2`, `26.3`
- Installation: server-side FGA only; see the validation guide for in-game checks

### vehicleJump

The first player passenger can jump with a boat or rideable minecart; requires ground or the water surface for boats, ground or rails for carts, with a cooldown and no midair jumps

- Default: `false`
- Options: `false / true`
- Categories: `FGA`, `FEATURE`
- Effective versions: `1.21.1`, `1.21.3`, `1.21.4`, `1.21.5`, `1.21.8`, `1.21.10`, `1.21.11`, `26.1.2`, `26.2`, `26.3`
- Installation: server-side FGA only; see the validation guide for in-game checks

### doubleBarrelCapacity

Snapshots 54-slot barrel capacity on server startup; enabling and disabling require restart and carpet setDefault; active TIS largeBarrel owns expansion; disabled barrels with overflow stay at 54 slots for the current load lifetime; emptied overflow returns to 27 slots after restart or chunk reload

- Default: `false`
- Options: `false / true`
- Categories: `FGA`, `FEATURE`
- Effective versions: `1.21.1`, `1.21.3`, `1.21.4`, `1.21.5`, `1.21.8`, `1.21.10`, `1.21.11`, `26.1.2`, `26.2`, `26.3`
- Installation: server-side FGA only; see the validation guide for in-game checks

Keep TIS largeBarrel fixed after the startup check and restart to change barrel settings; restarting does not empty overflow, which must be removed before uninstalling the mods

### playerVehicleCapacity

Sets total passenger capacity on boats including chest boats and rideable minecarts; only players gain extra seats; presets 4 and 8 or a custom positive integer; false keeps vanilla; the first passenger remains the driver; above 24 recommends vehicleNoCramming

- Default: `false`
- Options: `false / 4 / 8 / custom positive integer`
- Categories: `FGA`, `FEATURE`
- Effective versions: `1.21.1`, `1.21.3`, `1.21.4`, `1.21.5`, `1.21.8`, `1.21.10`, `1.21.11`, `26.1.2`, `26.2`, `26.3`
- Installation: server-side FGA only; see the validation guide for in-game checks

Extra player passengers use vanilla attachment positions and may share a seat; non-player capacity is not expanded

### vehicleNoCramming

Prevents entity cramming damage to living passengers of boats including chest boats and rideable minecarts; other damage remains vanilla

- Default: `false`
- Options: `false / true`
- Categories: `FGA`, `FEATURE`
- Effective versions: `1.21.1`, `1.21.3`, `1.21.4`, `1.21.5`, `1.21.8`, `1.21.10`, `1.21.11`, `26.1.2`, `26.2`, `26.3`
- Installation: server-side FGA only; see the validation guide for in-game checks

### iceFormationChances

For natural water freezing and chunk-generation freezing, accepts packed-ice percentage,blue-ice percentage as two integers from 0 to 100 whose sum is at most 100; the remainder is regular ice; false keeps vanilla; existing ice and placed blocks are unchanged

- Default: `false`
- Options: `false / 0,0 / 30,10`
- Categories: `FGA`, `FEATURE`
- Effective versions: `1.21.1`, `1.21.3`, `1.21.4`, `1.21.5`, `1.21.8`, `1.21.10`, `1.21.11`, `26.1.2`, `26.2`, `26.3`
- Installation: server-side FGA only; see the validation guide for in-game checks

### fastEating

Players eat and drink in at most 8 ticks; already faster consumables are not slowed; hunger checks and item effects remain vanilla; other use actions such as bows and shields are unchanged

- Default: `false`
- Options: `false / true`
- Categories: `FGA`, `FEATURE`
- Effective versions: `1.21.1`, `1.21.3`, `1.21.4`, `1.21.5`, `1.21.8`, `1.21.10`, `1.21.11`, `26.1.2`, `26.2`, `26.3`
- Installation: server-side FGA only; see the validation guide for in-game checks

### noSnowAccumulation

Prevents weather-driven snow layers and increases, and naturally generated snow layers in new chunks; existing snow, player placement and snow golems remain unchanged; weather and freezing are preserved

- Default: `false`
- Options: `false / true`
- Categories: `FGA`, `FEATURE`
- Effective versions: `1.21.1`, `1.21.3`, `1.21.4`, `1.21.5`, `1.21.8`, `1.21.10`, `1.21.11`, `26.1.2`, `26.2`, `26.3`
- Installation: server-side FGA only; see the validation guide for in-game checks

### flatBedrock

Applies only during new or explicitly regenerated normal noise terrain; true keeps 1 layer, custom values allow 1 to 5 layers; replaces excess Overworld floor bedrock with deepslate and Nether floor and roof bedrock with netherrack; existing chunks are unchanged and void generation stays empty

- Default: `false`
- Options: `false / true / 1–5`
- Categories: `FGA`, `FEATURE`
- Effective versions: `1.21.1`, `1.21.3`, `1.21.4`, `1.21.5`, `1.21.8`, `1.21.10`, `1.21.11`, `26.1.2`, `26.2`, `26.3`
- Installation: server-side FGA only; see the validation guide for in-game checks

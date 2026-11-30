# CNMod_v1

A client-side Fabric mod for Hypixel SkyBlock. It runs only on the player's client; it must not require anything on the server. This file gives Claude the context needed to work on it.

## Standing instruction

Whenever you add something to the mod that requires context to understand (a new system, a non-obvious design decision, a custom registry, a mixin and why it exists, a naming convention, a gotcha), add a note about it to this file in the relevant section, in the same change. Keep notes short and explain the "why", not just the "what".

## Current state

The project is still the Fabric example template plus the first real feature: the etherwarp route planner with its settings screen, key bindings and in-world overlay (see "Mod features and design notes"). The pure logic (planner, overlay geometry, blocklist, route shifting, obstacle check) is tested with plain `javac`. The mod compiled in CI on commit `e1e2d45` (the user's `fix` commits). `/cnm auto` and everything after it was only compiled against hand-written stubs and tested with `javac` until the user's own build says otherwise. Claude has never run the mod in the game, so behaviour in game is only as verified as the user's own testing; Claude's workspace cannot download Gradle, so Claude cannot build or run it. Placeholders that should be renamed when the real mod takes shape:

- Mod ID `template-mod` (in `settings.gradle.kts`, `build.gradle.kts`, `fabric.mod.json`, `TemplateMod.MOD_ID`, the mixin config file names and the `assets/template-mod/` folder)
- Java package `com.example` and Gradle `group=com.example`
- Classes `TemplateMod` and `TemplateModClient`
- `ExampleMixin` and `ExampleClientMixin` (sample mixins; delete or replace)
- Name, description, authors and contact links in `fabric.mod.json`

If the mod ID is renamed, it must change everywhere in the list above at once, or the mod will fail to load.

## Tech stack

- Loader: Fabric (loader `0.20.1`), with Fabric API `0.161.0+26.2`
- Minecraft `26.2`
- Java 25 (compile target and `fabric.mod.json` requirement)
- Build: Gradle (use the wrapper `./gradlew`) with the Fabric Loom plugin (`net.fabricmc.fabric-loom`, version `1.19-SNAPSHOT`)
- All versions live in `gradle.properties`. Change them there, not in `build.gradle.kts`. Check https://fabricmc.net/develop for matching versions when upgrading Minecraft.

## Commands

- Build: `./gradlew build` (output jars go to `build/libs/`)
- Run the client: `./gradlew runClient`
- Run a dev server: `./gradlew runServer`

CI (`.github/workflows/build.yml`) runs `./gradlew build` on every push and pull request using JDK 25.

## Project layout

The project uses split environment source sets, so code is divided by where it runs:

- `src/main/java/` : common code, loaded on both client and dedicated server. Entrypoint: `com.example.TemplateMod` (`ModInitializer`).
- `src/client/java/` : client-only code (rendering, screens, key bindings). Entrypoint: `com.example.client.TemplateModClient` (`ClientModInitializer`). Never reference client classes from `src/main`, or dedicated servers will crash.
- `src/main/resources/` : `fabric.mod.json` (mod metadata and entrypoints), the common mixin config, and assets under `assets/<mod-id>/`.
- `src/client/resources/` : the client mixin config.

## Conventions

- Mixins: each mixin class must be listed in its config JSON (`<mod-id>.mixins.json` for common, `<mod-id>.client.mixins.json` for client-only). Configs use `defaultRequire: 1`, so an injection that fails to apply crashes at startup rather than silently doing nothing.
- Use `TemplateMod.id("path")` to build namespaced identifiers (`net.minecraft.resources.Identifier`) for this mod.
- Use `TemplateMod.LOGGER` for logging.
- Prefer Fabric API hooks and events over mixins where one exists. The one mixin the mod needs is `EntityTurnMixin` (see "Camera lock"); `ExampleClientMixin` is still the template sample.
- 26.2 names that were wrong in Claude's first drafts and fixed by compiling: chat messages are `Minecraft.getInstance().gui.hud.getChat().addPlayerMessage(message, null, null)` (there is no `gui.getChat()`), and a key mapping is rebound with `mapping.setKey(key)` (not `options.setKey`).

- Anything experimental is marked with the word `TEMPORARY` in a comment or Javadoc so it can be found (search for `TEMPORARY`) and deleted later.
- Minecraft 26.2 API names differ from older tutorials. Confirmed from the Fabric docs: client commands use `ClientCommands.literal(...)` (not `ClientCommandManager`), and screens are opened with `Minecraft.getInstance().gui.setScreen(...)`. Check https://docs.fabricmc.net/26.2/ before assuming a name from memory.
- The Claude cloud workspace cannot download Gradle (`services.gradle.org` is blocked), so code written there cannot be compiled. Compile errors may only show up in CI or locally; build locally with `./gradlew build` after changes made there. A cheap partial check that does work there: compile all the mod code against small hand-written stub classes for the Minecraft and Fabric types used (catches typos, missing imports and wrong calls between the mod's own classes, but cannot prove the real API names are right).
- EVERY function the player can trigger (a command, an action, a toggle) must be registered with `CnmFunctions.register(id, label, action)` so it gets a key binding in the settings screen, and its id must be added to `src/client/resources/assets/template-mod/lang/en_us.json` as `key.template-mod.<id>`. The settings screen lists whatever is registered, so nothing else is needed for the binding row.
- Chat hook: Fabric's message events only fire for messages that arrive from the server, NOT for lines another mod writes straight into the chat. So reading chat is done by `mixin/ChatComponentMixin`, which lives in its own config `template-mod.chat.mixins.json` (listed in `fabric.mod.json`, client only) with `required: false` and `require = 0`. Reason: its target method names could not be confirmed against the 26.2 sources, and a wrong name must not crash the game (the template's other configs use `defaultRequire: 1`, which does crash). If the hook is silently dead, `/cnm auto` says no chat message has reached it.
- Keep source files ASCII-only: write non-ASCII characters as unicode escapes (for example `\u00a7`, `\u00bb`). The Windows default encoding would otherwise misread them. Check with `javac -encoding US-ASCII`.
- Anything that changes what the overlay shows does so by changing `RouteState` (or the state of a future feature); the overlay rebuilds itself when that state changes.

## Mod features and design notes

### Settings screen and key bindings (`src/client/java/com/example/client/settings/`)

- `/cnm` (and `/CNM`; Brigadier literals are case-sensitive, so both are registered) with nothing after it opens `SettingsScreen`. It is a client-side command: handled locally, never sent to the server. (This replaced the earlier TEMPORARY test screen, which was deleted.)
- `CnmFunctions` is the registry of everything the player can trigger. `register(id, label, action)` creates a normal Minecraft `KeyMapping` (so it also shows in Options > Controls and is saved in options.txt by the game), starts unbound, and `init()` runs the action each tick the key was pressed.
- `SettingsScreen` shows one button per registered function; click it, then press a key. Escape cancels, Delete or Backspace unbinds. A key already used by another mod function is refused (`CnmFunctions.findOtherUsing`), so two functions cannot share a key from here. If a clash exists anyway (changed in Options > Controls) the row shows `[CONFLICT]`. Only keyboard keys can be bound, not mouse buttons.
- `SettingsCommand` opens the screen on the next client tick, not inside the command callback. Reason: running a command closes the chat screen right afterwards, which would close a screen opened from within the callback. It also registers the "Open settings" function.
- Interpretation note: the player asked that "two binds are the same" be handled; this was read as "never allow two functions to have the same key". If they meant something else, ask.

### Route overlay (`src/client/java/com/example/client/overlay/`)

What is drawn (client side only, through walls): a green outline on point A and a red one on point B as soon as each is set; after `/cnm plan`, yellow outlines on the blocks to place (the nodes between A and B) and one cyan line per warp showing the real line of sight (from the eye, standing on a node, along the fixed view angle to where the ray enters the next node; the lines tilt slightly down, see the geometry notes below). Jungle temple waypoints get magenta outlines (see "Jungle temple waypoints"). Only the fewest-hops plan is drawn, not the alternative.

- `WireModel` and `OverlayGeometry`: pure geometry, no Minecraft imports, tested by `dev/OverlayCheck.java`. A "wire" is a thin solid prism built from quads, and every quad is written in both windings so it shows whichever way the pipeline culls. Reason: the filled-quad pipeline is the only world-drawing path confirmed from the Fabric 26.2 docs (a line pipeline would need uniforms the docs do not cover).
- `OverlayRenderer`: the Minecraft side. Follows the Fabric 26.2 docs page "Rendering in the World": a custom `RenderPipeline` based on `RenderPipelines.DEBUG_FILLED_SNIPPET` with the depth state removed (so it shows through walls), a `StagedVertexBuffer`, and two phases: `LevelExtractionEvents.END_EXTRACTION` copies `RouteState` into an immutable vertex array (rebuilt only when the points or plans change), `LevelRenderEvents.AFTER_TRANSLUCENT_TERRAIN` writes it into the buffer and draws it.
- Deviation from the docs: the docs free the buffer from a mixin on `GameRenderer#close`. Here it is freed from `ClientLifecycleEvents.CLIENT_STOPPING`, which needs no mixin. If the buffer ever shows up as leaked at shutdown, switch to the docs' mixin.
- `MAX_VERTICES` (30 000) is a guess at what the fixed-size staged buffer can hold (`RenderType.SMALL_BUFFER_SIZE`); a normal route needs under 10 000. If the overlay disappears for very long routes, look there.
- Block outlines are slightly larger than the block and 0.06 thick in total, so they never z-fight with the block faces.

### Etherwarp route planner (`src/client/java/com/example/client/etherwarp/`)

Purpose: the player does Crystal Hollows nucleus runs and wants to cross long distances with as few etherwarps as possible while holding ONE fixed view angle (no rotating between warps). The mod tells them which blocks to stand on and which yaw and pitch to hold. Hypixel rule: the mod must stay an overlay or chat helper that the player acts on. It must never place blocks, rotate the view, warp or otherwise automate anything (that gets players banned).

Player's rules for the planner (do not change without asking):
- The player is always sneaking when etherwarping, so the eye height is the SNEAKING eye height.
- The player always stands at the centre of a block (as after an etherwarp).
- The real maximum etherwarp distance is 61. The planner uses 60 (`MAX_RANGE`) on purpose as a safety margin; no hop may exceed it.
- Mining is cheap for the player (hundreds of blocks in seconds), so do NOT optimise routes for fewer blocks to mine.

Files:
- `Pos`, `EtherwarpPlan`, `EtherwarpConstants`: plain data and tunable numbers. `Pos`, `EtherwarpPlan`, `EtherwarpConstants` and `EtherwarpPlanner` have no Minecraft imports, so they can be compiled and tested with plain `javac`. The other classes in the package (`RouteActions`, `EtherwarpCommands`, `EtherwarpFunctions`) talk to Minecraft.
- `EtherwarpPlanner`: the maths (see below). `plans(a, b)` returns the fewest-hops plan, then the best plan with more hops.
- `RouteActions`: everything the planner can do (set a point, plan, clear). Chat commands and key bindings both call these, so they behave identically. Each action takes a feedback callback: commands pass their command source, key bindings pass `RouteActions::chat`.
- `EtherwarpCommands`: the chat subcommands, merged into the same `/CNM` and `/cnm` literal that `SettingsCommand` registers (Brigadier merges same-named literals).
- `EtherwarpFunctions`: registers the planner's functions with `CnmFunctions` so each gets a key binding in the settings screen. Add every new planner function here.
- `RouteState`: the current points and plans. The overlay reads from here.

Commands (each also exists as a bindable function, see the settings screen): `/cnm a` and `/cnm b` set the end blocks (looked-at block up to 300 blocks away, `here` = block under your feet, or `x y z`); `/cnm plan` plans on a background thread and prints the result to chat; `/cnm clear` resets the current route (A, B and plan). Setting a point clears the old plan, so the yellow nodes and the lines disappear until `/cnm plan` is run again. More commands are described in the sections below: `/cnm save`, `/cnm CLEAR`, `/cnm unlock`, `/cnm jungle`, `/cnm jungle off`, `/cnm auto`, `/cnm auto off`.

How the geometry works (the non-obvious part):
- An etherwarp casts a ray from the eye along the view direction; the first solid block it enters (within range) is the target; the player lands at the centre of the top of that block. The eye is then `1 + SNEAK_EYE_HEIGHT` above the node's bottom face.
- Because every warp lands the eye about 2 blocks above where the ray hit, a fixed view angle gains height on every hop. After n hops the ideal aim is the direction of `(dx, dy - n * (0.5 + SNEAK_EYE_HEIGHT), dz)`. So the pitch to hold is NOT "from A towards B": it tilts further down the more hops there are (e.g. 300 blocks flat is about 1.9 degrees down).
- The nodes do not need to be on one exact line. The ray crosses many blocks and any of them can be the node, so for each hop the planner chooses among them. `EtherwarpPlanner` runs a layer-by-layer search over blocks near the line from A to B, for every view angle on a 0.1 degree grid around the ideal one (0.1 because the F3 screen shows one decimal). It prefers routes whose rays pass near block centres (most forgiving to aim).
- A ray aimed steeply downward passes through the block the player stands on and hits it first. The search stops a ray at the standing block, so near-vertical descents correctly have no plan (about 72 degrees pitch is the limit). This was a real bug caught by the independent test.
- `toleranceDegrees` is a conservative estimate of how far the aim may be off. Below `COMFORTABLE_TOLERANCE_DEGREES` (0.15) the command warns and prints the extra-hop alternative. Some geometries are inherently fragile (e.g. a 300 blocks diagonal with +30 up, or a (-350, 250) offset gives tolerance near 0): shifting an end block by a block or two usually helps.
- The plan assumes the corridor is cleared. It does not look at the world. `corridor` lists blocks that must be air (the rays plus two blocks of headroom over every node).

Unverified assumptions (check in game, change in `EtherwarpConstants`):
- `SNEAK_EYE_HEIGHT = 1.54` is the 1.8.9 sneaking eye height (Hypixel's server is 1.8-based). Modern clients show about 1.27. If a hop lands on the wrong block, try 1.27 first.
- The range is measured from the eye to where the ray ENTERS the target block.
- The player lands at the block centre and the view angle is kept after the warp.
- The overlay drawing (`OverlayRenderer`) was written from a description of the Fabric docs page and compiles, but Claude has not seen it render. If the outlines do not show in game, look there first.

Not done yet:
- Drawing the blocks that must be cleared (`EtherwarpPlan.corridor`) in the overlay. The data exists but is only counted in the chat message.
- Live yaw/pitch HUD against the target angle (the aim sound is the current feedback).

### Saved routes and the aim sound (`SavedRoutes`, `AimSound`)

- `/cnm save` (also a bindable function) stores the planned route A, B, yaw, pitch and tolerance. Saving the same A to B again replaces the old entry. `/cnm CLEAR` (capital letters on purpose, Brigadier is case-sensitive, so it cannot be typed by accident) deletes ALL saved routes; it is deliberately NOT a key binding.
- Stored in `config/cnmod_routes.txt`, one route per line: `ax ay az bx by bz yaw pitch tolerance`. Plain text on purpose, so it can be edited by hand. Loaded at start-up, rewritten on every save and clear; unreadable lines are skipped with a warning.
- `/cnm showall` (`ShowAll`, bindable, `/cnm showall off` hides) draws every saved route and every finished auto route at once. Snapshot, not live: run it again to refresh; it is hidden by `/cnm clear` and a world change. Saved routes are planned again on a background thread because the file only keeps A, B and the angle, not the nodes the overlay needs (planning is deterministic, so it gives the same plan). It lives in `RouteState.showAll`, a separate list from `extras` so `AutoRoute` can keep replacing `extras` without touching it; a route with the same A and B as one already drawn is drawn once.
- `AimSound` plays a note block sound when the player stands on the start block of a saved route (or of the route being planned right now) and looks along its angle within its tolerance (at least 0.05 degrees, since F3 shows one decimal). It plays once; it re-arms only after the aim has left twice the tolerance, so mouse jitter at the edge does not retrigger it. The check uses the angle between the real view direction and the planned one, so it is right at steep pitches too.

### Camera lock (`RotationLock`, `mixin/EntityTurnMixin`)

- The aim sound only says "you are inside the tolerance window". The camera freeze (`RotationLock.engage`) comes at the BEST angle, not at the edge of the window (see "Why per mouse event" below). After the freeze the camera stops following the mouse until the player has moved more than 12 blocks (`RotationLock.AUTO_RELEASE_DISTANCE`, straight line from where it engaged; why: holding right click through the warp is not a new press, so it never released, the warp itself moves far more than 12), or until the next right click (the use key, which is also what fires the etherwarp), `/cnm unlock`, the "Unlock camera" key binding, or leaving the world. A right click already held when the lock engages does not release it; only a new press does.
- How: `EntityTurnMixin` cancels `Entity.turn(yRot, xRot)` (what mouse look calls) at HEAD, only for the local player and only while locked. Nothing rotates the camera or snaps it to an angle; it just stops moving. Reason it exists: the angle has a tolerance of often under 0.2 degrees, and drifting during the warp ruins it.
- The "Camera lock" ON/OFF setting (`CnmSettings`, a button at the top of the settings screen, also the bindable "Camera lock on/off" function) is stored in `config/cnmod_settings.txt` (`camera_lock=on|off`, default on). When off, `RotationLock.engage` does nothing and `shouldSwallowTurn` never swallows, so the aim sound still plays but the camera is never frozen; turning it off while frozen releases at once. It is a setting because the lock is the part with ban risk (see below), so it must be easy to switch off.
- Caution (raised with the user, who kept it): this goes further than the "overlay only, no automation" rule set for the mod. It takes control of the camera at the moment the aim is right, which is close to aim assist, and Hypixel could treat it as one. Claude does not know Hypixel's stance. The aim sound and the overlay are information only; the lock is the part with ban risk. If this is ever questioned, `RotationLock.register()` and the mixin entry in `template-mod.client.mixins.json` are the two places to remove it (and `AimSound` calls `RotationLock.engage`).
- Why per mouse event: the first version engaged the lock from the 20 Hz game tick the moment the aim entered the window. That locked too early (at the edge of the window, up to the whole tolerance off-centre) or too late (the mouse crosses the window between two ticks). Now `EntityTurnMixin` asks `RotationLock.shouldSwallowTurn` for EVERY mouse event; `AimMath.atBestAngle` says to freeze when the camera is inside a target's tolerance and this movement would take it FARTHER from the target, i.e. at the closest point of the sweep. If the mouse simply stops inside the window, the tick check in `AimSound` freezes it there. `lockArmed` makes the freeze happen once until the aim has left twice the tolerance (same re-arm rule as the sound). `AimMath.MOUSE_DEGREES_PER_UNIT` (0.15) is vanilla's constant in `Entity.turn`, assumed unchanged in 26.2; only the sign of the change matters for the decision, so a wrong value would not break it. `dev/AimCheck.java` tests the maths.
- Caution, same as above: freezing at the exact best angle is a little more like aim assist than freezing anywhere in the window. Keep that in mind if Hypixel's stance is ever checked.

### Metal Detector alert (`ToolAlert`, `ToolTracker`, `ToolMessages`, `ChatEvents`)

- Always on, no command and no key binding on purpose (nothing for the player to trigger, so the "every function needs a binding" rule does not apply). Reads the chat lines `You found Scavenged <Name> with your Metal Detector!`; when 4 DIFFERENT tools have been found it shows a big green "All tools" in the upper middle of the screen for 1 second (real time, 15x text size; both are constants in `ToolAlert`) and plays the amethyst break sound, then counting starts over. The same tool twice never counts twice (the player said duplicates cannot happen; if one does arrive it is ignored). Counting also resets when the world changes.
- `ToolMessages.parse` only accepts lines that START with `You found Scavenged`, so a player's chat line (always prefixed with a name or rank) cannot fake it. `ToolTracker` is pure logic, tested by `dev/ToolCheck.java`.
- `ChatEvents` is the single receiver of the chat hook: `ChatComponentMixin` calls `ChatEvents.dispatch`, and each feature (`AutoRoute`, `ToolAlert`) registers a listener. Reason: the mixin should not have to know every feature. Add new chat readers through `ChatEvents.register`, not in the mixin.
- Drawing: `HudElementRegistry.attachElementAfter(VanillaHudElements.CHAT, ...)` with a `GuiGraphicsExtractor` callback (Fabric 26.2 docs "Rendering in the HUD"); the text is scaled 5x with `graphics.pose()` push/translate/scale/pop. NOT verified against the real 26.2 API: the import packages of `HudElementRegistry`, `VanillaHudElements`, `GuiGraphicsExtractor`, `DeltaTracker`, the `pose()` matrix methods, `client.getWindow().getGuiScaledWidth()` and `SoundEvents.AMETHYST_BLOCK_BREAK` were written from the docs text and memory (the docs page lists no imports). First place to look if the build fails.
- Not verified in game: that the chat hook sees these lines (same hook as /cnm auto) and the exact wording.

### Obstacle check and route search (`RouteSearch`, `RouteObstacles`, `ShiftCandidates`, `UnbreakableBlocks`)

- Purpose: a line of sight through glass, prismarine, dirt-family or wood blocks cannot be mined quickly, so such a route is useless. After `/cnm plan` the planned line of sight is checked against the loaded world.
- `UnbreakableBlocks.matches(registry name)` decides what counts: every glass block, every prismarine block, anything with `dirt` in the name plus `grass_block`, `podzol`, `mycelium`, and all wood products (logs, wood, planks, slabs, stairs, fences, gates, doors, trapdoors, signs, buttons, pressure plates, stripped versions, nether stems and hyphae, bamboo block and mosaic). Every block whose name ends in `_leaves` also counts (the player asked for all leaves; azalea and mangrove included), and so does everything with `sandstone` in the name (plain, chiseled, cut, smooth, red, and their slabs, stairs and walls; plain `sand` does not). Saplings and the bamboo plant do NOT count. Edit the lists there to change it.
- `RouteObstacles.find(plan, isObstacle)` walks every warp's line (same line the overlay draws) in 0.05 block steps and reports obstacle blocks within 0.1 blocks of it, so a grazing ray is caught. The plan's own nodes are never reported, but the two blocks ABOVE every node (start and end too) are checked, since the player stands there (the node block itself may be unbreakable, per the player). It takes the obstacle test as a predicate so it has no Minecraft dependency.
- `RouteSearch.onPlanned` (game thread) decides what to do with the result: no obstacles: report normally; the fewest-warps plan is blocked but the extra-warp alternative is clear: show the alternative; every plan blocked: show the original, list up to three obstacles, then search. The search tries `ShiftCandidates` one after another (each planning run is on a background thread): for 5, 10, ... 30 blocks it moves A alone, then B alone, then both together, in the four directions +x, +z, -x, -z; heights never change. The first clear one replaces A and B (the chat says so and what they were). The search stops by itself if the player changes or clears A or B or starts a new plan (`generation` counter).
- A block in an unloaded chunk counts as an obstacle: a route is never called clear on terrain the game has not loaded. Plan after the area around the route has loaded.

### Jungle temple waypoints (`JungleWaypoints`)

- The Crystal Hollows jungle temple is in a different place in every lobby, so the waypoints (from a Skyblocker "Temple" list: Fishing rod, Etherwarp, Edge, Armadillo shute) are stored as offsets from the Left guardian. `/cnm jungle` (or the key binding) while standing on the Left guardian's block makes that block the origin, prints each waypoint's coordinates and draws a magenta outline on each. `/cnm jungle off` hides them. They are hidden automatically when the world changes (a new lobby), so an old origin is never trusted.
- `JungleWaypoints.shown` is read by the overlay; it is replaced as a whole, never changed in place, so the overlay can compare by identity.

### Auto route (`/cnm auto`: `AutoRoute`, `AutoJobs`, `ScanMessages`, `JungleTemple`, `AutoCandidates`, `AutoPick`, `ChatEvents`, `mixin/ChatComponentMixin`)

- Purpose: set A and B without selecting any block. A second mod (Odin, a structure scanner) writes `Odin >> Temple found at 218, 116, 307` (also `King`, `Queen`, `City`, `Bal`) into the chat; structures are in a different place in every Crystal Hollows lobby, but the distances between the scanner's coordinates and each route's end block are always the same. Other scanner lines are ignored silently.
- `/cnm auto` (and the "Auto route (scanner structures)" key binding) turns it on; `/cnm auto off` (and its binding) turns it off, stops the running search and empties the queue. While on, a scanner message queues a job by itself. The coordinates are remembered per structure for the current world even while off, so `/cnm auto` right after the messages works; memory and finished routes are dropped when the world changes (a new lobby).
- `ScanMessages.parse` accepts only lines that START with `Odin` followed by a separator, then `<name> found at x, y, z`. Reason for the anchor: other players can type anything in chat, and a line such as `[MVP+] Bob: Temple found at 1, 2, 3` must not be able to move the player's route. If the scanner's wording ever changes, this one regex is the place to fix.
- The Crystal Hollows has four quadrants around the middle (513, 513). Each has a start block (measured by the player), and the search for A always moves AWAY from the middle and never down in y: north-west (jungle temple) 461 123 457, x and z lower; north-east 560 120 459 is MANUAL (the player says its structure is too awkward, so there is no job); south-west (goblin holdout) 462 121 563, x lower and z higher; south-east (precursor city) 560 120 563, x and z higher. The start blocks are ABSOLUTE coordinates, not relative to the structures (an interpretation of the player's words). Fine grid near the start (steps of 4, 24 blocks sideways, up to +8 in y) plus a coarse one (steps of 8, 128 blocks, up to +24): 1271 blocks, nearest first. The first narrow search found nothing in a real jungle lobby, so the player told us to search as widely as needed.
- `AutoJobs` (pure, `dev/AutoJobsCheck.java`) builds one `Job` per route: start blocks (A candidates) and end groups (B candidates, each with how many start blocks to try for it). The search tries every start block with the preferred B before it tries any other B.
  - Temple: Left guardian = scanner + (33, -2, -20) (three lobbies; two agree, the first, 500 112 294 -> 513 116 353, was wrong per the player), B = Fishing rod = guardian + (2, 35, 63) = scanner + (35, 33, 43). B may move at most 2 in every axis, only when A alone found nothing (124 variants, 40 start blocks each).
  - Goblin king (south-west, first leg): B = scanner + (13, -1, 1) (one lobby: 294 119 563 -> 307 118 564). B may move +-3 in x and z and up to 1 up in y, never down (the player's words "+-3 i x och z, och +1 i y", read as up to +1; 97 variants, 40 start blocks each).
  - Goblin queen (south-west, second leg, needs the King scan too): A is around one of THREE bases 13 blocks east, south or west of the KING's scanner point (never north: that side is bad to traverse from), one block higher; the base nearest to the queen is tried first (east in the measured lobby). Around each base A may vary +-3 in x and z and up to +8 in y (never below the base). The player confirmed that the +-3 may reach a little north of the king on the east and west bases (only the NORTH base itself is never used), so each base has 441 start blocks (1323 in all). B is the nearest to the king of the six candidates. They are measured from the CENTRE of the four cauldrons around the queen (`QueenCentre`, pure, 6 apart in a square): (18,4,4), (18,4,-5), (4,5,-19), (-5,5,-19), (-19,5,5), (-19,5,-4). Why not the scanner point: Odin reports ONE of the four identical cauldrons and a different one in different lobbies (lobby 3, scanner 453 117 681, was exactly (+6,0,-6) off lobbies 1 and 2). `AutoRoute.queenJob` looks for the square in the loaded world (nearest to the scanner, y = the scanner's); if it is not found (chunks not loaded) it falls back to scanner + (-3,0,3), the corner the first two lobbies had, and says so in chat. Verified against lobby 3's six points; if no route is found with it (every start block tried) the next nearest is tried. The queen job waits until both scans are known. An earlier version used rings of radius 11 to 31 around the king; the player replaced that with the three bases at 13.
  - Bal (the boss, can spawn in ANY quadrant): B = scanner + (4, 35, 26) (one lobby: scanner 702 45 748 -> B 706 80 774); B may be anywhere in a flat circle of radius 10 around that point, the y level NEVER changes (the player's rule; 317 blocks, the exact point first, then nearest first). A is exactly the start block of the quadrant the scanner point is in (`AutoJobs.quadrantStart`: west = x below 513, north = z below 513; a position exactly on 513 counts as east/south), with nothing searched around it (the player's wording: "let the quadrant's start point be block A"). If no route is found, the search simply ends; a wider A search could be added as a fallback. The north-east start 560 120 459 is only used by Bal, since the north-east structure itself is manual.
  - Precursor city (south-east): B = scanner + (16, 16, -10) from ONE lobby only (684 114 738 -> 700 130 728); the player said go ahead, but the offset is unconfirmed (the temple's first single measurement was wrong). B may move +-2 in x and z, up to 10 down and 30 up (in steps of 5, 224 variants, 10 start blocks each).
- Several scanner results can arrive in any order. Jobs run one at a time (planning is the heavy part), nearest end block to the player first: the area around the player is loaded, so its line of sight can be verified. Each (A, B) pair is planned on a background thread, then its line of sight is checked on the game thread with the same obstacle check as `/cnm plan` (`RouteObstacles`). Every plan is checked twice: STRICT (a block in an unloaded chunk is an obstacle, `RouteSearch.isObstacle`) and LENIENT (it is not, `isObstacleIgnoringUnloaded`). `AutoPick` stops at the first strict candidate with aim tolerance >= `COMFORTABLE_TOLERANCE_DEGREES` (0.15). Lenient is the fallback (the player was in a lobby where the temple area was not loaded): a comfortable lenient route is used, with a chat warning that part of the line is unverified, when no strict one is found within `VERIFY_EXTRA` (100) further tries. Preference: strict comfortable, lenient comfortable, strict tight, lenient tight.
- All finished routes are drawn AT THE SAME TIME. The first finished one is the main route (`RouteState.a/b/plans`, so `/cnm save`, the aim sound and the camera lock work for it), every later one goes into `RouteState.extras` (a list replaced as a whole). `OverlayRenderer` builds the main route plus all extras into one vertex array, and `AimSound` also counts extras whose A you are standing on (the lock and sound then work for them too). `/cnm save` still saves only the main route. A manual change of A or B, `/cnm plan`, `/cnm auto off` or a world change stops the search (`AutoRoute.cancel()`, called from `RouteActions`); `/cnm clear` also drops all finished routes (`AutoRoute.forget()`).
- Lag: planning runs in `AutoRoute.PLAN_POOL` (half the cores, lowest priority threads), NOT the common pool. Why: the planner's parallel stream otherwise takes every core at normal priority for minutes and the game's render thread has to compete (the player reported heavy lag); the cost is a slower search. A parallel stream started from a worker of that pool stays in it (checked). Before planning a pair, `cannotWork` skips it if the two blocks above A or B are unbreakable (`RouteObstacles.headroomBlocked`, lenient test, cached per job), since every plan has A and B as nodes and would fail the same check anyway; planning takes seconds, the check is instant.
- To add another structure: add a builder to `AutoJobs` (offsets, start block and directions, B candidates), accept its scanner name in `AutoRoute.SUPPORTED` and `scheduleFor`, and add a check to `dev/AutoJobsCheck.java`.
- Not verified in game: that Odin's lines reach `ChatComponentMixin` (`addClientSystemMessage` is confirmed to be what replaced `addMessage` in 26.1+; `addServerSystemMessage` is inferred), the exact wording of the scanner lines, and the city offset (one lobby).

Testing the planner and the overlay geometry (no Minecraft needed, works even where Gradle cannot download):
```
mkdir -p /tmp/out
javac -encoding US-ASCII -d /tmp/out src/client/java/com/example/client/etherwarp/{Pos,EtherwarpConstants,EtherwarpPlan,EtherwarpPlanner,RouteObstacles,ShiftCandidates,UnbreakableBlocks,ScanMessages,AutoCandidates,JungleTemple,AutoPick,AimMath,ToolMessages,ToolTracker,AutoJobs,QueenCentre}.java src/client/java/com/example/client/overlay/{WireModel,OverlayGeometry}.java dev/PlannerCheck.java dev/OverlayCheck.java dev/RouteLogicCheck.java dev/AutoCheck.java dev/AimCheck.java dev/ToolCheck.java dev/AutoJobsCheck.java
java -cp /tmp/out PlannerCheck
java -cp /tmp/out OverlayCheck
java -cp /tmp/out RouteLogicCheck
java -cp /tmp/out AutoCheck
java -cp /tmp/out AimCheck
java -cp /tmp/out ToolCheck
java -cp /tmp/out AutoJobsCheck
```
`dev/PlannerCheck.java` verifies every hop with a different algorithm (ray against box, with only the placed nodes solid). `dev/OverlayCheck.java` verifies vertex counts (outlines, one line per warp, waypoints), that every quad is planar, and that a line is a straight square prism along the right axis (including vertical lines). `dev/RouteLogicCheck.java` verifies the blocklist (about 55 block names), the order and count of `ShiftCandidates`, and `RouteObstacles` (finds a block on the line, ignores one far off, never reports the plan's own nodes). `dev/AutoCheck.java` verifies the scanner message parser (including lines that must be ignored), the temple maths on the measured lobby, the candidate rules and order, and `AutoPick`. `dev/AimCheck.java` verifies the angle maths of the sound and the lock (including a sweep through the window with different mouse step sizes). `dev/ToolCheck.java` verifies the Metal Detector line parser and the 4-different-tools counting. `dev/AutoJobsCheck.java` verifies the jobs of every structure (B offsets, start rules per quadrant, the queen's bases and candidate order, B variants, Bal's circle and quadrant detection). All seven must print `ALL OK`. Re-run them after changing the planner, the overlay geometry, the blocklist or any constant. When adding pure logic, add a check to `dev/`. A full plan search takes about 1 to 6 seconds on 2 cores for 300 to 400 blocks, which is why planning runs off the game thread.

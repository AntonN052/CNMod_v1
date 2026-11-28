# CNMod_v1

A client-side Fabric mod for Hypixel SkyBlock. It runs only on the player's client; it must not require anything on the server. This file gives Claude the context needed to work on it.

## Standing instruction

Whenever you add something to the mod that requires context to understand (a new system, a non-obvious design decision, a custom registry, a mixin and why it exists, a naming convention, a gotcha), add a note about it to this file in the relevant section, in the same change. Keep notes short and explain the "why", not just the "what".

## Current state

The project is still the Fabric example template plus the first real feature: the etherwarp route planner with its settings screen, key bindings and in-world overlay (see "Mod features and design notes"). The planner maths and the overlay geometry are tested with plain `javac`. Everything that talks to Minecraft or Fabric (commands, key bindings, settings screen, world drawing) has never been compiled against the real game or run in game: the Claude workspace cannot download Gradle. Expect compile errors on the first real build and fix them from the compiler output. Placeholders that should be renamed when the real mod takes shape:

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
- Prefer Fabric API hooks and events over mixins where one exists.

- Anything experimental is marked with the word `TEMPORARY` in a comment or Javadoc so it can be found (search for `TEMPORARY`) and deleted later.
- Minecraft 26.2 API names differ from older tutorials. Confirmed from the Fabric docs: client commands use `ClientCommands.literal(...)` (not `ClientCommandManager`), and screens are opened with `Minecraft.getInstance().gui.setScreen(...)`. Check https://docs.fabricmc.net/26.2/ before assuming a name from memory.
- The Claude cloud workspace cannot download Gradle (`services.gradle.org` is blocked), so code written there cannot be compiled. Compile errors may only show up in CI or locally; build locally with `./gradlew build` after changes made there. A cheap partial check that does work there: compile all the mod code against small hand-written stub classes for the Minecraft and Fabric types used (catches typos, missing imports and wrong calls between the mod's own classes, but cannot prove the real API names are right).
- EVERY function the player can trigger (a command, an action, a toggle) must be registered with `CnmFunctions.register(id, label, action)` so it gets a key binding in the settings screen, and its id must be added to `src/client/resources/assets/template-mod/lang/en_us.json` as `key.template-mod.<id>`. The settings screen lists whatever is registered, so nothing else is needed for the binding row.
- Anything that changes what the overlay shows does so by changing `RouteState` (or the state of a future feature); the overlay rebuilds itself when that state changes.

## Mod features and design notes

### Settings screen and key bindings (`src/client/java/com/example/client/settings/`)

- `/cnm` (and `/CNM`; Brigadier literals are case-sensitive, so both are registered) with nothing after it opens `SettingsScreen`. It is a client-side command: handled locally, never sent to the server. (This replaced the earlier TEMPORARY test screen, which was deleted.)
- `CnmFunctions` is the registry of everything the player can trigger. `register(id, label, action)` creates a normal Minecraft `KeyMapping` (so it also shows in Options > Controls and is saved in options.txt by the game), starts unbound, and `init()` runs the action each tick the key was pressed.
- `SettingsScreen` shows one button per registered function; click it, then press a key. Escape cancels, Delete or Backspace unbinds. A key already used by another mod function is refused (`CnmFunctions.findOtherUsing`), so two functions cannot share a key from here. If a clash exists anyway (changed in Options > Controls) the row shows `[CONFLICT]`. Only keyboard keys can be bound, not mouse buttons.
- `SettingsCommand` opens the screen on the next client tick, not inside the command callback. Reason: running a command closes the chat screen right afterwards, which would close a screen opened from within the callback. It also registers the "Open settings" function.
- Interpretation note: the player asked that "two binds are the same" be handled; this was read as "never allow two functions to have the same key". If they meant something else, ask.

### Route overlay (`src/client/java/com/example/client/overlay/`)

What is drawn (client side only, through walls): a green outline on point A and a red one on point B as soon as each is set; after `/cnm plan`, yellow outlines on the blocks to place (the nodes between A and B) and a cyan straight line from the centre of A to the centre of B. Only the fewest-hops plan is drawn, not the alternative. The line is the straight A to B line, NOT the exact aiming rays (those are tilted slightly down, see the geometry notes below).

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

Commands (each also exists as a bindable function, see the settings screen): `/cnm a` and `/cnm b` set the end blocks (looked-at block up to 300 blocks away, `here` = block under your feet, or `x y z`); `/cnm plan` plans on a background thread and prints the result to chat; `/cnm clear` resets. Setting a point clears the old plan, so the yellow nodes and the line disappear until `/cnm plan` is run again.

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
- Minecraft 26.2 and Fabric calls that were taken from the Fabric docs or from memory and never compiled (look here first if the build fails): `Entity.pick(double, float, boolean)`, `ClientCommands.argument`, the package of `ClientCommands` and `FabricClientCommandSource`; `Minecraft.gui.getChat().addMessage(Component)` (used by `RouteActions.chat`); the package `net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper`; `net.minecraft.client.input.KeyEvent` with `key()`, and `Screen.keyPressed(KeyEvent)`; `Options.setKey(KeyMapping, InputConstants.Key)`, `KeyMapping.resetMapping()`, `KeyMapping.isUnbound()`, `saveString()`, `matches(KeyEvent)`, `getTranslatedKeyMessage()`; and in `OverlayRenderer` the constructor and member names of `StagedVertexBuffer` and its `Draw` and `ExecuteInfo` types, `RenderPipelines.register`, and the `RenderPass` calls (all described from the docs page, not copied).

Not done yet:
- Drawing the exact aiming rays of each hop (eye to node), and the blocks that must be cleared (`EtherwarpPlan.corridor`) in the overlay. The data exists; only the line drawn today is A to B.
- Live yaw/pitch HUD against the target angle.
- Saving routes.

Testing the planner and the overlay geometry (no Minecraft needed, works even where Gradle cannot download):
```
mkdir -p /tmp/out
javac -d /tmp/out src/client/java/com/example/client/etherwarp/{Pos,EtherwarpConstants,EtherwarpPlan,EtherwarpPlanner}.java src/client/java/com/example/client/overlay/{WireModel,OverlayGeometry}.java dev/PlannerCheck.java dev/OverlayCheck.java
java -cp /tmp/out PlannerCheck
java -cp /tmp/out OverlayCheck
```
`dev/PlannerCheck.java` verifies every hop with a different algorithm (ray against box, with only the placed nodes solid). `dev/OverlayCheck.java` verifies vertex counts, that every quad is planar, and that the A to B line is a straight square prism along the right axis (including vertical lines). Both must print `ALL OK`. Re-run them after changing the planner, the overlay geometry or any constant. A full plan search takes about 1 to 6 seconds on 2 cores for 300 to 400 blocks, which is why planning runs off the game thread.

# CNMod_v1

A client-side Fabric mod for Hypixel SkyBlock. It runs only on the player's client; it must not require anything on the server. This file gives Claude the context needed to work on it.

## Standing instruction

Whenever you add something to the mod that requires context to understand (a new system, a non-obvious design decision, a custom registry, a mixin and why it exists, a naming convention, a gotcha), add a note about it to this file in the relevant section, in the same change. Keep notes short and explain the "why", not just the "what".

## Current state

The project is still the Fabric example template plus one temporary test feature and the first real feature, the etherwarp route planner (see "Mod features and design notes"). The planner's commands and maths are written but have never been compiled against Minecraft or run in game. Placeholders that should be renamed when the real mod takes shape:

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
- The Claude cloud workspace cannot download Gradle (`services.gradle.org` is blocked), so code written there cannot be compiled. Compile errors may only show up in CI or locally; build locally with `./gradlew build` after changes made there.

## Mod features and design notes

### TEMPORARY: `/CNM` test command and screen

Delete when no longer needed: `TempCnmCommand.java`, `TempTestScreen.java` (both in `src/client/java/com/example/client/`), and the `TempCnmCommand.register()` line in `TemplateModClient`.

- `/CNM` (and lowercase `/cnm`; Brigadier literals are case-sensitive, so both are registered) is a client-side command: it is handled locally and never sent to the server.
- It opens `TempTestScreen`, a screen with one button that logs a message and changes its own label to "Clicked!". It only exists to prove that commands and screens work.
- The command sets a flag and the screen opens on the next client tick (`END_CLIENT_TICK`), not inside the command callback. Reason: running a command closes the chat screen right afterwards, which would close a screen opened from within the callback.

### Etherwarp route planner (`src/client/java/com/example/client/etherwarp/`)

Purpose: the player does Crystal Hollows nucleus runs and wants to cross long distances with as few etherwarps as possible while holding ONE fixed view angle (no rotating between warps). The mod tells them which blocks to stand on and which yaw and pitch to hold. Hypixel rule: the mod must stay an overlay or chat helper that the player acts on. It must never place blocks, rotate the view, warp or otherwise automate anything (that gets players banned).

Player's rules for the planner (do not change without asking):
- The player is always sneaking when etherwarping, so the eye height is the SNEAKING eye height.
- The player always stands at the centre of a block (as after an etherwarp).
- The real maximum etherwarp distance is 61. The planner uses 60 (`MAX_RANGE`) on purpose as a safety margin; no hop may exceed it.
- Mining is cheap for the player (hundreds of blocks in seconds), so do NOT optimise routes for fewer blocks to mine.

Files:
- `Pos`, `EtherwarpPlan`, `EtherwarpConstants`: plain data and tunable numbers. No Minecraft imports in the planner package except `EtherwarpCommands`, so the planner can be compiled and tested with plain `javac`.
- `EtherwarpPlanner`: the maths (see below). `plans(a, b)` returns the fewest-hops plan, then the best plan with more hops.
- `EtherwarpCommands`: chat commands, merged into the same `/CNM` and `/cnm` literal that `TempCnmCommand` uses (Brigadier merges same-named literals), so deleting the temporary command does not affect these.
- `RouteState`: the current points and plans. The planned in-world overlay should read from here.

Commands: `/cnm a` and `/cnm b` set the end blocks (looked-at block up to 300 blocks away, `here` = block under your feet, or `x y z`); `/cnm plan` plans on a background thread and prints the result to chat; `/cnm clear` resets.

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
- The Minecraft 26.2 calls in `EtherwarpCommands` are from the Fabric docs and memory and were never compiled: `Entity.pick(double, float, boolean)`, `ClientCommands.argument`, `FabricClientCommandSource`, and the package of `ClientCommands`. If the build fails, look there first.

Not done yet:
- The in-world overlay (drawing node boxes and the blocks to clear). In 26.2 world drawing needs a custom `RenderPipeline` plus a mixin to free the buffer (`LevelRenderEvents.AFTER_TRANSLUCENT_TERRAIN`, `LevelExtractionEvents.END_EXTRACTION`; see https://docs.fabricmc.net/26.2/develop/rendering/world and the reference `CustomRenderPipeline.java` in the fabric-docs repo). It was not written blind.
- Live yaw/pitch HUD against the target angle.
- Saving routes.

Testing the planner (no Minecraft needed, works even where Gradle cannot download):
```
mkdir -p /tmp/out
javac -d /tmp/out src/client/java/com/example/client/etherwarp/{Pos,EtherwarpConstants,EtherwarpPlan,EtherwarpPlanner}.java dev/PlannerCheck.java
java -cp /tmp/out PlannerCheck
```
`dev/PlannerCheck.java` verifies every hop with a different algorithm (ray against box, with only the placed nodes solid) and must print `ALL OK`. Re-run it after changing the planner or any constant. A full plan search takes about 1 to 6 seconds on 2 cores for 300 to 400 blocks, which is why `/cnm plan` runs off the game thread.

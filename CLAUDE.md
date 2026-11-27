# CNMod_v1

A Minecraft mod built with Fabric. This file gives Claude the context needed to work on it.

## Standing instruction

Whenever you add something to the mod that requires context to understand (a new system, a non-obvious design decision, a custom registry, a mixin and why it exists, a naming convention, a gotcha), add a note about it to this file in the relevant section, in the same change. Keep notes short and explain the "why", not just the "what".

## Current state

The project is still the unmodified Fabric example template. Nothing mod-specific has been written yet. Placeholders that should be renamed when the real mod takes shape:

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

## Mod features and design notes

Nothing yet. Add a subsection here for each feature as it is built.

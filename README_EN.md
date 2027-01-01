# Create: Hand Made — Fabric 26.1.2 port

[中文](README.md) · **English**

> Craft Create's processing steps by hand.

[![MIT License](https://img.shields.io/badge/License-MIT-blue)](./LICENSE)
![Minecraft Version](https://img.shields.io/badge/Minecraft-26.1.2-success)
![Mod Loader Fabric](https://img.shields.io/badge/Loader-Fabric-orange)

Adds a set of hand tools to [Create](https://www.curseforge.com/minecraft/mc-mods/create),
so players can complete some processing steps without any machinery.

This repository is a **Minecraft 26.1.2 + Fabric** port of
[Mr-HorseDuck/create-hand-made](https://github.com/Mr-HorseDuck/create-hand-made) (NeoForge 1.21.1, `main` branch):
the Create dependency is swapped from Create (Forge/NeoForge) to Create Fly (`com.zurrtum.create`, mod id is still `create`).
Porting details, API changes and the differences against the two 1.20.1 lines (Forge / Fabric 1.20.1)
are in [`PortingNote.md`](PortingNote.md).

## Tools

| Tool | What it does |
| --- | --- |
| **Press Hammer** | Hold right-click to charge, then press items on a basin / depot / belt |
| **Mortar** | Grind items by hand (MILLING recipes) |
| **Crusher Mortar** | Crush by hand (CRUSHING), falls back to grinding when no crushing recipe matches |
| **Pointer** | Deploying / item application by hand; sneak + right-click to highlight blocks |
| **Stirring Staff** | Stir a basin by hand (MIXING + shapeless crafting + automatic brewing) |
| **Infusion Gun** | Extract / inject fluids, supports item filling recipes |
| **Bellows** | Apply fan processing (smelting / smoking / haunting / splashing) with a medium in the off hand; works on depots, belts and **dropped items** (one item per blast, full stacks configurable) |
| **Hand Saw** | Cutting, tree felling, stripping, scraping copper |
| **Crafting Glove** | Lay ingredients out on horizontally connected depots, hold right-click to craft (vanilla + mechanical crafting); the result goes to the player |

## Hand Sequenced Assembly

The 9 tools can be chained into a multi-step line that **only hand tools can advance**:

- Recipe type `create_hand_made:hand_sequenced_assembly` — **regular Create machines cannot read it**
  (they only look for `create:sequenced_assembly`); only the matching hand tool can advance the transitional item;
- The fields are **identical** to `create:sequenced_assembly` (`ingredient` / `transitional_item` / `sequence` /
  `results` / `loops`); steps use this mod's `create_hand_made:tool_recipe`, so changing the `type` is enough to migrate;
- JEI has a dedicated **「Hand Sequenced Assembly」** category: same layout as Create's sequenced assembly
  (starter → long arrow → result, one tool/bellows icon + extra slot per column, roman numerals),
  more than 5 steps collapse into `+N` (hover lists them), chance outputs show normalised percentages;
- Want a mix of machines and hand tools? Write L3 steps straight into `create:sequenced_assembly`.

## Bellows Media (third-party)

- Fan media are discovered and registered automatically, with JSON as a fallback, so most mods are covered;
- Known to work with: Dragons Plus, Create: Creative Transmission, Dreams and Desires (1.21 only);
- Other mods such as Mekanism may work.

## Dependencies

| Dependency | Version | Type |
| --- | --- | --- |
| Minecraft | 26.1.2 | Required |
| Fabric Loader | 0.20.1+ | Required |
| Fabric API | 0.155.3+26.1.2 | Required |
| Create Fly (mod id `create`) | 26.1.2-6.0.9-4 | Required |
| Java | 25+ | Required |
| JEI | 29.47.0.111+ | Optional (recipe viewer, `compileOnly`) |
| Mod Menu | 18.1.0-beta.1+ | Optional (config screen entry point, `compileOnly`) |
| Patchouli | any 26.x | Optional (in-game handbook) |

**KubeJS** (does not exist on Fabric 26.x) and **Sable** (upstream's 1.21.1 NeoForge rendering adapter) are not included.

## Installation

1. Install Fabric Loader 0.20.1+
2. Install Fabric API and Create Fly (and its dependencies)
3. Drop this mod's jar into `mods/`
4. Start the game (Java 25 required)

## For Modpack Authors

The mod exposes a three-layer recipe API that changes what the hand tools can do **without touching Create machines**:

- **L2 · filter layer** — disable one specific Create recipe for one specific tool
- **L3 · exclusive layer** — add recipes only hand tools can read
- **L3 · container layer** — chain several hand recipes with `create_hand_made:hand_sequenced_assembly`

| Document | Contents |
| --- | --- |
| [Recipe API reference](docs/RECIPE_API.md) | L1/L2/L3 formats, hand sequenced assembly, datapack examples, field matrix |
| [Tool reference](docs/TOOL_REFERENCE.md) | recipe sources per tool, L2/L3 support, cascade disabling, match order |

Only **datapacks** are supported on this line: KubeJS does not exist on Fabric 26.x, and upstream's KubeJS sugar
(`event.recipes.create_hand_made.*`) has been removed.

## For Mod Developers (Java API)

A stable Java interop layer has been public since 0.6.2: entry point
`com.alben.createhandmade.api.CreateHandMadeApi` (`API_VERSION = 3`), plus `public static` methods on the tool classes
themselves. v2 added the `HandMadeResult` enum and `simulate` overloads; v3 added the tool-used event `HandMadeToolUsedEvent`
(can be turned off with `[api] fire_tool_used_events`) and the `toolTypeOf` / `toolTypesOf` / `isHandMadeTool`
queries. The authoritative method list is `src/main/java/com/alben/createhandmade/api/`
(upstream also has a [Java API reference](https://github.com/Mr-HorseDuck/create-hand-made/blob/main/docs/JAVA_API.md) that is not bundled here).
There is no public Maven repository: depend on a local jar with `compileOnly` and guard the call with
`FabricLoader.getInstance().isModLoaded("create_hand_made")` — **never make it a hard dependency**.

Three hard rules: **never call from the client**; **the API is not idempotent** (call it once per interaction, or you duplicate items);
**durability and inputs are the caller's responsibility**.

## In-game Handbook

This line bundles a [Patchouli](https://modrinth.com/mod/patchouli) handbook (book id `create_hand_made:handbook`),
given as the item `create_hand_made:handbook` (right-click to open).

- First-join auto-give is controlled by `guidebook.give_on_first_join` (off by default);
  players get the book from the "press hammer on a book" recipe otherwise.
- Manual giving: `/chm book` (yourself, permission level 2), `/chm book <players>` (bulk), `/chm book reset [players]` (clear the "already given" marker).
- Book pages live in `assets/create_hand_made/patchouli_books/handbook/` (`en_us` / `zh_cn`).

## Configuration and Commands

- Config: `config/create_hand_made-server.json` (generated server-side); sent to each player on login and re-sent after a datapack reload.
- Config screen: reachable from the Mod Menu mod list when Mod Menu is installed.
- `/chm book` gives yourself the handbook (permission level 2), `/chm book <players>` bulk-gives it, `/chm book reset [players]` clears the "already given" marker.
- First-join auto-give is controlled by `guidebook.give_on_first_join` (off by default).

## Roadmap

- **Flag steps without an executor in JEI** (basin / machine steps currently only log a warning)
- **Touhou Little Maid compatibility** (see the 1.20.1 branch)

## Building (Developers)

```bash
./gradlew build
# output: build/libs/create_hand_made-mc26.1.2-0.8.1-beta.jar
```

The Gradle daemon needs JDK 25 (`gradle/gradle-daemon-jvm.properties` pins it; the foojay toolchain provisions it automatically).
Create Fly comes from the Modrinth Maven; `libs/` is only an offline cache (gitignored).
Build details and gotchas are in [`PortingNote.md`](PortingNote.md).

## Porting Notes

- Target: upstream **NeoForge 1.21.1** (`main`) → **Fabric 26.1.2**; the Create dependency is Create Fly instead of Create (Forge/NeoForge).
- The two 1.20.1 lines (Forge and Fabric 1.20.1) are used as porting references — see [`PortingNote.md`](PortingNote.md) §6.
- Highlights: Create Fly counts fluids in **droplets** (1 bucket = 81000, 1 mB = 81); config is a hand-rolled JSON file sent from the server;
  no KubeJS; Java 25; the 26.x API changes and gotchas are collected in [`PortingNote.md`](PortingNote.md) §5.
- Batch crafting sources are implemented with `LootTableEvents` on this line (Fabric has no `GlobalLootModifier`).

## Credits

- Upstream: [Mr-HorseDuck/create-hand-made](https://github.com/Mr-HorseDuck/create-hand-made)
- [Create](https://github.com/Creators-of-Create/Create) · Create Fly

## License

MIT, same as upstream — see [`LICENSE`](LICENSE).

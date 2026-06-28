# SafeWorldsInventory

A **safe, opt-in** alternative to per-world inventory separation (a clean-room
alternative in spirit to Multiverse-Inventories) for **Paper 1.21.11** and
**Folia 1.21.11**.

> **Core principle: installing this plugin changes absolutely nothing.**
> Drop the jar into an existing server and restart, and the server behaves
> exactly like vanilla — no inventories changed, no worlds isolated, no
> playerdata touched, no imports, no migrations. Inventory separation only
> begins after an admin explicitly enables the plugin **and** isolates at least
> one world (and arms its group) through the GUI or commands.

This is an original implementation. It uses no NMS, no reflection (except a
single class-presence check to detect Folia), no ProtocolLib, and bundles no
third-party libraries.

---

## Table of contents

1. [Build instructions](#1-build-instructions)
2. [Installation](#2-installation)
3. [Configuration explanation](#3-configuration-explanation)
4. [Admin usage guide](#4-admin-usage-guide)
5. [Safety model](#5-safety-model)
6. [Paper / Folia compatibility](#6-paper--folia-compatibility)
7. [Data layout](#7-data-layout)
8. [Test plan](#8-test-plan)
9. [Known limitations](#9-known-limitations)

---

## 1. Build instructions

Requirements: **JDK 21**. Nothing else — the Gradle wrapper is included.

```bash
# Windows (PowerShell / cmd)
.\gradlew.bat build

# Linux / macOS
./gradlew build
```

The compiled plugin is written to:

```
build/libs/SafeWorldsInventory-1.0.0.jar
```

Notes:

* The project compiles against `io.papermc.paper:paper-api:1.21.11-R0.1-SNAPSHOT`.
  The Folia regionized schedulers ship **inside** the Paper API jar, so a single
  artifact runs on both Paper and Folia — no separate Folia build is needed.
* If you target a different Minecraft version, change the version in
  [`build.gradle.kts`](build.gradle.kts) and the `api-version` in
  [`plugin.yml`](src/main/resources/plugin.yml).
* No shading / no external runtime dependencies — `compileOnly` only.

## 2. Installation

1. Stop the server (or have it running; you can also `/reload`-style hot-load,
   but a clean restart is recommended).
2. Copy `SafeWorldsInventory-1.0.0.jar` into your `plugins/` folder.
3. Start the server.

On first start the plugin writes `plugins/SafeWorldsInventory/config.yml` and
`messages.yml` with **`enabled: false`**. At this point the plugin is completely
passive: it registers its listeners, but every handler short-circuits, so the
server is byte-for-byte vanilla in behavior.

To begin using it, run `/swi` and follow the [admin usage guide](#4-admin-usage-guide).

## 3. Configuration explanation

Everything below is also editable in-game via **`/swi` → Settings** — you should
never need to hand-edit `config.yml` for normal use. See
[`config.yml`](src/main/resources/config.yml) for the annotated default.

| Key | Meaning |
| --- | --- |
| `enabled` | Master switch. While `false`, nothing happens to inventories. |
| `panic-mode` | When `true`, all switching is suspended (no data deleted). Toggle with `/swi panic`. |
| `default-group` | The group every non-isolated world belongs to. |
| `world-groups` | Map of `world: group`. Empty by default = nothing isolated. |
| `groups` | Group definitions (display name, `protected`, optional per-group `first-entry-behavior`). |
| `separate.*` | Which categories are separated per group (inventory, armor, offhand, selected slot, ender chest, XP, health, hunger, saturation, potion effects, gamemode, location). |
| `first-entry-behavior.default` | What happens on a player's first entry into a group with no saved data: `EMPTY`, `CLONE_CURRENT`, or `REQUIRE_ADMIN_CHOICE`. |
| `safety.*` | Backups before risky actions, atomic writes, max rolling backups, empty-overwrite refusal, panic-on-error, keep-data guarantees, confirmation requirement. |
| `world-management.*` | Allow create/delete, unload-before-delete, refuse-delete rules, `protected-worlds` list. |
| `storage.*` | Storage type (`yaml`), autosave-on-quit, save-on-disable. |
| `debug` | Verbose switching logs. |

### What "separated" means

A category set to `true` is **saved and loaded** when a player crosses a group
boundary. A category set to `false` stays **shared** — the plugin never touches
it. Turning a toggle on only affects future saves/loads; it never resets or
destroys a player's current value (e.g. enabling `separate.saturation` does not
reset anyone's saturation — it simply starts tracking it from that point on).

### "Arming" a group

A group does nothing until it is **armed**, i.e. its effective
`first-entry-behavior` is `EMPTY` or `CLONE_CURRENT`. While a group is still
`REQUIRE_ADMIN_CHOICE`, any world mapped to it behaves exactly like the default
group (fully inert). This is what makes `REQUIRE_ADMIN_CHOICE` the safe default:
isolation cannot accidentally activate until an admin makes a deliberate choice
in the GUI (or via the CLI `--confirm`, which arms with the safe `CLONE_CURRENT`).

## 4. Admin usage guide

### Command: `/swi` (aliases `/safeworldsinventory`, `/safeworlds`, `/safeinv`)

| Command | Description |
| --- | --- |
| `/swi` or `/swi gui` | Open the main admin GUI. |
| `/swi status` | Show enabled/panic state, platform, world/group counts, online players. |
| `/swi panic` | Toggle panic mode (instantly suspend/resume switching). |
| `/swi reload` | Reload `config.yml` and `messages.yml` safely. |
| `/swi backup` | Create a full timestamped backup of all plugin data. |
| `/swi worlds` | List worlds and their inventory groups. |
| `/swi createworld <name> <NORMAL\|NETHER\|THE_END> <NORMAL\|FLAT\|LARGE_BIOMES\|AMPLIFIED\|VOID>` | Create a world. Never auto-isolated. |
| `/swi deleteworld <name> [confirm]` | Delete a world (folder only). Requires `confirm`. |
| `/swi isolate <world> <group> [--confirm]` | Isolate a world into a group. `--confirm` arms it. |
| `/swi unisolate <world>` | Return a world to the default group. Saved data is kept. |
| `/swi group create <name>` | Create a group definition. |
| `/swi group delete <name>` | Delete an unused, non-protected group mapping. Keeps player data. |
| `/swi group assign <world> <group>` | Assign a world to a group (like isolate). |
| `/swi group unassign <world>` | Return a world to the default group. |
| `/swi restore <player> <group> <backup-id> [confirm]` | Restore a saved backup onto an online player. |
| `/swi debug <player>` | Show a player's current world, group, saved-data existence, last save/load times. |

### GUI walkthrough

* **Main GUI** — status, enable/disable toggle (enabling takes a safety backup
  first), Worlds, Groups, Settings, Create World, Full Backup, Panic, and a
  safety-model summary.
* **Worlds GUI** — every loaded world with environment, group, isolated state,
  player count. Click a world to manage it.
* **World Settings GUI** — assign to a group, isolate into its own group, return
  to default, teleport to spawn, delete world, safety info.
* **Isolation Confirm GUI** — shows the world, target group, exactly what will be
  separated, the first-entry behavior selector (this **arms** the group), backup
  status, and the "no vanilla playerdata is touched / data kept on revert"
  warnings. Green confirms, red cancels.
* **Groups GUI** — list groups with worlds-using and saved-data counts; create
  (chat-named), rename display name, delete unused groups (never deletes player
  data). Also used as a group picker when assigning a world.
* **Create World GUI** — presets (Normal, Nether, End, Flat creative, Void) plus
  a custom-named normal world. New worlds are never isolated automatically.
* **Settings GUI** — five categories (Separated Data, Safety, First Entry
  Behavior, World Management, Storage & Debug). Left-click toggles/cycles,
  right-click explains, shift-click adjusts numbers. Lowering a safety value
  below its default warns you; changing a separation toggle while isolation is
  active asks for confirmation.

### Typical first-time setup

1. `/swi` → click the **status toggle** to enable (a backup is taken).
2. Open **Worlds**, click e.g. `creative`.
3. Click **Isolate into its own group**, pick a first-entry behavior
   (`CLONE_CURRENT` keeps current items; `EMPTY` starts fresh), confirm.
4. Done. Players moving between default worlds keep one inventory; moving into
   `creative` swaps to a separate one and back.

## 5. Safety model

The plugin is built to be **boring, predictable and extremely hard to misuse.**

1. **Vanilla playerdata is never edited.** The plugin only reads/writes its own
   YAML files under `plugins/SafeWorldsInventory/`. It never opens
   `world/playerdata/*.dat`.
2. **Saved inventory data is never deleted automatically.** Unisolating a world
   or deleting a group only changes config/mappings. World deletion only removes
   the world folder.
3. **No suspicious empty overwrites.** A synthetic empty state will never replace
   real non-empty saved data. Empty states are only written when they come from a
   player's genuine live inventory during a valid transition or quit-save.
4. **Fail closed.** If a save or load errors during a switch, the player keeps
   their current inventory, the error is logged clearly, and (if configured)
   panic mode auto-enables to protect data until an admin investigates. The
   plugin never clears an inventory when loading the target fails.
5. **Atomic writes.** Every file is written to a temp file, flushed, then
   atomically moved into place — a crash mid-write leaves the previous file
   intact.
6. **Rolling backups.** Each save rolls the previous file into a per-player,
   per-group timestamped backup (count bounded by
   `safety.max-backups-per-player-group`). Full backups are taken before
   enabling, before world deletion, and before group changes.
7. **Strong confirmation** for world deletion (shift-click in GUI, or typed
   `confirm` on the command) and for isolation.
8. **Panic mode** (`/swi panic`) instantly makes the plugin passive again without
   deleting anything.

### Interaction with vanilla playerdata (important to understand)

Minecraft itself always saves a player's full inventory to its own
`playerdata` on quit. SafeWorldsInventory never edits that file. On **join**,
vanilla restores the inventory of whatever world the player logged out in —
which is the world they spawn into — so the plugin does not need to (and does
not) overwrite the default group on join. For isolated worlds, the plugin loads
that group's saved data if it exists (idempotent with what vanilla just
restored). Inventory **swaps happen on world change**, where vanilla does not
swap for you.

## 6. Paper / Folia compatibility

The plugin declares `folia-supported: true` and programs entirely against a
`PlatformScheduler` abstraction:

* **`PlatformAdapter`** detects Folia once at startup via a single
  `Class.forName("io.papermc.paper.threadedregions.RegionizedServer")` check.
* **`PaperScheduler`** delegates to the classic Bukkit scheduler / main thread.
* **`FoliaScheduler`** uses the global-region, region, entity and async
  schedulers.

Threading rules enforced by construction:

* **Player inventory/XP/health operations** run on the **entity scheduler**
  (`runAtEntity`) on Folia.
* **World/location/chunk operations** (world create, void platform placement,
  unload/delete) run on the **global/region scheduler** (`runGlobal` /
  `runAtLocation`).
* **Pure disk/data work** that touches no Bukkit state may use `runAsync`
  (backups, config persistence triggered from the GUI).
* The plugin **never** accesses Bukkit entity/inventory/world APIs from an unsafe
  async thread.

If a feature cannot be done safely on Folia, only that feature is disabled with a
clear log line — never a risky fallback. Specifically:

* **World unloading** is not supported on Folia. If you try to delete a world on
  Folia, the plugin refuses (logs `FOLIA_UNSUPPORTED`) rather than risk
  corruption. Create worlds normally; remove them via the server console/files
  when stopped.
* **Save-on-disable** is best-effort on Folia (per-entity capture during shutdown
  is not reliably schedulable); autosave-on-quit remains the primary guarantee.

## 7. Data layout

```
plugins/SafeWorldsInventory/
  config.yml                       # canonical config (groups + world->group mapping live here)
  messages.yml
  data/
    players/<uuid>/
      groups/<group>.yml           # live per-group state
      backups/<group>/<ts>.yml     # rolling per-player, per-group backups
    worlds/worlds.yml              # metadata for plugin-created worlds (auto-reloaded on start)
  backups/
    full/<ts>/                     # full plugin-data backups
```

> Group definitions and the world→group mapping intentionally live in
> `config.yml` (rather than a separate `groups.yml`) so that `/swi reload`
> re-reads everything consistently and reverting isolation only ever edits this
> one file — never any saved player data.

Player state is stored as readable YAML using Bukkit `ItemStack` serialization
(no NMS, no raw NBT). Each file records only the categories that were actually
separated when it was written, plus metadata (UUID, name, group, save timestamp,
server version, plugin version, source world).

## 8. Test plan

Run on both a Paper server and a Folia server unless noted.

| # | Test | Expected result |
| --- | --- | --- |
| 1 | Install on an existing server, restart (default config). | Nothing changes. Inventories, worlds, playerdata identical to vanilla. |
| 2 | Restart again with plugin installed but `enabled: false`. | Still fully passive; only config/messages files written. |
| 3 | Open every GUI and cancel every action. | No files change; no inventories change. |
| 4 | `/swi createworld test NORMAL NORMAL` (or GUI preset). | World created, appears in GUI, **not** isolated. |
| 5 | Enable plugin, isolate one world (arm it). | A full safety backup is created under `backups/full/`. |
| 6 | Move between two default-group worlds. | Inventory stays shared. |
| 7 | Move into the isolated world. | Default inventory saved; separate inventory loaded (empty or cloned per first-entry). |
| 8 | Move back to a default world. | Isolated inventory saved; default inventory restored. |
| 9 | Unisolate the world. | World uses default again; saved isolated data still on disk. |
| 10 | Re-isolate the same world. | Previous isolated inventory returns. |
| 11 | Create multiple isolated groups. | Each maintains an independent inventory. |
| 12 | Delete a world (Paper). | Only the world folder is removed; `data/players/.../groups/*.yml` untouched. |
| 13 | `/swi panic` during normal operation. | Switching stops instantly; no data deleted; resume with `/swi panic`. |
| 14 | Corrupt one `data/players/<uuid>/groups/<group>.yml`, then cross that boundary. | Load fails closed: player keeps current inventory; error logged; (optionally) panic auto-enabled. **Inventory is not wiped.** |
| 15 | Rapid teleport/world switching stress test. | Per-player transition guard prevents overlap; no duplicate/lost saves. |
| 16 | Log out in an isolated world, log back in. | Correct isolated inventory present. |
| 17 | Shut the server down with players online. | Players' current group states saved (Paper); on Folia, relies on quit-save. |
| 18 | Folia: multiple players in different regions switching simultaneously. | Each player's inventory handled on its own entity thread; no cross-thread API access. |
| 19 | Change `separate.saturation` false→true while active. | No player's saturation is reset; it begins saving/loading from now on. |
| 20 | Change `first-entry-behavior` default. | Only future first entries are affected; existing saved states unchanged. |

Quick sanity checks while testing:

* `/swi debug <player>` shows current world, group, saved-data existence, last
  save/load times.
* Watch the console with `debug: true` to trace each transition.

## 9. Known limitations

* **Vanilla still writes its own `playerdata`.** The plugin never edits it, which
  satisfies the safety rules, but it means: if you **disable** the plugin, let
  players modify inventories in a previously-isolated world, then **re-enable**,
  the plugin's stored group data may be older than vanilla's and a join-load
  could revert recent changes. Mitigation: `backup-before-enable` takes a full
  backup before enabling; prefer enabling the plugin before players enter
  isolated worlds, and avoid long disabled periods on a configured server.
* **Unisolating a world while a player is offline inside it** does not
  retroactively rewrite that player's vanilla inventory. No data is lost (the
  isolated data is still saved), but their next login may show the isolated
  inventory in the now-default world until they cross a boundary.
* **World deletion on Folia is disabled** because Folia does not support
  unloading worlds safely. Created worlds work fine; delete them with the server
  stopped if needed.
* **World folders are not auto-backed-up before deletion** (they can be many GB).
  Only plugin data is backed up. Snapshot large worlds externally before deleting.
* **`separate.location`** is advanced and off by default. Teleporting a player as
  part of an inventory switch can interact oddly with the world change that
  triggered it; enable only if you understand the implications.
* **Restore applies only currently-separated categories.** If you narrow
  `separate.*` and then restore a backup that contained more, only the
  still-enabled categories are applied to the live player (the file is unchanged).
* **Group "rename" in the GUI renames the display name only**, never the group
  key, so no player-data files are ever migrated/renamed (the safe choice).
* **SQLite storage** is noted as future-ready but not implemented; the on-disk
  YAML layout is designed so a backend swap would not change semantics.
```

# SafeWorldsInventory

Separate inventories per world or group of worlds, for Paper, Purpur and Folia, Minecraft 1.21.1 to 26.x.

Installing it changes nothing. Every world keeps sharing one inventory until you isolate one.

## Quick start

1. Put the jar in `plugins/` and restart.
2. `/swi isolate creative creative empty` gives the world `creative` its own group, starting empty.
3. `/swi enable`

Or run `/swi` and do the same in the menu.

## How it works

Every world belongs to a group. Worlds you haven't isolated are in the `default` group and share one inventory. When a player moves between worlds of different groups, the plugin saves what they have and hands them what they had in the other group.

Which group a player's current items belong to is stored on the player and saved by the server together with those items. So the two always match, also after a crash, a config change or a quit on the death screen.

A group becomes active once you choose what players find on their first visit:

| Choice | First visit |
| --- | --- |
| `EMPTY` | Nothing |
| `CLONE_CURRENT` | A copy of what they are carrying. Every item then exists twice, once per group. |
| `REQUIRE_ADMIN_CHOICE` (default) | The group stays inactive and its worlds behave like the default group |

## Commands

`/swi`, also `/safeinv`, `/safeworlds` and `/safeworldsinventory`.

| Command | What it does |
| --- | --- |
| `/swi` | Open the menu |
| `/swi status` | Show whether it is active, plus worlds and groups |
| `/swi enable`, `/swi disable` | Turn separation on or off. While it is off, players keep what they are carrying; the other inventories return when it is on again. |
| `/swi panic` | Pause or resume all switching |
| `/swi isolate <world> <group> <empty\|clone>` | Put a world into a group |
| `/swi unisolate <world>` | Back to the default group. Saved data is kept. |
| `/swi group <create\|delete> <group>` | Manage groups. Only unused groups can be deleted. |
| `/swi group assign <world> <group>`, `/swi group unassign <world>` | Same as `isolate` and `unisolate`, keeping the group's first-visit choice |
| `/swi restore <player> <group> [backup] [confirm]` | List the backups of an online player, or restore one |
| `/swi worlds`, `/swi tp <world>` | List worlds, teleport to a world's spawn |
| `/swi createworld <name> <NORMAL\|NETHER\|THE_END> <NORMAL\|FLAT\|LARGE_BIOMES\|AMPLIFIED\|VOID>` | Create a world (not on Folia) |
| `/swi deleteworld <name> [confirm]` | Delete a world and its folder (not on Folia) |
| `/swi backup` | Copy all plugin data to `backups/full/` |
| `/swi reload` | Reload `config.yml` and `messages.yml` |
| `/swi debug <player>` | Show a player's world, group and last save |

## Permissions

All default to op. `safeworldsinventory.admin` includes everything.

| Permission | Allows |
| --- | --- |
| `safeworldsinventory.gui` | `/swi` and `/swi status`. Needed for every other command too. |
| `safeworldsinventory.settings` | Enable, disable, settings, reload, full backups |
| `safeworldsinventory.isolate` | Isolate and un-isolate worlds |
| `safeworldsinventory.groups` | Create, delete and assign groups |
| `safeworldsinventory.worlds` | List worlds and teleport |
| `safeworldsinventory.createworld`, `.deleteworld` | Create, delete worlds |
| `safeworldsinventory.restore`, `.panic`, `.debug` | The command of the same name |

## Configuration

Everything can be changed in the menu. [`config.yml`](src/main/resources/config.yml) explains every setting.

`separate:` lists what is kept apart: inventory, armor, offhand, selected slot, ender chest, XP, health, hunger, saturation, potion effects, gamemode and location (off by default). Anything set to `false` is shared between all worlds. If you switch a category on later, a group that has no saved value for it yet starts with what the player has at that moment.

## If something goes wrong

- A saved inventory that can't be read or written never costs the player what they are carrying. They keep it, the reason is in the console, switching pauses for everyone (`disable-switching-on-storage-error`) and online admins get a message. Fix the cause, then run `/swi panic` to resume.
- The last 10 states per player and group are kept as backups (`max-backups-per-player-group`).
- `config.yml` with a syntax error is never overwritten. On `/swi reload` the previous settings stay active; on startup the plugin stays passive until you fix it.

## Folia

Folia doesn't tell plugins when a player changes worlds, so there the plugin compares each player's world once per tick on the player's own region thread.

Folia can't create, load or delete worlds while it runs, so `/swi createworld` and `/swi deleteworld` are refused. Worlds from a datapack are loaded by Folia itself and can be isolated like any other.

## Data

```
plugins/SafeWorldsInventory/
  config.yml                      settings, groups, world assignments
  messages.yml
  data/players/<uuid>/groups/     one file per group
  data/players/<uuid>/backups/    earlier versions of those files
  data/worlds/worlds.yml          worlds created with the plugin
  backups/full/                   full backups
```

Before you remove the plugin, let everyone return to a default world. Inventories of other groups stay in these files.

## Limits

- Statistics, advancements, recipes and economy balances are not separated.
- Don't combine it with another per-world inventory plugin.
- Deleting a world backs up the plugin's data, not the world folder.
- Spigot and CraftBukkit are not supported.

## Building

JDK 21 or newer:

```
./gradlew build
```

The jar ends up in `build/libs/`. `./gradlew compileJava -PapiTarget=latest` checks the code against the newest Paper API and needs JDK 25.

## License

[GPL-3.0](LICENSE)

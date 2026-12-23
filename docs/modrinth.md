Separate inventories for the worlds you choose. Creative, minigames or an event world get their own items, XP, health and ender chest, and your survival inventory is waiting when you come back.

Installing it changes nothing: every world keeps sharing one inventory until you isolate one.

## Features

- **Groups.** Worlds in the same group share an inventory, all others stay on the default one. So `creative` can be on its own while `event_1` and `event_2` share.
- **You choose what is separated:** inventory, armor, offhand, selected slot, ender chest, XP, health, hunger, saturation, potion effects, gamemode and optionally the last position.
- **Empty or clone.** On their first visit, players start with nothing or with a copy of what they carry.
- **Everything in one menu.** `/swi` opens a GUI for worlds, groups and all settings. Worlds, groups and backups also have commands.
- **Real Folia support**, tested on Folia 1.21.11 and 26.3.
- **Create and delete worlds** (normal, nether, end, flat, void) on Paper and Purpur.
- **Minecraft 1.21.1 to 26.x.** One jar for every version, no dependencies.

## Built to not lose items

- After a crash, players keep the items the server saved last, and nobody is handed another world's inventory.
- If a saved inventory can't be read, the player keeps what they have, switching pauses for everyone and online admins get a message.
- The last 10 states per player and group are kept as backups. `/swi restore` brings one back, and the replaced state is backed up first.
- Un-isolating a world, deleting a group or deleting a world never deletes a saved inventory.
- `/swi panic` pauses all switching at once.

## Setup

1. Put the jar in `plugins/` and restart.
2. `/swi isolate creative creative empty` gives the world `creative` its own group, starting empty.
3. `/swi enable`

Or do the same by clicking through `/swi`.

## Commands

| Command | What it does |
| --- | --- |
| `/swi` | Open the menu |
| `/swi status` | Show whether it is active, plus worlds and groups |
| `/swi enable` / `disable` | Turn separation on or off |
| `/swi panic` | Pause or resume all switching |
| `/swi isolate <world> <group> <empty\|clone>` | Give a world its own inventory group |
| `/swi unisolate <world>` | Back to the shared inventory, saved data is kept |
| `/swi group <create\|delete\|assign\|unassign>` | Manage groups |
| `/swi restore <player> <group> [backup]` | List or restore backups |
| `/swi worlds`, `/swi tp <world>` | List worlds, teleport to one |
| `/swi createworld`, `/swi deleteworld` | Create or delete a world |
| `/swi backup`, `/swi reload`, `/swi debug <player>` | Full backup, reload the config, look up a player |

## Permissions

All default to op. `safeworldsinventory.admin` includes everything.

| Permission | Allows |
| --- | --- |
| `safeworldsinventory.gui` | `/swi` and the status; needed for all other commands |
| `safeworldsinventory.settings` | Enable, disable, settings, reload, full backups |
| `safeworldsinventory.isolate` / `.groups` | Isolate worlds / manage groups |
| `safeworldsinventory.worlds` | List worlds and teleport |
| `safeworldsinventory.createworld` / `.deleteworld` | Create / delete worlds |
| `safeworldsinventory.restore` / `.panic` / `.debug` | The command of the same name |

## Good to know

- **Folia** can't create or delete worlds while it runs, so those two commands are refused there. Worlds from a datapack work and can be isolated like any other.
- **Clone copies items.** Every player ends up with everything twice, once per group. For creative or minigame worlds use `empty`.
- Statistics, advancements and economy balances are not separated.
- Don't run it together with another per-world inventory plugin such as Multiverse-Inventories or PerWorldInventory.
- Spigot and CraftBukkit are not supported, it needs Paper or a fork of it.

## Support

Bugs and ideas: [GitHub issues](https://github.com/center2055/SafeWorldsInventory/issues) or [Discord](https://discord.gg/3HZZ353Tzg).

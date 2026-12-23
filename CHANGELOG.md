# Changelog

## 1.1.0

Supports Minecraft 1.21.1 to 26.x with one jar, and now really works on Folia. Settings and saved inventories from 1.0.0 keep working.

The main change: every player now carries a small marker that says which group their inventory belongs to. The server saves it together with the items, so the plugin no longer has to guess after a crash, a config change or a quit on the death screen.

### Folia

- 1.0.0 loaded on Folia but never switched an inventory, because Folia doesn't fire the world-change event it relied on. Switching now works for teleports, portals, respawns and joins.
- Creating or deleting a world is refused with a clear message instead of an error. Folia can't do either while it runs.

### Item safety

- Logging out on the death screen in an isolated world replaced your survival inventory with an empty one
- After a crash, players in an isolated world were set back to the state of their last logout
- Players who were offline in a world while it was un-isolated or deleted carried its items into the shared inventory
- `/swi restore` for a group the player wasn't using overwrote the items they were carrying
- Resuming after `/swi panic` or re-enabling the plugin could load the wrong inventory
- Re-entering a group after dying in it killed the player again
- Extra health from Health Boost was lost on every switch
- An empty or cut-off data file was treated as "no data" and overwritten. It now counts as damaged: the player keeps their items and switching pauses.
- Data files are now flushed to disk before they replace the old one

### Fixed

- Worlds created with `/swi createworld` were not loaded again after a restart on Minecraft 26.x
- The GUI didn't check permissions: anyone with `safeworldsinventory.gui` could change every setting and delete worlds
- A typo in `config.yml` turned the plugin off on `/swi reload`, and the next change overwrote the file. The old settings now stay active and the file is left alone.
- Isolating a world with different upper and lower case reported success but did nothing
- Group names from commands weren't checked, so two groups could end up sharing one data file
- "Return to last position" never worked when changing worlds
- A re-created world inherited the group of the deleted one
- Admins are now really told when a switch fails

### New

- `/swi enable` and `/swi disable`
- `/swi isolate <world> <group> <empty|clone>` picks what players start with
- `/swi restore <player> <group>` without an id lists the backups, with tab completion
- Permission `safeworldsinventory.settings` for enabling, settings, reload and full backups

### Removed

- Settings that did nothing: `keep-data-on-unisolate`, `keep-data-on-group-delete`, `require-gui-confirmation`, `storage.type`. Data is always kept.
- `unload-world-before-delete`: turning it off deleted the folder of a world that was still running

## 1.0.0

- First version

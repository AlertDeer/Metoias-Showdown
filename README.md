# Metoia's Showdown

Metoia's Showdown is a Paper 1.21.x plugin for player-created wager duels.

## Requirements

- Paper 1.21.x
- Java 21
- Vault
- EssentialsX with EssentialsX Economy

## Build

Gradle, from `minecraft-plugins`:

```bash
gradle :metoias-showdown:build
```

Maven, from `minecraft-plugins/metoias-showdown`:

```bash
mvn package
```

The shaded plugin jar is created at one of these paths:

```text
metoias-showdown/build/libs/MetoiasShowdown-0.1.0-SNAPSHOT.jar
target/MetoiasShowdown-0.1.0-SNAPSHOT.jar
```

## Commands

```text
/duel
/duel forfeit
/duel status
/arena create <name>
/arena setspawn1 <name>
/arena setspawn2 <name>
/arena list
/arena info <name>
/arena delete <name>
```

## Permissions

```text
metoiasshowdown.duel          default: true
metoiasshowdown.arena.create  default: true
metoiasshowdown.arena.edit    default: op
metoiasshowdown.arena.delete  default: op
metoiasshowdown.admin         default: op
```

Example LuckPerms setup:

```text
/lp group default permission set metoiasshowdown.duel true
/lp group default permission set metoiasshowdown.arena.create true
/lp group moderator permission set metoiasshowdown.arena.edit true
/lp group admin permission set metoiasshowdown.arena.delete true
/lp group admin permission set metoiasshowdown.admin true
```

## Arena Data

Arena data is stored in SQLite at:

```text
plugins/MetoiasShowdown/showdown.db
```

Schema source:

```text
src/main/resources/schema.sql
```

Stored fields:

- Arena name
- Owner UUID
- Spawn 1 and spawn 2 locations
- World names
- Creation date
- Total hosted duels

## Current Duel Flow

1. Player runs `/duel`.
2. Player selects a target player.
3. Player selects a configured wager preset, including `No Wager` for fun duels.
4. Player selects a complete arena.
5. Player confirms the duel request.
6. Target receives clickable `[Accept]` and `[Decline]` actions.
7. On accept, players teleport to arena spawns and the duel starts.
8. For paid duels, Vault withdraws both wagers and the winner receives both wagers on death or quit.
9. For no-wager duels, no money is withdrawn or paid out.
10. A player can run `/duel forfeit` to concede. The opponent wins and receives the prize if there is a wager.

## PvP Troubleshooting

The plugin sets `duels.force-duel-pvp: true` by default. This lets active duel opponents damage each other even if another protection plugin cancelled the hit first.

The plugin also sets `duels.block-non-duel-pvp: true` by default, so player-vs-player damage is only allowed between active duel opponents.

If hits still do nothing, temporarily enable:

```yaml
duels:
  debug-damage-events: true
```

Then test a duel and check the console. If no duel damage log appears, another server layer is stopping combat before Paper fires the damage event.

You can also run `/duel status` during a duel to confirm the plugin still has you in active duel state.

## Expansion Hooks

The code is split into arena, duel, economy, GUI, listener, database, and model packages so later systems can slot in cleanly:

- Arena ratings
- Inventory wagers
- Ranked ladder
- Tournament brackets
- Spectator mode
- Arena leaderboards

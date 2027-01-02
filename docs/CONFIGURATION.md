# Configuration, commands and permissions

The files are in `plugins/Akashic/`. Apply changes with `/ak reload`; if a file cannot be read, nothing
changes. A mistake in one weapon turns off only that weapon, and the server log says where it is.

| File | Content |
|---|---|
| `config.yml` | Worlds, protected mobs, crowd control, particles, announcements, titles, ownership, tree felling, crafting, BurEnchant, resource pack |
| `weapons.yml` | All weapons with their abilities, sounds, particles and recipes |
| `messages.yml` | All texts, in MiniMessage format |
| `owners.yml` | Who owns which weapon. Written by the plugin, do not edit it while the server runs |
| `Akashic-ResourcePack.zip` | Copy of the resource pack |

Every setting is explained by a comment in its file. The abilities are fixed, but any weapon of the
matching type can use any of them, so a new weapon can be added by copying an existing entry. It needs
its own model and texture in the resource pack.

A boss from another plugin that must not be pulled, rooted or slowed needs the tag `akashic.boss`:
`/tag <entity> add akashic.boss`.

## Ownership

| Category | Weapons | Exists once | Limit per player |
|---|---|---|---|
| Close weapons | swords, scythes, great axes, axes, spears | yes | 1 (`close`) |
| Range weapons | bows | yes | 1 (`range`) |
| Trident | Leviathan | no | none |
| Pickaxes | pickaxes | no | none |

Whoever crafts a close or range weapon first owns it. From then on it is unavailable: nobody else can craft
it, also not with the crafter block, and nobody else can keep or use it.

- **Killing the owner** brings nothing, because owners keep their weapons when they die (`keep-on-death`).
- **Chests, item frames, armor stands, the ground:** nobody else can take or pick up the weapon. If somebody gets
  it anyway, for example from an armor stand, it returns to its owner within a second, or as soon as the owner
  is online and has a free slot.
- **Hiding it to craft another** does not work. What counts is what a player owns, not what they carry.
- **Lost weapons** come back with `/ak recall`. The previous item becomes worthless, wherever it is.
- **Giving it up:** after `/ak release <weapon> confirm` the item falls apart and everybody can craft it again.
  Operators can release weapons of others, for example of players who left.
- Bound weapons do not break. At the last bit of durability they stop wearing out and have to be repaired.

`/ak owners` and the button with the player head in `/ak` show who owns what. The plugin keeps this in
`owners.yml`. Back that file up together with your worlds. If it is lost, weapons are assigned again when their
owners carry them.

A weapon without an owner, such as one from an older version or from creative mode, belongs to the first
player who carries it and has room. If the player may not have it, it falls to the ground and despawns like any
other item. Players in creative mode or with `akashic.bypass.limit` are left out: they can carry everything,
and what they carry gets no owner. `enabled: false` turns all of this off.

A weapon with `pair: true` in `weapons.yml`, such as Gemini, is one item with one owner. The blade in the left hand is
made by the plugin whenever somebody holds the weapon with an empty left hand, and is not saved anywhere. `left-damage`
below `attack` is what it deals.

## If the server lags

Particles are the most expensive part of an ability, because the server sends each of them on its own to every player who
sees it. `particles` in `config.yml` decides about them:

- `max-per-tick: 400` is the most that all abilities together send a player in one tick. Up to a third of it nothing is
  left out. Above that, all effects get thinner together. Try 200 on a weak server.
- `density: 0.5` leaves out every second particle, always.
- `displays: false` turns off the blocks and flying weapons.

While the server needs more than 35 ms for a tick, effects get thinner by themselves, down to a quarter at 50 ms. Damage,
range and duration of abilities never change.

The log tells whether Akashic is the reason, at most once in a minute each:

```
Akashic needed 21 ms in one tick, of which 18 ms for stormcaller.
The server is too slow: 63 ms per tick, of which Akashic needs 1.8 ms. Abilities show less until it is faster.
```

If Akashic needs only a few of these milliseconds, something else is slow. `/spark profiler` shows what it is.

## Updating from an older version

Files of an older version are updated when the server starts:

- `config.yml` keeps your values and gets the new settings. `carry-limit` is replaced by `ownership`.
  Before `version: 5`, `particles.max-per-tick` becomes 400, unless you had changed it from 2500.
- `weapons.yml` gets the weapons it lacks: Gemini, before `version: 7` also the spears, before `version: 6` also
  Paradox, and before `version: 5` the scythes, axes and the trident.
- Before `version: 8`, the long titles in `weapons.yml` become short ones, for example "Deep" instead of "Sovereign of
  the Deep". Titles that you wrote yourself stay.
- Before `version: 10`, Thornfang, Seraphim and Verdant Fang get stronger hits and new abilities, and before
  `version: 11` also Stormcaller, Glacial Edge, Abyssal Verdict and Tidecaller, and before `version: 12` Sunbreaker
  and Astral Devourer. Hits or abilities that you changed
  yourself stay, and the log names them.
- Before `version: 14`, all swords but Echo Saber stop ignoring armor. Each gets a strength of its own instead, and Echo
  Saber and Blood Oath get stronger. Hits, abilities, `attack-damage` and `attack-speed` that you changed yourself stay,
  and the log names them. To see the new ones, rename `weapons.yml` and restart: that
  creates a new file.
- Before `version: 6`, Void Reaver, Blood Oath and Seraphim get their new abilities and ordinary hits, with new
  texts, sounds and particles, before `version: 5` also Echo Saber and Tidecaller. If you had changed the values of
  these swords, copy them from the previous file. Files with `version: 2` or `3` also get the new recipes, and their legendary weapons
  become mythical. Everything else stays. A file from before that is replaced.
- Before `version: 15`, Skypiercer, Phoenix Lance, Lunaris, Duskbringer, Eclipse Twinblade and Phantom String stop
  ignoring armor as well. `delayed-damage`, `speed-damage` and `mark-damage` work like any other hit now. Only
  `echo-damage`, `echo-percent` and `bleed-piercing-damage` ignore armor.
- Before `version: 16`, the same six weapons become stronger. New settings are `behind-damage` and
  `delayed-splash-damage` for hits, `umbra` and `umbra-damage` for Total Eclipse, `heal` for Phoenix Flight and `mark`
  for Moonfall.
- Before `version: 17`, the other scythes, the axes, Leviathan and the ability of Paradox become stronger. New settings
  are `elytra-shut` for Time Stop, `root` and `root-damage` for Ancient Treefall, `strikes` for Blood Hunt (how often the
  same enemy can be struck) and `interval` for Maelstrom.
- Before `version: 18`, Eclipse Twinblade gets a new ability, Total Eclipse. `totality` is how long enemies hang below the
  black sun, `beams` and `beam-damage` are what happens to them in the meantime, and `crescent-damage` and
  `crescent-range` belong to the crescents afterwards. `sky-range` is how far away players see the sky turn dark; 0 turns
  that off.
- Weapons that players already have get the new text, damage and speed as soon as somebody carries them. Their name,
  enchantments and owner stay. The same happens when you change these values in `weapons.yml`.
- `messages.yml` gets the new texts. The announcement of a crafted weapon only changes if you had not changed it.

The previous files stay in the folder as `config-old.yml`, `weapons-old.yml` and `messages-old.yml`
(`-old-2` and so on if those already exist).

**If players already have weapons, tell them before the update.** Every close and range weapon will exist only
once. If two players have an Echo Saber, it belongs to the one who carries it first after the update. The
other one falls to the ground and despawns, and so does a second sword of the same player. To avoid that, set
`ownership.enabled` to `false` in the new `config.yml` before players join.

## Existing weapons

Existing weapons keep the text and damage they were created with, so older ones may still say "LEGENDARY".
They count as mythical. New ability values apply to them immediately.

## Commands

| Command | Permission | Default |
|---|---|---|
| `/ak` or `/ak menu` | `akashic.menu` | everyone |
| `/ak recipe <weapon>` | `akashic.menu` | everyone |
| `/ak list` | `akashic.menu` | everyone |
| `/ak owners` | `akashic.menu` | everyone |
| `/ak recall` | `akashic.recall` | everyone |
| `/ak release <weapon>` | `akashic.release` | everyone, for their own weapons |
| `/ak give <player> <weapon\|all>` | `akashic.give` | operators |
| `/ak reset <player>` | `akashic.reset` | operators |
| `/ak reload` | `akashic.reload` | operators |

Other permissions: `akashic.use` (use abilities, everyone), `akashic.bypass.cooldown` (nobody, not even
operators), `akashic.bypass.limit` (carry and own any number of weapons, nobody),
`akashic.release.others` (release weapons of others, operators) and `akashic.admin` (everything
except the bypasses, operators).

In the menu, a left click shows the recipe. Players with `akashic.give` take a copy with a right click.

# Akashic

Mythical weapons with special abilities for Paper and Purpur servers.

![All weapons](docs/preview.gif)

> **Status: in testing.** The first build was tried on a Paper 1.21.11 server. What changed since then is
> only covered by automated tests on a simulated server. Use a test server first.

- 40 weapons: 14 swords, 5 scythes, 3 great axes, 2 axes, 3 spears, a trident, 6 bows and 6 pickaxes. Each has
  its own ability, animated texture and recipe. Spears need Minecraft 1.21.11 or later.
- All except the pickaxes also have their own effect on ordinary hits and give their owner a title.
- Gemini is a pair, with a sword in each hand. The left one follows every hit by itself.
- Axes and great axes fell whole trees.
- Swords, scythes, axes, spears and bows exist once per server. The first player who crafts one owns it, everybody
  hears about it, and nobody else can take, use or craft it. `/ak owners` shows who has what.
- Damage, range, cooldown, sounds, particles, recipes and texts are all in YAML files.
- Works together with [BurEnchant](https://github.com/alzidaneMhs/BurEnchant): its enchantments go on
  the weapons, and the plugins do not set each other off. BurEnchant is optional.
- With BurCore, which is optional too, other plugins know which weapon takes part in a hit.
- Abilities respect protection plugins, PvP settings, teams, pets and walls.

## Quick start

1. Put `Akashic-0.1.0.jar` into `plugins/` and start the server.
2. Give the players the resource pack: `plugins/Akashic/Akashic-ResourcePack.zip`. Without it the weapons
   work but look like netherite items. To have the server send it, upload the file somewhere with a
   direct download link and set `resource-pack.url` in `config.yml`.
3. `/ak` opens the catalog. Click a weapon to see its recipe. `/ak give <player> echo_saber` gives a weapon.
4. Right-click to use an ability. Bows: sneak and shoot a fully drawn arrow. Trident and spears: sneak and
   right-click.

## Requirements

- Paper or Purpur, 1.21 to 26.4.1. See [compatibility](docs/COMPATIBILITY.md) for what was checked.
- Java 21 for 1.21.x servers, Java 25 for 26.x servers.
- To use it together with BurEnchant: a BurEnchant build from December 27, 2026 or later.

## Documentation

- [Weapons](docs/WEAPONS.md)
- [Configuration, commands and permissions](docs/CONFIGURATION.md)
- [Compatibility](docs/COMPATIBILITY.md)
- [Developer API](docs/DEVELOPER_API.md)
- [Testing on a server](docs/TESTING.md)

## Build

Building needs JDK 25, because the compatibility check reads the 26.x API.

```
./gradlew build
```

This writes the plugin and `Akashic-ResourcePack.zip` to `build/libs/`, runs the tests and compiles the
sources against newer Paper APIs. `libs/BurEnchant-0.1.0.jar` is only used for compiling and testing.

If Gradle stops with `Unable to establish loopback connection` on Windows (PowerShell):

```
$env:JAVA_TOOL_OPTIONS = '-Djdk.net.unixdomain.tmpdir=C:\Users\Public'
```

The textures are drawn by `tools/textures.py` (Python with Pillow).

## License

[MIT](LICENSE)

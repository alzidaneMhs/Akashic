# Changelog

## 0.1.0 (unreleased)

- 14 swords, 5 scythes, 3 great axes, 2 axes, 3 spears, a trident, 6 bows and 6 pickaxes, all mythical, with
  abilities, recipes and animated textures. The spears need Minecraft 1.21.11 or later.
- Gemini, a pair of swords. Only the right one is an item that somebody owns. The left one appears with it.
- Every sword is good at something else, and of all weapons only Echo Saber ignores armor. Before, most of them did, so
  there was no reason to choose it. Echo Saber and Blood Oath are stronger.
- Eclipse Twinblade, Duskbringer, the three spears and Phantom String can keep up with the swords. Both blades of
  Eclipse Twinblade cut everybody around and get stronger after the eclipse, Duskbringer is deadly from behind, Phoenix
  Lance heals and likes speed, and Moonfall leaves marks.
- Soulreaper, Crimson Moon, Autumn's End, all axes and Leviathan can keep up as well. World Rend erupts below everybody
  it throws up, the wyrms burst around their prey, and the roots, axes and jaws no longer miss whoever walks on.
- Eclipse Twinblade has a new ability, Total Eclipse. Sun and moon draw everybody in, meet, and fall on those who hang
  below them under a dark sky. Afterwards every swing sends out a crescent of light.
- Nobody escapes from Paradox any more. While time stands still, elytra shut and fireworks, horses and ender pearls are
  of no use, and the blades hang around their target wherever it is. They also hurt about twice as much. Other abilities
  that hold somebody shut elytra as well.
- Weapons that players already have get the texts and values of a new version by themselves.
- Axes and great axes fell whole trees.
- Weapons other than pickaxes and the trident exist once and belong to the player who crafted them.
- Recipes made of rare items, such as nether stars, netherite and trophies from bosses and structures.
- Own effect for ordinary hits of each weapon except the pickaxes.
- Titles and crafting announcements.
- Weapon catalog menu with categories, recipes and owners, and the `/akashic` (`/ak`) commands.
- Resource pack for Minecraft 1.21 to 26.4.1.
- Abilities send at most 400 particle effects in one tick, only to players nearby, and show less by themselves while the
  server is slow. Before, a single ability could send more than 1700. What abilities do has not changed.
- Swords and blocks that fly through the air send up to half as much, and small ones move in longer steps while the
  server is slow. Rings and clouds that turn slowly need half as many steps.
- Blocks and blades that only turn no longer send their position again and again.
- Abilities look for targets in a much smaller area, without missing anybody.
- Crimson Moon no longer gets stuck when it is thrown against a wall.
- The log tells when Akashic needed long for a tick, and how much of a slow tick it was.
- Integration with BurEnchant.
- Connects to BurCore, if it is installed, and tells it which weapon has hit.
- API for other plugins.

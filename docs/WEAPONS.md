# Weapons

The values are the defaults from `weapons.yml`. All weapons are mythical. Abilities start with a right-click,
except those of bows (sneak and shoot a fully drawn arrow), the trident and spears (sneak and right-click).

## Swords

| Weapon | ID | Ability | Cooldown | Effect |
|---|---|---|---|---|
| Echo Saber | `echo_saber` | Echo Strike | 12 s | Three waves of sound fly forward with shadows of the saber and ignore armor. In the end everyone they touched bursts with sound. |
| Sunbreaker | `sunbreaker` | Solar Burst | 18 s | A sun rises above you and follows you for four seconds. Twice a second it burns whoever you look at, up to 20 blocks away, and everybody within seven blocks of you. Then it falls on the enemy you looked at and explodes. Nobody can move for a moment after the first ray. |
| Thornfang | `thornfang` | Thorn Prison | 14 s | A cage of briars grows where you look, up to 18 blocks away. It holds everybody inside, and whoever comes in later, and stabs them. In the end a huge flower opens. For six seconds, thorns hurt whoever strikes you. |
| Tidecaller | `tidecaller` | Tidal Wave | 16 s | A wall of water rolls 18 blocks away with everybody in its way and breaks. Then it comes back to you and brings them along, and they cannot move for a moment. |
| Void Reaver | `void_reaver` | Void Collapse | 18 s | Rifts open all around the place you look at. The void holds everybody there while a blade shoots out of every rift. Then it all collapses. Whoever was in it cannot regain health for six seconds. |
| Glacial Edge | `glacial_edge` | Absolute Zero | 18 s | Everybody where you look, up to 18 blocks away, freezes into a block of ice. They cannot move and swing their weapons much more slowly. After 2.5 seconds the ice shatters. |
| Blood Oath | `blood_oath` | Blood Pact | 20 s | You give a tenth of your health and get golden hearts. Your next hit is much stronger and drinks the blood of everybody around its target. What does not fit into your health becomes more golden hearts. |
| Seraphim | `seraphim` | Divine Judgment | 18 s | Light holds everybody where you look, up to 24 blocks away. Six blades fall from the sky, then a giant one together with a halo. The ground stays holy for five seconds: it burns enemies and heals you. You get golden hearts and five seconds of Resistance. |
| Verdant Fang | `verdant_fang` | Nature's Wrath | 16 s | Roots run eleven blocks in all directions and seize up to six enemies, while a snake of venom winds around you. Their venom brings you health. In the end fangs snap shut around everybody. |
| Stormcaller | `stormcaller` | Thunderclap | 16 s | A thundercloud appears up to 20 blocks away. It stuns enemies, follows the nearest one and strikes seven times, the last time much harder. You are faster for four seconds. |
| Abyssal Verdict | `abyssal_verdict` | Execution Mark | 18 s | Chains drag the enemy you look at to you, from up to 22 blocks away. After three seconds a giant blade falls on it, or as soon as you strike it. It hurts more below half health, and also hurts others nearby. |
| Astral Devourer | `astral_devourer` | Event Horizon | 20 s | A black hole opens where you look, up to 20 blocks away. For 2.5 seconds it pulls enemies in and heals you. Then it collapses, and six stars fall one after another on the enemies it held. |
| Paradox | `paradox` | Time Stop | 18 s | Time stops for everybody around you, and blades gather around each of them. Until the last blade has struck nobody walks, flies, rides or teleports away, elytra shut and stay shut for two more seconds, and arms are heavy. Up to four hearts that you lost in between come back. |
| Gemini | `gemini` | Binary Star | 18 s | Both blades fly to where you look, up to 20 blocks away, and circle everybody there like two stars, one of fire and one of ice. After two seconds they cross and everything bursts. Nobody can move in the meantime. Needs both blades. |

Of all weapons only Echo Saber ignores armor. Against all others armor, Protection and shields help, also against their
abilities. Poison, wither and fire are effects of Minecraft and work as always. Each sword is good at something else:

| Sword | Best against | What makes it special |
|---|---|---|
| Echo Saber | heavy armor | It is the only one that ignores armor, and the thicker the armor, the louder its echo. Against somebody without armor others are better. |
| Sunbreaker | groups, those who run | Everything burns, and burning enemies take far more damage. |
| Thornfang | a single enemy in a long fight | Every hit makes the next ones stronger. |
| Tidecaller | groups | Every second hit is a high wave that heals you. |
| Void Reaver | those who heal | Slow and heavy. Nobody regains health after a hit, whether from food, potions or golden apples. |
| Glacial Edge | fast fighters | Frozen enemies hardly move, swing more slowly and take more damage. |
| Blood Oath | anybody, when you are almost dead | The less health you have, the harder it hits, and it gives you health back. |
| Seraphim | the undead, bosses | You last the longest: it heals with every hit and protects you. |
| Verdant Fang | groups | Venom spreads, and poisoned enemies take more damage. |
| Stormcaller | groups, quick fights | The fastest one. Lightning jumps from every hit to three others. |
| Abyssal Verdict | the weak | Executes everybody below half health. |
| Astral Devourer | crowds | The more enemies are close, the harder it hits all of them. |
| Paradox | a single enemy | Every third hit in a row has the strength of all three. |
| Gemini | a single enemy | Strikes twice with every click. |

Nobody teleports out of the abilities of Thornfang, Seraphim, Verdant Fang, Stormcaller, Glacial Edge, Abyssal Verdict,
Tidecaller, Sunbreaker, Astral Devourer and Gemini: not endermen, and not players with
ender pearls or chorus fruit. Commands still work. Mobs in `crowd-control-resistance` are held for a shorter time or
not at all.

### Gemini, a pair of swords

Gemini has a blade for each hand, but it is one item: the right blade. It is crafted, owned, enchanted, repaired and
recalled like any other sword, and counts as one weapon.

- While you hold it, the left blade appears in your left hand, if that hand is empty. When you put the right one away,
  the left one disappears.
- The left blade cannot be moved, dropped, swapped or put into anything, and it is not there when you die or leave. A
  copy of it falls apart at once. So nobody can lose half of the pair or double it.
- The key for swapping hands (F) still works for other plugins, such as the skills of BurPath (sneak + F).
- If you carry a shield, a totem or anything else in your left hand, that stays there. Gemini is then an ordinary sword
  without the second strike and without its ability.
- Left click: the right blade strikes, and the left one follows by itself a moment later. It does not set off
  enchantments.

## Scythes

They swing more slowly than swords and hit harder. Eclipse Twinblade is the double scythe.

| Weapon | ID | Ability | Cooldown | Effect |
|---|---|---|---|---|
| Soulreaper | `soulreaper` | Soul Harvest | 14 s | A huge blade goes once around you and cuts enemies below 40 % of their health deeper. The souls of all it touches heal you. |
| Crimson Moon | `crimson_moon` | Blood Moon | 15 s | Throws the scythe under a red moon. It cuts everybody on its way out and back, and their blood heals you. |
| Duskbringer | `duskbringer` | Dusk Step | 10 s | You step past everybody in front of you and stand behind them. A moment later all cuts open at once and bring darkness. |
| Autumn's End | `autumns_end` | Autumn Tempest | 16 s | A storm of leaves wanders forward, pulls enemies in and throws them away when it tears apart. |
| Eclipse Twinblade | `eclipse_twinblade` | Total Eclipse | 20 s | Sun and moon dance around you with your blades and draw everybody in. The sun burns, the moon heals you. Then they meet, the sky turns dark, and your enemies hang in the air below the black sun until it falls on them. For ten seconds both blades are stronger and every swing sends out a crescent that cuts everybody up to ten blocks ahead. |

## Great axes and axes

Great axes hit hardest and are slow, axes are a little faster. Both fell trees: break one log, and the whole
tree comes down with its leaves. Only trees with natural leaves count, so houses are safe. Sneak to break a
single log.

**Great axes**

| Weapon | ID | Ability | Cooldown | Effect |
|---|---|---|---|---|
| Worldsplitter | `worldsplitter` | World Rend | 16 s | The ground tears open in front of you and throws enemies into the air. It erupts below all of them and at the end of the crack. |
| Wyrmcleaver | `wyrmcleaver` | Twin Wyrms | 16 s | Two dragon spirits wind around each other. They burst around the first enemy that both have bitten. |
| Ragnarok | `ragnarok` | Rain of Axes | 20 s | Axes rain down where you look and pin down whom they hit, until the last one falls. That one is giant and brings lightning. |

**Axes**

| Weapon | ID | Ability | Cooldown | Effect |
|---|---|---|---|---|
| Elderwood | `elderwood` | Ancient Treefall | 15 s | An ancient tree grows in an instant. Its roots hold everybody in front of you until it falls on them. |
| Bloodhowl | `bloodhowl` | Blood Hunt | 14 s | Throws the axe. It strikes six times, jumps between all enemies nearby and brings their blood back to you. A single enemy is struck three times. |

## Spears

Spears need Minecraft 1.21.11 or later. On older servers the plugin leaves them out.

| Weapon | ID | Ability | Cooldown | Effect |
|---|---|---|---|---|
| Skypiercer | `skypiercer` | Sky Dive | 12 s | Throws you high into the sky. From there you dive where you look and fling everybody away where you land. |
| Phoenix Lance | `phoenix_lance` | Phoenix Flight | 15 s | You get health back and rush forward as a phoenix, through everybody in your way. The air behind you keeps burning for three seconds. |
| Lunaris | `lunaris` | Moonfall | 16 s | Spears of moonlight fall in a line towards the place you look at. The last one is giant and marks everybody it hits. |

They move like every spear: a left click stabs, and holding the right mouse button charges. That is why their
abilities need sneaking and a right-click. The damage of a charge comes from the game and grows with your speed.
The effects below are added to it, at most every 0.75 seconds for each enemy.

A player has room for one close weapon, so a spear takes the place of a sword, scythe or axe.

## Trident

| Weapon | ID | Ability | Cooldown | Effect |
|---|---|---|---|---|
| Leviathan | `leviathan` | Maelstrom | 18 s | A whirlpool holds and grinds everybody where you look, until a leviathan closes its jaws around them. |

Leviathan does everything an ordinary trident does and always comes back like one with Loyalty III.
Holding the right mouse button throws it, so its ability needs sneaking and a right-click.

## Bows

| Weapon | ID | Ability | Cooldown | Effect |
|---|---|---|---|---|
| Solstice Bow | `solstice_bow` | Solar Arrow | 14 s | The arrow explodes in sunfire where it lands. |
| Phantom String | `phantom_string` | Phantom Shot | 16 s | The arrow flies through up to five enemies and hardly loses any strength. |
| Wildheart Longbow | `wildheart_longbow` | Vine Snare | 18 s | Roots grow where the arrow lands. They hold enemies and hurt them. |
| Winter's Grasp | `winters_grasp` | Frost Barrage | 20 s | Shoots five arrows in a row that slow enemies. |
| Bloodstring | `bloodstring` | Blood Piercer | 17 s | The arrow deals much more damage and heals you for a part of it. |
| Tempest Arc | `tempest_arc` | Thunder Volley | 19 s | Lightning strikes the enemy you hit and jumps to others right beside it. |

## Titles and ordinary hits

Every weapon except the pickaxes gives its owner a title. Ordinary hits also have an effect, if the swing was
fully charged. For bows the arrow has to be fully drawn, shot without sneaking. A thrown Leviathan counts too.

| Weapon | Title | Ordinary hits |
|---|---|---|
| Echo Saber | Echo | An echo follows every hit and ignores armor. The thicker the armor, the louder the echo. |
| Sunbreaker | Sun | Hits set enemies on fire and hurt burning ones far more. The flames leap to others. |
| Thornfang | Thorn | Every hit leaves a thorn in the enemy, up to five. Each one makes your next hits stronger. |
| Tidecaller | Tide | Hits wash over everybody close. Every second one is a high wave that heals you. |
| Void Reaver | Void | Hits are slow and heavy, wither enemies and drag them closer. Whoever is hit cannot regain health for four seconds. |
| Glacial Edge | Frost | Hits freeze enemies and make their arms slow. Frozen ones take more damage. |
| Blood Oath | Blood | Hits give you a third of their damage as health, at full health as golden hearts, up to three. The less health you have left, the harder you hit. |
| Seraphim | Angel | Every hit heals you and reveals the enemy. The undead suffer far more. |
| Verdant Fang | Venom | Venom splashes over everybody close. Poisoned ones take more damage, and you regenerate. |
| Stormcaller | Storm | The fastest of all swords. Every hit calls lightning that jumps to up to three others. |
| Abyssal Verdict | Judge | Hits darken the sight and weaken enemies. Whoever has less than half of their health left is executed. |
| Astral Devourer | Nova | Hits pull enemies together. The more there are, the harder you hit all of them. |
| Paradox | Aeon | Every third hit in a row on the same enemy has the strength of all three. |
| Gemini | Twin | The left blade follows every hit by itself. The right one burns, and enemies get slower. |
| Soulreaper | Soul | Hits wither enemies, heal you a little and finish the weak ones. |
| Crimson Moon | Omen | Hits make enemies bleed and give you their blood. |
| Duskbringer | Dusk | A second cut follows out of the dark. Hits from behind are deadly. |
| Autumn's End | Gale | Hits stir up a wind that cuts the target a second time, and everybody around. |
| Eclipse Twinblade | Umbra | Both blades cut everybody around you, and the second one as deep as the first. |
| Worldsplitter | Quake | The heaviest blow of all. It burns everybody nearby and slows the target. |
| Wyrmcleaver | Wyrm | Hits burn like the breath of a dragon and weaken. |
| Ragnarok | Doom | Lightning strikes whom you hit and jumps to others. |
| Elderwood | Elder | Roots grab whom you hit, and the forest heals you. |
| Bloodhowl | Rage | Hits steal life, and are fatal for the wounded. |
| Skypiercer | Sky | Wind follows every stab and cuts whoever stands behind. |
| Phoenix Lance | Ember | Hits burn. The faster you move, the harder you hit. |
| Lunaris | Luna | Hits mark an enemy. The next one is much stronger. |
| Leviathan | Deep | Hits and throws carry lightning and the weight of the sea. |
| Solstice Bow | Dawn | Arrows set enemies on fire. The flames leap to others. |
| Phantom String | Ghost | A phantom follows every arrow and strikes a second time. |
| Wildheart Longbow | Wild | Arrows poison and slow enemies. |
| Winter's Grasp | Snow | Arrows freeze and slow enemies. |
| Bloodstring | Vein | Arrows make enemies bleed and heal you a little. |
| Tempest Arc | Bolt | Some arrows call lightning that jumps to others. |

Each of these weapons except Leviathan exists only once on a server. See
[ownership](CONFIGURATION.md#ownership).

## Pickaxes

| Weapon | ID | Ability | Cooldown | Effect |
|---|---|---|---|---|
| Sunforged Pickaxe | `sunforged_pickaxe` | Solar Excavation | 25 s | Mine much faster for a short time. |
| Voidbreaker | `voidbreaker` | Void Extraction | 30 s | For a short time ores may give an extra item. |
| Frostbite Drill | `frostbite_drill` | Permafrost Mining | 22 s | Mine stone and ores faster for a short time. |
| Emerald Excavator | `emerald_excavator` | Greed of the Grove | 28 s | For a short time ores may give an extra item. |
| Infernal Crusher | `infernal_crusher` | Magma Impact | 18 s | Breaks the block you look at in an instant. |
| Titan's Relic | `titans_relic` | Titan's Might | 32 s | Mine stone and ores much faster for a short time. Ores may give an extra item. |

## Recipes

Players see them in the game: click a weapon in `/ak`, or use `/ak recipe <weapon>`.

Every recipe has the same layout. No item is needed more than twice.

| | | |
|---|---|---|
| corner A | above | corner B |
| nether star | **middle** | nether star |
| corner B | block of netherite | corner A |

| Weapon | Middle | Above | Corner A (2) | Corner B (2) |
|---|---|---|---|---|
| Echo Saber | netherite sword | music disc "5" | echo shard | goat horn |
| Sunbreaker | netherite sword | enchanted golden apple | gilded blackstone | totem of undying |
| Thornfang | netherite sword | wild armor trim | wither rose | spore blossom |
| Tidecaller | netherite sword | heart of the sea | nautilus shell | sponge |
| Void Reaver | netherite sword | elytra | shulker shell | wither rose |
| Glacial Edge | netherite sword | heart of the sea | diamond block | nautilus shell |
| Blood Oath | netherite sword | rib armor trim | wither skeleton skull | ghast tear |
| Seraphim | netherite sword | enchanted golden apple | totem of undying | ghast tear |
| Verdant Fang | netherite sword | sniffer egg | spore blossom | turtle scute |
| Stormcaller | netherite sword | creeper head | breeze rod | phantom membrane |
| Abyssal Verdict | netherite sword | ward armor trim | sculk catalyst | nautilus shell |
| Astral Devourer | netherite sword | dragon head | dragon's breath | shulker shell |
| Paradox | netherite sword | recovery compass | sniffer egg | totem of undying |
| Gemini | netherite sword | another netherite sword | ancient debris | heart of the sea |
| Soulreaper | netherite hoe | silence armor trim | wither skeleton skull | echo shard |
| Crimson Moon | netherite hoe | piglin head | ghast tear | wither rose |
| Duskbringer | netherite hoe | eye armor trim | phantom membrane | shulker shell |
| Autumn's End | netherite hoe | music disc "Relic" | torchflower | pitcher plant |
| Eclipse Twinblade | netherite hoe | beacon | enchanted golden apple | dragon's breath |
| Worldsplitter | netherite axe | heavy core | ancient debris | totem of undying |
| Wyrmcleaver | netherite axe | dragon head | elytra | dragon's breath |
| Ragnarok | netherite axe | bolt armor trim | ominous trial key | goat horn |
| Elderwood | netherite axe | sniffer egg | totem of undying | spore blossom |
| Bloodhowl | netherite axe | raiser armor trim | wolf armor | wither rose |
| Skypiercer | netherite spear | elytra | breeze rod | ominous trial key |
| Phoenix Lance | netherite spear | beacon | totem of undying | ghast tear |
| Lunaris | netherite spear | heart of the sea | echo shard | phantom membrane |
| Leviathan | trident | conduit | heart of the sea | nautilus shell |
| Solstice Bow | bow | beacon | ancient debris | phantom membrane |
| Phantom String | bow | elytra | phantom membrane | echo shard |
| Wildheart Longbow | bow | totem of undying | turtle scute | goat horn |
| Winter's Grasp | bow | conduit | diamond block | ghast tear |
| Bloodstring | bow | flow armor trim | ghast tear | wither rose |
| Tempest Arc | bow | trident | breeze rod | goat horn |
| Sunforged Pickaxe | netherite pickaxe | music disc "Pigstep" | ancient debris | gilded blackstone |
| Voidbreaker | netherite pickaxe | spire armor trim | shulker shell | echo shard |
| Frostbite Drill | netherite pickaxe | heart of the sea | diamond block | breeze rod |
| Emerald Excavator | netherite pickaxe | vex armor trim | emerald block | totem of undying |
| Infernal Crusher | netherite pickaxe | snout armor trim | ancient debris | wither skeleton skull |
| Titan's Relic | netherite pickaxe | heavy core | ominous trial key | ancient debris |

Weapons cannot be used as an ingredient. In an anvil, a weapon can be combined with enchanted books and
with the same weapon, but not with another one.

# Weapons

The values are the defaults from `weapons.yml`. All weapons are mythical. Abilities start with a right-click,
except those of bows (sneak and shoot a fully drawn arrow), the trident and spears (sneak and right-click).

## Swords

| Weapon | ID | Ability | Cooldown | Effect |
|---|---|---|---|---|
| Echo Saber | `echo_saber` | Echo Strike | 14 s | Three waves of sound fly forward with shadows of the saber and ignore armor. In the end everyone they touched bursts with sound. |
| Sunbreaker | `sunbreaker` | Solar Burst | 18 s | A sun rises above you and follows you for four seconds. Twice a second it burns whoever you look at, up to 20 blocks away, and everybody within seven blocks of you. Then it falls on the enemy you looked at and explodes. All of it ignores armor, and nobody can move for a moment after the first ray. |
| Thornfang | `thornfang` | Thorn Prison | 14 s | A cage of briars grows where you look, up to 18 blocks away. It holds everybody inside, and whoever comes in later, and stabs them through their armor. In the end a huge flower opens. For six seconds, thorns hurt whoever strikes you. |
| Tidecaller | `tidecaller` | Tidal Wave | 16 s | A wall of water rolls 18 blocks away with everybody in its way and breaks. Then it comes back to you and brings them along, and they cannot move for a moment. All of it ignores armor. |
| Void Reaver | `void_reaver` | Void Collapse | 18 s | Rifts open all around the place you look at. The void holds everybody there while a blade shoots out of every rift and ignores armor. Then it all collapses. |
| Glacial Edge | `glacial_edge` | Absolute Zero | 18 s | Everybody where you look, up to 18 blocks away, freezes into a block of ice. They cannot move and swing their weapons much more slowly. After 2.5 seconds the ice shatters. All of it ignores armor. |
| Blood Oath | `blood_oath` | Blood Pact | 24 s | You give a tenth of your health and get golden hearts. Your next hit is much stronger, partly ignores armor, and drinks the blood of everybody around its target. What does not fit into your health becomes more golden hearts. |
| Seraphim | `seraphim` | Divine Judgment | 18 s | Light holds everybody where you look, up to 24 blocks away. Six blades fall from the sky, then a giant one together with a halo. Part of it ignores armor. The ground stays holy for five seconds: it burns enemies and heals you. You get golden hearts. |
| Verdant Fang | `verdant_fang` | Nature's Wrath | 16 s | Roots run eleven blocks in all directions and seize up to six enemies, while a snake of venom winds around you. Venom ignores armor and brings you health. In the end fangs snap shut around everybody. |
| Stormcaller | `stormcaller` | Thunderclap | 16 s | A thundercloud appears up to 20 blocks away. It stuns enemies, follows the nearest one and strikes seven times, the last time much harder. All of it ignores armor. You are faster for four seconds. |
| Abyssal Verdict | `abyssal_verdict` | Execution Mark | 18 s | Chains drag the enemy you look at to you, from up to 22 blocks away. After three seconds a giant blade falls on it, or as soon as you strike it. That ignores armor, hurts more below half health, and also hurts others nearby. |
| Astral Devourer | `astral_devourer` | Event Horizon | 20 s | A black hole opens where you look, up to 20 blocks away. For 2.5 seconds it pulls enemies in and heals you. Then it collapses, and six stars fall one after another on the enemies it held. All of it ignores armor. |
| Paradox | `paradox` | Time Stop | 18 s | Time stops for everybody around you, and blades gather in the air. They all strike when it runs again and ignore armor. Up to four hearts that you lost in between come back. |

Nobody teleports out of the abilities of Thornfang, Seraphim, Verdant Fang, Stormcaller, Glacial Edge, Abyssal Verdict,
Tidecaller, Sunbreaker and Astral Devourer: not endermen, and not players with
ender pearls or chorus fruit. Commands still work. Mobs in `crowd-control-resistance` are held for a shorter time or
not at all.

## Scythes

They swing more slowly than swords and hit harder. Eclipse Twinblade is the double scythe.

| Weapon | ID | Ability | Cooldown | Effect |
|---|---|---|---|---|
| Soulreaper | `soulreaper` | Soul Harvest | 16 s | A huge blade goes once around you and cuts weak enemies deeper. The souls of all it touches heal you. |
| Crimson Moon | `crimson_moon` | Blood Moon | 15 s | Throws the scythe under a red moon. It cuts everybody on its way out and back, and their blood heals you. |
| Duskbringer | `duskbringer` | Dusk Step | 12 s | You step past everybody in front of you. A moment later all cuts open at once and bring darkness. |
| Autumn's End | `autumns_end` | Autumn Tempest | 18 s | A storm of leaves wanders forward, pulls enemies in and throws them away when it tears apart. |
| Eclipse Twinblade | `eclipse_twinblade` | Eclipse Waltz | 24 s | Both blades dance around you for three seconds, then an eclipse falls on everybody nearby. |

## Great axes and axes

Great axes hit hardest and are slow, axes are a little faster. Both fell trees: break one log, and the whole
tree comes down with its leaves. Only trees with natural leaves count, so houses are safe. Sneak to break a
single log.

**Great axes**

| Weapon | ID | Ability | Cooldown | Effect |
|---|---|---|---|---|
| Worldsplitter | `worldsplitter` | World Rend | 18 s | The ground tears open in front of you and throws enemies into the air. The end of the crack erupts. |
| Wyrmcleaver | `wyrmcleaver` | Twin Wyrms | 18 s | Two dragon spirits wind around each other, bite everybody in their way and burst together. |
| Ragnarok | `ragnarok` | Rain of Axes | 22 s | Axes rain down where you look. The last one is giant and brings lightning. |

**Axes**

| Weapon | ID | Ability | Cooldown | Effect |
|---|---|---|---|---|
| Elderwood | `elderwood` | Ancient Treefall | 16 s | An ancient tree grows in an instant and falls on everybody in front of you. |
| Bloodhowl | `bloodhowl` | Blood Hunt | 14 s | Throws the axe. It jumps to up to six enemies and brings their blood back to you. |

## Spears

Spears need Minecraft 1.21.11 or later. On older servers the plugin leaves them out.

| Weapon | ID | Ability | Cooldown | Effect |
|---|---|---|---|---|
| Skypiercer | `skypiercer` | Sky Dive | 15 s | Throws you high into the sky. From there you dive where you look and fling everybody away where you land. |
| Phoenix Lance | `phoenix_lance` | Phoenix Flight | 15 s | You rush forward as a phoenix, through everybody in your way. The air behind you keeps burning for three seconds. |
| Lunaris | `lunaris` | Moonfall | 16 s | Spears of moonlight fall in a line towards the place you look at, and the last one is giant. |

They move like every spear: a left click stabs, and holding the right mouse button charges. That is why their
abilities need sneaking and a right-click. The damage of a charge comes from the game and grows with your speed.
The effects below are added to it, at most every 0.75 seconds for each enemy.

A player has room for one close weapon, so a spear takes the place of a sword, scythe or axe.

## Trident

| Weapon | ID | Ability | Cooldown | Effect |
|---|---|---|---|---|
| Leviathan | `leviathan` | Maelstrom | 22 s | A whirlpool holds everybody where you look, until a leviathan closes its jaws around them. |

Leviathan does everything an ordinary trident does and always comes back like one with Loyalty III.
Holding the right mouse button throws it, so its ability needs sneaking and a right-click.

## Bows

| Weapon | ID | Ability | Cooldown | Effect |
|---|---|---|---|---|
| Solstice Bow | `solstice_bow` | Solar Arrow | 14 s | The arrow explodes in sunfire where it lands. |
| Phantom String | `phantom_string` | Phantom Shot | 16 s | The arrow flies through up to four enemies and loses strength with each. |
| Wildheart Longbow | `wildheart_longbow` | Vine Snare | 18 s | Roots grow where the arrow lands. They hold enemies and hurt them. |
| Winter's Grasp | `winters_grasp` | Frost Barrage | 20 s | Shoots five arrows in a row that slow enemies. |
| Bloodstring | `bloodstring` | Blood Piercer | 17 s | The arrow deals much more damage and heals you for a part of it. |
| Tempest Arc | `tempest_arc` | Thunder Volley | 19 s | Lightning strikes the enemy you hit and jumps to others right beside it. |

## Titles and ordinary hits

Every weapon except the pickaxes gives its owner a title. Ordinary hits also have an effect, if the swing was
fully charged. For bows the arrow has to be fully drawn, shot without sneaking. A thrown Leviathan counts too.

| Weapon | Title | Ordinary hits |
|---|---|---|
| Echo Saber | Echo | Every hit is followed by an echo of itself. |
| Sunbreaker | Sun | Hits set enemies on fire, and sunlight burns through armor. The flames leap to others. |
| Thornfang | Thorn | Hits leave thorns under the armor that make enemies bleed. |
| Tidecaller | Tide | Waves follow your hits through armor, wash over others and heal you. |
| Void Reaver | Void | Hits wither enemies and drag them towards you. A second cut out of the void ignores armor. |
| Glacial Edge | Frost | Hits freeze and slow enemies. Frost bites through their armor. |
| Blood Oath | Blood | Hits make enemies bleed and heal you. At full health they give you golden hearts instead, up to three. |
| Seraphim | Angel | Hits burn the undead, reveal enemies and heal you. A light follows each one and ignores armor. |
| Verdant Fang | Venom | Hits poison enemies through armor and let you regenerate. |
| Stormcaller | Storm | Six of ten hits call lightning that ignores armor and jumps to up to three others. |
| Abyssal Verdict | Judge | Hits darken the sight and weaken enemies, and a shadow cuts through armor. The weak are executed. |
| Astral Devourer | Nova | Hits burst like a small star, through armor, and pull others in. |
| Paradox | Aeon | Every third hit in a row on the same enemy strikes again with all three, and ignores armor. |
| Soulreaper | Soul | Hits wither enemies and finish the weak ones. |
| Crimson Moon | Omen | Hits make enemies bleed and give you their blood. |
| Duskbringer | Dusk | Hits bring darkness, and a second cut out of it. |
| Autumn's End | Gale | Hits stir up a wind that cuts everybody around. |
| Eclipse Twinblade | Umbra | Both blades cut, one right after the other. |
| Worldsplitter | Quake | Hits shake the ground and burn everybody on it. |
| Wyrmcleaver | Wyrm | Hits burn like the breath of a dragon and weaken. |
| Ragnarok | Doom | Lightning jumps from your hits to other enemies. |
| Elderwood | Elder | Roots grab whom you hit, and the forest heals you. |
| Bloodhowl | Rage | Hits steal life, and are fatal for the wounded. |
| Skypiercer | Sky | Wind follows every stab and pierces whoever stands behind. |
| Phoenix Lance | Ember | Hits burn, and hurt more the faster you move. |
| Lunaris | Luna | Hits mark an enemy. The next one ignores its armor. |
| Leviathan | Deep | Hits and throws carry lightning and the weight of the sea. |
| Solstice Bow | Dawn | Arrows set enemies on fire. The flames leap to others. |
| Phantom String | Ghost | Arrows are followed by a phantom that ignores armor. |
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

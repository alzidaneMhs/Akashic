# Testing Akashic and BurEnchant on a server

Use a test server, not one that people already play on. If time is short, do parts 1 to 3 on one version,
then parts 1 and 2 on another.

## 1. Install

1. Stop the server. Copy these two files into `plugins/`, replacing the old ones:
   - `Akashic/build/libs/Akashic-0.1.0.jar`
   - `BurEnchant/build/libs/BurEnchant-0.1.0.jar`

   Akashic updates its old settings files when the server starts. The previous ones are kept as
   `config-old.yml`, `weapons-old.yml` and `messages-old.yml`.
2. Copy `Akashic/build/libs/Akashic-ResourcePack.zip` into the `resourcepacks` folder of your Minecraft and
   turn it on in Options > Resource Packs.
3. Start the server. 1.21.x servers need Java 21, 26.x servers need Java 25.

The log must contain `Loaded 36 weapons.` and `Connected to BurEnchant.`, without errors from either plugin.

## 2. Looks

Make yourself an operator (`op <name>` in the console), then check:

- [ ] `/ak` opens a menu with 36 weapons. The tabs at the bottom show one category each. Every weapon has its
      own picture, not a plain netherite item and not a purple and black square.
- [ ] A left click on a weapon in `/ak` shows its recipe. A right click takes a copy (operators only).
- [ ] In creative mode, `/ak give <name> all` gives 36 weapons. In survival mode it gives only 9: one
      close weapon, one bow, the trident and the pickaxes.
- [ ] The pictures of all 36 weapons are animated, also of bows while they are being drawn.
- [ ] Bows change while being drawn and sit naturally in the hand.
- [ ] Scythes, axes and the trident are larger than swords, and the hand holds them at the handle. Eclipse
      Twinblade is held in the middle. Look at yourself with F5, and also at the left hand.
- [ ] Rename a weapon in an anvil. Its picture and ability still work.

## 3. Weapons

Carry only one or two weapons, switch to survival mode (`/gamemode survival`) and summon some zombies.
`/ak reset <name>` ends the cooldowns.

**Swords: right-click**

- [ ] Echo Saber: three waves with shadows of the saber, then everyone they hit bursts with sound
- [ ] Sunbreaker: an explosion around you sets enemies on fire
- [ ] Thornfang: enemies where you look are held and hurt repeatedly
- [ ] Tidecaller: a wall of water carries enemies along, then geysers throw them into the air
- [ ] Void Reaver: eight rifts open around the enemies, a blade flies out of each, then it collapses
- [ ] Glacial Edge: enemies are slowed
- [ ] Blood Oath: you lose a little health and get golden hearts. Your next hit is stronger, and blood flies to
      you from everybody near the target. Ordinary hits heal you, and give golden hearts at full health.
- [ ] Seraphim: light strikes down about a second after the click. Then small swords stand around the place for
      four seconds, which hurts enemies and heals you.
- [ ] Verdant Fang: roots hit at most five enemies, you get Regeneration
- [ ] Stormcaller: lightning hits at most four enemies and burns no blocks
- [ ] Abyssal Verdict: look at an enemy, right-click, then hit that enemy
- [ ] Astral Devourer: a black hole for about two seconds, then an explosion
- [ ] Paradox: a clock appears under you and enemies cannot move for two seconds. Blades hang around them and
      strike one after another. Health you lost in between comes back.
- [ ] Paradox: a circle around the enemy fills up with every hit, and the third one hurts much more
- [ ] Fight a friend in netherite armor with Protection IV. Echo Saber, Void Reaver, Blood Oath, Seraphim and
      Paradox should all have a fair chance. If one is too strong, lower its values in `weapons.yml`.

**Scythes: right-click**

- [ ] Soulreaper: a blade goes once around you, souls fly to you and heal you
- [ ] Crimson Moon: the scythe flies away and comes back, both ways hurt
- [ ] Duskbringer: you move past enemies without getting stuck in a wall, then the cuts open
- [ ] Autumn's End: the leaf storm moves, pulls enemies in and throws them away
- [ ] Eclipse Twinblade: two blades around you, then the eclipse

**Great axes and axes: right-click**

- [ ] Worldsplitter: a crack with rocks runs forward and erupts at the end. No block is changed.
- [ ] Wyrmcleaver: two dragons fly forward and explode
- [ ] Ragnarok: seven axes and a giant one fall where you look
- [ ] Elderwood: a tree grows and falls away from you, onto the enemies
- [ ] Bloodhowl: the axe jumps between enemies and comes back
- [ ] Right-clicking a log uses the ability and does not strip the log
- [ ] Breaking one log fells the whole tree. Try oak, a large jungle tree and one in the Nether.
- [ ] Sneaking breaks one log only, and a log house stays standing

**Trident**

- [ ] Leviathan: sneak and right-click opens the whirlpool, then the jaws close
- [ ] Without sneaking it is thrown and comes back

**Bows: sneak, draw fully, shoot**

- [ ] Solstice Bow: explodes where it lands
- [ ] Phantom String: flies through up to four enemies
- [ ] Wildheart Longbow: roots grow where the arrow lands
- [ ] Winter's Grasp: five arrows in a row, the four extra ones cannot be picked up
- [ ] Bloodstring: more damage, and it heals you
- [ ] Tempest Arc: lightning jumps to enemies beside the target
- [ ] Shooting without sneaking does not use the ability

**Pickaxes: right-click**

- [ ] Sunforged Pickaxe: clearly faster mining for about 8 seconds, then normal again
- [ ] Voidbreaker and Emerald Excavator: ores sometimes give one extra item
- [ ] Frostbite Drill and Titan's Relic: faster on stone and ores, not on wood
- [ ] Infernal Crusher: breaks one block at once, but no chests and no bedrock

**Ordinary hits: left-click after the swing has charged fully**

- [ ] Every sword has a slash in its own colors and its own effect. Sunbreaker burns, Glacial Edge freezes,
      Tidecaller pushes. [Weapons](WEAPONS.md) lists them all.
- [ ] Bows: draw fully without sneaking. The arrow leaves a trail and its effect fits the bow.
- [ ] Clicking quickly many times does not cause the effects.

**Crafting, titles and ownership** (with a second player, both in survival mode)

- [ ] The recipes in `/ak` need rare items only: two nether stars, a block of netherite and three kinds
      of items that fit the weapon. No item is needed more than twice.
- [ ] Craft a sword. Everybody sees the announcement in chat.
- [ ] The title is shown in chat, above the head and in the player list (Tab). It changes when you hold
      another weapon with a title.
- [ ] The other player cannot craft the same sword: the result stays empty and a message says who owns it.
- [ ] Put the sword into a chest, drop it, and put it into an item frame. The other player cannot take it.
- [ ] Put it on an armor stand. If the other player takes it, it returns to you.
- [ ] Die, also killed by the other player. You still have the sword.
- [ ] Put the sword into a chest and try to craft another sword or an axe. It does not work. A bow does.
- [ ] `/ak recall` brings the sword back. The one in the chest falls apart when you take it.
- [ ] `/ak owners` and the player head in `/ak` show the owner, also after a restart of the server.
- [ ] `/ak release echo_saber confirm`: the sword falls apart, and the other player can craft it.

**Rules**

- [ ] Leaving and joining again does not end a cooldown.
- [ ] Abilities hurt villagers, iron golems and other players, but not your own pets.
- [ ] Ice spikes, thorns, giant swords and black holes disappear after the ability.
- [ ] With WorldGuard or a similar plugin: abilities cannot hurt anyone or break blocks in protected areas.

## 4. Together with BurEnchant

- [ ] `/be give <name> executioner 1`, then put the book on Echo Saber in an anvil. Its name, text and
      picture stay.
- [ ] Vein Miner on Infernal Crusher: the ability breaks only one block, ordinary mining still breaks the
      whole vein.
- [ ] Auto Smelt and Telekinesis on Voidbreaker: extra items are smelted and go into the inventory.
- [ ] `/be` > Browse enchantments: the button "Found in" filters by where an enchantment is found.
- [ ] Create an enchantment with `/be create`. It is first in the list and marked as NEW.

## 5. BurEnchant books in the world

To save time, set all three `chance` values under `obtaining` in `plugins/BurEnchant/config.yml` to `100`,
then use `/be reload`. If the section is missing because the file is from an older version, rename
`config.yml` and use `/be reload` to create a new one.

- [ ] Loot: open a chest nobody has opened yet, for example after `/locate structure minecraft:shipwreck`. It
      contains one BurEnchant book.
- [ ] Trading: place a lectern near an unemployed villager until it becomes a librarian. The enchanted book
      it offers has a BurEnchant enchantment. If it offers no book, break the lectern and place it again.
- [ ] Enchanting table: enchant an Akashic sword and an ordinary book. Both get the vanilla enchantments and
      one from BurEnchant.
- [ ] Set `enabled` to `false` for one source at a time, then `/be reload`. Only that source stops, and old
      librarian offers can no longer be bought.
- [ ] `/be info inferno`: the three buttons for loot, trading and enchanting table work.

## 6. What to report

- Type and version of the server (from `/version`), and the Minecraft version you joined with.
- Which points failed, and what happened.
- `logs/latest.log` if there was an error, and a screenshot if something looks wrong.
- Which weapons are too strong or too weak. The values are in `plugins/Akashic/weapons.yml` and apply after
  `/ak reload`.

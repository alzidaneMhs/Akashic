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

The log must contain `Loaded 40 weapons.` (37 before Minecraft 1.21.11, which has no spears) and `Connected to BurEnchant.`, without errors from either plugin.

## 2. Looks

Make yourself an operator (`op <name>` in the console), then check:

- [ ] `/ak` opens a menu with all weapons. The tabs at the bottom show one category each. Every weapon has its
      own picture, not a plain netherite item and not a purple and black square.
- [ ] A left click on a weapon in `/ak` shows its recipe. A right click takes a copy (operators only).
- [ ] In creative mode, `/ak give <name> all` gives all weapons. In survival mode it gives only 9: one
      close weapon, one bow, the trident and the pickaxes.
- [ ] The pictures of all weapons are animated, also of bows while they are being drawn.
- [ ] Bows change while being drawn and sit naturally in the hand.
- [ ] Axes are larger than swords, and the hand holds them at the handle. Look at yourself with F5, and also at the
      left hand.
- [ ] Leviathan is longer than you are tall, and the hand holds it in the middle. In your own view you see all three
      points. While you hold the right mouse button to throw it, it points forward above your shoulder.
- [ ] Scythes are taller than you and held upright, with the blade above your head. Eclipse Twinblade is held in
      the middle, with one blade in front of you and one behind. Neither goes through your body, and in your own
      view the blade does not cover the crosshair.
- [ ] Spears are held like ordinary ones, with the tip forward. In the inventory they have another picture than in the
      hand: a larger head and a shorter shaft.
- [ ] Rename a weapon in an anvil. Its picture and ability still work.
- [ ] `/ak` has a golden frame with a gem at the top. All slots, buttons and items sit exactly in their places, also
      after changing the GUI scale in the video settings.
- [ ] Weapons nobody owns have a violet light, your own a golden one, and those of others a red one with a lock.
- [ ] The buttons are animated, and the one of the open page is golden.
- [ ] Left-click a weapon: its recipe shows it three times as large in a golden ring (Minecraft 1.21.2 or later).
- [ ] Tooltips in the menu have a golden frame, long ones as well as short ones.
- [ ] Without the resource pack the menu is an ordinary chest with a readable title.

## 3. Weapons

Carry only one or two weapons, switch to survival mode (`/gamemode survival`) and summon some zombies.
`/ak reset <name>` ends the cooldowns.

**Swords: right-click**

- [ ] Echo Saber: three waves with shadows of the saber, then everyone they hit bursts with sound
- [ ] Sunbreaker: a sun rises above you and follows you. It burns the enemy you look at and everybody near you, and
      after four seconds it falls on that enemy.
- [ ] Thornfang: a cage of briars grows up to 18 blocks away. Enemies in it are held for four seconds, then
      a huge flower opens. Mobs that strike you in the meantime are hurt.
- [ ] Tidecaller: a wall of water carries enemies away, breaks, and brings them back to you. Then they cannot
      move for a moment.
- [ ] Void Reaver: eight rifts open around the enemies, a blade flies out of each, then it collapses
- [ ] Glacial Edge: enemies up to 18 blocks away freeze into blocks of ice, which shatter after 2.5 seconds. Players in
      them swing their weapons more slowly.
- [ ] Blood Oath: you lose a little health and get golden hearts. Your next hit is stronger, and blood flies to
      you from everybody near the target. Ordinary hits heal you, and give golden hearts at full health.
- [ ] Seraphim: enemies up to 24 blocks away are held at once. Six swords fall around them, then a giant one
      together with a golden ring. The small swords and the ring stay for five seconds,
      which hurts enemies and heals you. You get golden hearts.
- [ ] Verdant Fang: roots hold at most six enemies within eleven blocks, a green snake winds around you, and
      teeth snap shut around the enemies in the end. You get a little health.
- [ ] Stormcaller: a cloud follows the nearest enemy and strikes seven times. It burns no blocks, and you run faster.
- [ ] Abyssal Verdict: look at an enemy up to 22 blocks away and right-click. Chains drag it to you, and a giant blade
      falls on it after three seconds, or when you hit it
- [ ] Astral Devourer: a black hole pulls enemies in for 2.5 seconds and heals you. Then it explodes, and six stars
      fall on them.
- [ ] Endermen cannot teleport away while Thornfang, Seraphim, Verdant Fang, Glacial Edge, Tidecaller, Stormcaller,
      Abyssal Verdict, Sunbreaker or Astral Devourer holds them, and players cannot use ender pearls.
- [ ] Paradox: a clock appears under you. Enemies cannot move until the last blade has struck, about 2.7 seconds, not even
      in the air. The blades hang right around them. Health you lost in between comes back.
- [ ] Paradox: use it on a friend who flies with elytra and fires rockets. They must stop in the air, hang there without
      shaking much, and fall afterwards. Two seconds later the elytra work again. Also try it while they ride a horse,
      and with an ender pearl. Nobody may be kicked for flying.
- [ ] Paradox: a circle around the enemy fills up with every hit, and the third one hurts much more
- [ ] Gemini: see below
- [ ] Fight a friend in netherite armor with Protection IV. Echo Saber should be one of the best there, and others
      should be better against somebody without armor. All swords and the three spears should have a fair chance,
      but only Echo Saber ignores armor. If one is too strong,
      lower its values in `weapons.yml`.

**Swords: what each one is good at**

- [ ] Echo Saber: hit somebody in netherite armor. A ring of sound follows a moment later and hurts through the armor.
- [ ] Sunbreaker: the second hit on a burning enemy hurts about twice as much as the first one.
- [ ] Thornfang: with every hit there is one more thorn in the enemy, up to five, and the hits get stronger.
- [ ] Tidecaller: every second hit is a high wave that gives you health.
- [ ] Void Reaver: eat a golden apple right after you were hit. You get golden hearts, but no health for four seconds.
- [ ] Glacial Edge: after a hit your friend swings more slowly for two seconds.
- [ ] Blood Oath: with three hearts left you hit much harder than with full health.
- [ ] Seraphim: zombies and skeletons die much faster than other mobs.
- [ ] Verdant Fang: everybody close to the one you hit is poisoned as well.
- [ ] Stormcaller: you can strike faster than with the others, and every charged hit calls lightning.
- [ ] Abyssal Verdict: below half health every hit shows a cross and hurts much more.
- [ ] Astral Devourer: in a crowd of zombies every hit is much stronger than against a single one.
- [ ] A sword from before the update gets its new text and damage within a few seconds. Its name, enchantments and owner
      stay.

**Gemini, the pair of swords**

- [ ] `/ak give <you> gemini`, hold it with an empty left hand: a burning sword on the right, an icy one on the left. In
      the inventory, both are crossed in one picture.
- [ ] Left-click: the right arm swings, then the left one. Hit something several times in a row, always waiting until the
      sword is ready: every hit has to be as strong as the first one, with two slashes. Also swing into the air.
- [ ] Hold the button down on a block, and use the sword for a while with a bad connection: the left arm must never swing
      by itself.
- [ ] Right-click: both swords circle the enemies up to 20 blocks away, cross and come back to you.
- [ ] Switch to another slot: the left sword disappears. Switch back: it returns.
- [ ] Try to get hold of the left sword: click it in the inventory, press F, press Q on it, press F or a number key above
      a chest, put it on an armor stand, into an item frame, a decorated pot or a shelf. None of this may work.
- [ ] With BurPath: sneak and press F while holding Gemini. The skill of your path starts, as with an empty hand, and the
      left sword stays where it is.
- [ ] Carry a totem or a shield in the left hand and hold Gemini: it stays there, a hint appears, and right-clicking says
      that both blades are needed.
- [ ] Die, leave and join again, and change the world with Gemini in your hand: you still have exactly one, and no left
      sword lies around.
- [ ] `/ak owners` lists Gemini once.

**Scythes: right-click**

- [ ] Soulreaper: a blade goes once around you, souls fly to you and heal you
- [ ] Crimson Moon: the scythe flies away and comes back, both ways hurt
- [ ] Duskbringer: you move past enemies without getting stuck in a wall, then the cuts open
- [ ] Duskbringer: a hit in the back of an enemy hurts much more than one from the front, and looks different
- [ ] Autumn's End: the leaf storm moves, pulls enemies in and throws them away
- [ ] Eclipse Twinblade: sun and moon go around you, pull enemies in and meet above you. The sky turns dark for you and
      everybody close, for at most about four seconds, and then it is day again. If you use `/ptime`, it does not change.
- [ ] Eclipse Twinblade: enemies rise and hang below the black sun, each in a beam of light, also with elytra, until it
      falls. Nobody is kicked for flying. In a cave the sun stays below the ceiling.
- [ ] Eclipse Twinblade: for ten seconds after that, a small sun and moon go around you, your hits are stronger, and every
      swing sends out a crescent, also when you hit nothing.
- [ ] Eclipse Twinblade: every hit shows two cuts right after each other, and both hurt everybody close to the target

**Great axes and axes: right-click**

- [ ] Worldsplitter: a crack with rocks runs forward. It erupts at the end and below everybody it threw up. No block is
      changed.
- [ ] Wyrmcleaver: two dragons fly forward and explode around the first enemy they reach
- [ ] Ragnarok: seven axes and a giant one fall where you look. Whoever is hit cannot leave before the giant one.
- [ ] Elderwood: a tree grows, holds the enemies in front of you and falls on them
- [ ] Bloodhowl: the axe jumps between enemies and comes back. It strikes a single enemy three times.
- [ ] Right-clicking a log uses the ability and does not strip the log
- [ ] Breaking one log fells the whole tree. Try oak, a large jungle tree and one in the Nether.
- [ ] Sneaking breaks one log only, and a log house stays standing

**Spears: sneak and right-click** (Minecraft 1.21.11 or later)

- [ ] Skypiercer: you fly up about eight blocks, then dive where you look. Enemies around the place are flung away,
      and you take no fall damage. Under a low roof you get a message instead.
- [ ] Phoenix Lance: you rush forward with burning wings and stop at walls. The flames behind you hurt for three
      seconds and burn no blocks.
- [ ] Lunaris: a moon appears, five spears fall one after another in a line, then a giant one
- [ ] Left click stabs and holding the right mouse button charges, both like an ordinary netherite spear
- [ ] Skypiercer: put two zombies in a row and stab the first one. The wind also hurts the one behind it.
- [ ] Phoenix Lance: a stab while sprinting hurts more than one while standing
- [ ] Lunaris: a stab leaves a small moon above an enemy. The next one hurts much more. The giant spear leaves such a
      moon as well.
- [ ] Phoenix Lance: the flight gives three hearts back
- [ ] A charge with each spear also causes these effects, but not faster than stabs would

**Trident**

- [ ] Leviathan: sneak and right-click opens the whirlpool, then the jaws close
- [ ] Without sneaking it is thrown and comes back

**Bows: sneak, draw fully, shoot**

- [ ] Solstice Bow: explodes where it lands
- [ ] Phantom String: flies through up to five enemies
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
- [ ] The title is one short word, such as `[Deep]`. It is shown in chat, above the head and in the player list
      (Tab). It changes when you hold another weapon with a title.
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
- If the server lagged: a screenshot of `/spark tps`, and the link from `/spark profiler`. Type
  `/spark profiler start --timeout 60`, fight for a minute, and wait for the link in the chat.
- Which weapons are too strong or too weak. The values are in `plugins/Akashic/weapons.yml` and apply after
  `/ak reload`.

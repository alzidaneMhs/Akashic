# Compatibility

| Check | 1.21 | 1.21.4 | 1.21.11 | 26.4.1 |
|---|---|---|---|---|
| Sources compile against the Paper API | yes | yes | yes | yes |
| Automated tests on a simulated server | yes | no | no | no |
| First build started on a real server | no | no | yes | no |
| Current build started on a real server | no | no | no | no |

The plugin only uses the Paper API, which Purpur includes. Folia is not supported.

Spears came with Minecraft 1.21.11. On older servers the plugin leaves them out, and everything else works. The
simulated server has no spears either: there the tests give their abilities and hits to another item. How the game
stabs and charges has not been tested.

## Resource pack

| Minecraft | How a weapon gets its model |
|---|---|
| 1.21, 1.21.1 | Number (`custom_model_data`) on the vanilla sword, axe, bow and pickaxe model |
| 1.21.2, 1.21.3 | Item model, bows with `overrides` |
| 1.21.4 and later | Item model definitions in `assets/akashic/items/` |

On 1.21 and 1.21.1, another pack that also changes the models of the netherite sword, netherite axe,
bow or netherite pickaxe conflicts with this one.

Two limits of Minecraft concern Leviathan:

- Before 1.21.4 the game draws tridents in the hand in a special way, so there Leviathan can look like an ordinary
  trident. From 1.21.4 on it has its own model, also while it is held to be thrown.
- A trident in the air always looks like an ordinary one, in every version. The effects are there.

## BurEnchant

Swords and scythes are netherite swords. Axes, spears, bows, pickaxes and the trident are the items they look like. Every
enchantment that fits those items can be put on them. Both plugins mark items with their own data and only
touch their own lines of text.

- Damage, shots and broken blocks caused by an ability do not activate the BurEnchant triggers listed in
  `burenchant.ignore-abilities`. Otherwise one area hit could set off an enchantment for each enemy.
- Damage caused by an enchantment does not use up Blood Pact or Execution Mark.
- Blocks broken by an enchantment such as Vein Miner give no pickaxe bonus drops, unless
  `burenchant.bonus-drops-from-enchantments` is on.
- Bonus drops are added first, so Auto Smelt and Telekinesis also handle them.

This needs `BurEnchantApi.isActivating()` and `EnchantmentActivateEvent.getTrigger()`. With an older
BurEnchant both plugins still run, but these rules do not apply and the server log says so.

## Differences from the weapon catalog

- IDs start with `akashic:` instead of `burenchant:`, because the weapons are their own plugin.
- `minecraft:item.bow.shoot` does not exist in any Minecraft version. The bows use
  `minecraft:entity.arrow.shoot`, the sound of a vanilla bow.
- The particle `item_snowball` no longer exists in 26.4.1. The plugin shows the same particle through
  `item` there.

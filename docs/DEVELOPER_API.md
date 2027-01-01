# Developer API

Add `softdepend: [Akashic]` to your `plugin.yml` and the Akashic JAR as `compileOnly`.

```java
AkashicApi akashic = Bukkit.getServicesManager().load(AkashicApi.class);
if (akashic != null) {
    akashic.createWeapon(new NamespacedKey("akashic", "echo_saber"))
            .ifPresent(item -> player.getInventory().addItem(item));
    Optional<NamespacedKey> weapon = akashic.weaponOn(player.getInventory().getItemInMainHand());
    Optional<UUID> owner = akashic.ownerOf(new NamespacedKey("akashic", "echo_saber"));
}
```

`ownerOf` is empty if nobody owns the weapon yet, and for weapons that everybody can have. An item from
`createWeapon` has no owner. It gets one when a player carries it.

`WeaponAbilityEvent` is called before an ability is used. Cancelling it does not start the cooldown.

```java
@EventHandler
public void onAbility(WeaponAbilityEvent event) {
    if (isInArena(event.getPlayer()) && event.getAbility().equals("execution_mark")) {
        event.setCancelled(true);
    }
}
```

Damage of abilities arrives as an ordinary `EntityDamageByEntityEvent` with the player as the damager.
Its cause is `ENTITY_ATTACK`, or `MAGIC` if it ignores armor, as Echo Strike does.
Cancelling it also prevents fire, slowness and knockback. Magma Impact and felled trees
call `BlockBreakEvent`.

Items carry the string `akashic:weapon` in their persistent data, for example `akashic:echo_saber`. Name
and lore do not matter.

The left blade of a pair carries `akashic:left_of` instead, and the API does not see it as a weapon. Plugins that save or
move the whole inventory of a player should leave it out. If they do not, it falls apart by itself. Its strike arrives as
damage of an ability.

## Together with BurCore

If BurCore is installed, Akashic announces `AkashicApi` in the version 1.0.0 and tells BurCore which weapon has hit. Other
plugins can then use both without checking for Akashic themselves. It does not change damage through BurCore.

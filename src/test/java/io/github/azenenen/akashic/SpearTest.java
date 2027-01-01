package io.github.azenenen.akashic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.azenenen.akashic.ability.AbilityService;
import io.github.azenenen.akashic.item.WeaponItems;
import io.github.azenenen.akashic.weapon.CatalogLoader;
import io.github.azenenen.akashic.weapon.Weapon;
import io.github.azenenen.akashic.weapon.WeaponType;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.BlockFace;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Display;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Zombie;
import org.bukkit.event.Event;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.entity.EntityDamageEvent.DamageModifier;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * The spears. The mocked server is older than they are, so a golden sword stands in for the item. How the game itself
 * stabs and charges cannot be tested here.
 */
class SpearTest extends PluginTestBase {

    private static final Material STAND_IN = Material.GOLDEN_SWORD;

    @Override
    protected void beforeLoad() {
        assertFalse(WeaponType.SPEAR.isAvailable(), "the mocked server has spears now, so use the real one");
        spearItem(STAND_IN);
    }

    @AfterEach
    void removeStandIn() {
        spearItem(null);
    }

    @SuppressWarnings("unchecked")
    private static void spearItem(Material material) {
        try {
            Field item = WeaponType.class.getDeclaredField("material");
            item.setAccessible(true);
            item.set(WeaponType.SPEAR, material);
            Field all = WeaponType.class.getDeclaredField("MATERIALS");
            all.setAccessible(true);
            Set<Material> materials = (Set<Material>) all.get(null);
            if (material == null) {
                materials.remove(STAND_IN);
            } else {
                materials.add(material);
            }
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError(exception);
        }
    }

    @BeforeEach
    void floorAndRecipes() throws IOException {
        for (int x = -12; x <= 12; x++) {
            for (int z = -6; z <= 24; z++) {
                player.getWorld().getBlockAt(x, 4, z).setType(Material.STONE);
            }
        }
        change("weapons.yml", "NETHERITE_SPEAR", STAND_IN.name());
        player.setOp(true);
        String answer = run("ak reload");
        assertTrue(answer.contains("40 weapons"), answer);
        assertFalse(answer.contains("problems"), answer);
        player.setOp(false);
    }

    private void use(String key) {
        hold(key);
        player.setSneaking(true);
        rightClick();
    }

    private int displays() {
        return player.getWorld().getEntitiesByClass(Display.class).size();
    }

    /** A stab as the server reports it: every target in its way in the same tick. */
    private void stab(LivingEntity... targets) {
        for (LivingEntity target : targets) {
            target.setNoDamageTicks(0);
            swing(target, 10);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"skypiercer", "phoenix_lance", "lunaris"})
    void abilitiesHurtShowSomethingAndCleanUp(String key) {
        Zombie target = zombie(0.5, 2.5);
        platform.lookedAt = target;
        use(key);
        assertFalse(actionBar().isEmpty());
        int most = 0;
        for (int tick = 0; tick < 120; tick++) {
            most = Math.max(most, displays());
            seconds(0.05);
        }
        assertTrue(lost(target) >= 19 && lost(target) <= 40, key + " " + lost(target));
        assertTrue(platform.particles > 500, key + " " + platform.particles);
        assertTrue(most > 0, key);
        seconds(4);
        assertEquals(0, displays(), key);
    }

    /** Without sneaking, the right mouse button belongs to the charge of the game. */
    @ParameterizedTest
    @ValueSource(strings = {"skypiercer", "phoenix_lance", "lunaris"})
    void chargingStaysAsItIs(String key) {
        hold(key);
        PlayerInteractEvent charge = new PlayerInteractEvent(player, Action.RIGHT_CLICK_AIR,
                player.getInventory().getItemInMainHand(), null, BlockFace.SELF, EquipmentSlot.HAND);
        charge.callEvent();
        assertFalse(charge.useItemInHand() == Event.Result.DENY);
        assertEquals("", actionBar());
        player.setSneaking(true);
        PlayerInteractEvent skill = new PlayerInteractEvent(player, Action.RIGHT_CLICK_AIR,
                player.getInventory().getItemInMainHand(), null, BlockFace.SELF, EquipmentSlot.HAND);
        skill.callEvent();
        assertEquals(Event.Result.DENY, skill.useItemInHand());
        assertFalse(actionBar().isEmpty());
    }

    @Test
    void skyDiveGoesUpAndEndsWhereThePlayerLands() {
        Zombie near = zombie(10.5, 13);
        Zombie start = zombie(0.5, 2.5);
        use("skypiercer");
        assertTrue(player.getVelocity().getY() > 1, "up");
        // The mocked player does not move by itself.
        for (int tick = 1; tick <= 14; tick++) {
            player.setLocation(new Location(player.getWorld(), 0.5, 5 + tick * 0.6, 0.5, -45, 60));
            seconds(0.05);
        }
        assertEquals(0, lost(start));
        seconds(0.05);
        assertTrue(player.getVelocity().getY() < -1, "down " + player.getVelocity());
        player.setLocation(new Location(player.getWorld(), 9.5, 9, 9.5, -45, 60));
        seconds(0.2);
        assertEquals(0, lost(near), "still in the air");
        player.setLocation(new Location(player.getWorld(), 9.5, 5, 11.5, -45, 60));
        seconds(0.3);
        assertEquals(28, lost(near));
        assertTrue(near.getVelocity().getZ() > 0.5 && near.getVelocity().getY() > 0.3, "flung away");
        assertEquals(0, lost(start), "too far away");
        assertFalse(fall(5), "no damage from the own dive");
    }

    @Test
    void ordinaryFallsStillHurt() {
        hold("skypiercer");
        assertTrue(fall(5));
    }

    @SuppressWarnings({"UnstableApiUsage", "removal", "deprecation"})
    private boolean fall(double damage) {
        return new EntityDamageEvent(player, DamageCause.FALL, DamageSource.builder(DamageType.FALL).build(), damage)
                .callEvent();
    }

    @Test
    void skyDiveNeedsAnOpenSky() {
        player.getWorld().getBlockAt(0, 7, 0).setType(Material.STONE);
        use("skypiercer");
        assertEquals("There is no room to go there.", actionBar());
        assertEquals(0, player.getVelocity().getY());
    }

    @Test
    void phoenixBurnsWhereItWas() {
        Zombie inTheWay = zombie(0.5, 6);
        Zombie beside = zombie(8, 6);
        use("phoenix_lance");
        seconds(0.05);
        assertTrue(player.getVelocity().getZ() > 1, "forward " + player.getVelocity());
        for (int tick = 1; tick <= 8; tick++) {
            player.setLocation(new Location(player.getWorld(), 0.5, 5, 0.5 + tick * 1.5, 0, 0));
            seconds(0.05);
        }
        double rushed = lost(inTheWay);
        assertTrue(rushed >= 19 && rushed <= 19 + 2, "hit once " + rushed);
        assertTrue(inTheWay.getFireTicks() > 60, "burns " + inTheWay.getFireTicks());
        seconds(1.5);
        assertTrue(lost(inTheWay) >= rushed + 4, "still in the flames " + lost(inTheWay));
        seconds(3);
        double end = lost(inTheWay);
        assertTrue(end <= rushed + 14, "the trail burnt too long " + end);
        seconds(2);
        assertEquals(end, lost(inTheWay));
        assertEquals(0, lost(beside));
    }

    @Test
    void phoenixDoesNotFlyIntoWalls() {
        for (int y = 5; y <= 7; y++) {
            player.getWorld().getBlockAt(0, y, 1).setType(Material.STONE);
        }
        use("phoenix_lance");
        assertEquals("There is no room to go there.", actionBar());
    }

    @Test
    void moonfallWalksTowardsTheTarget() {
        Zombie onTheWay = zombie(0.5, 6);
        Zombie target = zombie(0.5, 12.5);
        Zombie behind = zombie(0.5, 20);
        platform.lookedAt = target;
        use("lunaris");
        seconds(0.4);
        assertEquals(0, lost(onTheWay));
        seconds(0.9);
        assertTrue(lost(onTheWay) >= 7 && lost(onTheWay) <= 14, "small spears " + lost(onTheWay));
        assertTrue(lost(target) <= 14, "not yet " + lost(target));
        seconds(2);
        assertTrue(lost(target) >= 26, "the last one " + lost(target));
        assertEquals(0, lost(behind));
        assertTrue(lost(onTheWay) <= 14);
        // The last one leaves a mark, which the next stab uses up.
        double before = lost(target);
        stab(target);
        assertEquals(before + 10 + 22, lost(target));
        before = lost(onTheWay);
        stab(onTheWay);
        assertEquals(before + 10, lost(onTheWay), "no mark from the small ones");
    }

    @Test
    void thePhoenixIsReborn() {
        player.setHealth(5);
        use("phoenix_lance");
        assertEquals(5 + 6, player.getHealth());
    }

    @Test
    void windGoesOnBehindTheTarget() {
        hold("skypiercer");
        Zombie first = zombie(0.5, 3.5);
        Zombie second = zombie(0.5, 7);
        Zombie third = zombie(0.5, 16);
        Zombie beside = zombie(4, 7);
        stab(first);
        seconds(0.3);
        assertEquals(10 + 16, lost(first));
        assertEquals(14, lost(second));
        assertEquals(0, lost(third), "too far away");
        assertEquals(0, lost(beside));
        seconds(1);
        // Whoever the spear itself has hit does not feel the wind as well.
        stab(first, second);
        seconds(0.3);
        assertEquals(2 * (10 + 16), lost(first));
        assertEquals(14 + 10 + 16, lost(second));
    }

    /** In a charge the game hurts the same target again after half a second. */
    @Test
    void effectsAreNotFasterThanStabs() {
        hold("skypiercer");
        Zombie target = zombie(0.5, 3.5);
        stab(target);
        seconds(0.5);
        stab(target);
        seconds(0.4);
        assertEquals(10 + 16 + 10, lost(target));
        stab(target);
        seconds(0.4);
        assertEquals(3 * 10 + 2 * 16, lost(target));
    }

    @Test
    void fasterSpearsLoseNoEffects() throws IOException {
        change("weapons.yml", "    attack-damage: 17\n    attack-speed: 1.2", "    attack-damage: 17\n    attack-speed: 2");
        player.setOp(true);
        run("ak reload");
        hold("skypiercer");
        Zombie target = zombie(0.5, 3.5);
        for (int stabs = 1; stabs <= 4; stabs++) {
            stab(target);
            seconds(0.5);
            assertEquals(stabs * (10 + 16), lost(target));
        }
    }

    private void leftClick() {
        new PlayerInteractEvent(player, Action.LEFT_CLICK_AIR, player.getInventory().getItemInMainHand(), null,
                BlockFace.SELF, EquipmentSlot.HAND).callEvent();
    }

    /** Clicking in the air shows one stab for each time the spear is ready. */
    @Test
    void theStabIsShownOnce() {
        hold("skypiercer");
        leftClick();
        seconds(0.35);
        int once = platform.particles;
        assertTrue(once > 0);
        leftClick();
        seconds(0.35);
        assertEquals(once, platform.particles, "not ready yet");
        seconds(0.3);
        leftClick();
        seconds(0.35);
        assertEquals(2 * once, platform.particles);
    }

    @Test
    void speedHurts() {
        hold("phoenix_lance");
        Zombie target = zombie(0.5, 5);
        seconds(0.5);
        stab(target);
        seconds(0.2);
        assertEquals(10, lost(target), "standing");
        assertTrue(target.getFireTicks() > 60);
        seconds(1);
        for (int tick = 0; tick < 6; tick++) {
            player.setLocation(new Location(player.getWorld(), -1.5 + tick * 0.25, 5, 0.5, 0, 0));
            seconds(0.05);
        }
        stab(target);
        seconds(0.2);
        assertEquals(2 * 10 + 5 * 2.5, lost(target), 0.01, "5 blocks per second");
        seconds(1);
        for (int tick = 0; tick < 6; tick++) {
            player.setLocation(new Location(player.getWorld(), 0.5, 5, -6 + tick, 0, 0));
            seconds(0.05);
        }
        stab(target);
        seconds(0.2);
        assertEquals(3 * 10 + 12.5 + 16, lost(target), 0.01, "not more than the limit");
        player.setLocation(new Location(player.getWorld(), 300, 5, 0.5, 0, 0));
        seconds(1);
        player.setLocation(new Location(player.getWorld(), 0.5, 5, 0.5, 0, 0));
        seconds(0.05);
        stab(target);
        seconds(0.2);
        assertEquals(4 * 10 + 12.5 + 16, lost(target), 0.01, "being teleported is not speed");
    }

    /** A hit of 10 of which the armor keeps 8 away. */
    @SuppressWarnings({"UnstableApiUsage", "removal", "deprecation"})
    private void stabArmor(LivingEntity target) {
        Map<DamageModifier, Double> parts = new EnumMap<>(DamageModifier.class);
        parts.put(DamageModifier.BASE, 10.0);
        parts.put(DamageModifier.ARMOR, -8.0);
        Map<DamageModifier, com.google.common.base.Function<? super Double, Double>> functions =
                new EnumMap<>(DamageModifier.class);
        functions.put(DamageModifier.BASE, value -> -0.0);
        functions.put(DamageModifier.ARMOR, value -> -0.8 * value);
        EntityDamageByEntityEvent event = new EntityDamageByEntityEvent(player, target, DamageCause.ENTITY_ATTACK,
                DamageSource.builder(DamageType.PLAYER_ATTACK).withCausingEntity(player).withDirectEntity(player)
                        .build(), parts, functions, false);
        assertTrue(event.callEvent());
        target.setHealth(target.getHealth() - event.getFinalDamage());
    }

    /** The armor works against the whole stab, also against what the mark adds. */
    @Test
    void theMarkedTargetIsHitHarder() {
        hold("lunaris");
        Zombie target = zombie(0.5, 3.5);
        stabArmor(target);
        seconds(1);
        assertEquals(2, lost(target), 1e-9, "only marked");
        stabArmor(target);
        assertEquals(2 + (10 + 22) * 0.2, lost(target), 1e-9);
        seconds(1);
        assertEquals(8.4, lost(target), 1e-9);
        stabArmor(target);
        seconds(7);
        assertEquals(8.4 + 2, lost(target), 1e-9, "marked again");
        stabArmor(target);
        seconds(1);
        assertEquals(8.4 + 2 + 2, lost(target), 1e-9, "the mark was gone");
    }

    @ParameterizedTest
    @ValueSource(strings = {"skypiercer", "phoenix_lance", "lunaris"})
    void spearsDoNotIgnoreArmor(String key) {
        Zombie target = zombie(0.5, 2.5);
        platform.lookedAt = target;
        double[] piercing = countPiercing(target);
        use(key);
        for (int i = 0; i < 4; i++) {
            seconds(1);
            stab(target);
        }
        seconds(2);
        assertTrue(lost(target) >= 40 + 18, key + " " + lost(target));
        assertEquals(0, piercing[0]);
    }

    @Test
    void spearsAreCloseWeapons() {
        assertEquals("lunaris", WeaponItems.key(weapon("lunaris")));
        assertEquals(STAND_IN, weapon("lunaris").getType());
        ItemStack spear = weapon("skypiercer");
        double damage = spear.getItemMeta().getAttributeModifiers(Attribute.GENERIC_ATTACK_DAMAGE).stream()
                .mapToDouble(modifier -> modifier.getAmount()).sum();
        assertEquals(17, 1 + damage);
        player.setOp(true);
        assertTrue(run("ak give Tester echo_saber").contains("Gave"));
        assertTrue(run("ak give Tester lunaris").contains("already owns enough"));
    }

    @Test
    void theMenuKeepsTheTypesApart() {
        run("ak menu");
        Inventory menu = player.getOpenInventory().getTopInventory();
        assertEquals(List.of("echo_saber", "soulreaper", "worldsplitter", "elderwood", "skypiercer"), java.util.stream.Stream
                .of(0, 18, 27, 31, 36).map(slot -> WeaponItems.key(menu.getItem(slot))).toList());
        for (int empty : new int[] {14, 23, 30, 33, 39}) {
            assertEquals(null, menu.getItem(empty), "slot " + empty);
        }
        assertEquals("phoenix_lance", WeaponItems.key(menu.getItem(37)));
        assertEquals("lunaris", WeaponItems.key(menu.getItem(38)));
    }

    /** What the other tests check for the weapons of every version. */
    @Test
    void theIncludedSpearsAreComplete() throws IOException {
        YamlConfiguration file = YamlConfiguration.loadConfiguration(new File("src/main/resources/weapons.yml"));
        ConfigurationSection weapons = file.getConfigurationSection("weapons");
        List<String> spears = weapons.getKeys(false).stream()
                .filter(key -> "SPEAR".equals(weapons.getString(key + ".type"))).toList();
        assertEquals(List.of("skypiercer", "phoenix_lance", "lunaris"), spears);
        for (String key : spears) {
            Map<String, Object> ingredients = weapons.getConfigurationSection(key + ".recipe.ingredients")
                    .getValues(false);
            assertEquals("NETHERITE_SPEAR", ingredients.get("W"), key);
            assertEquals(6, ingredients.values().stream().distinct().count(), key);
            for (String name : List.of(key, key + "_in_hand")) {
                Path texture = Path.of("resourcepack/assets/akashic/textures/item/" + name + ".png");
                java.awt.image.BufferedImage frames = javax.imageio.ImageIO.read(texture.toFile());
                assertEquals(64, frames.getWidth(), name);
                assertEquals(64 * 24, frames.getHeight(), name);
                assertTrue(Files.readString(Path.of(texture + ".mcmeta")).contains("frametime"), name);
            }
            String item = Files.readString(Path.of("resourcepack/assets/akashic/items/" + key + ".json"));
            assertTrue(item.contains("akashic:item/" + key + "_in_hand") && item.contains("swap_animation_scale"), key);
            assertTrue(Files.exists(Path.of("resourcepack/assets/akashic/models/item/large/" + key + ".json")), key);
        }
        List<Weapon> all = List.copyOf(new CatalogLoader(AbilityService.types()).load(
                YamlConfiguration.loadConfiguration(file("weapons.yml").toFile())).all());
        assertEquals(40, all.stream().map(Weapon::ability).distinct().count());
        assertEquals(40, all.stream().map(Weapon::recipe).distinct().count());
        assertEquals(34, all.stream().map(Weapon::title).filter(java.util.Objects::nonNull).distinct().count());
    }
}

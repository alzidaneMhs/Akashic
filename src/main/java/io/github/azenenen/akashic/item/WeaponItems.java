package io.github.azenenen.akashic.item;

import io.github.azenenen.akashic.core.Configuration;
import io.github.azenenen.akashic.core.Messages;
import io.github.azenenen.akashic.core.PaperPlatform;
import io.github.azenenen.akashic.core.Platform;
import io.github.azenenen.akashic.core.Prepared;
import io.github.azenenen.akashic.weapon.Rarity;
import io.github.azenenen.akashic.weapon.Weapon;
import io.github.azenenen.akashic.weapon.WeaponType;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

/**
 * Creates and recognizes weapons. Only the ID in the persistent data counts, so renaming an item or
 * enchanting it with BurEnchant does not matter.
 */
public final class WeaponItems {

    private static final NamespacedKey WEAPON = new NamespacedKey(Weapon.NAMESPACE, "weapon");
    private static final NamespacedKey OWNER = new NamespacedKey(Weapon.NAMESPACE, "owner");
    private static final NamespacedKey OWNER_NAME = new NamespacedKey(Weapon.NAMESPACE, "owner_name");
    private static final NamespacedKey SERIAL = new NamespacedKey(Weapon.NAMESPACE, "serial");
    /** Stands for the text and the values that an item got, so that older ones are recognized. */
    private static final NamespacedKey LOOK = new NamespacedKey(Weapon.NAMESPACE, "look");
    /** Only on the left blade of a pair. That item has no {@link #WEAPON}, so nothing treats it as a weapon. */
    private static final NamespacedKey LEFT_OF = new NamespacedKey(Weapon.NAMESPACE, "left_of");
    /** Marks the lore line with the owner. Players do not see it. */
    private static final String OWNER_LINE = "akashic:owner";
    /** What players have without any item. */
    private static final double BASE_DAMAGE = 1;
    private static final double BASE_SPEED = 4;

    private final Configuration configuration;
    private final Platform platform;
    private final Prepared<ItemStack> created;
    private final Prepared<ItemStack> left;
    private final Prepared<String> looks;

    public WeaponItems(Configuration configuration, Platform platform) {
        this.configuration = configuration;
        this.platform = platform;
        this.looks = new Prepared<>(configuration, this::look);
        this.created = new Prepared<>(configuration, this::make);
        this.left = new Prepared<>(configuration, this::makeLeft);
    }

    /** The key of the weapon, for example {@code echo_saber}, or {@code null} for any other item. */
    public static String key(ItemStack item) {
        String id = read(item, WEAPON);
        return id == null ? null : id.substring(id.indexOf(':') + 1);
    }

    /** The key of the pair whose left blade the item is, or {@code null} for any other item. */
    public static String pairOf(ItemStack item) {
        return read(item, LEFT_OF);
    }

    /** Most items cannot be weapons, and the view does not copy the whole item as its meta would. */
    private static String read(ItemStack item, NamespacedKey key) {
        return item == null || !WeaponType.isPossible(item.getType()) ? null
                : item.getPersistentDataContainer().get(key, PersistentDataType.STRING);
    }

    private static UUID readId(ItemStack item, NamespacedKey key) {
        try {
            String text = read(item, key);
            return text == null ? null : UUID.fromString(text);
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    /** The enabled weapon an item is, or {@code null}. */
    public Weapon weapon(ItemStack item) {
        return configuration.catalog().find(key(item));
    }

    /** The number that tells the real weapon from older copies, or {@code null} if it has no owner. */
    static UUID serial(ItemStack item) {
        return owner(item) == null ? null : readId(item, SERIAL);
    }

    static UUID owner(ItemStack item) {
        return readId(item, OWNER);
    }

    static String ownerName(ItemStack item) {
        String name = read(item, OWNER_NAME);
        return name == null ? "?" : name;
    }

    /** Returns a copy that belongs to a player. Everything else about the item stays. */
    ItemStack mark(ItemStack original, UUID owner, String name, UUID serial) {
        ItemStack item = original.clone();
        ItemMeta meta = item.getItemMeta();
        meta.getPersistentDataContainer().set(OWNER, PersistentDataType.STRING, owner.toString());
        meta.getPersistentDataContainer().set(OWNER_NAME, PersistentDataType.STRING, name);
        meta.getPersistentDataContainer().set(SERIAL, PersistentDataType.STRING, serial.toString());
        List<Component> lore = new ArrayList<>(meta.lore() == null ? List.of() : meta.lore());
        lore.removeIf(line -> OWNER_LINE.equals(line.insertion()));
        lore.add(Messages.upright(configuration.messages().text("item.owner", "owner", name)).insertion(OWNER_LINE));
        meta.lore(lore);
        item.setItemMeta(meta);
        return item;
    }

    private String look(Weapon weapon) {
        StringBuilder text = new StringBuilder().append(weapon.attackDamage()).append(' ').append(weapon.attackSpeed());
        lore(weapon).forEach(line -> text.append('\n').append(GsonComponentSerializer.gson().serialize(line)));
        return Integer.toHexString(text.toString().hashCode());
    }

    /**
     * Brings the text and the values of an older item up to date. Its name, enchantments and owner stay, and so do the
     * lines that other plugins have added.
     *
     * @return the same item if it is up to date
     */
    ItemStack renew(ItemStack original) {
        Weapon weapon = weapon(original);
        if (weapon == null || looks.get(weapon).equals(read(original, LOOK))) {
            return original;
        }
        ItemStack item = original.clone();
        ItemMeta meta = item.getItemMeta();
        meta.getPersistentDataContainer().set(LOOK, PersistentDataType.STRING, looks.get(weapon));
        meta.lore(renewed(weapon, meta.lore()));
        values(meta, weapon);
        item.setItemMeta(meta);
        return item;
    }

    /** What the plugin wrote goes from the first empty line to the one with the rarity. */
    private List<Component> renewed(Weapon weapon, List<Component> lore) {
        List<String> lines = lore == null ? List.of() : lore.stream().map(WeaponItems::plain).toList();
        int first = lines.indexOf("");
        int last = lines.size() - 1;
        List<String> ends = Arrays.stream(Rarity.values()).map(rarity -> plain(rarityLine(weapon, rarity))).toList();
        while (last >= 0 && !ends.contains(lines.get(last))) {
            last--;
        }
        if (first < 0 || last < first) {
            return lore;
        }
        List<Component> renewed = new ArrayList<>(lore.subList(0, first));
        renewed.addAll(lore(weapon));
        renewed.addAll(lore.subList(last + 1, lore.size()));
        return renewed;
    }

    private static String plain(Component text) {
        return PlainTextComponentSerializer.plainText().serialize(text);
    }

    /** A new item, without an owner. */
    public ItemStack create(Weapon weapon) {
        return created.get(weapon).clone();
    }

    /** What {@link PairedBlades} puts into the left hand. */
    ItemStack createLeft(Weapon weapon) {
        return left.get(weapon).clone();
    }

    private ItemStack makeLeft(Weapon weapon) {
        ItemStack item = new ItemStack(weapon.type().material());
        ItemMeta meta = item.getItemMeta();
        meta.getPersistentDataContainer().set(LEFT_OF, PersistentDataType.STRING, weapon.key());
        meta.itemName(name(weapon));
        meta.lore(List.of(Messages.upright(configuration.messages().text("item.left-blade"))));
        // In the left hand it has no damage of its own, so nothing about it should be shown.
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
        if (weapon.leftModelData() > 0) {
            meta.setCustomModelData(weapon.leftModelData());
        }
        platform.itemModel(meta, weapon.leftId());
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack make(Weapon weapon) {
        ItemStack item = new ItemStack(weapon.type().material());
        ItemMeta meta = item.getItemMeta();
        meta.getPersistentDataContainer().set(WEAPON, PersistentDataType.STRING, weapon.id().toString());
        meta.getPersistentDataContainer().set(LOOK, PersistentDataType.STRING, looks.get(weapon));
        // The item name, unlike the display name, can still be changed in an anvil.
        meta.itemName(name(weapon));
        meta.lore(lore(weapon));
        if (weapon.modelData() > 0) {
            meta.setCustomModelData(weapon.modelData());
        }
        platform.itemModel(meta, weapon.id());
        if (!weapon.enchantments().isEmpty()) {
            weapon.enchantments().forEach((enchantment, level) -> meta.addEnchant(enchantment, level, true));
            // The glint would cover the animation.
            meta.setEnchantmentGlintOverride(false);
        }
        values(meta, weapon);
        item.setItemMeta(meta);
        return item;
    }

    private static void values(ItemMeta meta, Weapon weapon) {
        if (weapon.type().melee() && weapon.attackDamage() > 0) {
            double speed = weapon.attackSpeed() > 0 ? weapon.attackSpeed() : 1.6;
            // The game shows modifiers with these names as "10 Attack Damage" instead of "+9".
            modifier(meta, "attack_damage", weapon.attackDamage() - BASE_DAMAGE);
            modifier(meta, "attack_speed", speed - BASE_SPEED);
        }
    }

    /**
     * Makes an item look like part of a menu.
     *
     * @param picture a model of the resource pack, or {@code null} to keep the one the item has
     */
    public void decorate(ItemStack item, String picture) {
        ItemMeta meta = item.getItemMeta();
        decorate(meta, picture);
        item.setItemMeta(meta);
    }

    /** The same for an item that is being changed anyway. */
    public void decorate(ItemMeta meta, String picture) {
        platform.tooltipStyle(meta, new NamespacedKey(Weapon.NAMESPACE, "menu"));
        if (picture != null) {
            platform.itemModel(meta, new NamespacedKey(Weapon.NAMESPACE, picture));
        }
    }

    private static void modifier(ItemMeta meta, String name, double amount) {
        Attribute attribute = PaperPlatform.attribute(name, "generic.");
        NamespacedKey key = NamespacedKey.minecraft("base_" + name);
        Collection<AttributeModifier> present = meta.getAttributeModifiers(attribute);
        if (present != null) {
            List.copyOf(present).stream().filter(modifier -> modifier.getKey().equals(key))
                    .forEach(modifier -> meta.removeAttributeModifier(attribute, modifier));
        }
        meta.addAttributeModifier(attribute, new AttributeModifier(key, amount,
                AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.MAINHAND));
    }

    public static Component name(Weapon weapon) {
        return Messages.item(weapon.name()).colorIfAbsent(weapon.rarity().color());
    }

    private List<Component> lore(Weapon weapon) {
        Messages messages = configuration.messages();
        List<Component> lore = new ArrayList<>();
        lore.add(Component.empty());
        lore.add(Messages.upright(messages.text("item.ability",
                "ability", Component.text(weapon.abilityName(), weapon.rarity().color()),
                "activation", messages.text("item.activation-" + weapon.type().key()))));
        weapon.description().forEach(line -> lore.add(Messages.item("<gray>" + line)));
        lore.add(Messages.upright(messages.text("item.cooldown", "seconds", Messages.number(weapon.cooldown()))));
        if (weapon.attack() != null && !weapon.attack().text().isEmpty()) {
            lore.add(Component.empty());
            lore.add(Messages.upright(messages.text("item.attack")));
            lore.add(Messages.item("<gray>" + weapon.attack().text()));
        }
        if (weapon.pair()) {
            lore.add(Messages.upright(messages.text("item.pair")));
        }
        if (weapon.type().fells() && configuration.settings().treeFelling()) {
            lore.add(Messages.upright(messages.text("item.tree-felling")));
        }
        lore.add(Component.empty());
        lore.add(rarityLine(weapon, weapon.rarity()));
        return lore;
    }

    private Component rarityLine(Weapon weapon, Rarity rarity) {
        return Messages.upright(configuration.messages().text("item.rarity", "rarity", rarity.name(), "type",
                        (weapon.pair() ? "DUAL " : "") + weapon.type().name().replace('_', ' ')))
                .colorIfAbsent(rarity.color()).decorate(TextDecoration.BOLD);
    }
}

package io.github.azenenen.akashic.core;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.configuration.ConfigurationSection;

/** Texts from {@code messages.yml}. */
public final class Messages {

    private final ConfigurationSection texts;
    /** Texts without placeholders are always the same. */
    private final Map<String, Component> ready = new ConcurrentHashMap<>();

    /** @param texts must have the built-in texts as defaults */
    Messages(ConfigurationSection texts) {
        this.texts = texts;
    }

    /** @param placeholders names and values in turns; components are inserted as they are */
    public Component text(String key, Object... placeholders) {
        return placeholders.length == 0 ? ready.computeIfAbsent(key, this::read) : read(key, placeholders);
    }

    private Component read(String key, Object... placeholders) {
        TagResolver.Builder resolver = TagResolver.builder();
        for (int i = 0; i + 1 < placeholders.length; i += 2) {
            String name = placeholders[i].toString();
            resolver.resolver(placeholders[i + 1] instanceof Component component
                    ? Placeholder.component(name, component)
                    : Placeholder.unparsed(name, String.valueOf(placeholders[i + 1])));
        }
        return MiniMessage.miniMessage().deserialize(texts.getString(key, key), resolver.build());
    }

    public Component prefixed(String key, Object... placeholders) {
        return text("prefix").append(text(key, placeholders));
    }

    /** Parses a text for an item, without the italics Minecraft adds there. */
    public static Component item(String miniMessage) {
        return upright(MiniMessage.miniMessage().deserialize(miniMessage));
    }

    public static Component upright(Component component) {
        return component.decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    /** One decimal, and none for whole numbers. */
    public static String number(double value) {
        double rounded = Math.round(value * 10) / 10.0;
        return rounded == Math.rint(rounded) ? Long.toString((long) rounded) : Double.toString(rounded);
    }
}

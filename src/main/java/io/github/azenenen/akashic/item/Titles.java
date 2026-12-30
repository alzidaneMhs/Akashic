package io.github.azenenen.akashic.item;

import io.github.azenenen.akashic.core.Configuration;
import io.github.azenenen.akashic.core.Messages;
import io.github.azenenen.akashic.core.Prepared;
import io.github.azenenen.akashic.weapon.Weapon;
import io.papermc.paper.chat.ChatRenderer;
import io.papermc.paper.event.player.AsyncChatEvent;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

/**
 * Gives players the title of the weapon they held last, as long as they still carry it. Above the head
 * and in the player list it is the prefix of a scoreboard team, unless the player is in a team already.
 */
public final class Titles implements Listener {

    private static final String TEAM = "akashic_title_";

    private final Configuration configuration;
    private final WeaponItems items;
    private final Scoreboard scoreboard;
    private final Prepared<Component> formatted;
    private final Map<UUID, String> current = new HashMap<>();
    /** Chat is handled on other threads. */
    private final Map<UUID, Component> prefixes = new ConcurrentHashMap<>();

    public Titles(Configuration configuration, WeaponItems items, Scoreboard scoreboard) {
        this.configuration = configuration;
        this.items = items;
        this.scoreboard = scoreboard;
        this.formatted = new Prepared<>(configuration,
                weapon -> configuration.messages().text("title.format", "title", title(weapon)));
    }

    private Weapon titled(ItemStack item) {
        Weapon weapon = items.weapon(item);
        return weapon != null && weapon.title() != null ? weapon : null;
    }

    public static Component title(Weapon weapon) {
        return Messages.item(weapon.title()).colorIfAbsent(weapon.rarity().color());
    }

    /** Finds out which title the player has now. */
    public void check(Player player) {
        Weapon weapon = configuration.settings().titles() ? find(player) : null;
        String key = weapon == null ? null : weapon.key();
        current.put(player.getUniqueId(), key);
        if (weapon == null) {
            prefixes.remove(player.getUniqueId());
        } else {
            prefixes.put(player.getUniqueId(), formatted.get(weapon));
        }
        showAboveHead(player, configuration.settings().titlesAboveHead() ? weapon : null);
    }

    private Weapon find(Player player) {
        Weapon held = titled(player.getInventory().getItemInMainHand());
        if (held != null) {
            return held;
        }
        Weapon first = null;
        for (ItemStack item : player.getInventory().getContents()) {
            Weapon weapon = titled(item);
            if (weapon != null && weapon.key().equals(current.get(player.getUniqueId()))) {
                return weapon;
            }
            first = first == null ? weapon : first;
        }
        return first;
    }

    private void showAboveHead(Player player, Weapon weapon) {
        Team present = scoreboard.getEntryTeam(player.getName());
        if (present != null && !present.getName().startsWith(TEAM)) {
            return;
        }
        String name = weapon == null ? null : TEAM + weapon.key();
        if (present != null && !present.getName().equals(name)) {
            leave(player, present);
        }
        if (name != null) {
            Team team = scoreboard.getTeam(name);
            if (team == null) {
                team = scoreboard.registerNewTeam(name);
                // Having the same title must not make anybody visible.
                team.setCanSeeFriendlyInvisibles(false);
            }
            Component prefix = prefixes.get(player.getUniqueId());
            if (!prefix.equals(team.prefix())) {
                team.prefix(prefix);
            }
            if (!team.hasEntry(player.getName())) {
                team.addEntry(player.getName());
            }
        }
    }

    private static void leave(Player player, Team team) {
        team.removeEntry(player.getName());
        if (team.getEntries().isEmpty()) {
            team.unregister();
        }
    }

    /** Puts the title in front of whatever the chat format of the server is. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        Component prefix = prefixes.get(event.getPlayer().getUniqueId());
        if (prefix != null && configuration.settings().titlesInChat()) {
            ChatRenderer format = event.renderer();
            event.renderer((source, name, message, viewer) ->
                    Component.empty().append(prefix).append(format.render(source, name, message, viewer)));
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        current.remove(player.getUniqueId());
        prefixes.remove(player.getUniqueId());
        showAboveHead(player, null);
    }

    /** The scoreboard is saved with the world, so nothing may stay behind. Also cleans up after a crash. */
    public void clear() {
        for (Team team : List.copyOf(scoreboard.getTeams())) {
            if (team.getName().startsWith(TEAM)) {
                team.unregister();
            }
        }
    }
}

package io.github.azenenen.akashic.command;

import io.github.azenenen.akashic.ability.Cooldowns;
import io.github.azenenen.akashic.core.Configuration;
import io.github.azenenen.akashic.core.Messages;
import io.github.azenenen.akashic.gui.CatalogMenu;
import io.github.azenenen.akashic.item.Announcements;
import io.github.azenenen.akashic.item.Binding;
import io.github.azenenen.akashic.item.Owners.Owner;
import io.github.azenenen.akashic.item.WeaponItems;
import io.github.azenenen.akashic.weapon.Weapon;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.IntSupplier;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

/** {@code /akashic}, alias {@code /ak}. */
public final class AkashicCommand implements TabExecutor {

    private record Sub(String name, String arguments, String permission) {
        private String usage(String label) {
            return "/" + label + " " + name + (arguments.isEmpty() ? "" : " " + arguments);
        }
    }

    private static final List<Sub> SUBS = List.of(
            new Sub("menu", "", "akashic.menu"),
            new Sub("recipe", "<weapon>", "akashic.menu"),
            new Sub("list", "", "akashic.menu"),
            new Sub("owners", "", "akashic.menu"),
            new Sub("recall", "", "akashic.recall"),
            new Sub("release", "<weapon>", "akashic.release"),
            new Sub("give", "<player> <weapon|all>", "akashic.give"),
            new Sub("reset", "<player>", "akashic.reset"),
            new Sub("reload", "", "akashic.reload"));

    private final Configuration configuration;
    private final CatalogMenu menu;
    private final Binding binding;
    private final Announcements announcements;
    private final Cooldowns cooldowns;
    private final IntSupplier reload;

    /** @param reload loads the files again and returns the number of problems, or -1 if it failed */
    public AkashicCommand(Configuration configuration, CatalogMenu menu, Binding binding,
                          Announcements announcements, Cooldowns cooldowns, IntSupplier reload) {
        this.configuration = configuration;
        this.menu = menu;
        this.binding = binding;
        this.announcements = announcements;
        this.cooldowns = cooldowns;
        this.reload = reload;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String name = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : sender instanceof Player ? "menu" : "help";
        Sub sub = SUBS.stream().filter(entry -> entry.name().equals(name)).findFirst().orElse(null);
        if (sub == null) {
            help(sender, label);
        } else if (!sender.hasPermission(sub.permission())) {
            send(sender, "command.no-permission");
        } else {
            switch (sub.name()) {
                case "menu" -> {
                    if (sender instanceof Player player) {
                        menu.open(player);
                    } else {
                        send(sender, "command.players-only");
                    }
                }
                case "recipe" -> recipe(sender, sub.usage(label), args);
                case "list" -> list(sender);
                case "owners" -> owners(sender);
                case "recall" -> {
                    if (!(sender instanceof Player player)) {
                        send(sender, "command.players-only");
                    } else if (!player.isDead()) {
                        binding.recall(player);
                    }
                }
                case "release" -> release(sender, sub.usage(label), args);
                case "give" -> give(sender, sub.usage(label), args);
                case "reset" -> reset(sender, sub.usage(label), args);
                default -> reload(sender);
            }
        }
        return true;
    }

    private void help(CommandSender sender, String label) {
        Messages messages = configuration.messages();
        sender.sendMessage(messages.text("help.header"));
        for (Sub sub : SUBS) {
            if (sender.hasPermission(sub.permission())) {
                sender.sendMessage(messages.text("help.entry", "usage", sub.usage(label),
                        "description", messages.text("help." + sub.name())));
            }
        }
    }

    private void recipe(CommandSender sender, String usage, String[] args) {
        if (!(sender instanceof Player player)) {
            send(sender, "command.players-only");
        } else if (args.length != 2) {
            send(sender, "command.usage", "usage", usage);
        } else {
            Weapon weapon = configuration.catalog().find(args[1]);
            if (weapon == null) {
                send(sender, "command.unknown-weapon", "input", args[1]);
            } else {
                menu.openRecipe(player, weapon);
            }
        }
    }

    private void list(CommandSender sender) {
        sender.sendMessage(configuration.messages().text("command.list-header"));
        for (Weapon weapon : configuration.catalog().all()) {
            sender.sendMessage(configuration.messages().text("command.list-entry",
                    "weapon", WeaponItems.name(weapon), "id", weapon.key()));
        }
    }

    /** Players see a menu, the console a list. */
    private void owners(CommandSender sender) {
        if (sender instanceof Player player) {
            menu.openOwners(player);
            return;
        }
        sender.sendMessage(configuration.messages().text("command.owners-header"));
        for (Weapon weapon : configuration.catalog().all()) {
            if (binding.isBound(weapon)) {
                Owner owner = binding.owner(weapon);
                sender.sendMessage(configuration.messages().text(
                        owner == null ? "command.owners-free" : "command.owners-entry",
                        "weapon", WeaponItems.name(weapon), "owner", owner == null ? "" : owner.name()));
            }
        }
    }

    private void release(CommandSender sender, String usage, String[] args) {
        if (args.length < 2 || args.length > 3) {
            send(sender, "command.usage", "usage", usage);
            return;
        }
        Weapon weapon = configuration.catalog().find(args[1]);
        if (weapon == null) {
            send(sender, "command.unknown-weapon", "input", args[1]);
            return;
        }
        Owner owner = binding.owner(weapon);
        if (owner == null) {
            send(sender, "command.no-owner", "weapon", WeaponItems.name(weapon));
        } else if (!isOwner(sender, owner) && !sender.hasPermission("akashic.release.others")) {
            send(sender, "command.not-yours", "weapon", WeaponItems.name(weapon), "owner", owner.name());
        } else if (args.length < 3 || !args[2].equalsIgnoreCase("confirm")) {
            send(sender, "command.release-confirm", "weapon", WeaponItems.name(weapon), "owner", owner.name(),
                    "usage", usage.replace("<weapon>", weapon.key()) + " confirm");
        } else {
            binding.release(weapon);
            send(sender, "command.released", "weapon", WeaponItems.name(weapon), "owner", owner.name());
            announcements.released(weapon);
        }
    }

    private static boolean isOwner(CommandSender sender, Owner owner) {
        return sender instanceof Player player && player.getUniqueId().equals(owner.player());
    }

    private void give(CommandSender sender, String usage, String[] args) {
        if (args.length != 3) {
            send(sender, "command.usage", "usage", usage);
            return;
        }
        Player player = sender.getServer().getPlayerExact(args[1]);
        if (player == null) {
            send(sender, "command.player-not-found", "input", args[1]);
            return;
        }
        if (args[2].equalsIgnoreCase("all")) {
            long given = configuration.catalog().all().stream().filter(weapon -> binding.give(player, weapon) == null).count();
            send(sender, "command.given-all", "count", given, "player", player.getName());
            if (given < configuration.catalog().all().size()) {
                send(sender, "command.given-not-all", "player", player.getName());
            }
            return;
        }
        Weapon weapon = configuration.catalog().find(args[2]);
        if (weapon == null) {
            send(sender, "command.unknown-weapon", "input", args[2]);
            return;
        }
        boolean given = binding.give(player, weapon) == null;
        Owner owner = binding.owner(weapon);
        send(sender, given ? "command.given" : owner != null ? "command.taken" : "command.limit",
                "weapon", WeaponItems.name(weapon), "player", player.getName(),
                "owner", owner == null ? "" : owner.name(), "id", weapon.key());
    }

    private void reset(CommandSender sender, String usage, String[] args) {
        if (args.length != 2) {
            send(sender, "command.usage", "usage", usage);
            return;
        }
        Player player = sender.getServer().getPlayerExact(args[1]);
        if (player == null) {
            send(sender, "command.player-not-found", "input", args[1]);
            return;
        }
        cooldowns.reset(player);
        send(sender, "command.reset", "player", player.getName());
    }

    private void reload(CommandSender sender) {
        int problems = reload.getAsInt();
        if (problems < 0) {
            send(sender, "command.reload-failed");
            return;
        }
        send(sender, "command.reloaded", "count", configuration.catalog().all().size());
        if (problems > 0) {
            send(sender, "command.problems", "count", problems);
        }
    }

    private void send(CommandSender sender, String key, Object... placeholders) {
        sender.sendMessage(configuration.messages().prefixed(key, placeholders));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        List<String> options = new ArrayList<>();
        if (args.length == 1) {
            SUBS.stream().filter(sub -> sender.hasPermission(sub.permission())).map(Sub::name).forEach(options::add);
        } else if (args.length == 2 && args[0].equalsIgnoreCase("recipe") && sender.hasPermission("akashic.menu")) {
            configuration.catalog().all().forEach(weapon -> options.add(weapon.key()));
        } else if (args[0].equalsIgnoreCase("release") && sender.hasPermission("akashic.release")) {
            if (args.length == 2) {
                configuration.catalog().all().stream().filter(weapon -> binding.owner(weapon) != null
                                && (isOwner(sender, binding.owner(weapon))
                                || sender.hasPermission("akashic.release.others")))
                        .forEach(weapon -> options.add(weapon.key()));
            } else if (args.length == 3) {
                options.add("confirm");
            }
        } else if (args.length == 2 && (args[0].equalsIgnoreCase("give") || args[0].equalsIgnoreCase("reset"))
                && sender.hasPermission("akashic." + args[0].toLowerCase(Locale.ROOT))) {
            sender.getServer().getOnlinePlayers().forEach(player -> options.add(player.getName()));
        } else if (args.length == 3 && args[0].equalsIgnoreCase("give") && sender.hasPermission("akashic.give")) {
            options.add("all");
            configuration.catalog().all().forEach(weapon -> options.add(weapon.key()));
        }
        String typed = args[args.length - 1].toLowerCase(Locale.ROOT);
        options.removeIf(option -> !option.toLowerCase(Locale.ROOT).startsWith(typed));
        return options;
    }
}

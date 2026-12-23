package net.tfminecraft.gathering.manager;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import net.tfminecraft.gathering.Gathering;
import net.tfminecraft.gathering.Texts;
import net.tfminecraft.gathering.loader.SpotTypeLoader;
import net.tfminecraft.gathering.spot.GatheringSpot;
import net.tfminecraft.tlibs.feedback.Arg;
import net.tfminecraft.tlibs.feedback.SharedText;

public final class CommandManager implements CommandExecutor, TabCompleter {

    private static final List<String> SUBCOMMANDS = Arrays.asList(
            "reload", "clearcache", "status", "forcespawn", "adminmode", "freshness");

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("gathering.admin")) {
            Texts.shared(sender, SharedText.NO_PERMISSION);
            return true;
        }

        if (args.length == 0) {
            Texts.send(sender, "admin.usage");
            return true;
        }

        String sub = args[0].toLowerCase();
        switch (sub) {
            case "reload" -> handleReload(sender);
            case "clearcache" -> handleClearCache(sender, args);
            case "status" -> handleStatus(sender);
            case "forcespawn" -> handleForceSpawn(sender, args);
            case "adminmode" -> handleAdminMode(sender, args);
            case "freshness" -> handleFreshness(sender);
            default -> Texts.send(sender, "admin.unknown-subcommand");
        }
        return true;
    }

    private void handleReload(CommandSender sender) {
        Gathering.plugin.reloadAll();
        Texts.send(sender, "admin.reloaded");
        List<String> problems = Texts.problems();
        if (problems.isEmpty()) return;
        Texts.send(sender, "admin.problems", Arg.text("count", problems.size()));
        for (String problem : problems) {
            Texts.send(sender, "admin.problem", Arg.text("problem", problem));
        }
    }

    private void handleClearCache(CommandSender sender, String[] args) {
        SpotManager manager = Gathering.plugin.getSpotManager();
        if (args.length >= 2) {
            manager.clearFreshness(args[1]);
            Texts.send(sender, "admin.cache-cleared", Arg.text("world", args[1]));
        } else {
            manager.clearFreshness(null);
            Texts.send(sender, "admin.cache-cleared-everywhere");
        }
    }

    private void handleStatus(CommandSender sender) {
        SpotManager manager = Gathering.plugin.getSpotManager();
        long now = System.currentTimeMillis();
        Texts.send(sender, "admin.status");
        Texts.send(sender, "admin.status-spots", Arg.text("count", manager.getActiveSpotCount()));
        Texts.send(sender, "admin.status-players",
                Arg.text("count", Gathering.plugin.getModeService().activeCount()));
        Texts.send(sender, "admin.status-chunks", Arg.text("count", manager.getTrackedChunkCount()),
                Arg.text("worked", manager.countChunksBelow(0.5, now)));
    }

    private void handleForceSpawn(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            Texts.shared(sender, SharedText.PLAYERS_ONLY);
            return;
        }

        SpotTypeLoader.SpotTypeDefinition type = null;
        if (args.length >= 2) {
            type = SpotTypeLoader.getByString(args[1]);
            if (type == null) {
                Texts.send(sender, "admin.unknown-spot-type", Arg.text("id", args[1]));
                return;
            }
        }

        GatheringSpot spot = Gathering.plugin.getSpawnService().forceSpawn(player, type);
        if (spot == null) {
            Texts.send(sender, "admin.no-surface");
        } else {
            Texts.send(sender, "admin.spawned", Arg.text("id", spot.getSpotTypeId()), Arg.text("place",
                    spot.getBlockX() + ", " + spot.getBlockY() + ", " + spot.getBlockZ()));
        }
    }

    private void handleFreshness(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            Texts.shared(sender, SharedText.PLAYERS_ONLY);
            return;
        }
        SpotManager manager = Gathering.plugin.getSpotManager();
        Location loc = player.getLocation();
        ChunkKey key = ChunkKey.of(loc.getWorld().getName(), loc.getBlockX(), loc.getBlockZ());
        long now = System.currentTimeMillis();
        Texts.send(sender, "admin.freshness", Arg.text("chunk", key),
                Arg.text("depletion", String.format(Locale.ROOT, "%.2f", manager.depletion(key, now))),
                Arg.text("freshness", String.format(Locale.ROOT, "%.0f", manager.freshness(key, now) * 100)));
    }

    private void handleAdminMode(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            Texts.shared(sender, SharedText.PLAYERS_ONLY);
            return;
        }

        AdminModeService adminMode = AdminModeService.get();
        if (args.length < 2) {
            boolean on = adminMode.toggle(player);
            Texts.send(sender, on ? "admin.mode-enabled" : "admin.mode-disabled");
            return;
        }

        String mode = args[1].toLowerCase();
        switch (mode) {
            case "on", "enable", "true" -> {
                adminMode.enable(player);
                Texts.send(sender, "admin.mode-enabled");
            }
            case "off", "disable", "false" -> {
                adminMode.disable(player);
                Texts.send(sender, "admin.mode-disabled");
            }
            default -> Texts.send(sender, "admin.usage-mode");
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission("gathering.admin")) return List.of();

        if (args.length == 1) {
            return filter(SUBCOMMANDS, args[0]);
        }
        if (args.length == 2 && "adminmode".equalsIgnoreCase(args[0])) {
            return filter(Arrays.asList("on", "off"), args[1]);
        }
        if (args.length == 2 && "forcespawn".equalsIgnoreCase(args[0])) {
            return filter(new ArrayList<>(SpotTypeLoader.get().keySet()), args[1]);
        }
        if (args.length == 2 && "clearcache".equalsIgnoreCase(args[0])) {
            return filter(Bukkit.getWorlds().stream().map(World::getName).collect(Collectors.toList()), args[1]);
        }
        return List.of();
    }

    private List<String> filter(List<String> options, String prefix) {
        String lower = prefix.toLowerCase();
        return options.stream().filter(s -> s.toLowerCase().startsWith(lower)).collect(Collectors.toList());
    }
}

package net.tfminecraft.gathering;

import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.bukkit.command.CommandSender;
import org.bukkit.plugin.Plugin;

import net.kyori.adventure.text.Component;
import net.tfminecraft.tlibs.feedback.Arg;
import net.tfminecraft.tlibs.feedback.Message;
import net.tfminecraft.tlibs.feedback.MessageType;
import net.tfminecraft.tlibs.feedback.PluginMessages;
import net.tfminecraft.tlibs.feedback.SharedText;

/**
 * Every text Gathering shows, from {@code messages.yml}. The file gives each text its type, and with it the colour
 * and the place on screen. Until {@link #load} the copy in the jar is used.
 *
 * <p>Nothing here throws: a text that fails must not stop the plugin from loading its saved chunks, or leave a
 * player charged but not gathering.
 */
public final class Texts {

    private static final Logger LOGGER = Logger.getLogger("Gathering");
    private static PluginMessages messages = PluginMessages.bundled(Gathering.class);

    private Texts() {}

    public static void load(Plugin plugin) {
        try {
            messages = PluginMessages.load(plugin);
        } catch (RuntimeException failed) {
            LOGGER.log(Level.SEVERE, "Could not load messages.yml, using the texts from before", failed);
        }
    }

    /** Reads the server's file again. A file that cannot be read keeps the texts it had. */
    public static void reload() {
        messages.reload();
    }

    /** Everything wrong with the server's file, for staff. */
    public static List<String> problems() {
        return messages.problems();
    }

    /** Sends a text, unless it is empty or only spaces. */
    public static void send(CommandSender to, String key, Arg... args) {
        try {
            Message message = messages.get(key, MessageType.INFO, args);
            unlessBlank(message, () -> message.send(to));
        } catch (RuntimeException | LinkageError failed) {
            LOGGER.log(Level.WARNING, "Could not show message '" + key + "'", failed);
        }
    }

    /** Sends wording every plugin shares, without its sound: these commands never had one. */
    public static void shared(CommandSender to, SharedText text) {
        Message message = messages.shared(text);
        unlessBlank(message, () -> to.sendMessage(message.component()));
    }

    private static void unlessBlank(Message message, Runnable show) {
        if (!message.plain().isBlank()) show.run();
    }

    /** The text on the boss bar of someone gathering, or null when it is blank and there should be no bar. */
    public static Component statusBar(int points) {
        try {
            Message message = messages.get("mode.status-bar", MessageType.PROGRESS, Arg.text("mp", points));
            return message.plain().isBlank() ? null : message.component();
        } catch (RuntimeException failed) {
            LOGGER.log(Level.WARNING, "Could not show the gathering bar", failed);
            return null;
        }
    }
}

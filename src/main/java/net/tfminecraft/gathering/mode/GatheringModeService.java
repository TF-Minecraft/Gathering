package net.tfminecraft.gathering.mode;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.tfminecraft.gathering.Gathering;
import net.tfminecraft.gathering.Texts;
import net.tfminecraft.gathering.cache.Cache;
import net.tfminecraft.gathering.utils.CharacterBridge;
import net.tfminecraft.gathering.utils.FocusBridge;

/**
 * Who is searching for gathering spots. Being in the mode costs Mental Points: one charge on entry and
 * one every {@link Cache#drainIntervalSeconds}. The mode ends only when the player turns it off or a
 * charge fails; quitting and plugin shutdown clear it without a refund, while a config reload keeps it.
 * While it is on, a boss bar shows the player's Mental Points.
 */
public final class GatheringModeService implements Listener {

    public enum EnterResult {
        ENTERED,
        ALREADY_ACTIVE,
        NO_CHARACTER,
        NO_FOCUS
    }

    /** The bar text is made again after this many refreshes with the same points, in case its wording changed. */
    static final int REFRESHES_PER_TEXT = 5;

    /** A shown bar, the points in its text and how often it was refreshed since that text was made. */
    private static final class StatusBar {
        private final BossBar bar = BossBar.bossBar(Component.empty(), 0f, BossBar.Color.YELLOW,
                BossBar.Overlay.PROGRESS);
        private int points;
        private int refreshes;
    }

    /** Players in the mode, mapped to seconds since their last charge. */
    private final Map<UUID, Integer> active = new LinkedHashMap<>();
    private final Map<UUID, StatusBar> bars = new HashMap<>();
    private BukkitTask task;

    public void start() {
        stopTask();
        for (StatusBar status : bars.values()) {
            status.refreshes = REFRESHES_PER_TEXT; // a reload may have changed the text
        }
        task = new BukkitRunnable() {
            @Override
            public void run() {
                tick();
            }
        }.runTaskTimer(Gathering.plugin, 20L, 20L);
    }

    public void shutdown() {
        stopTask();
        for (UUID id : new ArrayList<>(active.keySet())) {
            end(id);
        }
    }

    /** Removes the player from the mode and hides their status bar if they are online. */
    private void end(UUID id) {
        active.remove(id);
        hideStatus(id, Bukkit.getPlayer(id));
    }

    private void hideStatus(UUID id, Player player) {
        StatusBar status = bars.remove(id);
        if (status != null && player != null) player.hideBossBar(status.bar);
    }

    private void stopTask() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }

    public boolean isActive(Player player) {
        return player != null && active.containsKey(player.getUniqueId());
    }

    public int activeCount() {
        return active.size();
    }

    /** Online players currently in the mode. */
    public List<Player> activePlayers() {
        List<Player> players = new ArrayList<>(active.size());
        for (UUID id : active.keySet()) {
            Player player = Bukkit.getPlayer(id);
            if (player != null) players.add(player);
        }
        return players;
    }

    public EnterResult enter(Player player) {
        if (isActive(player)) return EnterResult.ALREADY_ACTIVE;
        if (CharacterBridge.getActiveCharacterUuid(player) == null) {
            Texts.send(player, "mode.no-character");
            return EnterResult.NO_CHARACTER;
        }
        if (!FocusBridge.trySpend(player, Cache.drainAmount)) {
            Texts.send(player, "mode.no-focus");
            return EnterResult.NO_FOCUS;
        }
        active.put(player.getUniqueId(), 0);
        Texts.send(player, "mode.enter");
        showStatus(player);
        return EnterResult.ENTERED;
    }

    public boolean leave(Player player) {
        if (!isActive(player)) return false;
        end(player.getUniqueId());
        Texts.send(player, "mode.leave");
        return true;
    }

    /** Returns true if the player is in the mode afterwards. */
    public boolean toggle(Player player) {
        if (isActive(player)) {
            leave(player);
            return false;
        }
        return enter(player) == EnterResult.ENTERED;
    }

    public void tick() {
        for (Map.Entry<UUID, Integer> entry : new ArrayList<>(active.entrySet())) {
            Player player = Bukkit.getPlayer(entry.getKey());
            if (player == null) {
                end(entry.getKey());
                continue;
            }
            int seconds = entry.getValue() + 1;
            if (seconds >= Cache.drainIntervalSeconds) {
                if (!FocusBridge.trySpend(player, Cache.drainAmount)) {
                    end(entry.getKey());
                    Texts.send(player, "mode.out-of-focus");
                    continue;
                }
                seconds = 0;
            }
            active.put(entry.getKey(), seconds);
            if (seconds % 2 == 0) showStatus(player);
        }
    }

    private void showStatus(Player player) {
        UUID id = player.getUniqueId();
        int points = FocusBridge.points(player);
        int max = FocusBridge.max();
        StatusBar status = bars.get(id);
        if (status == null || status.points != points || ++status.refreshes >= REFRESHES_PER_TEXT) {
            Component text = Texts.statusBar(points);
            if (text == null) {
                hideStatus(id, player);
                return;
            }
            if (status == null) {
                status = new StatusBar();
                bars.put(id, status);
            }
            status.bar.name(text);
            status.points = points;
            status.refreshes = 0;
        }
        status.bar.progress(max <= 0 ? 0f : Math.min(1f, Math.max(0f, points / (float) max)));
        player.showBossBar(status.bar);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        active.remove(id);
        bars.remove(id);
    }
}

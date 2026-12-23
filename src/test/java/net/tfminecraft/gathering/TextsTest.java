package net.tfminecraft.gathering;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.*;

import java.nio.file.*;
import java.util.*;
import java.util.regex.*;
import java.util.stream.Stream;
import net.tfminecraft.tlibs.feedback.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;

class TextsTest extends GatheringTestSupport {
  static final Pattern KEY = Pattern.compile("\"((?:mode|spot|admin)\\.[a-z-]+)\"");
  static final Set<String> SETTINGS =
      Set.of("text", "subtitle", "type", "theme", "prefix", "channel", "sound");
  static final Set<String> ACTION_BAR =
      Set.of("mode.no-character", "mode.already-searching", "mode.not-searching", "spot.nothing");

  final YamlConfiguration shipped =
      YamlConfiguration.loadConfiguration(Path.of("src/main/resources/messages.yml").toFile());

  Set<String> keys() {
    Set<String> keys = new TreeSet<>();
    for (String group : shipped.getKeys(false))
      for (String key : shipped.getConfigurationSection(group).getKeys(false)) keys.add(group + "." + key);
    return keys;
  }

  @Test
  void everyKeyInCodeExistsAndEveryKeyInTheFileIsUsed() throws Exception {
    Set<String> used = new TreeSet<>();
    try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
      for (Path file : files.filter(path -> path.toString().endsWith(".java")).toList()) {
        // The loader only names config.yml settings, some of which look the same.
        if (file.endsWith("ConfigLoader.java")) continue;
        Matcher key = KEY.matcher(Files.readString(file));
        while (key.find()) used.add(key.group(1));
      }
    }
    assertEquals(keys(), used);
    assertEquals(List.of(), Texts.problems());
    for (String key : keys()) assertTrue(shipped.isSet(key + ".type"), key);
  }

  @Test
  void noTextIsNamedLikeASetting() {
    for (String key : shipped.getKeys(true)) {
      ConfigurationSection section = shipped.getConfigurationSection(key);
      if (section != null && !section.isSet("text"))
        assertTrue(Collections.disjoint(SETTINGS, section.getKeys(false)), key);
    }
  }

  @Test
  void channelsSoundsAndPrefixesAreAsAgreed() {
    PluginMessages messages = PluginMessages.bundled(Gathering.class);
    for (String key : keys()) {
      Message message = messages.get(key, MessageType.INFO);
      MessageType type = message.type();
      boolean bar = ACTION_BAR.contains(key);
      assertEquals(bar, type == MessageType.DENIED, key);
      if (!key.equals("mode.status-bar"))
        assertEquals(Set.of(bar ? Channel.ACTION_BAR : Channel.CHAT), message.channels(), key);
      // No text ever had a sound.
      if (type == MessageType.ERROR) assertEquals("none", shipped.getString(key + ".sound"), key);
      // Only staff messages carry the plugin name.
      assertTrue(type != MessageType.STAFF || key.startsWith("admin."), key);
      String text = shipped.getString(key + ".text");
      if (bar) assertTrue(text.startsWith("<text>") && text.contains("<denied>"), key);
    }
  }

  @Test
  void aTextOrFileThatFailsStopsNothing() {
    var player = server.addPlayer();
    Arg broken = null;
    assertDoesNotThrow(() -> Texts.send(player, "mode.leave", broken));
    assertEquals(List.of(), said(player));
    Plugin failing = mock(Plugin.class);
    when(failing.getName()).thenReturn("Gathering");
    when(failing.getDataFolder()).thenThrow(new IllegalStateException("no folder"));
    assertDoesNotThrow(() -> Texts.load(failing));
    Texts.send(player, "mode.leave");
    assertEquals(List.of("INFO You stop searching."), said(player));
    try (var arg = mockStatic(Arg.class)) {
      arg.when(() -> Arg.text(anyString(), anyInt())).thenThrow(new IllegalStateException("broken"));
      assertNull(Texts.statusBar(3));
    }
  }
}

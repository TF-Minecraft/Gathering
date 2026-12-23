package net.tfminecraft.gathering;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mockStatic;

import java.nio.file.Files;
import java.nio.file.Path;
import net.tfminecraft.tlibs.feedback.MessageType;
import net.tfminecraft.tlibs.feedback.SentMessages;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.*;
import org.mockbukkit.mockbukkit.*;

class LifecycleTest {
  ServerMock server;

  @BeforeEach
  void setup() {
    server = MockBukkit.mock();
    MockBukkit.createMockPlugin("TLibs");
    MockBukkit.createMockPlugin("RPCharacters");
  }

  @AfterEach
  void teardown() {
    MockBukkit.unmock();
    Gathering.plugin = null;
  }

  @Test
  void pluginCreatesLoadsReloadsAndPreservesExistingConfiguration() throws Exception {
    Gathering plugin = MockBukkit.load(Gathering.class);
    assertSame(plugin, Gathering.plugin);
    assertNotNull(plugin.getSpotManager());
    assertNotNull(plugin.getCommand("gathering").getExecutor());
    assertNotNull(plugin.getCommand("gathering").getTabCompleter());
    assertNotNull(plugin.getCommand("gather").getExecutor());
    assertNotNull(plugin.getCommand("gather").getTabCompleter());
    assertNotNull(plugin.getModeService());
    assertNotNull(plugin.getSpawnService());
    assertTrue(plugin.getDataFolder().toPath().resolve("Data").toFile().isDirectory());
    // A first start writes a file without any text of its own, and the full list beside it.
    var live = plugin.getDataFolder().toPath().resolve("messages.yml");
    assertTrue(YamlConfiguration.loadConfiguration(live.toFile()).getKeys(true).isEmpty());
    assertTrue(
        Files.readString(live.resolveSibling("messages-default.yml")).contains("You stop searching."));
    Files.writeString(live, "mode: {leave: 'Done.'}");
    var file = plugin.getDataFolder().toPath().resolve("config.yml");
    Files.writeString(file, "spawn:\n  interval-seconds: 17\n");
    var types = plugin.getDataFolder().toPath().resolve("spot-types.yml");
    Files.writeString(types, "local:\n  provinces: [4]\n");
    plugin.createFolders();
    plugin.createConfigs();
    plugin.getSpotManager()
        .register(
            net.tfminecraft.gathering.spot.GatheringSpot.create(
                "world", 0, 64, 0, "local", org.bukkit.Material.STONE));
    plugin.reloadAll();
    assertEquals(0, plugin.getSpotManager().getActiveSpotCount());
    assertEquals("mode: {leave: 'Done.'}", Files.readString(live));
    try (var sent = SentMessages.record()) {
      Player player = server.addPlayer();
      Texts.send(player, "mode.leave");
      sent.assertSent(player, MessageType.INFO, "Done.");
    }
    assertEquals(17, net.tfminecraft.gathering.cache.Cache.spawnIntervalSeconds);
    assertEquals("spawn:\n  interval-seconds: 17\n", Files.readString(file));
    try (var provinces = mockStatic(net.tfminecraft.gathering.utils.Provinces.class)) {
      provinces.when(net.tfminecraft.gathering.utils.Provinces::available).thenReturn(true);
      plugin.reloadAll();
    }
    plugin.onDisable();
    try (var paths = Files.walk(plugin.getDataFolder().toPath())) {
      for (var path : paths.sorted(java.util.Comparator.reverseOrder()).toList())
        Files.delete(path);
    }
    plugin.createFolders();
    assertTrue(Files.isDirectory(plugin.getDataFolder().toPath().resolve("Data")));
  }

  static final String SAVED = "{\"depletion\":{\"world:1:2\":{\"value\":2.0,\"updated\":9000000000000}}}";

  @Test
  void aStartThatFailsLeavesSavedChunksAlone() throws Exception {
    Gathering plugin = MockBukkit.load(Gathering.class);
    server.getPluginManager().disablePlugin(plugin);
    Path data = plugin.getDataFolder().toPath().resolve("Data/chunk-cache.json");
    Files.writeString(data, SAVED);
    try (var texts = mockStatic(Texts.class)) {
      texts.when(() -> Texts.load(any())).thenThrow(new NoClassDefFoundError("old TLibs"));
      assertThrows(Throwable.class, () -> server.getPluginManager().enablePlugin(plugin));
    }
    plugin.onDisable();
    assertEquals(SAVED, Files.readString(data));
  }

  @Test
  void aMessagesFileThatCannotBeReadDoesNotKeepSavedChunksFromLoading() throws Exception {
    Gathering plugin = MockBukkit.load(Gathering.class);
    server.getPluginManager().disablePlugin(plugin);
    Path folder = plugin.getDataFolder().toPath();
    Files.writeString(folder.resolve("Data/chunk-cache.json"), SAVED);
    Files.delete(folder.resolve("messages.yml"));
    Files.createDirectory(folder.resolve("messages.yml"));
    server.getPluginManager().enablePlugin(plugin);
    assertTrue(plugin.isEnabled());
    assertFalse(Texts.problems().isEmpty());
    assertEquals(1, plugin.getSpotManager().getTrackedChunkCount());
    plugin.reloadAll();
    assertEquals(1, plugin.getSpotManager().getTrackedChunkCount());
    server.getPluginManager().disablePlugin(plugin);
    assertEquals(SAVED, Files.readString(folder.resolve("Data/chunk-cache.json")));
  }
}

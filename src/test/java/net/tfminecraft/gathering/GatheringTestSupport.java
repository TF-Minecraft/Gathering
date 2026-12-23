package net.tfminecraft.gathering;

import static org.mockito.Mockito.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.logging.Logger;
import net.tfminecraft.gathering.loader.*;
import net.tfminecraft.gathering.mode.GatheringModeService;
import net.tfminecraft.tlibs.feedback.SentMessages;
import org.bukkit.command.CommandSender;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.mockbukkit.mockbukkit.*;

abstract class GatheringTestSupport {
  @TempDir Path temp;
  ServerMock server;
  Gathering plugin;
  GatheringModeService mode;
  SentMessages sent;

  static SpotTypeLoader.SpotTypeDefinition type(String id) {
    return type(id, 1, null);
  }

  static SpotTypeLoader.SpotTypeDefinition type(String id, double weight, Set<Integer> provinces) {
    return new SpotTypeLoader.SpotTypeDefinition(
        id, Set.of(), null, null, null, null, weight, provinces, List.of());
  }

  @BeforeEach
  void setupServer() throws Exception {
    server = MockBukkit.mock();
    plugin = mock(Gathering.class);
    when(plugin.getDataFolder()).thenReturn(temp.toFile());
    when(plugin.getLogger()).thenReturn(Logger.getLogger("GatheringTest"));
    when(plugin.isEnabled()).thenReturn(true);
    when(plugin.getName()).thenReturn("Gathering");
    when(plugin.getResource(anyString()))
        .thenAnswer(a -> Gathering.class.getResourceAsStream("/" + a.getArgument(0)));
    Gathering.plugin = plugin;
    texts("");
    sent = SentMessages.record();
    mode = new GatheringModeService();
    when(plugin.getModeService()).thenReturn(mode);
    CategoryLoader.clear();
    SpotTypeLoader.clear();
    // Reset every Cache value to its documented default.
    new ConfigLoader().load(Files.writeString(temp.resolve("defaults.yml"), "{}").toFile());
  }

  /** Starts with this as the server's messages.yml. */
  void texts(String live) throws Exception {
    Files.writeString(temp.resolve("messages.yml"), live);
    Texts.load(plugin);
  }

  /** Type and visible text of everything sent to someone since the last look, oldest first. */
  List<String> said(CommandSender to) {
    List<String> out = new ArrayList<>();
    for (var one : sent.all()) {
      if (one.to() == to) out.add(one.message().type() + " " + one.message().plain());
    }
    sent.clear();
    return out;
  }

  @AfterEach
  void closeServer() throws Exception {
    sent.close();
    texts("");
    CategoryLoader.clear();
    SpotTypeLoader.clear();
    MockBukkit.unmock();
    Gathering.plugin = null;
  }
}

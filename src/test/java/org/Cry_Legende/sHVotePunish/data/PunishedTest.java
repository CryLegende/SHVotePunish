package org.Cry_Legende.sHVotePunish.data;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Logger;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PunishedTest {

    private static final long DAY = 86_400_000L;
    private static final long NOW = 1000 * DAY;

    @Test
    void protectionEndsAfterTheSetDays() {
        assertTrue(Storage.stillProtected(NOW - 6 * DAY, 7, NOW));
        assertFalse(Storage.stillProtected(NOW - 8 * DAY, 7, NOW));
        assertFalse(Storage.stillProtected(null, 7, NOW));
    }

    @Test
    void zeroNeverProtectsAndMinusOneAlwaysDoes() {
        assertFalse(Storage.stillProtected(NOW, 0, NOW));
        assertTrue(Storage.stillProtected(0L, -1, NOW));
        assertFalse(Storage.stillProtected(0L, 7, NOW));
    }

    @Test
    void theFileIsReplacedInOneGo(@TempDir Path folder) throws Exception {
        Path file = folder.resolve("punished_players.yml");
        Files.writeString(file, "ancien");
        Storage.replace(file, "nouveau é");
        assertEquals("nouveau é", Files.readString(file));
        try (Stream<Path> left = Files.list(folder)) {
            assertEquals(List.of(file), left.toList(), "le fichier temporaire ne reste pas");
        }
    }

    @Test
    void oldFileIsReadAndNothingIsLost() throws Exception {
        UUID old = UUID.randomUUID();
        UUID recent = UUID.randomUUID();
        YamlConfiguration file = new YamlConfiguration();
        file.loadFromString("punished-players:\n- " + old + "\n");
        Map<UUID, Long> punished = Storage.readPunished(file, Logger.getAnonymousLogger());
        assertEquals(Map.of(old, 0L), punished);
        punished.put(recent, NOW);
        Storage.writePunished(file, punished);
        YamlConfiguration again = new YamlConfiguration();
        again.loadFromString(file.saveToString());
        assertEquals(Map.of(old, 0L, recent, NOW), Storage.readPunished(again, Logger.getAnonymousLogger()));
        assertEquals(2, again.getStringList("punished-players").containsAll(List.of(old.toString(), recent.toString())) ? 2 : 0);
    }
}

package org.Cry_Legende.sHVotePunish.managers;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProtectionsTest {

    private static final long MINUTE = 60_000L;
    private static final long HOUR = 60 * MINUTE;
    private static final long NOW = 100 * HOUR;

    private static Deque<Long> faits(long... instants) {
        Deque<Long> d = new ArrayDeque<>();
        for (long t : instants) d.addLast(t);
        return d;
    }

    @Test
    void nothingDoneYetIsAllowed() {
        assertNull(Protections.refusDelais(faits(), NOW, 10 * MINUTE, 3));
    }

    @Test
    void tooSoonAfterTheLastLaunch() {
        assertEquals("refus_delai_lancement", Protections.refusDelais(faits(NOW - 5 * MINUTE), NOW, 10 * MINUTE, 3));
        assertNull(Protections.refusDelais(faits(NOW - 11 * MINUTE), NOW, 10 * MINUTE, 3));
    }

    @Test
    void dailyCapCountsLastTwentyFourHoursOnly() {
        Deque<Long> three = faits(NOW - 20 * HOUR, NOW - 15 * HOUR, NOW - 12 * HOUR);
        assertEquals("refus_limite_jour", Protections.refusDelais(three, NOW, 10 * MINUTE, 3));
        // le plus ancien passe sous le jour écoulé : il est retiré, la place revient
        Deque<Long> expired = faits(NOW - 25 * HOUR, NOW - 15 * HOUR, NOW - 12 * HOUR);
        assertNull(Protections.refusDelais(expired, NOW, 10 * MINUTE, 3));
        assertEquals(2, expired.size());
    }

    @Test
    void zeroCapMeansNoLimit() {
        Deque<Long> many = faits(NOW - 5 * HOUR, NOW - 4 * HOUR, NOW - 3 * HOUR, NOW - 2 * HOUR, NOW - HOUR);
        assertNull(Protections.refusDelais(many, NOW, 10 * MINUTE, 0));
    }

    /** En IPv6, deux appareils d'un même foyer (ou le même appareil le lendemain) n'ont que leurs 64 premiers bits en commun. */
    @Test
    void sameHomeIsOneAddress() throws Exception {
        assertEquals("203.0.113.7", Protections.foyer(InetAddress.getByName("203.0.113.7")));
        String home = Protections.foyer(InetAddress.getByName("2001:db8:1:2:aaaa:bbbb:cccc:1"));
        assertEquals(home, Protections.foyer(InetAddress.getByName("2001:db8:1:2:1234:5678:9abc:def0")));
        assertNotEquals(home, Protections.foyer(InetAddress.getByName("2001:db8:1:3:aaaa:bbbb:cccc:1")));
    }

    /** Celui qui lance un vote compte pour une voix : il ne suffit jamais. */
    @Test
    void oneVoiceNeverPunishes() {
        assertEquals(3, VoteManager.requiredVotes("FIXED", 3, 50));
        assertEquals(2, VoteManager.requiredVotes("FIXED", 1, 50));
        assertEquals(2, VoteManager.requiredVotes("PERCENTAGE", 50, 2));
        assertEquals(13, VoteManager.requiredVotes("PERCENTAGE", 50, 25));
    }

    @Test
    void theShippedWebhookIsNotAnAddress() {
        assertTrue(ConfigManager.adresseReglee("https://discord.com/api/webhooks/1/abc"));
        for (String url : new String[]{"", "https://discord.com/api/webhooks/ID/CHANGE_ME", "VOTRE_URL", "discord.com/api"}) {
            assertFalse(ConfigManager.adresseReglee(url), url);
        }
    }

    /** Un membre du staff invisible ne doit pas se deviner aux textes du vote. */
    @Test
    void theShippedTextsNeverTellThatStaffIsOnline() throws Exception {
        YamlConfiguration messages = livre("messages.yml");
        assertFalse(messages.getString("refus_staff_connecte").toLowerCase(Locale.ROOT).contains("staff"));
        for (String key : messages.getKeys(false)) {
            assertFalse(String.valueOf(messages.get(key)).matches("(?is).*staff.{0,12}connecté.*"), key);
        }
        YamlConfiguration config = livre("config.yml");
        for (String menu : new String[]{"confirmation_menu.confirm_item.lore", "vote_menu.player_head_lore"}) {
            assertFalse(String.join(" ", config.getStringList(menu)).matches("(?is).*staff.{0,12}connecté.*"), menu);
        }
    }

    private static YamlConfiguration livre(String nom) throws Exception {
        try (var lecteur = new InputStreamReader(ProtectionsTest.class.getResourceAsStream("/" + nom), StandardCharsets.UTF_8)) {
            return YamlConfiguration.loadConfiguration(lecteur);
        }
    }

    @Test
    void delayIsCheckedBeforeTheCap() {
        Deque<Long> full = faits(NOW - 3 * HOUR, NOW - 2 * HOUR, NOW - MINUTE);
        assertEquals("refus_delai_lancement", Protections.refusDelais(full, NOW, 10 * MINUTE, 3));
    }
}

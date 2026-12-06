package org.Cry_Legende.sHVotePunish.utils;

import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class TexteTest {

    @Test
    void ampersandCodesBecomeSectionCodes() {
        assertEquals("§7§l« §c§lSGuard §8§l» §cTexte", Texte.couleurs("&7&l« &c&lSGuard &8&l» &cTexte"));
        assertEquals("§a§r§x", Texte.couleurs("&A&R&X"));
    }

    @Test
    void ampersandNotFollowedByACodeStaysAsIs() {
        assertEquals("Tom & Jerry &z &", Texte.couleurs("Tom & Jerry &z &"));
    }

    @Test
    void emptyOrMissingGivesEmpty() {
        assertEquals("", Texte.couleurs(null));
        assertEquals("", Texte.couleurs(""));
    }

    @Test
    void stripRemovesSectionCodesOnly() {
        assertEquals("Vote lancé & 100 %", Texte.sansCouleurs("§a§lVote §rlancé & 100 %"));
        assertNull(Texte.sansCouleurs(null));
    }

    @Test
    void componentKeepsTheTextAndDropsTheCodes() {
        String plain = PlainTextComponentSerializer.plainText().serialize(Texte.composant("§7« §c§lSGuard §8» §fTexte"));
        assertEquals("« SGuard » Texte", plain);
    }

    @Test
    void literalAmpersandIsNotAColourCode() {
        assertEquals("a &c b", PlainTextComponentSerializer.plainText().serialize(Texte.composant("a &c b")));
    }

    @Test
    void linesBecomeComponents() {
        List<String> lignes = List.of("§aun", "§cdeux");
        assertEquals(List.of("un", "deux"), Texte.composants(lignes).stream()
            .map(c -> PlainTextComponentSerializer.plainText().serialize(c)).toList());
    }
}

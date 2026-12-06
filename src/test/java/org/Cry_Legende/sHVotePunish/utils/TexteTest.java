package org.Cry_Legende.sHVotePunish.utils;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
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
        List<String> lignes = List.of("§aun", "", "§cdeux");
        assertEquals(List.of("un", "", "deux"), Texte.objets(lignes).stream()
            .map(c -> PlainTextComponentSerializer.plainText().serialize(c)).toList());
        assertNull(Texte.objets(List.of()));
        assertNull(Texte.objets(null));
    }

    @Test
    void itemTextAfterAColourCodeIsNotItalic() {
        // « &a&lValider » de config.yml : vert, gras, jamais en italique (comme ItemMeta.setDisplayName)
        List<Component> morceaux = Texte.objet("§a§lValider").children();
        assertEquals(1, morceaux.size());
        Component valider = morceaux.get(0);
        assertEquals(NamedTextColor.GREEN, valider.color());
        assertEquals(TextDecoration.State.TRUE, valider.decoration(TextDecoration.BOLD));
        assertEquals(TextDecoration.State.FALSE, valider.decoration(TextDecoration.ITALIC));
    }

    @Test
    void itemTextBeforeAnyCodeKeepsTheGameStyle() {
        Component nom = Texte.objet("Tête §7grise").children().get(0);
        assertEquals("Tête ", PlainTextComponentSerializer.plainText().serialize(nom));
        assertEquals(TextDecoration.State.NOT_SET, nom.decoration(TextDecoration.ITALIC));
        assertNull(nom.color());
    }

    @Test
    void itemTextKeepsAnExplicitItalicAndResets() {
        List<Component> morceaux = Texte.objet("§7a §ob§rc").children();
        assertEquals(3, morceaux.size());
        assertEquals(TextDecoration.State.FALSE, morceaux.get(0).decoration(TextDecoration.ITALIC));
        assertEquals(TextDecoration.State.TRUE, morceaux.get(1).decoration(TextDecoration.ITALIC));
        assertEquals(NamedTextColor.GRAY, morceaux.get(1).color());
        assertEquals(TextDecoration.State.FALSE, morceaux.get(2).decoration(TextDecoration.ITALIC));
        assertNull(morceaux.get(2).color());
    }

    @Test
    void laterColourCodesOnlyUndoTheStylesThatWereSet() {
        // même composant que Bukkit : « &7&l« &cAucun staff » de config.yml
        List<Component> morceaux = Texte.objet("§7§l« §cAucun §astaff").children();
        Component premier = morceaux.get(0);
        assertEquals(TextDecoration.State.FALSE, premier.decoration(TextDecoration.UNDERLINED));
        Component deuxieme = morceaux.get(1);
        assertEquals(NamedTextColor.RED, deuxieme.color());
        assertEquals(TextDecoration.State.FALSE, deuxieme.decoration(TextDecoration.ITALIC));
        assertEquals(TextDecoration.State.FALSE, deuxieme.decoration(TextDecoration.BOLD));
        assertEquals(TextDecoration.State.NOT_SET, deuxieme.decoration(TextDecoration.UNDERLINED));
        Component troisieme = morceaux.get(2);
        assertEquals(TextDecoration.State.FALSE, troisieme.decoration(TextDecoration.ITALIC));
        assertEquals(TextDecoration.State.NOT_SET, troisieme.decoration(TextDecoration.BOLD));
    }

    @Test
    void itemTextReadsHexColours() {
        Component rouge = Texte.objet("§x§f§f§0§0§0§0Rouge").children().get(0);
        assertEquals(TextColor.color(0xFF0000), rouge.color());
        assertEquals(TextDecoration.State.FALSE, rouge.decoration(TextDecoration.ITALIC));
    }

    @Test
    void emptyItemTextGivesNoName() {
        assertNull(Texte.objet(""));
        assertNull(Texte.objet(null));
        assertEquals("un", PlainTextComponentSerializer.plainText().serialize(Texte.objet("un\ndeux")));
    }
}

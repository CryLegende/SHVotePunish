package org.Cry_Legende.sHVotePunish.utils;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Textes de config.yml et de messages.yml : codes &amp; traduits en codes §, puis rendus en composants Adventure aux
 * endroits où le texte part vers un joueur (annonces, titres de menus, noms et descriptions d'objets).
 */
public final class Texte {

    private static final LegacyComponentSerializer SECTION = LegacyComponentSerializer.legacySection();
    private static final String CODES = "0123456789AaBbCcDdEeFfKkLlMmNnOoRrXx";
    private static final Pattern CODE_SECTION = Pattern.compile("(?i)§[0-9A-FK-ORX]");

    private Texte() {
    }

    /** Remplace &amp; par § devant un code de couleur ou de style ; un texte vide ou absent donne une chaîne vide. */
    public static String couleurs(String texte) {
        if (texte == null || texte.isEmpty()) {
            return "";
        }
        char[] lettres = texte.toCharArray();
        for (int i = 0; i < lettres.length - 1; i++) {
            if (lettres[i] == '&' && CODES.indexOf(lettres[i + 1]) > -1) {
                lettres[i] = '§';
                lettres[i + 1] = Character.toLowerCase(lettres[i + 1]);
            }
        }
        return new String(lettres);
    }

    /** Le texte sans ses codes § de couleur et de style. */
    public static String sansCouleurs(String texte) {
        return texte == null ? null : CODE_SECTION.matcher(texte).replaceAll("");
    }

    /** Composant d'un texte aux codes §. */
    public static Component composant(String texte) {
        return SECTION.deserialize(texte == null ? "" : texte);
    }

    /** Composants d'une liste de lignes aux codes §. */
    public static List<Component> composants(List<String> lignes) {
        return lignes.stream().map(Texte::composant).toList();
    }
}

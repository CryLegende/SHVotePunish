package org.Cry_Legende.sHVotePunish.utils;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.legacy.LegacyFormat;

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
    /** Style posé par le premier code couleur ou §r d'un nom d'objet (ou par une couleur hexadécimale) : aucun style. */
    private static final Style SANS_STYLE = Style.style()
        .decoration(TextDecoration.BOLD, false)
        .decoration(TextDecoration.ITALIC, false)
        .decoration(TextDecoration.UNDERLINED, false)
        .decoration(TextDecoration.STRIKETHROUGH, false)
        .decoration(TextDecoration.OBFUSCATED, false)
        .build();
    /** Style posé par les codes couleur suivants : sans italique, les autres styles retirés seulement s'ils étaient mis. */
    private static final Style SANS_ITALIQUE = Style.style().decoration(TextDecoration.ITALIC, false).build();
    private static final TextDecoration[] STYLES = {TextDecoration.BOLD, TextDecoration.ITALIC, TextDecoration.OBFUSCATED,
        TextDecoration.STRIKETHROUGH, TextDecoration.UNDERLINED};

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

    /**
     * Nom ou ligne de description d'objet aux codes §, rendu comme par l'API texte des objets de Bukkit : le texte qui
     * suit un code couleur ou §r perd l'italique et la couleur que le jeu donne aux noms et descriptions, celui qui
     * précède le premier code les garde. Seule la première ligne compte. Vide ou absent : null (pas de nom).
     */
    public static Component objet(String texte) {
        if (texte == null || texte.isEmpty()) {
            return null;
        }
        int saut = texte.indexOf('\n');
        String ligne = saut < 0 ? texte : texte.substring(0, saut);
        TextComponent.Builder racine = Component.text();
        StringBuilder morceau = new StringBuilder();
        Style style = Style.empty();
        boolean remis = false;
        StringBuilder hex = null;
        for (int i = 0; i < ligne.length(); i++) {
            char lettre = ligne.charAt(i);
            char code = i + 1 < ligne.length() ? Character.toLowerCase(ligne.charAt(i + 1)) : ' ';
            if (lettre != '§' || "0123456789abcdefklmnorx".indexOf(code) < 0) {
                morceau.append(lettre);
                continue;
            }
            i++;
            if (!morceau.isEmpty()) {
                racine.append(Component.text(morceau.toString(), style));
                morceau.setLength(0);
            }
            if (code == 'x') {
                hex = new StringBuilder("#");
            } else if (hex != null) {
                hex.append(code);
                if (hex.length() == 7) {
                    style = SANS_STYLE.color(TextColor.fromHexString(hex.toString()));
                    hex = null;
                }
            } else {
                LegacyFormat format = LegacyComponentSerializer.parseChar(code);
                if (format != null && format.decoration() != null) {
                    style = style.decoration(format.decoration(), true);
                } else {
                    Style avant = style;
                    style = (remis ? SANS_ITALIQUE : SANS_STYLE).color(format == null ? null : format.color());
                    remis = true;
                    for (TextDecoration decoration : STYLES) {
                        if (avant.decoration(decoration) == TextDecoration.State.TRUE) {
                            style = style.decoration(decoration, false);
                        }
                    }
                }
            }
        }
        if (!morceau.isEmpty()) {
            racine.append(Component.text(morceau.toString(), style));
        }
        return racine.build();
    }

    /** Description d'objet aux codes §, ligne par ligne comme {@link #objet} ; vide ou absente : null. */
    public static List<Component> objets(List<String> lignes) {
        if (lignes == null || lignes.isEmpty()) {
            return null;
        }
        return lignes.stream().map(ligne -> {
            Component composant = objet(ligne);
            return composant == null ? Component.empty() : composant;
        }).toList();
    }
}

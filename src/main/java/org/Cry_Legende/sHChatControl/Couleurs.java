package org.Cry_Legende.sHChatControl;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;

import java.util.Map;

/**
 * Lecture des textes de configuration : codes &amp; et § (couleurs, styles, &amp;r), &amp;#rrggbb, &amp;x&amp;r&amp;r&amp;g&amp;g&amp;b&amp;b
 * et &lt;#rrggbb&gt;. Une couleur remet les styles à zéro, comme dans le jeu. Les {repères} donnés sont remplacés par
 * leur composant, qui prend le style en cours à cet endroit : le texte d'un joueur n'est jamais lu comme des codes.
 */
final class Couleurs {

    private static final NamedTextColor[] COULEURS = {
            NamedTextColor.BLACK, NamedTextColor.DARK_BLUE, NamedTextColor.DARK_GREEN, NamedTextColor.DARK_AQUA,
            NamedTextColor.DARK_RED, NamedTextColor.DARK_PURPLE, NamedTextColor.GOLD, NamedTextColor.GRAY,
            NamedTextColor.DARK_GRAY, NamedTextColor.BLUE, NamedTextColor.GREEN, NamedTextColor.AQUA,
            NamedTextColor.RED, NamedTextColor.LIGHT_PURPLE, NamedTextColor.YELLOW, NamedTextColor.WHITE};

    private Couleurs() {
    }

    static Component lire(String texte) {
        return lire(texte, Map.of());
    }

    static Component lire(String texte, Map<String, Component> inserts) {
        if (texte == null || texte.isEmpty()) {
            return Component.empty();
        }
        Lecteur l = new Lecteur(inserts);
        l.lire(texte);
        return l.fin();
    }

    /** Le style laissé par une suite de codes (« &amp;e&amp;l » : jaune gras). */
    static Style style(String codes) {
        Lecteur l = new Lecteur(Map.of());
        l.lire(codes == null ? "" : codes);
        return l.style;
    }

    /**
     * La dernière couleur d'un texte à codes, écrite « &amp;c » ou « &amp;#rrggbb » (« &amp;r » quand un &amp;r la
     * suit), vide s'il n'y en a aucune. Les styles (&amp;l, &amp;o…) ne comptent pas.
     */
    static String derniere(String texte) {
        String couleur = "";
        int n = texte.length();
        for (int i = 0; i < n - 1; i++) {
            char c = texte.charAt(i);
            if (c == '<') {
                if (i + 8 < n && texte.charAt(i + 1) == '#' && texte.charAt(i + 8) == '>' && hexa(texte, i + 2, 6, 1)) {
                    couleur = "&#" + texte.substring(i + 2, i + 8).toLowerCase(java.util.Locale.ROOT);
                    i += 8;
                }
                continue;
            }
            if (c != '&' && c != '§') {
                continue;
            }
            char d = Character.toLowerCase(texte.charAt(i + 1));
            if (d == '#' && i + 8 <= n && hexa(texte, i + 2, 6, 1)) {
                couleur = "&#" + texte.substring(i + 2, i + 8).toLowerCase(java.util.Locale.ROOT);
                i += 7;
            } else if (d == 'x' && i + 14 <= n && hexa(texte, i + 3, 6, 2) && codes(texte, i + 2)) {
                StringBuilder hexa = new StringBuilder("&#");
                for (int k = 0; k < 6; k++) {
                    hexa.append(Character.toLowerCase(texte.charAt(i + 3 + 2 * k)));
                }
                couleur = hexa.toString();
                i += 13;
            } else if (hexa(d) || d == 'r') {
                couleur = "&" + d;
                i++;
            }
        }
        return couleur;
    }

    /** nombre chiffres hexadécimaux à partir de debut, un tous les pas caractères. */
    private static boolean hexa(String s, int debut, int nombre, int pas) {
        for (int k = 0; k < nombre; k++) {
            if (!hexa(s.charAt(debut + k * pas))) {
                return false;
            }
        }
        return true;
    }

    private static boolean hexa(char c) {
        return (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
    }

    /** Les six « &amp; » (ou « § ») d'un code &amp;x&amp;r&amp;r&amp;g&amp;g&amp;b&amp;b, à partir de debut. */
    private static boolean codes(String s, int debut) {
        for (int k = 0; k < 6; k++) {
            char c = s.charAt(debut + 2 * k);
            if (c != '&' && c != '§') {
                return false;
            }
        }
        return true;
    }

    /** Le texte sans aucun code, tel qu'il s'affiche. */
    static String sansCodes(String texte) {
        if (texte == null || texte.indexOf('&') < 0 && texte.indexOf('§') < 0 && texte.indexOf('<') < 0) {
            return texte == null ? "" : texte;
        }
        Lecteur l = new Lecteur(Map.of());
        l.brut = new StringBuilder();
        l.lire(texte);
        l.vider();
        return l.brut.toString();
    }

    private static final class Lecteur {

        private final Map<String, Component> inserts;
        private final TextComponent.Builder racine = Component.text();
        private final StringBuilder morceau = new StringBuilder();
        private Style style = Style.empty();
        private StringBuilder brut;

        Lecteur(Map<String, Component> inserts) {
            this.inserts = inserts;
        }

        Component fin() {
            vider();
            return racine.build();
        }

        void vider() {
            if (morceau.isEmpty()) {
                return;
            }
            if (brut != null) {
                brut.append(morceau);
            } else {
                racine.append(Component.text(morceau.toString(), style));
            }
            morceau.setLength(0);
        }

        void lire(String s) {
            int n = s.length();
            for (int i = 0; i < n; i++) {
                char c = s.charAt(i);
                if ((c == '&' || c == '§') && i + 1 < n) {
                    int saut = code(s, i);
                    if (saut > 0) {
                        i += saut - 1;
                        continue;
                    }
                } else if (c == '<' && i + 8 < n) {
                    int saut = balise(s, i);
                    if (saut > 0) {
                        i += saut - 1;
                        continue;
                    }
                } else if (c == '{' && !inserts.isEmpty()) {
                    int ferme = s.indexOf('}', i + 1);
                    if (ferme > 0) {
                        Component insert = inserts.get(s.substring(i + 1, ferme));
                        if (insert != null) {
                            vider();
                            if (brut == null) {
                                racine.append(Component.text().style(style).append(insert).build());
                            }
                            i = ferme;
                            continue;
                        }
                    }
                }
                morceau.append(c);
            }
        }

        /** Applique le code qui commence en i ; rend sa longueur, 0 si ce n'est pas un code. */
        private int code(String s, int i) {
            char k = Character.toLowerCase(s.charAt(i + 1));
            if (k == '#' && i + 8 <= s.length() && hexa(s, i + 2, 6)) {
                couleur(TextColor.fromHexString("#" + s.substring(i + 2, i + 8)));
                return 8;
            }
            if (k == 'x' && i + 14 <= s.length()) {
                StringBuilder hex = new StringBuilder(7).append('#');
                for (int j = i + 2; j < i + 14; j += 2) {
                    char marque = s.charAt(j);
                    if ((marque != '&' && marque != '§') || Character.digit(s.charAt(j + 1), 16) < 0) {
                        return 0;
                    }
                    hex.append(s.charAt(j + 1));
                }
                couleur(TextColor.fromHexString(hex.toString()));
                return 14;
            }
            int indice = Character.digit(k, 16);
            if (indice >= 0) {
                couleur(COULEURS[indice]);
                return 2;
            }
            TextDecoration deco = switch (k) {
                case 'k' -> TextDecoration.OBFUSCATED;
                case 'l' -> TextDecoration.BOLD;
                case 'm' -> TextDecoration.STRIKETHROUGH;
                case 'n' -> TextDecoration.UNDERLINED;
                case 'o' -> TextDecoration.ITALIC;
                default -> null;
            };
            if (deco != null) {
                vider();
                style = style.decorate(deco);
                return 2;
            }
            if (k == 'r') {
                vider();
                style = Style.empty();
                return 2;
            }
            return 0;
        }

        /** &lt;#rrggbb&gt; change la couleur, &lt;/#rrggbb&gt; est ignoré. */
        private int balise(String s, int i) {
            if (s.charAt(i + 1) == '#' && hexa(s, i + 2, 6) && s.charAt(i + 8) == '>') {
                couleur(TextColor.fromHexString(s.substring(i + 1, i + 8)));
                return 9;
            }
            if (i + 9 < s.length() && s.charAt(i + 1) == '/' && s.charAt(i + 2) == '#' && hexa(s, i + 3, 6) && s.charAt(i + 9) == '>') {
                return 10;
            }
            return 0;
        }

        private void couleur(TextColor couleur) {
            vider();
            style = Style.style(couleur);
        }

        private static boolean hexa(String s, int debut, int longueur) {
            for (int j = debut; j < debut + longueur; j++) {
                if (Character.digit(s.charAt(j), 16) < 0) {
                    return false;
                }
            }
            return true;
        }
    }
}

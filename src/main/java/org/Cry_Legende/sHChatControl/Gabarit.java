package org.Cry_Legende.sHChatControl;

import org.bukkit.entity.Player;

import java.time.Instant;
import java.time.ZoneId;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Valeurs d'un texte de configuration pour un joueur : {joueur}, {arrivee}, placeholders %…% de PlaceholderAPI, puis
 * {nombre:…} et {duree:jours:heures:minutes}. Le texte tapé par un joueur ne passe jamais ici.
 */
final class Gabarit {

    private static final Pattern FONCTION = Pattern.compile("\\{(nombre|duree):([^{}]*)}");

    private Gabarit() {
    }

    /** Le texte rempli pour « joueur », ou null quand une valeur demandée manque (la ligne qui la porte est retirée). */
    static String remplir(SHChatControl plugin, Player joueur, String texte) {
        if (texte == null || texte.isEmpty()) {
            return "";
        }
        String t = texte.replace("{joueur}", joueur.getName());
        if (t.contains("{arrivee}")) {
            long premiere = joueur.getFirstPlayed();
            if (premiere <= 0) {
                return null;
            }
            t = t.replace("{arrivee}", plugin.reglages().formatDate.format(Instant.ofEpochMilli(premiere).atZone(ZoneId.systemDefault())));
        }
        if (t.indexOf('%') >= 0 && plugin.papi()) {
            t = LienPapi.remplir(joueur, t);
        }
        if (t.indexOf('{') < 0) {
            return t;
        }
        Matcher m = FONCTION.matcher(t);
        StringBuilder out = null;
        int fin = 0;
        while (m.find()) {
            String valeur = fonction(plugin, m.group(1), m.group(2));
            if (valeur == null) {
                return null;
            }
            if (out == null) {
                out = new StringBuilder(t.length());
            }
            out.append(t, fin, m.start()).append(valeur);
            fin = m.end();
        }
        return out == null ? t : out.append(t, fin, t.length()).toString();
    }

    /** Placeholders seuls, sans les fonctions : pour une valeur comparée telle quelle (AFK). */
    static String placeholder(SHChatControl plugin, Player joueur, String texte) {
        return plugin.papi() && texte.indexOf('%') >= 0 ? LienPapi.remplir(joueur, texte) : texte;
    }

    private static String fonction(SHChatControl plugin, String nom, String arguments) {
        String brut = Couleurs.sansCodes(arguments);
        String separateur = plugin.reglages().separateurMilliers;
        if (nom.equals("nombre")) {
            return Nombres.entier(brut, separateur);
        }
        String[] parts = brut.split(":", -1);
        if (parts.length != 3) {
            return null;
        }
        Textes t = plugin.textes();
        return Nombres.duree(parts[0], parts[1], parts[2], t.texte("unites.jours"), t.texte("unites.heures"), t.texte("unites.minutes"),
                separateur);
    }
}

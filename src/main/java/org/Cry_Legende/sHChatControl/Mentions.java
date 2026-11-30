package org.Cry_Legende.sHChatControl;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextReplacementConfig;
import net.kyori.adventure.text.format.Style;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * Pseudos des joueurs en ligne, pour trouver les mentions d'un message sans parcourir tous les joueurs : un mot du
 * message qui est un pseudo entier (majuscules ignorées) mentionne ce joueur.
 */
final class Mentions implements Listener {

    private final Map<String, UUID> pseudos = new ConcurrentHashMap<>();

    Mentions() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            pseudos.put(p.getName().toLowerCase(Locale.ROOT), p.getUniqueId());
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void arrivee(PlayerJoinEvent e) {
        pseudos.put(e.getPlayer().getName().toLowerCase(Locale.ROOT), e.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void depart(PlayerQuitEvent e) {
        pseudos.remove(e.getPlayer().getName().toLowerCase(Locale.ROOT), e.getPlayer().getUniqueId());
    }

    /** Joueurs dont le pseudo entier est un mot du texte, sans l'auteur. */
    Set<UUID> trouver(String texte, UUID auteur) {
        Set<UUID> out = null;
        int n = texte.length();
        int debut = -1;
        for (int i = 0; i <= n; i++) {
            boolean lettre = i < n && mot(texte.charAt(i));
            if (lettre) {
                if (debut < 0) {
                    debut = i;
                }
                continue;
            }
            if (debut >= 0) {
                int longueur = i - debut;
                if (longueur >= 3 && longueur <= 16) {
                    UUID id = pseudos.get(texte.substring(debut, i).toLowerCase(Locale.ROOT));
                    if (id != null && !id.equals(auteur)) {
                        if (out == null) {
                            out = new LinkedHashSet<>();
                        }
                        out.add(id);
                    }
                }
                debut = -1;
            }
        }
        return out == null ? Set.of() : out;
    }

    /** Le message avec chaque occurrence entière du pseudo dans le style donné. */
    static Component mettreEnAvant(Component message, String pseudo, Style style) {
        Pattern motif = Pattern.compile("(?<![A-Za-z0-9_])" + Pattern.quote(pseudo) + "(?![A-Za-z0-9_])", Pattern.CASE_INSENSITIVE);
        return message.replaceText(TextReplacementConfig.builder().match(motif)
                .replacement((resultat, bloc) -> Component.text(resultat.group(), style)).build());
    }

    private static boolean mot(char c) {
        return c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c >= '0' && c <= '9' || c == '_';
    }
}

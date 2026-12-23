package org.Cry_Legende.sHChatControl;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Les messages privés et les mentions reçus par un joueur AFK, remontrés à son retour. Gardés en mémoire seulement : un
 * joueur qui se déconnecte les perd. Un message retiré du chat ou d'un joueur ignoré entre-temps ne revient pas.
 * Seuls les joueurs qui ont des messages en attente sont regardés, une fois par seconde.
 */
final class Absences implements Listener {

    /** « id » : identifiant du message du chat, null pour un message privé. « auteur » : null pour la console. */
    record Manque(String id, UUID auteur, Component ligne, long instant) {
    }

    /** Au-delà, les plus anciens ne sont plus que comptés. */
    private static final int GARDES = 100;

    private static final class Boite {
        final ArrayDeque<Manque> lignes = new ArrayDeque<>();
        int oubliees;
    }

    private final SHChatControl plugin;
    private final Map<UUID, Boite> boites = new ConcurrentHashMap<>();

    Absences(SHChatControl plugin) {
        this.plugin = plugin;
    }

    /** Le joueur est-il AFK, et ses messages sont-ils à garder ? */
    boolean absent(Player p) {
        Reglages r = plugin.reglages();
        return r.absence && estAfk(p, r);
    }

    boolean estAfk(Player p, Reglages r) {
        return !r.afkPlaceholder.isEmpty()
                && Gabarit.placeholder(plugin, p, r.afkPlaceholder).strip().equalsIgnoreCase(r.afkValeur);
    }

    void garder(UUID joueur, Manque m) {
        boites.compute(joueur, (id, boite) -> {
            Boite b = boite == null ? new Boite() : boite;
            b.lignes.add(m);
            if (b.lignes.size() > GARDES) {
                b.lignes.poll();
                b.oubliees++;
            }
            return b;
        });
    }

    /** Des messages viennent d'être retirés du chat : ils ne reviendront pas. */
    void oublier(Set<String> ids) {
        for (UUID joueur : boites.keySet()) {
            boites.computeIfPresent(joueur, (id, b) -> {
                b.lignes.removeIf(m -> m.id() != null && ids.contains(m.id()));
                return b.lignes.isEmpty() ? null : b;
            });
        }
    }

    /** Rend leurs messages aux joueurs qui ne sont plus AFK. */
    void verifier() {
        if (boites.isEmpty()) {
            return;
        }
        Reglages r = plugin.reglages();
        for (UUID joueur : boites.keySet()) {
            Player p = Bukkit.getPlayer(joueur);
            if (p == null) {
                boites.remove(joueur);
            } else if (!estAfk(p, r)) {
                Boite b = boites.remove(joueur);
                if (b != null && r.absence) {
                    montrer(p, b, r);
                }
            }
        }
    }

    private void montrer(Player p, Boite b, Reglages r) {
        List<Manque> lignes = new ArrayList<>(b.lignes.size());
        for (Manque m : b.lignes) {
            if (m.auteur() == null || !plugin.ignores().ignore(p.getUniqueId(), m.auteur())) {
                lignes.add(m);
            }
        }
        if (lignes.isEmpty()) {
            return;
        }
        Textes t = plugin.textes();
        int total = lignes.size() + b.oubliees;
        int debut = Math.max(0, lignes.size() - r.absenceMessages);
        int reste = total - (lignes.size() - debut);
        t.envoyer(p, "absence.titre", "nombre", Integer.toString(total));
        if (reste > 0) {
            t.envoyer(p, reste == 1 ? "absence.reste-un" : "absence.reste", "nombre", Integer.toString(reste));
        }
        long maintenant = System.currentTimeMillis();
        for (Manque m : lignes.subList(debut, lignes.size())) {
            Component ligne = t.composant("absence.ligne", Map.of("temps", anciennete(maintenant - m.instant(), t)),
                    Map.of("message", m.ligne()));
            p.sendMessage(ligne != null ? ligne : m.ligne());
        }
    }

    private static String anciennete(long millis, Textes t) {
        long minutes = millis / 60_000L;
        if (minutes < 1) {
            return t.texte("absence.a-l-instant");
        }
        String cle = minutes < 60 ? "absence.il-y-a-minutes" : "absence.il-y-a-heures";
        return t.texte(cle, "nombre", Long.toString(minutes < 60 ? minutes : minutes / 60));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void depart(PlayerQuitEvent e) {
        boites.remove(e.getPlayer().getUniqueId());
    }
}

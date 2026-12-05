package org.Cry_Legende.sHChatControl;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;

/**
 * Complétion du chat : avec Tab, un joueur qui écrit dans le chat se voit proposer les mots-clés de mots-cles.yml qu'il
 * a le droit d'utiliser, en plus des pseudos que le jeu propose déjà. La liste est envoyée à la connexion, puis
 * seulement quand elle change (reload, permissions, monde) et seulement pour ce qui a changé : un joueur dont la liste
 * reste la même ne reçoit rien.
 */
final class Completions implements Listener {

    /**
     * LuckPerms annonce le recalcul d'un groupe avant de remettre à jour les permissions de ses joueurs, et un
     * changement de monde ou de contexte lui arrive aussi après l'évènement : ces deux cas relisent les permissions un
     * instant plus tard.
     */
    private static final long DELAI_MS = 500;

    private final SHChatControl plugin;
    private final ScheduledExecutorService rythme;
    /** Les mots envoyés à chaque joueur : seule la différence part ensuite. */
    private final Map<UUID, Set<String>> envoyes = new ConcurrentHashMap<>();
    private final AtomicBoolean groupeEnAttente = new AtomicBoolean();

    Completions(SHChatControl plugin, ScheduledExecutorService rythme) {
        this.plugin = plugin;
        this.rythme = rythme;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void arrivee(PlayerJoinEvent e) {
        actualiser(e.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void monde(PlayerChangedWorldEvent e) {
        Player joueur = e.getPlayer();
        plusTard(() -> actualiser(joueur));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void depart(PlayerQuitEvent e) {
        envoyes.remove(e.getPlayer().getUniqueId());
    }

    /** Les mots que ce joueur peut se voir proposer : ceux des mots-clés qu'il a le droit d'utiliser. */
    Set<String> mots(Player joueur) {
        Reglages r = plugin.reglages();
        MotsCles.Reglage m = plugin.motsCles().reglage();
        if (!r.completion || m == null || m.max() <= 0 || m.entrees().isEmpty()) {
            return Set.of();
        }
        Set<String> out = new HashSet<>();
        for (MotsCles.Entree e : m.entrees()) {
            if (!e.permission().isEmpty() && !joueur.hasPermission(e.permission())) {
                continue;
            }
            if (r.completionTousLesMots) {
                out.addAll(e.mots());
            } else {
                out.add(e.mots().get(0));
            }
        }
        return out;
    }

    /** Les mots proposés à ce joueur qui commencent par ce début, pour la complétion d'un message privé. */
    List<String> commencant(Player joueur, String debut) {
        List<String> out = new ArrayList<>();
        for (String mot : mots(joueur)) {
            if (mot.startsWith(debut.toLowerCase(Locale.ROOT))) {
                out.add(mot);
            }
        }
        out.sort(null);
        return out;
    }

    /** Met la liste du joueur à jour : retire ce qui n'est plus permis, ajoute ce qui l'est. Sûr depuis n'importe quel fil. */
    void actualiser(Player joueur) {
        try {
            envoyes.compute(joueur.getUniqueId(), (id, avant) -> {
                if (!joueur.isOnline()) {
                    return null;
                }
                Set<String> voulus = mots(joueur);
                Set<String> anciens = avant == null ? Set.of() : avant;
                if (!voulus.equals(anciens)) {
                    List<String> retirer = new ArrayList<>();
                    for (String mot : anciens) {
                        if (!voulus.contains(mot)) {
                            retirer.add(mot);
                        }
                    }
                    List<String> ajouter = new ArrayList<>();
                    for (String mot : voulus) {
                        if (!anciens.contains(mot)) {
                            ajouter.add(mot);
                        }
                    }
                    if (!retirer.isEmpty()) {
                        joueur.removeCustomChatCompletions(retirer);
                    }
                    if (!ajouter.isEmpty()) {
                        joueur.addCustomChatCompletions(ajouter);
                    }
                }
                return voulus.isEmpty() ? null : voulus;
            });
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.WARNING, "Complétion du chat de " + joueur.getName() + " non mise à jour", e);
        }
    }

    /** LuckPerms vient de recalculer un groupe : tous les joueurs sont relus, une seule fois pour une rafale de recalculs. */
    void apresRecalculGroupe() {
        if (groupeEnAttente.compareAndSet(false, true)) {
            if (!plusTard(() -> {
                groupeEnAttente.set(false);
                toutActualiser();
            })) {
                groupeEnAttente.set(false);
            }
        }
    }

    private boolean plusTard(Runnable travail) {
        try {
            rythme.schedule(() -> {
                try {
                    travail.run();
                } catch (Throwable t) {
                    plugin.getLogger().log(Level.WARNING, "Complétion du chat non mise à jour", t);
                }
            }, DELAI_MS, TimeUnit.MILLISECONDS);
            return true;
        } catch (RejectedExecutionException arret) {
            return false;
        }
    }

    /** Un recalcul de ses permissions : sans effet pour un joueur qui n'est pas en ligne. */
    void apresRecalcul(UUID id) {
        Player joueur = Bukkit.getPlayer(id);
        if (joueur != null) {
            actualiser(joueur);
        }
    }

    void toutActualiser() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            actualiser(p);
        }
    }

    /** À l'arrêt du plugin : les mots envoyés sont retirés de la complétion des joueurs. */
    void arreter() {
        for (Map.Entry<UUID, Set<String>> e : envoyes.entrySet()) {
            Player joueur = Bukkit.getPlayer(e.getKey());
            if (joueur != null) {
                try {
                    joueur.removeCustomChatCompletions(e.getValue());
                } catch (RuntimeException ignore) {
                    // joueur en cours de déconnexion
                }
            }
        }
        envoyes.clear();
    }
}

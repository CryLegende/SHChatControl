package org.Cry_Legende.sHChatControl;

import io.netty.channel.Channel;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;

/**
 * Le bouton [X] du staff. Chaque message du chat garde la liste de ceux qui l'ont reçu ; le retirer renvoie leur chat
 * sans lui, à « joueurs-par-tick » joueurs toutes les 50 ms, chacun sur son fil réseau. Rien ne passe par le fil
 * principal, et un joueur qui n'a plus le message dans son historique n'est pas touché.
 */
final class Retraits implements Listener {

    record Envoi(String id, String auteur, String texte, List<UUID> destinataires, long instant) {
    }

    /** Les messages à enlever du chat d'un joueur : leurs marques et l'instant du plus ancien. Un seul renvoi. */
    private record Travail(UUID joueur, Set<String> marques, long depuis, Object vide) {
    }

    private final SHChatControl plugin;
    private final Map<String, Envoi> recents = new LinkedHashMap<>();
    private final Queue<Travail> file = new ConcurrentLinkedQueue<>();
    private final ScheduledExecutorService rythme;

    Retraits(SHChatControl plugin, ScheduledExecutorService rythme) {
        this.plugin = plugin;
        this.rythme = rythme;
        rythme.scheduleWithFixedDelay(() -> {
            try {
                avancer();
            } catch (Throwable t) {
                plugin.getLogger().log(java.util.logging.Level.WARNING, "Retrait de message interrompu", t);
            }
        }, 50, 50, TimeUnit.MILLISECONDS);
    }

    /** Pose l'historique de chat et le contrôle des commandes répétées sur la connexion de chaque joueur, dès son arrivée. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void arrivee(PlayerJoinEvent e) {
        poser(e.getPlayer());
    }

    void poser(Player p) {
        if (!Reseau.preparer(p, plugin.getLogger())) {
            return;
        }
        Channel c = Reseau.canal(p);
        if (c == null) {
            return;
        }
        Repetitions.poser(c, () -> plugin.reglages().repetitions);
        boolean parServeur = plugin.clicsParServeur(p);
        UUID id = p.getUniqueId();
        String nom = p.getName();
        boolean icones = plugin.voitIcones(p);
        UnaryOperator<Object> autres = paquet -> Reseau.iconer(paquet, icones && plugin.reglages().icones);
        UnaryOperator<Object> avantDepart = paquet -> autres.apply(Reseau.citer(paquet, plugin.citees(), parServeur, plugin.commandesVues(id)));
        // sur le fil de la connexion : quand beaucoup de joueurs arrivent d'un coup, l'encodeur peut ne pas être encore remis après la
        // configuration ; ce que le serveur a déjà demandé sur ce fil y passe avant
        c.eventLoop().execute(() -> poserHistorique(nom, c, avantDepart, autres, true));
    }

    private void poserHistorique(String nom, Channel c, UnaryOperator<Object> avantDepart, UnaryOperator<Object> autres, boolean reessayer) {
        // connexion fermée : le joueur est reparti, rien à garder
        if (!plugin.isEnabled() || !c.isActive() || Historique.poser(c, plugin.reglages().historiqueParJoueur, avantDepart, autres)) {
            return;
        }
        if (reessayer) {
            c.eventLoop().schedule(() -> poserHistorique(nom, c, avantDepart, autres, false), 1, TimeUnit.SECONDS);
        } else {
            plugin.getLogger().warning("Connexion de " + nom + " sans encodeur : son chat ne garde pas d'historique (couches : "
                    + String.join(", ", c.pipeline().names()) + ").");
        }
    }

    void toutRetirer() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            Channel c = Reseau.canal(p);
            if (c != null) {
                Historique.retirer(c);
                Repetitions.retirer(c);
            }
        }
    }

    void noter(String id, Player auteur, String texte, List<UUID> destinataires, long instant) {
        synchronized (recents) {
            recents.put(id, new Envoi(id, auteur.getName(), texte, List.copyOf(destinataires), instant));
            int max = plugin.reglages().memoireMessages;
            while (recents.size() > max) {
                recents.remove(recents.keySet().iterator().next());
            }
        }
    }

    /**
     * Retire un message du chat de tous ceux qui l'ont reçu. Le chat de celui qui a cliqué est traité tout de suite, les
     * autres à la suite. null si le message est inconnu ou trop ancien.
     */
    Envoi retirer(String id, UUID clic) {
        Envoi e;
        synchronized (recents) {
            e = recents.remove(id);
        }
        if (e != null) {
            effacer(List.of(e), clic);
        }
        return e;
    }

    /** Retire d'un coup tous les messages récents de ce pseudo, du plus ancien au plus récent. */
    List<Envoi> retirerTous(String pseudo, UUID clic) {
        List<Envoi> retires = new ArrayList<>();
        synchronized (recents) {
            for (Iterator<Envoi> it = recents.values().iterator(); it.hasNext(); ) {
                Envoi e = it.next();
                if (e.auteur().equalsIgnoreCase(pseudo)) {
                    retires.add(e);
                    it.remove();
                }
            }
        }
        if (!retires.isEmpty()) {
            effacer(retires, clic);
        }
        return retires;
    }

    /** Nombre de messages de ce pseudo encore retirables. */
    int compter(String pseudo) {
        synchronized (recents) {
            return (int) recents.values().stream().filter(e -> e.auteur().equalsIgnoreCase(pseudo)).count();
        }
    }

    /** Les pseudos des messages encore retirables. */
    Set<String> auteurs() {
        synchronized (recents) {
            return recents.values().stream().map(Envoi::auteur).collect(Collectors.toCollection(TreeSet::new));
        }
    }

    private void effacer(List<Envoi> envois, UUID clic) {
        Set<String> ids = new HashSet<>();
        envois.forEach(e -> ids.add(e.id()));
        plugin.absences().oublier(ids);
        if (!Reseau.pret()) {
            return;
        }
        int lignes = plugin.reglages().lignesVides;
        Object vide = lignes > 0 ? Reseau.paquet(Component.text("\n".repeat(lignes - 1))) : null;
        Map<UUID, Set<String>> marques = new LinkedHashMap<>();
        Map<UUID, Long> depuis = new HashMap<>();
        for (Envoi e : envois) {
            for (UUID j : e.destinataires()) {
                marques.computeIfAbsent(j, k -> new HashSet<>()).add(Ligne.MARQUE + e.id());
                depuis.putIfAbsent(j, e.instant());
            }
        }
        marques.forEach((j, m) -> {
            Travail t = new Travail(j, m, depuis.get(j), vide);
            if (!j.equals(clic) || !lancer(t)) {
                file.add(t);
            }
        });
    }

    /** Envoie le travail sur le fil réseau du joueur. Faux si le joueur ou son historique n'est plus là. */
    private boolean lancer(Travail t) {
        Player p = Bukkit.getPlayer(t.joueur());
        Channel c = p == null ? null : Reseau.canal(p);
        Historique h = c == null ? null : Historique.de(c);
        if (h == null) {
            return false;
        }
        c.eventLoop().execute(() -> h.effacer(t.marques(), t.depuis(), t.vide()));
        return true;
    }

    private void avancer() {
        if (file.isEmpty()) {
            return;
        }
        int budget = plugin.reglages().joueursParTick;
        int faits = 0;
        Travail t;
        while (faits < budget && (t = file.poll()) != null) {
            if (lancer(t)) {
                faits++;
            }
        }
    }

    void arreter() {
        rythme.shutdownNow();
        file.clear();
    }
}

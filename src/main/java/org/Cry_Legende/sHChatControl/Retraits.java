package org.Cry_Legende.sHChatControl;

import io.netty.channel.Channel;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Le bouton [X] du staff. Chaque message du chat garde la liste de ceux qui l'ont reçu ; le retirer renvoie leur chat
 * sans lui, à « joueurs-par-tick » joueurs toutes les 50 ms, chacun sur son fil réseau. Rien ne passe par le fil
 * principal, et un joueur qui n'a plus le message dans son historique n'est pas touché.
 */
final class Retraits implements Listener {

    record Envoi(String id, String auteur, String texte, List<UUID> destinataires, long instant) {
    }

    private record Travail(UUID joueur, Envoi envoi, Object vide) {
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

    /** Pose l'historique de chat sur la connexion de chaque joueur, dès son arrivée. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void arrivee(PlayerJoinEvent e) {
        poser(e.getPlayer());
    }

    void poser(Player p) {
        if (!Reseau.preparer(p, plugin.getLogger())) {
            return;
        }
        Channel c = Reseau.canal(p);
        if (c != null && !Historique.poser(c, plugin.reglages().historiqueParJoueur)) {
            plugin.getLogger().warning("Connexion de " + p.getName() + " sans encodeur : son chat ne garde pas d'historique.");
        }
    }

    void toutRetirer() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            Channel c = Reseau.canal(p);
            if (c != null) {
                Historique.retirer(c);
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

    /** Retire un message du chat de tous ceux qui l'ont reçu. null si le message est inconnu ou trop ancien. */
    Envoi retirer(String id) {
        Envoi e;
        synchronized (recents) {
            e = recents.remove(id);
        }
        if (e == null || !Reseau.pret()) {
            return e;
        }
        int lignes = plugin.reglages().lignesVides;
        Object vide = lignes > 0 ? Reseau.paquet(Component.text("\n".repeat(lignes - 1))) : null;
        for (UUID j : e.destinataires()) {
            file.add(new Travail(j, e, vide));
        }
        return e;
    }

    private void avancer() {
        if (file.isEmpty()) {
            return;
        }
        int budget = plugin.reglages().joueursParTick;
        int faits = 0;
        Travail t;
        while (faits < budget && (t = file.poll()) != null) {
            Player p = Bukkit.getPlayer(t.joueur());
            if (p == null) {
                continue;
            }
            Channel c = Reseau.canal(p);
            Historique h = c == null ? null : Historique.de(c);
            if (h == null) {
                continue;
            }
            faits++;
            Travail travail = t;
            c.eventLoop().execute(() -> h.effacer(Ligne.MARQUE + travail.envoi().id(), travail.envoi().instant(), travail.vide()));
        }
    }

    void arreter() {
        rythme.shutdownNow();
        file.clear();
    }
}

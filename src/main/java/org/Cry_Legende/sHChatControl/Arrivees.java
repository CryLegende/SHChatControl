package org.Cry_Legende.sHChatControl;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.List;
import java.util.Map;

/**
 * Arrivées, départs et morts. Les messages du jeu sont coupés ; une arrivée est annoncée dans le chat (sauf pour un
 * joueur caché), et plusieurs joueurs qui arrivent ensemble tiennent en une ligne ; un joueur tué par un autre est annoncé dans la barre d'action de tous.
 */
final class Arrivees implements Listener {

    /** Ticks entre deux regards sur ceux qui arrivent ensemble. */
    private static final long REGARD = 10L;

    private final SHChatControl plugin;
    private final Ensemble<Player> ensemble = new Ensemble<>();
    private boolean regarde;

    Arrivees(SHChatControl plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void arrivee(PlayerJoinEvent e) {
        Reglages r = plugin.reglages();
        if (r.couperArriveeJeu) {
            e.joinMessage(null);
        }
        if (!r.arrivees) {
            return;
        }
        Player p = e.getPlayer();
        // Un tick plus tard (par défaut) : le joueur voit sa propre arrivée, et son vanish est posé
        Bukkit.getScheduler().runTaskLater(plugin, () -> annoncer(p), r.arriveeDelaiTicks);
    }

    private void annoncer(Player p) {
        if (!p.isOnline() || Vanish.cache(p)) {
            return;
        }
        int fenetre = plugin.reglages().arriveesEnsembleTicks;
        if (fenetre <= 0 || ensemble.seul(p, Bukkit.getCurrentTick(), fenetre)) {
            ecrire(p);
        } else if (!regarde) {
            regarde = true;
            Bukkit.getScheduler().runTaskLater(plugin, this::regarder, REGARD);
        }
    }

    /** Plus personne n'arrive : quelques joueurs s'annoncent un par un, une foule en une seule ligne. */
    private void regarder() {
        List<Player> finis = ensemble.finis(Bukkit.getCurrentTick(), plugin.reglages().arriveesEnsembleTicks).stream()
            .filter(p -> p.isOnline() && !Vanish.cache(p)).toList();
        if (finis.size() < plugin.reglages().arriveesEnsembleDes) {
            finis.forEach(this::ecrire);
        } else {
            ecrire("arrivee.ensemble", Map.of("nombre", String.valueOf(finis.size())));
        }
        regarde = !ensemble.vide();
        if (regarde) {
            Bukkit.getScheduler().runTaskLater(plugin, this::regarder, REGARD);
        }
    }

    private void ecrire(Player p) {
        ecrire(p.hasPermission(plugin.reglages().arriveePermissionStaff) ? "arrivee.staff" : "arrivee.joueur", Map.of("joueur", p.getName()));
    }

    private void ecrire(String cle, Map<String, String> valeurs) {
        Component ligne = plugin.textes().composant(cle, valeurs, Map.of());
        if (ligne == null) {
            return;
        }
        for (Player autre : Bukkit.getOnlinePlayers()) {
            autre.sendMessage(ligne);
        }
        Bukkit.getConsoleSender().sendMessage(ligne);
    }

    /** Un départ, expulsion comprise : Paper donne le message d'expulsion à cet évènement. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void depart(PlayerQuitEvent e) {
        if (plugin.reglages().couperDepartJeu) {
            e.quitMessage(null);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void mort(PlayerDeathEvent e) {
        if (plugin.reglages().couperMortJeu) {
            e.deathMessage(null);
        }
        Player tueur = e.getEntity().getKiller();
        if (tueur == null || tueur == e.getEntity() || !plugin.reglages().tuePvpBarre) {
            return;
        }
        Component barre = plugin.textes().composant("mort.tue-par-joueur",
                Map.of("victime", e.getEntity().getName(), "tueur", tueur.getName()), Map.of());
        if (barre == null) {
            return;
        }
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.sendActionBar(barre);
        }
    }
}

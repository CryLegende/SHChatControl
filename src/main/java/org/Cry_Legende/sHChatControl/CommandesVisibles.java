package org.Cry_Legende.sHChatControl;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerCommandSendEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Les commandes que chaque joueur voit avec Tab (tab.yml). Le filtre se fait sur la liste de commandes que le serveur
 * envoie au jeu du joueur, avant qu'elle parte : rien n'est lu ni réécrit dans le réseau. Une commande qui n'est pas
 * dans la liste du joueur reste utilisable si elle existe et qu'il y a droit : seule la liste change.
 * <p>
 * La liste est renvoyée à un joueur seulement quand son groupe change (permissions, monde) ou après un reload.
 */
final class CommandesVisibles implements Listener {

    /** LuckPerms annonce un recalcul avant d'avoir remis à jour les permissions : on relit un instant plus tard. */
    private static final long DELAI_TICKS = 10;
    /** La commande d'administration du plugin n'est jamais proposée à qui ne peut en utiliser aucune sous-commande. */
    private static final String RACINE_ADMIN = "shchatcontrol";

    private final SHChatControl plugin;
    /** Le groupe de la dernière liste envoyée à chaque joueur (« * » : il voit tout). */
    private final Map<UUID, String> envoyes = new ConcurrentHashMap<>();

    CommandesVisibles(SHChatControl plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void envoyees(PlayerCommandSendEvent e) {
        Player p = e.getPlayer();
        Tab tab = plugin.reglages().tab;
        Tab.Groupe g = tab.groupeDe(p);
        envoyes.put(p.getUniqueId(), cle(tab, g));
        if (!tab.actif || g == null) {
            return;
        }
        Set<String> permises = g.commandes();
        boolean admin = !Commandes.sousCommandes(p).isEmpty();
        e.getCommands().removeIf(c -> {
            String nom = c.toLowerCase(Locale.ROOT);
            return !permises.contains(nom) || (!admin && nom.equals(RACINE_ADMIN));
        });
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void depart(PlayerQuitEvent e) {
        envoyes.remove(e.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void monde(PlayerChangedWorldEvent e) {
        actualiserPlusTard(e.getPlayer());
    }

    private static String cle(Tab tab, Tab.Groupe g) {
        return !tab.actif || g == null ? "*" : g.nom();
    }

    /** Un recalcul des permissions du joueur : sa liste est renvoyée si son groupe a changé. */
    void apresRecalcul(UUID id) {
        Player p = Bukkit.getPlayer(id);
        if (p != null) {
            actualiserPlusTard(p);
        }
    }

    /** LuckPerms vient de recalculer un groupe : tous les joueurs sont relus. */
    void apresRecalculGroupe() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            actualiserPlusTard(p);
        }
    }

    private void actualiserPlusTard(Player p) {
        p.getScheduler().runDelayed(plugin, t -> {
            Tab tab = plugin.reglages().tab;
            String voulu = cle(tab, tab.groupeDe(p));
            if (!voulu.equals(envoyes.get(p.getUniqueId()))) {
                p.updateCommands();
            }
        }, null, DELAI_TICKS);
    }

    /** Après un reload : tous les joueurs reçoivent la liste d'après les nouveaux fichiers. */
    void toutRenvoyer() {
        envoyes.clear();
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.getScheduler().run(plugin, t -> p.updateCommands(), null);
        }
    }

    /** Le groupe que ce joueur reçoit (« tout » s'il voit tout), pour /shchatcontrol tab. */
    String groupe(Player p) {
        Tab tab = plugin.reglages().tab;
        Tab.Groupe g = tab.groupeDe(p);
        return g == null ? null : g.nom();
    }
}

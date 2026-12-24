package org.Cry_Legende.sHChatControl;

import io.papermc.paper.connection.PlayerGameConnection;
import io.papermc.paper.event.player.PlayerCustomClickEvent;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Le clic d'une commande citée par le serveur (Citees), quand il passe par le serveur. Le client est une source non fiable :
 * seule une commande de la liste « lancer » part, comme si le joueur l'avait tapée.
 */
final class Clics implements Listener {

    /** Deux clics plus rapprochés n'en font qu'un. */
    private static final long ECART = 300_000_000L;

    private final SHChatControl plugin;
    private final Map<UUID, Long> derniers = new ConcurrentHashMap<>();

    Clics(SHChatControl plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void clic(PlayerCustomClickEvent e) {
        String commande = Citees.commande(e.getIdentifier());
        Citees citees = plugin.citees();
        if (commande == null || citees == null || !citees.sure(commande) || !(e.getCommonConnection() instanceof PlayerGameConnection g)) {
            return;
        }
        Player p = g.getPlayer();
        long maintenant = System.nanoTime();
        Long avant = derniers.get(p.getUniqueId());
        if (avant != null && maintenant - avant < ECART) {
            return;
        }
        derniers.put(p.getUniqueId(), maintenant);
        p.getScheduler().run(plugin, t -> p.chat("/" + commande), null);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void depart(PlayerQuitEvent e) {
        derniers.remove(e.getPlayer().getUniqueId());
    }
}

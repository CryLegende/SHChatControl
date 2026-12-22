package org.Cry_Legende.sHChatControl;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;

import java.util.Locale;

/**
 * Règles de regles.yml : une commande listée est refusée avec son message, dans les mondes de la règle, sauf pour qui a
 * sa permission. La forme « /plugin:commande » compte comme « /commande », et une règle peut aussi refuser en bloc tout un
 * espace de noms (« espaces-de-noms: [bukkit] » : /bukkit:plugins, /bukkit:ver…). Les boutons de menu qui font taper une
 * commande au joueur passent par ici aussi.
 */
final class Regles implements Listener {

    private final SHChatControl plugin;

    Regles(SHChatControl plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void commande(PlayerCommandPreprocessEvent e) {
        Reglages r = plugin.reglages();
        if (r.regles.isEmpty()) {
            return;
        }
        String ligne = e.getMessage();
        if (ligne.length() < 2) {
            return;
        }
        String[] mots = ligne.substring(1).strip().toLowerCase(Locale.ROOT).split("\\s+");
        int deuxPoints = mots[0].indexOf(':');
        String espace = null;
        if (deuxPoints >= 0) {
            espace = mots[0].substring(0, deuxPoints);
            mots[0] = mots[0].substring(deuxPoints + 1);
        }
        if (mots[0].equals("shchatcontrol")) {
            // les clics du chat ([X], [item]) lancent cette commande : aucune règle ne peut la refuser
            return;
        }
        Player p = e.getPlayer();
        for (Reglages.Regle regle : r.regles) {
            if (!regle.vise(mots, espace)) {
                continue;
            }
            if (regle.mondes() != null && !regle.mondes().contains(p.getWorld().getName().toLowerCase(Locale.ROOT))) {
                continue;
            }
            if (!regle.sautPermission().isEmpty() && p.hasPermission(regle.sautPermission())) {
                continue;
            }
            e.setCancelled(true);
            for (String l : regle.message()) {
                p.sendMessage(plugin.textes().cliquables(Couleurs.lire(l)));
            }
            return;
        }
    }
}

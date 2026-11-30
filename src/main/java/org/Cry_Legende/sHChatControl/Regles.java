package org.Cry_Legende.sHChatControl;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;

import java.util.Locale;

/**
 * Règles de regles.yml : une commande listée est refusée avec son message, dans les mondes de la règle, sauf pour qui a
 * sa permission. La forme « /plugin:commande » compte comme « /commande ». Les boutons de menu qui font taper une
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
        if (deuxPoints >= 0) {
            mots[0] = mots[0].substring(deuxPoints + 1);
        }
        Player p = e.getPlayer();
        for (Reglages.Regle regle : r.regles) {
            if (!correspond(regle, mots)) {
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

    /** Une entrée « is go » correspond à « /is go … » ; une entrée d'un mot à la commande seule ou suivie d'arguments. */
    private static boolean correspond(Reglages.Regle regle, String[] mots) {
        for (String[] entree : regle.commandes()) {
            if (entree.length > mots.length) {
                continue;
            }
            boolean ok = true;
            for (int i = 0; i < entree.length && ok; i++) {
                ok = entree[i].equals(mots[i]);
            }
            if (ok) {
                return true;
            }
        }
        return false;
    }
}

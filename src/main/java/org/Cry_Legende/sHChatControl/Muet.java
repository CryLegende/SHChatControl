package org.Cry_Legende.sHChatControl;

import org.bukkit.entity.Player;

import java.lang.reflect.Method;
import java.net.InetSocketAddress;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Joueur rendu muet par LiteBans, lu par son API (une requête en base : jamais sur le fil principal). Sans LiteBans,
 * personne n'est muet ici.
 */
final class Muet {

    private final Logger log;
    private final Method base;
    private final Method estMuet;

    Muet(Logger log, boolean liteBans) {
        this.log = log;
        Method b = null;
        Method m = null;
        if (liteBans) {
            try {
                Class<?> c = Class.forName("litebans.api.Database");
                b = c.getMethod("get");
                m = c.getMethod("isPlayerMuted", UUID.class, String.class);
            } catch (ReflectiveOperationException | LinkageError e) {
                log.log(Level.WARNING, "API de LiteBans introuvable : les messages privés des joueurs muets ne sont pas bloqués ici", e);
            }
        }
        this.base = b;
        this.estMuet = m;
    }

    boolean actif() {
        return estMuet != null;
    }

    boolean muet(Player p) {
        if (estMuet == null) {
            return false;
        }
        try {
            InetSocketAddress adresse = p.getAddress();
            String ip = adresse == null || adresse.getAddress() == null ? null : adresse.getAddress().getHostAddress();
            return (boolean) estMuet.invoke(base.invoke(null), p.getUniqueId(), ip);
        } catch (ReflectiveOperationException | RuntimeException e) {
            log.log(Level.WARNING, "Lecture du mute de " + p.getName() + " impossible dans LiteBans", e);
            return false;
        }
    }
}

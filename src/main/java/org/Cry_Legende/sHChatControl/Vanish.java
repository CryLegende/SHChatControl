package org.Cry_Legende.sHChatControl;

import org.bukkit.entity.Player;
import org.bukkit.metadata.MetadataValue;

/** Un joueur caché : la marque « vanished » que posent les plugins de vanish (PremiumVanish, Essentials…). */
final class Vanish {

    private Vanish() {
    }

    static boolean cache(Player p) {
        for (MetadataValue v : p.getMetadata("vanished")) {
            if (v.asBoolean()) {
                return true;
            }
        }
        return false;
    }
}

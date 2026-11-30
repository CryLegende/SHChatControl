package org.Cry_Legende.sHChatControl;

import me.clip.placeholderapi.PlaceholderAPI;
import org.bukkit.OfflinePlayer;

/** Seule classe qui touche à PlaceholderAPI : sans lui elle n'est jamais chargée. */
final class LienPapi {

    private LienPapi() {
    }

    static String remplir(OfflinePlayer joueur, String texte) {
        return PlaceholderAPI.setPlaceholders(joueur, texte);
    }
}

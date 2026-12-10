package org.Cry_Legende.sHChatControl;

import me.clip.placeholderapi.PlaceholderAPI;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

/** Seule classe qui touche à PlaceholderAPI : sans lui elle n'est jamais chargée. */
final class LienPapi {

    private LienPapi() {
    }

    static String remplir(OfflinePlayer joueur, String texte) {
        return PlaceholderAPI.setPlaceholders(joueur, texte);
    }

    /** Déclare %shchatcontrol_couleur% et %shchatcontrol_espion% ; rend de quoi le retirer à l'arrêt. couleurs est null sans LuckPerms. */
    static Runnable enregistrer(SHChatControl plugin, CouleurGrade couleurs) {
        Extension extension = new Extension(plugin, couleurs);
        extension.register();
        return extension::unregister;
    }

    private static final class Extension extends PlaceholderExpansion {

        private final SHChatControl plugin;
        private final CouleurGrade couleurs;

        Extension(SHChatControl plugin, CouleurGrade couleurs) {
            this.plugin = plugin;
            this.couleurs = couleurs;
        }

        @Override
        public @NotNull String getIdentifier() {
            return "shchatcontrol";
        }

        @Override
        public @NotNull String getAuthor() {
            return "Cry_Legende";
        }

        @Override
        public @NotNull String getVersion() {
            return plugin.getPluginMeta().getVersion();
        }

        @Override
        public boolean persist() {
            return true;
        }

        @Override
        public String onRequest(OfflinePlayer joueur, @NotNull String params) {
            if (params.equalsIgnoreCase("espion")) {
                Player membre = joueur == null ? null : joueur.getPlayer();
                Espion espion = plugin.espion();
                return membre != null && espion != null && espion.actif(membre) ? "oui" : "non";
            }
            if (!params.equalsIgnoreCase("couleur")) {
                return null;
            }
            Player enLigne = joueur == null ? null : joueur.getPlayer();
            return enLigne == null || couleurs == null ? "" : couleurs.de(enLigne);
        }
    }
}

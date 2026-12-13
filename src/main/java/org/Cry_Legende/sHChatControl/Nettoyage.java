package org.Cry_Legende.sHChatControl;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Level;

/**
 * /clearchat : pousse l'ancien chat hors de l'écran avec des lignes vides, pour tout le monde (sauf la permission
 * shchatcontrol.clearchat.bypass), pour un joueur ou pour soi. Avec SHNetwork et {@code clearchat.reseau}, le
 * nettoyage général atteint aussi les autres serveurs du réseau et un joueur d'un autre serveur peut être visé ;
 * sans lui, seuls les joueurs de ce serveur sont atteints.
 */
final class Nettoyage {

    static final String PERM = "shchatcontrol.clearchat";
    static final String PERM_BYPASS = "shchatcontrol.clearchat.bypass";
    static final String PERM_AUTRE = "shchatcontrol.clearchat.other";

    /** Ce que le nettoyage demande au réseau. Seule {@link LienShNetwork} connaît SHNetwork. */
    interface ReseauClear {

        /** Joueur d'un autre serveur du réseau (identifiant et pseudo), ou null. */
        Distant trouver(String pseudo);

        void nettoyerTous(String par);

        void nettoyerJoueur(java.util.UUID joueur, String par);

        record Distant(java.util.UUID uuid, String pseudo) {
        }
    }

    private final SHChatControl plugin;
    private ReseauClear reseau;

    Nettoyage(SHChatControl plugin) {
        this.plugin = plugin;
    }

    /** Branche le réseau si SHNetwork est là et que {@code clearchat.reseau} est vrai ; sinon le nettoyage reste local. */
    void brancher() {
        if (!plugin.reglages().clearchatReseau || !Bukkit.getPluginManager().isPluginEnabled("SHNetwork")) {
            return;
        }
        try {
            reseau = LienShNetwork.ouvrir(this::nettoyerTous, (uuid, par) -> {
                Player cible = Bukkit.getPlayer(uuid);
                if (cible != null) {
                    nettoyerCible(cible, par);
                }
            });
            plugin.getLogger().info("SHNetwork détecté : /clearchat nettoie le chat de tout le réseau.");
        } catch (RuntimeException | LinkageError e) {
            reseau = null;
            plugin.getLogger().log(Level.WARNING, "SHNetwork présent mais inutilisable, /clearchat reste local à ce serveur : " + e);
        }
    }

    void commande(CommandSender s, String[] args) {
        Textes t = plugin.textes();
        if (args.length == 0) {
            if (!s.hasPermission(PERM)) {
                t.envoyer(s, "clearchat.refus");
                return;
            }
            nettoyerTous(s.getName());
            if (reseau != null) {
                reseau.nettoyerTous(s.getName());
            }
            return;
        }
        if (args.length > 1) {
            t.envoyer(s, "clearchat.usage");
            return;
        }
        if (args[0].equalsIgnoreCase("self")) {
            if (!(s instanceof Player p)) {
                t.envoyer(s, "joueur-seulement");
                return;
            }
            lignesVides(p);
            t.envoyer(p, "clearchat.soi");
            return;
        }
        if (!s.hasPermission(PERM_AUTRE)) {
            t.envoyer(s, "clearchat.refus-autre");
            return;
        }
        Player cible = Bukkit.getPlayerExact(args[0]);
        if (cible == null && reseau != null) {
            ReseauClear.Distant distant = reseau.trouver(args[0]);
            if (distant != null) {
                reseau.nettoyerJoueur(distant.uuid(), s.getName());
                t.envoyer(s, "clearchat.autre", "cible", distant.pseudo());
                return;
            }
        }
        if (cible == null) {
            cible = Bukkit.getPlayer(args[0]);
        }
        if (cible == null) {
            t.envoyer(s, "clearchat.introuvable");
            return;
        }
        nettoyerCible(cible, s.getName());
        t.envoyer(s, "clearchat.autre", "cible", cible.getName());
    }

    List<String> completer(CommandSender s, String debut) {
        List<String> out = new ArrayList<>();
        if ("self".startsWith(debut)) {
            out.add("self");
        }
        if (s.hasPermission(PERM_AUTRE)) {
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (p.getName().toLowerCase(Locale.ROOT).startsWith(debut) && Prives.visible(s, p)) {
                    out.add(p.getName());
                }
            }
        }
        return out;
    }

    /** Nettoie le chat des joueurs de ce serveur sans la permission de bypass, puis l'annonce à tous. */
    private void nettoyerTous(String par) {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!p.hasPermission(PERM_BYPASS)) {
                lignesVides(p);
            }
        }
        Component annonce = plugin.textes().composant("clearchat.general", Map.of("joueur", par), Map.of());
        if (annonce != null) {
            Bukkit.broadcast(annonce);
        }
    }

    private void nettoyerCible(Player cible, String par) {
        lignesVides(cible);
        plugin.textes().envoyer(cible, "clearchat.cible", "joueur", par);
    }

    private void lignesVides(Player p) {
        Component vide = Component.empty();
        for (int i = plugin.reglages().clearchatLignes; i > 0; i--) {
            p.sendMessage(vide);
        }
    }
}

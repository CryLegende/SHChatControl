package org.Cry_Legende.sHChatControl;

import com.destroystokyo.paper.event.brigadier.AsyncPlayerSendSuggestionsEvent;
import com.mojang.brigadier.context.StringRange;
import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.suggestion.Suggestions;
import org.Cry_Legende.socle.JoueursVus;
import org.Cry_Legende.socle.PlacePseudo;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.logging.Level;

/**
 * Tab propose aussi les joueurs récents qui ne sont pas en ligne, sur les commandes de tab.yml (« joueurs-recents ») qui savent
 * quoi faire d'un joueur absent. Ce que la commande propose elle-même reste en tête, puis viennent les autres joueurs en ligne,
 * puis les absents, du plus récent au plus ancien.
 * <p>
 * La liste est gardée en mémoire et dans data/joueurs-vus.txt. Sans ce fichier, elle est refaite une fois d'après les fichiers de
 * joueur du monde, sur un fil à part.
 */
final class Pseudos implements Listener {

    private static final String FICHIER = "data/joueurs-vus.txt";
    private static final String ENTETE = """
            Écrit par le plugin : dernière présence de chaque joueur (secondes depuis 1970) et pseudo, du plus récent au plus ancien.
            Sert à proposer les joueurs absents avec Tab (tab.yml, joueurs-recents). Supprimé, il est refait au démarrage suivant.""";
    /** Le jeu n'envoie pas de commande plus longue ; au-delà, rien n'est découpé. */
    private static final int LONGUEUR_MAX = 256;

    /**
     * @param permission ce qu'il faut avoir pour que la liste serve ; vide : tout le monde
     * @param jours      les joueurs venus depuis ce nombre de jours ; 0 : tous
     * @param maximum    nombre d'absents proposés au plus
     */
    record Liste(String nom, String permission, int jours, int maximum, List<PlacePseudo> places) {
    }

    private final SHChatControl plugin;
    private final JoueursVus vus = new JoueursVus();
    private volatile boolean arret;

    Pseudos(SHChatControl plugin) {
        this.plugin = plugin;
    }

    /** La section « joueurs-recents » de tab.yml ; vide si elle n'y est pas. */
    static List<Liste> lire(YamlConfiguration y) {
        ConfigurationSection s = y.getConfigurationSection("joueurs-recents");
        List<Liste> out = new ArrayList<>();
        if (s == null) {
            return out;
        }
        for (String nom : s.getKeys(false)) {
            ConfigurationSection l = s.getConfigurationSection(nom);
            if (l == null) {
                throw new FichierFaux("tab.yml", "joueurs-recents : « " + nom + " » n'est pas une section");
            }
            List<PlacePseudo> places = new ArrayList<>();
            for (String ligne : l.getStringList("commandes")) {
                try {
                    places.add(PlacePseudo.lire(ligne));
                } catch (IllegalArgumentException e) {
                    throw new FichierFaux("tab.yml", "joueurs-recents, " + nom + " : " + e.getMessage());
                }
            }
            out.add(new Liste(nom, l.getString("permission", ""), Math.max(0, l.getInt("jours", 92)), Math.clamp(l.getInt("maximum", 500), 0, 1000), List.copyOf(places)));
        }
        return List.copyOf(out);
    }

    /** Relit la liste gardée, ou la refait d'après les fichiers de joueur du monde. */
    void demarrer() {
        try {
            vus.lire(fichier());
        } catch (IOException e) {
            plugin.getLogger().warning(FICHIER + " illisible (" + e.getMessage() + ") : la liste est refaite.");
        }
        boolean refaire = vus.nombre() == 0;
        for (Player p : Bukkit.getOnlinePlayers()) {
            vus.voir(p.getName(), maintenant());
        }
        if (refaire) {
            Thread.ofPlatform().name("SHChatControl joueurs vus").daemon().priority(Thread.MIN_PRIORITY).start(this::refaire);
        }
    }

    private void refaire() {
        try {
            long debut = System.nanoTime();
            List<JoueursVus.Vu> lus = new ArrayList<>();
            for (OfflinePlayer o : Bukkit.getOfflinePlayers()) {
                if (arret) {
                    return;
                }
                String nom = o.getName();
                if (nom != null) {
                    lus.add(JoueursVus.vu(nom, o.getLastSeen() / 1000));
                }
            }
            vus.ajouter(lus);
            garder();
            plugin.getLogger().info("Joueurs récents pour Tab : " + lus.size() + " joueurs relus dans le monde en "
                    + (System.nanoTime() - debut) / 1_000_000 + " ms.");
        } catch (Throwable t) {
            plugin.getLogger().log(Level.WARNING, "Joueurs récents pour Tab : la liste n'a pas pu être refaite, elle se remplira avec les arrivées", t);
        }
    }

    /** Écrit la liste si elle a changé. */
    void garder() {
        try {
            vus.ecrire(fichier(), ENTETE);
        } catch (IOException e) {
            plugin.getLogger().warning(FICHIER + " non écrit : " + e.getMessage());
        }
    }

    void arreter() {
        arret = true;
        for (Player p : Bukkit.getOnlinePlayers()) {
            vus.voir(p.getName(), maintenant());
        }
        garder();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void arrivee(PlayerJoinEvent e) {
        vus.voir(e.getPlayer().getName(), maintenant());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void depart(PlayerQuitEvent e) {
        vus.voir(e.getPlayer().getName(), maintenant());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void propositions(AsyncPlayerSendSuggestionsEvent e) {
        String ligne = e.getBuffer();
        if (ligne.length() < 2 || ligne.length() > LONGUEUR_MAX || ligne.charAt(0) != '/') {
            return;
        }
        String[] mots = ligne.substring(1).split(" ", -1);
        Liste l = mots.length < 2 ? null : liste(e.getPlayer(), mots);
        if (l == null) {
            return;
        }
        Player lecteur = e.getPlayer();
        // Le jeu ne pose la question que pour une commande qu'il connaît : hors de sa liste, c'est un client modifié
        Set<String> vues = plugin.commandesVues(lecteur.getUniqueId());
        if (vues != null && !vues.contains(mots[0].toLowerCase(Locale.ROOT))) {
            return;
        }
        List<Suggestion> deja = e.getSuggestions().getList();
        List<Suggestion> out = new ArrayList<>(deja);
        Set<String> pris = new HashSet<>();
        pris.add(lecteur.getName().toLowerCase(Locale.ROOT));
        for (Suggestion s : deja) {
            pris.add(s.getText().toLowerCase(Locale.ROOT));
        }
        String debut = mots[mots.length - 1];
        StringRange place = deja.isEmpty() ? StringRange.between(ligne.length() - debut.length(), ligne.length()) : e.getSuggestions().getRange();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getName().regionMatches(true, 0, debut, 0, debut.length()) && Prives.visible(lecteur, p)
                    && pris.add(p.getName().toLowerCase(Locale.ROOT))) {
                out.add(new Suggestion(place, p.getName()));
            }
        }
        long depuis = l.jours() == 0 ? 0 : maintenant() - l.jours() * 86_400L;
        for (String nom : vus.chercher(debut, depuis, l.maximum(), pris)) {
            out.add(new Suggestion(place, nom));
        }
        if (out.size() > deja.size()) {
            // new Suggestions garde cet ordre ; Suggestions.create remettrait tout par ordre alphabétique
            e.setSuggestions(new Suggestions(place, out));
        }
    }

    /** La liste dont une commande a son pseudo à cet endroit ; un alias compte comme sa commande. */
    private Liste liste(Player lecteur, String[] mots) {
        String racine = mots[0].toLowerCase(Locale.ROOT);
        Command tapee = null;
        boolean cherchee = false;
        for (Liste l : plugin.reglages().pseudos) {
            if (!l.permission().isEmpty() && !lecteur.hasPermission(l.permission())) {
                continue;
            }
            for (PlacePseudo p : l.places()) {
                if (!p.ici(mots)) {
                    continue;
                }
                if (p.racine.equals(racine)) {
                    return l;
                }
                if (!cherchee) {
                    tapee = Bukkit.getCommandMap().getCommand(racine);
                    cherchee = true;
                }
                if (tapee != null && Bukkit.getCommandMap().getCommand(p.racine) == tapee) {
                    return l;
                }
            }
        }
        return null;
    }

    /** Les commandes des listes que ce serveur n'a pas, pour signaler une faute de frappe après un reload. */
    Set<String> inconnues() {
        Set<String> out = new java.util.TreeSet<>();
        for (Liste l : plugin.reglages().pseudos) {
            for (PlacePseudo p : l.places()) {
                if (Bukkit.getCommandMap().getCommand(p.racine) == null) {
                    out.add("/" + p.racine);
                }
            }
        }
        return out;
    }

    private Path fichier() {
        return plugin.getDataFolder().toPath().resolve(FICHIER);
    }

    private static long maintenant() {
        return System.currentTimeMillis() / 1000;
    }
}

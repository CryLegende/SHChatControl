package org.Cry_Legende.sHChatControl;

import org.Cry_Legende.socle.FichierConfig;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public final class SHChatControl extends JavaPlugin {

    private static final List<String> FICHIERS = List.of("config.yml", "messages.yml", "chat.yml", "regles.yml", "mots-cles.yml", "tab.yml");
    private static final String PERM_COULEURS = "shchatcontrol.couleurs";

    private volatile Reglages reglages;
    private volatile Textes textes;
    private boolean papi;
    private ExecutorService filChat;
    private ExecutorService filMp;
    private ScheduledExecutorService filRythme;
    private Auteurs auteurs;
    private Mentions mentions;
    private Prives prives;
    private Espion espion;
    private Retraits retraits;
    private Muet muet;
    private MotsCles motsCles;
    private Apercu apercu;
    private CouleurGrade couleurGrade;
    private Completions completions;
    private CommandesVisibles commandesVisibles;
    private CommandesRatees commandesRatees;
    private volatile Citees citees;
    private boolean viaVersion;
    private Nettoyage nettoyage;
    private Absences absences;
    private final Ignores ignores = new Ignores();
    private Runnable retirerPapi;

    @Override
    public void onEnable() {
        declarerPermissions();
        for (String f : FICHIERS) {
            if (!new File(getDataFolder(), f).exists()) {
                saveResource(f, false);
            }
        }
        motsCles = new MotsCles(this);
        try {
            reglages = lireReglages();
            textes = new Textes(charger("messages.yml"));
            motsCles.appliquer(MotsCles.lire(lire("mots-cles.yml")));
            citees = lireCitees();
        } catch (RuntimeException e) {
            getLogger().severe("Configuration invalide, plugin désactivé. " + e.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        PluginManager pm = getServer().getPluginManager();
        papi = pm.isPluginEnabled("PlaceholderAPI");
        viaVersion = pm.isPluginEnabled("ViaVersion");
        if (pm.isPluginEnabled("LuckPerms")) {
            couleurGrade = new CouleurGrade(this);
            pm.registerEvents(couleurGrade, this);
        }
        if (papi) {
            retirerPapi = LienPapi.enregistrer(this, couleurGrade);
        }
        muet = new Muet(getLogger(), pm.isPluginEnabled("LiteBans"));
        filChat = Executors.newSingleThreadExecutor(Thread.ofPlatform().name("SHChatControl chat").daemon().factory());
        filMp = Executors.newSingleThreadExecutor(Thread.ofPlatform().name("SHChatControl mp").daemon().factory());
        filRythme = Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform().name("SHChatControl retraits").daemon().factory());

        auteurs = new Auteurs(this);
        mentions = new Mentions();
        prives = new Prives(this, filMp);
        espion = new Espion(this);
        retraits = new Retraits(this, filRythme);
        apercu = new Apercu(this);
        absences = new Absences(this);
        filRythme.scheduleWithFixedDelay(() -> {
            try {
                absences.verifier();
            } catch (Throwable t) {
                getLogger().log(java.util.logging.Level.WARNING, "Messages reçus pendant une absence non remontrés", t);
            }
        }, 1, 1, TimeUnit.SECONDS);
        filRythme.scheduleWithFixedDelay(() -> {
            try {
                prives.inactives();
            } catch (Throwable t) {
                getLogger().log(java.util.logging.Level.WARNING, "Fermeture des conversations inactives impossible", t);
            }
        }, 30, 30, TimeUnit.SECONDS);

        // en premier : un « :shop » du chat est retiré avant que les autres écoutes du chat le voient
        commandesRatees = new CommandesRatees(this);
        pm.registerEvents(commandesRatees, this);
        commandesVisibles = new CommandesVisibles(this);
        pm.registerEvents(commandesVisibles, this);
        reglages.tab.declarer(pm);
        pm.registerEvents(new Diffusion(this, filChat), this);
        pm.registerEvents(mentions, this);
        pm.registerEvents(prives, this);
        pm.registerEvents(espion, this);
        pm.registerEvents(retraits, this);
        pm.registerEvents(new Arrivees(this), this);
        pm.registerEvents(new Regles(this), this);
        pm.registerEvents(apercu, this);
        pm.registerEvents(new Clics(this), this);
        pm.registerEvents(absences, this);
        completions = new Completions(this, filRythme);
        pm.registerEvents(completions, this);
        if (couleurGrade != null) {
            couleurGrade.surRecalcul(completions::apresRecalcul, completions::apresRecalculGroupe);
            couleurGrade.surRecalcul(commandesVisibles::apresRecalcul, commandesVisibles::apresRecalculGroupe);
        }

        nettoyage = new Nettoyage(this);
        Commandes commandes = new Commandes(this);
        for (String nom : List.of("mp", "r", "spy", "clearchat", "shchatcontrol")) {
            PluginCommand c = Objects.requireNonNull(getCommand(nom));
            c.setExecutor(commandes);
            c.setTabCompleter(commandes);
        }
        for (Player p : Bukkit.getOnlinePlayers()) {
            retraits.poser(p);
        }
        completions.toutActualiser();
        commandesRatees.connaitreLesJoueursEnLigne();
        getLogger().info(reglages.parties.size() + " parties de ligne, " + reglages.regles.size() + " règles de commandes, "
                + (reglages.tab.actif ? (reglages.tab.groupes.size() + 1) + " groupes de commandes Tab, " : "")
                + motsCles.reglage().entrees().size() + " mots-clés"
                + (motsCles.reglage().commandes().actif() ? ", [/commandes] cliquables." : ".")
                + (reglages.corrections.actif() ? " Commandes ratées corrigées." : "")
                + (papi ? "" : " PlaceholderAPI absent : placeholders non remplis.")
                + (couleurGrade == null ? " LuckPerms absent : %shchatcontrol_couleur% reste vide." : "")
                + (muet.actif() ? " Mutes lus dans LiteBans." : ""));
    }

    @Override
    public void onDisable() {
        // Plus aucun message n'arrive aux fils avant leur arrêt : celui qui arrive entre-temps est envoyé par Paper
        org.bukkit.event.HandlerList.unregisterAll(this);
        if (prives != null) {
            prives.arreter();
        }
        if (retirerPapi != null) {
            retirerPapi.run();
        }
        if (couleurGrade != null) {
            couleurGrade.arreter();
        }
        if (completions != null) {
            completions.arreter();
        }
        if (retraits != null) {
            retraits.arreter();
            retraits.toutRetirer();
        }
        for (ExecutorService e : new ExecutorService[]{filChat, filMp}) {
            if (e != null) {
                e.shutdown();
                try {
                    e.awaitTermination(1, TimeUnit.SECONDS);
                } catch (InterruptedException ignore) {
                    Thread.currentThread().interrupt();
                }
            }
        }
    }

    void recharger(CommandSender s) {
        String fichier = "config.yml, chat.yml, regles.yml ou tab.yml";
        try {
            Reglages r = lireReglages();
            fichier = "messages.yml";
            Textes t = new Textes(charger("messages.yml"));
            fichier = "mots-cles.yml";
            MotsCles.Reglage m = MotsCles.lire(lire("mots-cles.yml"));
            reglages = r;
            textes = t;
            motsCles.appliquer(m);
            citees = lireCitees();
            r.tab.declarer(getServer().getPluginManager());
            auteurs.toutOublier();
        } catch (RuntimeException e) {
            String message = String.valueOf(e.getMessage());
            int ligne = message.indexOf('\n');
            textes.envoyer(s, "admin.reload-erreur", "fichier", fichier, "erreur", ligne < 0 ? message : message.substring(0, ligne));
            return;
        }
        completions.toutActualiser();
        commandesVisibles.toutRenvoyer();
        textes.envoyer(s, "admin.reload");
    }

    Reglages reglages() {
        return reglages;
    }

    Textes textes() {
        return textes;
    }

    boolean papi() {
        return papi;
    }

    Auteurs auteurs() {
        return auteurs;
    }

    Mentions mentions() {
        return mentions;
    }

    Nettoyage nettoyage() {
        return nettoyage;
    }

    CommandesVisibles commandesVisibles() {
        return commandesVisibles;
    }

    Completions completions() {
        return completions;
    }

    Prives prives() {
        return prives;
    }

    Espion espion() {
        return espion;
    }

    Retraits retraits() {
        return retraits;
    }

    Muet muet() {
        return muet;
    }

    MotsCles motsCles() {
        return motsCles;
    }

    Absences absences() {
        return absences;
    }

    Ignores ignores() {
        return ignores;
    }

    Apercu apercu() {
        return apercu;
    }

    /**
     * Le message d'un joueur avec ses codes de couleur lus, s'il en a le droit ; sinon tel quel (les codes restent du
     * texte).
     */
    static net.kyori.adventure.text.Component couleurs(Player auteur, net.kyori.adventure.text.Component message, String texte) {
        if (texte.indexOf('&') < 0 || !auteur.hasPermission(PERM_COULEURS)) {
            return message;
        }
        return Couleurs.lire(texte);
    }

    /** Les commandes citées par le serveur, ou null si « commandes-citees » est coupé. */
    Citees citees() {
        return citees;
    }

    /** Ce que ce joueur voit avec Tab, ou null si on ne le sait pas encore. */
    java.util.Set<String> commandesVues(java.util.UUID id) {
        return commandesRatees == null ? null : commandesRatees.vues(id);
    }

    /** Depuis la 1.21.6 (771), le jeu pose une question avant une commande qu'il ne connaît pas : le clic passe par le serveur. */
    boolean clicsParServeur(Player p) {
        int protocole = viaVersion ? ViaSupport.protocole(p) : 0;
        return protocole <= 0 || protocole >= 771;
    }

    private Citees lireCitees() {
        java.util.List<String> lancer = reglages.citees;
        return lancer == null ? null : new Citees(lancer, new Citees.Survols(
                c -> Couleurs.lire(textes.texte("survol-commande", "commande", c)),
                c -> Couleurs.lire(textes.texte("survol-commande-ecrite", "commande", c))));
    }

    private Reglages lireReglages() {
        return Reglages.lire(charger("config.yml", "categories"), lire("chat.yml"), lire("regles.yml"), lire("tab.yml"));
    }

    /**
     * Le premier chargement à chaud d'un plugin ne déclare pas les permissions de son plugin.yml au serveur : celles
     * qui sont à « true » par défaut seraient refusées aux joueurs. Ne fait rien au démarrage normal du serveur.
     */
    private void declarerPermissions() {
        PluginManager pm = getServer().getPluginManager();
        int n = 0;
        for (org.bukkit.permissions.Permission p : getPluginMeta().getPermissions()) {
            if (pm.getPermission(p.getName()) == null) {
                pm.addPermission(p);
                n++;
            }
        }
        if (n > 0) {
            getLogger().info(n + " permission(s) déclarée(s) au serveur, absentes après un chargement à chaud.");
        }
    }

    /**
     * config.yml et messages.yml : les options nouvelles du jar sont ajoutées au fichier du serveur (sauf dans les
     * sections de contenu), et une clé encore absente prend la valeur du jar.
     */
    private YamlConfiguration charger(String nom, String... contenus) {
        try {
            return FichierConfig.charger(this, nom, contenus);
        } catch (IOException | InvalidConfigurationException e) {
            throw new IllegalArgumentException(nom + " illisible, " + e.getMessage(), e);
        }
    }

    /** chat.yml, regles.yml et tab.yml : le fichier du serveur seul, une partie ou une règle retirée ne revient pas du jar. */
    private YamlConfiguration lire(String nom) {
        YamlConfiguration fichier = new YamlConfiguration();
        try {
            fichier.load(new File(getDataFolder(), nom));
        } catch (Exception e) {
            throw new IllegalArgumentException(nom + " illisible, " + e.getMessage());
        }
        return fichier;
    }
}

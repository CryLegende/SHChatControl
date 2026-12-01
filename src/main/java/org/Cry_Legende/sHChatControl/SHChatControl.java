package org.Cry_Legende.sHChatControl;

import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public final class SHChatControl extends JavaPlugin {

    private static final List<String> FICHIERS = List.of("config.yml", "messages.yml", "chat.yml", "regles.yml", "mots-cles.yml");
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
            textes = new Textes(lireAvecDefauts("messages.yml"));
            motsCles.appliquer(MotsCles.lire(lire("mots-cles.yml")));
        } catch (RuntimeException e) {
            getLogger().severe("Configuration invalide, plugin désactivé. " + e.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        PluginManager pm = getServer().getPluginManager();
        papi = pm.isPluginEnabled("PlaceholderAPI");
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
        filRythme.scheduleWithFixedDelay(() -> {
            try {
                prives.inactives();
            } catch (Throwable t) {
                getLogger().log(java.util.logging.Level.WARNING, "Fermeture des conversations inactives impossible", t);
            }
        }, 30, 30, TimeUnit.SECONDS);

        pm.registerEvents(new Diffusion(this, filChat), this);
        pm.registerEvents(mentions, this);
        pm.registerEvents(prives, this);
        pm.registerEvents(espion, this);
        pm.registerEvents(retraits, this);
        pm.registerEvents(new Arrivees(this), this);
        pm.registerEvents(new Regles(this), this);
        pm.registerEvents(apercu, this);

        Commandes commandes = new Commandes(this);
        for (String nom : List.of("mp", "r", "spy", "shchatcontrol")) {
            PluginCommand c = Objects.requireNonNull(getCommand(nom));
            c.setExecutor(commandes);
            c.setTabCompleter(commandes);
        }
        for (Player p : Bukkit.getOnlinePlayers()) {
            retraits.poser(p);
        }
        getLogger().info(reglages.parties.size() + " parties de ligne, " + reglages.regles.size() + " règles de commandes, "
                + motsCles.reglage().entrees().size() + " mots-clés"
                + (motsCles.reglage().commandes().actif() ? ", [/commandes] cliquables." : ".")
                + (papi ? "" : " PlaceholderAPI absent : placeholders non remplis.")
                + (muet.actif() ? " Mutes lus dans LiteBans." : ""));
    }

    @Override
    public void onDisable() {
        // Plus aucun message n'arrive aux fils avant leur arrêt : celui qui arrive entre-temps est envoyé par Paper
        org.bukkit.event.HandlerList.unregisterAll(this);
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
        String fichier = "config.yml, chat.yml ou regles.yml";
        try {
            Reglages r = lireReglages();
            fichier = "messages.yml";
            Textes t = new Textes(lireAvecDefauts("messages.yml"));
            fichier = "mots-cles.yml";
            MotsCles.Reglage m = MotsCles.lire(lire("mots-cles.yml"));
            reglages = r;
            textes = t;
            motsCles.appliquer(m);
            auteurs.toutOublier();
        } catch (RuntimeException e) {
            String message = String.valueOf(e.getMessage());
            int ligne = message.indexOf('\n');
            textes.envoyer(s, "admin.reload-erreur", "fichier", fichier, "erreur", ligne < 0 ? message : message.substring(0, ligne));
            return;
        }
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

    private Reglages lireReglages() {
        return Reglages.lire(lireAvecDefauts("config.yml"), lire("chat.yml"), lire("regles.yml"));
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

    /** config.yml et messages.yml : une clé absente du fichier du serveur prend la valeur du jar. */
    private YamlConfiguration lireAvecDefauts(String nom) {
        YamlConfiguration fichier = lire(nom);
        InputStream flux = getResource(nom);
        if (flux != null) {
            fichier.setDefaults(YamlConfiguration.loadConfiguration(new InputStreamReader(flux, StandardCharsets.UTF_8)));
        }
        return fichier;
    }

    /** chat.yml et regles.yml : le fichier du serveur seul, une partie ou une règle retirée ne revient pas du jar. */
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

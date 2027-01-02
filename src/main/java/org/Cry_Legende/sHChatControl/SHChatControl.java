package org.Cry_Legende.sHChatControl;

import org.Cry_Legende.socle.Ecriture;
import org.Cry_Legende.socle.FichierConfig;
import org.Cry_Legende.socle.Socle;
import org.Cry_Legende.socle.ViaSupport;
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
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public final class SHChatControl extends JavaPlugin {

    /** Les fichiers du plugin et leurs sections aux clés libres : une partie ou une règle retirée n'y revient jamais depuis le jar. */
    private static final Map<String, String[]> FICHIERS = new LinkedHashMap<>();

    static {
        FICHIERS.put("config.yml", new String[]{"categories"});
        FICHIERS.put("messages.yml", new String[0]);
        FICHIERS.put("chat.yml", new String[]{"fiches", "parties"});
        FICHIERS.put("regles.yml", new String[]{"regles"});
        FICHIERS.put("mots-cles.yml", new String[]{"mots-cles"});
        FICHIERS.put("tab.yml", new String[]{"groupes", "joueurs-recents"});
    }

    /**
     * Les dernières règles valides. Elles restent quand regles.yml est faux au démarrage : celui du jar rouvrirait presque toutes les
     * commandes que le serveur refuse.
     */
    private static final String REGLES_VALIDES = "data/regles-valides.yml";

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
    private Pseudos pseudos;
    private volatile Citees citees;
    private Nettoyage nettoyage;
    private Absences absences;
    private final Ignores ignores = new Ignores();
    private Runnable retirerPapi;

    @Override
    public void onEnable() {
        Socle.demarrer(this);
        motsCles = new MotsCles(this);
        lireAuDemarrage();
        PluginManager pm = getServer().getPluginManager();
        papi = pm.isPluginEnabled("PlaceholderAPI");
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
        pseudos = new Pseudos(this);
        pseudos.demarrer();
        pm.registerEvents(pseudos, this);
        filRythme.scheduleWithFixedDelay(pseudos::garder, 5, 5, TimeUnit.MINUTES);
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
        Apercu.fermerTout();
        // Plus aucun message n'arrive aux fils avant leur arrêt : celui qui arrive entre-temps est envoyé par Paper
        org.bukkit.event.HandlerList.unregisterAll(this);
        if (prives != null) {
            prives.arreter();
        }
        if (pseudos != null) {
            pseudos.arreter();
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

    /** Relit les six fichiers ; si l'un est faux, rien ne change et le message le nomme. */
    void recharger(CommandSender s) {
        try {
            Map<String, YamlConfiguration> lus = new HashMap<>();
            for (String nom : FICHIERS.keySet()) {
                lus.put(nom, lire(nom));
            }
            appliquer(lus);
            garderLesRegles(lus.get("regles.yml"));
        } catch (FichierFaux e) {
            textes.envoyer(s, "admin.reload-erreur", "fichier", e.fichier, "erreur", e.getMessage());
            return;
        }
        reglages.tab.declarer(getServer().getPluginManager());
        auteurs.toutOublier();
        completions.toutActualiser();
        commandesVisibles.toutRenvoyer();
        textes.envoyer(s, "admin.reload");
        Set<String> inconnues = pseudos.inconnues();
        if (!inconnues.isEmpty()) {
            textes.envoyer(s, "admin.reload-inconnues", "commandes", String.join(", ", inconnues));
        }
    }

    /**
     * Au démarrage, un fichier faux laisse la place à celui du jar jusqu'à sa correction : une faute de frappe ne coupe ni le chat, ni
     * les messages privés, ni les règles de commandes. Un regles.yml faux laisse d'abord la place aux dernières règles valides.
     */
    private void lireAuDemarrage() {
        Map<String, YamlConfiguration> lus = new HashMap<>();
        Set<String> duJar = new HashSet<>();
        for (String nom : FICHIERS.keySet()) {
            try {
                lus.put(nom, lire(nom));
            } catch (FichierFaux e) {
                remplacer(lus, duJar, e);
            }
        }
        while (true) {
            try {
                appliquer(lus);
                if (!duJar.contains(REGLES_VALIDES)) {
                    garderLesRegles(lus.get("regles.yml"));
                }
                return;
            } catch (FichierFaux e) {
                remplacer(lus, duJar, e);
            }
        }
    }

    private void remplacer(Map<String, YamlConfiguration> lus, Set<String> duJar, FichierFaux e) {
        String nom = e.fichier;
        if (nom.equals("regles.yml") && duJar.add(REGLES_VALIDES)) {
            try {
                YamlConfiguration valides = new YamlConfiguration();
                valides.load(new File(getDataFolder(), REGLES_VALIDES));
                lus.put(nom, valides);
                getLogger().severe("regles.yml est faux (" + e.getMessage()
                        + ") : les dernières règles valides restent jusqu'à sa correction, puis /shchatcontrol reload.");
                return;
            } catch (IOException | InvalidConfigurationException aucune) {
                // ce serveur n'a pas encore eu de règles valides : celles du jar
            }
        }
        if (!duJar.add(nom)) {
            // le fichier du jar ne va pas avec les catégories du serveur : elles viennent aussi du jar
            nom = "config.yml";
            if (!duJar.add(nom)) {
                throw new IllegalStateException("Fichiers du jar inutilisables", e);
            }
        }
        lus.put(nom, YamlConfiguration.loadConfiguration(new InputStreamReader(getResource(nom), StandardCharsets.UTF_8)));
        getLogger().severe(e.fichier + " est faux (" + e.getMessage() + ") : " + nom
                + " du jar est utilisé jusqu'à sa correction, puis /shchatcontrol reload.");
    }

    private void garderLesRegles(YamlConfiguration regles) {
        try {
            Ecriture.ecrire(getDataFolder().toPath().resolve(REGLES_VALIDES),
                    "# Écrit par le plugin : les dernières règles valides, pour un démarrage où regles.yml serait faux. Tout se règle dans regles.yml.\n"
                            + regles.saveToString());
        } catch (IOException e) {
            getLogger().warning(REGLES_VALIDES + " non écrit (" + e.getMessage() + ") : un regles.yml faux au prochain démarrage rouvrirait des commandes.");
        }
    }

    /** Construit tout d'après ces fichiers, puis remplace les anciens réglages. */
    private void appliquer(Map<String, YamlConfiguration> lus) {
        Reglages r = Reglages.lire(lus.get("config.yml"), lus.get("chat.yml"), lus.get("regles.yml"), lus.get("tab.yml"), getLogger());
        MotsCles.Reglage m = MotsCles.lire(lus.get("mots-cles.yml"), getLogger());
        reglages = r;
        textes = new Textes(lus.get("messages.yml"));
        motsCles.appliquer(m);
        citees = r.citees == null ? null : new Citees(r.citees, new Citees.Survols(
                c -> Couleurs.lire(textes.texte("survol-commande", "commande", c)),
                c -> Couleurs.lire(textes.texte("survol-commande-ecrite", "commande", c))));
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
        int protocole = ViaSupport.protocol(p);
        return protocole <= 0 || protocole >= 771;
    }

    /** Vrai pour un jeu qui sait dessiner une icône dans un texte : Java 1.21.9 et plus. Un joueur Bedrock n'en verrait que du bruit. */
    boolean voitIcones(Player p) {
        int protocole = ViaSupport.protocol(p);
        return p.getUniqueId().getMostSignificantBits() != 0 && (protocole <= 0 || protocole >= 773);
    }

    /** Un fichier du serveur, complété des options nouvelles du jar hors de ses sections aux clés libres. */
    private YamlConfiguration lire(String nom) {
        try {
            return FichierConfig.charger(this, nom, FICHIERS.get(nom));
        } catch (InvalidConfigurationException e) {
            throw new FichierFaux(nom, e.getCause() == null ? e.getMessage() : e.getCause().getMessage());
        } catch (IOException e) {
            throw new FichierFaux(nom, "lecture impossible, " + e.getMessage());
        }
    }
}

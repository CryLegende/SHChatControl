package org.Cry_Legende.sHChatControl;

import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.Style;
import org.Cry_Legende.socle.NomsJeu;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.time.DateTimeException;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;

/** config.yml, chat.yml, regles.yml et tab.yml lus une fois : un reload remplace l'objet entier. */
final class Reglages {

    /** Catégorie des joueurs qui n'ont aucune des permissions de « categories ». */
    static final String JOUEUR = "joueur";

    /** Dans « espaces-de-noms » : n'importe quel espace de noms. */
    static final String TOUS = "*";

    /**
     * Une partie de la ligne de chat.
     *
     * @param auteurs   catégories d'auteur qui la montrent, null = toutes
     * @param bit       indice de la permission de lecteur dans {@link #permissionsLecteurs}, -1 = tous les lecteurs
     * @param sans      vrai : montrée aux lecteurs qui n'ont PAS cette permission
     * @param message   vrai si le texte porte {message}
     */
    record Partie(String nom, String texte, Set<String> auteurs, int bit, boolean sans, List<String> cacherSiContient,
                  String fiche, List<String> survol, ClickEvent.Action action, String clic, boolean message) {

        boolean pourAuteur(String categorie) {
            return auteurs == null || auteurs.contains(categorie);
        }

        boolean pourLecteur(int masque) {
            return bit < 0 || (((masque >> bit) & 1) == 1) != sans;
        }
    }

    /**
     * Une règle de commande : la première qui correspond bloque la commande.
     *
     * @param exceptions commandes que la règle laisse passer, même si « commandes » ou « espaces » les vise
     * @param espaces    espaces de noms refusés en bloc : « bukkit » refuse /bukkit:plugins et toute autre forme
     *                   /bukkit:commande (minuscules, sans les deux-points) ; « * » : tous les espaces de noms
     */
    record Regle(String nom, List<String[]> commandes, List<String[]> exceptions, Set<String> espaces, Set<String> mondes,
                 String sautPermission, List<String> message) {

        /**
         * La règle refuse cette commande : mots en minuscules, sans « / » ni « plugin: », et l'espace de noms tapé
         * (null si la commande est écrite sans).
         */
        boolean vise(String[] mots, String espace) {
            boolean vise = correspond(commandes, mots) || espace != null && (espaces.contains(espace) || espaces.contains(TOUS));
            if (!vise && espace != null && mots.length > 0) {
                // une entrée écrite avec son espace de noms (« minecraft:msg ») ne vise que cette forme
                String[] brut = mots.clone();
                brut[0] = espace + ":" + mots[0];
                vise = correspond(commandes, brut);
            }
            return vise && !correspond(exceptions, mots);
        }

        /** Une entrée « is go » correspond à « /is go … » ; une entrée d'un mot à la commande seule ou suivie d'arguments. */
        private static boolean correspond(List<String[]> entrees, String[] mots) {
            for (String[] entree : entrees) {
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

    /** Section commandes-ratees de config.yml. */
    record Corrections(boolean actif, String console, boolean fautes, Rapprochement rapprochement, boolean lancerSiSur,
                       int propositions, Set<String> toujoursProposer, List<String> prefixes, int longueurMinimum) {
    }

    final Map<String, String> categories;
    final List<Partie> parties;
    final List<String> permissionsLecteurs;
    final Map<String, List<String>> fiches;
    final long cacheMillis;
    final boolean respecterOptionChat;
    final String consoleChat;

    final boolean mentions;
    final Style styleMention;
    final Sound sonMention;
    final int mentionLongueurMin;
    final boolean mentionVueParAuteur;

    final int clearchatLignes;

    final boolean completion;
    final boolean completionTousLesMots;

    final Sound sonMp;
    final long conversationInactiviteMillis;
    final long conversationRetenueMillis;
    final String afkPlaceholder;
    final String afkValeur;
    final String consoleMp;
    final boolean verifierMuet;

    final int memoireMessages;
    final int historiqueParJoueur;
    final boolean icones;
    final int joueursParTick;
    final int lignesVides;
    final String journalRetraits;

    final boolean absence;
    final int absenceMessages;

    final int livresEnMemoire;

    final boolean arrivees;
    final boolean couperArriveeJeu;
    final boolean couperDepartJeu;
    final boolean couperMortJeu;
    final int arriveeDelaiTicks;
    final int arriveesEnsembleTicks;
    final int arriveesEnsembleDes;
    final String arriveePermissionStaff;
    final boolean tuePvpBarre;

    final String separateurMilliers;
    final DateTimeFormatter formatDate;
    final DateTimeFormatter formatHeure;

    final List<Regle> regles;

    final Corrections corrections;

    final Repetitions.Reglage repetitions;

    final Tab tab;
    final java.util.List<Pseudos.Liste> pseudos;

    /** Section commandes-citees : les commandes lancées dès le clic ; null si c'est coupé. */
    final List<String> citees;

    private Reglages(YamlConfiguration config, YamlConfiguration chat, YamlConfiguration regles, YamlConfiguration tab, Logger log) {
        Map<String, String> cat = new LinkedHashMap<>();
        ConfigurationSection c = config.getConfigurationSection("categories");
        if (c != null) {
            for (String nom : c.getKeys(false)) {
                String perm = c.getString(nom, "");
                if (!perm.isEmpty()) {
                    cat.put(nom.toLowerCase(Locale.ROOT), perm);
                }
            }
        }
        categories = Collections.unmodifiableMap(cat);

        cacheMillis = Math.max(0, config.getLong("chat.cache-secondes", 30)) * 1000L;
        respecterOptionChat = config.getBoolean("chat.respecter-option-chat", true);
        consoleChat = config.getString("chat.console", "{joueur}: {message}");

        mentions = config.getBoolean("mentions.actif", true);
        styleMention = Couleurs.style(config.getString("mentions.style", "&e&l"));
        sonMention = son(config, "mentions.son", log);
        mentionLongueurMin = Math.max(1, config.getInt("mentions.longueur-minimum", 3));
        mentionVueParAuteur = config.getBoolean("mentions.auteur-voit-ses-mentions", true);

        clearchatLignes = Math.max(1, Math.min(500, config.getInt("clearchat.lignes-vides", 100)));

        completion = config.getBoolean("completion.actif", true);
        completionTousLesMots = config.getBoolean("completion.tous-les-mots", false);

        sonMp = son(config, "messages-prives.son", log);
        conversationInactiviteMillis = Math.max(0, config.getLong("messages-prives.conversation-inactivite-minutes", 5)) * 60_000L;
        conversationRetenueMillis = Math.max(0, config.getLong("messages-prives.conversation-retenue-secondes", 10)) * 1000L;
        afkPlaceholder = config.getString("messages-prives.afk-placeholder", "");
        afkValeur = config.getString("messages-prives.afk-valeur", "yes");
        consoleMp = config.getString("messages-prives.console", "[pm] {emetteur} -> {destinataire}: {message}");
        verifierMuet = config.getBoolean("messages-prives.verifier-muet", true);

        memoireMessages = Math.max(10, config.getInt("retrait.memoire-messages", 300));
        icones = config.getBoolean("icones-dans-les-textes", true);
        historiqueParJoueur = Math.max(10, Math.min(500, config.getInt("retrait.historique-par-joueur", 100)));
        joueursParTick = Math.max(1, config.getInt("retrait.joueurs-par-tick", 10));
        lignesVides = Math.max(0, config.getInt("retrait.lignes-vides", 100));
        journalRetraits = config.getString("retrait.journal-commande", "shlogs SHChatControl Retraits {ligne}");

        absence = config.getBoolean("absence.actif", true);
        absenceMessages = Math.max(1, config.getInt("absence.messages-affiches", 10));

        livresEnMemoire = Math.max(1, config.getInt("espion.livres-en-memoire", 50));

        arrivees = config.getBoolean("arrivees.actif", true);
        couperArriveeJeu = config.getBoolean("arrivees.couper-message-du-jeu", true);
        couperDepartJeu = config.getBoolean("departs.couper-message-du-jeu", true);
        couperMortJeu = config.getBoolean("morts.couper-message-du-jeu", true);
        arriveeDelaiTicks = Math.max(0, config.getInt("arrivees.delai-ticks", 1));
        arriveesEnsembleTicks = config.getInt("arrivees.ensemble-ticks", 30);
        arriveesEnsembleDes = Math.max(2, config.getInt("arrivees.ensemble-des", 4));
        arriveePermissionStaff = config.getString("arrivees.permission-staff", "shchatcontrol.staff");
        tuePvpBarre = config.getBoolean("morts.tue-par-joueur-barre-action", true);

        separateurMilliers = config.getString("formats.separateur-milliers", " ");
        formatDate = format(config, "formats.date", "dd/MM/yyyy", log);
        formatHeure = format(config, "formats.heure", "dd/MM/yyyy 'à' HH:mm", log);

        Set<String> repetees = new HashSet<>();
        for (String commande : vide(liste(config, "repetitions.commandes"))) {
            String t = commande.strip().toLowerCase(Locale.ROOT);
            repetees.add(t.startsWith("/") ? t.substring(1) : t);
        }
        repetees.remove("");
        repetitions = new Repetitions.Reglage(Math.max(0, config.getLong("repetitions.delai-ms", 500)) * 1_000_000L,
                Set.copyOf(repetees));

        Set<String> toujours = new HashSet<>();
        for (String commande : vide(liste(config, "commandes-ratees.fautes.toujours-proposer"))) {
            String t = commande.strip().toLowerCase(Locale.ROOT);
            if (t.startsWith("/")) {
                t = t.substring(1);
            }
            if (!t.isEmpty()) {
                toujours.add(t);
            }
        }
        List<String> prefixes = new ArrayList<>();
        for (String p : vide(liste(config, "commandes-ratees.chat.prefixes"))) {
            if (!p.isBlank()) {
                prefixes.add(p);
            }
        }
        corrections = new Corrections(
                config.getBoolean("commandes-ratees.actif", true),
                config.getString("commandes-ratees.console", "{joueur} {tapee} -> {lancee}"),
                config.getBoolean("commandes-ratees.fautes.actif", true),
                new Rapprochement(config.getInt("commandes-ratees.fautes.debut-de-commande", 3),
                        config.getInt("commandes-ratees.fautes.une-faute", 4),
                        config.getInt("commandes-ratees.fautes.deux-fautes", 8)),
                config.getBoolean("commandes-ratees.fautes.lancer-si-sur", true),
                Math.max(1, config.getInt("commandes-ratees.fautes.propositions", 3)),
                Set.copyOf(toujours),
                List.copyOf(prefixes),
                Math.max(1, config.getInt("commandes-ratees.chat.longueur-minimum", 3)));

        Map<String, List<String>> f = new LinkedHashMap<>();
        ConfigurationSection fs = chat.getConfigurationSection("fiches");
        if (fs != null) {
            for (String nom : fs.getKeys(false)) {
                f.put(nom, vide(liste(fs, nom)));
            }
        }
        fiches = Collections.unmodifiableMap(f);

        List<String> perms = new ArrayList<>();
        List<Partie> ps = new ArrayList<>();
        ConfigurationSection pss = chat.getConfigurationSection("parties");
        if (pss == null || pss.getKeys(false).isEmpty()) {
            throw new FichierFaux("chat.yml", "section « parties » absente ou vide");
        }
        for (String nom : pss.getKeys(false)) {
            ConfigurationSection p = pss.getConfigurationSection(nom);
            if (p == null) {
                throw new FichierFaux("chat.yml", "la partie « " + nom + " » n'est pas une section");
            }
            String texte = p.getString("texte", "");
            Set<String> auteurs = null;
            List<String> listeAuteurs = liste(p, "auteurs");
            if (listeAuteurs != null) {
                auteurs = new HashSet<>();
                for (String a : listeAuteurs) {
                    String cle = a.toLowerCase(Locale.ROOT);
                    if (!cle.equals(JOUEUR) && !categories.containsKey(cle)) {
                        throw new FichierFaux("chat.yml", "catégorie « " + a + " » inconnue dans la partie « " + nom + " »");
                    }
                    auteurs.add(cle);
                }
            }
            int bit = -1;
            boolean sans = false;
            String lecteurs = p.getString("lecteurs", "").strip();
            if (!lecteurs.isEmpty()) {
                sans = lecteurs.startsWith("!");
                String perm = sans ? lecteurs.substring(1).strip() : lecteurs;
                bit = perms.indexOf(perm);
                if (bit < 0) {
                    perms.add(perm);
                    bit = perms.size() - 1;
                }
                if (bit > 15) {
                    throw new FichierFaux("chat.yml", "plus de 16 permissions de lecteurs différentes");
                }
            }
            String fiche = p.getString("fiche", "");
            if (!fiche.isEmpty() && !fiches.containsKey(fiche)) {
                throw new FichierFaux("chat.yml", "fiche « " + fiche + " » inconnue dans la partie « " + nom + " »");
            }
            ClickEvent.Action action = null;
            String clic = null;
            for (Map.Entry<String, ClickEvent.Action> a : ACTIONS.entrySet()) {
                String v = p.getString(a.getKey(), "");
                if (!v.isEmpty()) {
                    action = a.getValue();
                    clic = v;
                    break;
                }
            }
            ps.add(new Partie(nom, texte, auteurs == null ? null : Set.copyOf(auteurs), bit, sans,
                    vide(liste(p, "cacher-si-contient")), fiche.isEmpty() ? null : fiche,
                    vide(liste(p, "survol")), action, clic, texte.contains("{message}")));
        }
        parties = List.copyOf(ps);
        permissionsLecteurs = List.copyOf(perms);

        List<Regle> rs = new ArrayList<>();
        ConfigurationSection rss = regles.getConfigurationSection("regles");
        if (rss != null) {
            for (String nom : rss.getKeys(false)) {
                ConfigurationSection r = rss.getConfigurationSection(nom);
                if (r == null) {
                    throw new FichierFaux("regles.yml", "la règle « " + nom + " » n'est pas une section");
                }
                List<String[]> commandes = commandes(r, "commandes");
                Set<String> espaces = new HashSet<>();
                for (String e : vide(liste(r, "espaces-de-noms"))) {
                    String t = e.strip().toLowerCase(Locale.ROOT);
                    if (t.endsWith(":")) {
                        t = t.substring(0, t.length() - 1);
                    }
                    if (!t.isEmpty()) {
                        espaces.add(t);
                    }
                }
                if (commandes.isEmpty() && espaces.isEmpty()) {
                    throw new FichierFaux("regles.yml", "la règle « " + nom + " » n'a aucune commande ni espace de noms");
                }
                Set<String> mondes = null;
                List<String> listeMondes = liste(r, "mondes");
                if (listeMondes != null) {
                    mondes = new HashSet<>();
                    for (String m : listeMondes) {
                        mondes.add(m.toLowerCase(Locale.ROOT));
                    }
                }
                rs.add(new Regle(nom, commandes, commandes(r, "sauf-commandes"), Set.copyOf(espaces), mondes == null ? null : Set.copyOf(mondes),
                        r.getString("sauf-permission", ""), vide(liste(r, "message"))));
            }
        }
        this.regles = List.copyOf(rs);
        this.tab = Tab.lire(tab);
        this.pseudos = Pseudos.lire(tab);
        this.citees = config.getBoolean("commandes-citees.actif", true) ? vide(liste(config, "commandes-citees.lancer")) : null;
    }

    private static final Map<String, ClickEvent.Action> ACTIONS = new LinkedHashMap<>();

    static {
        ACTIONS.put("executer", ClickEvent.Action.RUN_COMMAND);
        ACTIONS.put("suggerer", ClickEvent.Action.SUGGEST_COMMAND);
        ACTIONS.put("lien", ClickEvent.Action.OPEN_URL);
        ACTIONS.put("copier", ClickEvent.Action.COPY_TO_CLIPBOARD);
    }

    /** @throws FichierFaux si un des fichiers ne peut pas être appliqué */
    static Reglages lire(YamlConfiguration config, YamlConfiguration chat, YamlConfiguration regles, YamlConfiguration tab, Logger log) {
        return new Reglages(config, chat, regles, tab, log);
    }

    /** Catégorie d'un auteur : la première permission de « categories » qu'il a, sinon « joueur ». */
    String categorie(org.bukkit.entity.Player p) {
        for (Map.Entry<String, String> e : categories.entrySet()) {
            if (p.hasPermission(e.getValue())) {
                return e.getKey();
            }
        }
        return JOUEUR;
    }

    /**
     * Un son de config.yml (nom, volume, hauteur) ; null si le nom est vide, « none » ou inconnu du jeu (dit dans la console). Il porte
     * sa graine : joué hors du fil principal, il ne tire pas de nombre au hasard sur le joueur.
     */
    private static Sound son(YamlConfiguration config, String chemin, Logger log) {
        String nom = config.getString(chemin + ".nom", "").strip();
        org.bukkit.Sound son = nom.equalsIgnoreCase("none") ? null : NomsJeu.son(nom, log, "config.yml, " + chemin + ".nom");
        if (son == null) {
            return null;
        }
        Key cle = RegistryAccess.registryAccess().getRegistry(RegistryKey.SOUND_EVENT).getKeyOrThrow(son);
        return Sound.sound().type(cle).source(Sound.Source.MASTER)
                .volume((float) config.getDouble(chemin + ".volume", 1.0)).pitch((float) config.getDouble(chemin + ".hauteur", 1.0)).seed(0L).build();
    }

    /** Un format de date de config.yml ; celui de la notice s'il est faux (dit dans la console). */
    static DateTimeFormatter format(YamlConfiguration config, String chemin, String defaut, Logger log) {
        String motif = config.getString(chemin, defaut);
        try {
            DateTimeFormatter f = DateTimeFormatter.ofPattern(motif, Locale.FRANCE);
            f.format(ZonedDateTime.now());
            return f;
        } catch (IllegalArgumentException | DateTimeException e) {
            log.warning("config.yml, " + chemin + " : format de date faux « " + motif + " », « " + defaut + " » le remplace.");
            return DateTimeFormatter.ofPattern(defaut, Locale.FRANCE);
        }
    }

    /** Les commandes d'une règle, découpées en mots. */
    private static List<String[]> commandes(ConfigurationSection r, String cle) {
        List<String[]> commandes = new ArrayList<>();
        for (String cmd : vide(liste(r, cle))) {
            String t = cmd.strip().toLowerCase(Locale.ROOT);
            if (t.startsWith("/")) {
                t = t.substring(1);
            }
            if (!t.isEmpty()) {
                commandes.add(t.split("\\s+"));
            }
        }
        return List.copyOf(commandes);
    }

    /** Une liste de la config, écrite en liste ou en une seule valeur ; null si la clé est absente. */
    private static List<String> liste(ConfigurationSection s, String cle) {
        if (s.isList(cle)) {
            return s.getStringList(cle);
        }
        if (s.isString(cle)) {
            return List.of(s.getString(cle));
        }
        return null;
    }

    private static List<String> vide(List<String> l) {
        return l == null ? List.of() : List.copyOf(l);
    }
}

package org.Cry_Legende.sHChatControl;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextReplacementConfig;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.Cry_Legende.socle.NomsJeu;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/**
 * Mots-clés de mots-cles.yml : un mot tapé dans le chat ou dans un message privé ([item], [warps]…) est remplacé, pour
 * tous les lecteurs, par un texte rempli pour l'auteur, avec son survol et son clic. Le mot de l'objet en main montre
 * l'objet au survol et ouvre son aperçu au clic. Le remplacement est fait une fois, avant l'envoi.
 */
final class MotsCles {

    /** Un mot-clé : ses mots, son texte, son survol et son clic ; objet = l'objet tenu en main. */
    record Entree(String nom, List<String> mots, boolean objet, String texte, List<String> survol, ClickEvent.Action action,
                  String clic, String permission) {
    }

    record Reglage(int max, boolean prives, int memoire, Material cadre, Material coins, List<Entree> entrees, Pattern motif,
                   Map<String, Entree> parMot, Commandes commandes) {
    }

    /** [/commande] tapée par un joueur : rendue cliquable (section « commandes »). */
    record Commandes(boolean actif, int max, String texte, List<String> survol, ClickEvent.Action action) {
    }

    /** « [/commande avec ses arguments] » : un « / » collé au crochet, rien d'autre entre crochets. */
    private static final Pattern COMMANDE = Pattern.compile("\\[(/[^\\[\\]\\s][^\\[\\]]{0,99})]");
    private static final String COMMANDE_TEXTE = "&8&l»&r &f{commande} &8&l«";
    private static final List<String> COMMANDE_SURVOL = List.of("&eCliquez pour utiliser la commande");

    private final SHChatControl plugin;
    /** Un objet montré dans le chat, gardé pour son aperçu. */
    record Montre(ItemStack objet, String auteur) {
    }

    private final LinkedHashMap<String, Montre> objets = new LinkedHashMap<>();
    private final AtomicLong compteur = new AtomicLong(System.currentTimeMillis() / 1000L * 1000L);
    private volatile Reglage reglage;

    MotsCles(SHChatControl plugin) {
        this.plugin = plugin;
    }

    /** Lit mots-cles.yml ; une erreur garde l'ancien réglage (l'appelant la montre). */
    static Reglage lire(YamlConfiguration f, Logger log) {
        ConfigurationSection r = f.getConfigurationSection("reglages");
        int max = r == null ? 2 : Math.max(0, r.getInt("max-par-message", 2));
        boolean prives = r == null || r.getBoolean("messages-prives", true);
        int memoire = r == null ? 300 : Math.max(10, r.getInt("objets-en-memoire", 300));
        Material cadre = vitre(r, "apercu-cadre", Material.BLACK_STAINED_GLASS_PANE, log);
        Material coins = vitre(r, "apercu-coins", Material.WHITE_STAINED_GLASS_PANE, log);
        List<Entree> entrees = new ArrayList<>();
        Map<String, Entree> parMot = new HashMap<>();
        ConfigurationSection mc = f.getConfigurationSection("mots-cles");
        if (mc != null) {
            for (String nom : mc.getKeys(false)) {
                ConfigurationSection e = mc.getConfigurationSection(nom);
                if (e == null) {
                    throw new FichierFaux("mots-cles.yml", "« " + nom + " » n'est pas une section");
                }
                List<String> mots = new ArrayList<>();
                for (String m : e.isList("mots") ? e.getStringList("mots") : List.of(e.getString("mots", ""))) {
                    String mot = m.strip().toLowerCase(Locale.ROOT);
                    if (!mot.isEmpty()) {
                        mots.add(mot);
                    }
                }
                if (mots.isEmpty()) {
                    throw new FichierFaux("mots-cles.yml", "« " + nom + " » n'a aucun mot");
                }
                ClickEvent.Action action = null;
                String clic = null;
                for (String cle : List.of("executer", "suggerer", "lien", "copier")) {
                    String v = e.getString(cle, "");
                    if (!v.isEmpty()) {
                        action = switch (cle) {
                            case "executer" -> ClickEvent.Action.RUN_COMMAND;
                            case "lien" -> ClickEvent.Action.OPEN_URL;
                            case "copier" -> ClickEvent.Action.COPY_TO_CLIPBOARD;
                            default -> ClickEvent.Action.SUGGEST_COMMAND;
                        };
                        clic = v;
                        break;
                    }
                }
                List<String> survol = e.isList("survol") ? e.getStringList("survol")
                        : e.isString("survol") ? List.of(e.getString("survol")) : List.of();
                Entree entree = new Entree(nom, List.copyOf(mots), e.getString("type", "").equalsIgnoreCase("objet"),
                        e.getString("texte", ""), List.copyOf(survol), action, clic, e.getString("permission", ""));
                entrees.add(entree);
                for (String mot : mots) {
                    if (parMot.putIfAbsent(mot, entree) != null) {
                        throw new FichierFaux("mots-cles.yml", "le mot « " + mot + " » est donné deux fois");
                    }
                }
            }
        }
        Pattern motif = null;
        if (!parMot.isEmpty()) {
            List<String> tous = new ArrayList<>(parMot.keySet());
            tous.sort((a, b) -> b.length() - a.length());
            StringBuilder s = new StringBuilder();
            for (String mot : tous) {
                if (!s.isEmpty()) {
                    s.append('|');
                }
                s.append(Pattern.quote(mot));
            }
            motif = Pattern.compile(s.toString(), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
        }
        return new Reglage(max, prives, memoire, cadre, coins, List.copyOf(entrees), motif, Map.copyOf(parMot),
                commandes(f.getConfigurationSection("commandes")));
    }

    /** Section « commandes » ; absente : actives, au format d'avant (« » /commande « »). */
    private static Commandes commandes(ConfigurationSection c) {
        if (c == null) {
            return new Commandes(true, 5, COMMANDE_TEXTE, COMMANDE_SURVOL, ClickEvent.Action.SUGGEST_COMMAND);
        }
        List<String> survol = c.isList("survol") ? c.getStringList("survol")
                : c.isString("survol") ? List.of(c.getString("survol")) : c.contains("survol") ? List.of() : COMMANDE_SURVOL;
        String clic = c.getString("clic", "suggerer").strip().toLowerCase(Locale.ROOT);
        ClickEvent.Action action = switch (clic) {
            case "suggerer" -> ClickEvent.Action.SUGGEST_COMMAND;
            case "executer" -> ClickEvent.Action.RUN_COMMAND;
            case "copier" -> ClickEvent.Action.COPY_TO_CLIPBOARD;
            default -> throw new FichierFaux("mots-cles.yml", "commandes.clic « " + clic + " » inconnu (suggerer, executer ou copier)");
        };
        return new Commandes(c.getBoolean("actif", true), Math.max(0, c.getInt("max-par-message", 5)),
                c.getString("texte", COMMANDE_TEXTE), List.copyOf(survol), action);
    }

    void appliquer(Reglage r) {
        this.reglage = r;
    }

    boolean prives() {
        Reglage r = reglage;
        return r != null && r.prives;
    }

    /**
     * Le message avec ses mots-clés remplacés pour cet auteur (au plus « max-par-message »), puis ses [/commandes]
     * rendues cliquables. Le message est d'abord recollé : un filtre passé avant (SHGuard, minuscules ou mots masqués)
     * le coupe en morceaux, et un mot-clé à cheval sur deux morceaux ne serait pas trouvé.
     */
    Component remplacer(Player auteur, Component message) {
        Reglage r = reglage;
        if (r == null) {
            return message;
        }
        boolean mots = r.motif != null && r.max > 0;
        Commandes c = r.commandes;
        boolean commandes = c.actif && c.max > 0;
        if (!mots && !commandes) {
            return message;
        }
        String brut = PlainTextComponentSerializer.plainText().serialize(message);
        mots = mots && r.motif.matcher(brut).find();
        commandes = commandes && brut.indexOf("[/") >= 0 && COMMANDE.matcher(brut).find();
        if (!mots && !commandes) {
            return message;
        }
        message = message.compact();
        if (mots) {
            Map<Entree, Component> faits = new HashMap<>();
            message = message.replaceText(TextReplacementConfig.builder().match(r.motif).times(r.max).replacement((trouve, bloc) -> {
                Entree e = r.parMot.get(trouve.group().toLowerCase(Locale.ROOT));
                if (e == null || (!e.permission.isEmpty() && !auteur.hasPermission(e.permission))) {
                    return bloc;
                }
                Component fait = faits.computeIfAbsent(e, x -> construire(auteur, x, r));
                return fait == null ? bloc : fait;
            }).build());
        }
        if (commandes) {
            message = message.replaceText(TextReplacementConfig.builder().match(COMMANDE).times(c.max)
                    .replacement((trouve, bloc) -> commande(trouve.group(1).strip(), c)).build());
        }
        return message;
    }

    /** Une [/commande] : son texte, son survol, son clic. La commande tapée n'est jamais lue comme des codes. */
    private static Component commande(String commande, Commandes c) {
        Map<String, Component> valeur = Map.of("commande", Component.text(commande));
        Component texte = Couleurs.lire(c.texte, valeur);
        if (!c.survol.isEmpty()) {
            texte = texte.hoverEvent(HoverEvent.showText(Couleurs.lire(String.join("\n", c.survol), valeur)));
        }
        return texte.clickEvent(Auteurs.clic(c.action, commande));
    }

    /** Le texte d'un mot-clé pour l'auteur, ou null quand il ne peut pas être fait (main vide, valeur manquante). */
    private Component construire(Player auteur, Entree e, Reglage r) {
        if (e.objet) {
            ItemStack objet = auteur.getInventory().getItemInMainHand().clone();
            if (objet.isEmpty()) {
                return null;
            }
            String id = garder(new Montre(objet, auteur.getName()), r.memoire);
            String texte = Gabarit.remplir(plugin, auteur, e.texte.replace("{quantite}", String.valueOf(objet.getAmount())));
            if (texte == null) {
                return null;
            }
            Component c = Couleurs.lire(texte, Map.of("objet", objet.effectiveName()));
            c = c.hoverEvent(ObjetSurvole.survol(objet));
            String clic = e.clic == null ? "/shchatcontrol objet {id}" : e.clic;
            return c.clickEvent(Auteurs.clic(e.action == null ? ClickEvent.Action.RUN_COMMAND : e.action, clic.replace("{id}", id)));
        }
        String texte = Gabarit.remplir(plugin, auteur, e.texte);
        if (texte == null || texte.isEmpty()) {
            return null;
        }
        Component c = Couleurs.lire(texte);
        List<String> lignes = new ArrayList<>();
        for (String l : e.survol) {
            String t = Gabarit.remplir(plugin, auteur, l);
            if (t != null) {
                lignes.add(t);
            }
        }
        if (!lignes.isEmpty()) {
            c = c.hoverEvent(HoverEvent.showText(Couleurs.lire(String.join("\n", lignes))));
        }
        if (e.clic != null) {
            String clic = Gabarit.remplir(plugin, auteur, e.clic);
            if (clic != null) {
                c = c.clickEvent(Auteurs.clic(e.action, clic));
            }
        }
        return c;
    }

    private String garder(Montre montre, int memoire) {
        String id = Long.toString(compteur.incrementAndGet(), 36);
        synchronized (objets) {
            objets.put(id, montre);
            while (objets.size() > memoire) {
                objets.pollFirstEntry();
            }
        }
        return id;
    }

    /** L'objet montré sous cet identifiant (copie), ou null s'il n'est plus en mémoire. */
    Montre objet(String id) {
        synchronized (objets) {
            Montre m = objets.get(id);
            return m == null ? null : new Montre(m.objet().clone(), m.auteur());
        }
    }

    Reglage reglage() {
        return reglage;
    }

    /** Une vitre du cadre de l'aperçu ; celle d'origine si le nom est inconnu du jeu (dit dans la console). */
    private static Material vitre(ConfigurationSection reglages, String cle, Material defaut, Logger log) {
        Material m = reglages == null ? null : NomsJeu.materiau(reglages.getString(cle), log, "mots-cles.yml, reglages." + cle);
        return m == null || !m.isItem() || m.isAir() ? defaut : m;
    }
}

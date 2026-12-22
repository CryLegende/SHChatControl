package org.Cry_Legende.sHChatControl;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.permissions.Permission;
import org.bukkit.permissions.PermissionDefault;
import org.bukkit.plugin.PluginManager;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * tab.yml lu une fois : les commandes que le joueur voit avec Tab, par groupe. Un joueur prend le groupe de plus haute
 * priorité dont il a la permission, sinon le groupe par défaut ; un groupe reprend aussi les commandes de celui dont il
 * hérite. Les listes sont résolues au chargement : chercher le groupe d'un joueur ne coûte que quelques permissions.
 */
final class Tab {

    /** Une commande n'est jamais gardée dans les groupes sans cette permission : voir {@link #PERMISSION_TOUT_VOIR}. */
    static final String PERMISSION_TOUT_VOIR = "shchatcontrol.bypass.tab";

    /**
     * @param permission nœud qui donne le groupe
     * @param commandes  racines des commandes (minuscules, sans « / »), celles du groupe et de ceux dont il hérite
     */
    record Groupe(String nom, int priorite, String permission, Set<String> commandes) {
    }

    final boolean actif;
    final String toutVoir;
    final Groupe parDefaut;
    /** Les autres groupes, du plus prioritaire au moins prioritaire. */
    final List<Groupe> groupes;

    private Tab(boolean actif, String toutVoir, Groupe parDefaut, List<Groupe> groupes) {
        this.actif = actif;
        this.toutVoir = toutVoir;
        this.parDefaut = parDefaut;
        this.groupes = groupes;
    }

    static Tab inactif() {
        return new Tab(false, PERMISSION_TOUT_VOIR, null, List.of());
    }

    static Tab lire(YamlConfiguration y) {
        boolean actif = y.getBoolean("actif", false);
        String toutVoir = y.getString("sauf-permission", PERMISSION_TOUT_VOIR).strip();
        String nomDefaut = y.getString("groupe-par-defaut", "default").strip();
        ConfigurationSection gs = y.getConfigurationSection("groupes");
        if (!actif && gs == null) {
            return inactif();
        }
        if (gs == null) {
            throw new IllegalArgumentException("tab.yml : section « groupes » absente");
        }
        Map<String, ConfigurationSection> bruts = new LinkedHashMap<>();
        for (String nom : gs.getKeys(false)) {
            ConfigurationSection g = gs.getConfigurationSection(nom);
            if (g == null) {
                throw new IllegalArgumentException("tab.yml : le groupe « " + nom + " » n'est pas une section");
            }
            bruts.put(nom, g);
        }
        if (actif && !bruts.containsKey(nomDefaut)) {
            throw new IllegalArgumentException("tab.yml : le groupe par défaut « " + nomDefaut + " » n'existe pas");
        }
        List<Groupe> autres = new ArrayList<>();
        Groupe defaut = null;
        for (Map.Entry<String, ConfigurationSection> e : bruts.entrySet()) {
            String nom = e.getKey();
            Set<String> commandes = new HashSet<>();
            Set<String> vus = new HashSet<>();
            ConfigurationSection g = e.getValue();
            while (g != null) {
                commandes.addAll(racines(g.getStringList("commandes")));
                String parent = g.getString("herite", "").strip();
                if (parent.isEmpty()) {
                    break;
                }
                if (!vus.add(parent) || vus.size() > 30) {
                    throw new IllegalArgumentException("tab.yml : le groupe « " + nom + " » hérite de lui-même (« " + parent + " »)");
                }
                g = bruts.get(parent);
                if (g == null) {
                    throw new IllegalArgumentException("tab.yml : le groupe « " + nom + " » hérite de « " + parent + " » qui n'existe pas");
                }
            }
            String permission = e.getValue().getString("permission", "shchatcontrol.tab." + nom).strip();
            Groupe groupe = new Groupe(nom, e.getValue().getInt("priorite", 0), permission, Set.copyOf(commandes));
            if (nom.equals(nomDefaut)) {
                defaut = groupe;
            } else {
                autres.add(groupe);
            }
        }
        autres.sort(Comparator.comparingInt(Groupe::priorite).reversed());
        return new Tab(actif, toutVoir, defaut, List.copyOf(autres));
    }

    /** « /sell hand » devient « sell » : le jeu ne propose que le premier mot d'une commande. */
    static Set<String> racines(List<String> entrees) {
        Set<String> out = new HashSet<>();
        for (String entree : entrees) {
            String t = entree.strip().toLowerCase(Locale.ROOT);
            if (t.startsWith("/")) {
                t = t.substring(1);
            }
            int espace = t.indexOf(' ');
            if (espace >= 0) {
                t = t.substring(0, espace);
            }
            if (!t.isEmpty()) {
                out.add(t);
            }
        }
        return out;
    }

    /** Le groupe de ce joueur ; null quand il voit tout (permission « sauf-permission ») ou que le filtre est coupé. */
    Groupe groupeDe(Player p) {
        if (!actif || p.hasPermission(toutVoir)) {
            return null;
        }
        for (Groupe g : groupes) {
            if (p.hasPermission(g.permission())) {
                return g;
            }
        }
        return parDefaut;
    }

    /** Déclare les permissions des groupes pour qu'on les trouve dans LuckPerms ; sans effet sur ceux qui les ont déjà. */
    void declarer(PluginManager pm) {
        List<Groupe> tous = new ArrayList<>(groupes);
        if (parDefaut != null) {
            tous.add(parDefaut);
        }
        for (Groupe g : tous) {
            if (pm.getPermission(g.permission()) == null) {
                pm.addPermission(new Permission(g.permission(), "Commandes proposées avec Tab : groupe " + g.nom() + ".", PermissionDefault.FALSE));
            }
        }
    }
}

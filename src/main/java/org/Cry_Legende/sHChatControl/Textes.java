package org.Cry_Legende.sHChatControl;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Textes de messages.yml. Le fichier du jar sert de valeurs par défaut : une clé absente du fichier du serveur garde le
 * texte du jar, une valeur vide posée exprès reste muette. Un message est un texte, ou une section avec « texte » et
 * au choix « survol » (lignes), « suggerer » (commande proposée au clic) ou « executer » (commande lancée au clic).
 * Dans un texte, [/commande] devient la commande cliquable.
 */
final class Textes {

    private static final Pattern COMMANDE = Pattern.compile("\\[(/[^\\[\\]&§]+)]");

    private final YamlConfiguration fichier;

    Textes(YamlConfiguration fichier) {
        this.fichier = fichier;
    }

    /** Le texte de « cle » (ou son champ « texte ») avec ses remplacements {nom}, vide si absent. */
    String texte(String cle, String... remplacements) {
        String texte = fichier.isConfigurationSection(cle) ? fichier.getString(cle + ".texte") : fichier.getString(cle);
        return texte == null ? "" : remplacer(texte, remplacements);
    }

    /** Envoie « cle » ; un message vide n'est pas envoyé. */
    void envoyer(CommandSender a, String cle, String... remplacements) {
        Component c = composant(cle, paires(remplacements), Map.of());
        if (c != null) {
            a.sendMessage(c);
        }
    }

    /**
     * Le message « cle » : remplacements {nom} dans le texte, le survol et la commande du clic ; chaque insert {nom}
     * (texte d'un joueur, objet) est placé tel quel avec le style en cours. null si le texte est vide.
     */
    Component composant(String cle, Map<String, String> remplacements, Map<String, Component> inserts) {
        String texte;
        List<String> survol = List.of();
        String suggerer = null;
        String executer = null;
        ConfigurationSection s = fichier.getConfigurationSection(cle);
        if (s != null) {
            texte = s.getString("texte");
            survol = s.getStringList("survol");
            suggerer = s.getString("suggerer");
            executer = s.getString("executer");
        } else {
            texte = fichier.getString(cle);
        }
        if (texte == null || texte.isEmpty()) {
            return null;
        }
        Component c = lire(texte, remplacements, inserts);
        if (!survol.isEmpty()) {
            c = c.hoverEvent(HoverEvent.showText(Couleurs.lire(remplacer(String.join("\n", survol), remplacements), inserts)));
        }
        if (executer != null && !executer.isEmpty()) {
            c = c.clickEvent(ClickEvent.runCommand(remplacer(executer, remplacements)));
        } else if (suggerer != null && !suggerer.isEmpty()) {
            c = c.clickEvent(ClickEvent.suggestCommand(remplacer(suggerer, remplacements)));
        }
        return c;
    }

    /** Une ligne de config : codes de couleur lus, [/commandes] cliquables. */
    Component lire(String texte) {
        return lire(texte, Map.of(), Map.of());
    }

    /**
     * Chaque [/commande] du modèle devient la commande cliquable, sans les crochets. Elle est repérée avant de placer les inserts : un
     * [/commande] écrit par un joueur dans son message reste du texte.
     */
    private Component lire(String texte, Map<String, String> remplacements, Map<String, Component> inserts) {
        Matcher m = COMMANDE.matcher(texte);
        if (!m.find()) {
            return Couleurs.lire(remplacer(texte, remplacements), inserts);
        }
        Map<String, Component> tous = new HashMap<>(inserts);
        String modele = m.replaceAll(trouvee -> {
            String repere = "[/]" + tous.size();
            tous.put(repere, cliquable(remplacer(trouvee.group(1), remplacements)));
            return Matcher.quoteReplacement("{" + repere + "}");
        });
        return Couleurs.lire(remplacer(modele, remplacements), tous);
    }

    private Component cliquable(String commande) {
        return Component.text(commande).clickEvent(ClickEvent.runCommand(commande))
                .hoverEvent(HoverEvent.showText(Couleurs.lire(texte("survol-commande", "commande", commande))));
    }

    static Map<String, String> paires(String... remplacements) {
        if (remplacements.length == 0) {
            return Map.of();
        }
        Map<String, String> m = new HashMap<>();
        for (int i = 0; i + 1 < remplacements.length; i += 2) {
            m.put(remplacements[i], remplacements[i + 1]);
        }
        return m;
    }

    static String remplacer(String texte, Map<String, String> remplacements) {
        if (texte == null || remplacements.isEmpty() || texte.indexOf('{') < 0) {
            return texte;
        }
        for (Map.Entry<String, String> e : remplacements.entrySet()) {
            texte = texte.replace("{" + e.getKey() + "}", e.getValue());
        }
        return texte;
    }

    static String remplacer(String texte, String... remplacements) {
        return remplacer(texte, paires(remplacements));
    }
}

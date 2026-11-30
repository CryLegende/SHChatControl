package org.Cry_Legende.sHChatControl;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Ce qui, dans la ligne de chat, ne dépend que de l'auteur : ses parties remplies (placeholders lus une fois) et sa
 * fiche de survol, gardées « chat.cache-secondes ». Le texte du message est ajouté à chaque envoi.
 */
final class Auteurs {

    /**
     * Rendu des parties pour un auteur, par indice de partie. Une partie absente (autre catégorie, valeur manquante,
     * mot caché) a un composant et un texte null.
     *
     * @param composants partie toute faite (sans {message}), survol et clic posés, sauf un clic qui porte {id}
     * @param textes     texte rempli d'une partie qui porte {message}, lu à chaque envoi
     * @param survols    survol de chaque partie
     * @param clics      commande de clic remplie, gardée quand elle porte {id}
     */
    record Rendu(String categorie, Component[] composants, String[] textes, Component[] survols, String[] clics, long expire,
                 Reglages reglages) {
    }

    private final SHChatControl plugin;
    private final Map<UUID, Rendu> cache = new ConcurrentHashMap<>();

    Auteurs(SHChatControl plugin) {
        this.plugin = plugin;
    }

    /** Le rendu de l'auteur pour ces réglages (ceux du message en cours, même si un reload arrive entre-temps). */
    Rendu rendu(Player auteur, Reglages r) {
        long maintenant = System.currentTimeMillis();
        Rendu rendu = cache.get(auteur.getUniqueId());
        if (rendu != null && rendu.reglages == r && rendu.expire > maintenant) {
            return rendu;
        }
        rendu = construire(auteur, r, maintenant + r.cacheMillis);
        cache.put(auteur.getUniqueId(), rendu);
        return rendu;
    }

    void oublier(UUID joueur) {
        cache.remove(joueur);
    }

    void toutOublier() {
        cache.clear();
    }

    private Rendu construire(Player auteur, Reglages r, long expire) {
        String categorie = r.categorie(auteur);
        int n = r.parties.size();
        Component[] composants = new Component[n];
        String[] textes = new String[n];
        Component[] survols = new Component[n];
        String[] clics = new String[n];
        Map<String, List<String>> fiches = new java.util.HashMap<>();
        for (int i = 0; i < n; i++) {
            Reglages.Partie p = r.parties.get(i);
            if (!p.pourAuteur(categorie)) {
                continue;
            }
            String texte = Gabarit.remplir(plugin, auteur, p.texte());
            if (texte == null || cache(texte, p.cacherSiContient())) {
                continue;
            }
            List<String> lignes = new ArrayList<>();
            if (p.fiche() != null) {
                lignes.addAll(fiches.computeIfAbsent(p.fiche(), f -> remplir(auteur, r.fiches.get(f))));
            }
            lignes.addAll(remplir(auteur, p.survol()));
            Component survol = lignes.isEmpty() ? null : Couleurs.lire(String.join("\n", lignes));
            survols[i] = survol;
            String clic = p.clic() == null ? null : Gabarit.remplir(plugin, auteur, p.clic());
            if (p.message()) {
                textes[i] = texte;
                clics[i] = clic;
                continue;
            }
            Component c = Couleurs.lire(texte);
            if (survol != null) {
                c = c.hoverEvent(HoverEvent.showText(survol));
            }
            if (clic != null && !clic.contains("{id}")) {
                c = c.clickEvent(clic(p.action(), clic));
            } else {
                clics[i] = clic;
            }
            composants[i] = c;
        }
        return new Rendu(categorie, composants, textes, survols, clics, expire, r);
    }

    /** Lignes remplies pour l'auteur ; une ligne dont une valeur manque est retirée. */
    private List<String> remplir(Player auteur, List<String> lignes) {
        List<String> out = new ArrayList<>(lignes.size());
        for (String l : lignes) {
            String t = Gabarit.remplir(plugin, auteur, l);
            if (t != null) {
                out.add(t);
            }
        }
        return out;
    }

    private static boolean cache(String texte, List<String> mots) {
        for (String m : mots) {
            if (!m.isEmpty() && texte.contains(m)) {
                return true;
            }
        }
        return false;
    }

    static ClickEvent clic(ClickEvent.Action action, String valeur) {
        if (action == ClickEvent.Action.RUN_COMMAND) {
            return ClickEvent.runCommand(valeur);
        }
        if (action == ClickEvent.Action.OPEN_URL) {
            return ClickEvent.openUrl(valeur);
        }
        if (action == ClickEvent.Action.COPY_TO_CLIPBOARD) {
            return ClickEvent.copyToClipboard(valeur);
        }
        return ClickEvent.suggestCommand(valeur);
    }
}

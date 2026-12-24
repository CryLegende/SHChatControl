package org.Cry_Legende.sHChatControl;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Les commandes citées dans les messages du serveur, quel que soit le plugin qui les écrit (« +50 SHCoins (/money) »,
 * « ouvrez /settings »), deviennent cliquables au moment où la ligne part vers le joueur.
 * <p>
 * Une commande sans risque (liste « lancer » de config.yml) part dès le clic ; une autre, si le joueur la voit avec Tab,
 * s'écrit dans sa barre de chat. Depuis la 1.21.6, le jeu demande « voulez-vous vraiment l'exécuter ? » pour une commande
 * absente de sa liste Tab : pour ces clients le clic d'une commande sans risque passe par le serveur (Clics), y compris celui
 * que d'autres plugins ont déjà posé.
 */
final class Citees {

    static final String ESPACE = "shchatcontrol";
    static final String CLE = "commande/";
    /** « /nom mots » : rien d'une adresse (https://…), d'une fraction, de « et/ou » ni d'une balise. */
    private static final Pattern COMMANDE = Pattern.compile("(?<![\\p{L}\\p{N}_/:.<>%*§-])/(\\p{L}[\\p{L}\\p{N}_-]*)((?: [\\p{L}\\p{N}_-]+)*)(?![\\p{L}\\p{N}_/-])");
    private static final Pattern CLE_VALIDE = Pattern.compile("[a-z0-9._-]+(?: [a-z0-9._-]+)*");

    /** Survols des deux sortes de clics, d'après la commande avec son « / ». */
    record Survols(Function<String, Component> lancer, Function<String, Component> ecrire) {
    }

    private final Set<String> lancer = new HashSet<>();
    /** « warp * » : la commande suivie d'un seul mot quelconque. */
    private final Set<String> familles = new HashSet<>();
    private final Survols survols;

    Citees(List<String> lancer, Survols survols) {
        this.survols = survols;
        for (String entree : lancer) {
            String t = entree.strip().toLowerCase(Locale.ROOT);
            t = t.startsWith("/") ? t.substring(1) : t;
            if (t.endsWith(" *")) {
                this.familles.add(t.substring(0, t.length() - 2).strip());
            } else if (!t.isEmpty()) {
                this.lancer.add(t);
            }
        }
    }

    /** Cette commande entière (sans « / ») est sans risque : elle peut partir dès le clic. */
    boolean sure(String commande) {
        String c = commande.toLowerCase(Locale.ROOT);
        int espace = c.lastIndexOf(' ');
        return lancer.contains(c) || espace > 0 && familles.contains(c.substring(0, espace));
    }

    /**
     * La ligne avec ses commandes cliquables, ou la même ligne s'il n'y a rien à rendre cliquable.
     *
     * @param parServeur le client pose une question avant une commande qu'il ne connaît pas (1.21.6 et plus)
     * @param vues       les commandes que ce joueur voit avec Tab
     */
    Component rendre(Component ligne, boolean parServeur, Set<String> vues) {
        return ecriteParUnJoueur(ligne) ? ligne : marcher(ligne, false, parServeur, vues);
    }

    /** Une ligne du chat ou un message privé porte le caractère invisible de ce plugin : son texte n'est pas du serveur. */
    private static boolean ecriteParUnJoueur(Component c) {
        if (c instanceof TextComponent t && t.content().indexOf(Ligne.INVISIBLE) >= 0) {
            return true;
        }
        for (Component enfant : c.children()) {
            if (ecriteParUnJoueur(enfant)) {
                return true;
            }
        }
        return false;
    }

    private Component marcher(Component c, boolean survole, boolean parServeur, Set<String> vues) {
        ClickEvent<?> clic = c.clickEvent();
        if (clic != null) {
            if (parServeur && clic.action() == ClickEvent.Action.RUN_COMMAND && clic.payload() instanceof ClickEvent.Payload.Text t) {
                String commande = t.value().startsWith("/") ? t.value().substring(1) : t.value();
                Key cle = sure(commande) ? cle(commande) : null;
                return cle == null ? c : c.clickEvent(ClickEvent.custom(cle));
            }
            return c;
        }
        boolean avecSurvol = survole || c.hoverEvent() != null;
        List<Component> enfants = c.children();
        List<Component> neufs = null;
        for (int i = 0; i < enfants.size(); i++) {
            Component avant = enfants.get(i);
            Component apres = marcher(avant, avecSurvol, parServeur, vues);
            if (apres != avant) {
                if (neufs == null) {
                    neufs = new ArrayList<>(enfants);
                }
                neufs.set(i, apres);
            }
        }
        List<Component> morceaux = c instanceof TextComponent t && t.content().indexOf('/') >= 0
                ? couper(t.content(), avecSurvol, parServeur, vues) : null;
        if (morceaux == null) {
            return neufs == null ? c : c.children(neufs);
        }
        morceaux.addAll(neufs == null ? enfants : neufs);
        return ((TextComponent) c).content("").children(morceaux);
    }

    /** Le texte en morceaux, chaque commande dans le sien ; null s'il n'en cite aucune. */
    private List<Component> couper(String texte, boolean survole, boolean parServeur, Set<String> vues) {
        List<Component> out = null;
        int fait = 0;
        Matcher m = COMMANDE.matcher(texte);
        while (m.find()) {
            String tout = texte.substring(m.start() + 1, m.end());
            boolean aCompleter = texte.startsWith(" <", m.end());
            String sure = aCompleter ? null : plusLongueSure(tout);
            String commande = sure;
            ClickEvent<?> clic;
            if (sure != null) {
                Key cle = parServeur ? cle(sure) : null;
                clic = cle == null ? ClickEvent.runCommand("/" + sure) : ClickEvent.custom(cle);
            } else if (vues != null && vues.contains(m.group(1).toLowerCase(Locale.ROOT))) {
                // écrite seule dans sa couleur : avec ses mots ; au milieu d'une phrase, on ne sait pas où elle finit
                commande = aCompleter || texte.strip().length() == tout.length() + 1 ? tout : m.group(1);
                clic = ClickEvent.suggestCommand("/" + commande + (aCompleter ? " " : ""));
            } else {
                continue;
            }
            if (out == null) {
                out = new ArrayList<>();
            }
            int fin = m.start() + 1 + commande.length();
            if (m.start() > fait) {
                out.add(Component.text(texte.substring(fait, m.start())));
            }
            Component c = Component.text(texte.substring(m.start(), fin)).clickEvent(clic);
            if (!survole) {
                Component survol = (sure != null ? survols.lancer() : survols.ecrire()).apply("/" + commande);
                c = c.hoverEvent(HoverEvent.showText(survol));
            }
            out.add(c);
            fait = fin;
        }
        if (out != null && fait < texte.length()) {
            out.add(Component.text(texte.substring(fait)));
        }
        return out;
    }

    /** « is leave pour quitter » : « is leave » ; null si aucune commande sans risque ne commence ainsi. */
    private String plusLongueSure(String tout) {
        for (int fin = tout.length(); fin > 0; fin = tout.lastIndexOf(' ', fin - 1)) {
            String essai = tout.substring(0, fin);
            // « warp * » ne vaut que pour tout le texte : dans « /warp pour voir », « pour » n'est pas un lieu
            if (lancer.contains(essai.toLowerCase(Locale.ROOT)) || fin == tout.length() && sure(essai)) {
                return essai;
            }
        }
        return null;
    }

    /** La clé du clic qui revient au serveur, ou null si la commande ne s'écrit pas dans une clé. */
    static Key cle(String commande) {
        String c = commande.toLowerCase(Locale.ROOT);
        return CLE_VALIDE.matcher(c).matches() ? Key.key(ESPACE, CLE + c.replace(' ', '/')) : null;
    }

    /** La commande que porte cette clé, ou null si ce n'est pas une des nôtres. */
    static String commande(Key cle) {
        return cle.namespace().equals(ESPACE) && cle.value().startsWith(CLE) ? cle.value().substring(CLE.length()).replace('/', ' ') : null;
    }
}

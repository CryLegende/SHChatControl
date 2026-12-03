package org.Cry_Legende.sHChatControl;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Retrouve la commande qu'un joueur voulait taper.
 * <p>
 * Le mot tapé et les commandes sont ramenés à une forme simple : minuscules, sans accents, sans ce qui n'est ni lettre
 * ni chiffre autour (« Spawn, » donne « spawn »). Une commande répond si le mot tapé est son début (« sho » pour shop,
 * au moins {@code debutDe} lettres), ou si elle est à une ou deux fautes près : une lettre en trop, en moins ou
 * changée, ou deux lettres inversées (distance de Damerau-Levenshtein). Une faute est permise à partir de
 * {@code uneFaute} lettres tapées, deux à partir de {@code deuxFautes} ; une faute sur la première lettre compte double.
 * <p>
 * Classement : le moins de fautes, la commande entière avant un simple début, le moins de lettres manquantes, la plus
 * courte. La réponse est sûre quand une seule commande arrive en tête, quand une seule de celles en tête a les mêmes
 * lettres que le mot tapé (des lettres inversées : « sapwn » est spawn, pas sapin), ou, pour un début, quand toutes
 * celles en tête commencent par la plus courte (« sho » : shop, shopj et shopjoueur commencent tous par shop).
 */
final class Rapprochement {

    private static final int ENTIER = 0;
    private static final int DEBUT = 1;

    private final int debutDe;
    private final int uneFaute;
    private final int deuxFautes;

    Rapprochement(int debutDe, int uneFaute, int deuxFautes) {
        this.debutDe = Math.max(1, debutDe);
        this.uneFaute = Math.max(1, uneFaute);
        this.deuxFautes = Math.max(this.uneFaute, deuxFautes);
    }

    /** proches : du meilleur au moins bon ; sur : le premier est la seule réponse possible. */
    record Resultat(List<String> proches, boolean sur) {
        static final Resultat AUCUN = new Resultat(List.of(), false);
    }

    private record Proche(String commande, String simple, int fautes, int genre, int manquantes) {
    }

    private static final Comparator<Proche> ORDRE = Comparator.comparingInt(Proche::fautes)
            .thenComparingInt(Proche::genre)
            .thenComparingInt(Proche::manquantes)
            .thenComparingInt(p -> p.simple().length())
            .thenComparing(Proche::simple);

    /**
     * Les commandes proches du mot tapé (au plus {@code maximum} quand la réponse n'est pas sûre). Si le mot tapé est
     * déjà une des commandes sous sa forme simple, ce n'est pas une faute de frappe : rien n'est proposé.
     */
    Resultat chercher(String tape, Collection<String> commandes, int maximum) {
        String q = plier(tape);
        if (q.isEmpty() || q.indexOf(' ') >= 0) {
            return Resultat.AUCUN;
        }
        List<Proche> proches = new ArrayList<>();
        for (String commande : commandes) {
            String c = plier(commande);
            if (c.equals(q)) {
                return Resultat.AUCUN;
            }
            if (c.isEmpty() || c.indexOf(' ') >= 0) {
                continue;
            }
            Proche p = comparer(q, commande, c);
            if (p != null) {
                proches.add(p);
            }
        }
        if (proches.isEmpty()) {
            return Resultat.AUCUN;
        }
        proches.sort(ORDRE);
        Proche premier = proches.getFirst();
        List<Proche> tete = new ArrayList<>();
        for (Proche p : proches) {
            if (p.fautes() == premier.fautes() && p.genre() == premier.genre()) {
                tete.add(p);
            }
        }
        boolean sur;
        if (premier.genre() == ENTIER) {
            if (tete.size() > 1) {
                // à égalité, des lettres inversées passent avant une lettre changée, en trop ou en moins :
                // « sapwn » est spawn, pas sapin
                String lettres = lettres(q);
                Proche seul = null;
                int memes = 0;
                for (Proche p : tete) {
                    if (lettres(p.simple()).equals(lettres)) {
                        seul = p;
                        memes++;
                    }
                }
                if (memes == 1) {
                    return new Resultat(List.of(seul.commande()), true);
                }
            }
            sur = tete.size() == 1;
        } else {
            sur = true;
            for (Proche p : tete) {
                sur &= p.simple().startsWith(premier.simple());
            }
        }
        if (sur) {
            return new Resultat(List.of(premier.commande()), true);
        }
        List<String> liste = new ArrayList<>();
        for (Proche p : tete) {
            if (liste.size() >= Math.max(1, maximum)) {
                break;
            }
            liste.add(p.commande());
        }
        return new Resultat(List.copyOf(liste), false);
    }

    /** Les lettres d'un mot, dans l'ordre alphabétique. */
    private static String lettres(String mot) {
        char[] t = mot.toCharArray();
        Arrays.sort(t);
        return new String(t);
    }

    private Proche comparer(String q, String commande, String c) {
        if (q.length() >= this.debutDe && c.startsWith(q)) {
            return new Proche(commande, c, 0, DEBUT, c.length() - q.length());
        }
        int k = q.length() >= this.deuxFautes ? 2 : q.length() >= this.uneFaute ? 1 : 0;
        if (k == 0) {
            return null;
        }
        // une faute sur la première lettre compte double
        int premiere = q.charAt(0) == c.charAt(0) ? 0 : 1;
        if (premiere >= k) {
            return null;
        }
        int[] d = distances(q, c, k - premiere);
        if (d[0] != Integer.MAX_VALUE && d[0] + premiere <= k) {
            return new Proche(commande, c, d[0] + premiere, ENTIER, 0);
        }
        if (q.length() >= this.debutDe && d[1] != Integer.MAX_VALUE && d[1] + premiere <= k && c.length() > q.length()) {
            return new Proche(commande, c, d[1] + premiere, DEBUT, c.length() - q.length());
        }
        return null;
    }

    /** Minuscules, sans accents, tout ce qui n'est ni lettre ni chiffre devient une espace, espaces simples. */
    static String plier(String texte) {
        if (texte == null || texte.isEmpty()) {
            return "";
        }
        boolean ascii = true;
        for (int i = 0; i < texte.length(); i++) {
            if (texte.charAt(i) >= 128) {
                ascii = false;
                break;
            }
        }
        String t = ascii ? texte : Normalizer.normalize(texte, Normalizer.Form.NFD);
        StringBuilder sortie = new StringBuilder(t.length());
        boolean espace = true;
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (c >= 'A' && c <= 'Z') {
                c = (char) (c + 32);
            }
            if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')) {
                sortie.append(c);
                espace = false;
                continue;
            }
            if (c >= 128) {
                int type = Character.getType(c);
                if (type == Character.NON_SPACING_MARK || type == Character.COMBINING_SPACING_MARK || type == Character.ENCLOSING_MARK) {
                    continue;
                }
                String lie = switch (c) {
                    case 'œ', 'Œ' -> "oe";
                    case 'æ', 'Æ' -> "ae";
                    case 'ß' -> "ss";
                    default -> Character.isLetterOrDigit(c) ? String.valueOf(c).toLowerCase(Locale.ROOT) : null;
                };
                if (lie != null) {
                    sortie.append(lie);
                    espace = false;
                    continue;
                }
            }
            if (!espace) {
                sortie.append(' ');
                espace = true;
            }
        }
        int fin = sortie.length();
        if (fin > 0 && sortie.charAt(fin - 1) == ' ') {
            sortie.setLength(fin - 1);
        }
        return sortie.toString();
    }

    /**
     * Distance de Damerau-Levenshtein (alignement optimal) bornée entre q et cible : [0] avec la cible entière, [1] avec
     * le meilleur début de la cible. MAX_VALUE au-delà de max (le calcul s'arrête dès qu'une ligne dépasse max).
     */
    static int[] distances(String q, String cible, int max) {
        int m = q.length();
        int n = Math.min(cible.length(), m + max);
        int[] avant = new int[n + 1];
        int[] ligne = new int[n + 1];
        int[] suivante = new int[n + 1];
        for (int j = 0; j <= n; j++) {
            ligne[j] = j;
        }
        for (int i = 1; i <= m; i++) {
            suivante[0] = i;
            int plusPetit = suivante[0];
            char qi = q.charAt(i - 1);
            for (int j = 1; j <= n; j++) {
                char cj = cible.charAt(j - 1);
                int cout = qi == cj ? 0 : 1;
                int v = Math.min(Math.min(ligne[j] + 1, suivante[j - 1] + 1), ligne[j - 1] + cout);
                if (i > 1 && j > 1 && qi == cible.charAt(j - 2) && q.charAt(i - 2) == cj) {
                    v = Math.min(v, avant[j - 2] + 1);
                }
                suivante[j] = v;
                plusPetit = Math.min(plusPetit, v);
            }
            if (plusPetit > max) {
                return new int[]{Integer.MAX_VALUE, Integer.MAX_VALUE};
            }
            int[] t = avant;
            avant = ligne;
            ligne = suivante;
            suivante = t;
        }
        int debut = Integer.MAX_VALUE;
        for (int j = Math.max(0, m - max); j <= n; j++) {
            debut = Math.min(debut, ligne[j]);
        }
        int entier = cible.length() <= m + max ? ligne[n] : Integer.MAX_VALUE;
        return new int[]{entier <= max ? entier : Integer.MAX_VALUE, debut <= max ? debut : Integer.MAX_VALUE};
    }
}

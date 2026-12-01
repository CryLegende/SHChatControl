package org.Cry_Legende.sHChatControl;

/** Nombres et durées dans les textes : « 1 500 », « 26 j 9 h ». */
final class Nombres {

    private static final java.util.regex.Pattern ESPACES = java.util.regex.Pattern.compile("[\\s\\u00a0\\u202f]");

    private Nombres() {
    }

    /** Partie entière d'un nombre écrit par un autre plugin (« 44864.37 », « 1,5 »), groupée par trois : null si ce n'en est pas un. */
    static String entier(String brut, String separateur) {
        Double v = valeur(brut);
        return v == null ? null : grouper((long) Math.floor(v), separateur);
    }

    static String grouper(long n, String separateur) {
        String chiffres = Long.toString(Math.abs(n));
        StringBuilder out = new StringBuilder(chiffres.length() + chiffres.length() / 3 + 1);
        if (n < 0) {
            out.append('-');
        }
        int tete = chiffres.length() % 3;
        if (tete == 0) {
            tete = 3;
        }
        out.append(chiffres, 0, tete);
        for (int i = tete; i < chiffres.length(); i += 3) {
            out.append(separateur).append(chiffres, i, i + 3);
        }
        return out.toString();
    }

    /**
     * Une durée donnée en jours, heures et minutes : « 26 j 9 h », « 8 h 12 min », « 12 min ». null si une des valeurs
     * n'est pas un nombre.
     */
    static String duree(String jours, String heures, String minutes, String uJ, String uH, String uM, String separateur) {
        Double j = valeur(jours);
        Double h = valeur(heures);
        Double m = valeur(minutes);
        if (j == null || h == null || m == null) {
            return null;
        }
        long jj = (long) Math.floor(j);
        long hh = (long) Math.floor(h);
        long mm = (long) Math.floor(m);
        if (jj > 0) {
            return grouper(jj, separateur) + " " + uJ + (hh > 0 ? " " + hh + " " + uH : "");
        }
        if (hh > 0) {
            return hh + " " + uH + (mm > 0 ? " " + mm + " " + uM : "");
        }
        return mm + " " + uM;
    }

    private static Double valeur(String brut) {
        if (brut == null) {
            return null;
        }
        String t = ESPACES.matcher(brut).replaceAll("").replace(',', '.');
        if (t.isEmpty()) {
            return null;
        }
        try {
            double v = Double.parseDouble(t);
            return Double.isFinite(v) ? v : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }
}

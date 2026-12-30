package org.Cry_Legende.sHChatControl;

import java.util.ArrayList;
import java.util.List;

/**
 * Des joueurs qui arrivent ensemble : tout un serveur qui revient d'un redémarrage, un lobby qui le reçoit. Le premier s'annonce comme d'habitude,
 * les suivants sont retenus tant qu'il en arrive, puis annoncés d'un coup.
 */
final class Ensemble<T> {

    private final List<T> retenus = new ArrayList<>();
    private long derniere = Long.MIN_VALUE / 2;

    /**
     * @param fenetre ticks pendant lesquels une autre arrivée compte comme « ensemble »
     * @return true s'il arrive seul et s'annonce tout de suite ; false s'il est retenu
     */
    boolean seul(T joueur, long tick, int fenetre) {
        boolean seul = tick - derniere > fenetre;
        derniere = tick;
        if (!seul) {
            retenus.add(joueur);
        }
        return seul;
    }

    boolean vide() {
        return retenus.isEmpty();
    }

    /** Ceux qui étaient retenus, une fois que plus personne n'arrive ; vide tant que ça continue. */
    List<T> finis(long tick, int fenetre) {
        if (tick - derniere < fenetre) {
            return List.of();
        }
        List<T> tous = List.copyOf(retenus);
        retenus.clear();
        return tous;
    }
}

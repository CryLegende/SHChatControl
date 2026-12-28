package org.Cry_Legende.sHChatControl;

import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.ChannelPromise;

import java.util.Set;
import java.util.function.UnaryOperator;

/**
 * Les dernières lignes de chat reçues par un joueur, telles qu'elles sont parties (survols d'objets compris), gardées
 * sur sa connexion juste avant l'encodage : une référence par paquet, rien n'est converti. Pour retirer un message,
 * le chat du joueur est vidé puis ses lignes sont renvoyées sans ce message. Tout se passe sur le fil réseau du
 * joueur, jamais sur le fil principal.
 */
final class Historique extends ChannelOutboundHandlerAdapter {

    static final String NOM = "shchatcontrol_historique";
    private static final String ENCODEUR = "encoder";
    /** Une ligne part au plus une seconde avant l'instant noté de son message (horloges des fils). */
    private static final long FENETRE_AVANT = 1_000_000_000L;

    private final Object[] paquets;
    private final long[] instants;
    /** Passage d'une ligne avant son départ (commandes citées rendues cliquables). */
    private final UnaryOperator<Object> avantDepart;
    /** Passage des autres paquets (icônes de la barre d'action et des titres). */
    private final UnaryOperator<Object> autres;
    private int fin;
    private int taille;
    private ChannelHandlerContext contexte;

    private Historique(int capacite, UnaryOperator<Object> avantDepart, UnaryOperator<Object> autres) {
        this.avantDepart = avantDepart;
        this.autres = autres;
        this.paquets = new Object[capacite];
        this.instants = new long[capacite];
    }

    /** Pose l'historique sur la connexion (sans effet s'il y est déjà). Faux si la connexion n'a pas d'encodeur. */
    static boolean poser(Channel canal, int capacite, UnaryOperator<Object> avantDepart, UnaryOperator<Object> autres) {
        ChannelPipeline p = canal.pipeline();
        if (p.get(NOM) != null) {
            return true;
        }
        if (p.get(ENCODEUR) == null) {
            return false;
        }
        try {
            p.addAfter(ENCODEUR, NOM, new Historique(capacite, avantDepart, autres));
            return true;
        } catch (IllegalArgumentException | java.util.NoSuchElementException e) {
            return p.get(NOM) != null;
        }
    }

    static void retirer(Channel canal) {
        try {
            if (canal.pipeline().get(NOM) != null) {
                canal.pipeline().remove(NOM);
            }
        } catch (java.util.NoSuchElementException ignore) {
            // déjà retiré
        }
    }

    static Historique de(Channel canal) {
        return canal.pipeline().get(NOM) instanceof Historique h ? h : null;
    }

    @Override
    public void handlerAdded(ChannelHandlerContext ctx) {
        this.contexte = ctx;
    }

    @Override
    public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception {
        if (Reseau.chat(msg)) {
            msg = avantDepart.apply(msg);
            paquets[fin] = msg;
            instants[fin] = System.nanoTime();
            fin = (fin + 1) % paquets.length;
            if (taille < paquets.length) {
                taille++;
            }
        } else {
            msg = autres.apply(msg);
        }
        ctx.write(msg, promise);
    }

    /**
     * Sur le fil de la connexion : retire les lignes qui portent une de ces marques (envoyées depuis « depuis », en
     * nanosecondes, y compris remontrées plus tard) et, s'il y en avait, vide le chat du joueur puis lui renvoie ses
     * autres lignes. Rend le nombre de lignes retirées.
     */
    int effacer(Set<String> marques, long depuis, Object vide) {
        if (contexte == null || taille == 0) {
            return 0;
        }
        int n = paquets.length;
        int debut = (fin - taille + n) % n;
        int retirees = 0;
        for (int k = 0; k < taille; k++) {
            int i = (debut + k) % n;
            if (instants[i] - depuis >= -FENETRE_AVANT && Reseau.porte(paquets[i], marques)) {
                paquets[i] = null;
                retirees++;
            }
        }
        if (retirees == 0) {
            return 0;
        }
        Object[] restants = new Object[taille - retirees];
        long[] temps = new long[restants.length];
        int j = 0;
        for (int k = 0; k < taille; k++) {
            int i = (debut + k) % n;
            if (paquets[i] != null) {
                restants[j] = paquets[i];
                temps[j++] = instants[i];
            }
            paquets[i] = null;
        }
        System.arraycopy(restants, 0, paquets, 0, restants.length);
        System.arraycopy(temps, 0, instants, 0, temps.length);
        taille = restants.length;
        fin = taille % n;
        if (vide != null) {
            contexte.write(vide);
        }
        for (Object p : restants) {
            contexte.write(p);
        }
        contexte.flush();
        return retirees;
    }
}

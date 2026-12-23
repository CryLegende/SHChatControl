package org.Cry_Legende.sHChatControl;

import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.ChannelPipeline;

import java.util.Locale;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.function.Supplier;

/**
 * La même commande envoyée en rafale par un joueur (touche maintenue, macro) : celle qui revient avant le délai réglé est
 * écartée sur sa connexion, avant que le serveur ne la lise ni ne l'écrive dans la console. Une commande passe donc encore
 * à chaque délai écoulé, tant que la touche reste enfoncée. Un par connexion, sur le fil de cette connexion.
 */
final class Repetitions extends ChannelInboundHandlerAdapter {

    private static final String NOM = "shchatcontrol_repetitions";
    private static final String JEU = "packet_handler";

    /** @param commandes premiers mots concernés, en minuscules, sans le « / » */
    record Reglage(long delaiNanos, Set<String> commandes) {

        boolean concerne(String commande) {
            if (delaiNanos <= 0 || commandes.isEmpty()) {
                return false;
            }
            int fin = commande.indexOf(' ');
            String mot = (fin < 0 ? commande : commande.substring(0, fin)).toLowerCase(Locale.ROOT);
            return commandes.contains(mot.substring(mot.indexOf(':') + 1));
        }
    }

    private final Supplier<Reglage> reglage;
    private String derniere;
    private long passee;

    Repetitions(Supplier<Reglage> reglage) {
        this.reglage = reglage;
    }

    /** Pose le contrôle sur la connexion, juste avant le jeu (sans effet s'il y est déjà ou si la connexion se ferme). */
    static void poser(Channel canal, Supplier<Reglage> reglage) {
        ChannelPipeline p = canal.pipeline();
        try {
            if (p.get(NOM) == null && p.get(JEU) != null) {
                p.addBefore(JEU, NOM, new Repetitions(reglage));
            }
        } catch (IllegalArgumentException | NoSuchElementException e) {
            // posé entre-temps, ou connexion en train de se fermer
        }
    }

    static void retirer(Channel canal) {
        try {
            if (canal.pipeline().get(NOM) != null) {
                canal.pipeline().remove(NOM);
            }
        } catch (NoSuchElementException ignore) {
            // déjà retiré
        }
    }

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) {
        String commande = Reseau.commande(msg);
        if (commande == null || !aIgnorer(commande, System.nanoTime())) {
            ctx.fireChannelRead(msg);
        }
    }

    /** Vrai si cette commande répète la dernière passée avant la fin du délai. Sinon elle devient la dernière passée. */
    boolean aIgnorer(String commande, long maintenant) {
        Reglage r = reglage.get();
        if (!r.concerne(commande)) {
            return false;
        }
        if (commande.equals(derniere) && maintenant - passee < r.delaiNanos()) {
            return true;
        }
        derniere = commande;
        passee = maintenant;
        return false;
    }
}

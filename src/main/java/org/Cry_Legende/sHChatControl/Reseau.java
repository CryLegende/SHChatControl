package org.Cry_Legende.sHChatControl;

import io.netty.channel.Channel;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Player;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Accès au serveur sous l'API : la connexion d'un joueur et les paquets de chat. Résolu une fois, au premier joueur, par
 * réflexion (noms du jeu) ; si le serveur change, le retrait des messages ([X]) se coupe et le reste du plugin marche.
 * <p>
 * Seuls les paquets de chat du système (et le chat « déguisé ») sont gardés et renvoyés : un paquet de chat signé par un
 * joueur porte un numéro d'ordre par connexion, et le renvoyer ferait déconnecter le client.
 */
final class Reseau {

    /** Tout ce qui a été résolu, publié d'un bloc. */
    private record Acces(Method poignee, Field connexionJeu, Field connexion, Field canal, Class<?> systeme, Class<?> deguise,
                         MethodHandle surcouche, MethodHandle contenuSysteme, MethodHandle contenuDeguise,
                         MethodHandle versAdventure, MethodHandle versJeu, MethodHandle texteVisible, MethodHandle paquetSysteme,
                         Class<?> enveloppe, MethodHandle style, MethodHandle clic, MethodHandle suite) {
    }

    /** Un paquet qui porte un texte à l'écran (barre d'action, titre, sous-titre) : la lecture de son texte et sa fabrication. */
    private record Ecran(MethodHandle texte, MethodHandle neuf) {
    }

    private static volatile Map<Class<?>, Ecran> ecrans = Map.of();

    private static volatile Acces acces;
    private static volatile boolean echec;
    /** Paquet d'une commande tapée et lecture de son texte ; null si le serveur ne les a plus sous ce nom. */
    private static volatile Class<?> paquetCommande;
    private static volatile MethodHandle texteCommande;

    private Reseau() {
    }

    /** Résout l'accès à partir d'un joueur en ligne. Un échec est dit une fois et n'est pas retenté. */
    static synchronized boolean preparer(Player exemple, Logger log) {
        if (acces != null) {
            return true;
        }
        if (echec) {
            return false;
        }
        try {
            MethodHandles.Lookup l = MethodHandles.lookup();
            ClassLoader cl = exemple.getClass().getClassLoader();
            Class<?> systeme = Class.forName("net.minecraft.network.protocol.game.ClientboundSystemChatPacket", false, cl);
            Class<?> deguise = Class.forName("net.minecraft.network.protocol.game.ClientboundDisguisedChatPacket", false, cl);
            Class<?> composant = Class.forName("net.minecraft.network.chat.Component", false, cl);
            Class<?> paper = Class.forName("io.papermc.paper.adventure.PaperAdventure", false, cl);
            Method poignee = exemple.getClass().getMethod("getHandle");
            Object serveurJoueur = poignee.invoke(exemple);
            Field connexionJeu = champ(serveurJoueur.getClass(), "net.minecraft.server.network.ServerGamePacketListenerImpl");
            Object jeu = connexionJeu.get(serveurJoueur);
            Field connexion = champ(jeu.getClass(), "net.minecraft.network.Connection");
            Field canal = champ(connexion.get(jeu).getClass(), "io.netty.channel.Channel");
            acces = new Acces(poignee, connexionJeu, connexion, canal, systeme, deguise,
                    l.unreflect(systeme.getMethod("overlay")).asType(MethodType.methodType(boolean.class, Object.class)),
                    l.unreflect(systeme.getMethod("content")).asType(MethodType.methodType(Object.class, Object.class)),
                    l.unreflect(deguise.getMethod("message")).asType(MethodType.methodType(Object.class, Object.class)),
                    l.unreflect(paper.getMethod("asAdventure", composant)).asType(MethodType.methodType(Component.class, Object.class)),
                    l.unreflect(paper.getMethod("asVanilla", Component.class)).asType(MethodType.methodType(Object.class, Component.class)),
                    l.unreflect(composant.getMethod("getString")).asType(MethodType.methodType(String.class, Object.class)),
                    l.unreflectConstructor(systeme.getConstructor(composant, boolean.class))
                            .asType(MethodType.methodType(Object.class, Object.class, boolean.class)),
                    enveloppe(cl),
                    l.unreflect(composant.getMethod("getStyle")).asType(MethodType.methodType(Object.class, Object.class)),
                    l.unreflect(Class.forName("net.minecraft.network.chat.Style", false, cl).getMethod("getClickEvent"))
                            .asType(MethodType.methodType(Object.class, Object.class)),
                    l.unreflect(composant.getMethod("getSiblings")).asType(MethodType.methodType(List.class, Object.class)));
            preparerCommande(l, cl, log);
            preparerEcrans(l, cl, composant, log);
            return true;
        } catch (Throwable t) {
            echec = true;
            log.log(Level.WARNING, "Connexions des joueurs inaccessibles : le retrait des messages du chat ([X]) est coupé", t);
            return false;
        }
    }

    /** Le texte Adventure que Paper met tel quel dans un paquet ; null si le serveur ne l'a plus sous ce nom. */
    private static Class<?> enveloppe(ClassLoader cl) {
        try {
            return Class.forName("io.papermc.paper.adventure.AdventureComponent", false, cl);
        } catch (ClassNotFoundException e) {
            return null;
        }
    }

    private static void preparerCommande(MethodHandles.Lookup l, ClassLoader cl, Logger log) {
        try {
            Class<?> c = Class.forName("net.minecraft.network.protocol.game.ServerboundChatCommandPacket", false, cl);
            texteCommande = l.unreflect(c.getMethod("command")).asType(MethodType.methodType(String.class, Object.class));
            paquetCommande = c;
        } catch (ReflectiveOperationException | RuntimeException e) {
            log.warning("Commandes répétées : paquet du jeu introuvable (" + e + "), aucune n'est ignorée");
        }
    }

    private static void preparerEcrans(MethodHandles.Lookup l, ClassLoader cl, Class<?> composant, Logger log) {
        Map<Class<?>, Ecran> m = new HashMap<>();
        for (String nom : List.of("ClientboundSetActionBarTextPacket", "ClientboundSetTitleTextPacket", "ClientboundSetSubtitleTextPacket")) {
            try {
                Class<?> c = Class.forName("net.minecraft.network.protocol.game." + nom, false, cl);
                m.put(c, new Ecran(l.unreflect(c.getMethod("text")).asType(MethodType.methodType(Object.class, Object.class)),
                        l.unreflectConstructor(c.getConstructor(composant)).asType(MethodType.methodType(Object.class, Object.class))));
            } catch (ReflectiveOperationException | RuntimeException e) {
                log.warning("Icônes dans les textes : paquet " + nom + " introuvable (" + e + "), elles y restent écrites en toutes lettres");
            }
        }
        ecrans = Map.copyOf(m);
    }

    /**
     * Le texte de ce paquet (chat, barre d'action, titre, sous-titre) avec ses icônes ({@link Icones}), sans elles si ce joueur ne les voit
     * pas ; le même paquet dans tous les autres cas.
     */
    static Object iconer(Object paquet, boolean voit) {
        Acces a = acces;
        if (a == null) {
            return paquet;
        }
        Ecran ecran = ecrans.get(paquet.getClass());
        boolean chat = ecran == null && paquet.getClass() == a.systeme;
        if (ecran == null && !chat) {
            return paquet;
        }
        try {
            Object contenu = chat ? a.contenuSysteme.invokeExact(paquet) : ecran.texte.invokeExact(paquet);
            // un texte du jeu coûte une conversion : seulement s'il porte une icône
            if (contenu == null || (a.enveloppe == null || contenu.getClass() != a.enveloppe)
                    && !((String) a.texteVisible.invokeExact(contenu)).contains(Icones.DEBUT)) {
                return paquet;
            }
            Component avant = (Component) a.versAdventure.invokeExact(contenu);
            Component apres = Icones.rendre(avant, voit);
            if (apres == avant) {
                return paquet;
            }
            Object neuf = a.versJeu.invokeExact(apres);
            return chat ? a.paquetSysteme.invokeExact(neuf, (boolean) a.surcouche.invokeExact(paquet)) : ecran.neuf.invokeExact(neuf);
        } catch (Throwable t) {
            return paquet;
        }
    }

    /** Le texte de la commande que porte ce paquet, sans le « / », ou null si ce n'en est pas un. */
    static String commande(Object paquet) {
        Class<?> c = paquetCommande;
        if (c == null || paquet.getClass() != c) {
            return null;
        }
        try {
            return (String) texteCommande.invokeExact(paquet);
        } catch (Throwable t) {
            return null;
        }
    }

    static boolean pret() {
        return acces != null;
    }

    /** La connexion d'un joueur, ou null. */
    static Channel canal(Player p) {
        Acces a = acces;
        if (a == null) {
            return null;
        }
        try {
            Object jeu = a.connexionJeu.get(a.poignee.invoke(p));
            return jeu == null ? null : (Channel) a.canal.get(a.connexion.get(jeu));
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /** Un paquet de ligne de chat à garder : chat du système (pas la barre d'action) ou chat déguisé. */
    static boolean chat(Object paquet) {
        Acces a = acces;
        if (a == null) {
            return false;
        }
        Class<?> c = paquet.getClass();
        if (c == a.systeme) {
            try {
                return !(boolean) a.surcouche.invokeExact(paquet);
            } catch (Throwable t) {
                return false;
            }
        }
        return c == a.deguise;
    }

    /** Vrai si le paquet porte la marque invisible d'un de ces messages. */
    static boolean porte(Object paquet, Set<String> marques) {
        Acces a = acces;
        if (a == null) {
            return false;
        }
        try {
            Object contenu;
            Class<?> c = paquet.getClass();
            if (c == a.systeme) {
                contenu = a.contenuSysteme.invokeExact(paquet);
            } else if (c == a.deguise) {
                contenu = a.contenuDeguise.invokeExact(paquet);
            } else {
                return false;
            }
            // Le texte visible d'une ligne de chat de ce plugin porte le caractère invisible de la marque : les autres
            // messages sont écartés sans convertir leur contenu
            return contenu != null && ((String) a.texteVisible.invokeExact(contenu)).indexOf(Ligne.INVISIBLE) >= 0
                    && cherche((Component) a.versAdventure.invokeExact(contenu), marques);
        } catch (Throwable t) {
            return false;
        }
    }

    /** La même ligne avec ses commandes citées cliquables ; le même paquet quand elle n'en cite aucune. */
    static Object citer(Object paquet, Citees citees, boolean parServeur, Set<String> vues) {
        Acces a = acces;
        if (a == null || citees == null || paquet.getClass() != a.systeme) {
            return paquet;
        }
        try {
            Object contenu = a.contenuSysteme.invokeExact(paquet);
            // un texte du jeu coûte une conversion : seulement s'il porte un « / » ou un clic
            if (contenu == null || (a.enveloppe == null || contenu.getClass() != a.enveloppe)
                    && ((String) a.texteVisible.invokeExact(contenu)).indexOf('/') < 0 && !(parServeur && clic(a, contenu))) {
                return paquet;
            }
            Component avant = (Component) a.versAdventure.invokeExact(contenu);
            Component apres = citees.rendre(avant, parServeur, vues);
            return apres == avant ? paquet : paquet(apres);
        } catch (Throwable t) {
            return paquet;
        }
    }

    /** Un morceau de ce texte du jeu se clique. */
    private static boolean clic(Acces a, Object texte) throws Throwable {
        if (a.clic.invokeExact((Object) a.style.invokeExact(texte)) != null) {
            return true;
        }
        for (Object suite : (List<?>) a.suite.invokeExact(texte)) {
            if (clic(a, suite)) {
                return true;
            }
        }
        return false;
    }

    /** Une ligne de chat toute faite, prête à écrire sur la connexion. */
    static Object paquet(Component texte) {
        Acces a = acces;
        if (a == null) {
            throw new IllegalStateException("accès au réseau non résolu");
        }
        try {
            return a.paquetSysteme.invokeExact(a.versJeu.invokeExact(texte), false);
        } catch (Throwable t) {
            throw new IllegalStateException(t);
        }
    }

    private static boolean cherche(Component c, Set<String> marques) {
        HoverEvent<?> survol = c.hoverEvent();
        if (survol != null && survol.action() == HoverEvent.Action.SHOW_TEXT && survol.value() instanceof Component t
                && marques.contains(PlainTextComponentSerializer.plainText().serialize(t))) {
            return true;
        }
        for (Component enfant : c.children()) {
            if (cherche(enfant, marques)) {
                return true;
            }
        }
        return false;
    }

    private static Field champ(Class<?> depuis, String type) throws NoSuchFieldException {
        for (Class<?> c = depuis; c != null; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                if (f.getType().getName().equals(type)) {
                    f.setAccessible(true);
                    return f;
                }
            }
        }
        throw new NoSuchFieldException(type + " dans " + depuis.getName());
    }
}

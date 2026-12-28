package org.Cry_Legende.sHChatControl;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.object.ObjectContents;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Les petites images du jeu dans un texte (barre d'action, chat, titre), sans pack de ressources : {@code {icone:item/clock_00}} pour un objet,
 * {@code {icone:block/oak_log}} pour un bloc, {@code {icone:gui/hud/heart/full}} pour l'interface. Écrites dans le texte de n'importe quel
 * plugin, elles sont remplacées juste avant le départ du paquet. Un jeu d'avant la 1.21.9 ou un joueur Bedrock reçoit le texte sans elles.
 */
final class Icones {

    static final String DEBUT = "{icone:";
    private static final Pattern ICONE = Pattern.compile("\\{icone:((?:item|block|gui)/[a-z0-9_/]+)}( ?)");
    private static final Map<String, Component> IMAGES = new ConcurrentHashMap<>();

    private Icones() {
    }

    /** Le texte avec ses icônes, ou sans elles quand ce joueur ne les voit pas ({@code voit}) ; le même objet quand il n'en porte pas. */
    static Component rendre(Component texte, boolean voit) {
        List<Component> suite = texte.children();
        List<Component> neuve = null;
        for (int i = 0; i < suite.size(); i++) {
            Component avant = suite.get(i);
            Component apres = rendre(avant, voit);
            if (apres != avant && neuve == null) {
                neuve = new ArrayList<>(suite);
            }
            if (neuve != null) {
                neuve.set(i, apres);
            }
        }
        if (!(texte instanceof TextComponent mots) || !mots.content().contains(DEBUT)) {
            return neuve == null ? texte : texte.children(neuve);
        }
        List<Component> morceaux = new ArrayList<>();
        Matcher m = ICONE.matcher(mots.content());
        int fin = 0;
        while (m.find()) {
            if (m.start() > fin) {
                morceaux.add(Component.text(mots.content().substring(fin, m.start())));
            }
            if (voit) {
                morceaux.add(image(m.group(1)));
                morceaux.add(Component.text(m.group(2)));
            }
            fin = m.end();
        }
        if (fin < mots.content().length()) {
            morceaux.add(Component.text(mots.content().substring(fin)));
        }
        morceaux.addAll(neuve == null ? suite : neuve);
        return mots.content("").children(morceaux);
    }

    /** Ce qu'un joueur a tapé : {@code {icone:…}} y reste du texte. Le même objet quand il n'en a pas écrit. */
    static Component taper(Component message) {
        return !contient(message) ? message : message.replaceText(b -> b.matchLiteral(DEBUT).replacement("{icone "));
    }

    private static boolean contient(Component c) {
        if (c instanceof TextComponent t && t.content().contains(DEBUT)) {
            return true;
        }
        for (Component enfant : c.children()) {
            if (contient(enfant)) {
                return true;
            }
        }
        return false;
    }

    /** L'image seule : ni la couleur, ni le gras, ni l'italique du texte autour d'elle. */
    static Component image(String nom) {
        return IMAGES.computeIfAbsent(nom, n -> {
            int barre = n.indexOf('/');
            String dossier = n.substring(0, barre);
            Key atlas = Key.key(Key.MINECRAFT_NAMESPACE, switch (dossier) {
                case "item" -> "items";
                case "block" -> "blocks";
                default -> "gui";
            });
            Key image = Key.key(Key.MINECRAFT_NAMESPACE, dossier.equals("gui") ? n.substring(barre + 1) : n);
            return Component.object(ObjectContents.sprite(atlas, image)).color(NamedTextColor.WHITE)
                    .decoration(TextDecoration.BOLD, false).decoration(TextDecoration.ITALIC, false)
                    .decoration(TextDecoration.UNDERLINED, false).decoration(TextDecoration.STRIKETHROUGH, false);
        });
    }
}

package org.Cry_Legende.sHChatControl;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.event.HoverEvent;

import java.util.Map;

/**
 * La ligne d'un message du chat, construite une fois par variante : chaque combinaison de permissions de lecteur de
 * chat.yml (vue staff, bouton [X]…) donne une variante partagée par tous les lecteurs qui l'ont. La personne
 * mentionnée reçoit sa propre variante, avec son pseudo mis en avant, et l'auteur la sienne, avec les pseudos qu'il a
 * mentionnés.
 */
final class Ligne {

    /** Début du survol invisible qui porte l'identifiant du message, lu au retrait. */
    static final String MARQUE = "shcc:";
    /** Caractère de largeur nulle : la marque n'occupe aucune place dans la ligne. */
    static final char INVISIBLE = '\u200C';
    /** Dans une ligne sans retrait possible (message privé) : son texte est celui d'un joueur. */
    static final Component JOUEUR = Component.text(String.valueOf(INVISIBLE));

    private final Auteurs.Rendu rendu;
    private final Component message;
    private final String id;
    private final Component[] variantes;
    private final Component marque;

    Ligne(Auteurs.Rendu rendu, Component message, String id) {
        this.rendu = rendu;
        this.message = message;
        this.id = id;
        this.variantes = new Component[1 << rendu.reglages().permissionsLecteurs.size()];
        this.marque = Component.text(String.valueOf(INVISIBLE)).hoverEvent(HoverEvent.showText(Component.text(MARQUE + id)));
    }

    Component variante(int masque) {
        Component v = variantes[masque];
        if (v == null) {
            v = construire(masque, message);
            variantes[masque] = v;
        }
        return v;
    }

    /** La variante d'un lecteur dont le message porte des pseudos mis en avant. */
    Component variante(int masque, Component messageMention) {
        return construire(masque, messageMention);
    }

    private Component construire(int masque, Component corps) {
        Reglages r = rendu.reglages();
        TextComponent.Builder b = Component.text();
        for (int i = 0; i < r.parties.size(); i++) {
            Reglages.Partie p = r.parties.get(i);
            if (!p.pourLecteur(masque)) {
                continue;
            }
            Component c = rendu.composants()[i];
            if (c != null) {
                String clic = rendu.clics()[i];
                if (clic != null) {
                    c = c.clickEvent(Auteurs.clic(p.action(), clic.replace("{id}", id)));
                }
                b.append(c);
                continue;
            }
            String texte = rendu.textes()[i];
            if (texte == null) {
                continue;
            }
            Component m = Couleurs.lire(texte.replace("{id}", id), Map.of("message", corps));
            Component survol = rendu.survols()[i];
            if (survol != null) {
                m = m.hoverEvent(HoverEvent.showText(survol));
            }
            String clic = rendu.clics()[i];
            if (clic != null) {
                m = m.clickEvent(Auteurs.clic(p.action(), clic.replace("{id}", id)));
            }
            b.append(m);
        }
        return b.append(marque).build();
    }
}

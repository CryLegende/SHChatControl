package org.Cry_Legende.sHChatControl;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.Cry_Legende.sHChatControl.api.Conversations;
import org.Cry_Legende.sHChatControl.api.MessagePriveEvent;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import java.time.ZonedDateTime;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.logging.Level;

/**
 * Messages privés : envoi, réponse (/r dans les deux sens), mode conversation (le chat part en privé vers un joueur),
 * avertissement AFK, espion du staff et ligne de la console. Tout l'envoi se fait sur un fil à part, dans l'ordre :
 * la vérification du mute LiteBans est une requête en base.
 */
final class Prives implements Listener {

    private static final class Conversation {
        final UUID cible;
        final String nom;
        volatile long derniere;
        /** Quand elle s'est fermée d'elle-même (départ de l'autre, silence) ; 0 tant qu'elle est ouverte. */
        volatile long fermee;

        Conversation(UUID cible, String nom) {
            this.cible = cible;
            this.nom = nom;
            this.derniere = System.currentTimeMillis();
        }
    }

    private final SHChatControl plugin;
    private final ExecutorService fil;
    /** À qui répond /r : l'identifiant et le pseudo du dernier correspondant. */
    record Correspondant(UUID id, String nom) {
    }

    private final Map<UUID, Correspondant> reponses = new ConcurrentHashMap<>();
    private final Map<UUID, Conversation> conversations = new ConcurrentHashMap<>();

    Prives(SHChatControl plugin, ExecutorService fil) {
        this.plugin = plugin;
        this.fil = fil;
        Conversations.source(this::enCours);
    }

    /**
     * Le correspondant de ce joueur : sa conversation est ouverte, ou elle vient de se fermer et sa prochaine ligne sera retenue. Aucun
     * sur un fil du jeu : là, c'est un plugin qui fait parler le joueur, et sa phrase reste publique (voir Diffusion.conversation).
     */
    private String enCours(UUID joueur) {
        Conversation c = Bukkit.isPrimaryThread() ? null : conversations.get(joueur);
        return c != null && (c.fermee == 0 || System.currentTimeMillis() - c.fermee <= plugin.reglages().conversationRetenueMillis) ? c.nom : null;
    }

    /** Le joueur en ligne de ce pseudo exact que « qui » peut voir (un joueur caché compte comme hors ligne), sinon null. */
    static Player cible(CommandSender qui, String pseudo) {
        Player p = Bukkit.getPlayerExact(pseudo);
        if (p == null || !visible(qui, p)) {
            return null;
        }
        return p;
    }

    static boolean visible(CommandSender qui, Player p) {
        return p.isOnline() && (!(qui instanceof Player q) || q.canSee(p));
    }

    Correspondant reponse(UUID joueur) {
        return reponses.get(joueur);
    }

    /** /mp sans message : entre en conversation avec la cible, ou en sort si c'était déjà elle. */
    void basculerConversation(Player joueur, Player cible) {
        Conversation c = conversations.get(joueur.getUniqueId());
        if (c != null && c.fermee == 0 && c.cible.equals(cible.getUniqueId())) {
            conversations.remove(joueur.getUniqueId());
            plugin.textes().envoyer(joueur, "mp.conversation-fin", "joueur", cible.getName());
            return;
        }
        conversations.put(joueur.getUniqueId(), new Conversation(cible.getUniqueId(), cible.getName()));
        plugin.textes().envoyer(joueur, "mp.conversation-debut", "joueur", cible.getName());
    }

    /** /mp off : sort de la conversation en cours. Faux s'il n'y en avait pas. */
    boolean quitterConversation(Player joueur) {
        Conversation c = conversations.remove(joueur.getUniqueId());
        if (c == null || c.fermee != 0) {
            return false;
        }
        plugin.textes().envoyer(joueur, "mp.conversation-fin", "joueur", c.nom);
        return true;
    }

    /**
     * En conversation, le message du chat part en privé : l'évènement est annulé. Un message écrit juste après une fermeture que le
     * joueur n'a pas décidée était sans doute pour l'autre : il n'est montré à personne. Vrai si le message a été pris.
     */
    boolean intercepter(AsyncChatEvent e) {
        Player auteur = e.getPlayer();
        Conversation c = conversations.get(auteur.getUniqueId());
        if (c == null) {
            return false;
        }
        if (c.fermee != 0) {
            conversations.remove(auteur.getUniqueId(), c);
            if (System.currentTimeMillis() - c.fermee > plugin.reglages().conversationRetenueMillis) {
                return false;
            }
            e.setCancelled(true);
            Conversations.prise(e, c.nom);
            plugin.textes().envoyer(auteur, "mp.conversation-retenue", "joueur", c.nom);
            return true;
        }
        e.setCancelled(true);
        Conversations.prise(e, c.nom);
        Player cible = Bukkit.getPlayer(c.cible);
        if (cible == null || !visible(auteur, cible)) {
            conversations.remove(auteur.getUniqueId(), c);
            plugin.textes().envoyer(auteur, "mp.conversation-hors-ligne", "joueur", c.nom);
            return true;
        }
        c.derniere = System.currentTimeMillis();
        envoyer(auteur, cible, PlainTextComponentSerializer.plainText().serialize(e.message()), true);
        return true;
    }

    /** Ferme les conversations sans message depuis « conversation-inactivite-minutes », oublie celles fermées depuis un moment. */
    void inactives() {
        Reglages r = plugin.reglages();
        long limite = r.conversationInactiviteMillis;
        long maintenant = System.currentTimeMillis();
        conversations.forEach((joueur, c) -> {
            if (c.fermee != 0) {
                if (maintenant - c.fermee > r.conversationRetenueMillis) {
                    conversations.remove(joueur, c);
                }
            } else if (limite > 0 && maintenant - c.derniere > limite) {
                fermer(joueur, c, "mp.conversation-inactive");
            }
        });
    }

    /** La conversation se ferme sans que le joueur l'ait demandé : il l'apprend, et son prochain message est retenu un instant. */
    private void fermer(UUID joueur, Conversation c, String texte) {
        c.fermee = System.currentTimeMillis();
        Player p = Bukkit.getPlayer(joueur);
        if (p != null) {
            plugin.textes().envoyer(p, texte, "joueur", c.nom);
        }
    }

    /** Arrêt du plugin : ceux qui parlaient en privé apprennent que leur chat redevient public. */
    void arreter() {
        conversations.forEach((joueur, c) -> {
            if (c.fermee == 0) {
                fermer(joueur, c, "mp.conversation-fin");
            }
        });
        conversations.clear();
        Conversations.source(null);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void depart(PlayerQuitEvent e) {
        UUID id = e.getPlayer().getUniqueId();
        conversations.remove(id);
        // Sur le fil des messages privés, après ceux en attente : la cible de /r ne revient pas après le départ
        try {
            fil.execute(() -> reponses.remove(id));
        } catch (java.util.concurrent.RejectedExecutionException arret) {
            reponses.remove(id);
        }
        conversations.forEach((joueur, c) -> {
            if (c.fermee == 0 && c.cible.equals(id)) {
                fermer(joueur, c, "mp.conversation-hors-ligne");
            }
        });
    }

    /** Envoie un message privé, sur le fil des messages privés. */
    void envoyer(CommandSender emetteur, Player destinataire, String texte) {
        envoyer(emetteur, destinataire, texte, false);
    }

    /** « conversation » : écrit dans le chat pendant une conversation ; sa ligne porte de quoi revenir au chat public. */
    private void envoyer(CommandSender emetteur, Player destinataire, String texte, boolean conversation) {
        fil.execute(() -> {
            try {
                transmettre(emetteur, destinataire, texte, conversation);
            } catch (Throwable t) {
                plugin.getLogger().log(Level.WARNING, "Message privé de " + emetteur.getName() + " non envoyé", t);
            }
        });
    }

    private void transmettre(CommandSender emetteur, Player destinataire, String texte, boolean conversation) {
        Reglages r = plugin.reglages();
        Textes t = plugin.textes();
        if (emetteur instanceof Player p) {
            if (!p.isOnline()) {
                return;
            }
            if (r.verifierMuet && plugin.muet().muet(p)) {
                t.envoyer(p, "mp.muet");
                return;
            }
        }
        if (!visible(emetteur, destinataire)) {
            t.envoyer(emetteur, "mp.hors-ligne", "joueur", destinataire.getName());
            return;
        }
        MessagePriveEvent evenement = new MessagePriveEvent(emetteur, destinataire, texte);
        Bukkit.getPluginManager().callEvent(evenement);
        if (evenement.isCancelled()) {
            return;
        }
        String message = evenement.getMessage();
        String nomEmetteur = emetteur instanceof Player p ? p.getName() : t.texte("mp.nom-console");
        Map<String, String> valeurs = Map.of(
                "emetteur", nomEmetteur,
                "destinataire", destinataire.getName(),
                "heure", r.formatHeure.format(ZonedDateTime.now()));
        Component corps = Component.text(message);
        if (emetteur instanceof Player p) {
            corps = SHChatControl.couleurs(p, corps, message);
            if (plugin.motsCles().prives()) {
                corps = plugin.motsCles().remplacer(p, corps);
            }
        }
        // le texte d'un joueur : ses « /commandes » ne deviennent pas cliquables d'elles-mêmes (Citees)
        Map<String, Component> inserts = Map.of("message", Component.textOfChildren(corps, Ligne.JOUEUR));
        Component envoye = t.composant("mp.envoye", valeurs, inserts);
        Component recu = t.composant("mp.recu", valeurs, inserts);
        if (envoye != null) {
            Component sortie = conversation ? t.composant("mp.conversation-sortie", valeurs, Map.of()) : null;
            emetteur.sendMessage(sortie == null ? envoye : Component.textOfChildren(envoye, sortie));
        }
        if (recu != null) {
            destinataire.sendMessage(recu);
        }
        if (r.sonMp != null) {
            destinataire.playSound(r.sonMp, Sound.Emitter.self());
        }
        Component espion = t.composant("espion.mp", valeurs, inserts);
        if (espion != null) {
            for (Player s : plugin.espion().espions("pm")) {
                if (s != emetteur && s != destinataire) {
                    s.sendMessage(espion);
                }
            }
        }
        if (!r.consoleMp.isEmpty()) {
            plugin.getLogger().info(Textes.remplacer(r.consoleMp, "emetteur", nomEmetteur, "destinataire", destinataire.getName())
                    .replace("{message}", message));
        }
        if (emetteur instanceof Player p) {
            if (p.isOnline()) {
                reponses.put(p.getUniqueId(), new Correspondant(destinataire.getUniqueId(), destinataire.getName()));
            }
            if (destinataire.isOnline()) {
                reponses.put(destinataire.getUniqueId(), new Correspondant(p.getUniqueId(), p.getName()));
            }
        }
        if (plugin.absences().estAfk(destinataire, r)) {
            t.envoyer(emetteur, "mp.afk", "joueur", destinataire.getName());
            if (r.absence && recu != null) {
                plugin.absences().garder(destinataire.getUniqueId(), new Absences.Manque(null,
                        emetteur instanceof Player p ? p.getUniqueId() : null, recu, System.currentTimeMillis()));
            }
        }
    }
}

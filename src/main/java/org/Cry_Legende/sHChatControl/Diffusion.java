package org.Cry_Legende.sHChatControl;

import com.destroystokyo.paper.ClientOption;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.Cry_Legende.sHChatControl.api.ChatApresEnvoiEvent;
import org.Cry_Legende.sHChatControl.api.ChatAvantEnvoiEvent;
import org.Cry_Legende.sHChatControl.api.MentionEvent;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.Level;

/**
 * Le chat public. Le message garde le parcours normal du chat de Paper (rien n'est annulé : les plugins qui écoutent
 * le voient passer), ses destinataires sont repris en tout dernier (MONITOR, quand plus personne ne peut l'annuler) et
 * la ligne part d'un seul fil, dans le même ordre pour tout le monde. Un message écrit sur le fil principal (un plugin
 * qui fait parler un joueur) est mis en forme sur ce fil aussi.
 */
final class Diffusion implements Listener {

    private record Masque(int valeur, long expire, Reglages reglages) {
    }

    private final SHChatControl plugin;
    private final ExecutorService fil;
    private final AtomicLong compteur = new AtomicLong(System.currentTimeMillis() / 1000L * 1000L);
    private final Map<UUID, Masque> masques = new ConcurrentHashMap<>();

    Diffusion(SHChatControl plugin, ExecutorService fil) {
        this.plugin = plugin;
        this.fil = fil;
    }

    /** Une icône ({@link Icones}) s'écrit dans les textes du serveur : tapée par un joueur, elle reste du texte. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void icones(AsyncChatEvent e) {
        e.message(Icones.taper(e.message()));
    }

    /**
     * Conversation privée : le message part en privé et l'évènement est annulé, avant les écoutes MONITOR. Seulement ce que le joueur a
     * écrit : une phrase qu'un plugin lui fait dire (« Bienvenue ! » de /bienvenue) est pour tout le monde.
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void conversation(AsyncChatEvent e) {
        if (e.isAsynchronous()) {
            plugin.prives().intercepter(e);
        }
    }

    /**
     * Après la modération (SHGuard, LOW), le chat d'île et les menus (qui annulent) et la conversation privée (HIGHEST).
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void chat(AsyncChatEvent e) {
        Player auteur = e.getPlayer();
        Component message = e.message();
        List<Player> lecteurs = new ArrayList<>();
        for (Audience a : e.viewers()) {
            if (a instanceof Player p) {
                lecteurs.add(p);
            }
        }
        try {
            fil.execute(() -> diffuser(auteur, message, lecteurs));
        } catch (RejectedExecutionException arret) {
            // Plugin en cours d'arrêt : Paper envoie le message lui-même
            return;
        }
        e.viewers().clear();
    }

    /** Sur le fil du chat, après les messages en attente : rien ne revient dans les tables après le départ. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void depart(PlayerQuitEvent e) {
        UUID id = e.getPlayer().getUniqueId();
        try {
            fil.execute(() -> {
                masques.remove(id);
                plugin.auteurs().oublier(id);
            });
        } catch (RejectedExecutionException arret) {
            masques.remove(id);
        }
    }

    private void diffuser(Player auteur, Component message, List<Player> lecteurs) {
        try {
            Reglages r = plugin.reglages();
            Set<Player> destinataires = new LinkedHashSet<>(lecteurs);
            ChatAvantEnvoiEvent avant = new ChatAvantEnvoiEvent(auteur, message, destinataires);
            Bukkit.getPluginManager().callEvent(avant);
            if (avant.isCancelled()) {
                return;
            }
            message = avant.getMessage();
            // Le texte tel que tapé : mentions, console du retrait, relais ; les couleurs et les mots-clés ne sont posés qu'après
            String texte = PlainTextComponentSerializer.plainText().serialize(message);
            message = plugin.motsCles().remplacer(auteur, SHChatControl.couleurs(auteur, message, texte));
            String id = Long.toString(compteur.incrementAndGet(), 36);
            Ligne ligne = new Ligne(plugin.auteurs().rendu(auteur, r), message, id);
            Set<UUID> mentionnes = r.mentions ? plugin.mentions().trouver(texte, auteur.getUniqueId(), r.mentionLongueurMin) : Set.of();
            long instant = System.nanoTime();
            List<UUID> recus = new ArrayList<>(destinataires.size());
            // L'auteur voit en surbrillance les pseudos qui ont vraiment été mis en avant chez les autres : il est servi en dernier
            boolean auteurAttend = r.mentionVueParAuteur && !mentionnes.isEmpty();
            int masqueAuteur = 0;
            boolean auteurLit = false;
            List<String> mis = null;
            Component premiere = null;
            int masquePremiere = 0;
            for (Player p : destinataires) {
                if (!p.isOnline()) {
                    continue;
                }
                if (r.respecterOptionChat && p != auteur
                        && p.getClientOption(ClientOption.CHAT_VISIBILITY) != ClientOption.ChatVisibility.FULL) {
                    continue;
                }
                int masque = masque(p, r);
                if (auteurAttend && p == auteur) {
                    masqueAuteur = masque;
                    auteurLit = true;
                    recus.add(p.getUniqueId());
                    continue;
                }
                Component c = null;
                if (mentionnes.contains(p.getUniqueId()) && !Vanish.cache(p) && auteur.canSee(p)) {
                    MentionEvent mention = new MentionEvent(auteur, p);
                    Bukkit.getPluginManager().callEvent(mention);
                    if (!mention.isCancelled()) {
                        c = ligne.variante(masque, Mentions.mettreEnAvant(message, p.getName(), r.styleMention));
                        if (r.sonMention != null) {
                            p.playSound(r.sonMention, Sound.Emitter.self());
                        }
                        if (auteurAttend) {
                            if (mis == null) {
                                mis = new ArrayList<>(2);
                                premiere = c;
                                masquePremiere = masque;
                            }
                            mis.add(p.getName());
                        }
                    }
                }
                p.sendMessage(c != null ? c : ligne.variante(masque));
                if (c != null && plugin.absences().absent(p)) {
                    plugin.absences().garder(p.getUniqueId(),
                            new Absences.Manque(id, auteur.getUniqueId(), c, System.currentTimeMillis()));
                }
                recus.add(p.getUniqueId());
            }
            if (auteurLit) {
                Component c;
                if (mis == null) {
                    c = ligne.variante(masqueAuteur);
                } else if (mis.size() == 1 && masquePremiere == masqueAuteur) {
                    // Un seul pseudo, même variante de lecteur : c'est la ligne déjà faite pour le mentionné
                    c = premiere;
                } else {
                    c = ligne.variante(masqueAuteur, Mentions.mettreEnAvant(message, mis, r.styleMention));
                }
                auteur.sendMessage(c);
            }
            plugin.retraits().noter(id, auteur, texte, recus, instant);
            if (!r.consoleChat.isEmpty()) {
                Bukkit.getConsoleSender().sendMessage(Couleurs.lire(r.consoleChat.replace("{joueur}", auteur.getName()),
                        Map.of("message", message)));
            }
            Bukkit.getPluginManager().callEvent(new ChatApresEnvoiEvent(auteur, message, texte, recus.size()));
        } catch (Throwable t) {
            plugin.getLogger().log(Level.WARNING, "Message de " + auteur.getName() + " non envoyé", t);
        }
    }

    /** Les permissions de lecteur de chat.yml d'un joueur, relues après « chat.cache-secondes ». */
    private int masque(Player p, Reglages r) {
        long maintenant = System.currentTimeMillis();
        Masque m = masques.get(p.getUniqueId());
        if (m != null && m.reglages == r && m.expire > maintenant) {
            return m.valeur;
        }
        int v = 0;
        List<String> perms = r.permissionsLecteurs;
        for (int i = 0; i < perms.size(); i++) {
            if (p.hasPermission(perms.get(i))) {
                v |= 1 << i;
            }
        }
        masques.put(p.getUniqueId(), new Masque(v, maintenant + r.cacheMillis, r));
        return v;
    }
}

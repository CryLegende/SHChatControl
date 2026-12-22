package org.Cry_Legende.sHChatControl;

import net.luckperms.api.LuckPerms;
import net.luckperms.api.LuckPermsProvider;
import net.luckperms.api.event.EventSubscription;
import net.luckperms.api.event.group.GroupDataRecalculateEvent;
import net.luckperms.api.event.user.UserDataRecalculateEvent;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

/**
 * Couleur du grade de chaque joueur : la dernière couleur de son préfixe LuckPerms. Calculée une fois puis gardée
 * jusqu'à ce que LuckPerms recalcule le joueur ou un groupe, que le joueur change de monde ou qu'il parte.
 * Lisible depuis n'importe quel fil. Seule classe qui touche à LuckPerms : sans lui elle n'est jamais chargée. Elle
 * prévient aussi le reste du plugin d'un recalcul (permissions comprises) : voir {@link #surRecalcul}.
 */
final class CouleurGrade implements Listener {

    private final LuckPerms luckPerms = LuckPermsProvider.get();
    private final Map<UUID, String> couleurs = new ConcurrentHashMap<>();
    // change à chaque recalcul : une couleur calculée pendant un recalcul n'est pas gardée
    private final AtomicLong version = new AtomicLong();
    private final EventSubscription<UserDataRecalculateEvent> joueurs;
    private final EventSubscription<GroupDataRecalculateEvent> groupes;
    private final java.util.List<Consumer<UUID>> surJoueur = new java.util.concurrent.CopyOnWriteArrayList<>();
    private final java.util.List<Runnable> surTous = new java.util.concurrent.CopyOnWriteArrayList<>();

    CouleurGrade(SHChatControl plugin) {
        joueurs = luckPerms.getEventBus().subscribe(plugin, UserDataRecalculateEvent.class, e -> {
            version.incrementAndGet();
            UUID id = e.getUser().getUniqueId();
            couleurs.remove(id);
            for (Consumer<UUID> a : surJoueur) {
                a.accept(id);
            }
        });
        groupes = luckPerms.getEventBus().subscribe(plugin, GroupDataRecalculateEvent.class, e -> {
            version.incrementAndGet();
            couleurs.clear();
            for (Runnable a : surTous) {
                a.run();
            }
        });
    }

    /**
     * Ajoute ce qui est lancé après un recalcul de LuckPerms, sur un fil de LuckPerms : pour un joueur (son identifiant),
     * ou pour tous quand un groupe est recalculé.
     */
    void surRecalcul(Consumer<UUID> joueur, Runnable tous) {
        surJoueur.add(joueur);
        surTous.add(tous);
    }

    /** « &amp;c », « &amp;#rrggbb », « &amp;r », ou vide quand le préfixe n'a aucune couleur. */
    String de(Player joueur) {
        UUID id = joueur.getUniqueId();
        String couleur = couleurs.get(id);
        if (couleur != null) {
            return couleur;
        }
        long avant = version.get();
        String prefixe = luckPerms.getPlayerAdapter(Player.class).getMetaData(joueur).getPrefix();
        couleur = Couleurs.derniere(prefixe == null ? "" : prefixe);
        couleurs.put(id, couleur);
        if (version.get() != avant) {
            couleurs.remove(id, couleur);
        }
        return couleur;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    void monde(PlayerChangedWorldEvent e) {
        couleurs.remove(e.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    void depart(PlayerQuitEvent e) {
        couleurs.remove(e.getPlayer().getUniqueId());
    }

    void arreter() {
        surJoueur.clear();
        surTous.clear();
        joueurs.close();
        groupes.close();
        couleurs.clear();
    }
}

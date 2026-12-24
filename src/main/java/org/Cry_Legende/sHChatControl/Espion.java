package org.Cry_Legende.sHChatControl;

import net.kyori.adventure.inventory.Book;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.SignChangeEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerEditBookEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BookMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.view.AnvilView;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * L'espion du staff : messages privés, pancartes posées, objets renommés à l'enclume et livres signés, chacun pour
 * qui a sa permission (shchatcontrol.spy.&lt;type&gt;). Actif par défaut ; /spy le coupe ou le rallume, gardé dans les
 * données du joueur.
 */
final class Espion implements Listener {

    private final SHChatControl plugin;
    private final NamespacedKey cle;
    private final Set<UUID> coupes = ConcurrentHashMap.newKeySet();
    /** Livres signés récents, lus au clic sur [Lire] ; signés sur les fils des régions, d'où le verrou. */
    private final LinkedHashMap<String, Book> livres = new LinkedHashMap<>();
    private final java.util.concurrent.atomic.AtomicLong compteurLivres = new java.util.concurrent.atomic.AtomicLong();

    Espion(SHChatControl plugin) {
        this.plugin = plugin;
        this.cle = new NamespacedKey(plugin, "espion-coupe");
        for (Player p : Bukkit.getOnlinePlayers()) {
            lire(p);
        }
    }

    /** Les espions en ligne d'un type (pm, sign, anvil, book). */
    List<Player> espions(String type) {
        String permission = "shchatcontrol.spy." + type;
        List<Player> out = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!coupes.contains(p.getUniqueId()) && p.hasPermission(permission)) {
                out.add(p);
            }
        }
        return out;
    }

    /** Vrai si le joueur espionne : espion allumé et au moins une permission shchatcontrol.spy.&lt;type&gt;. */
    boolean actif(Player p) {
        if (coupes.contains(p.getUniqueId())) {
            return false;
        }
        for (String type : new String[] {"pm", "sign", "anvil", "book"}) {
            if (p.hasPermission("shchatcontrol.spy." + type)) {
                return true;
            }
        }
        return false;
    }

    /** Coupe ou rallume l'espion ; vrai s'il est maintenant actif. Fil principal. */
    boolean basculer(Player p) {
        boolean coupe = !coupes.remove(p.getUniqueId());
        if (coupe) {
            coupes.add(p.getUniqueId());
            p.getPersistentDataContainer().set(cle, PersistentDataType.BYTE, (byte) 1);
        } else {
            p.getPersistentDataContainer().remove(cle);
        }
        return !coupe;
    }

    Book livre(String id) {
        synchronized (livres) {
            return livres.get(id);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void arrivee(PlayerJoinEvent e) {
        lire(e.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void depart(PlayerQuitEvent e) {
        coupes.remove(e.getPlayer().getUniqueId());
    }

    private void lire(Player p) {
        if (p.getPersistentDataContainer().has(cle, PersistentDataType.BYTE)) {
            coupes.add(p.getUniqueId());
        } else {
            coupes.remove(p.getUniqueId());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void pancarte(SignChangeEvent e) {
        List<Component> lignes = new ArrayList<>();
        boolean vide = true;
        for (Component l : e.lines()) {
            Component ligne = l == null ? Component.empty() : l;
            if (!PlainTextComponentSerializer.plainText().serialize(ligne).isBlank()) {
                vide = false;
            }
            lignes.add(ligne);
        }
        if (vide) {
            return;
        }
        Component contenu = Component.join(net.kyori.adventure.text.JoinConfiguration.newlines(), lignes);
        envoyer("sign", e.getPlayer(), "espion.pancarte", Map.of("joueur", e.getPlayer().getName()), Map.of("lignes", contenu));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void enclume(InventoryClickEvent e) {
        if (!(e.getView() instanceof AnvilView vue) || e.getRawSlot() != 2 || !(e.getWhoClicked() instanceof Player p)) {
            return;
        }
        ItemStack resultat = e.getCurrentItem();
        String nom = vue.getRenameText();
        if (resultat == null || resultat.isEmpty() || nom == null || nom.isBlank()) {
            return;
        }
        ItemStack origine = vue.getTopInventory().getItem(0);
        if (origine != null && origine.hasItemMeta()) {
            ItemMeta meta = origine.getItemMeta();
            if (meta.hasCustomName() && nom.equals(PlainTextComponentSerializer.plainText().serialize(meta.customName()))) {
                return;
            }
        }
        Component objet = Component.text(nom).hoverEvent(ObjetSurvole.survol(resultat));
        envoyer("anvil", p, "espion.enclume", Map.of("joueur", p.getName()), Map.of("nom", objet));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void livre(PlayerEditBookEvent e) {
        if (!e.isSigning()) {
            return;
        }
        BookMeta meta = e.getNewBookMeta();
        Component titre = meta.title() == null ? Component.text("?") : meta.title();
        String id = Long.toString(compteurLivres.incrementAndGet(), 36);
        Book livre = Book.book(titre, Component.text(e.getPlayer().getName()), meta.pages());
        synchronized (livres) {
            livres.put(id, livre);
            while (livres.size() > plugin.reglages().livresEnMemoire) {
                livres.pollFirstEntry();
            }
        }
        envoyer("book", e.getPlayer(), "espion.livre", Map.of("joueur", e.getPlayer().getName(), "id", id), Map.of("titre", titre));
    }

    private void envoyer(String type, Player auteur, String cleTexte, Map<String, String> valeurs, Map<String, Component> inserts) {
        Component ligne = plugin.textes().composant(cleTexte, valeurs, inserts);
        if (ligne == null) {
            return;
        }
        for (Player s : espions(type)) {
            if (s != auteur) {
                s.sendMessage(ligne);
            }
        }
    }
}

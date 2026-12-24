package org.Cry_Legende.sHChatControl;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.ShulkerBox;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.inventory.meta.BundleMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Map;

/**
 * L'aperçu d'un objet montré dans le chat, ouvert au clic : l'objet dans un cadre, ou le contenu d'une boîte de shulker
 * ou d'un sac. Lecture seule : rien ne se prend ni ne se pose.
 */
final class Apercu implements Listener {

    /** Marque les inventaires de l'aperçu. */
    static final class Vue implements InventoryHolder {
        private Inventory inventaire;

        @Override
        public @NotNull Inventory getInventory() {
            return inventaire;
        }
    }

    private final SHChatControl plugin;

    Apercu(SHChatControl plugin) {
        this.plugin = plugin;
    }

    void ouvrir(Player lecteur, MotsCles.Montre montre, MotsCles.Reglage r) {
        ItemStack objet = montre.objet();
        List<ItemStack> contenu = contenu(objet);
        Vue vue = new Vue();
        Inventory inv;
        Textes t = plugin.textes();
        if (contenu != null) {
            int taille = Math.min(54, Math.max(27, (contenu.size() + 8) / 9 * 9));
            inv = Bukkit.createInventory(vue, taille, titre(t, "apercu.titre-contenu", montre));
            for (int i = 0; i < contenu.size() && i < taille; i++) {
                inv.setItem(i, contenu.get(i));
            }
        } else {
            inv = Bukkit.createInventory(vue, 27, titre(t, "apercu.titre-objet", montre));
            ItemStack cadre = vitre(r.cadre());
            ItemStack coin = vitre(r.coins());
            for (int i = 0; i < 27; i++) {
                int ligne = i / 9;
                int colonne = i % 9;
                boolean bord = ligne == 0 || ligne == 2 || colonne == 0 || colonne == 8;
                if (bord) {
                    inv.setItem(i, (colonne + ligne) % 2 == 0 ? coin : cadre);
                }
            }
            inv.setItem(13, objet);
        }
        vue.inventaire = inv;
        lecteur.openInventory(inv);
    }

    /** À l'arrêt du plugin : sans lui plus rien ne protège les objets d'un aperçu resté ouvert, un joueur pourrait les prendre. */
    static void fermerTout() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getOpenInventory().getTopInventory().getHolder(false) instanceof Vue) {
                p.closeInventory();
            }
        }
    }

    private static Component titre(Textes t, String cle, MotsCles.Montre montre) {
        Component c = t.composant(cle, Map.of("joueur", montre.auteur()), Map.of());
        return c == null ? Component.empty() : c;
    }

    /** Le contenu d'une boîte de shulker ou d'un sac, sinon null. */
    private static List<ItemStack> contenu(ItemStack objet) {
        if (!objet.hasItemMeta()) {
            return null;
        }
        ItemMeta meta = objet.getItemMeta();
        if (meta instanceof BlockStateMeta bsm && bsm.hasBlockState() && bsm.getBlockState() instanceof ShulkerBox boite) {
            return java.util.Arrays.asList(boite.getInventory().getContents());
        }
        if (meta instanceof BundleMeta sac && sac.hasItems()) {
            return sac.getItems();
        }
        return null;
    }

    private static ItemStack vitre(Material m) {
        ItemStack v = new ItemStack(m);
        ItemMeta meta = v.getItemMeta();
        meta.setHideTooltip(true);
        v.setItemMeta(meta);
        return v;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void clic(InventoryClickEvent e) {
        if (e.getView().getTopInventory().getHolder(false) instanceof Vue) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void glisser(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder(false) instanceof Vue) {
            e.setCancelled(true);
        }
    }
}

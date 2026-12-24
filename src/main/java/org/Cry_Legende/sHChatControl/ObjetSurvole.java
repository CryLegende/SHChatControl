package org.Cry_Legende.sHChatControl;

import net.kyori.adventure.text.event.HoverEvent;
import org.bukkit.block.Container;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.inventory.meta.BundleMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.WritableBookMeta;

import java.util.List;

/**
 * Un objet au survol d'une ligne de chat : sans le texte des livres, même rangés dans une boîte ou un sac. Le jeu ne le montre pas à
 * cet endroit, et chaque lecteur le recevrait : une boîte de shulker de 27 livres pleins pèse près de 3 Mo.
 */
final class ObjetSurvole {

    private ObjetSurvole() {
    }

    static HoverEvent<HoverEvent.ShowItem> survol(ItemStack objet) {
        return sansPages(objet).asHoverEvent();
    }

    private static ItemStack sansPages(ItemStack objet) {
        if (objet == null || !objet.hasItemMeta()) {
            return objet;
        }
        ItemMeta meta = objet.getItemMeta();
        if (meta instanceof WritableBookMeta livre && livre.hasPages()) {
            livre.setPages(List.of());
        } else if (meta instanceof BlockStateMeta bloc && bloc.hasBlockState() && bloc.getBlockState() instanceof Container boite) {
            ItemStack[] contenu = boite.getInventory().getContents();
            for (int i = 0; i < contenu.length; i++) {
                contenu[i] = sansPages(contenu[i]);
            }
            boite.getInventory().setContents(contenu);
            bloc.setBlockState(boite);
        } else if (meta instanceof BundleMeta sac && sac.hasItems()) {
            sac.setItems(sac.getItems().stream().map(ObjetSurvole::sansPages).toList());
        } else {
            return objet;
        }
        ItemStack copie = objet.clone();
        copie.setItemMeta(meta);
        return copie;
    }
}

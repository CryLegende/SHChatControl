package org.Cry_Legende.sHChatControl;

import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.UUID;

/**
 * Les listes de SHIgnore, par son API publique, pour les messages remontrés après une absence (les messages envoyés en
 * direct sont déjà filtrés par SHIgnore lui-même). Sans lui, personne n'est ignoré. Lu par réflexion : SHIgnore se
 * charge après ce plugin.
 */
final class Ignores {

    private volatile MethodHandle ignore;
    private volatile Plugin charge;

    boolean ignore(UUID joueur, UUID cible) {
        Plugin p = Bukkit.getPluginManager().getPlugin("SHIgnore");
        if (p == null || !p.isEnabled()) {
            return false;
        }
        try {
            MethodHandle m = ignore;
            if (m == null || charge != p) {
                Class<?> api = Class.forName("org.Cry_Legende.sHIgnore.SHIgnoreAPI", true, p.getClass().getClassLoader());
                m = MethodHandles.publicLookup().findStatic(api, "ignore",
                        MethodType.methodType(boolean.class, UUID.class, UUID.class));
                ignore = m;
                charge = p;
            }
            return (boolean) m.invokeExact(joueur, cible);
        } catch (Throwable t) {
            return false;
        }
    }
}

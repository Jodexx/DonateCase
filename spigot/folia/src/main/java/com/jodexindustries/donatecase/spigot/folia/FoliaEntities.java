package com.jodexindustries.donatecase.spigot.folia;

import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.jetbrains.annotations.NotNull;

public final class FoliaEntities {

    private FoliaEntities() {
    }

    public static void teleport(@NotNull Entity entity, @NotNull Location location) {
        entity.teleportAsync(location);
    }
}

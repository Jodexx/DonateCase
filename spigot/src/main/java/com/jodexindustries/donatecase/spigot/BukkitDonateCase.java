package com.jodexindustries.donatecase.spigot;

import org.bukkit.plugin.java.JavaPlugin;

public class BukkitDonateCase extends JavaPlugin {

    private BukkitBackend backend;

    @Override
    public void onLoad() {
        try {
            backend = new BukkitBackend(this);
        } catch (UnsupportedOperationException e) {
            getLogger().severe(e.getMessage());
        }
    }

    @Override
    public void onEnable() {
        if (backend == null) {
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        backend.load();
    }


    @Override
    public void onDisable() {
        if (backend != null) backend.unload();
    }

}
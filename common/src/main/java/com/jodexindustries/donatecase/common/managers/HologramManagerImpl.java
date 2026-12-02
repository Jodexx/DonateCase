package com.jodexindustries.donatecase.common.managers;

import com.jodexindustries.donatecase.api.data.casedefinition.CaseDefinition;
import com.jodexindustries.donatecase.api.data.casedefinition.CaseSettings;
import com.jodexindustries.donatecase.api.data.hologram.HologramDriver;
import com.jodexindustries.donatecase.api.data.hologram.HologramFactory;
import com.jodexindustries.donatecase.api.data.storage.CaseInfo;
import com.jodexindustries.donatecase.api.data.storage.CaseLocation;
import com.jodexindustries.donatecase.api.data.storage.CaseWorld;
import com.jodexindustries.donatecase.api.manager.HologramManager;
import com.jodexindustries.donatecase.api.scheduler.DCFuture;
import com.jodexindustries.donatecase.api.scheduler.Scheduler;
import com.jodexindustries.donatecase.common.DonateCase;
import com.jodexindustries.donatecase.common.tools.ReflectionUtils;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

public class HologramManagerImpl implements HologramManager {

    private volatile HologramDriver driver;
    private boolean driversChecked = false;

    private final Map<@NotNull String, @NotNull HologramDriver> drivers = new ConcurrentHashMap<>();
    private final Map<CaseLocation, HologramDriver> created = new ConcurrentHashMap<>();
    private final DonateCase api;

    public HologramManagerImpl(DonateCase api) {
        this.api = api;
    }

    @Override
    public Map<String, HologramDriver> get() {
        return drivers;
    }

    @Override
    public void set(@NotNull String name) {
        driver = drivers.get(name);
    }

    @Override
    public void load() {
        if (!driversChecked) {
            driversChecked = true;
            loadHologramDrivers().thenRunSync(this::load);
            return;
        }

        String name = api.getConfigManager().getConfig().hologramDriver().toLowerCase();
        set(name);
        if (driver == null) {
            Iterator<String> it = drivers.keySet().iterator();
            if (it.hasNext()) {
                String fallback = it.next();
                api.getPlatform().getLogger().info("Hologram driver '" + name + "' was not found! Using '" + fallback + "' instead");
                set(fallback);
            } else {
                return;
            }
        } else {
            api.getPlatform().getLogger().info("Using '" + name + "' as hologram driver");
        }

        remove();

        for (Map.Entry<String, CaseInfo> entry : api.getConfigManager().getCaseStorage().get().entrySet()) {
            CaseInfo info = entry.getValue();

            String caseType = info.type();

            Optional<CaseDefinition> optional = api.getCaseManager().getByType(caseType);
            if (!optional.isPresent()) continue;

            CaseSettings.Hologram hologram = optional.get().settings().hologram();

            if (!hologram.enabled()) continue;

            CaseLocation location = info.location();
            CaseWorld world = location.getWorld();

            if (api.getAnimationManager().isLocked(location)) continue;

            if (world == null || !api.getPlatform().isWorldLoaded(world.name())) {
                api.getPlatform().getLogger().warning("Hologram creation error. World is null for case name: " + entry.getKey());
                continue;
            }

            create(location, hologram);
        }
    }

    private DCFuture<Void> loadHologramDrivers() {
        return DCFuture.supplyAsync(() -> {
            try {
                List<Class<?>> classes = ReflectionUtils.getClasses(getClass().getClassLoader(), api.getPlatform().hologramsFactoryPackage());

                for (Class<?> clazz : classes) {
                    if (!HologramFactory.class.isAssignableFrom(clazz)) continue;

                    try {
                        HologramFactory factory = (HologramFactory) clazz.getDeclaredField("INSTANCE").get(null);
                        HologramDriver driver = factory.create(api.getPlatform());
                        if (driver != null) register(factory.name().toLowerCase(), driver);
                    } catch (Throwable e) {
                        api.getPlatform().getLogger().log(Level.WARNING, "Error with loading " + clazz.getSimpleName() + " hologram driver: ", e);
                    }
                }
            } catch (ReflectiveOperationException e) {
                api.getPlatform().getLogger().log(Level.WARNING, "Error with hologram drivers registration: ", e);
            }

            api.getPlatform().getLogger().info("Registered " + get().size() + " hologram drivers");

            return null;
        });
    }

    @Override
    public void forceCreate(@NotNull CaseLocation block, CaseSettings.@NotNull Hologram hologram) {
        HologramDriver driver = this.driver;
        if (driver == null) return;

        CaseLocation location = block.clone();
        execute(location, () -> {
            try {
                driver.forceCreate(location, hologram);
                created.put(location, driver);
            } catch (Exception e) {
                api.getPlatform().getLogger().log(Level.WARNING, "Error with creating hologram: ", e);
            }
        });
    }

    @Override
    public void remove(@NotNull CaseLocation block) {
        CaseLocation location = block.clone();
        HologramDriver owner = created.remove(location);
        HologramDriver driver = owner != null ? owner : this.driver;
        if (driver == null) return;

        execute(location, () -> driver.remove(location));
    }

    @Override
    public void remove() {
        for (CaseLocation location : new ArrayList<>(created.keySet())) remove(location);
    }

    private void execute(CaseLocation location, Runnable task) {
        Scheduler scheduler;
        try {
            scheduler = api.getPlatform().getScheduler().context(location);
        } catch (IllegalArgumentException e) {
            api.getPlatform().getLogger().warning("Skipped hologram update at " + location + ": " + e.getMessage());
            return;
        }

        scheduler.execute(api.getPlatform(), task);
    }
}

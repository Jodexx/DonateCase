package com.jodexindustries.donatecase.spigot.folia;

import com.jodexindustries.donatecase.api.addon.Addon;
import com.jodexindustries.donatecase.api.data.storage.CaseLocation;
import com.jodexindustries.donatecase.api.platform.DCPlayer;
import com.jodexindustries.donatecase.api.scheduler.Scheduler;
import com.jodexindustries.donatecase.api.scheduler.SchedulerTask;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.Location;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.IllegalPluginAccessException;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

public final class FoliaScheduler implements Scheduler {

    private static final long NO_REPEATING = -1L;
    private static final long TICK_MILLIS = 50L;

    private final Plugin plugin;
    private final Server server;
    private final Target target;
    private final Set<FoliaSchedulerTask> tasks;

    public FoliaScheduler(@NotNull Plugin plugin) {
        this(plugin, null, ConcurrentHashMap.newKeySet());
    }

    private FoliaScheduler(Plugin plugin, @Nullable Target target, Set<FoliaSchedulerTask> tasks) {
        this.plugin = plugin;
        this.server = plugin.getServer();
        this.target = target != null ? target : new GlobalTarget();
        this.tasks = tasks;
    }

    @Override
    public SchedulerTask run(Addon addon, Runnable task) {
        return sync(addon, ignored -> task.run(), 0L, NO_REPEATING);
    }

    @Override
    public SchedulerTask run(Addon addon, Runnable task, long delay) {
        return sync(addon, ignored -> task.run(), delay, NO_REPEATING);
    }

    @Override
    public SchedulerTask run(Addon addon, Runnable task, long delay, long period) {
        return sync(addon, ignored -> task.run(), delay, period);
    }

    @Override
    public void run(Addon addon, Consumer<SchedulerTask> task) {
        sync(addon, task, 0L, NO_REPEATING);
    }

    @Override
    public void run(Addon addon, Consumer<SchedulerTask> task, long delay) {
        sync(addon, task, delay, NO_REPEATING);
    }

    @Override
    public void run(Addon addon, Consumer<SchedulerTask> task, long delay, long period) {
        sync(addon, task, delay, period);
    }

    @Override
    public SchedulerTask async(Addon addon, Runnable task, long delay) {
        return async0(addon, ignored -> task.run(), delay, NO_REPEATING);
    }

    @Override
    public SchedulerTask async(Addon addon, Runnable task, long delay, long period) {
        return async0(addon, ignored -> task.run(), delay, period);
    }

    @Override
    public void async(Addon addon, Consumer<SchedulerTask> task, long delay) {
        async0(addon, task, delay, NO_REPEATING);
    }

    @Override
    public void async(Addon addon, Consumer<SchedulerTask> task, long delay, long period) {
        async0(addon, task, delay, period);
    }

    @Override
    public void cancel(int taskId) {
        throw new UnsupportedOperationException("Folia tasks have no numeric ids, cancel the SchedulerTask instead");
    }

    @Override
    public void shutdown() {
        for (FoliaSchedulerTask task : new ArrayList<>(tasks)) task.cancel();
        server.getGlobalRegionScheduler().cancelTasks(plugin);
        server.getAsyncScheduler().cancelTasks(plugin);
    }

    @Override
    public @NotNull Scheduler context(@NotNull Object context) {
        return new FoliaScheduler(plugin, target(context), tasks);
    }

    @Override
    public void execute(@NotNull Addon addon, @NotNull Runnable task) {
        if (!plugin.isEnabled() && server.isStopping()) return;

        if (target.isOwned()) {
            task.run();
            return;
        }

        if (!plugin.isEnabled()) {
            plugin.getLogger().warning("Skipped a task of " + addon.getName() + " for " + target
                    + ": the plugin is disabled and the current thread does not own the context");
            return;
        }

        run(addon, task);
    }

    private SchedulerTask sync(Addon addon, Consumer<SchedulerTask> task, long delay, long period) {
        long ticks = ticks(delay);
        long repeat = period(period);
        boolean repeating = repeat > 0;
        return submit(addon, true, task, repeating, (wrapped, run) -> target.schedule(run,
                repeating ? wrapped::retire : () -> runOnGlobal(wrapped), ticks, repeat));
    }

    private void runOnGlobal(FoliaSchedulerTask wrapped) {
        try {
            wrapped.bind(server.getGlobalRegionScheduler().run(plugin, wrapped::run));
        } catch (IllegalPluginAccessException e) {
            wrapped.retire();
        }
    }

    private SchedulerTask async0(Addon addon, Consumer<SchedulerTask> task, long delay, long period) {
        long millis = ticks(delay) * TICK_MILLIS;
        long repeat = period(period);
        return submit(addon, false, task, repeat > 0, (wrapped, run) -> repeat > 0
                ? server.getAsyncScheduler().runAtFixedRate(plugin, run, millis, repeat * TICK_MILLIS, TimeUnit.MILLISECONDS)
                : server.getAsyncScheduler().runDelayed(plugin, run, millis, TimeUnit.MILLISECONDS));
    }

    private SchedulerTask submit(Addon addon, boolean sync, Consumer<SchedulerTask> task, boolean repeating, Submitter submitter) {
        FoliaSchedulerTask wrapped = new FoliaSchedulerTask(addon, sync, repeating, task, tasks);
        tasks.add(wrapped);
        try {
            wrapped.bind(submitter.submit(wrapped, wrapped::run));
        } catch (RuntimeException e) {
            tasks.remove(wrapped);
            throw e;
        }
        return wrapped;
    }

    private static long ticks(long delay) {
        return Math.max(1L, delay);
    }

    private static long period(long period) {
        return period == 0L ? 1L : period;
    }

    private Target target(Object context) {
        Object handle = context instanceof DCPlayer ? ((DCPlayer) context).getHandler() : context;

        if (handle instanceof Entity) return new EntityTarget((Entity) handle);
        if (handle instanceof Location) return new RegionTarget(((Location) handle).clone());
        if (handle instanceof CaseLocation) return new RegionTarget(toLocation((CaseLocation) handle));

        throw new IllegalArgumentException("Unsupported scheduler context: " + (handle == null ? "null" : handle.getClass().getName()));
    }

    private Location toLocation(CaseLocation location) {
        World world = location.world() == null ? null : server.getWorld(location.world());
        if (world == null) throw new IllegalArgumentException("World " + location.world() + " is not loaded");

        return new Location(world, location.x(), location.y(), location.z(), location.yaw(), location.pitch());
    }

    @FunctionalInterface
    private interface Submitter {
        @Nullable ScheduledTask submit(FoliaSchedulerTask wrapped, Consumer<ScheduledTask> run);
    }

    private interface Target {
        boolean isOwned();

        @Nullable ScheduledTask schedule(Consumer<ScheduledTask> task, Runnable retired, long delay, long period);
    }

    private final class GlobalTarget implements Target {

        @Override
        public boolean isOwned() {
            return server.isGlobalTickThread();
        }

        @Override
        public ScheduledTask schedule(Consumer<ScheduledTask> task, Runnable retired, long delay, long period) {
            return period > 0
                    ? server.getGlobalRegionScheduler().runAtFixedRate(plugin, task, delay, period)
                    : server.getGlobalRegionScheduler().runDelayed(plugin, task, delay);
        }

        @Override
        public String toString() {
            return "the global region";
        }
    }

    private final class RegionTarget implements Target {

        private final Location location;

        private RegionTarget(Location location) {
            if (location.getWorld() == null) throw new IllegalArgumentException("Location has no world");
            this.location = location;
        }

        @Override
        public boolean isOwned() {
            return server.isOwnedByCurrentRegion(location);
        }

        @Override
        public ScheduledTask schedule(Consumer<ScheduledTask> task, Runnable retired, long delay, long period) {
            return period > 0
                    ? server.getRegionScheduler().runAtFixedRate(plugin, location, task, delay, period)
                    : server.getRegionScheduler().runDelayed(plugin, location, task, delay);
        }

        @Override
        public String toString() {
            return "the region at " + location.getWorld().getName() + " " + location.getBlockX() + ", " + location.getBlockY() + ", " + location.getBlockZ();
        }
    }

    private final class EntityTarget implements Target {

        private final Entity entity;

        private EntityTarget(Entity entity) {
            this.entity = entity;
        }

        @Override
        public boolean isOwned() {
            return server.isOwnedByCurrentRegion(entity);
        }

        @Override
        public @Nullable ScheduledTask schedule(Consumer<ScheduledTask> task, Runnable retired, long delay, long period) {
            if (period > 0) return entity.getScheduler().runAtFixedRate(plugin, task, retired, delay, period);

            ScheduledTask scheduled = entity.getScheduler().runDelayed(plugin, task, retired, delay);
            return scheduled != null ? scheduled : server.getGlobalRegionScheduler().runDelayed(plugin, task, delay);
        }

        @Override
        public String toString() {
            return "the entity " + entity.getType();
        }
    }
}

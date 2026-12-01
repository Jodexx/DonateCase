package com.jodexindustries.donatecase.spigot.folia;

import com.jodexindustries.donatecase.api.addon.Addon;
import com.jodexindustries.donatecase.api.scheduler.SchedulerTask;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.jetbrains.annotations.Nullable;

import java.util.Set;
import java.util.function.Consumer;

final class FoliaSchedulerTask implements SchedulerTask {

    private final Addon owner;
    private final boolean sync;
    private final boolean repeating;
    private final Consumer<SchedulerTask> task;
    private final Set<FoliaSchedulerTask> registry;

    private volatile ScheduledTask handle;
    private volatile boolean cancelled;

    FoliaSchedulerTask(Addon owner, boolean sync, boolean repeating, Consumer<SchedulerTask> task, Set<FoliaSchedulerTask> registry) {
        this.owner = owner;
        this.sync = sync;
        this.repeating = repeating;
        this.task = task;
        this.registry = registry;
    }

    void run(ScheduledTask scheduled) {
        if (cancelled) {
            scheduled.cancel();
            return;
        }

        handle = scheduled;
        try {
            task.accept(this);
        } finally {
            if (!repeating) registry.remove(this);
        }
    }

    void bind(@Nullable ScheduledTask scheduled) {
        if (scheduled == null) {
            retire();
            return;
        }

        handle = scheduled;
        if (cancelled) scheduled.cancel();
    }

    void retire() {
        cancelled = true;
        registry.remove(this);
    }

    @Override
    public void cancel() {
        cancelled = true;
        registry.remove(this);

        ScheduledTask scheduled = handle;
        if (scheduled != null) scheduled.cancel();
    }

    @Override
    public boolean isCancelled() {
        if (cancelled) return true;

        ScheduledTask scheduled = handle;
        return scheduled != null && scheduled.isCancelled();
    }

    @Override
    public boolean isSync() {
        return sync;
    }

    @Override
    public Addon getOwner() {
        return owner;
    }
}

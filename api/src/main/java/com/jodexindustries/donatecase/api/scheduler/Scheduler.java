package com.jodexindustries.donatecase.api.scheduler;

import com.jodexindustries.donatecase.api.addon.Addon;
import com.jodexindustries.donatecase.api.data.storage.CaseLocation;
import com.jodexindustries.donatecase.api.platform.DCPlayer;
import org.jetbrains.annotations.NotNull;

import java.util.function.Consumer;

public interface Scheduler {

    SchedulerTask run(Addon addon, Runnable task);

    SchedulerTask run(Addon addon, Runnable task, long delay);

    SchedulerTask run(Addon addon, Runnable task, long delay, long period);

    void run(Addon addon, Consumer<SchedulerTask> task);

    void run(Addon addon, Consumer<SchedulerTask> task, long delay);

    void run(Addon addon, Consumer<SchedulerTask> task, long delay, long period);

    SchedulerTask async(Addon addon, Runnable task, long delay);

    SchedulerTask async(Addon addon, Runnable task, long delay, long period);

    void async(Addon addon, Consumer<SchedulerTask> task, long delay);

    void async(Addon addon, Consumer<SchedulerTask> task, long delay, long period);

    void cancel(int taskId);

    void shutdown();

    /**
     * Gets a scheduler whose synchronous tasks run on the thread that owns the given context.
     * <p>
     * On servers with regionized multithreading (Folia) a {@link CaseLocation} binds tasks to the region
     * of that location and a {@link DCPlayer} binds them to the player, so the tasks may safely touch
     * blocks and entities of that context. Platform objects (for example a Bukkit {@code Location}
     * or {@code Entity}) are accepted as well. A one-shot task bound to a player or an entity that is
     * removed before the task runs (for example the player left) is executed on the global thread instead,
     * a repeating one is cancelled.
     * <p>
     * On servers with a single main thread this scheduler itself is returned.
     *
     * @param context the location or the player the tasks belong to
     * @return the scheduler bound to the context
     * @throws IllegalArgumentException if the platform cannot resolve the context
     * @since 2.1.1.1
     */
    @NotNull
    default Scheduler context(@NotNull Object context) {
        return this;
    }

    /**
     * Executes the task on the thread of this scheduler.
     * <p>
     * The task runs immediately if the current thread already owns the context of this scheduler,
     * otherwise it is scheduled to run as soon as possible on the owning thread.
     * On servers with a single main thread the task always runs immediately in the calling thread,
     * so the caller is expected to be on the main thread there.
     *
     * @param addon the addon that owns the task
     * @param task  the task to execute
     * @see #context(Object)
     * @since 2.1.1.1
     */
    default void execute(@NotNull Addon addon, @NotNull Runnable task) {
        task.run();
    }
}

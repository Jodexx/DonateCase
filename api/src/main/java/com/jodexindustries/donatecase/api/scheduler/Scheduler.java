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

    /**
     * Cancels the task by its numeric id.
     * <p>
     * Not every platform has numeric task ids: on Folia this method throws
     * {@link UnsupportedOperationException}, cancel the {@link SchedulerTask} instead.
     *
     * @param taskId the id of the task
     * @throws UnsupportedOperationException if the platform has no numeric task ids
     */
    void cancel(int taskId);

    void shutdown();

    /**
     * Gets a scheduler whose synchronous tasks run on the thread that owns the given context.
     * <p>
     * On servers with regionized multithreading (Folia) the context binds the tasks to the thread that owns it,
     * so the tasks may safely touch blocks and entities of that context. The accepted types are:
     * <ul>
     *     <li>{@link CaseLocation} - the region of the location, its world must be loaded;</li>
     *     <li>{@link DCPlayer} - the player;</li>
     *     <li>{@code org.bukkit.Location} - the region of the location, it must have a world;</li>
     *     <li>{@code org.bukkit.entity.Entity} - the entity.</li>
     * </ul>
     * A one-shot task bound to a player or an entity that is removed before the task runs
     * (for example the player left) is executed on the global thread instead, a repeating one is cancelled.
     * <p>
     * On servers with a single main thread the context is not checked and this scheduler itself is returned.
     *
     * @param context the location or the player the tasks belong to
     * @return the scheduler bound to the context
     * @throws IllegalArgumentException if the context is of another type, the world of a {@link CaseLocation}
     *                                  is not loaded or a {@code Location} has no world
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
     * <p>
     * On Folia nothing runs once the plugin is disabled while the server is stopping, even on a thread
     * that owns the context: the shutdown thread owns every region, but the world is no longer ticked there
     * and removing an entity fails. A disabled plugin outside of a stop runs the task only on an owning thread.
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

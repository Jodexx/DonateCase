package com.jodexindustries.donatecase.spigot.animations;

import com.jodexindustries.donatecase.api.DCAPI;
import com.jodexindustries.donatecase.api.data.animation.Animation;
import com.jodexindustries.donatecase.api.manager.AnimationManager;
import com.jodexindustries.donatecase.api.scheduler.SchedulerTask;
import com.jodexindustries.donatecase.common.managers.AnimationManagerImpl;
import org.jetbrains.annotations.NotNull;

import java.util.function.Consumer;

public final class AnimationGuard {

    private AnimationGuard() {
    }

    public static @NotNull Consumer<SchedulerTask> guard(@NotNull Animation animation, @NotNull Consumer<SchedulerTask> tick) {
        return task -> {
            try {
                tick.accept(task);
            } catch (Throwable t) {
                task.cancel();
                abort(animation, t);
            }
        };
    }

    public static @NotNull Runnable guard(@NotNull Animation animation, @NotNull Runnable action) {
        return () -> {
            try {
                action.run();
            } catch (Throwable t) {
                abort(animation, t);
            }
        };
    }

    private static void abort(Animation animation, Throwable cause) {
        AnimationManager manager = DCAPI.getInstance().getAnimationManager();
        if (manager instanceof AnimationManagerImpl) {
            ((AnimationManagerImpl) manager).abort(animation.getUuid(), cause);
            return;
        }

        if (cause instanceof RuntimeException) throw (RuntimeException) cause;
        if (cause instanceof Error) throw (Error) cause;
        throw new IllegalStateException(cause);
    }
}

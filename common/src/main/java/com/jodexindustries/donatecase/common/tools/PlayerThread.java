package com.jodexindustries.donatecase.common.tools;

import com.jodexindustries.donatecase.api.platform.DCPlayer;
import com.jodexindustries.donatecase.api.platform.Platform;
import org.jetbrains.annotations.NotNull;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;

public final class PlayerThread {

    private static final long TIMEOUT_SECONDS = 3L;

    private PlayerThread() {
    }

    public static boolean isOnline(@NotNull Platform platform, @NotNull DCPlayer player) {
        DCPlayer online = platform.getPlayer(player.getName());
        return online != null && online.getHandler() == player.getHandler();
    }

    public static <T> T supplyFromAsync(@NotNull Platform platform, @NotNull DCPlayer player, @NotNull Supplier<T> supplier, T offline) {
        CompletableFuture<T> future = new CompletableFuture<>();
        platform.getScheduler().context(player).execute(platform, () -> {
            if (!isOnline(platform, player)) {
                future.complete(offline);
                return;
            }

            try {
                future.complete(supplier.get());
            } catch (Throwable t) {
                future.completeExceptionally(t);
            }
        });

        try {
            return future.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (ExecutionException e) {
            Throwable cause = e.getCause();
            if (cause instanceof RuntimeException) throw (RuntimeException) cause;
            if (cause instanceof Error) throw (Error) cause;
            throw new IllegalStateException(cause);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for the thread of " + player.getName(), e);
        } catch (TimeoutException e) {
            throw new IllegalStateException("Timed out waiting for the thread of " + player.getName(), e);
        }
    }
}

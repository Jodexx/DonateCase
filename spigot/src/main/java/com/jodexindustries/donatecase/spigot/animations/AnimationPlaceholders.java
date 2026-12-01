package com.jodexindustries.donatecase.spigot.animations;

import com.jodexindustries.donatecase.api.DCAPI;
import com.jodexindustries.donatecase.api.data.storage.CaseLocation;
import com.jodexindustries.donatecase.api.platform.DCPlayer;
import com.jodexindustries.donatecase.api.platform.Platform;
import com.jodexindustries.donatecase.api.scheduler.Scheduler;
import com.jodexindustries.donatecase.common.tools.PlayerThread;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.function.Consumer;

public final class AnimationPlaceholders {

    private AnimationPlaceholders() {
    }

    public static void apply(@NotNull Object player, @NotNull CaseLocation location, @Nullable String text, @NotNull Consumer<String> action) {
        Platform platform = DCAPI.getInstance().getPlatform();
        Scheduler scheduler = platform.getScheduler();
        scheduler.context(player).execute(platform, () -> {
            String result = online(platform, player) ? platform.getPAPI().setPlaceholders(player, text) : text;
            scheduler.context(location).execute(platform, () -> action.accept(result));
        });
    }

    private static boolean online(Platform platform, Object player) {
        if (player instanceof DCPlayer) return PlayerThread.isOnline(platform, (DCPlayer) player);
        if (player instanceof Player) return ((Player) player).isOnline();
        return true;
    }
}

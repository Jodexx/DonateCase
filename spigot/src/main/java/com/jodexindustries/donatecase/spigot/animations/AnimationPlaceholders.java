package com.jodexindustries.donatecase.spigot.animations;

import com.jodexindustries.donatecase.api.DCAPI;
import com.jodexindustries.donatecase.api.data.storage.CaseLocation;
import com.jodexindustries.donatecase.api.platform.Platform;
import com.jodexindustries.donatecase.api.scheduler.Scheduler;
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
            String result = platform.getPAPI().setPlaceholders(player, text);
            scheduler.context(location).execute(platform, () -> action.accept(result));
        });
    }
}

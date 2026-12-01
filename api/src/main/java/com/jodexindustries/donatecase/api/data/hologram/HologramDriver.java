package com.jodexindustries.donatecase.api.data.hologram;

import com.jodexindustries.donatecase.api.data.casedefinition.CaseSettings;
import com.jodexindustries.donatecase.api.data.storage.CaseLocation;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.NotNull;

/**
 * Creates and removes case holograms.
 * <p>
 * DonateCase calls the driver on the thread that owns the location of the hologram:
 * on servers with a single main thread it is the main thread, on Folia it is the thread
 * of the region that contains the case block. Calls for different locations may therefore
 * run concurrently on Folia, so the driver must keep its state thread-safe.
 * {@link #remove()} is not called by DonateCase, all holograms are removed one by one
 * with {@link #remove(CaseLocation)} in the region of each case.
 */
public interface HologramDriver {

    /**
     * Creates the hologram
     * @param block Block, where hologram will be created
     * @param hologram Case hologram
     */
    default void create(@NotNull CaseLocation block, CaseSettings.Hologram hologram) {
        if (hologram == null || !hologram.enabled()) return;

        forceCreate(block, hologram);
    }

    @ApiStatus.Internal
    void forceCreate(@NotNull CaseLocation block, @NotNull CaseSettings.Hologram hologram);

    /**
     * Removes the hologram
     * @param block Block, where hologram will be deleted
     */
    void remove(@NotNull CaseLocation block);

    /**
     * Removes all holograms
     */
    void remove();
}

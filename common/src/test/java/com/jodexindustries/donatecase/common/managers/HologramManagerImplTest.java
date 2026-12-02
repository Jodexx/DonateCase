package com.jodexindustries.donatecase.common.managers;

import com.jodexindustries.donatecase.api.data.casedefinition.CaseSettings;
import com.jodexindustries.donatecase.api.data.hologram.HologramDriver;
import com.jodexindustries.donatecase.api.data.storage.CaseLocation;
import com.jodexindustries.donatecase.api.scheduler.Scheduler;
import com.jodexindustries.donatecase.common.DonateCase;
import com.jodexindustries.donatecase.common.platform.BackendPlatform;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class HologramManagerImplTest {

    private final List<Runnable> pending = new ArrayList<>();
    private final List<Object> contexts = new ArrayList<>();

    private Scheduler scheduler;
    private HologramDriver first;
    private HologramDriver second;
    private CaseSettings.Hologram hologram;
    private HologramManagerImpl manager;

    @BeforeEach
    void setUp() {
        DonateCase api = mock(DonateCase.class);
        BackendPlatform platform = mock(BackendPlatform.class);
        scheduler = mock(Scheduler.class);
        first = mock(HologramDriver.class);
        second = mock(HologramDriver.class);
        hologram = mock(CaseSettings.Hologram.class);

        when(api.getPlatform()).thenReturn(platform);
        when(platform.getScheduler()).thenReturn(scheduler);
        when(platform.getLogger()).thenReturn(Logger.getLogger("HologramManagerImplTest"));
        when(scheduler.context(any())).thenAnswer(invocation -> {
            Object context = invocation.getArgument(0);
            if (context instanceof CaseLocation && "unloaded".equals(((CaseLocation) context).world()))
                throw new IllegalArgumentException("World unloaded is not loaded");
            contexts.add(context);
            return scheduler;
        });
        doAnswer(invocation -> pending.add(invocation.getArgument(1))).when(scheduler).execute(any(), any());

        manager = new HologramManagerImpl(api);
        manager.get().put("first", first);
        manager.get().put("second", second);
        manager.set("first");
    }

    private void runPending() {
        List<Runnable> tasks = new ArrayList<>(pending);
        pending.clear();
        tasks.forEach(Runnable::run);
    }

    @Test
    void driverIsCalledInTheContextOfTheCase() {
        CaseLocation location = new CaseLocation("world", 1, 2, 3);

        manager.forceCreate(location, hologram);

        verify(first, never()).forceCreate(any(), any());
        assertEquals(1, contexts.size());
        assertEquals(location, contexts.get(0));

        runPending();

        verify(first).forceCreate(location, hologram);
    }

    @Test
    void removeAllUsesTheDriverThatCreatedTheHologram() {
        CaseLocation location = new CaseLocation("world", 1, 2, 3);
        manager.forceCreate(location, hologram);
        runPending();

        manager.set("second");
        manager.remove();
        runPending();

        verify(first).remove(location);
        verify(second, never()).remove(any(CaseLocation.class));
        verify(first, never()).remove();
        verify(second, never()).remove();
    }

    @Test
    void removedHologramIsForgotten() {
        CaseLocation location = new CaseLocation("world", 1, 2, 3);
        manager.forceCreate(location, hologram);
        runPending();

        manager.remove(location);
        runPending();
        manager.remove();
        runPending();

        verify(first, times(1)).remove(location);
    }

    @Test
    void removeOfUnknownLocationFallsBackToCurrentDriver() {
        CaseLocation location = new CaseLocation("world", 4, 5, 6);

        manager.remove(location);
        runPending();

        verify(first).remove(location);
    }

    @Test
    void failedCreateLeavesNoEntry() {
        CaseLocation location = new CaseLocation("world", 1, 2, 3);
        doThrow(new IllegalStateException("boom")).when(first).forceCreate(any(), any());

        manager.forceCreate(location, hologram);
        runPending();
        manager.remove();
        runPending();

        verify(first, never()).remove(any(CaseLocation.class));
    }

    @Test
    void unloadedWorldIsSkipped() {
        CaseLocation location = new CaseLocation("unloaded", 1, 2, 3);

        manager.forceCreate(location, hologram);
        runPending();
        manager.remove();
        runPending();

        verify(first, never()).forceCreate(any(), any());
        verify(first, never()).remove(any(CaseLocation.class));
        assertTrue(pending.isEmpty());
    }

    @Test
    void noDriverDoesNothing() {
        manager.set("missing");

        manager.forceCreate(new CaseLocation("world", 1, 2, 3), hologram);

        assertTrue(contexts.isEmpty());
        verifyNoInteractions(first, second);
    }
}

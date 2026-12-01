package com.jodexindustries.donatecase.common.tools;

import com.jodexindustries.donatecase.api.platform.DCPlayer;
import com.jodexindustries.donatecase.api.platform.Platform;
import com.jodexindustries.donatecase.api.scheduler.Scheduler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class PlayerThreadTest {

    private Platform platform;
    private Scheduler scheduler;
    private DCPlayer player;
    private final Object handle = new Object();

    @BeforeEach
    void setUp() {
        platform = mock(Platform.class);
        scheduler = mock(Scheduler.class);
        player = mock(DCPlayer.class);

        when(platform.getScheduler()).thenReturn(scheduler);
        when(scheduler.context(any())).thenReturn(scheduler);
        when(player.getName()).thenReturn("Steve");
        when(player.getHandler()).thenReturn(handle);
    }

    private void runInline() {
        doAnswer(invocation -> {
            ((Runnable) invocation.getArgument(1)).run();
            return null;
        }).when(scheduler).execute(any(), any());
    }

    @Test
    void onlinePlayerGetsTheSuppliedValue() {
        runInline();
        when(platform.getPlayer("Steve")).thenReturn(player);

        assertEquals("online", PlayerThread.supplyFromAsync(platform, player, () -> "online", "offline"));
    }

    @Test
    void offlinePlayerGetsTheFallbackWithoutCallingTheSupplier() {
        runInline();
        when(platform.getPlayer("Steve")).thenReturn(null);
        @SuppressWarnings("unchecked")
        Supplier<String> supplier = mock(Supplier.class);

        assertEquals("offline", PlayerThread.supplyFromAsync(platform, player, supplier, "offline"));
        verify(supplier, never()).get();
    }

    @Test
    void rejoinedPlayerIsTreatedAsOffline() {
        runInline();
        DCPlayer rejoined = mock(DCPlayer.class);
        when(rejoined.getHandler()).thenReturn(new Object());
        when(platform.getPlayer("Steve")).thenReturn(rejoined);

        assertFalse(PlayerThread.isOnline(platform, player));
        assertEquals("offline", PlayerThread.supplyFromAsync(platform, player, () -> "online", "offline"));
    }

    @Test
    void supplierExceptionIsRethrown() {
        runInline();
        when(platform.getPlayer("Steve")).thenReturn(player);

        IllegalArgumentException thrown = assertThrows(IllegalArgumentException.class,
                () -> PlayerThread.supplyFromAsync(platform, player, () -> {
                    throw new IllegalArgumentException("boom");
                }, "offline"));
        assertEquals("boom", thrown.getMessage());
    }

    @Test
    void neverExecutedTaskTimesOut() {
        doNothing().when(scheduler).execute(any(), any());

        IllegalStateException thrown = assertThrows(IllegalStateException.class,
                () -> PlayerThread.supplyFromAsync(platform, player, () -> "online", "offline"));
        assertTrue(thrown.getMessage().contains("Timed out"));
    }
}

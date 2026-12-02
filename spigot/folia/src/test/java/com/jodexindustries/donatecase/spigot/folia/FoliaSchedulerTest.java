package com.jodexindustries.donatecase.spigot.folia;

import com.jodexindustries.donatecase.api.addon.Addon;
import com.jodexindustries.donatecase.api.platform.DCPlayer;
import com.jodexindustries.donatecase.api.scheduler.Scheduler;
import com.jodexindustries.donatecase.api.scheduler.SchedulerTask;
import io.papermc.paper.threadedregions.scheduler.AsyncScheduler;
import io.papermc.paper.threadedregions.scheduler.EntityScheduler;
import io.papermc.paper.threadedregions.scheduler.GlobalRegionScheduler;
import io.papermc.paper.threadedregions.scheduler.RegionScheduler;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.Location;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@SuppressWarnings("unchecked")
class FoliaSchedulerTest {

    private Plugin plugin;
    private Server server;
    private GlobalRegionScheduler global;
    private RegionScheduler region;
    private AsyncScheduler async;
    private Addon addon;
    private FoliaScheduler scheduler;

    @BeforeEach
    void setUp() {
        plugin = mock(Plugin.class);
        server = mock(Server.class);
        global = mock(GlobalRegionScheduler.class);
        region = mock(RegionScheduler.class);
        async = mock(AsyncScheduler.class);
        addon = mock(Addon.class);

        when(plugin.getServer()).thenReturn(server);
        when(plugin.isEnabled()).thenReturn(true);
        when(plugin.getLogger()).thenReturn(Logger.getLogger("FoliaSchedulerTest"));
        when(addon.getName()).thenReturn("test");
        when(server.getGlobalRegionScheduler()).thenReturn(global);
        when(server.getRegionScheduler()).thenReturn(region);
        when(server.getAsyncScheduler()).thenReturn(async);

        when(global.runDelayed(any(), any(), anyLong())).thenAnswer(invocation -> mock(ScheduledTask.class));
        when(global.runAtFixedRate(any(), any(), anyLong(), anyLong())).thenAnswer(invocation -> mock(ScheduledTask.class));

        scheduler = new FoliaScheduler(plugin);
    }

    @Test
    void runSchedulesOnGlobalRegionNextTick() {
        AtomicInteger runs = new AtomicInteger();

        SchedulerTask task = scheduler.run(addon, runs::incrementAndGet);

        Consumer<ScheduledTask> consumer = captureGlobalDelayed(1L);
        consumer.accept(mock(ScheduledTask.class));

        assertEquals(1, runs.get());
        assertTrue(task.isSync());
        assertSame(addon, task.getOwner());
        assertFalse(task.isCancelled());
    }

    @Test
    void delayBelowOneTickIsRoundedUp() {
        scheduler.run(addon, () -> {}, 0L);
        scheduler.run(addon, () -> {}, -5L);
        scheduler.run(addon, () -> {}, 7L);

        verify(global, times(2)).runDelayed(eq(plugin), any(), eq(1L));
        verify(global).runDelayed(eq(plugin), any(), eq(7L));
    }

    @Test
    void periodZeroRepeatsEveryTick() {
        scheduler.run(addon, () -> {}, 0L, 0L);

        verify(global).runAtFixedRate(eq(plugin), any(), eq(1L), eq(1L));
    }

    @Test
    void periodOneRepeatsEveryTick() {
        scheduler.run(addon, () -> {}, 3L, 1L);

        verify(global).runAtFixedRate(eq(plugin), any(), eq(3L), eq(1L));
    }

    @Test
    void negativePeriodRunsOnce() {
        scheduler.run(addon, () -> {}, 2L, -1L);

        verify(global).runDelayed(eq(plugin), any(), eq(2L));
        verify(global, never()).runAtFixedRate(any(), any(), anyLong(), anyLong());
    }

    @Test
    void asyncDelaysAreConvertedFromTicks() {
        when(async.runDelayed(any(), any(), anyLong(), any())).thenReturn(mock(ScheduledTask.class));
        when(async.runAtFixedRate(any(), any(), anyLong(), anyLong(), any())).thenReturn(mock(ScheduledTask.class));

        SchedulerTask once = scheduler.async(addon, () -> {}, 0L);
        SchedulerTask timer = scheduler.async(addon, () -> {}, 2L, 3L);

        verify(async).runDelayed(eq(plugin), any(), eq(50L), eq(TimeUnit.MILLISECONDS));
        verify(async).runAtFixedRate(eq(plugin), any(), eq(100L), eq(150L), eq(TimeUnit.MILLISECONDS));
        assertFalse(once.isSync());
        assertFalse(timer.isSync());
    }

    @Test
    void cancelBeforeStartCancelsHandleAndSkipsTask() {
        AtomicInteger runs = new AtomicInteger();
        ScheduledTask handle = mock(ScheduledTask.class);
        when(global.runDelayed(any(), any(), anyLong())).thenReturn(handle);

        SchedulerTask task = scheduler.run(addon, runs::incrementAndGet, 5L);
        task.cancel();

        verify(handle).cancel();
        assertTrue(task.isCancelled());

        ScheduledTask late = mock(ScheduledTask.class);
        captureGlobalDelayed(5L).accept(late);

        assertEquals(0, runs.get());
        verify(late).cancel();
    }

    @Test
    void cancelDuringSubmitIsAppliedOnBind() {
        ScheduledTask handle = mock(ScheduledTask.class);
        AtomicReference<SchedulerTask> self = new AtomicReference<>();
        when(global.runDelayed(any(), any(), anyLong())).thenAnswer(invocation -> {
            Consumer<ScheduledTask> consumer = invocation.getArgument(1);
            consumer.accept(mock(ScheduledTask.class));
            return handle;
        });

        scheduler.run(addon, (Consumer<SchedulerTask>) task -> {
            self.set(task);
            task.cancel();
        });

        assertTrue(self.get().isCancelled());
        verify(handle).cancel();
    }

    @Test
    void consumerReceivesItsOwnTaskAndCanCancelRepeating() {
        ScheduledTask handle = mock(ScheduledTask.class);
        when(global.runAtFixedRate(any(), any(), anyLong(), anyLong())).thenReturn(handle);
        AtomicInteger runs = new AtomicInteger();

        scheduler.run(addon, task -> {
            if (runs.incrementAndGet() == 2) task.cancel();
        }, 0L, 1L);

        Consumer<ScheduledTask> consumer = captureGlobalFixedRate();
        consumer.accept(handle);
        consumer.accept(handle);

        assertEquals(2, runs.get());
        verify(handle).cancel();
    }

    @Test
    void oneShotEntityTaskFallsBackToGlobalWhenEntityIsAlreadyRetired() {
        EntityScheduler entityScheduler = mock(EntityScheduler.class);
        Entity entity = mock(Entity.class);
        when(entity.getScheduler()).thenReturn(entityScheduler);
        when(entityScheduler.runDelayed(any(), any(), any(), anyLong())).thenReturn(null);
        AtomicInteger runs = new AtomicInteger();

        SchedulerTask task = scheduler.context(entity).run(addon, runs::incrementAndGet, 4L);

        captureGlobalDelayed(4L).accept(mock(ScheduledTask.class));
        assertEquals(1, runs.get());
        assertFalse(task.isCancelled());
    }

    @Test
    void oneShotEntityTaskFallsBackToGlobalWhenEntityRetiresLater() {
        EntityScheduler entityScheduler = mock(EntityScheduler.class);
        Entity entity = mock(Entity.class);
        ScheduledTask handle = mock(ScheduledTask.class);
        when(entity.getScheduler()).thenReturn(entityScheduler);
        when(entityScheduler.runDelayed(any(), any(), any(), anyLong())).thenReturn(handle);
        when(global.run(any(), any())).thenReturn(mock(ScheduledTask.class));
        AtomicInteger runs = new AtomicInteger();

        scheduler.context(entity).run(addon, runs::incrementAndGet, 3L);

        ArgumentCaptor<Runnable> retired = ArgumentCaptor.forClass(Runnable.class);
        verify(entityScheduler).runDelayed(eq(plugin), any(), retired.capture(), eq(3L));
        retired.getValue().run();

        ArgumentCaptor<Consumer<ScheduledTask>> fallback = ArgumentCaptor.forClass(Consumer.class);
        verify(global).run(eq(plugin), fallback.capture());
        fallback.getValue().accept(mock(ScheduledTask.class));
        assertEquals(1, runs.get());
    }

    @Test
    void repeatingEntityTaskIsCancelledWhenEntityRetires() {
        EntityScheduler entityScheduler = mock(EntityScheduler.class);
        Entity entity = mock(Entity.class);
        ScheduledTask handle = mock(ScheduledTask.class);
        when(entity.getScheduler()).thenReturn(entityScheduler);
        when(entityScheduler.runAtFixedRate(any(), any(), any(), anyLong(), anyLong())).thenReturn(handle);

        SchedulerTask task = scheduler.context(entity).run(addon, () -> fail("must not run"), 1L, 5L);

        ArgumentCaptor<Runnable> retired = ArgumentCaptor.forClass(Runnable.class);
        verify(entityScheduler).runAtFixedRate(eq(plugin), any(), retired.capture(), eq(1L), eq(5L));
        retired.getValue().run();

        assertTrue(task.isCancelled());

        scheduler.shutdown();
        verify(handle, never()).cancel();
        verify(global, never()).run(any(), any());
    }

    @Test
    void repeatingEntityTaskIsCancelledWhenEntityIsAlreadyRetired() {
        EntityScheduler entityScheduler = mock(EntityScheduler.class);
        Entity entity = mock(Entity.class);
        when(entity.getScheduler()).thenReturn(entityScheduler);
        when(entityScheduler.runAtFixedRate(any(), any(), any(), anyLong(), anyLong())).thenReturn(null);

        SchedulerTask task = scheduler.context(entity).run(addon, () -> fail("must not run"), 1L, 1L);

        assertTrue(task.isCancelled());
    }

    @Test
    void playerContextUsesItsEntityScheduler() {
        EntityScheduler entityScheduler = mock(EntityScheduler.class);
        Entity entity = mock(Entity.class);
        DCPlayer player = mock(DCPlayer.class);
        when(player.getHandler()).thenReturn(entity);
        when(entity.getScheduler()).thenReturn(entityScheduler);
        when(entityScheduler.runAtFixedRate(any(), any(), any(), anyLong(), anyLong())).thenReturn(mock(ScheduledTask.class));

        scheduler.context(player).run(addon, () -> {}, 0L, 0L);

        verify(entityScheduler).runAtFixedRate(eq(plugin), any(), any(), eq(1L), eq(1L));
    }

    @Test
    void locationContextUsesRegionScheduler() {
        World world = mock(World.class);
        Location location = new Location(world, 1, 2, 3);
        when(region.runDelayed(any(), any(Location.class), any(), anyLong())).thenReturn(mock(ScheduledTask.class));

        scheduler.context(location).run(addon, () -> {});

        verify(region).runDelayed(eq(plugin), eq(location), any(), eq(1L));
    }

    @Test
    void unsupportedContextIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> scheduler.context("world"));
        assertThrows(IllegalArgumentException.class, () -> scheduler.context(new Location(null, 0, 0, 0)));
    }

    @Test
    void shutdownCancelsLiveTasksOnly() {
        World world = mock(World.class);
        ScheduledTask repeating = mock(ScheduledTask.class);
        ScheduledTask finished = mock(ScheduledTask.class);
        when(region.runAtFixedRate(any(), any(Location.class), any(), anyLong(), anyLong())).thenReturn(repeating);
        when(region.runDelayed(any(), any(Location.class), any(), anyLong())).thenReturn(finished);

        Scheduler bound = scheduler.context(new Location(world, 0, 0, 0));
        SchedulerTask timer = bound.run(addon, () -> {}, 1L, 1L);
        bound.run(addon, () -> {});

        ArgumentCaptor<Consumer<ScheduledTask>> once = ArgumentCaptor.forClass(Consumer.class);
        verify(region).runDelayed(eq(plugin), any(Location.class), once.capture(), eq(1L));
        once.getValue().accept(finished);

        scheduler.shutdown();

        verify(repeating).cancel();
        verify(finished, never()).cancel();
        verify(global).cancelTasks(plugin);
        verify(async).cancelTasks(plugin);
        assertTrue(timer.isCancelled());
    }

    @Test
    void failingRepeatingTaskStaysLiveUntilCancelled() {
        ScheduledTask handle = mock(ScheduledTask.class);
        when(global.runAtFixedRate(any(), any(), anyLong(), anyLong())).thenReturn(handle);

        SchedulerTask task = scheduler.run(addon, () -> {
            throw new IllegalStateException("boom");
        }, 1L, 1L);

        Consumer<ScheduledTask> consumer = captureGlobalFixedRate();
        assertThrows(IllegalStateException.class, () -> consumer.accept(handle));
        assertFalse(task.isCancelled());

        scheduler.shutdown();
        verify(handle).cancel();
    }

    @Test
    void failedSubmitIsNotTracked() {
        when(global.runDelayed(any(), any(), anyLong())).thenThrow(new IllegalStateException("disabled"));

        assertThrows(IllegalStateException.class, () -> scheduler.run(addon, () -> {}));

        scheduler.shutdown();
    }

    @Test
    void executeRunsImmediatelyOnOwningThread() {
        when(server.isGlobalTickThread()).thenReturn(true);
        AtomicInteger runs = new AtomicInteger();

        scheduler.execute(addon, runs::incrementAndGet);

        assertEquals(1, runs.get());
        verify(global, never()).runDelayed(any(), any(), anyLong());
    }

    @Test
    void executeSchedulesFromForeignThread() {
        AtomicInteger runs = new AtomicInteger();

        scheduler.execute(addon, runs::incrementAndGet);

        assertEquals(0, runs.get());
        captureGlobalDelayed(1L).accept(mock(ScheduledTask.class));
        assertEquals(1, runs.get());
    }

    @Test
    void executeIsSkippedWhenPluginIsDisabled() {
        when(plugin.isEnabled()).thenReturn(false);

        scheduler.execute(addon, () -> fail("must not run"));

        verify(global, never()).runDelayed(any(), any(), anyLong());
    }

    @Test
    void executeIsSkippedWhileServerIsStopping() {
        when(plugin.isEnabled()).thenReturn(false);
        when(server.isStopping()).thenReturn(true);
        when(server.isGlobalTickThread()).thenReturn(true);

        scheduler.execute(addon, () -> fail("must not run"));

        verify(global, never()).runDelayed(any(), any(), anyLong());
    }

    @Test
    void cancelByIdIsUnsupported() {
        assertThrows(UnsupportedOperationException.class, () -> scheduler.cancel(1));
    }

    private Consumer<ScheduledTask> captureGlobalDelayed(long delay) {
        ArgumentCaptor<Consumer<ScheduledTask>> captor = ArgumentCaptor.forClass(Consumer.class);
        verify(global).runDelayed(eq(plugin), captor.capture(), eq(delay));
        return captor.getValue();
    }

    private Consumer<ScheduledTask> captureGlobalFixedRate() {
        ArgumentCaptor<Consumer<ScheduledTask>> captor = ArgumentCaptor.forClass(Consumer.class);
        verify(global).runAtFixedRate(eq(plugin), captor.capture(), anyLong(), anyLong());
        return captor.getValue();
    }
}

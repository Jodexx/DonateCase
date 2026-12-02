package com.jodexindustries.donatecase.common.managers;

import com.jodexindustries.donatecase.api.data.ActiveCase;
import com.jodexindustries.donatecase.api.data.casedefinition.CaseDefinition;
import com.jodexindustries.donatecase.api.data.storage.CaseLocation;
import com.jodexindustries.donatecase.common.managers.CaseManagerImpl;
import com.jodexindustries.donatecase.common.DonateCase;
import com.jodexindustries.donatecase.common.platform.BackendPlatform;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AnimationManagerImplTest {

    private final CaseLocation block = new CaseLocation("world", 1, 2, 3);

    private DonateCase api;
    private AnimationManagerImpl manager;

    @BeforeEach
    void setUp() {
        api = mock(DonateCase.class);
        BackendPlatform platform = mock(BackendPlatform.class);
        when(platform.getLogger()).thenReturn(Logger.getLogger("AnimationManagerImplTest"));
        when(api.getPlatform()).thenReturn(platform);
        when(api.getCaseManager()).thenReturn(mock(CaseManagerImpl.class));
        manager = new AnimationManagerImpl(api);
    }

    private ActiveCase activeCase(boolean locked) {
        ActiveCase activeCase = new ActiveCase(UUID.randomUUID(), block, null, null, null, null);
        activeCase.locked(locked);
        return activeCase;
    }

    @Test
    void lockedCaseIsReservedByOnlyOneOfConcurrentStarts() throws Exception {
        int threads = 16;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch go = new CountDownLatch(1);
        AtomicInteger reserved = new AtomicInteger();
        List<Future<?>> futures = new ArrayList<>();

        try {
            for (int i = 0; i < threads; i++) {
                futures.add(executor.submit(() -> {
                    ActiveCase activeCase = activeCase(true);
                    ready.countDown();
                    go.await();
                    if (manager.reserve(block, activeCase)) reserved.incrementAndGet();
                    return null;
                }));
            }

            assertTrue(ready.await(5, TimeUnit.SECONDS));
            go.countDown();
            for (Future<?> future : futures) future.get(5, TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
        }

        assertEquals(1, reserved.get());
        assertEquals(1, manager.activeCases.size());
        assertEquals(1, manager.activeCasesByBlock.get(block).size());
    }

    @Test
    void lockedReservationBlocksTheNextStart() {
        assertTrue(manager.reserve(block, activeCase(true)));
        assertFalse(manager.reserve(block, activeCase(false)));
    }

    @Test
    void unlockedCasesShareTheBlock() {
        assertTrue(manager.reserve(block, activeCase(false)));
        assertTrue(manager.reserve(block, activeCase(false)));
        assertEquals(2, manager.activeCasesByBlock.get(block).size());
    }

    @Test
    void releaseByForeignUuidKeepsTheOwnReservation() {
        ActiveCase own = activeCase(true);
        assertTrue(manager.reserve(block, own));

        manager.release(block, UUID.randomUUID());

        assertSame(own, manager.activeCases.get(own.uuid()));
        assertEquals(List.of(own.uuid()), manager.activeCasesByBlock.get(block));
        assertFalse(manager.reserve(block, activeCase(false)));
    }

    @Test
    void releaseRemovesOnlyTheGivenUuid() {
        ActiveCase first = activeCase(false);
        ActiveCase second = activeCase(false);
        manager.reserve(block, first);
        manager.reserve(block, second);

        manager.release(block, first.uuid());

        assertNull(manager.activeCases.get(first.uuid()));
        assertSame(second, manager.activeCases.get(second.uuid()));
        assertEquals(List.of(second.uuid()), manager.activeCasesByBlock.get(block));

        manager.release(block, second.uuid());

        assertTrue(manager.activeCases.isEmpty());
        assertNull(manager.activeCasesByBlock.get(block));
    }

    private ActiveCase activeCaseWithDefinition() {
        ActiveCase activeCase = new ActiveCase(UUID.randomUUID(), block, null, null, mock(CaseDefinition.class, RETURNS_DEEP_STUBS), null);
        activeCase.locked(true);
        return activeCase;
    }

    @Test
    void abortReleasesTheCaseEvenWhenEndingFails() {
        ActiveCase activeCase = activeCase(true);
        assertTrue(manager.reserve(block, activeCase));

        manager.abort(activeCase.uuid(), new IllegalStateException("tick failed"));

        assertTrue(manager.activeCases.isEmpty());
        assertNull(manager.activeCasesByBlock.get(block));
        assertTrue(manager.reserve(block, activeCase(true)));
    }

    @Test
    void abortGivesThePrizeOnlyIfTheAnimationHasNotYet() {
        ActiveCase activeCase = activeCaseWithDefinition();
        manager.reserve(block, activeCase);

        manager.preEnd(activeCase.uuid());
        manager.abort(activeCase.uuid(), new IllegalStateException("tick failed"));

        verify(api.getCaseManager(), times(1)).getByType(any());
    }

    @Test
    void abortGivesThePrizeWhenTheAnimationFailedBeforeIt() {
        ActiveCase activeCase = activeCaseWithDefinition();
        manager.reserve(block, activeCase);

        manager.abort(activeCase.uuid(), new IllegalStateException("tick failed"));

        verify(api.getCaseManager(), times(1)).getByType(any());
    }

    @Test
    void abortOfAFinishedAnimationDoesNothing() {
        manager.abort(UUID.randomUUID(), new IllegalStateException("late failure"));

        verify(api.getCaseManager(), never()).getByType(any());
        assertTrue(manager.activeCases.isEmpty());
    }
}

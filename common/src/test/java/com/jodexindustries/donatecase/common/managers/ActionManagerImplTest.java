package com.jodexindustries.donatecase.common.managers;

import com.jodexindustries.donatecase.api.DCAPI;
import com.jodexindustries.donatecase.api.data.action.ActionExecutor;
import com.jodexindustries.donatecase.api.data.action.CaseAction;
import com.jodexindustries.donatecase.api.platform.DCPlayer;
import com.jodexindustries.donatecase.api.platform.Platform;
import com.jodexindustries.donatecase.api.scheduler.Scheduler;
import com.jodexindustries.donatecase.api.tools.PAPI;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Collections;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ActionManagerImplTest {

    private static final String ACTION = "[test] give %player_name% key";

    private Platform platform;
    private PAPI papi;
    private ActionExecutor executor;
    private DCPlayer player;
    private ActionManagerImpl manager;

    @BeforeEach
    void setUp() {
        DCAPI api = mock(DCAPI.class);
        platform = mock(Platform.class);
        Scheduler scheduler = mock(Scheduler.class);
        papi = mock(PAPI.class);
        executor = mock(ActionExecutor.class);
        player = player(new Object());

        when(api.getPlatform()).thenReturn(platform);
        when(platform.getScheduler()).thenReturn(scheduler);
        when(platform.getPAPI()).thenReturn(papi);
        when(scheduler.context(any())).thenReturn(scheduler);
        doAnswer(invocation -> {
            ((Runnable) invocation.getArgument(1)).run();
            return null;
        }).when(scheduler).execute(any(), any());
        doAnswer(invocation -> {
            ((Runnable) invocation.getArgument(1)).run();
            return null;
        }).when(scheduler).run(any(), any(Runnable.class), anyLong());
        when(papi.setPlaceholders(any(), anyString()))
                .thenAnswer(invocation -> ((String) invocation.getArgument(1)).replace("%player_name%", "Steve"));

        manager = new ActionManagerImpl(api);
        manager.register(CaseAction.builder().name("[test]").addon(platform).executor(executor).build());
    }

    private static DCPlayer player(Object handle) {
        DCPlayer player = mock(DCPlayer.class);
        when(player.getName()).thenReturn("Steve");
        when(player.getHandler()).thenReturn(handle);
        return player;
    }

    @Test
    void onlinePlayerGetsPlaceholdersAndTheAction() throws Exception {
        when(platform.getPlayer("Steve")).thenReturn(player);

        manager.execute(player, Collections.singletonList(ACTION));

        verify(papi).setPlaceholders(player, ACTION);
        verify(executor).execute(player, "give Steve key");
    }

    @Test
    void offlinePlayerStillGetsPlaceholdersButNoPlayerBoundAction() throws Exception {
        when(platform.getPlayer("Steve")).thenReturn(null);

        manager.execute(player, Collections.singletonList(ACTION));

        verify(papi).setPlaceholders(player, ACTION);
        verify(executor).execute(null, "give Steve key");
    }

    @Test
    void rejoinedPlayerGetsTheActionsOnTheNewSession() throws Exception {
        DCPlayer rejoined = player(new Object());
        when(platform.getPlayer("Steve")).thenReturn(rejoined);

        manager.execute(player, Collections.singletonList(ACTION));

        verify(papi).setPlaceholders(rejoined, ACTION);
        verify(papi, never()).setPlaceholders(eq(player), anyString());
        verify(executor).execute(rejoined, "give Steve key");
    }

    @Test
    void consoleActionsSkipPlaceholders() throws Exception {
        manager.execute(null, Collections.singletonList(ACTION));

        verify(papi, never()).setPlaceholders(any(), anyString());
        verify(executor).execute(null, "give %player_name% key");
    }
}

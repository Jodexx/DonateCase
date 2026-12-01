package com.jodexindustries.dcphysicalkey.listener;

import com.jodexindustries.dcphysicalkey.bootstrap.MainAddon;
import com.jodexindustries.donatecase.api.DCAPI;
import com.jodexindustries.donatecase.api.addon.InternalAddonLogger;
import com.jodexindustries.donatecase.api.data.casedefinition.CaseDefinition;
import com.jodexindustries.donatecase.api.data.storage.CaseLocation;
import com.jodexindustries.donatecase.api.event.EventBus;
import com.jodexindustries.donatecase.api.event.player.OpenCaseEvent;
import com.jodexindustries.donatecase.api.event.player.PreOpenCaseEvent;
import com.jodexindustries.donatecase.api.manager.AnimationManager;
import com.jodexindustries.donatecase.api.platform.DCPlayer;
import com.jodexindustries.donatecase.api.platform.Platform;
import com.jodexindustries.donatecase.api.scheduler.DCFuture;
import com.jodexindustries.donatecase.api.scheduler.Scheduler;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.UUID;

import static com.jodexindustries.dcphysicalkey.bootstrap.MainAddon.NAMESPACED_KEY;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class EventListenerTest {

    private static final String CASE_TYPE = "default";

    private static final DCAPI api = mock(DCAPI.class);
    private static final Platform platform = mock(Platform.class);
    private static final Scheduler scheduler = mock(Scheduler.class);
    private static final EventBus eventBus = mock(EventBus.class);
    private static final AnimationManager animations = mock(AnimationManager.class);

    private final CaseLocation block = new CaseLocation("world", 1, 2, 3);

    private EventListener listener;
    private DCPlayer dcPlayer;
    private Player player;
    private PlayerInventory inventory;
    private World world;
    private CaseDefinition definition;
    private ItemStack item;
    private ItemStack key;

    @BeforeAll
    static void installApi() throws Exception {
        Field instance = DCAPI.class.getDeclaredField("instance");
        instance.setAccessible(true);
        instance.set(null, api);
        when(api.getPlatform()).thenReturn(platform);
        when(api.getEventBus()).thenReturn(eventBus);
        when(api.getAnimationManager()).thenReturn(animations);
        when(platform.getScheduler()).thenReturn(scheduler);
    }

    @BeforeEach
    void setUp() {
        reset(scheduler, eventBus, animations);
        when(scheduler.context(any())).thenReturn(scheduler);
        doAnswer(invocation -> {
            ((Runnable) invocation.getArgument(1)).run();
            return null;
        }).when(scheduler).run(any(), any(Runnable.class));

        MainAddon addon = mock(MainAddon.class);
        when(addon.getLogger()).thenReturn(mock(InternalAddonLogger.class));
        listener = new EventListener(addon);

        player = mock(Player.class);
        inventory = mock(PlayerInventory.class);
        world = mock(World.class);
        when(player.getInventory()).thenReturn(inventory);
        when(player.getWorld()).thenReturn(world);
        when(player.getLocation()).thenReturn(mock(Location.class));
        when(player.isOnline()).thenReturn(true);
        when(inventory.addItem(any())).thenReturn(new HashMap<>());

        dcPlayer = mock(DCPlayer.class);
        when(dcPlayer.getHandler()).thenReturn(player);

        definition = mock(CaseDefinition.class, RETURNS_DEEP_STUBS);
        when(definition.settings().type()).thenReturn(CASE_TYPE);
        when(definition.settings().cooldownBeforeAnimation()).thenReturn(0);

        item = keyItem(CASE_TYPE, 3);
        key = mock(ItemStack.class);
        when(item.clone()).thenReturn(key);
        when(inventory.getContents()).thenReturn(new ItemStack[]{null, item});
    }

    private static ItemStack keyItem(String caseType, int amount) {
        ItemStack stack = mock(ItemStack.class);
        ItemMeta meta = mock(ItemMeta.class);
        PersistentDataContainer container = mock(PersistentDataContainer.class);
        when(stack.hasItemMeta()).thenReturn(true);
        when(stack.getItemMeta()).thenReturn(meta);
        when(stack.getAmount()).thenReturn(amount);
        when(meta.getPersistentDataContainer()).thenReturn(container);
        when(container.has(NAMESPACED_KEY, PersistentDataType.STRING)).thenReturn(true);
        when(container.get(NAMESPACED_KEY, PersistentDataType.STRING)).thenReturn(caseType);
        return stack;
    }

    private PreOpenCaseEvent open() {
        PreOpenCaseEvent event = new PreOpenCaseEvent(dcPlayer, definition, block);
        listener.onCaseInteract(event);
        return event;
    }

    private void startReturns(UUID uuid) {
        when(animations.start(any(), any(), any(), anyBoolean(), anyInt())).thenReturn(DCFuture.completedFuture(uuid));
    }

    @Test
    void successfulStartTakesOneKeyAndGivesNothingBack() {
        startReturns(UUID.randomUUID());

        PreOpenCaseEvent event = open();

        assertTrue(event.cancelled());
        verify(item).setAmount(2);
        verify(key).setAmount(1);
        verify(animations).start(dcPlayer, block, definition, true, 0);
        verify(inventory, never()).addItem(any());
        verify(world, never()).dropItem(any(), any());
    }

    @Test
    void failedStartGivesTheKeyBack() {
        startReturns(null);

        open();

        verify(item).setAmount(2);
        verify(inventory).addItem(key);
        verify(world, never()).dropItem(any(), any());
    }

    @Test
    void failedStartWithFullInventoryDropsTheKeyAtThePlayer() {
        startReturns(null);
        HashMap<Integer, ItemStack> left = new HashMap<>();
        left.put(0, key);
        when(inventory.addItem(key)).thenReturn(left);

        open();

        verify(inventory).addItem(key);
        verify(world).dropItem(player.getLocation(), key);
    }

    @Test
    void cancelledOpenCaseEventGivesTheKeyBackWithoutStarting() {
        doAnswer(invocation -> {
            Object event = invocation.getArgument(0);
            if (event instanceof OpenCaseEvent) ((OpenCaseEvent) event).cancelled(true);
            return null;
        }).when(eventBus).post(any());

        open();

        verify(animations, never()).start(any(), any(), any(), anyBoolean(), anyInt());
        verify(inventory).addItem(key);
    }

    @Test
    void failedStartForAPlayerWhoLeftGivesNothing() {
        startReturns(null);
        when(player.isOnline()).thenReturn(false);

        open();

        verify(item).setAmount(2);
        verify(inventory, never()).addItem(any());
        verify(world, never()).dropItem(any(), any());
    }

    @Test
    void vetoedPreOpenCaseEventTakesNoKey() {
        PreOpenCaseEvent event = new PreOpenCaseEvent(dcPlayer, definition, block);
        event.cancelled(true);

        listener.onCaseInteract(event);

        verify(item, never()).setAmount(anyInt());
        verify(animations, never()).start(any(), any(), any(), anyBoolean(), anyInt());
    }

    @Test
    void keyOfAnotherCaseIsIgnored() {
        ItemStack other = keyItem("another", 1);
        when(inventory.getContents()).thenReturn(new ItemStack[]{other});

        PreOpenCaseEvent event = open();

        assertFalse(event.cancelled());
        verify(other, never()).setAmount(anyInt());
        verify(animations, never()).start(any(), any(), any(), anyBoolean(), anyInt());
    }

    @Test
    void onlyOneKeyIsTakenWhenSeveralStacksMatch() {
        startReturns(UUID.randomUUID());
        ItemStack second = keyItem(CASE_TYPE, 5);
        when(inventory.getContents()).thenReturn(new ItemStack[]{item, second});

        open();

        verify(item).setAmount(2);
        verify(second, never()).setAmount(anyInt());
        verify(animations, times(1)).start(any(), any(), any(), anyBoolean(), anyInt());
    }
}

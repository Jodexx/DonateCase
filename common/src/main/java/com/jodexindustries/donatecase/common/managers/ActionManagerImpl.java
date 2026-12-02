package com.jodexindustries.donatecase.common.managers;

import com.jodexindustries.donatecase.common.actions.*;
import com.jodexindustries.donatecase.api.DCAPI;
import com.jodexindustries.donatecase.api.data.action.ActionException;
import com.jodexindustries.donatecase.api.data.action.CaseAction;
import com.jodexindustries.donatecase.api.manager.ActionManager;
import com.jodexindustries.donatecase.api.platform.DCPlayer;
import com.jodexindustries.donatecase.api.platform.Platform;
import com.jodexindustries.donatecase.api.scheduler.Scheduler;
import com.jodexindustries.donatecase.api.tools.DCTools;
import com.jodexindustries.donatecase.common.tools.PlayerThread;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

public class ActionManagerImpl implements ActionManager {

    public final Map<String, CaseAction> registeredActions = new ConcurrentHashMap<>();

    private final DCAPI api;
    private final Platform platform;

    public ActionManagerImpl(DCAPI api) {
        this.api = api;
        this.platform = api.getPlatform();

        List<? extends CaseAction> defaultActions = Arrays.asList(
                CaseAction.builder()
                        .name("[message]")
                        .addon(platform)
                        .executor(new MessageActionExecutorImpl())
                        .description("Sends a message in the player's chat")
                        .build(),
                CaseAction.builder()
                        .name("[broadcast]")
                        .addon(platform)
                        .executor(new BroadcastActionExecutorImpl())
                        .description("Sends a broadcast to the players")
                        .build(),
                CaseAction.builder()
                        .name("[command]")
                        .addon(platform)
                        .executor(new CommandActionExecutorImpl())
                        .description("Sends a command to the console")
                        .build(),
                CaseAction.builder()
                        .name("[title]")
                        .addon(platform)
                        .executor(new TitleActionExecutorImpl())
                        .description("Sends a title to the player")
                        .build(),
                CaseAction.builder()
                        .name("[sound]")
                        .addon(platform)
                        .executor(new SoundActionExecutorImpl())
                        .description("Sends a sound to the player")
                        .build(),
                CaseAction.builder()
                        .name("[broadcastsound]")
                        .addon(platform)
                        .executor(new BroadcastSoundActionExecutorImpl())
                        .description("Sends a sound to the players")
                        .build()
        );

        defaultActions.forEach(this::register);
    }

    @Override
    public void register(CaseAction action) throws ActionException {
        if(isRegistered(action.name())) throw new ActionException("Action with name " + action.name() + " already registered!");

        registeredActions.put(action.name(), action);
    }

    @Override
    public void unregister(@NotNull String name) throws ActionException {
        if (!isRegistered(name)) throw new ActionException("Action with name " + name + " already unregistered!");

        registeredActions.remove(name);
    }

    @Override
    public void unregister() {
        List<String> list = new ArrayList<>(registeredActions.keySet());
        list.forEach(this::unregister);
    }

    @Override
    public @NotNull Map<String, CaseAction> getMap() {
        return registeredActions;
    }

    @Override
    public void execute(@Nullable DCPlayer player, @NotNull String action, int cooldown) {
        Optional<String> temp = getByStart(action);
        if(!temp.isPresent()) return;

        String context = action.replace(temp.get(), "").trim();

        Optional<CaseAction> caseAction = get(temp.get());
        if(!caseAction.isPresent()) return;

        Scheduler scheduler = player == null ? platform.getScheduler() : platform.getScheduler().context(player);
        scheduler.run(platform, () -> {
            try {
                caseAction.get().execute(player == null || PlayerThread.isOnline(platform, player) ? player : null, context);
            } catch (ActionException e) {
                platform.getLogger().log(Level.WARNING, "Error with executing action: " + context, e);
            }
        }, cooldown);
    }

    @Override
    public void execute(@Nullable DCPlayer player, @NotNull List<String> actions) {
        if (player == null) {
            executeAll(null, null, actions);
            return;
        }

        execute(player, actions, true);
    }

    private void execute(@NotNull DCPlayer player, @NotNull List<String> actions, boolean followRejoin) {
        platform.getScheduler().context(player).execute(platform, () -> {
            if (PlayerThread.isOnline(platform, player)) {
                executeAll(player, player, actions);
                return;
            }

            DCPlayer rejoined = followRejoin ? platform.getPlayer(player.getName()) : null;
            if (rejoined != null) {
                execute(rejoined, actions, false);
            } else {
                executeAll(null, player, actions);
            }
        });
    }

    private void executeAll(@Nullable DCPlayer player, @Nullable DCPlayer placeholders, @NotNull List<String> actions) {
        for (String action : actions) {

            if(placeholders != null) action = DCTools.rc(api.getPlatform().getPAPI().setPlaceholders(placeholders, action));
            int cooldown = DCTools.extractCooldown(action);
            action = action.replaceFirst("\\[cooldown:(.*?)]", "");

            execute(player, action, cooldown);
        }
    }
}
package com.jodexindustries.dcphysicalkey.listener;

import com.jodexindustries.dcphysicalkey.bootstrap.MainAddon;
import com.jodexindustries.donatecase.api.DCAPI;
import com.jodexindustries.donatecase.api.data.casedefinition.CaseDefinition;
import com.jodexindustries.donatecase.api.data.storage.CaseLocation;
import com.jodexindustries.donatecase.api.event.Subscriber;
import com.jodexindustries.donatecase.api.event.player.OpenCaseEvent;
import com.jodexindustries.donatecase.api.event.player.PreOpenCaseEvent;
import com.jodexindustries.donatecase.api.event.plugin.DonateCaseReloadEvent;
import com.jodexindustries.donatecase.api.platform.DCPlayer;
import net.kyori.event.PostOrders;
import net.kyori.event.method.annotation.PostOrder;
import net.kyori.event.method.annotation.Subscribe;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import static com.jodexindustries.dcphysicalkey.bootstrap.MainAddon.NAMESPACED_KEY;

public class EventListener implements Listener, Subscriber {

    private final MainAddon addon;

    public EventListener(MainAddon addon) {
        this.addon = addon;
    }

    @Subscribe
    public void onReload(DonateCaseReloadEvent e) {
        if (e.type() == DonateCaseReloadEvent.Type.CONFIG) {
            addon.getConfig().load();
            addon.getItemManager().load();
        }
    }

    @Subscribe
    @PostOrder(PostOrders.LAST)
    public void onCaseInteract(PreOpenCaseEvent event) {
        if (event.cancelled()) return;

        DCPlayer dcPlayer = event.player();
        CaseDefinition definition = event.definition();

        Player player = (Player) dcPlayer.getHandler();

        for (ItemStack item : player.getInventory().getContents()) {
            if (item != null && item.hasItemMeta()) {
                ItemMeta meta = item.getItemMeta();
                if (meta == null) continue;

                PersistentDataContainer container = meta.getPersistentDataContainer();
                if (!container.has(NAMESPACED_KEY, PersistentDataType.STRING)) continue;

                String caseType = container.get(NAMESPACED_KEY, PersistentDataType.STRING);
                if (definition.settings().type().equals(caseType)) {
                    event.cancelled(true);

                    ItemStack key = item.clone();
                    key.setAmount(1);
                    item.setAmount(item.getAmount() - 1);

                    open(dcPlayer, player, event.block(), definition, key);
                    break;
                }
            }
        }
    }

    private void open(DCPlayer dcPlayer, Player player, CaseLocation block, CaseDefinition definition, ItemStack key) {
        DCAPI api = DCAPI.getInstance();

        OpenCaseEvent openEvent = new OpenCaseEvent(dcPlayer, definition, block);
        api.getEventBus().post(openEvent);

        if (openEvent.cancelled()) {
            refund(player, key);
            return;
        }

        api.getAnimationManager()
                .start(dcPlayer, block, definition, true, definition.settings().cooldownBeforeAnimation())
                .thenAcceptSync(dcPlayer, uuid -> {
                    if (uuid == null) refund(player, key);
                });
    }

    private void refund(Player player, ItemStack key) {
        if (!player.isOnline()) {
            addon.getLogger().warning("Unable to return physical key to offline player " + player.getName());
            return;
        }

        for (ItemStack left : player.getInventory().addItem(key).values()) {
            player.getWorld().dropItem(player.getLocation(), left);
        }
    }

    @EventHandler
    public void onCaseKeyPlace(BlockPlaceEvent event) {
        ItemStack item = event.getItemInHand();

        if (item.hasItemMeta()) {
            ItemMeta meta = item.getItemMeta();
            if (meta == null) return;

            PersistentDataContainer container = meta.getPersistentDataContainer();

            if (container.has(NAMESPACED_KEY, PersistentDataType.STRING)) {
                event.setCancelled(true);
            }
        }
    }
}

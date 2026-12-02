package com.jodexindustries.donatecase.spigot.tools;

import com.jodexindustries.donatecase.api.data.casedata.gui.CaseGuiWrapper;
import com.jodexindustries.donatecase.api.data.casedata.gui.CaseInventory;
import com.jodexindustries.donatecase.api.scheduler.DCFuture;
import com.jodexindustries.donatecase.spigot.BukkitBackend;
import com.jodexindustries.donatecase.api.armorstand.ArmorStandCreator;
import com.jodexindustries.donatecase.spigot.api.armorstand.EntityArmorStandCreator;
import com.jodexindustries.donatecase.spigot.api.armorstand.PacketArmorStandCreator;
import com.jodexindustries.donatecase.api.data.storage.CaseLocation;
import com.jodexindustries.donatecase.api.tools.DCTools;
import com.jodexindustries.donatecase.spigot.api.platform.BukkitInventory;
import dev.rollczi.liteskullapi.SkullAPI;
import dev.rollczi.liteskullapi.SkullData;
import dev.rollczi.liteskullapi.standard.LiteSkullBuilder;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Nullable;

import java.time.Duration;
import java.util.UUID;

public class ToolsImpl extends DCToolsBukkit {

    private static final Duration SKULL_CACHE_EXPIRE = Duration.ofHours(6);

    private final BukkitBackend backend;
    private final SkullAPI skullAPI;

    public ToolsImpl(BukkitBackend backend) {
        this.backend = backend;

        Plugin plugin = backend.getPlugin();
        this.skullAPI = LiteSkullBuilder.builder()
                .scheduler(task -> backend.getScheduler().run(backend, task))
                .logger(plugin.getLogger())
                .cacheExpireAfterWrite(SKULL_CACHE_EXPIRE)
                .build();
    }

    @Override
    public CaseInventory createInventory(CaseGuiWrapper wrapper, int size, @Nullable String title) {
        return new BukkitInventory(wrapper, size, title);
    }

    @Override
    public ArmorStandCreator createArmorStand(UUID animationId, CaseLocation location) {
        if (backend.getPacketEventsSupport() != null && backend.getPacketEventsSupport().isUsePackets()) {
            return new PacketArmorStandCreator(animationId, location);
        } else {
            return new EntityArmorStandCreator(animationId, BukkitUtils.toBukkit(location), backend.getTeleporter());
        }
    }

    @Override
    public Object loadCaseItem(String id) {
        if (id == null) return null;

        Material material = Material.getMaterial(id);

        if (material == null) {
            return DCTools.getItemFromManager(id);
        } else {
            return new ItemStack(material);
        }
    }

    @Override
    public Object createSkullFromTexture(String texture) {
        SkullData skullData = new SkullData(texture);

        return skullAPI.getSkull(skullData);
    }

    @Override
    public DCFuture<?> createSkullFromPlayer(String playerName) {
        return DCFuture.fromCompletableFuture(skullAPI.getSkull(playerName));
    }

    @Override
    public DCFuture<?> createSkullFromUuid(UUID uuid) {
        return DCFuture.fromCompletableFuture(skullAPI.getSkull(uuid));
    }
}

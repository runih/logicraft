package net.okkara.logicraft.christmas;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Mth;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.christmas.network.ChristmasThemePacket;

import java.time.LocalDate;

/**
 * The Christmas theme (gift-wrapped Storage Vaults). The Power Controller's Settings tab switches it on or off for the whole world and sets how opaque the wrapping is; it is on,
 * fully opaque, by default. It only shows on the days vanilla turns chests into presents (24-26 December). The setting is saved with the world
 * and sent to every player on login and whenever it changes.
 */
@EventBusSubscriber(modid = LogiCraftMod.MODID)
public final class ChristmasTheme extends SavedData {

    private static final String DATA_NAME = "logicraft_christmas_theme";
    /** Forces the season on for testing outside 24-26 December: {@code -Dlogicraft.christmas=true}. */
    private static final boolean FORCED = Boolean.getBoolean("logicraft.christmas");

    /** What this client last heard from the server. */
    private static boolean clientEnabled = true;
    private static int clientOpacity = 100;

    private boolean enabled = true;
    private int opacity = 100;

    private static ChristmasTheme get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(ChristmasTheme::new, ChristmasTheme::load), DATA_NAME);
    }

    private static ChristmasTheme load(CompoundTag tag, HolderLookup.Provider registries) {
        ChristmasTheme theme = new ChristmasTheme();
        theme.enabled = !tag.contains("enabled") || tag.getBoolean("enabled");
        theme.opacity = tag.contains("opacity") ? Mth.clamp(tag.getInt("opacity"), 0, 100) : 100;
        return theme;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putBoolean("enabled", enabled);
        tag.putInt("opacity", opacity);
        return tag;
    }

    public static boolean isSeason() {
        if (FORCED) {
            return true;
        }
        LocalDate today = LocalDate.now();
        return today.getMonthValue() == 12 && today.getDayOfMonth() >= 24 && today.getDayOfMonth() <= 26;
    }

    /** True when vaults should be drawn wrapped right now. */
    public static boolean active() {
        return clientEnabled && isSeason();
    }

    /** The setting as the controller's button shows it, regardless of the date. */
    public static boolean clientEnabled() {
        return clientEnabled;
    }

    /** How opaque the wrapping is, 0-100 percent. */
    public static int clientOpacity() {
        return clientOpacity;
    }

    public static void setClient(boolean enabled, int opacity) {
        clientEnabled = enabled;
        clientOpacity = Mth.clamp(opacity, 0, 100);
    }

    public static void toggle(MinecraftServer server) {
        ChristmasTheme theme = get(server);
        theme.enabled = !theme.enabled;
        theme.setDirty();
        theme.broadcast();
    }

    public static void setOpacity(MinecraftServer server, int opacity) {
        ChristmasTheme theme = get(server);
        theme.opacity = Mth.clamp(opacity, 0, 100);
        theme.setDirty();
        theme.broadcast();
    }

    private void broadcast() {
        PacketDistributor.sendToAllPlayers(new ChristmasThemePacket(enabled, opacity));
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && player.getServer() != null) {
            PacketDistributor.sendToPlayer(player, new ChristmasThemePacket(get(player.getServer()).enabled, get(player.getServer()).opacity));
        }
    }

    private ChristmasTheme() {
    }
}

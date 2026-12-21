package net.okkara.logicraft;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.ModList;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.okkara.logicraft.config.LogiCraftConfig;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Looks up the newest GitHub release once per server start and tells the log and operators about it. */
@EventBusSubscriber(modid = LogiCraftMod.MODID)
public final class UpdateChecker {

    private static final String API = "https://api.github.com/repos/runih/logicraft/releases?per_page=1";
    private static final Pattern VERSION = Pattern.compile("(\\d+)\\.(\\d+)\\.(\\d+)");

    private static volatile String latestVersion;
    private static volatile String latestUrl;

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        if (!LogiCraftConfig.CHECK_FOR_UPDATES.get()) {
            return;
        }
        Thread thread = new Thread(UpdateChecker::check, "LogiCraft-UpdateCheck");
        thread.setDaemon(true);
        thread.start();
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (latestVersion == null || !(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        var server = player.getServer();
        if (server == null || !(server.getPlayerList().isOp(player.getGameProfile())
                || server.isSingleplayerOwner(player.getGameProfile()))) {
            return;
        }
        Component link = Component.literal("[Click to download]")
                .withStyle(Style.EMPTY.withColor(0x55FFFF).withUnderlined(true)
                        .withClickEvent(new ClickEvent(ClickEvent.Action.OPEN_URL, latestUrl)));
        player.sendSystemMessage(Component.literal("[LogiCraft] ").withStyle(s -> s.withColor(0xFFAA00))
                .append(Component.literal("Update available: " + currentVersion() + " -> " + latestVersion + " ")
                        .withStyle(s -> s.withColor(0xFFFFFF)))
                .append(link));
    }

    private static void check() {
        try {
            HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
            HttpRequest request = HttpRequest.newBuilder(URI.create(API))
                    .timeout(Duration.ofSeconds(10))
                    .header("Accept", "application/vnd.github+json")
                    .build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                return;
            }
            JsonArray releases = JsonParser.parseString(response.body()).getAsJsonArray();
            if (releases.isEmpty()) {
                return;
            }
            JsonObject release = releases.get(0).getAsJsonObject();
            int[] latest = parse(release.get("tag_name").getAsString());
            int[] current = parse(currentVersion());
            if (latest == null || current == null || compare(latest, current) <= 0) {
                return;
            }
            latestVersion = latest[0] + "." + latest[1] + "." + latest[2];
            latestUrl = release.get("html_url").getAsString();
            LogiCraftMod.LOGGER.info("[LogiCraft] A new version is available: {} -> {}", currentVersion(), latestVersion);
            LogiCraftMod.LOGGER.info("[LogiCraft] Download: {}", latestUrl);
        } catch (Exception e) {
            LogiCraftMod.LOGGER.debug("[LogiCraft] Update check failed: {}", e.toString());
        }
    }

    private static String currentVersion() {
        return ModList.get().getModContainerById(LogiCraftMod.MODID)
                .map(c -> c.getModInfo().getVersion().toString()).orElse("0.0.0");
    }

    private static int[] parse(String text) {
        Matcher m = VERSION.matcher(text);
        if (!m.find()) {
            return null;
        }
        return new int[]{Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3))};
    }

    private static int compare(int[] a, int[] b) {
        for (int i = 0; i < 3; i++) {
            if (a[i] != b[i]) {
                return Integer.compare(a[i], b[i]);
            }
        }
        return 0;
    }

    private UpdateChecker() {
    }
}

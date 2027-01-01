package net.okkara.logicraft.network;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Registers every network packet. Each packet is declared as {@code playToServer} (sent by the
 * client, handled on the server) or {@code playToClient} (the opposite). To add a packet: create
 * the packet class with a {@code TYPE}, a {@code STREAM_CODEC} and a {@code handle} method, then
 * add one line to {@link #registerPayloads}.
 */
public final class LogiCraftNetworking {

    private static final String PROTOCOL_VERSION = "1";

    public static void register(IEventBus modEventBus) {
        modEventBus.addListener(LogiCraftNetworking::registerPayloads);
    }

    private static void registerPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(PROTOCOL_VERSION);
        registrar.playToServer(GogglesQueryPacket.TYPE, GogglesQueryPacket.STREAM_CODEC, GogglesQueryPacket::handle);
        registrar.playToClient(GogglesDataPacket.TYPE, GogglesDataPacket.STREAM_CODEC, GogglesDataPacket::handle);
        registrar.playToClient(RequestInventoryPacket.TYPE, RequestInventoryPacket.STREAM_CODEC, RequestInventoryPacket::handle);
        registrar.playToServer(RequestPacket.TYPE, RequestPacket.STREAM_CODEC, RequestPacket::handle);
        registrar.playToClient(PipeInfoPacket.TYPE, PipeInfoPacket.STREAM_CODEC, PipeInfoPacket::handle);
        registrar.playToServer(AdjustPriorityPacket.TYPE, AdjustPriorityPacket.STREAM_CODEC, AdjustPriorityPacket::handle);
        registrar.playToServer(SelectFabricatorRecipePacket.TYPE, SelectFabricatorRecipePacket.STREAM_CODEC, SelectFabricatorRecipePacket::handle);
        registrar.playToServer(ToggleAutocrafterLockPacket.TYPE, ToggleAutocrafterLockPacket.STREAM_CODEC, ToggleAutocrafterLockPacket::handle);
        registrar.playToServer(ToggleAutocrafterCollectPacket.TYPE, ToggleAutocrafterCollectPacket.STREAM_CODEC, ToggleAutocrafterCollectPacket::handle);
        registrar.playToServer(RotateAutocrafterLayoutPacket.TYPE, RotateAutocrafterLayoutPacket.STREAM_CODEC, RotateAutocrafterLayoutPacket::handle);
        registrar.playToServer(ChooseAutocrafterIngredientPacket.TYPE, ChooseAutocrafterIngredientPacket.STREAM_CODEC, ChooseAutocrafterIngredientPacket::handle);
        registrar.playToServer(ChooseGridIngredientPacket.TYPE, ChooseGridIngredientPacket.STREAM_CODEC, ChooseGridIngredientPacket::handle);
        registrar.playToServer(ResetAutocrafterPacket.TYPE, ResetAutocrafterPacket.STREAM_CODEC, ResetAutocrafterPacket::handle);
        registrar.playToServer(ApplyJeiRecipePacket.TYPE, ApplyJeiRecipePacket.STREAM_CODEC, ApplyJeiRecipePacket::handle);
        registrar.playToClient(NetworkRecipesPacket.TYPE, NetworkRecipesPacket.STREAM_CODEC, NetworkRecipesPacket::handle);
        registrar.playToClient(ControllerRequestsPacket.TYPE, ControllerRequestsPacket.STREAM_CODEC, ControllerRequestsPacket::handle);
        registrar.playToServer(CancelTransitPacket.TYPE, CancelTransitPacket.STREAM_CODEC, CancelTransitPacket::handle);
        registrar.playToServer(CancelPendingWantPacket.TYPE, CancelPendingWantPacket.STREAM_CODEC, CancelPendingWantPacket::handle);
        registrar.playToClient(RequestsPacket.TYPE, RequestsPacket.STREAM_CODEC, RequestsPacket::handle);
        registrar.playToClient(AvailableFluidsPacket.TYPE, AvailableFluidsPacket.STREAM_CODEC, AvailableFluidsPacket::handle);
        registrar.playToClient(CraftingContentsPacket.TYPE, CraftingContentsPacket.STREAM_CODEC, CraftingContentsPacket::handle);
        registrar.playToClient(ExtensionLinksPacket.TYPE, ExtensionLinksPacket.STREAM_CODEC, ExtensionLinksPacket::handle);
        registrar.playToServer(RequestCancelPacket.TYPE, RequestCancelPacket.STREAM_CODEC, RequestCancelPacket::handle);
        registrar.playToServer(ResetAllRequestsPacket.TYPE, ResetAllRequestsPacket.STREAM_CODEC, ResetAllRequestsPacket::handle);
        registrar.playToServer(VaultSearchPacket.TYPE, VaultSearchPacket.STREAM_CODEC, VaultSearchPacket::handle);
        registrar.playToClient(RemoteViewPacket.TYPE, RemoteViewPacket.STREAM_CODEC, RemoteViewPacket::handle);
        registrar.playToServer(RenameCardPacket.TYPE, RenameCardPacket.STREAM_CODEC, RenameCardPacket::handle);
        registrar.playToClient(MobileChestLidPacket.TYPE, MobileChestLidPacket.STREAM_CODEC, MobileChestLidPacket::handle);
        registrar.playToClient(RemoteGridPacket.TYPE, RemoteGridPacket.STREAM_CODEC, RemoteGridPacket::handle);
    }

    private LogiCraftNetworking() {
    }
}

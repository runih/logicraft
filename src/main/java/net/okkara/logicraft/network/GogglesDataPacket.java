package net.okkara.logicraft.network;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.blockentity.controller.PowerControllerBlockEntity;
import net.okkara.logicraft.blockentity.pipe.PipeBlockEntity;
import net.okkara.logicraft.client.goggles.GogglesClientState;
import net.okkara.logicraft.integration.create.CreateIntegration;
import net.okkara.logicraft.logistics.LogisticsNetwork;
import net.okkara.logicraft.logistics.LogisticsNetworkManager;

import java.util.ArrayList;
import java.util.List;

/**
 * Server -> client: a few lines of text describing whatever the goggle-wearer is looking at.
 * Generic by design (not pipe-specific) so new describable block types — a Power Controller, the
 * Create Dynamo, future blocks — just add a branch in {@link #gather}, no packet shape changes.
 */
public class GogglesDataPacket implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<GogglesDataPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(LogiCraftMod.MODID, "goggles_data"));

    public static final StreamCodec<RegistryFriendlyByteBuf, GogglesDataPacket> STREAM_CODEC =
            StreamCodec.of((buf, packet) -> packet.encode(buf), GogglesDataPacket::new);

    private final boolean valid;
    private final List<String> lines;

    private GogglesDataPacket(boolean valid, List<String> lines) {
        this.valid = valid;
        this.lines = lines;
    }

    public GogglesDataPacket(RegistryFriendlyByteBuf buf) {
        this.valid = buf.readBoolean();
        int count = buf.readVarInt();
        List<String> readLines = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            readLines.add(buf.readUtf());
        }
        this.lines = readLines;
    }

    static GogglesDataPacket gather(ServerLevel level, BlockPos pos) {
        BlockEntity blockEntity = level.getBlockEntity(pos);
        if (blockEntity == null) {
            return invalid();
        }

        if (blockEntity instanceof PipeBlockEntity) {
            return new GogglesDataPacket(true, describePipe(level, pos));
        }
        if (blockEntity instanceof PowerControllerBlockEntity controller) {
            return new GogglesDataPacket(true, describeController(controller));
        }
        return CreateIntegration.describeForGoggles(blockEntity)
                .map(lines -> new GogglesDataPacket(true, lines))
                .orElseGet(GogglesDataPacket::invalid);
    }

    private static GogglesDataPacket invalid() {
        return new GogglesDataPacket(false, List.of());
    }

    private static List<String> describePipe(ServerLevel level, BlockPos pos) {
        LogisticsNetwork network = LogisticsNetworkManager.get(level).networkAt(pos);
        if (network == null) {
            return List.of("LogiCraft pipe", "Not part of a network");
        }
        StringBuilder dirs = new StringBuilder();
        for (Direction dir : network.connectionsOf(pos)) {
            if (dirs.length() > 0) {
                dirs.append(", ");
            }
            dirs.append(dir.getName());
        }
        return List.of(
                "LogiCraft network",
                "Links: " + (dirs.length() == 0 ? "none" : dirs),
                "Network size: " + network.pipeCount() + " pipes",
                network.hasReachablePower() ? "Powered" : "Unpowered",
                "RF buffered: " + network.totalBufferedEnergy() + " / " + network.totalEnergyCapacity(),
                "Supply endpoints: " + network.supplyEndpoints().size()
                        + "  Request endpoints: " + network.requestEndpoints().size());
    }

    private static List<String> describeController(PowerControllerBlockEntity controller) {
        return List.of(
                "Power Controller",
                controller.getEnergyStored() > 0 ? "Powered" : "Unpowered",
                "RF buffered: " + controller.getEnergyStored() + " / " + controller.getCapacity());
    }

    public void encode(RegistryFriendlyByteBuf buf) {
        buf.writeBoolean(valid);
        buf.writeVarInt(lines.size());
        for (String line : lines) {
            buf.writeUtf(line);
        }
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public void handle(IPayloadContext context) {
        context.enqueueWork(() -> GogglesClientState.accept(this));
    }

    public boolean valid() {
        return valid;
    }

    public List<String> lines() {
        return lines;
    }
}

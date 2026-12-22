package net.okkara.logicraft.network;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.blockentity.pipe.PipeTransferLogic;
import net.okkara.logicraft.blockentity.pipe.PipeBlockEntity;
import net.okkara.logicraft.logistics.LogisticsNetwork;
import net.okkara.logicraft.logistics.LogisticsNetworkManager;
import net.okkara.logicraft.logistics.RemoteOrdering;
import net.okkara.logicraft.item.TabletPower;
import net.okkara.logicraft.menu.WithdrawCapableMenu;

import javax.annotation.Nullable;

/**
 * Client -> server: "withdraw up to {@code count} of this item." The server never trusts the
 * requested count or even that the item still exists in the network — it re-aggregates the
 * network's current contents itself and clamps to whatever's actually there, same as it would for
 * any other player action that could be stale by the time it arrives.
 */
public class WithdrawRequestPacket implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<WithdrawRequestPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(LogiCraftMod.MODID, "withdraw_request"));

    public static final StreamCodec<RegistryFriendlyByteBuf, WithdrawRequestPacket> STREAM_CODEC =
            StreamCodec.of((buf, packet) -> packet.encode(buf), WithdrawRequestPacket::new);

    private final BlockPos pipePos;
    private final ResourceLocation itemId;
    @Nullable
    private final CompoundTag tag;
    private final int requestedCount;

    public WithdrawRequestPacket(BlockPos pipePos, ResourceLocation itemId, @Nullable CompoundTag tag, int requestedCount) {
        this.pipePos = pipePos;
        this.itemId = itemId;
        this.tag = tag;
        this.requestedCount = requestedCount;
    }

    public WithdrawRequestPacket(RegistryFriendlyByteBuf buf) {
        this.pipePos = buf.readBlockPos();
        this.itemId = buf.readResourceLocation();
        this.tag = buf.readNbt();
        this.requestedCount = buf.readVarInt();
    }

    public void encode(RegistryFriendlyByteBuf buf) {
        buf.writeBlockPos(pipePos);
        buf.writeResourceLocation(itemId);
        buf.writeNbt(tag);
        buf.writeVarInt(requestedCount);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public void handle(IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player) || requestedCount <= 0
                    || !(player.containerMenu instanceof WithdrawCapableMenu menu) || !pipePos.equals(menu.withdrawPipePos())) {
                return;
            }
            if (!(player.level() instanceof ServerLevel serverLevel)) {
                return;
            }
            LogisticsNetwork network = LogisticsNetworkManager.get(serverLevel).networkAt(pipePos);
            if (network == null) {
                return;
            }
            Item item = BuiltInRegistries.ITEM.get(itemId);
            if (item == null) {
                return;
            }
            ItemStack template = new ItemStack(item);
            if (tag != null) {
                template.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
            }

            int available = 0;
            for (ItemStack entry : network.aggregatedInventory()) {
                if (ItemStack.isSameItemSameComponents(entry, template)) {
                    available = entry.getCount();
                    break;
                }
            }
            int toWithdraw = Math.min(requestedCount, available);
            boolean powerLimited = false;
            if (toWithdraw > 0) {
                int affordable = TabletPower.affordableItems(player);
                powerLimited = affordable < toWithdraw;
                toWithdraw = Math.min(toWithdraw, affordable);
            }
            if (toWithdraw > 0) {
                if (!network.hasPowerAt(pipePos)) {
                    player.displayClientMessage(Component.translatable("gui.logicraft.withdraw_pipe.out_of_power"), true);
                } else {
                    int withdrawn = PipeTransferLogic.tryWithdraw(template, toWithdraw, pipePos, network);
                    TabletPower.payForItems(player, withdrawn);
                    if (withdrawn == 0) {
                        player.displayClientMessage(Component.translatable("gui.logicraft.withdraw_pipe.out_of_power"), true);
                    }
                }
            }
            if (serverLevel.getBlockEntity(pipePos) instanceof PipeBlockEntity pipeBE) {
                // Whatever's still short after taking existing stock becomes this pipe's standing
                // "I want this" signal (see PipeBlockEntity#orderDeficit) — if some Autocrafter
                // elsewhere in the network is set up to produce it, this is what gets its next
                // finished craft routed specifically back here instead of wherever else the network
                // would otherwise send it.
                if (requestedCount > toWithdraw && !powerLimited) {
                    pipeBE.setPendingWant(template.copyWithCount(requestedCount));
                }
                RemoteOrdering.sendInventorySnapshot(player, pipeBE);
            }
        });
    }
}

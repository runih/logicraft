package net.okkara.logiflow.network;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.registries.ForgeRegistries;
import net.okkara.logiflow.blockentity.pipe.PipeTransferLogic;
import net.okkara.logiflow.blockentity.pipe.WithdrawPipeBlockEntity;
import net.okkara.logiflow.logistics.LogisticsNetwork;
import net.okkara.logiflow.logistics.LogisticsNetworkManager;
import net.okkara.logiflow.menu.WithdrawCapableMenu;

import javax.annotation.Nullable;
import java.util.function.Supplier;

/**
 * Client -> server: "withdraw up to {@code count} of this item." The server never trusts the
 * requested count or even that the item still exists in the network — it re-aggregates the
 * network's current contents itself and clamps to whatever's actually there, same as it would for
 * any other player action that could be stale by the time it arrives.
 */
public class WithdrawRequestPacket {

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

    public WithdrawRequestPacket(FriendlyByteBuf buf) {
        this.pipePos = buf.readBlockPos();
        this.itemId = buf.readResourceLocation();
        this.tag = buf.readNbt();
        this.requestedCount = buf.readVarInt();
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeBlockPos(pipePos);
        buf.writeResourceLocation(itemId);
        buf.writeNbt(tag);
        buf.writeVarInt(requestedCount);
    }

    public void handle(Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        context.enqueueWork(() -> {
            ServerPlayer player = context.getSender();
            if (player == null || requestedCount <= 0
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
            Item item = ForgeRegistries.ITEMS.getValue(itemId);
            if (item == null) {
                return;
            }
            ItemStack template = new ItemStack(item);
            if (tag != null) {
                template.setTag(tag);
            }

            int available = 0;
            for (ItemStack entry : network.aggregatedInventory()) {
                if (ItemStack.isSameItemSameTags(entry, template)) {
                    available = entry.getCount();
                    break;
                }
            }
            int toWithdraw = Math.min(requestedCount, available);
            if (toWithdraw > 0) {
                if (!network.hasReachablePower()) {
                    player.displayClientMessage(Component.translatable("gui.logiflow.withdraw_pipe.out_of_power"), true);
                } else {
                    int withdrawn = PipeTransferLogic.tryWithdraw(template, toWithdraw, pipePos, network);
                    if (withdrawn == 0) {
                        player.displayClientMessage(Component.translatable("gui.logiflow.withdraw_pipe.out_of_power"), true);
                    }
                }
            }
            if (serverLevel.getBlockEntity(pipePos) instanceof WithdrawPipeBlockEntity pipeBE) {
                pipeBE.sendInventorySnapshot(player);
            }
        });
        context.setPacketHandled(true);
    }
}

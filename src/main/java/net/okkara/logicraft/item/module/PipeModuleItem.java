package net.okkara.logicraft.item.module;

import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.okkara.logicraft.blockentity.storage.StorageVaultBlockEntity;
import net.okkara.logicraft.block.pipe.PipeTier;
import net.okkara.logicraft.item.SignalLink;
import net.okkara.logicraft.menu.ModuleConfigMenu;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** A card that gives a Modular Pipe one extra simultaneous behavior once slotted into it. */
public class PipeModuleItem extends Item {

    private final ModuleType type;
    @Nullable
    private final PipeTier extractorTier;

    public PipeModuleItem(Properties properties, ModuleType type) {
        this(properties, type, null);
    }

    /** An Extractor module of a specific throughput tier. */
    public PipeModuleItem(Properties properties, PipeTier extractorTier) {
        this(properties, ModuleType.EXTRACTOR, extractorTier);
    }

    private PipeModuleItem(Properties properties, ModuleType type, @Nullable PipeTier extractorTier) {
        super(properties);
        this.type = type;
        this.extractorTier = extractorTier;
    }

    public ModuleType type() {
        return type;
    }

    /** Only set on Extractor modules. */
    @Nullable
    public PipeTier extractorTier() {
        return extractorTier;
    }

    /** Right-clicking a configurable module in hand opens its settings. */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!ModuleConfig.isConfigurable(type)) {
            return InteractionResultHolder.pass(stack);
        }
        if (player instanceof ServerPlayer serverPlayer) {
            ModuleConfigMenu.open(serverPlayer, ModuleConfigMenu.Source.hand(hand));
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    /**
     * Sneak-right-clicking a Storage Vault with an empty Basic module copies each kind of item in
     * the vault into the module's filter (as many as it has slots for). Needs a Storage Card, since
     * that is what holds the items.
     */
    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        Player player = context.getPlayer();
        Level level = context.getLevel();
        if (type != ModuleType.BASIC || player == null || !player.isShiftKeyDown()
                || !(level.getBlockEntity(context.getClickedPos()) instanceof StorageVaultBlockEntity vault)) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (vault.card().isEmpty()) {
            player.displayClientMessage(Component.translatable("item.logicraft.basic_module.copy_no_card").withStyle(ChatFormatting.RED), true);
            return InteractionResult.CONSUME;
        }
        HolderLookup.Provider registries = level.registryAccess();
        if (ModuleConfig.read(stack, ModuleConfig.FILTERS, ModuleConfig.FILTER_SLOTS, registries).stream().anyMatch(filter -> !filter.isEmpty())) {
            player.displayClientMessage(Component.translatable("item.logicraft.basic_module.copy_not_empty").withStyle(ChatFormatting.RED), true);
            return InteractionResult.CONSUME;
        }
        List<ItemStack> kinds = new ArrayList<>();
        IItemHandler contents = vault.itemHandler();
        for (int slot = 0; slot < contents.getSlots(); slot++) {
            ItemStack inSlot = contents.getStackInSlot(slot);
            if (!inSlot.isEmpty() && kinds.stream().noneMatch(kind -> ItemStack.isSameItemSameComponents(kind, inSlot))) {
                kinds.add(inSlot.copyWithCount(1));
            }
        }
        if (kinds.isEmpty()) {
            player.displayClientMessage(Component.translatable("item.logicraft.basic_module.copy_empty_vault").withStyle(ChatFormatting.RED), true);
            return InteractionResult.CONSUME;
        }
        ItemStackHandler filters = ModuleConfig.handler(stack, ModuleConfig.FILTERS, ModuleConfig.FILTER_SLOTS, registries, () -> { });
        int copied = Math.min(kinds.size(), ModuleConfig.FILTER_SLOTS);
        for (int i = 0; i < copied; i++) {
            filters.setStackInSlot(i, kinds.get(i));
        }
        player.displayClientMessage(kinds.size() > copied
                ? Component.translatable("item.logicraft.basic_module.copy_partial", copied, kinds.size())
                : Component.translatable("item.logicraft.basic_module.copy_done", copied), true);
        return InteractionResult.CONSUME;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        if (extractorTier != null) {
            tooltip.add(extractorTier.rateTooltip());
        }
        if (ModuleConfig.isConfigurable(type)) {
            tooltip.add(Component.translatable("item.logicraft.module.configure_hint").withStyle(ChatFormatting.DARK_GRAY));
        }
        if (type == ModuleType.BASIC) {
            tooltip.add(Component.translatable("item.logicraft.basic_module.copy_hint").withStyle(ChatFormatting.DARK_GRAY));
        }
        if (type == ModuleType.REDSTONE && context.registries() != null) {
            UUID channel = ModuleConfig.getUuid(stack, RedstoneModuleConfig.CHANNEL);
            if (channel != null) {
                tooltip.add(Component.translatable("item.logicraft.redstone_module.channel", SignalLink.shortId(channel)).withStyle(ChatFormatting.RED));
            }
        }
        if (type == ModuleType.POWER) {
            if (context.registries() != null) {
                tooltip.add(Component.translatable("tooltip.logicraft.power_module_rate", ModuleConfig.powerRate(stack, context.registries()))
                        .withStyle(ChatFormatting.AQUA));
            }
            UUID link = PowerLink.get(stack);
            tooltip.add(link == null
                    ? Component.translatable("item.logicraft.power_module.unlinked").withStyle(ChatFormatting.GRAY)
                    : Component.translatable("item.logicraft.power_module.linked", PowerLink.shortId(link)).withStyle(ChatFormatting.GOLD));
        }
    }
}

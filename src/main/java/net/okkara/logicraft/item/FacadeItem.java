package net.okkara.logicraft.item;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.okkara.logicraft.block.pipe.PipeBlock;
import net.okkara.logicraft.registry.ModItems;

import javax.annotation.Nullable;
import java.util.List;

/**
 * A thin panel that covers one side of a pipe and looks like whichever block it was made from —
 * which block is stored on the stack. Applied by right-clicking a pipe side, removed with sneak +
 * empty hand; see {@link net.okkara.logicraft.logistics.FacadeHandler}.
 */
public class FacadeItem extends Item {

    /** How many facades the Facade Fabricator makes from one block. */
    public static final int YIELD = 6;

    private static final String BLOCK_KEY = "FacadeBlock";
    private static final String MODE_KEY = "FacadeMode";

    public FacadeItem(Properties properties) {
        super(properties);
    }

    /** Only plain, solid, full-size blocks: no block entities, and never another pipe. */
    public static boolean isAllowed(BlockState state) {
        Block block = state.getBlock();
        return !state.isAir() && !(block instanceof PipeBlock) && !(block instanceof EntityBlock)
                && state.getRenderShape() == net.minecraft.world.level.block.RenderShape.MODEL
                && Block.isShapeFullBlock(state.getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, net.minecraft.core.BlockPos.ZERO));
    }

    public static ItemStack of(Block block, int count) {
        return of(block, count, FacadeMode.COVER);
    }

    public static ItemStack of(Block block, int count, FacadeMode mode) {
        return of(block, count, mode, FacadeSocket.DEFAULT);
    }

    public static ItemStack of(Block block, int count, FacadeMode mode, FacadeSocket socket) {
        ItemStack stack = new ItemStack(ModItems.FACADE.get(), count);
        CompoundTag tag = new CompoundTag();
        tag.putString(BLOCK_KEY, BuiltInRegistries.BLOCK.getKey(block).toString());
        tag.putString(MODE_KEY, mode.getSerializedName());
        socket.save(tag);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return stack;
    }

    /** The block this facade imitates, or null for a stack without (or with an unknown) block. */
    @Nullable
    public static BlockState blockOf(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null || !data.contains(BLOCK_KEY)) {
            return null;
        }
        ResourceLocation id = ResourceLocation.tryParse(data.copyTag().getString(BLOCK_KEY));
        if (id == null) {
            return null;
        }
        return BuiltInRegistries.BLOCK.getOptional(id).map(Block::defaultBlockState).filter(FacadeItem::isAllowed).orElse(null);
    }

    /** How the facade attaches; stacks made before modes existed count as {@link FacadeMode#COVER}. */
    public static FacadeMode modeOf(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? FacadeMode.COVER : FacadeMode.byName(data.copyTag().getString(MODE_KEY));
    }

    public static FacadeSocket socketOf(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? FacadeSocket.DEFAULT : FacadeSocket.load(data.copyTag());
    }

    @Override
    public Component getName(ItemStack stack) {
        BlockState block = blockOf(stack);
        return block == null ? super.getName(stack)
                : Component.translatable("item.logicraft.facade.named", block.getBlock().getName());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        FacadeMode mode = FacadeItem.modeOf(stack);
        tooltip.add(mode.displayName().copy().withStyle(ChatFormatting.AQUA));
        if (mode.hasHole()) {
            FacadeSocket socket = FacadeItem.socketOf(stack);
            tooltip.add(Component.translatable("item.logicraft.facade.socket", socket.style().displayName(), socket.trimOrDefault().getName())
                    .withStyle(ChatFormatting.DARK_AQUA));
        }
        tooltip.add(Component.translatable("item.logicraft.facade.tooltip").withStyle(ChatFormatting.GRAY));
    }
}

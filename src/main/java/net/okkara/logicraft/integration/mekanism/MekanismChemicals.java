package net.okkara.logicraft.integration.mekanism;

import mekanism.api.Action;
import mekanism.api.MekanismAPI;
import mekanism.api.chemical.Chemical;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.chemical.IChemicalHandler;
import mekanism.common.capabilities.Capabilities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.okkara.logicraft.blockentity.pipe.ChemicalPort;
import net.okkara.logicraft.item.ChemicalContent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/** Bridges Mekanism's chemical handlers to {@link ChemicalPort}. Only loaded when Mekanism is present. */
public final class MekanismChemicals {

    @Nullable
    public static ChemicalPort at(Level level, BlockPos pos, Direction side) {
        IChemicalHandler handler = level.getCapability(Capabilities.CHEMICAL.block(), pos, side);
        return handler == null ? null : new Port(handler);
    }

    @Nullable
    public static ResourceLocation containedIn(ItemStack stack) {
        IChemicalHandler handler = Capabilities.CHEMICAL.getCapability(stack);
        if (handler == null) {
            return null;
        }
        for (int i = 0; i < handler.getChemicalTanks(); i++) {
            ChemicalStack inTank = handler.getChemicalInTank(i);
            if (!inTank.isEmpty()) {
                return idOf(inTank);
            }
        }
        return null;
    }

    public static List<ResourceLocation> allIds() {
        List<ResourceLocation> ids = new ArrayList<>();
        for (Chemical chemical : MekanismAPI.CHEMICAL_REGISTRY) {
            if (!chemical.isEmptyType()) {
                ids.add(MekanismAPI.CHEMICAL_REGISTRY.getKey(chemical));
            }
        }
        return ids;
    }

    public static net.minecraft.network.chat.Component name(ResourceLocation id) {
        Chemical chemical = chemical(id);
        return chemical == null ? net.minecraft.network.chat.Component.literal(id.toString()) : chemical.getTextComponent();
    }

    public static int tint(ResourceLocation id) {
        Chemical chemical = chemical(id);
        return chemical == null ? 0xFFFFFFFF : chemical.getTint() | 0xFF000000;
    }

    private static ResourceLocation idOf(ChemicalStack stack) {
        return MekanismAPI.CHEMICAL_REGISTRY.getKey(stack.getChemical());
    }

    @Nullable
    private static Chemical chemical(ResourceLocation id) {
        return MekanismAPI.CHEMICAL_REGISTRY.containsKey(id) ? MekanismAPI.CHEMICAL_REGISTRY.get(id) : null;
    }

    private record Port(IChemicalHandler handler) implements ChemicalPort {

        @Override
        public List<ChemicalContent> contents() {
            List<ChemicalContent> result = new ArrayList<>();
            for (int i = 0; i < handler.getChemicalTanks(); i++) {
                ChemicalStack inTank = handler.getChemicalInTank(i);
                if (!inTank.isEmpty()) {
                    result.add(new ChemicalContent(idOf(inTank), inTank.getAmount()));
                }
            }
            return result;
        }

        @Override
        public long insert(ChemicalContent content, boolean simulate) {
            Chemical chemical = chemical(content.id());
            if (chemical == null || content.amount() <= 0) {
                return 0;
            }
            ChemicalStack remainder = handler.insertChemical(new ChemicalStack(MekanismAPI.CHEMICAL_REGISTRY.wrapAsHolder(chemical), content.amount()), simulate ? Action.SIMULATE : Action.EXECUTE);
            return content.amount() - remainder.getAmount();
        }

        @Override
        public ChemicalContent extract(ChemicalContent content, boolean simulate) {
            Chemical chemical = chemical(content.id());
            if (chemical == null || content.amount() <= 0) {
                return content.withAmount(0);
            }
            ChemicalStack out = handler.extractChemical(new ChemicalStack(MekanismAPI.CHEMICAL_REGISTRY.wrapAsHolder(chemical), content.amount()), simulate ? Action.SIMULATE : Action.EXECUTE);
            return content.withAmount(out.getAmount());
        }
    }

    private MekanismChemicals() {
    }
}

package net.okkara.logicraft.item;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;

/** An amount of a Mekanism chemical (gas, infuse type, ...) named by registry id, so core code never touches Mekanism classes. */
public record ChemicalContent(ResourceLocation id, long amount) {

    public static final Codec<ChemicalContent> CODEC = RecordCodecBuilder.create(i -> i.group(
            ResourceLocation.CODEC.fieldOf("id").forGetter(ChemicalContent::id),
            Codec.LONG.fieldOf("amount").forGetter(ChemicalContent::amount)).apply(i, ChemicalContent::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, ChemicalContent> STREAM_CODEC = StreamCodec.composite(
            ResourceLocation.STREAM_CODEC, ChemicalContent::id,
            ByteBufCodecs.VAR_LONG, ChemicalContent::amount,
            ChemicalContent::new);

    public ChemicalContent withAmount(long newAmount) {
        return new ChemicalContent(id, newAmount);
    }
}

package net.okkara.logicraft.blockentity.pipe;

import net.okkara.logicraft.item.ChemicalContent;

import java.util.List;

/** A Mekanism chemical handler as seen by the pipe network; implemented only in {@code integration.mekanism}. */
public interface ChemicalPort {

    /** Every non-empty chemical currently held. */
    List<ChemicalContent> contents();

    /** Returns how much of {@code chemical} was (or, when simulating, would be) accepted. */
    long insert(ChemicalContent chemical, boolean simulate);

    /** Returns what was (or would be) taken out, with amount 0 when nothing could be. */
    ChemicalContent extract(ChemicalContent chemical, boolean simulate);
}

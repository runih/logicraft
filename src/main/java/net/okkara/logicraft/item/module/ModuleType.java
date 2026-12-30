package net.okkara.logicraft.item.module;

/**
 * What a {@link PipeModuleItem} does once slotted into a Modular Pipe. Every filled slot on a
 * Modular Pipe runs simultaneously — the whole point of "modular" over picking one fixed pipe
 * type — so a single block can combine, say, a Supply module and a Provider module at once.
 */
public enum ModuleType {

    /** Pulls network stock to match a player-set filter+target, same role as a Supply Pipe. */
    SUPPLY,
    /** Offers the attached inventory's contents to the network, same role as a Provider Pipe. */
    PROVIDER,
    /** Actively pushes items out of the attached inventory, same role as an Extractor Pipe. */
    EXTRACTOR,
    /** Passive catch-all destination for anything no Request wants, same role as a Basic Pipe. */
    BASIC,
    /** No manual filter: keeps restocking whatever item types already sit in the attached inventory. */
    POLYMORPH,
    /**
     * Works on whole mods from its own list. Passive: a destination for any item from a listed mod
     * (after Basic pipes that name the item). Active: pulls every item from a listed mod out of the network.
     */
    SUPPLY_MOD,
    /**
     * Lets the attached block pull its own missing ingredients and auto-craft, on demand — see
     * {@code PipeTransferLogic#tryCraftOnDemand}. Works with an Improved Crafting Grid, a
     * Fabricator, or a vanilla Furnace/Smoker/Blast Furnace (configure what to feed it via this
     * module's own filter slot — see {@code FurnaceNetworkCraftable}).
     */
    CRAFTING,
    /**
     * Delivers RF into whatever energy-capable block touches this Modular Pipe, drawn from the
     * Power Converter this module is paired with — see {@link PowerLink}.
     */
    POWER,
    /**
     * Combines up to four redstone channels (Signal Keys) with an AND / OR / XOR gate and sends the result on a channel
     * of its own — see {@link RedstoneModuleConfig}. Runs on the Modular Pipe itself, with no attached block needed.
     */
    REDSTONE,
    /**
     * Checks redstone levels against {@link net.okkara.logicraft.item.MaskCardItem}s: combines rows with a gate, or splits one
     * channel into several by level — see {@link LogicCardConfig}.
     */
    LOGIC,
    /**
     * Seals a bucket of fluid from the attached tank (a Mekanism pump, a Create tank, ...) into a Fluid Capsule and sends it
     * to a Fluid Outlet — see {@code PipeTransferLogic#tryExtractFluid}. Pair it with a Power module to power a pump.
     */
    FLUID_EXTRACTOR,
    /** Empties arriving Fluid Capsules into the attached tank; the only destination a capsule is ever routed to. */
    FLUID_OUTLET,
    /** Marks the attached tank as a passive fluid source: Fluid Outlets with room pull capsules from it, it never pushes. */
    FLUID_PROVIDER,
    /**
     * Keeps the attached tank stocked with each listed fluid or gas up to a target amount in mB, pulling capsules from
     * Fluid Providers; attached to an inventory instead, it keeps that many capsules' worth stocked in it.
     */
    FLUID_SUPPLY,
    /**
     * Drains the attached RF block into an Energy Cell and sends it to an Energy Discharger — see
     * {@code PipeTransferLogic#tryChargeCell}. The cell's size grows with the Modular Pipe's Mk level.
     */
    ENERGY_CHARGER,
    /** Pours arriving Energy Cells into the attached RF block and uses them up; the only destination a cell is routed to. */
    ENERGY_DISCHARGER,
    /** Fills the attached inventory (a chest, a Remote Vault) with the Energy Cells that Energy Chargers send; it takes nothing else. */
    ENERGY_SUPPLY,
    /**
     * Sits in a Modular Pipe on another face of the machine a Crafting module drives and feeds it extra ingredients (an
     * Infusing Factory's redstone) through that face while the Crafting module has crafts to make. See {@link ModuleConfig#EXTENSION}.
     */
    EXTENSION
}

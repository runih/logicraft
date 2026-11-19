package net.okkara.logiflow.item.module;

import net.minecraft.world.item.Item;

/** A card that gives a Modular Pipe one extra simultaneous behavior once slotted into it. */
public class PipeModuleItem extends Item {

    private final ModuleType type;

    public PipeModuleItem(Properties properties, ModuleType type) {
        super(properties);
        this.type = type;
    }

    public ModuleType type() {
        return type;
    }
}

package net.okkara.logicraft.integration.create;

import net.neoforged.neoforge.energy.EnergyStorage;

/** An {@link EnergyStorage} that can only be filled internally (by the dynamo's own kinetic tick), never pushed into externally. */
final class DynamoEnergyStorage extends EnergyStorage {

    DynamoEnergyStorage(int capacity) {
        super(capacity, 0, capacity);
    }

    void generate(int amount) {
        energy = Math.min(capacity, energy + amount);
    }
}

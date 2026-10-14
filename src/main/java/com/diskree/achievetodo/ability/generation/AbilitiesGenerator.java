package com.diskree.achievetodo.ability.generation;

import net.fabricmc.fabric.api.datagen.v1.DataGeneratorEntrypoint;
import net.fabricmc.fabric.api.datagen.v1.FabricDataGenerator;
import org.jetbrains.annotations.NotNull;

public class AbilitiesGenerator implements DataGeneratorEntrypoint {

    @Override
    public void onInitializeDataGenerator(@NotNull FabricDataGenerator fabricDataGenerator) {
        FabricDataGenerator.Pack pack = fabricDataGenerator.createPack();
        pack.addProvider((FabricDataGenerator.Pack.RegistryDependentFactory<AbilityAdvancementsGenerator>) AbilityAdvancementsGenerator::new);
        pack.addProvider((FabricDataGenerator.Pack.Factory<AbilityUnlockMessagesGenerator>) AbilityUnlockMessagesGenerator::new);
    }
}

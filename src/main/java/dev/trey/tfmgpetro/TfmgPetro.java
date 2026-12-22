package dev.trey.tfmgpetro;

import com.mojang.logging.LogUtils;
import dev.trey.tfmgpetro.tank.LargeTanks;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;

@Mod(TfmgPetro.MODID)
public final class TfmgPetro {
    public static final String MODID = "tfmgpetro";
    public static final Logger LOG = LogUtils.getLogger();

    public TfmgPetro(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.COMMON, Config.SPEC);
        container.registerConfig(ModConfig.Type.CLIENT, ClientConfig.SPEC);
        LargeTanks.init();
        dev.trey.tfmgpetro.flare.Flares.init();
        dev.trey.tfmgpetro.pump.BigPumps.init();
        dev.trey.tfmgpetro.pipeline.Pipelines.init();
        PetroRegistry.register(modBus);
        LargeTanks.register(modBus);
        dev.trey.tfmgpetro.flare.Flares.register(modBus);
        dev.trey.tfmgpetro.pump.BigPumps.register(modBus);
        dev.trey.tfmgpetro.pipeline.Pipelines.register(modBus);
        modBus.addListener(PetroRegistry::registerCapabilities);
        if (SelfTest.ENABLED) NeoForge.EVENT_BUS.addListener(SelfTest::onServerStarted);
    }
}

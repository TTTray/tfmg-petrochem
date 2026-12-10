package dev.trey.tfmgpetro;

import com.mojang.logging.LogUtils;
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
        PetroRegistry.register(modBus);
        modBus.addListener(PetroRegistry::registerCapabilities);
        if (SelfTest.ENABLED) NeoForge.EVENT_BUS.addListener(SelfTest::onServerStarted);
    }
}

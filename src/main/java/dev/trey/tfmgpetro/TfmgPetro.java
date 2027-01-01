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
        // Carry On picks up blocks with the very click that links them to a control system: sneaking, with empty hands.
        modBus.addListener((net.neoforged.fml.event.lifecycle.InterModEnqueueEvent e) -> {
            for (String id : new String[]{MODID + ":*", "powergrid:*"}) net.neoforged.fml.InterModComms.sendTo("carryon", "blacklistBlock", () -> id);
        });
        modBus.addListener(Config::loaded);
        LargeTanks.init();
        dev.trey.tfmgpetro.flare.Flares.init();
        dev.trey.tfmgpetro.pump.BigPumps.init();
        dev.trey.tfmgpetro.motor.Motors.init();
        dev.trey.tfmgpetro.plant.Instruments.init();
        dev.trey.tfmgpetro.pipeline.Pipelines.init();
        dev.trey.tfmgpetro.dcs.Dcs.init();
        dev.trey.tfmgpetro.power.Power.init();
        dev.trey.tfmgpetro.arm.Arms.init();
        dev.trey.tfmgpetro.valve.Valves.init();
        dev.trey.tfmgpetro.unit.Units.init();
        dev.trey.tfmgpetro.trade.Trade.init();
        dev.trey.tfmgpetro.site.Site.init();
        dev.trey.tfmgpetro.fire.FireGear.init();
        dev.trey.tfmgpetro.well.Wells.init();
        PetroRegistry.register(modBus);
        dev.trey.tfmgpetro.fire.FireGear.register(modBus);
        dev.trey.tfmgpetro.leak.Leaks.register(modBus);
        dev.trey.tfmgpetro.well.Wells.register(modBus);
        LargeTanks.register(modBus);
        dev.trey.tfmgpetro.flare.Flares.register(modBus);
        dev.trey.tfmgpetro.pump.BigPumps.register(modBus);
        dev.trey.tfmgpetro.motor.Motors.register(modBus);
        dev.trey.tfmgpetro.plant.Instruments.register(modBus);
        dev.trey.tfmgpetro.pipeline.Pipelines.register(modBus);
        dev.trey.tfmgpetro.dcs.Dcs.register(modBus);
        if (net.neoforged.fml.ModList.get().isLoaded("computercraft")) dev.trey.tfmgpetro.code.Computers.register(modBus);
        dev.trey.tfmgpetro.power.Power.register(modBus);
        dev.trey.tfmgpetro.duct.Ducts.register(modBus);
        dev.trey.tfmgpetro.arm.Arms.register(modBus);
        dev.trey.tfmgpetro.valve.Valves.register(modBus);
        dev.trey.tfmgpetro.unit.Units.register(modBus);
        dev.trey.tfmgpetro.trade.Trade.register(modBus);
        dev.trey.tfmgpetro.site.Site.register(modBus);
        modBus.addListener(PetroRegistry::registerCapabilities);
        if (dev.trey.tfmgpetro.power.Wires.ON) dev.trey.tfmgpetro.wire.Mender.listen();
        if (net.neoforged.fml.ModList.get().isLoaded("create_massive_turbines")) dev.trey.tfmgpetro.tank.SteamFeeds.listen();
        if (SelfTest.ENABLED) NeoForge.EVENT_BUS.addListener(SelfTest::onServerStarted);
    }
}

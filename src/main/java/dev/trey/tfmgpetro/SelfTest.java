package dev.trey.tfmgpetro;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.TagKey;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

import java.util.Map;
import java.util.TreeMap;

/**
 * Opt-in headless check (JVM flag -Dtfmgpetro.selftest=true, set by the Gradle "server" run). Logs how many of our
 * recipes loaded per type, whether TFMG's naphtha shortcut was removed, and whether our gases carry TFMG's gas tag,
 * then stops the server. Never runs in normal play.
 */
public final class SelfTest {
    public static final boolean ENABLED = Boolean.getBoolean("tfmgpetro.selftest");

    static void onServerStarted(ServerStartedEvent event) {
        MinecraftServer server = event.getServer();
        Map<String, Integer> perType = new TreeMap<>();
        int ours = 0;
        for (RecipeHolder<?> holder : server.getRecipeManager().getRecipes()) {
            if (!holder.id().getNamespace().equals(TfmgPetro.MODID)) continue;
            ours++;
            perType.merge(String.valueOf(BuiltInRegistries.RECIPE_TYPE.getKey(holder.value().getType())), 1, Integer::sum);
        }
        boolean shortcut = server.getRecipeManager().byKey(ResourceLocation.fromNamespaceAndPath("tfmg", "vat/naphtha")).isPresent();
        TagKey<Fluid> gasTag = TagKey.create(Registries.FLUID, ResourceLocation.fromNamespaceAndPath("tfmg", "gas"));
        int gasesTagged = 0, gases = 0;
        for (PetroRegistry.PetroFluid f : PetroRegistry.FLUID_MAP.values()) {
            if (!f.def.gas()) continue;
            gases++;
            if (f.source.get().defaultFluidState().is(gasTag)) gasesTagged++;
        }
        TfmgPetro.LOG.info("[tfmgpetro selftest] recipes loaded: {} {}", ours, perType);
        TfmgPetro.LOG.info("[tfmgpetro selftest] tfmg:vat/naphtha present: {} (forceCrackingRoute={})", shortcut, Config.forceCrackingRoute());
        TfmgPetro.LOG.info("[tfmgpetro selftest] gases in #tfmg:gas: {}/{}", gasesTagged, gases);
        var fuelRegistry = server.registryAccess().registry(net.minecraft.resources.ResourceKey.createRegistryKey(
                ResourceLocation.fromNamespaceAndPath("tfmg", "fuel_type/engine")));
        TfmgPetro.LOG.info("[tfmgpetro selftest] engine fuel types: {}", fuelRegistry
                .map(r -> r.keySet().stream().filter(k -> k.getNamespace().equals(TfmgPetro.MODID)).sorted().toList().toString())
                .orElse("registry not found"));
        try {
            SelfTestMachines.run(server.overworld());
            dev.trey.tfmgpetro.tank.SelfTestTanks.run(server.overworld());
        } catch (Throwable t) {
            TfmgPetro.LOG.error("[tfmgpetro selftest] machine checks FAILED to run", t);
        }
        TfmgPetro.LOG.info("[tfmgpetro selftest] DONE");
        server.halt(false);
    }

    private SelfTest() {}
}

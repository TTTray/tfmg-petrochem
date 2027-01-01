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
        // The tank must be craftable without any mechanism.
        var item = (java.util.function.Function<String, net.minecraft.world.item.ItemStack>) id ->
                new net.minecraft.world.item.ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)));
        var tank = item.apply("tfmg:steel_fluid_tank");
        var plate = item.apply("tfmg:heavy_plate");
        var grid = net.minecraft.world.item.crafting.CraftingInput.of(3, 3,
                java.util.List.of(tank, plate, tank, plate, item.apply("tfmg:screw"), plate, tank, plate, tank));
        String crafted = server.getRecipeManager()
                .getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING, grid, server.overworld())
                .map(r -> r.value().assemble(grid, server.registryAccess()).toString()).orElse("nothing");
        TfmgPetro.LOG.info("[tfmgpetro selftest] {}: large tank from tanks, plates and a screw: {}", crafted.equals("8 tfmgpetro:large_steel_tank") ? "pass" : "FAIL", crafted);
        var made = server.getRecipeManager().getAllRecipesFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING).stream()
                .map(r -> r.value().getResultItem(server.registryAccess()).getItem()).collect(java.util.stream.Collectors.toSet());
        for (var h : server.getRecipeManager().getRecipes()) if (h.value() instanceof com.simibubi.create.content.kinetics.crafter.MechanicalCraftingRecipe m) made.add(m.getResultItem(server.registryAccess()).getItem());
        var missing = BuiltInRegistries.ITEM.stream().filter(i -> i instanceof net.minecraft.world.item.BlockItem && BuiltInRegistries.ITEM.getKey(i).getNamespace().equals(TfmgPetro.MODID) && !made.contains(i) && i != dev.trey.tfmgpetro.arm.Arms.ITEM.get() && !java.util.Set.of("drilling_rig", "well_casing", "creative_pump", "frac_mixer").contains(BuiltInRegistries.ITEM.getKey(i).getPath())).toList(); // the last three are only there for old worlds
        TfmgPetro.LOG.info("[tfmgpetro selftest] {}: every block can be crafted, but the fire monitor only while fires are on ({}), missing {}", (missing.size() == (Config.firesOn() ? 0 : 1) && (Config.firesOn() || missing.toString().contains("fire_monitor")) ? "PASS" : "FAIL").equals("PASS") ? "pass" : "FAIL", Config.firesOn(), missing);
        try {
            // -Dtfmgpetro.selftest.part=refinery or plant runs one half, so two servers can share the work
            String part = System.getProperty("tfmgpetro.selftest.part", "");
            if (part.equals("wires")) { dev.trey.tfmgpetro.wire.WireSelfTest.run(server.overworld(), (n, ok) -> TfmgPetro.LOG.info("[tfmgpetro selftest] {}: {}", ok ? "pass" : "FAIL", n)); }
            else if (part.equals("hand")) dev.trey.tfmgpetro.unit.UnitSelfTest.hand(server.overworld(), (n, ok) -> TfmgPetro.LOG.info("[tfmgpetro selftest] {}: {}", ok ? "pass" : "FAIL", n));
            else if (part.equals("pipes")) { java.util.function.BiConsumer<String, Boolean> c = (n, ok) -> TfmgPetro.LOG.info("[tfmgpetro selftest] {}: {}", ok ? "pass" : "FAIL", n); dev.trey.tfmgpetro.unit.UnitSelfTest.pipes(server.overworld(), c); dev.trey.tfmgpetro.valve.ValveSelfTest.run(server.overworld(), c); }
            else if (part.equals("units")) { java.util.function.BiConsumer<String, Boolean> c = (n, ok) -> TfmgPetro.LOG.info("[tfmgpetro selftest] {}: {}", ok ? "pass" : "FAIL", n); dev.trey.tfmgpetro.unit.UnitSelfTest.run(server.overworld(), c); dev.trey.tfmgpetro.unit.GasSelfTest.run(server.overworld(), c); dev.trey.tfmgpetro.unit.FireSelfTest.run(server.overworld(), c); }
            else if (!part.equals("plant")) {
                SelfTestMachines.run(server.overworld());
                dev.trey.tfmgpetro.tank.SelfTestTanks.run(server.overworld());
            }
            if (!part.equals("refinery") && !part.equals("wires") && !part.equals("units") && !part.equals("pipes") && !part.equals("hand")) dev.trey.tfmgpetro.tank.SelfTestTanks.plant(server.overworld());
        } catch (Throwable t) {
            TfmgPetro.LOG.error("[tfmgpetro selftest] machine checks FAILED to run", t);
        }
        TfmgPetro.LOG.info("[tfmgpetro selftest] DONE");
        server.halt(false);
    }

    private SelfTest() {}
}

package dev.trey.tfmgpetro.client;

import dev.trey.tfmgpetro.PetroRegistry;
import dev.trey.tfmgpetro.TfmgPetro;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

@EventBusSubscriber(modid = TfmgPetro.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class PetroClient {
    @SubscribeEvent
    static void registerClientExtensions(RegisterClientExtensionsEvent event) {
        for (PetroRegistry.PetroFluid f : PetroRegistry.FLUID_MAP.values()) {
            String id = f.def.id();
            ResourceLocation still = ResourceLocation.fromNamespaceAndPath(TfmgPetro.MODID, "fluid/" + id + "_still");
            ResourceLocation flow = ResourceLocation.fromNamespaceAndPath(TfmgPetro.MODID, "fluid/" + id + "_flow");
            event.registerFluidType(new IClientFluidTypeExtensions() {
                @Override public ResourceLocation getStillTexture() { return still; }
                @Override public ResourceLocation getFlowingTexture() { return flow; }
            }, f.type.get());
        }
    }

    private PetroClient() {}
}

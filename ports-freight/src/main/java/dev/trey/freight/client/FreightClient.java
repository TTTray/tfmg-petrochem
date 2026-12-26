package dev.trey.freight.client;

import dev.trey.freight.DockBlock;
import dev.trey.freight.DockNet;
import dev.trey.freight.Freight;
import net.minecraft.ChatFormatting;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

@EventBusSubscriber(modid = Freight.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class FreightClient {
    @SubscribeEvent
    static void setup(FMLClientSetupEvent e) {
        DockNet.show = v -> { if (v.admin()) AdminScreen.show(v); else DockScreen.show(v); };
        e.enqueueWork(() -> net.createmod.ponder.foundation.PonderIndex.addPlugin(new PonderScenes()));
        DockBlock.clientTick = DockRenderer::tick;
        if (ShotTest.ENABLED) NeoForge.EVENT_BUS.addListener(ShotTest::tick);
        NeoForge.EVENT_BUS.addListener((ItemTooltipEvent t) -> {
            var id = BuiltInRegistries.ITEM.getKey(t.getItemStack().getItem());
            if (id.getNamespace().equals(Freight.MODID)) for (int i = 1; I18n.exists("tooltip.portsfreight." + id.getPath() + "." + i); i++) t.getToolTip().add(Component.translatable("tooltip.portsfreight." + id.getPath() + "." + i).withStyle(ChatFormatting.GRAY));
        });
    }

    @SubscribeEvent static void renderers(EntityRenderersEvent.RegisterRenderers e) { e.registerBlockEntityRenderer(Freight.DOCK_ENTITY.get(), c -> new DockRenderer()); }
    @SubscribeEvent static void reload(RegisterClientReloadListenersEvent e) { e.registerReloadListener((ResourceManagerReloadListener) m -> ShipModel.forget()); }
}

package dev.trey.freight;

import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.slf4j.Logger;

import java.util.List;

@Mod(Freight.MODID)
public final class Freight {
    public static final String MODID = "portsfreight";
    public static final Logger LOG = LogUtils.getLogger();

    static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath(MODID, path); }

    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, MODID);
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);
    private static final DeferredRegister.DataComponents PARTS = DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, MODID);
    private static final DeferredRegister<MapCodec<? extends ICondition>> CONDITIONS = DeferredRegister.create(NeoForgeRegistries.Keys.CONDITION_CODECS, MODID);

    static final TagKey<Item> SUPPLIES = TagKey.create(Registries.ITEM, id("supplies"));

    public static final DeferredBlock<DockBlock> BOAT = BLOCKS.registerBlock("boat_dock", p -> new DockBlock(p, false), safe()), AIR = BLOCKS.registerBlock("air_dock", p -> new DockBlock(p, true), safe());
    public static final DeferredItem<BlockItem> BOAT_ITEM = ITEMS.registerSimpleBlockItem(BOAT), AIR_ITEM = ITEMS.registerSimpleBlockItem(AIR);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<DockBlockEntity>> DOCK_ENTITY = ENTITIES.register("dock", () -> BlockEntityType.Builder.of(DockBlockEntity::new, BOAT.get(), AIR.get()).build(null));

    /** What a crate is part of. */
    public record Sealed(int contract, String goods, String to) {
        static final Codec<Sealed> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.INT.fieldOf("contract").forGetter(Sealed::contract), Codec.STRING.fieldOf("goods").forGetter(Sealed::goods), Codec.STRING.fieldOf("to").forGetter(Sealed::to)).apply(i, Sealed::new));
        static final StreamCodec<io.netty.buffer.ByteBuf, Sealed> STREAM = StreamCodec.composite(ByteBufCodecs.VAR_INT, Sealed::contract, ByteBufCodecs.STRING_UTF8, Sealed::goods, ByteBufCodecs.STRING_UTF8, Sealed::to, Sealed::new);
    }
    static final DeferredHolder<DataComponentType<?>, DataComponentType<Sealed>> SEALED = PARTS.registerComponentType("sealed", b -> b.persistent(Sealed.CODEC).networkSynchronized(Sealed.STREAM));

    public static final DeferredItem<Item> CRATE = ITEMS.registerItem("sealed_crate", p -> new Item(p) {
        @Override
        public void appendHoverText(ItemStack s, TooltipContext c, List<Component> t, TooltipFlag f) {
            Sealed x = s.get(SEALED.get());
            if (x != null) t.add(Component.translatable("portsfreight.crate", x.goods, x.to).withStyle(ChatFormatting.GRAY));
        }
    }, new Item.Properties().stacksTo(16));

    static ItemStack crate(Harbor.Contract c, int n) {
        ItemStack s = CRATE.toStack(n);
        s.set(SEALED.get(), new Sealed(c.id, c.goods, c.toName));
        return s;
    }

    /** -1 for anything else */
    static int contractOf(ItemStack s) { return s.is(CRATE.get()) && s.get(SEALED.get()) instanceof Sealed x ? x.contract : -1; }

    static { TABS.register("main", () -> CreativeModeTab.builder().title(Component.translatable("itemGroup.portsfreight")).icon(() -> BOAT_ITEM.toStack()).displayItems((p, out) -> { out.accept(BOAT_ITEM.get()); out.accept(AIR_ITEM.get()); }).build()); }

    /** Data only loads this way while the config lets new land have ports. */
    record Generates() implements ICondition {
        static final MapCodec<Generates> CODEC = MapCodec.unit(new Generates());
        @Override public boolean test(IContext c) { return !Config.SPEC.isLoaded() || Config.NATURAL.get(); }
        @Override public MapCodec<? extends ICondition> codec() { return CODEC; }
    }
    static { CONDITIONS.register("ports_generate", () -> Generates.CODEC); }

    /** There is money inside, so no creeper opens it. */
    private static BlockBehaviour.Properties safe() { return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3, 1200).sound(SoundType.NETHERITE_BLOCK).noOcclusion().pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK); }

    public Freight(IEventBus bus, ModContainer container) {
        container.registerConfig(ModConfig.Type.COMMON, Config.SPEC);
        for (DeferredRegister<?> r : List.of(BLOCKS, ITEMS, ENTITIES, TABS, PARTS, CONDITIONS)) r.register(bus);
        bus.addListener((RegisterPayloadHandlersEvent e) -> DockNet.register(e.registrar("1").optional()));
        bus.addListener((RegisterCapabilitiesEvent e) -> {
            e.registerBlockEntity(Capabilities.FluidHandler.BLOCK, DOCK_ENTITY.get(), (d, side) -> d);
            e.registerBlockEntity(Capabilities.ItemHandler.BLOCK, DOCK_ENTITY.get(), (d, side) -> d.hatch);
        });
        // Nobody walks off with somebody else's dock.
        bus.addListener((net.neoforged.fml.event.lifecycle.InterModEnqueueEvent e) -> net.neoforged.fml.InterModComms.sendTo("carryon", "blacklistBlock", () -> MODID + ":*"));
        NeoForge.EVENT_BUS.addListener(Commands::register);
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.tick.ServerTickEvent.Post e) -> {
            int t = e.getServer().getTickCount();
            if (t % 20 == 7) Harbor.of(e.getServer()).follow(e.getServer(), t % 100 == 7);
        });
        if (SelfTest.ENABLED) NeoForge.EVENT_BUS.addListener(SelfTest::started);
        if (SelfTest.ENABLED) NeoForge.EVENT_BUS.addListener(SelfTest::tick);
    }
}

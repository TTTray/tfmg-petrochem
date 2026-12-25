package dev.trey.tfmgpetro.site;

import dev.trey.tfmgpetro.PetroRegistry;
import dev.trey.tfmgpetro.steel.DyedLadderBlock;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;

import java.util.ArrayList;
import java.util.List;

/** What the products are good for around the place, and what makes it look like a plant. Nothing here ticks. */
public final class Site {
    private static final List<DeferredItem<BlockItem>> ITEMS = new ArrayList<>();
    public static final DeferredItem<FertilizerItem> FERTILIZER = PetroRegistry.ITEMS.registerItem("fertilizer", FertilizerItem::new);

    public static final DeferredBlock<RoadBlock> ROAD = item(PetroRegistry.BLOCKS.registerBlock("road", p -> new RoadBlock(p, false), road()));
    public static final DeferredBlock<RoadBlock> ROAD_SLAB = item(PetroRegistry.BLOCKS.registerBlock("road_slab", p -> new RoadBlock(p, true), road()));

    public static final DeferredBlock<DyedLadderBlock> CAGED_LADDER = item(PetroRegistry.BLOCKS.registerBlock("caged_ladder", DyedLadderBlock::new, steel()));
    public static final DeferredBlock<CatwalkStairsBlock> STAIRS = item(PetroRegistry.BLOCKS.registerBlock("catwalk_stairs", CatwalkStairsBlock::new, steel()));
    public static final DeferredBlock<PipeRackBlock> RACK = item(PetroRegistry.BLOCKS.registerBlock("pipe_rack", PipeRackBlock::new, steel()));
    public static final DeferredBlock<SignBlock> SIGN = item(PetroRegistry.BLOCKS.registerBlock("safety_sign", SignBlock::new, steel().noCollission()));
    public static final DeferredBlock<BulkheadLightBlock> LIGHT = item(PetroRegistry.BLOCKS.registerBlock("bulkhead_light", BulkheadLightBlock::new, steel().lightLevel(s -> s.getValue(BulkheadLightBlock.LIT) ? 15 : 0)));
    public static final DeferredBlock<Block> STRIPED = item(PetroRegistry.BLOCKS.registerSimpleBlock("striped_steel", BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_YELLOW).strength(3, 8).sound(SoundType.NETHERITE_BLOCK)));

    static {
        for (DyeColor c : DyeColor.values()) {
            var p = BlockBehaviour.Properties.of().mapColor(c).strength(1, 3).sound(SoundType.STONE);
            DeferredBlock<Block> full = item(PetroRegistry.BLOCKS.registerSimpleBlock(c.getName() + "_plastic", p));
            item(PetroRegistry.BLOCKS.registerBlock(c.getName() + "_plastic_slab", SlabBlock::new, p));
            item(PetroRegistry.BLOCKS.registerBlock(c.getName() + "_plastic_stairs", q -> new StairBlock(full.get().defaultBlockState(), q), p));
        }
    }

    private static BlockBehaviour.Properties steel() { return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2, 6).sound(SoundType.NETHERITE_BLOCK).noOcclusion(); }
    /** Quicker to walk on than anything that grew there. */
    private static BlockBehaviour.Properties road() { return BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(1.5F, 6).sound(SoundType.STONE).speedFactor(1.2F); }

    private static <T extends Block> DeferredBlock<T> item(DeferredBlock<T> b) {
        ITEMS.add(PetroRegistry.ITEMS.registerSimpleBlockItem(b));
        return b;
    }

    public static List<Item> items() {
        List<Item> l = new ArrayList<>(List.of(FERTILIZER.get()));
        for (var i : ITEMS) l.add(i.get());
        return l;
    }

    public static void register(IEventBus modBus) {
        modBus.addListener((FMLCommonSetupEvent e) -> e.enqueueWork(() -> DispenserBlock.registerBehavior(FERTILIZER.get(), new FertilizerItem.FromDispenser())));
    }

    public static void init() {}

    private Site() {}
}

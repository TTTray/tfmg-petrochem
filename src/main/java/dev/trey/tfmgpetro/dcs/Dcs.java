package dev.trey.tfmgpetro.dcs;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import dev.trey.tfmgpetro.PetroRegistry;
import dev.trey.tfmgpetro.TfmgPetro;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import javax.annotation.Nullable;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.TreeMap;

/** All control systems of a world, and the blocks that belong to them. */
public final class Dcs extends SavedData {
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, TfmgPetro.MODID);
    public static final DeferredBlock<ComputerBlock> COMPUTER = PetroRegistry.BLOCKS.registerBlock("control_computer", ComputerBlock::new, metal());
    public static final DeferredBlock<ScreenBlock> LCD = PetroRegistry.BLOCKS.registerBlock("lcd_panel", p -> new ScreenBlock(p, false), metal());
    public static final DeferredBlock<ScreenBlock> DESK = PetroRegistry.BLOCKS.registerBlock("control_desk", p -> new ScreenBlock(p, true), metal());
    public static final DeferredBlock<ControlBoxBlock> BOX = PetroRegistry.BLOCKS.registerBlock("control_box", ControlBoxBlock::new, metal().isRedstoneConductor((s, l, p) -> false));
    public static final DeferredItem<TabletItem> TABLET = PetroRegistry.ITEMS.registerItem("control_tablet", TabletItem::new, new Item.Properties().stacksTo(1));
    private static final List<DeferredItem<BlockItem>> ITEMS = List.of(PetroRegistry.ITEMS.registerSimpleBlockItem(COMPUTER), PetroRegistry.ITEMS.registerSimpleBlockItem(LCD),
            PetroRegistry.ITEMS.registerSimpleBlockItem(DESK), PetroRegistry.ITEMS.registerSimpleBlockItem(BOX));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ScreenBlockEntity>> SCREEN = ENTITIES.register("control_screen",
            () -> BlockEntityType.Builder.of(ScreenBlockEntity::new, LCD.get(), DESK.get(), COMPUTER.get()).build(null));

    final TreeMap<Integer, Plant> plants = new TreeMap<>();

    private static BlockBehaviour.Properties metal() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2, 6).sound(SoundType.NETHERITE_BLOCK).noOcclusion();
    }

    public static Item[] items() { return java.util.stream.Stream.concat(ITEMS.stream().map(DeferredItem::get), java.util.stream.Stream.of(TABLET.get())).toArray(Item[]::new); }

    public static Dcs of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(Dcs::new, Dcs::load), "tfmgpetro_dcs");
    }

    @Nullable Plant plant(int code) { return plants.get(code); }

    Plant create(String name) {
        RandomSource r = RandomSource.create();
        int code;
        do code = 1000 + r.nextInt(9000); while (plants.containsKey(code));
        Plant p = new Plant(code, name);
        plants.put(code, p);
        setDirty();
        return p;
    }

    private static Dcs load(CompoundTag tag, HolderLookup.Provider lookup) {
        Dcs d = new Dcs();
        for (Tag t : tag.getList("Plants", Tag.TAG_COMPOUND)) {
            Plant p = Plant.load((CompoundTag) t);
            d.plants.put(p.code, p);
        }
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider lookup) {
        ListTag l = new ListTag();
        for (Plant p : plants.values()) l.add(p.save());
        tag.put("Plants", l);
        return tag;
    }

    private static void tick(MinecraftServer server) {
        Dcs d = of(server);
        if (d.plants.isEmpty()) return;
        // Not all in the same tick.
        for (Plant p : d.plants.values()) if ((server.getTickCount() + p.code) % 20 == 0) {
            p.second(server);
            d.setDirty();
        }
    }

    public static void register(IEventBus modBus) {
        ENTITIES.register(modBus);
        modBus.addListener((RegisterPayloadHandlersEvent e) -> DcsNet.register(e.registrar("1").optional()));
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> tick(e.getServer()));
        NeoForge.EVENT_BUS.addListener(Dcs::commands);
        NeoForge.EVENT_BUS.addListener(Dcs::click);
    }

    /** Sneak and click with empty hands: link this to a control system. */
    private static void click(PlayerInteractEvent.RightClickBlock e) {
        var p = e.getEntity();
        if (e.getHand() != InteractionHand.MAIN_HAND || !p.isSecondaryUseActive() || !p.getMainHandItem().isEmpty() || !p.getOffhandItem().isEmpty()) return;
        boolean screen = e.getLevel().getBlockState(e.getPos()).getBlock() instanceof ScreenBlock;
        Kind.At at = screen ? null : Kind.at(e.getLevel(), e.getPos());
        if (at == null && !screen) return;
        e.setCanceled(true);
        e.setCancellationResult(InteractionResult.sidedSuccess(e.getLevel().isClientSide));
        if (p instanceof net.minecraft.server.level.ServerPlayer s) DcsNet.openLink(s, e.getPos(), "");
    }

    // ---- files and commands

    private static Path file(MinecraftServer server, int code) { return server.getWorldPath(LevelResource.ROOT).resolve("tfmgpetro/dcs/" + code + ".txt"); }

    private static void commands(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("tfmgpetro").requires(s -> s.hasPermission(2)).then(Commands.literal("dcs")
                .then(Commands.literal("list").executes(c -> {
                    Dcs d = of(c.getSource().getServer());
                    if (d.plants.isEmpty()) say(c, "There is no control system yet");
                    for (Plant p : d.plants.values()) say(c, p.code + "  " + p.name + ", owner " + (p.ownerName.isEmpty() ? "nobody" : p.ownerName) + ", " + p.devices.size() + " devices, program "
                            + (p.enabled ? "running" : p.error.isEmpty() ? "off" : "off, " + p.error) + (p.computer == null ? ", no computer" : ""));
                    return d.plants.size();
                }))
                .then(Commands.literal("export").then(Commands.argument("code", IntegerArgumentType.integer(1000, 9999)).executes(c -> file(c, true))))
                .then(Commands.literal("import").then(Commands.argument("code", IntegerArgumentType.integer(1000, 9999)).executes(c -> file(c, false))))
                .then(Commands.literal("reload").executes(c -> {
                    int n = 0;
                    for (Plant p : of(c.getSource().getServer()).plants.values()) if (Files.isRegularFile(file(c.getSource().getServer(), p.code))) n += read(c, p);
                    say(c, n + " program" + (n == 1 ? "" : "s") + " loaded from files");
                    return n;
                }))));
    }

    private static int file(CommandContext<CommandSourceStack> c, boolean out) {
        MinecraftServer server = c.getSource().getServer();
        Plant p = of(server).plant(IntegerArgumentType.getInteger(c, "code"));
        if (p == null) return fail(c, "There is no control system with that code");
        if (!out) return read(c, p);
        try {
            Path f = file(server, p.code);
            Files.createDirectories(f.getParent());
            StringBuilder s = new StringBuilder("# " + p.name + ", devices:\n");
            for (Plant.Device d : p.devices.values()) s.append("# ").append(d.tag).append(" ").append(d.kind.name().toLowerCase(java.util.Locale.ROOT)).append(", reads ").append(String.join(" ", d.kind.reads))
                    .append(d.kind.sets.isEmpty() ? "" : ", sets " + String.join(" ", d.kind.sets)).append('\n');
            // The list above is made anew every time, so leave out the one from before.
            String old = p.text.startsWith("# " + p.name + ", devices:\n") ? p.text.replaceFirst("(?s)\\A(#[^\\n]*\\n)+", "") : p.text;
            Files.writeString(f, s.append('\n').append(old.stripLeading()));
            say(c, "Written to tfmgpetro/dcs/" + p.code + ".txt in the world folder");
            return 1;
        } catch (IOException x) {
            return fail(c, "Could not write the file: " + x.getMessage());
        }
    }

    /** A file with a mistake in it changes nothing. */
    private static int read(CommandContext<CommandSourceStack> c, Plant p) {
        try {
            Path f = file(c.getSource().getServer(), p.code);
            if (!Files.isRegularFile(f)) return fail(c, "There is no tfmgpetro/dcs/" + p.code + ".txt in the world folder");
            if (Files.size(f) > Script.MOST_CHARS * 4L) return fail(c, p.code + ".txt is too long");
            String text = Files.readString(f).replace("\r", "");
            Script s = Script.parse(text);
            s.check(p);
            p.load(text, true, "file, " + c.getSource().getTextName());
            say(c, p.code + " " + p.name + ": program loaded and running");
            return 1;
        } catch (Script.Wrong x) {
            return fail(c, p.code + ".txt line " + x.line + ": " + x.getMessage() + ". Nothing was changed");
        } catch (IOException x) {
            return fail(c, "Could not read the file: " + x.getMessage());
        }
    }

    private static void say(CommandContext<CommandSourceStack> c, String s) { c.getSource().sendSuccess(() -> Component.literal(s), false); }
    private static int fail(CommandContext<CommandSourceStack> c, String s) {
        c.getSource().sendFailure(Component.literal(s));
        return 0;
    }

    public static void init() {}
}

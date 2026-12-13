package me.zer0m1nd.thaumacont.base.content;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.level.block.state.properties.WoodType;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.common.ToolActions;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** The two building sets share their existing tree and plank registrations. */
public final class MagicalWood {
    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, "thaumacontinuum");
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, "thaumacontinuum");
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, "thaumacontinuum");
    public static final MagicalWood GREATWOOD = new MagicalWood("greatwood", TCArcane.GREATWOOD_LOG, MapColor.COLOR_BROWN);
    public static final MagicalWood SILVERWOOD = new MagicalWood("silverwood", TCArcane.SILVERWOOD_LOG, MapColor.QUARTZ);
    public static final List<MagicalWood> ALL = List.of(GREATWOOD, SILVERWOOD);

    public final String name;
    public final WoodType type;
    public final TagKey<Item> logs;
    public final RegistryObject<MagicalLogBlock> log;
    public final RegistryObject<MagicalLogBlock> wood, strippedLog, strippedWood;
    public final RegistryObject<FenceBlock> fence;
    public final RegistryObject<FenceGateBlock> gate;
    public final RegistryObject<DoorBlock> door;
    public final RegistryObject<TrapDoorBlock> trapdoor;
    public final RegistryObject<ButtonBlock> button;
    public final RegistryObject<PressurePlateBlock> plate;
    public final RegistryObject<StandingSignBlock> sign;
    public final RegistryObject<WallSignBlock> wallSign;
    public final RegistryObject<CeilingHangingSignBlock> hangingSign;
    public final RegistryObject<WallHangingSignBlock> wallHangingSign;
    public final RegistryObject<EntityType<MagicalBoats.Plain>> boatEntity;
    public final RegistryObject<EntityType<MagicalBoats.WithChest>> chestBoatEntity;
    public final RegistryObject<MagicalBoats.BoatItem> boat, chestBoat;
    private final List<RegistryObject<? extends Item>> display = new ArrayList<>();

    private MagicalWood(String name, RegistryObject<MagicalLogBlock> log, MapColor color) {
        this.name = name;
        this.log = log;
        logs = ItemTags.create(id(name + "_logs"));
        var set = BlockSetType.register(new BlockSetType("thaumacontinuum:" + name));
        type = WoodType.register(new WoodType("thaumacontinuum:" + name, set));
        wood = withItem(name + "_wood", () -> new MagicalLogBlock(false));
        strippedLog = withItem("stripped_" + name + "_log", () -> new MagicalLogBlock(false));
        strippedWood = withItem("stripped_" + name + "_wood", () -> new MagicalLogBlock(false));
        fence = withItem(name + "_fence", () -> new FlammableFence(Properties.copy(Blocks.OAK_FENCE).mapColor(color)));
        gate = withItem(name + "_fence_gate", () -> new FlammableGate(Properties.copy(Blocks.OAK_FENCE_GATE).mapColor(color), type));
        door = BLOCKS.register(name + "_door", () -> new DoorBlock(Properties.copy(Blocks.OAK_DOOR).mapColor(color), set));
        item(name + "_door", () -> new DoubleHighBlockItem(door.get(), new Item.Properties()));
        trapdoor = withItem(name + "_trapdoor", () -> new TrapDoorBlock(Properties.copy(Blocks.OAK_TRAPDOOR).mapColor(color), set));
        button = withItem(name + "_button", () -> new ButtonBlock(Properties.copy(Blocks.OAK_BUTTON), set, 30, true));
        plate = withItem(name + "_pressure_plate", () -> new PressurePlateBlock(PressurePlateBlock.Sensitivity.EVERYTHING,
                Properties.copy(Blocks.OAK_PRESSURE_PLATE).mapColor(color), set));
        sign = BLOCKS.register(name + "_sign", () -> new StandingSignBlock(Properties.copy(Blocks.OAK_SIGN).mapColor(color), type));
        wallSign = BLOCKS.register(name + "_wall_sign", () -> new WallSignBlock(Properties.copy(Blocks.OAK_WALL_SIGN)
                .mapColor(color).dropsLike(sign.get()), type));
        item(name + "_sign", () -> new SignItem(new Item.Properties().stacksTo(16), sign.get(), wallSign.get()));
        hangingSign = BLOCKS.register(name + "_hanging_sign", () -> new CeilingHangingSignBlock(
                Properties.copy(Blocks.OAK_HANGING_SIGN).mapColor(color), type));
        wallHangingSign = BLOCKS.register(name + "_wall_hanging_sign", () -> new WallHangingSignBlock(
                Properties.copy(Blocks.OAK_WALL_HANGING_SIGN).mapColor(color).dropsLike(hangingSign.get()), type));
        item(name + "_hanging_sign", () -> new HangingSignItem(hangingSign.get(), wallHangingSign.get(), new Item.Properties().stacksTo(16)));
        boatEntity = boatType(name + "_boat", (entity, level) -> new MagicalBoats.Plain(entity, level, this));
        chestBoatEntity = boatType(name + "_chest_boat", (entity, level) -> new MagicalBoats.WithChest(entity, level, this));
        boat = item(name + "_boat", () -> new MagicalBoats.BoatItem(boatEntity));
        chestBoat = item(name + "_chest_boat", () -> new MagicalBoats.BoatItem(chestBoatEntity));
    }

    public static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath("thaumacontinuum", path); }
    public Block planks() { return TCArcane.woodwork(name + "_planks"); }

    private <T extends Block> RegistryObject<T> withItem(String path, Supplier<T> factory) {
        var block = BLOCKS.register(path, factory);
        item(path, () -> new BlockItem(block.get(), new Item.Properties()));
        return block;
    }

    private <T extends Item> RegistryObject<T> item(String path, Supplier<T> factory) {
        var item = ITEMS.register(path, factory);
        display.add(item);
        return item;
    }

    private static <T extends Boat> RegistryObject<EntityType<T>> boatType(String path, EntityType.EntityFactory<T> factory) {
        return ENTITIES.register(path, () -> EntityType.Builder.of(factory, MobCategory.MISC)
                .sized(1.375F, .5625F).clientTrackingRange(10).build(id(path).toString()));
    }

    public void show(CreativeModeTab.Output output) { display.forEach(item -> output.accept(item.get())); }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        bus.addListener(MagicalWood::setup);
    }

    private static void setup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            for (var wood : ALL) {
                addSignBlocks(BlockEntityType.SIGN, wood.sign.get(), wood.wallSign.get());
                addSignBlocks(BlockEntityType.HANGING_SIGN, wood.hangingSign.get(), wood.wallHangingSign.get());
                for (var item : List.of(wood.boat.get(), wood.chestBoat.get()))
                    DispenserBlock.registerBehavior(item, MagicalBoats.DISPENSE);
            }
        });
    }

    public static void strip(BlockEvent.BlockToolModificationEvent event) {
        if (event.getToolAction() != ToolActions.AXE_STRIP || !event.getHeldItemStack().canPerformAction(ToolActions.AXE_STRIP)) return;
        var state = event.getState();
        for (var wood : ALL) {
            var stripped = state.is(wood.log.get()) ? wood.strippedLog : state.is(wood.wood.get()) ? wood.strippedWood : null;
            if (stripped != null) {
                event.setFinalState(stripped.get().defaultBlockState().setValue(RotatedPillarBlock.AXIS, state.getValue(RotatedPillarBlock.AXIS)));
                return;
            }
        }
    }

    private interface FenceFire extends net.minecraftforge.common.extensions.IForgeBlock {
        @Override default int getFlammability(net.minecraft.world.level.block.state.BlockState state,
                net.minecraft.world.level.BlockGetter level, net.minecraft.core.BlockPos pos, net.minecraft.core.Direction face) { return 20; }
        @Override default int getFireSpreadSpeed(net.minecraft.world.level.block.state.BlockState state,
                net.minecraft.world.level.BlockGetter level, net.minecraft.core.BlockPos pos, net.minecraft.core.Direction face) { return 5; }
    }
    private static class FlammableFence extends FenceBlock implements FenceFire {
        FlammableFence(Properties properties) { super(properties); }
    }
    private static class FlammableGate extends FenceGateBlock implements FenceFire {
        FlammableGate(Properties properties, WoodType type) { super(properties, type); }
    }

    private static void addSignBlocks(BlockEntityType<?> type, Block... signs) {
        var blocks = new HashSet<>(type.validBlocks);
        Collections.addAll(blocks, signs);
        type.validBlocks = blocks;
    }
}

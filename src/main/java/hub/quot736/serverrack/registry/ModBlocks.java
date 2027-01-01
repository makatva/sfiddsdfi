package hub.quot736.serverrack.registry;

import hub.quot736.serverrack.ServerRackBridge;
import hub.quot736.serverrack.block.DataTerminalBlock;
import hub.quot736.serverrack.block.GeneratorBlock;
import hub.quot736.serverrack.block.CreativeGeneratorBlock;
import hub.quot736.serverrack.blockentity.GeneratorBlockEntity;
import hub.quot736.serverrack.blockentity.DataTerminalBlockEntity;
import hub.quot736.serverrack.menu.TerminalMenu;
import hub.quot736.serverrack.block.GlobalServerRackBlock;
import hub.quot736.serverrack.block.ServerRackBlock;
import hub.quot736.serverrack.blockentity.ServerRackBlockEntity;
import hub.quot736.serverrack.item.ServerPartItem;
import hub.quot736.serverrack.item.ServerPartItem.Kind;
import hub.quot736.serverrack.menu.RackMenu;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

public final class ModBlocks {
    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(Registries.BLOCK, ServerRackBridge.MOD_ID);
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, ServerRackBridge.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, ServerRackBridge.MOD_ID);
    private static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, ServerRackBridge.MOD_ID);
    private static final List<Supplier<? extends Item>> TAB = new ArrayList<>();

    public static final Supplier<ServerRackBlock> SERVER_RACK = rack("server_rack", ServerRackBlock::new);
    public static final Supplier<GlobalServerRackBlock> GLOBAL_SERVER_RACK =
            rack("global_server_rack", GlobalServerRackBlock::new);

    public static final Supplier<DataTerminalBlock> DATA_TERMINAL = rack("data_terminal", DataTerminalBlock::new);

    public static final Supplier<GeneratorBlock> COAL_GENERATOR = rack("coal_generator", GeneratorBlock::new);
    public static final Supplier<CreativeGeneratorBlock> CREATIVE_GENERATOR =
            rack("creative_generator", CreativeGeneratorBlock::new);
    public static final Supplier<BlockEntityType<GeneratorBlockEntity>> GENERATOR_ENTITY =
            BLOCK_ENTITIES.register("generator", () -> new BlockEntityType<>(
                    GeneratorBlockEntity::new, COAL_GENERATOR.get(), CREATIVE_GENERATOR.get()));

    public static final Supplier<BlockEntityType<DataTerminalBlockEntity>> DATA_TERMINAL_ENTITY =
            BLOCK_ENTITIES.register("data_terminal", () -> new BlockEntityType<>(
                    DataTerminalBlockEntity::new, DATA_TERMINAL.get()));

    public static final Supplier<MenuType<TerminalMenu>> TERMINAL_MENU =
            MENUS.register("data_terminal", () -> IMenuTypeExtension.create(
                    (id, inventory, data) -> new TerminalMenu(id, null, data.readUtf(32767))));

    public static final Supplier<BlockEntityType<ServerRackBlockEntity>> SERVER_RACK_ENTITY =
            BLOCK_ENTITIES.register("server_rack", () -> new BlockEntityType<>(
                    ServerRackBlockEntity::new, SERVER_RACK.get(), GLOBAL_SERVER_RACK.get()));

    public static final Supplier<MenuType<RackMenu>> RACK_MENU =
            MENUS.register("server_rack", () -> IMenuTypeExtension.create((id, inventory, data) -> new RackMenu(id, inventory)));

    static {
        // Craftable parts, then creative-only parts (they have no recipes).
        part("cpu_basic", Kind.CPU, 2000);
        part("cpu_advanced", Kind.CPU, 500);
        part("cpu_creative", Kind.CPU, 0);
        part("ram_basic", Kind.RAM, 1000);
        part("ram_advanced", Kind.RAM, 4000);
        part("ram_creative", Kind.RAM, 8000);
        part("hdd", Kind.DRIVE, 64);
        part("ssd", Kind.DRIVE, 256);
        part("drive_creative", Kind.DRIVE, 100_000);
    }

    private ModBlocks() {}

    private static <T extends Block> Supplier<T> rack(String name, Function<BlockBehaviour.Properties, T> factory) {
        Supplier<T> block = BLOCKS.register(name, (Identifier id) -> factory.apply(BlockBehaviour.Properties.of()
                .setId(ResourceKey.create(Registries.BLOCK, id)).strength(3.5F).sound(SoundType.METAL)));
        TAB.add(ITEMS.register(name, (Identifier id) -> new BlockItem(block.get(), new Item.Properties()
                .setId(ResourceKey.create(Registries.ITEM, id)).useBlockDescriptionPrefix())));
        return block;
    }

    private static void part(String name, Kind kind, int value) {
        TAB.add(ITEMS.register(name, (Identifier id) -> new ServerPartItem(new Item.Properties()
                .setId(ResourceKey.create(Registries.ITEM, id)).stacksTo(1), kind, value)));
    }

    public static void register(IEventBus modEventBus) {
        BLOCKS.register(modEventBus);
        ITEMS.register(modEventBus);
        BLOCK_ENTITIES.register(modEventBus);
        MENUS.register(modEventBus);
        modEventBus.addListener(ModBlocks::addToCreativeTab);
    }

    private static void addToCreativeTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) {
            TAB.forEach(item -> event.accept(item.get()));
        }
    }
}

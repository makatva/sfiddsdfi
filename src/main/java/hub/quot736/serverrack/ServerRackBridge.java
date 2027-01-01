package hub.quot736.serverrack;

import com.mrcrayfish.furniture.refurbished.computer.Computer;
import hub.quot736.serverrack.access.Orgs;
import hub.quot736.serverrack.access.RackCommands;
import net.neoforged.neoforge.common.NeoForge;
import hub.quot736.serverrack.network.Shop;
import hub.quot736.serverrack.computer.BrowserProgram;
import hub.quot736.serverrack.computer.EditorProgram;
import hub.quot736.serverrack.computer.MailProgram;
import hub.quot736.serverrack.computer.MessengerProgram;
import hub.quot736.serverrack.computer.ServerRackProgram;
import hub.quot736.serverrack.network.Net;
import hub.quot736.serverrack.registry.ModBlocks;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;

@Mod(ServerRackBridge.MOD_ID)
public final class ServerRackBridge {
    public static final String MOD_ID = "server_rack_bridge";

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }

    public ServerRackBridge(IEventBus modEventBus) {
        ModBlocks.register(modEventBus);
        Orgs.register(modEventBus);
        NeoForge.EVENT_BUS.addListener(RackCommands::register);
        NeoForge.EVENT_BUS.addListener(Shop::onLogin);
        modEventBus.addListener(this::onCommonSetup);
        modEventBus.addListener(Net::register);
    }

    private void onCommonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            Computer.get().installProgram(id("server_console"), ServerRackProgram::new);
            Computer.get().installProgram(id("messenger"), MessengerProgram::new);
            Computer.get().installProgram(id("browser"), BrowserProgram::new);
            Computer.get().installProgram(id("site_editor"), EditorProgram::new);
            Computer.get().installProgram(id("mail"), MailProgram::new);
        });
    }
}

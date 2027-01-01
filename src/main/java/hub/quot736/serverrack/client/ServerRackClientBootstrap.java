package hub.quot736.serverrack.client;

import com.mrcrayfish.furniture.refurbished.computer.Display;
import hub.quot736.serverrack.ServerRackBridge;
import hub.quot736.serverrack.computer.BrowserProgram;
import hub.quot736.serverrack.computer.EditorProgram;
import hub.quot736.serverrack.computer.MailProgram;
import hub.quot736.serverrack.computer.client.MailGraphics;
import hub.quot736.serverrack.computer.MessengerProgram;
import hub.quot736.serverrack.computer.client.EditorGraphics;
import hub.quot736.serverrack.computer.ServerRackProgram;
import hub.quot736.serverrack.computer.client.BrowserGraphics;
import hub.quot736.serverrack.computer.client.MessengerGraphics;
import hub.quot736.serverrack.computer.client.RackScreen;
import hub.quot736.serverrack.computer.client.TerminalScreen;
import hub.quot736.serverrack.computer.client.ServerRackGraphics;
import hub.quot736.serverrack.registry.ModBlocks;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid = ServerRackBridge.MOD_ID, value = Dist.CLIENT)
public final class ServerRackClientBootstrap {
    private ServerRackClientBootstrap() {}

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            Display.get().bind(ServerRackProgram.class, ServerRackGraphics::new);
            Display.get().bind(MessengerProgram.class, MessengerGraphics::new);
            Display.get().bind(BrowserProgram.class, BrowserGraphics::new);
            Display.get().bind(EditorProgram.class, EditorGraphics::new);
            Display.get().bind(MailProgram.class, MailGraphics::new);
        });
    }

    @SubscribeEvent
    public static void onScreens(RegisterMenuScreensEvent event) {
        event.register(ModBlocks.RACK_MENU.get(), RackScreen::new);
        event.register(ModBlocks.TERMINAL_MENU.get(), TerminalScreen::new);
    }
}

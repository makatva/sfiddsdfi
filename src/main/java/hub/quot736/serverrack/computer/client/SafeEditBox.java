package hub.quot736.serverrack.computer.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

/** Keeps the inventory key (E) from closing the computer while typing. */
class SafeEditBox extends EditBox {
    SafeEditBox(int width, int max, String name) {
        super(Minecraft.getInstance().font, 0, 0, width, 14, Component.literal(name));
        this.setMaxLength(max);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        return super.keyPressed(event)
                || this.canConsumeInput() && event.key() != 256 && event.key() != 258;
    }
}

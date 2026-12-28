package hub.quot736.serverrack.computer;

import com.mrcrayfish.furniture.refurbished.blockentity.IComputer;
import net.minecraft.resources.Identifier;

/** The browser uses the console screen: type an address or the number of a link. */
public final class BrowserProgram extends ServerRackProgram {
    public BrowserProgram(Identifier id, IComputer computer) {
        super(id, computer);
        this.session = "web:";
        this.prompt = "www>";
    }
}

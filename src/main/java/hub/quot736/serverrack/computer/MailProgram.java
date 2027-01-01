package hub.quot736.serverrack.computer;

import com.mrcrayfish.furniture.refurbished.blockentity.IComputer;
import net.minecraft.resources.Identifier;

/** Mail with several addresses. */
public final class MailProgram extends ServerRackProgram {
    /** Client side: the selected address, empty for the main one. */
    public String box = "";

    public MailProgram(Identifier id, IComputer computer) {
        super(id, computer);
    }
}

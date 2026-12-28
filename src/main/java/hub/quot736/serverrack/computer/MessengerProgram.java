package hub.quot736.serverrack.computer;

import com.mrcrayfish.furniture.refurbished.blockentity.IComputer;
import com.mrcrayfish.furniture.refurbished.computer.Program;
import net.minecraft.resources.Identifier;

public final class MessengerProgram extends Program {
    public String log = "";
    public String pcName = "";

    public MessengerProgram(Identifier id, IComputer computer) {
        super(id, computer);
    }
}

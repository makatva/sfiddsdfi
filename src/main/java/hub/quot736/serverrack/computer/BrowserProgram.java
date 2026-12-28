package hub.quot736.serverrack.computer;

import com.mrcrayfish.furniture.refurbished.blockentity.IComputer;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;

/** The graphical web browser. */
public final class BrowserProgram extends ServerRackProgram {
    /** Client side: the open page and the addresses visited before it. */
    public String address = "";
    public String page = "title: Браузер\\ncenter: Введите адрес и нажмите Enter";
    public final List<String> back = new ArrayList<>();

    public BrowserProgram(Identifier id, IComputer computer) {
        super(id, computer);
        this.session = "web:";
    }
}

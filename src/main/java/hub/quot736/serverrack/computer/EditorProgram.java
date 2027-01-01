package hub.quot736.serverrack.computer;

import com.mrcrayfish.furniture.refurbished.blockentity.IComputer;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;

/** The site editor. It keeps the draft while the preview is shown. */
public final class EditorProgram extends BrowserProgram {
    /** Client side. */
    public final List<String> source = new ArrayList<>(List.of("header: My site", "title: Hello!"));
    public String site = "";
    public String note = "Type a domain and press Load";
    public int current;

    public EditorProgram(Identifier id, IComputer computer) {
        super(id, computer);
    }
}

package hub.quot736.serverrack.computer;

import com.mrcrayfish.furniture.refurbished.blockentity.IComputer;
import com.mrcrayfish.furniture.refurbished.computer.Program;
import com.mrcrayfish.furniture.refurbished.electricity.IElectricityNode;
import hub.quot736.serverrack.blockentity.ServerRackBlockEntity;
import hub.quot736.serverrack.network.Net;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;

import java.util.List;

public class ServerRackProgram extends Program {
    public String status = "ready";
    public String value = "";
    public int replies;
    /** Client side: the console screen, the typed commands and the connected server. */
    public final java.util.List<String> lines = new java.util.ArrayList<>();
    public final java.util.List<String> history = new java.util.ArrayList<>();
    public String session = "";
    public String prompt = "C:\\>";
    public net.minecraft.core.BlockPos server = net.minecraft.core.BlockPos.ZERO;

    public ServerRackProgram(Identifier id, IComputer computer) {
        super(id, computer);
    }

    public List<ServerRackBlockEntity> findConnectedRacks() {
        Player player = this.computer.getUser();
        if (player == null
                || !(player.level().getBlockEntity(this.computer.getComputerPos()) instanceof IElectricityNode node)) {
            return List.of();
        }
        return Net.connectedRacks(node);
    }
}

package hub.quot736.serverrack.blockentity;

import hub.quot736.serverrack.access.Orgs;
import hub.quot736.serverrack.access.Owned;
import com.mrcrayfish.furniture.refurbished.blockentity.ElectricityModuleBlockEntity;
import hub.quot736.serverrack.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;

import java.util.List;

public final class DataTerminalBlockEntity extends ElectricityModuleBlockEntity implements Owned {
    private String owner = "";
    private String label = "";
    private String network = "";
    private boolean signal;

    /** The alarm goes off when a redstone signal appears, not while it stays. */
    public void redstone(boolean now) {
        if (now && !this.signal) hub.quot736.serverrack.network.Alarm.fromTerminal(this);
        if (this.signal != now) this.setChanged();
        this.signal = now;
    }
    @Override public String owner() { return this.owner; }
    @Override public String label() { return this.label; }
    @Override public String network() { return this.network; }
    @Override public void setOwner(String value) { this.owner = value; }
    @Override public void setLabel(String value) { this.label = value; }
    @Override public void setNetwork(String value) { this.network = value; }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        this.owner = input.getStringOr("Owner", "");
        this.label = input.getStringOr("Label", "");
        this.network = input.getStringOr("Network", "");
        this.signal = input.getIntOr("Signal", 0) == 1;
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putString("Owner", this.owner);
        output.putString("Label", this.label);
        output.putString("Network", this.network);
        output.putInt("Signal", this.signal ? 1 : 0);
    }

    /** Keeps the text inside one packet. */
    private static final int MAX_DUMP = 30_000;

    public DataTerminalBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.DATA_TERMINAL_ENTITY.get(), pos, state);
    }

    @Override
    public AABB getNodeInteractBox() {
        return new AABB(-0.01, -0.01, -0.01, 1.01, 1.01, 1.01);
    }

    @Override
    public boolean isNodePowered() {
        return this.getBlockState().getValue(BlockStateProperties.POWERED);
    }

    @Override
    public void setNodePowered(boolean powered) {
        if (this.level == null || this.level.isClientSide() || this.isNodePowered() == powered) return;
        this.level.setBlock(this.worldPosition,
                this.getBlockState().setValue(BlockStateProperties.POWERED, powered), Block.UPDATE_ALL);
    }

    /**
     * Lines tagged H (rack), K (record) or M (message). An owned terminal shows only its owner's racks.
     * Private messages of other players are left out.
     */
    public String dump(String player) {
        if (!this.isNodePowered()) return "!unpowered";
        if (!(this.level instanceof ServerLevel server)) return "!empty";
        if (!Orgs.canUse(server.getServer(), this.owner, player)) return "!denied";
        List<ServerRackBlockEntity> racks = ServerRackBlockEntity.allServers(server.getServer()).stream()
                .filter(rack -> Orgs.canUse(server.getServer(), rack.owner(), player))
                .filter(rack -> this.owner.isEmpty() || rack.owner().equals(this.owner))
                .toList();
        if (racks.isEmpty()) return "!empty";

        StringBuilder out = new StringBuilder();
        for (ServerRackBlockEntity rack : racks) {
            String title = rack.label().isEmpty() ? rack.getBlockPos().toShortString() : rack.label();
            out.append("H\t=== ").append(title).append(rack.isGlobal() ? " GLOBAL " : " LOCAL ")
                    .append(rack.owner()).append(' ').append(rack.used()).append('/').append(rack.stats().records())
                    .append(' ').append(rack.heat()).append("% ===\n");
            if (!rack.password().isEmpty() && !Orgs.admin(server.getServer(), rack.owner(), player)) {
                out.append("K\tLocked with a password\n");
                continue;
            }
            rack.entries().forEach((key, value) -> out.append("K\t")
                    .append((key + " = " + value).replace('\n', ' ')).append('\n'));
            for (ServerRackBlockEntity.Message m : rack.messages()) {
                boolean visible = m.to().isEmpty()
                        || m.from().equalsIgnoreCase(player) || m.to().equalsIgnoreCase(player);
                if (!visible) continue;
                out.append("M\t[").append(m.pc()).append("] ").append(m.from());
                if (!m.to().isEmpty()) out.append(" > ").append(m.to());
                out.append(": ").append(m.text()).append('\n');
            }
            if (out.length() >= MAX_DUMP) return out.substring(0, MAX_DUMP);
        }
        return out.toString();
    }
}

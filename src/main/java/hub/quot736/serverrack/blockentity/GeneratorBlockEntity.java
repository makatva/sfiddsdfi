package hub.quot736.serverrack.blockentity;

import com.mrcrayfish.furniture.refurbished.blockentity.ElectricitySourceBlockEntity;
import hub.quot736.serverrack.block.GeneratorBlock;
import hub.quot736.serverrack.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;

/**
 * A Refurbished Furniture source node, so wires, the wrench, racks and computers work with it
 * exactly as with that mod's own generator.
 */
public final class GeneratorBlockEntity extends ElectricitySourceBlockEntity {
    /** One piece of coal runs the generator for five minutes. */
    private static final int COAL_TICKS = 5 * 60 * 20;
    private static final int MAX_FUEL = 576 * COAL_TICKS;

    private int fuel;
    private int ticks;

    public GeneratorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.GENERATOR_ENTITY.get(), pos, state);
    }

    public int fuel() { return this.fuel; }

    /** Returns how many items were used; coals is the worth of one item. */
    public int addFuel(int coals, int count) {
        int used = Math.min(count, (MAX_FUEL - this.fuel) / (coals * COAL_TICKS));
        if (used > 0) {
            this.fuel += used * coals * COAL_TICKS;
            this.setChanged();
        }
        return Math.max(0, used);
    }

    public static void tick(Level level, BlockPos pos, BlockState state, GeneratorBlockEntity generator) {
        boolean creative = state.getBlock() instanceof GeneratorBlock block && block.creative();
        boolean run = creative || generator.fuel > 0;
        // Fuel is only spent while something is wired to the generator.
        if (!creative && run && !generator.getNodeConnections().isEmpty()) {
            generator.fuel--;
            generator.setChanged();
        }
        // An overloaded network is checked again, in case wires were removed.
        if (++generator.ticks % 100 == 0 && generator.isNodeOverloaded()) generator.setNodeOverloaded(false);
        generator.setNodePowered(run);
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

    /** The whole block can be clicked with the wrench. */
    @Override
    public AABB getNodeInteractBox() {
        return new AABB(-0.01, -0.01, -0.01, 1.01, 1.01, 1.01);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        this.fuel = input.getIntOr("Fuel", 0);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putInt("Fuel", this.fuel);
    }
}

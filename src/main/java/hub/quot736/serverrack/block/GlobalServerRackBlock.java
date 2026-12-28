package hub.quot736.serverrack.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.block.BaseEntityBlock;

/** Serves every computer in the world. It only needs electricity and parts. */
public final class GlobalServerRackBlock extends ServerRackBlock {
    public static final MapCodec<GlobalServerRackBlock> GLOBAL_CODEC = simpleCodec(GlobalServerRackBlock::new);

    public GlobalServerRackBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() { return GLOBAL_CODEC; }
}

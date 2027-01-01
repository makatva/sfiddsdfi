package hub.quot736.serverrack.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.block.BaseEntityBlock;

public final class CreativeGeneratorBlock extends GeneratorBlock {
    public static final MapCodec<CreativeGeneratorBlock> CODEC = simpleCodec(CreativeGeneratorBlock::new);

    public CreativeGeneratorBlock(Properties properties) {
        super(properties);
    }

    @Override
    public boolean creative() { return true; }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }
}

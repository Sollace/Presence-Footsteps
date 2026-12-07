package eu.ha3.presencefootsteps.api;

import org.jetbrains.annotations.Nullable;

import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

public interface DerivedBlock {
    static BlockState getBaseOf(BlockState state, LevelReader level) {
        return ((DerivedBlock)state.getBlock()).getBaseBlockState(level);
    }

    BlockState getBaseBlockState(LevelReader level);

    interface Settings {
        @Nullable
        Block getBaseBlock();

        void setBaseBlock(Block block);
    }
}

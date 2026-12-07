package eu.ha3.presencefootsteps.world;

import java.util.Arrays;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Stream;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Util;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;

public class HeuristicStateLookup {
    private final Function<Block, Optional<Block>> leafBlockCache = Util.memoize(block -> {
        return Stream.of(BuiltInRegistries.BLOCK.getKey(block).getPath())
            .flatMap(id -> Arrays.stream(id.split("_")))
            .flatMap(part -> BuiltInRegistries.BLOCK.getOptional(Identifier.parse(part + "_leaves")).stream())
            .findFirst();
    });

    @Nullable
    public Block getMostSimilar(Block block, LevelReader level) {
        // TODO: Clean this up
        var stepSound = block.defaultBlockState().getSounds(level).stepSound().orElse(null);
        var grassStepSound = SoundEvents.GRASS.stepSound().orElse(null);
        if (grassStepSound != null && stepSound != null && stepSound.value().equals(grassStepSound.value())) {
            return leafBlockCache.apply(block).orElse(null);
        }
        return null;
    }
}

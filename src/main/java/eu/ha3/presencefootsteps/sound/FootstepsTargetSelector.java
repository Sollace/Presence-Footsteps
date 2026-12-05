package eu.ha3.presencefootsteps.sound;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Stream;

import com.google.common.collect.Streams;

import eu.ha3.presencefootsteps.config.EntitySelector;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.AgeableWaterCreature;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.entity.player.Player;

public final class FootstepsTargetSelector {
    private static final int MAX_TARGET_RANGE = 16;
    private static final int MAX_SQUARED_TARGET_RANGE = Mth.square(MAX_TARGET_RANGE);

    private final SoundEngine engine;

    private final Predicate<Entity> playerPredicate = this::test;
    private final Predicate<Entity> entityPredicate = playerPredicate.and(e -> !(e instanceof Player));

    private final Comparator<Entity> idSort = Comparator.comparingInt(Entity::getId);

    private final Set<SoundSource> sources = new HashSet<>();
    private final Predicate<? super Entity> overlapSelector = e -> sources.add(new SoundSource(e.getType(), e.blockPosition()));

    public FootstepsTargetSelector(SoundEngine engine) {
        this.engine = engine;
    }

    private boolean test(Entity e) {
        return !e.equals(engine.cameraEntity)
                && e instanceof LivingEntity l
                && !(e instanceof AgeableWaterCreature)
                && !(e instanceof Shulker || e instanceof ArmorStand)
                && engine.getConfig().getEntitySelector().test(e)
                && !e.isPassenger()
                && !l.isSleeping()
                && !e.isSpectator()
                && !e.isSilent()
                && !engine.getConfig().isIgnoredForFootsteps(e.getType())
                && e.distanceToSqr(engine.cameraEntity) <= MAX_SQUARED_TARGET_RANGE
                && !engine.getIsolator().golems().contains(e.getType())
                && ((StepSoundSource) e).getStepGenerator(engine) != null;
    }

    /*public Stream<? extends Entity> getTargets() {
        return Streams.concat(
                // The camera entity has highest priority
                Stream.of(engine.cameraEntity).filter(playerPredicate),
                // Other players have second highest
                engine.cameraEntity.level().players().stream().filter(playerPredicate),
                // Other entities at the bottom are the first to fall off when hitting the limit
                engine.getConfig().getEntitySelector() == EntitySelector.PLAYERS_ONLY
                        ? Stream.empty()
                        : engine.cameraEntity.level().getEntities(engine.cameraEntity, engine.cameraEntity.getBoundingBox().inflate(MAX_TARGET_RANGE), entityPredicate).stream()
        ).limit(engine.getConfig().getMaxSteppingEntities());
    }*/

    public Stream<? extends Entity> getTargets() {
        sources.clear();
        final List<? extends Entity> entities = engine.getConfig().getEntitySelector() == EntitySelector.PLAYERS_ONLY ? List.of() : engine.cameraEntity.level()
                .getEntities(engine.cameraEntity, engine.cameraEntity.getBoundingBox().inflate(16), entityPredicate);
        final List<? extends Player> players = engine.cameraEntity.level().players().stream().filter(playerPredicate).toList();

        return Streams.concat(Stream.of(engine.cameraEntity),
                players.size() < engine.getConfig().getMaxSteppingEntities() ? players.stream() : players.stream(),
                entities.size() < engine.getConfig().getMaxSteppingEntities() ? entities.stream() : entities.stream()
        ).limit(engine.getConfig().getMaxSteppingEntities());
    }

    private record SoundSource(EntityType<?> type, BlockPos pos) {}
}

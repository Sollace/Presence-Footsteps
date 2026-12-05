package eu.ha3.presencefootsteps.sound;

import java.util.Optional;

import org.jetbrains.annotations.Nullable;

import eu.ha3.presencefootsteps.PresenceFootsteps;
import eu.ha3.presencefootsteps.sound.generator.StepSoundGenerator;
import net.minecraft.world.entity.LivingEntity;

public interface StepSoundSource {
    @Nullable
    StepSoundGenerator getStepGenerator(SoundEngine engine);

    boolean isStepBlocked();

    final class Container implements StepSoundSource {
        private Optional<StepSoundGenerator> stepSoundGenerator;
        @Nullable
        private Isolator cachedIsolator;

        private final LivingEntity entity;

        public Container(LivingEntity entity) {
            this.entity = entity;
        }

        @Override
        public StepSoundGenerator getStepGenerator(SoundEngine engine) {
            Isolator iso = engine.getIsolator();

            if (stepSoundGenerator == null || iso != cachedIsolator) {
                cachedIsolator = iso;
                stepSoundGenerator = iso.locomotions().lookup(entity).supplyGenerator(entity, engine);
            }
            return stepSoundGenerator.orElse(null);
        }

        @Override
        public boolean isStepBlocked() {
            if (!entity.level().isClientSide() && entity.level().getServer().isPublished()) {
                return false; // We don't block server-produced sound because this can impact other players in lan games if their config/mod install doesn't match
            }
            SoundEngine engine = PresenceFootsteps.getInstance().getEngine();
            return engine.isEnabledFor(entity) && getStepGenerator(engine) != null;
        }
    }
}

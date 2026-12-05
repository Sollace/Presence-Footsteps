package eu.ha3.presencefootsteps.sound.player;

import java.util.Objects;
import java.util.Random;

import org.jetbrains.annotations.Nullable;

import eu.ha3.presencefootsteps.util.PlayerUtil;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import eu.ha3.presencefootsteps.PresenceFootsteps;
import eu.ha3.presencefootsteps.sound.Options;
import eu.ha3.presencefootsteps.sound.SoundEngine;
import eu.ha3.presencefootsteps.sound.StepSoundSource;
import eu.ha3.presencefootsteps.sound.generator.StepSoundGenerator;

/**
 * A Library that can also play sounds and default footsteps.
 *
 * @author Hurry
 */
public final class ImmediateSoundPlayer implements SoundPlayer {
    private final Random random = new Random();
    private final SoundEngine engine;

    private final Int2ObjectMap<UncappedSoundInstance> bufferedSounds = new Int2ObjectOpenHashMap<>();

    public ImmediateSoundPlayer(SoundEngine engine) {
        this.engine = engine;
    }

    @Override
    public Random getRNG() {
        return random;
    }

    @Override
    public void playSound(LivingEntity location, String soundName, float volume, float pitch, Options options) {
        volume *= options.getOrDefault("volume_percentage", 1F);
        pitch *= options.getOrDefault("pitch_percentage", 1F);

        Minecraft mc = Minecraft.getInstance();
        double distance = mc.gameRenderer.mainCamera().position().distanceToSqr(location.position());

        volume *= engine.getVolumeForSource(location);
        pitch /= ((PlayerUtil.getScale(location) - 1) * 0.6F) + 1;

        @Nullable
        StepSoundGenerator generator = ((StepSoundSource) location).getStepGenerator(engine);
        if (generator != null) {
            float tickDelta = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
            volume *= generator.getLocalVolume(tickDelta);
            pitch *= generator.getLocalPitch(tickDelta);
        }

        Identifier soundid = PresenceFootsteps.withDefaultNamespace(soundName);
        if (!PlayerUtil.isClientPlayer(location)) {
            soundid = UncappedSoundInstance.getMonoSoundId(soundid, mc.getSoundManager());
        }
        UncappedSoundInstance sound = new UncappedSoundInstance(soundid, volume, pitch, location, distance);

        bufferedSounds.compute(sound.getUniqueId(), (_, existing) -> {
            return existing == null || sound.distance < existing.distance ? sound : existing;
        });
    }

    @Override
    public void think() {
        int soundsPlayed = bufferedSounds.size();
        engine.setSoundsPlayed(soundsPlayed);
        if (soundsPlayed == 0) {
            return;
        }
        SoundManager sm = Minecraft.getInstance().getSoundManager();
        bufferedSounds.values().forEach(sound -> {
            if (sound.delay > 100) {
                sm.playDelayed(sound, sound.delay);
            } else {
                sm.play(sound);
            }
        });

        bufferedSounds.clear();
    }

    public static class UncappedSoundInstance extends SimpleSoundInstance {
        protected final double distance;
        protected final int delay;

        public UncappedSoundInstance(Identifier soundId, float volume, float pitch, Entity entity, double distance) {
            super(soundId,
                    entity.getSoundSource(),
                    volume, pitch, entity.getRandom(), false, 0,
                    SoundInstance.Attenuation.LINEAR,
                    entity.getX(),
                    entity.getY(),
                    entity.getZ(),
                    false);
            this.distance = distance;
            this.delay = distance > 100 ? (int) Math.floor(Math.sqrt(distance) / 2) : 0;
        }

        public int getUniqueId() {
            return Objects.hash(
                    getIdentifier(),
                    getSource(),
                    (int)(volume / 10), (int)pitch / 100, (int)getX() / 10, (int)getY() / 10, (int)getZ() / 10,
                    isRelative(),
                    delay
            );
        }

        public float getMaxVolume() {
            return 3;
        }

        public static Identifier getMonoSoundId(Identifier id, SoundManager sm) {
            Identifier monoId = Identifier.fromNamespaceAndPath(id.getNamespace() + "mono", id.getPath());
            // Switch to mono if playing another player and a mono sound is available
            return sm.getSoundEvent(monoId) == null ? id : monoId;
        }
    }
}

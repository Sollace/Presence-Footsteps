package eu.ha3.presencefootsteps.sound.acoustics;

import eu.ha3.presencefootsteps.PresenceFootsteps;
import eu.ha3.presencefootsteps.sound.Options;
import eu.ha3.presencefootsteps.sound.State;
import eu.ha3.presencefootsteps.sound.player.SoundPlayer;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.sounds.BlockSoundSet;
import net.minecraft.world.level.block.state.BlockState;
import eu.ha3.presencefootsteps.world.Association;
import eu.ha3.presencefootsteps.world.SoundsKey;

import java.util.Map;
import java.util.Optional;

public class AcousticsPlayer implements AcousticLibrary {
    private final Map<Identifier, Acoustic> acoustics = new Object2ObjectOpenHashMap<>();

    private final SoundPlayer soundPlayer;

    public AcousticsPlayer(SoundPlayer soundPlayer) {
        this.soundPlayer = soundPlayer;
    }

    @Override
    public boolean load(Map<Identifier, Acoustic> acoustics) {
        acoustics.forEach(this::addAcoustic);
        return !acoustics.isEmpty();
    }

    public void addAcoustic(Identifier id, Acoustic acoustic) {
        if (this.acoustics.put(id, acoustic) != null) {
            PresenceFootsteps.LOGGER.info("Duplicate acoustic: " + id);
        }
        acoustic.sounds().forEach(sound -> {
            Minecraft mc = Minecraft.getInstance();
            Identifier soundId = PresenceFootsteps.withDefaultNamespace(sound.getValue());
            if (mc.getSoundManager().getSoundEvent(soundId) == null) {
                PresenceFootsteps.LOGGER.warn("Invalid or unknown sound {} in acoustic {}.{}", soundId, id, sound.getKey());
            }
        });
    }

    @Override
    public void playStep(Association association, State event, Options options) {
        if (association.isSilent()) {
            return;
        }

        if (association.dry().isResult() && !association.dry().isVanilla()) {
            playAcoustic(association.source(), association.dry(), event, options);
        } else {
            playVanillaStep(association, options);
        }

        if (association.wet().isEmitter() && Options.WET_VOLUME_OPTIONS.get("volume_percentage") > 0.1F) {
            playAcoustic(association.source(), association.wet(), event, options.and(Options.WET_VOLUME_OPTIONS));
        }

        if (association.foliage().isEmitter() && Options.FOLIAGE_VOLUME_OPTIONS.get("volume_percentage") > 0.1F) {
            playAcoustic(association.source(), association.foliage(), event, options.and(Options.FOLIAGE_VOLUME_OPTIONS));
        }
    }

    @SuppressWarnings("deprecation")
    private void playVanillaStep(Association association, Options options) {
        if (association.state().liquid()) {
            return;
        }

        BlockState above = association.source().level().getBlockState(association.pos().above());
        BlockSoundSet soundType = (above.is(Blocks.SNOW) ? above : association.state()).getSounds(association.source().level());

        Optional<Holder<SoundEvent>> stepSound = soundType.stepSound();
        if (stepSound.isPresent()) {
            soundPlayer.playSound(association.source(),
                    stepSound.get().value().location().toString(),
                    soundType.volume() * 0.15F,
                    soundType.pitch(),
                    options
            );
        }
    }

    @Override
    public void playAcoustic(LivingEntity location, SoundsKey sounds, State event, Options inputOptions) {
        for (Identifier acousticName : sounds.names()) {
            Acoustic acoustic = acoustics.get(acousticName);
            if (acoustic == null) {
                PresenceFootsteps.LOGGER.warn("Tried to play a missing acoustic: " + acousticName);
            } else {
                acoustic.playSound(soundPlayer, location, event, inputOptions);
            }
        }
    }

    @Override
    public void think() {
        soundPlayer.think();
    }

}
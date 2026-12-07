package eu.ha3.presencefootsteps;

import java.util.*;

import org.jetbrains.annotations.Nullable;

import eu.ha3.presencefootsteps.api.DerivedBlock;
import eu.ha3.presencefootsteps.sound.SoundEngine;
import eu.ha3.presencefootsteps.sound.generator.Locomotion;
import eu.ha3.presencefootsteps.world.PrimitiveLookup;
import eu.ha3.presencefootsteps.world.SoundsKey;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.core.registries.ClientRegistries;
import net.minecraft.client.gui.components.debug.DebugGroups;
import net.minecraft.client.gui.components.debug.DebugScreenDisplayer;
import net.minecraft.client.gui.components.debug.DebugScreenEntry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

public class PFDebugHud implements DebugScreenEntry {
    public static final ResourceKey<DebugScreenEntry> ID = ResourceKey.create(ClientRegistries.DEBUG_SCREEN_ENTRY, PresenceFootsteps.id("presence_footsteps_sounds"));

    private final SoundEngine engine;

    PFDebugHud(SoundEngine engine) {
        this.engine = engine;
    }

    @Override
    public boolean isAllowed(boolean reducedDebugInfo) {
        return true;
    }

    @Override
    public void display(DebugScreenDisplayer finalList, @Nullable Level world, @Nullable LevelChunk clientChunk, @Nullable LevelChunk chunk) {
        Minecraft client = Minecraft.getInstance();

        PFConfig config = engine.getConfig();

        finalList.addToGroup(DebugGroups.MISC, List.of(
                "",
                ChatFormatting.UNDERLINE + "Presence Footsteps " + FabricLoader.getInstance().getModContainer("presencefootsteps").get().getMetadata().getVersion(),
                String.format("Enabled: %s, Multiplayer: %s, Running: %s", config.getEnabled(), config.getEnabledMP(), engine.isRunning(client)),
                String.format("Volume[Global: %s%%, Wet: %s%%, Foliage: %s%%]",
                        config.getGlobalVolume(),
                        config.wetSoundsVolume.get(),
                        config.foliageSoundsVolume.get()
                ),
                String.format("Entities[Hostile: %s%%, Passive: %s%%], Players[Client: %s%%, Other: %s%% ], ",
                        config.hostileEntitiesVolume.get(),
                        config.passiveEntitiesVolume.get(),
                        config.clientPlayerVolume.get(),
                        config.otherPlayerVolume.get()
                ),
                String.format("Max Targets: %s", config.getMaxSteppingEntities()),
                String.format("Unique Sounds Being Played: %s", engine.getSoundsPlayedLastTick()),
                String.format("Stepping Mode: %s, Targeting Mode: %s, Footwear: %s", config.getLocomotion() == Locomotion.NONE
                        ? String.format("AUTO (%sDETECTED %s%s)", ChatFormatting.BOLD, Locomotion.forPlayer(client.player, Locomotion.NONE), ChatFormatting.RESET)
                        : config.getLocomotion(), config.getEntitySelector(), config.getEnabledFootwear()),
                String.format("Has Resource Pack: %s%s", engine.hasData() ? ChatFormatting.GREEN : ChatFormatting.RED, engine.hasData())
        ));

        if (client.hitResult instanceof BlockHitResult blockHit && blockHit.getType() == HitResult.Type.BLOCK && client.level != null) {
            BlockPos pos = blockHit.getBlockPos();
            BlockState state = client.level.getBlockState(pos);
            BlockPos above = pos.above();

            BlockState base = DerivedBlock.getBaseOf(state, client.level);
            boolean hasRain = client.level.isRaining() && client.level.getBiome(above).value().getPrecipitationAt(above, client.level.getSeaLevel()) == Biome.Precipitation.RAIN;
            boolean hasLava = client.level.getBlockState(above).getFluidState().is(FluidTags.LAVA);
            boolean hasWater = client.level.isRainingAt(above)
                    || state.getFluidState().is(FluidTags.WATER)
                    || client.level.getBlockState(above).getFluidState().is(FluidTags.WATER);

            finalList.addToGroup(DebugGroups.LOOKING_AT_BLOCK, List.of("", ChatFormatting.UNDERLINE + "Targeted Block Sounds Like"));

            if (!base.isAir()) {
                finalList.addToGroup(DebugGroups.LOOKING_AT_BLOCK, BuiltInRegistries.BLOCK.getKey(base.getBlock()).toString());
            }
            var sounds = state.getSounds(client.level);
            var stepSound = sounds.stepSound().map(Holder::value).orElse(null);
            finalList.addToGroup(DebugGroups.LOOKING_AT_BLOCK, List.of(
                    String.format(Locale.ENGLISH, "Primitive Key: %s", PrimitiveLookup.getKey(sounds)),
                    "Surface Condition: " + (
                            hasLava ? ChatFormatting.RED + "LAVA"
                                    : hasWater ? ChatFormatting.BLUE + "WET"
                                    : hasRain ? ChatFormatting.GRAY + "SHELTERED" : ChatFormatting.GRAY + "DRY"
                    )
            ));
            finalList.addToGroup(DebugGroups.LOOKING_AT_BLOCK, renderSoundList("Step Sounds[B]", engine.getIsolator().blocks(EntityTypes.PLAYER).getAssociations(state)));
            finalList.addToGroup(DebugGroups.LOOKING_AT_BLOCK, renderSoundList("Step Sounds[P]", stepSound == null ? Map.of() : engine.getIsolator().primitives().getAssociations(stepSound)));
            finalList.addToGroup(DebugGroups.LOOKING_AT_BLOCK, "");
        }

        if (client.hitResult instanceof EntityHitResult ehr && ehr.getEntity() != null) {
            finalList.addToGroup(DebugGroups.LOOKING_AT_ENTITY, String.format("Targeted Entity Step Mode: %s", engine.getIsolator().locomotions().lookup(ehr.getEntity())));
            finalList.addToGroup(DebugGroups.LOOKING_AT_ENTITY, renderSoundList("Step Sounds[G]", engine.getIsolator().golems().getAssociations(ehr.getEntity().getType())));
        }
    }

    private List<String> renderSoundList(String title, Map<String, SoundsKey> sounds) {
        if (sounds.isEmpty()) {
            return List.of();
        }
        List<String> list = new ArrayList<>();
        StringBuilder combinedList = new StringBuilder(ChatFormatting.UNDERLINE + title + ChatFormatting.RESET + ": [ ");
        boolean first = true;
        for (var entry : sounds.entrySet()) {
            if (!first) {
                combinedList.append(" / ");
            }
            first = false;

            if (!entry.getKey().isEmpty()) {
                combinedList.append(entry.getKey()).append(":");
            }
            combinedList.append(entry.getValue().raw());
        }
        combinedList.append(" ]");
        list.add(combinedList.toString());

        if (!list.isEmpty()) {
            return list;
        }

        if (sounds.isEmpty()) {
            list.add(SoundsKey.UNASSIGNED.raw());
        } else {
            sounds.forEach((key, value) -> {
                list.add((key.isEmpty() ? "default" : key) + ": " + value.raw());
            });
        }

        return list;
    }
}

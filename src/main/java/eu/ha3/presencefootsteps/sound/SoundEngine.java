package eu.ha3.presencefootsteps.sound;

import java.lang.ref.WeakReference;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import org.jetbrains.annotations.Nullable;

import com.mojang.datafixers.util.Either;
import com.mojang.datafixers.util.Unit;

import eu.ha3.presencefootsteps.PFConfig;
import eu.ha3.presencefootsteps.PresenceFootsteps;
import eu.ha3.presencefootsteps.sound.player.ImmediateSoundPlayer;
import eu.ha3.presencefootsteps.util.PlayerUtil;
import eu.ha3.presencefootsteps.world.Solver;
import net.minecraft.CrashReport;
import net.minecraft.CrashReportCategory;
import net.minecraft.ReportedException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.core.registries.ClientRegistries;
import net.minecraft.client.gui.components.debug.DebugScreenEntry;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.profiling.Profiler;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import eu.ha3.presencefootsteps.world.PFSolver;

public class SoundEngine implements PreparableReloadListener {
    public static final Identifier ID = PresenceFootsteps.id("sounds");
    public static final ResourceKey<DebugScreenEntry> DEBUG_VISUALISER_ID = ResourceKey.create(ClientRegistries.DEBUG_SCREEN_ENTRY, PresenceFootsteps.id("presence_footsteps_sound_visualiser"));

    private static final int MAX_CACHE_TIME = 5;

    private int tickCounter;
    private WeakReference<ClientLevel> level = new WeakReference<>(null);

    private Isolator isolator = new Isolator(this);
    private final PFSolver solver = new PFSolver(this);
    final ImmediateSoundPlayer soundPlayer = new ImmediateSoundPlayer(this);

    private final PFConfig config;

    private int soundsPlayed;

    @Nullable
    Entity cameraEntity;

    private final FootstepsTargetSelector targetSelector = new FootstepsTargetSelector(this);

    public SoundEngine(PFConfig config) {
        this.config = config;
    }

    public float getVolumeForSource(LivingEntity source) {
        float volume = config.getGlobalVolume() / 100F;

        if (source instanceof Player) {
            if (PlayerUtil.isClientPlayer(source)) {
                volume *= config.clientPlayerVolume.getPercentage();
            } else {
                volume *= config.otherPlayerVolume.getPercentage();
            }
        } else if (source instanceof Monster) {
            volume *= config.hostileEntitiesVolume.getPercentage();
        } else {
            volume *= config.passiveEntitiesVolume.getPercentage();
        }

        var generator = ((StepSoundSource) source).getStepGenerator(this);
        float runningProgress = generator == null ? 0 : generator.getMotionTracker().getSpeedScalingRatio(source);

        return volume * (1F + ((config.getRunningVolumeIncrease() / 100F) * runningProgress));
    }


    public int getSoundsPlayedLastTick() {
        return soundsPlayed;
    }

    public void setSoundsPlayed(int soundsPlayed) {
        this.soundsPlayed = soundsPlayed;
    }

    public Isolator getIsolator() {
        return isolator;
    }

    public Solver getSolver() {
        return solver;
    }

    public PFConfig getConfig() {
        return config;
    }

    public void reload() {
        if (config.getEnabled()) {
            reloadEverything(Minecraft.getInstance().getResourceManager());
        } else {
            shutdown();
        }
    }

    public boolean isEnabledFor(Entity entity) {
        if (!config.isExclusiveMode() && !(entity instanceof Player)) {
            return false;
        }
        return hasData() && isRunning(Minecraft.getInstance()) && config.getEntitySelector().test(entity);
    }

    public boolean hasData() {
        return !isolator.empty();
    }

    public boolean isRunning(Minecraft client) {
        return !client.isPaused() && isActive(client);
    }

    public boolean isActive(Minecraft client) {
        return hasData()
                && config.getEnabled()
                && (client.isLocalServer() || config.getEnabledMP());
    }

    public void onFrame(Minecraft client, Entity cameraEntity) {
        if (isRunning(client)) {
            tickCounter = (tickCounter + 1) % MAX_CACHE_TIME;
            if (tickCounter == 0 || client.level != level.get()) {
                level = new WeakReference<>(client.level);
                solver.clearCaches();
            }

            this.cameraEntity = cameraEntity;
            targetSelector.getTargets().forEach(e -> {
                try {
                    ((StepSoundSource) e).getStepGenerator(this).generateFootsteps();
                } catch (Throwable t) {
                    CrashReport report = CrashReport.forThrowable(t, "Generating PF sounds for entity");
                    CrashReportCategory section = report.addCategory("Entity being ticked");
                    if (e == null) {
                        section.setDetail("Entity Type", "null");
                    } else {
                        e.fillCrashReportCategory(section);
                        section.setDetail("Entity's Locomotion Type", isolator.locomotions().lookup(e));
                        section.setDetail("Entity is Golem", isolator.golems().contains(e.getType()));
                    }
                    config.populateCrashReport(report.addCategory("PF Configuration"));
                    throw new ReportedException(report);
                }
            });

            isolator.acoustics().think(); // Delayed sounds
        }
    }

    public boolean onSoundRecieved(ClientboundSoundPacket packet) {
        @Nullable Holder<SoundEvent> event = packet.getSound();

        if (event == null || !isActive(Minecraft.getInstance())) {
            return false;
        }

        var sound = Either.unwrap(event.unwrap().mapBoth(i -> i.identifier(), i -> i.location()));

        // In exclusive mode, if playing sounds for entities, prevent entity sounds from being played from the server
        if (config.isExclusiveMode() && (
                (config.preventHorseGallopingSounds.get() && SoundSourceUtil.isHorseGallopingSound(sound))
                || (config.getEntitySelector().getAffectedSources().contains(packet.getSource()) && SoundSourceUtil.isStepSound(sound))
        )) {
            return true;
        }

        var stepAtPos = SoundSourceUtil.getStepSoundAtPosition(BlockPos.containing(packet.getX(), packet.getY() - 1, packet.getZ()));

        // In multi-player prevent step sounds from other players from being played
        return SoundSourceUtil.isPlayerStepSound(packet.getSource(), sound, stepAtPos);
    }

    @Override
    public CompletableFuture<Void> reload(SharedState store, Executor prepareExecutor, PreparableReloadListener.PreparationBarrier fence, Executor applyExecutor) {
        return fence.wait(Unit.INSTANCE).thenRunAsync(() -> {
            ProfilerFiller profiler = Profiler.get();
            profiler.push("Reloading PF Sounds");
            reloadEverything(store.resourceManager());
            profiler.pop();
        }, applyExecutor);
    }

    public void reloadEverything(ResourceManager manager) {
        isolator = new Isolator(this).load(manager);
    }

    public void shutdown() {
        isolator = new Isolator(this);
    }
}

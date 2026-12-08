package com.mint.goetyoutlands.client.sound;

import com.mint.goetyoutlands.Register.ModSounds;
import com.mint.goetyoutlands.common.entity.OutlandsChimera;
import com.mint.goetyoutlands.goety_outlands;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;

@OnlyIn(Dist.CLIENT)
@Mod.EventBusSubscriber(modid = goety_outlands.MOD_ID, value = Dist.CLIENT)
public final class OutlandsChimeraBattleMusic extends AbstractTickableSoundInstance {
    private static final int RANGE = 56, FADE_STEPS = 40;
    @Nullable private static OutlandsChimeraBattleMusic current;
    private static boolean nearby;
    private static int retryTicks;
    private boolean wanted = true;
    private int gain = 2;

    private OutlandsChimeraBattleMusic() {
        super(ModSounds.BATTLE_MUSIC.get(), SoundSource.MUSIC, SoundInstance.createUnseededRandom());
        relative = true;
        attenuation = SoundInstance.Attenuation.NONE;
        looping = true;
        volume = (float)gain / FADE_STEPS;
    }

    // Aggregate already-ticking bosses; the channel belongs to the listener, not the first boss or target.
    @SubscribeEvent
    public static void hearBattle(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof OutlandsChimera boss) || !boss.level().isClientSide || nearby
                || !boss.isInBattle() || !boss.isAlive() || boss.isSilent()) return;
        var player = Minecraft.getInstance().player;
        if (player != null && player.isAlive() && player.level() == boss.level() && player.distanceToSqr(boss) <= RANGE * RANGE) nearby = true;
    }

    @SubscribeEvent
    public static void clientTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.START) { nearby = false; return; }
        if (!nearby && current == null) { retryTicks = 0; return; }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.options.getSoundSourceVolume(SoundSource.MUSIC) == 0
                || mc.options.getSoundSourceVolume(SoundSource.MASTER) == 0) { clear(mc); return; }
        if (mc.isPaused()) return;
        var sounds = mc.getSoundManager();
        if (current != null) {
            if (!current.isStopped() && sounds.isActive(current)) { current.wanted = nearby; return; }
            current = null;
        }
        if (!nearby) return;
        if (retryTicks > 0) { --retryTicks; return; }
        var next = new OutlandsChimeraBattleMusic();
        sounds.play(next);
        if (sounds.isActive(next)) {
            current = next;
            mc.getMusicManager().stopPlaying();
        } else retryTicks = 20; // Device reload or no streaming channel available.
    }

    @Override public void tick() {
        gain = wanted ? Math.min(FADE_STEPS, gain + 2) : Math.max(0, gain - 1);
        volume = (float)gain / FADE_STEPS;
        if (gain == 0) stop();
    }

    @SubscribeEvent
    public static void backgroundMusic(PlaySoundEvent event) {
        var sound = event.getSound();
        if (current == null || current.isStopped() || sound == null || sound.getSource() != SoundSource.MUSIC
                || !"minecraft".equals(sound.getLocation().getNamespace())) return;
        // Suppress only vanilla's scheduled background song, never records, weapons or another mod's channels.
        Minecraft mc = Minecraft.getInstance();
        var selection = mc.getSituationalMusic();
        if (selection.getEvent().value().getLocation().equals(sound.getLocation()) && mc.getMusicManager().isPlayingMusic(selection)) event.setSound(null);
    }

    @SubscribeEvent
    public static void unload(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) clear(Minecraft.getInstance());
    }

    private static void clear(Minecraft mc) {
        if (current != null) {
            current.stop();
            mc.getSoundManager().stop(current);
            current = null;
        }
        nearby = false;
        retryTicks = 0;
    }
}

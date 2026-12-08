package com.mint.goetyoutlands.client.sound;

import com.mint.goetyoutlands.Register.ModSounds;
import com.mint.goetyoutlands.common.entity.OutlandsChimera;
import com.mint.goetyoutlands.goety_outlands;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.RegistryObject;

/** A channel belongs to one tracked boss and one sound window, never to a renderer or a global stop-sound. */
@OnlyIn(Dist.CLIENT)
@Mod.EventBusSubscriber(modid=goety_outlands.MOD_ID,value=Dist.CLIENT)
public final class OutlandsChimeraLoop extends AbstractTickableSoundInstance {
    private enum Window {
        GUN_FIRST(ModSounds.MACHINE_GUN,"gun",.75f), GUN_SECOND(ModSounds.MACHINE_GUN,"gun",.75f),
        BEAM(ModSounds.LASER,"muzzle",.2f), JETS(ModSounds.QUAD_FLAME,null,.75f);
        final RegistryObject<SoundEvent> sound;
        final String socket;
        final float gain;
        Window(RegistryObject<SoundEvent> sound,String socket,float gain){this.sound=sound;this.socket=socket;this.gain=gain;}
    }
    private final OutlandsChimera mob;
    private final Window window;
    private final long start;
    private final Vec3 jetCentre;

    private OutlandsChimeraLoop(OutlandsChimera mob,Window window){
        super(window.sound.get(),SoundSource.HOSTILE,SoundInstance.createUnseededRandom());
        this.mob=mob;this.window=window;start=mob.actionStartTick();looping=true;
        jetCentre=window==Window.JETS ? mob.soundOffset("quad_nozzle_fl").add(mob.soundOffset("quad_nozzle_fr"))
            .add(mob.soundOffset("quad_nozzle_ml")).add(mob.soundOffset("quad_nozzle_mr")).scale(.25) : Vec3.ZERO;
        updateSource();
    }
    private static Window window(OutlandsChimera mob){
        if(!mob.isAlive() || mob.isRemoved() || mob.isSilent())return null;
        float t=mob.age(0);
        return switch(mob.action()){
            case GUN -> t>=13 && t<38?Window.GUN_FIRST:t>=43 && t<68?Window.GUN_SECOND:null;
            case LASER -> t>=19 && t<50?Window.BEAM:null;
            case QUAD -> t>=11 && t<56?Window.JETS:null;
            default -> null;
        };
    }
    @SubscribeEvent public static void onMobTick(LivingEvent.LivingTickEvent event){
        if(!(event.getEntity() instanceof OutlandsChimera mob) || !mob.level().isClientSide)return;
        Window w=window(mob);
        long key=w==null?0:(mob.actionStartTick()<<3)|(w.ordinal()+1);
        if(mob.changeClientSoundWindow(key) && w!=null)Minecraft.getInstance().getSoundManager().play(new OutlandsChimeraLoop(mob,w));
    }
    private void updateSource(){
        Vec3 offset=window==Window.JETS?jetCentre:mob.soundOffset(window.socket);
        x=mob.getX()+offset.x;y=mob.getY()+offset.y;z=mob.getZ()+offset.z;
        volume=window.gain;
        if(window==Window.JETS)volume*=Mth.clamp((56-mob.age(0))/6.4f,0,1);
    }
    @Override public void tick(){
        if(Minecraft.getInstance().level!=mob.level() || mob.actionStartTick()!=start || window(mob)!=window){stop();return;}
        updateSource();
    }
}

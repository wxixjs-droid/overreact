package overreact;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Avatar;
import overreact.Settings.Reaction;
import static overreact.Settings.Option.*;

final class ReactionSounds {
    private static final Map<String,SoundEvent> sounds=new HashMap<>();
    private static final EnumMap<Reaction,Integer> previews=new EnumMap<>(Reaction.class);
    private static SimpleSoundInstance lastPreview;
    private static long lastNearby;

    private static SoundEvent sound(Settings config,Reaction reaction,boolean voice,long choice) {
        String key=voice?VoiceBank.cue(config.voice(),reaction,choice):reaction.name().toLowerCase(Locale.ROOT);
        return sounds.computeIfAbsent(key,name->SoundEvent.createVariableRangeEvent(Client.id(name)));
    }

    private static float volume(Settings config) {
        return config.on(SOUNDS)?(float)(config.get(VOLUME)*.007):0;
    }

    static void stopPreview() {
        if (lastPreview!=null) Minecraft.getInstance().getSoundManager().stop(lastPreview);
        lastPreview=null;
    }

    static void audition(Settings config,Reaction reaction) {
        previews.clear();
        preview(config,reaction);
    }

    static void preview(Settings config,Reaction reaction) {
        var manager=Minecraft.getInstance().getSoundManager();
        stopPreview();
        float v=volume(config);
        if (v<=0) return;
        boolean voice=config.on(VOICES) && VoiceBank.ready();
        int take=reaction==Reaction.GLOOM?config.profile(reaction).intensity:previews.getOrDefault(reaction,0);
        if (voice) previews.put(reaction,take+1);
        lastPreview=SimpleSoundInstance.forPreview(sound(config,reaction,voice,take),SoundSource.PLAYERS,v);
        manager.play(lastPreview);
    }

    static void play(Minecraft client,Avatar actor,Wire.Event event) {
        Settings config=Settings.current;
        float v=volume(config);
        if (v<=0 || client.player==null || client.level==null) return;
        boolean voice=config.on(VOICES) && VoiceBank.ready();
        long now=System.nanoTime();
        if (actor!=client.player) {
            double range=Math.min(12,config.on(CULL)?config.get(DISTANCE):12);
            if (actor.isInvisibleTo(client.player) || actor.distanceToSqr(client.player)>range*range ||
                    now-lastNearby<(voice?750000000L:160000000L) || !client.player.hasLineOfSight(actor)) return;
            v*=.78f;
        }
        lastNearby=now;
        long take=event.reaction()==Reaction.GLOOM?event.intensity():event.seed();
        float pitch=voice?1f:.97f+.06f*((event.seed()>>>16)&255)/255;
        client.level.playLocalSound(actor,sound(config,event.reaction(),voice,take),SoundSource.PLAYERS,v,pitch);
    }
}

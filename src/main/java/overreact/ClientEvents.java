package overreact;

import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Avatar;
import overreact.Settings.Reaction;
import static overreact.Settings.Option.*;

final class ClientEvents {
    private static Gaze gaze=new Gaze();
    private static final Map<Integer,Reactions> managers=new HashMap<>();
    private static ClientLevel world;
    private static long lastSample,lastSequence;
    private static Boolean sentGestures;
    private static boolean sampling;
    private static Avatar localActor;
    static Wire.Policy policy;

    static void init() {
        ClientPlayConnectionEvents.DISCONNECT.register((handler,client)->{
            reset(null);
            policy=null;
        });
        ClientPlayConnectionEvents.JOIN.register((handler,sender,client)->reset(client.level));
        ClientPlayNetworking.registerGlobalReceiver(Wire.Policy.TYPE,(packet,ctx)->{
            policy=packet;
            sentGestures=null;
        });
        ClientPlayNetworking.registerGlobalReceiver(Wire.Event.TYPE,(packet,ctx)->{
            if (packet.manual() || !packet.valid() || packet.sequence()<=lastSequence) return;
            lastSequence=packet.sequence();
            receive(ctx.client(),packet);
        });
        AttackEntityCallback.EVENT.register((player,level,hand,target,hit)->{
            if (level.isClientSide()) gaze.attack();
            return InteractionResult.PASS;
        });
    }

    static void reset(ClientLevel level) {
        world=level;
        localActor=null;
        lastSample=lastSequence=0;
        sentGestures=null;
        gaze=new Gaze();
        managers.clear();
        WorldEffects.clear();
    }
    static void tick(Minecraft client) {
        if (world!=client.level) reset(client.level);
        if (world==null || client.player==null) return;
        if (localActor!=client.player) {
            localActor=client.player;
            gaze=new Gaze();
            sentGestures=null;
            managers.remove(localActor.getId());
        }
        managers.keySet().removeIf(id->world.getEntity(id)==null);
        boolean gestures=Settings.current.on(ENABLED) && Settings.current.on(GESTURES) && client.gui.screen()==null;
        if (gestures!=sampling) {
            sampling=gestures;
            gaze=new Gaze();
        }
        if (!ClientPlayNetworking.canSend(Wire.Gestures.TYPE)) sentGestures=null;
        else if (sentGestures==null || sentGestures!=gestures) {
            ClientPlayNetworking.send(new Wire.Gestures(gestures));
            sentGestures=gestures;
        }
    }

    static void frame(Minecraft client) {
        var player=client.player;
        if (player==null || client.isPaused() || player.isSpectator() || !player.isAlive() ||
                player.isSleeping() || client.gui.screen()!=null) return;
        var settings=Settings.current;
        if (!settings.on(ENABLED) || !settings.on(GESTURES)) return;
        long time=System.nanoTime()/1000000;
        if (time-lastSample<16) return;
        lastSample=time;
        float yaw=player.getYRot(),pitch=player.getXRot();
        gaze.sample(time,yaw,pitch,Sight.scan(player,yaw,pitch),cue->{
            if (ClientPlayNetworking.canSend(Wire.Hint.TYPE)) {
                if (policy==null || policy.allows(cue.reaction()))
                    ClientPlayNetworking.send(new Wire.Hint(cue.reaction().ordinal(),cue.target()));
            } else {
                var velocity=player.getDeltaMovement().scale(10);
                receive(client,new Wire.Event(player.getId(),cue.target(),time,
                        client.level.getLevelData().getGameTime(),cue.reaction(),1,time,
                        (float)velocity.x,(float)velocity.y,(float)velocity.z,false));
            }
        });
    }

    static boolean visible(Settings config,Wire.Event event) {
        var profile=config.profile(event.reaction());
        if (!config.on(ENABLED) || !profile.enabled) return false;
        if (event.manual()) return false;
        double chance=config.get(FREQUENCY)*profile.sensitivity;
        return (event.seed() & 65535)*100./65536 < chance;
    }

    private static void receive(Minecraft client,Wire.Event event) {
        if (client.level==null || client.player==null ||
                !(client.level.getEntity(event.actor()) instanceof Avatar actor)) return;
        var config=Settings.current;
        boolean own=event.actor()==client.player.getId();
        var profile=config.profile(event.reaction());
        long now=System.nanoTime();
        if (own && event.reaction().gesture() && !config.on(GESTURES)) return;
        if (!visible(config,event) || (own?!config.on(OWN):!config.on(OTHERS))) return;
        long age=Math.clamp(client.level.getLevelData().getGameTime()-event.tick(),0,10);
        int intensity=event.reaction()==Reaction.GLOOM?event.intensity():profile.intensity;
        if (!(actor instanceof net.minecraft.world.entity.decoration.Mannequin)) {
            var manager=managers.computeIfAbsent(actor.getId(),key->new Reactions());
            if (!manager.accept(now/1000000,event.reaction(),intensity,(int)(profile.cooldown*1000),0)) return;
        }

        ReactionSounds.play(client,actor,event);
        WorldEffects.play(event.actor(),new Motion.Start(event.reaction(),now-age*50000000L,
                event.seed(),intensity,0,0,0,event.vx(),event.vy(),event.vz()));
    }
}

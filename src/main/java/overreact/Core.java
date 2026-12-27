package overreact;

import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.world.level.block.Blocks;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ClientboundPlayChannelEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.decoration.Mannequin;
import org.slf4j.LoggerFactory;
import overreact.Settings.Reaction;
import static overreact.Settings.Reaction.*;

public final class Core implements ModInitializer {
    static final class Rules {
        boolean enabled=true, mannequins=true;
        int distance=48, spacingMs=350, packetsPerSecond=8;
        int historyLimit=8192, historySeconds=600;
        Map<Reaction,Boolean> reactions=new java.util.EnumMap<>(Reaction.class);
        Map<Reaction,Integer> cooldownMs=new java.util.EnumMap<>(Reaction.class);
        Rules() {
            for (Reaction r:Reaction.values()) {
                reactions.put(r,true);
                cooldownMs.put(r,Reactions.cooldown(r));
            }
        }
        boolean allows(Reaction r) { return enabled && Boolean.TRUE.equals(reactions.get(r)); }
        Wire.Policy policy() {
            int mask=0;
            for (Reaction r:Reaction.values()) if (allows(r)) mask|=1<<r.ordinal();
            return new Wire.Policy(mask,spacingMs,distance,
                    java.util.Arrays.stream(Reaction.values()).map(cooldownMs::get).toList());
        }
        static Rules load(Path path) {
            var json=new GsonBuilder().setPrettyPrinting().create();
            try {
                if (!Files.exists(path)) {
                    Files.createDirectories(path.getParent());
                    Files.writeString(path,json.toJson(new Rules()));
                }
                Rules rules=json.fromJson(Files.readString(path),Rules.class);
                rules.distance=Math.clamp(rules.distance,8,128);
                rules.spacingMs=Math.clamp(rules.spacingMs,100,10000);
                rules.packetsPerSecond=Math.clamp(rules.packetsPerSecond,1,20);
                rules.historyLimit=Math.clamp(rules.historyLimit,64,32768);
                rules.historySeconds=Math.clamp(rules.historySeconds,1,600);
                for (Reaction r:Reaction.values()) {
                    rules.reactions.putIfAbsent(r,true);
                    rules.cooldownMs.put(r,Math.clamp(rules.cooldownMs.getOrDefault(r,Reactions.cooldown(r)),0,60000));
                }
                return rules;
            } catch (IOException|RuntimeException ex) {
                LoggerFactory.getLogger("Overreact").warn("Invalid server configuration, using defaults",ex);
                return new Rules();
            }
        }
    }

    private static final class Session {
        Gaze gaze=new Gaze();
        final Reactions manager=new Reactions();
        final ArrayDeque<Long> attempts=new ArrayDeque<>();
        long window, hintTime, cueTime, nextDemo;
        boolean gestures=true, policySent;
        float beforeHit;
        int requests, demo;
        Gaze.Cue hint, verified;
        final ServerLevel level;
        Session(ServerLevel level) { this.level=level; }
        boolean permit(long time) {
            if (time-window>=1000) { requests=0; window=time; }
            if (requests>=rules.packetsPerSecond) return false;
            requests++;
            return true;
        }
        void interrupt() {
            hint=verified=null;
            gaze=new Gaze();
        }
    }
    private static final Map<UUID,Session> sessions=new HashMap<>();
    static Rules rules=new Rules();
    private static long sequence;
    private record Demo(Reaction reaction,int level) {
        Demo(Reaction reaction) { this(reaction,1); }
    }
    private static final Demo[] DEMO={
            new Demo(ANGER),new Demo(AWKWARDNESS),new Demo(SURPRISE),new Demo(CONFUSION),
            new Demo(BAKA),new Demo(GLOOM,0),new Demo(GLOOM,1),new Demo(GLOOM,2),
            new Demo(AFFECTION),new Demo(JOY),new Demo(PANIC)
    };
    private static long now() { return System.nanoTime()/1000000; }

    private static Session session(Avatar avatar) {
        ServerLevel level=(ServerLevel)avatar.level();
        return sessions.compute(avatar.getUUID(),(id,old)->old!=null && old.level==level?old:new Session(level));
    }

    private static void sendPolicy(ServerPlayer player) {
        if (!ServerPlayNetworking.canSend(player,Wire.Policy.TYPE)) return;
        Session state=session(player);
        if (state.policySent) return;
        ServerPlayNetworking.send(player,rules.policy());
        state.policySent=true;
    }

    @Override public void onInitialize() {
        Wire.register();
        ServerLifecycleEvents.SERVER_STARTING.register(server->{
            rules=Rules.load(FabricLoader.getInstance().getConfigDir().resolve("overreact-server.json"));
            sessions.clear();
            History.clear();
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server->{
            sessions.clear();
            History.clear();
        });
        ServerPlayConnectionEvents.JOIN.register((handler,sender,server)->sendPolicy(handler.player));
        ClientboundPlayChannelEvents.REGISTER.register((handler,sender,server,channels)->{
            // Fabric may register channels while the play handler is still being
            // constructed. JOIN covers those, REGISTER covers late subscribers.
            var player=handler.player;
            if (channels.contains(Wire.Policy.TYPE.id()) && player.connection==handler &&
                    server.getPlayerList().getPlayer(player.getUUID())==player) sendPolicy(player);
        });
        ClientboundPlayChannelEvents.UNREGISTER.register((handler,sender,server,channels)->{
            if (channels.contains(Wire.Policy.TYPE.id())) session(handler.player).policySent=false;
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler,server)->sessions.remove(handler.player.getUUID()));
        ServerEntityEvents.ENTITY_UNLOAD.register((entity,level)->{
            if (entity instanceof Avatar) sessions.remove(entity.getUUID());
        });
        ServerTickEvents.END_SERVER_TICK.register(Core::tick);
        ServerPlayNetworking.registerGlobalReceiver(Wire.Hint.TYPE,(packet,context)->hint(context.player(),packet));
        ServerPlayNetworking.registerGlobalReceiver(Wire.Gestures.TYPE,(packet,context)->{
            Session state=session(context.player());
            if (state.gestures!=packet.enabled()) {
                state.gestures=packet.enabled();
                state.interrupt();
            }
        });
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity,source,amount)->{
            if (entity instanceof ServerPlayer player && rules.allows(PANIC))
                session(player).beforeHit=player.getHealth();
            return true;
        });
        ServerLivingEntityEvents.AFTER_DAMAGE.register((entity,source,base,taken,blocked)->{
            if (entity instanceof ServerPlayer player && !blocked && player.isAlive() && !player.isCreative()) {
                Session state=session(player);
                if (state.beforeHit>4 && player.getHealth()<=4 && player.getHealth()>0)
                    emit(player,PANIC,1,-1);
            }
        });
        PlayerBlockBreakEvents.AFTER.register((level,actor,pos,block,entity)->{
            if (actor instanceof ServerPlayer player && !player.isCreative() &&
                    (block.is(Blocks.DIAMOND_ORE) || block.is(Blocks.DEEPSLATE_DIAMOND_ORE) ||
                     block.is(Blocks.ANCIENT_DEBRIS)) && player.hasCorrectToolForDrops(block))
                emit(player,JOY,1,-1);
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((entity,damage)->{
            if (entity instanceof TamableAnimal animal && animal.isTame() &&
                    animal.getOwner() instanceof ServerPlayer owner &&
                    owner.level()==entity.level() && owner.distanceToSqr(entity)<=256)
                gloom(owner,2);
        });
        UseEntityCallback.EVENT.register((player,level,hand,target,hit)->{
            if (level.isClientSide() || !rules.enabled || !rules.mannequins || hand!=InteractionHand.MAIN_HAND ||
                    !player.isShiftKeyDown() || player.isSpectator() || !player.getMainHandItem().isEmpty() ||
                    !(target instanceof Mannequin mannequin) || player.distanceToSqr(target)>25 ||
                    !player.hasLineOfSight(target)) return InteractionResult.PASS;
            if (player instanceof ServerPlayer) demo(mannequin,player.getId(),now());
            return InteractionResult.SUCCESS;
        });
    }

    static void demo(Mannequin actor,int viewer,long time) {
        if (!rules.enabled || !rules.mannequins || !actor.isAlive()) return;
        Session state=session(actor);
        if (time<state.nextDemo) return;
        for (int i=0;i<DEMO.length;i++) {
            Demo cue=DEMO[state.demo];
            state.demo=(state.demo+1)%DEMO.length;
            if (!rules.allows(cue.reaction)) continue;
            state.nextDemo=time+Math.max(500,rules.spacingMs);
            state.manager.record(time,cue.reaction,cue.level,0,0);
            broadcast(state,actor,cue.reaction,cue.level,viewer);
            return;
        }
    }

    private static void tick(MinecraftServer server) {
        if (!rules.enabled) return;
        long time=now();
        History.expire(time);
        for (ServerPlayer player:server.getPlayerList().getPlayers()) {
            if (!player.isAlive() || player.isSpectator() || player.isSleeping()) continue;
            Session state=session(player);
            if (!state.gestures) continue;
            if (state.verified!=null && time-state.cueTime>=150) dispatch(player,state);
            state.gaze.sample(time,player.getYRot(),player.getXRot(),
                    Sight.scan(player,player.getYRot(),player.getXRot()),cue->{
                        if (!rules.allows(cue.reaction())) return;
                        if (state.verified!=null && Reactions.priority(state.verified.reaction())>=Reactions.priority(cue.reaction())) return;
                        state.verified=cue;
                        state.cueTime=time;
                        if (!ServerPlayNetworking.canSend(player,Wire.Event.TYPE) ||
                                (cue.equals(state.hint) && time-state.hintTime<=300)) dispatch(player,state);
                    });
        }
    }

    static void hint(ServerPlayer sender,Wire.Hint packet) {
        if (!rules.enabled || !sender.isAlive() || sender.isSpectator()) return;
        Session state=session(sender);
        long time=now();
        if (!state.gestures || !state.permit(time) || !packet.valid()) return;
        Reaction reaction=Reaction.values()[packet.kind()];
        if (!rules.allows(reaction)) return;
        if (packet.target()>=0) {
            var target=sender.level().getEntity(packet.target());
            if (!(target instanceof LivingEntity) || target==sender || !target.isAlive() ||
                    sender.distanceToSqr(target)>(reaction==SURPRISE?25:36) ||
                    !sender.hasLineOfSight(target) || (reaction!=SURPRISE && !(target instanceof Avatar))) return;
        }
        state.hint=new Gaze.Cue(reaction,packet.target());
        state.hintTime=time;
        if (state.hint.equals(state.verified) && time-state.cueTime<=300) dispatch(sender,state);
    }

    private static void dispatch(ServerPlayer player,Session state) {
        var cue=state.verified;
        state.verified=null;
        if (cue.target()>=0 && cue.reaction()!=ANGER) {
            var target=player.level().getEntity(cue.target());
            if (target==null || !target.isAlive() || player.distanceToSqr(target)>36 || !player.hasLineOfSight(target)) return;
        }
        emit(player,cue.reaction(),1,cue.target());
    }

    static boolean activeGloom(ServerPlayer player,int intensity) {
        return active(player,GLOOM,intensity);
    }

    static boolean active(Avatar player,Reaction reaction,int intensity) {
        return session(player).manager.active(now(),reaction,intensity);
    }

    public static void tamed(ServerPlayer player) {
        emit(player,AFFECTION,1,-1);
    }

    public static void attacked(ServerPlayer player) {
        Session state=session(player);
        state.gaze.attack();
        if (state.verified!=null && state.verified.reaction()==CONFUSION) state.verified=null;
    }

    public static void failedPlacement(ServerPlayer player) {
        failedPlacement(player,now());
    }

    static void failedPlacement(ServerPlayer player,long time) {
        if (!rules.allows(GLOOM) || player.isSpectator()) return;
        var attempts=session(player).attempts;
        while (!attempts.isEmpty() && time-attempts.getFirst()>2000) attempts.removeFirst();
        attempts.addLast(time);
        if (attempts.size()>=3) {
            attempts.clear();
            gloom(player,0);
        }
    }

    public static void gloom(ServerPlayer player,int intensity) {
        emit(player,GLOOM,intensity,-1);
    }

    static boolean emit(Avatar actor,Reaction reaction,int intensity,int target) {
        if (!rules.allows(reaction) || !actor.isAlive() || actor.isSpectator() || intensity<0 || intensity>2) return false;
        Session state=session(actor);
        if (!state.manager.accept(now(),reaction,intensity,rules.cooldownMs.get(reaction),rules.spacingMs)) return false;
        broadcast(state,actor,reaction,intensity,target);
        return true;
    }

    private static void broadcast(Session state,Avatar actor,Reaction reaction,int intensity,int target) {
        var velocity=actor.getDeltaMovement().scale(10);
        var event=new Wire.Event(actor.getId(),target,++sequence,state.level.getLevelData().getGameTime(),
                reaction,intensity,actor.getRandom().nextLong(),speed(velocity.x),speed(velocity.y),speed(velocity.z),false);
        for (ServerPlayer receiver:state.level.players()) {
            if (receiver.distanceToSqr(actor)<=rules.distance*rules.distance &&
                    (receiver==actor || !actor.isInvisibleTo(receiver)) &&
                    ServerPlayNetworking.canSend(receiver,Wire.Event.TYPE))
                ServerPlayNetworking.send(receiver,event);
        }
    }

    private static float speed(double value) { return (float)Math.clamp(value,-8,8); }
}

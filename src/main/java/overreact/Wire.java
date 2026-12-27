package overreact;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import overreact.Settings.Reaction;

final class Wire {
    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> id(String key) {
        return new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("overreact",key+"_v2"));
    }
    static void register() {
        PayloadTypeRegistry.serverboundPlay().register(Hint.TYPE,Hint.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(Gestures.TYPE,Gestures.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(Event.TYPE,Event.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(Policy.TYPE,Policy.CODEC);
    }
    record Hint(int kind,int target) implements CustomPacketPayload {
        static final Type<Hint> TYPE=id("hint");
        static final StreamCodec<RegistryFriendlyByteBuf,Hint> CODEC=StreamCodec.of(
                (b,p)->{b.writeByte(p.kind);b.writeVarInt(p.target);},
                b->new Hint(b.readUnsignedByte(),b.readVarInt()));
        public Type<Hint> type() { return TYPE; }
        boolean valid() {
            if (kind<0 || kind>=Reaction.values().length) return false;
            Reaction reaction=Reaction.values()[kind];
            return reaction.gesture() && (reaction==Reaction.CONFUSION ? target==-1 : target>=0);
        }
    }
    record Gestures(boolean enabled) implements CustomPacketPayload {
        static final Type<Gestures> TYPE=id("gestures");
        static final StreamCodec<RegistryFriendlyByteBuf,Gestures> CODEC=StreamCodec.of(
                (b,p)->b.writeBoolean(p.enabled),b->new Gestures(b.readBoolean()));
        public Type<Gestures> type() { return TYPE; }
    }
    record Event(int actor,int target,long sequence,long tick,Reaction reaction,int intensity,long seed,
                 float vx,float vy,float vz,boolean manual) implements CustomPacketPayload {
        static final Type<Event> TYPE=id("event");
        static final StreamCodec<RegistryFriendlyByteBuf,Event> CODEC=StreamCodec.of((b,p)->{
            b.writeVarInt(p.actor);
            b.writeVarInt(p.target);
            b.writeLong(p.sequence);
            b.writeLong(p.tick);
            b.writeByte(p.reaction.ordinal());
            b.writeByte(p.intensity);
            b.writeLong(p.seed);
            b.writeFloat(p.vx); b.writeFloat(p.vy); b.writeFloat(p.vz);
            b.writeBoolean(p.manual);
        },b->new Event(b.readVarInt(),b.readVarInt(),b.readLong(),b.readLong(),
                decodeReaction(b.readUnsignedByte()),b.readUnsignedByte(),b.readLong(),
                b.readFloat(),b.readFloat(),b.readFloat(),b.readBoolean()));
        private static Reaction decodeReaction(int id) {
            return id<Reaction.values().length?Reaction.values()[id]:null;
        }
        public Type<Event> type() { return TYPE; }
        boolean valid() {
            return reaction!=null && actor>=0 && target>=-1 && intensity<=2 && intensity>=0 &&
                    Math.abs(vx)<=8 && Math.abs(vy)<=8 && Math.abs(vz)<=8;
        }
    }
    record Policy(int mask,int spacing,int distance,java.util.List<Integer> cooldowns) implements CustomPacketPayload {
        static final Type<Policy> TYPE=id("policy");
        static final StreamCodec<RegistryFriendlyByteBuf,Policy> CODEC=StreamCodec.of(
                (b,p)->{
                    b.writeVarInt(p.mask);
                    b.writeVarInt(p.spacing);
                    b.writeVarInt(p.distance);
                    b.writeBoolean(false); // Reserved in v2 for manual reactions.
                    for (int cooldown:p.cooldowns) b.writeVarInt(cooldown);
                },b->{
                    int mask=b.readVarInt(),spacing=b.readVarInt(),distance=b.readVarInt();
                    b.readBoolean();
                    var cooldowns=new java.util.ArrayList<Integer>();
                    for (Reaction r:Reaction.values()) cooldowns.add(Math.clamp(b.readVarInt(),0,60000));
                    return new Policy(mask,Math.clamp(spacing,100,10000),Math.clamp(distance,8,128),java.util.List.copyOf(cooldowns));
                });
        public Type<Policy> type() { return TYPE; }
        boolean allows(Reaction r) { return (mask & 1<<r.ordinal())!=0; }
    }
}

package overreact;

import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.GameProtocols;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.phys.Vec3;

final class MultiplayerChecks {
    private record Peer(ServerPlayer player, EmbeddedChannel channel) {
        static Peer join(GameTestHelper test,String name,int x,boolean modded) {
            var level=test.getLevel();
            var profile=new GameProfile(UUID.randomUUID(),name);
            var cookie=CommonListenerCookie.createInitial(profile,false);
            var player=new ServerPlayer(level.getServer(),level,profile,cookie.clientInformation());
            var connection=new Connection(PacketFlow.SERVERBOUND);
            var channel=new EmbeddedChannel(connection);
            level.getServer().getPlayerList().placeNewPlayer(connection,player,cookie);
            player.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
            player.setPos(test.absoluteVec(new Vec3(.5+x,1,.5)));
            if (modded) {
                var buf=new RegistryFriendlyByteBuf(Unpooled.buffer(),level.registryAccess());
                try {
                    buf.writeIdentifier(Identifier.withDefaultNamespace("register"));
                    buf.writeBytes((Wire.Event.TYPE.id()+"\0"+Wire.Policy.TYPE.id()).getBytes(StandardCharsets.UTF_8));
                    ServerboundCustomPayloadPacket.STREAM_CODEC.decode(buf).handle(player.connection);
                } finally { buf.release(); }
            }
            test.assertTrue(ServerPlayNetworking.canSend(player,Wire.Event.TYPE)==modded,name+" event subscription");
            return new Peer(player,channel);
        }

        void checkPolicy(boolean expected) {
            channel.runPendingTasks();
            channel.flushOutbound();
            int found=0;
            Object raw;
            while ((raw=channel.readOutbound())!=null) {
                if (raw instanceof ClientboundCustomPayloadPacket p && p.payload() instanceof Wire.Policy policy) {
                    if (!policy.equals(Core.rules.policy())) throw new AssertionError("Wrong rules");
                    found++;
                }
            }
            if (found!=(expected?1:0)) throw new AssertionError("Policy packets: "+found);
        }

        List<Wire.Event> received() {
            var codec=GameProtocols.CLIENTBOUND_TEMPLATE.bind(
                    RegistryFriendlyByteBuf.decorator(player.level().registryAccess())).codec();
            var events=new ArrayList<Wire.Event>();
            channel.runPendingTasks();
            channel.flushOutbound();
            Object raw;
            while ((raw=channel.readOutbound())!=null) {
                if (!(raw instanceof ClientboundCustomPayloadPacket packet) ||
                        !(packet.payload() instanceof Wire.Event)) continue;
                var bytes=Unpooled.buffer();
                try {
                    codec.encode(bytes,packet);
                    var decoded=(ClientboundCustomPayloadPacket)codec.decode(bytes);
                    var event=(Wire.Event)decoded.payload();
                    if (bytes.isReadable() || !event.valid() || !event.equals(packet.payload()))
                        throw new AssertionError("Corrupt reaction packet");
                    events.add(event);
                } finally { bytes.release(); }
            }
            return events;
        }
    }

    static void run(GameTestHelper test) {
        Peer a=Peer.join(test,"overreact-A",0,true);
        Peer b=Peer.join(test,"overreact-B",3,true);
        Peer vanilla=Peer.join(test,"overreact-plain",2,false);
        Peer far=Peer.join(test,"overreact-far",Core.rules.distance+5,true);

        a.checkPolicy(true);
        b.checkPolicy(true);
        vanilla.checkPolicy(false);
        far.checkPolicy(true);
        for (int i=0;i<3;i++) Core.failedPlacement(a.player);
        var fromA=a.received();
        var atB=b.received();
        test.assertTrue(fromA.size()==1 && fromA.equals(atB),"A to B, single identical packet: "+fromA+" / "+atB);
        var failure=atB.getFirst();
        test.assertTrue(failure.actor()==a.player.getId() && failure.reaction()==Settings.Reaction.GLOOM &&
                !failure.manual() && failure.intensity()==0,"B sees A’s failed placements");
        var wolf=test.spawn(EntityTypes.WOLF,0,1,1);
        wolf.tame(b.player);
        var fromB=b.received();
        var atA=a.received();
        test.assertTrue(fromB.size()==1 && fromB.equals(atA),"B to A, single identical packet: "+fromB+" / "+atA);
        var auto=atA.getFirst();
        test.assertTrue(auto.actor()==b.player.getId() && auto.reaction()==Settings.Reaction.AFFECTION &&
                !auto.manual() && auto.sequence()>failure.sequence(),"A sees B's automatic tame reaction");
        test.assertTrue(vanilla.received().isEmpty(),"No packets for an unmodified connection");
        test.assertTrue(far.received().isEmpty(),"No packets out of range");
        System.out.println("Overreact multiplayer: A to B "+failure+" / B to A "+auto+
                " / out of range and vanilla: no events");
        test.succeed();
    }
}

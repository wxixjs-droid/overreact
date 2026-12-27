package overreact;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.block.Blocks;

@SuppressWarnings("removal")
public final class GameChecks {
    // The vanilla GameTest mock overrides gameMode() to always return CREATIVE.
    private static net.minecraft.server.level.ServerPlayer survival(GameTestHelper test) {
        var level=test.getLevel();
        var profile=new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"test-survival");
        var cookie=net.minecraft.server.network.CommonListenerCookie.createInitial(profile,false);
        var player=new net.minecraft.server.level.ServerPlayer(level.getServer(),level,profile,cookie.clientInformation());
        var connection=new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
        new io.netty.channel.embedded.EmbeddedChannel(connection);
        level.getServer().getPlayerList().placeNewPlayer(connection,player,cookie);
        player.connection.handleAcceptPlayerLoad(new net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket());
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        player.setPos(test.absoluteVec(new net.minecraft.world.phys.Vec3(.5,1,1.5)));
        test.assertTrue(!player.isCreative() && player.connection.hasClientLoaded(),"Survival player ready");
        return player;
    }
    @GameTest
    public void multiplayer(GameTestHelper test) {
        MultiplayerChecks.run(test);
    }

    @GameTest
    public void demo(GameTestHelper test) {
        var player=test.makeMockServerPlayerInLevel();
        var mannequin=test.spawn(EntityTypes.MANNEQUIN,0,1,1);
        player.setPos(test.absoluteVec(new net.minecraft.world.phys.Vec3(.5,1,.5)));
        player.setShiftKeyDown(true);
        var hand=net.minecraft.world.InteractionHand.MAIN_HAND;
        var result=net.fabricmc.fabric.api.event.player.UseEntityCallback.EVENT.invoker()
                .interact(player,test.getLevel(),hand,mannequin,null);
        test.assertTrue(result.consumesAction(),"Mannequin interaction");
        test.assertTrue(!Core.emit(mannequin,Settings.Reaction.ANGER,1,-1),"Demo played");
        test.assertTrue(!net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.canSend(player,Wire.Event.TYPE),
                "Unmodded mock player");
        test.succeed();
    }

    @GameTest
    public void pet(GameTestHelper test) {
        var player=test.makeMockServerPlayerInLevel();
        player.setPos(test.absoluteVec(new net.minecraft.world.phys.Vec3(.5,1,.5)));
        var wolf=test.spawn(EntityTypes.WOLF,0,1,1);
        wolf.tame(player);
        test.assertTrue(Core.active(player,Settings.Reaction.AFFECTION,1),"Tamed wolf");
        wolf.hurtServer(test.getLevel(),test.getLevel().damageSources().genericKill(),100);
        test.assertTrue(Core.activeGloom(player,2),"Tamed wolf death");
        test.succeed();
    }

    @GameTest
    public void invalidRequests(GameTestHelper test) {
        var player=test.makeMockServerPlayerInLevel();
        Core.hint(player,new Wire.Hint(99,0));
        Core.hint(player,new Wire.Hint(Settings.Reaction.GLOOM.ordinal(),0));
        Core.hint(player,new Wire.Hint(Settings.Reaction.ANGER.ordinal(),player.getId()));
        Core.hint(player,new Wire.Hint(Settings.Reaction.SURPRISE.ordinal(),Integer.MAX_VALUE));
        test.assertTrue(!Core.activeGloom(player,0),"No forged event");
        test.assertTrue(Core.emit(player,Settings.Reaction.CONFUSION,1,-1),"Gate not consumed");
        test.succeed();
    }

    @GameTest
    public void itemDamage(GameTestHelper test) {
        var player=test.makeMockServerPlayerInLevel();
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        player.getAbilities().instabuild=false;
        var pick=new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_PICKAXE);
        var slot=net.minecraft.world.entity.EquipmentSlot.MAINHAND;
        player.setItemSlot(slot,pick);
        pick.hurtAndBreak(1,player,slot);
        test.assertTrue(pick.getDamageValue()==1,"Durability decreased");
        test.assertTrue(!Core.activeGloom(player,1),"Normal wear");
        player.setItemSlot(slot,net.minecraft.world.item.ItemStack.EMPTY);
        test.assertTrue(!Core.activeGloom(player,1),"Unequipped");
        player.setItemSlot(slot,pick);
        pick.setDamageValue(pick.getMaxDamage()-1);
        pick.hurtAndBreak(1,player,slot);
        test.assertTrue(pick.isEmpty(),"Tool consumed");
        test.assertTrue(Core.activeGloom(player,1),"Broken tool");
        test.succeed();
    }

    @GameTest
    public void fire(GameTestHelper test) {
        var player=test.makeMockServerPlayerInLevel();
        var item=test.spawnItem(net.minecraft.world.item.Items.DIAMOND,0,1,0);
        item.hurtServer(test.getLevel(),test.getLevel().damageSources().lava(),10);
        test.assertTrue(!Core.activeGloom(player,2),"No thrower");
        var dropped=test.spawnItem(net.minecraft.world.item.Items.DIAMOND,0,1,0);
        dropped.setThrower(player);
        dropped.hurtServer(test.getLevel(),test.getLevel().damageSources().lava(),10);
        test.assertTrue(Core.activeGloom(player,2),"Lost valuable item");
        test.succeed();
    }

    @GameTest
    public void failedAttempts(GameTestHelper test) {
        var player=survival(test);
        Core.failedPlacement(player,1000);
        Core.failedPlacement(player,3010);
        Core.failedPlacement(player,3110);
        test.assertTrue(!Core.activeGloom(player,0),"Only two attempts within two seconds");
        Core.failedPlacement(player,3210);
        test.assertTrue(Core.activeGloom(player,0),"Third failed attempt");
        test.succeed();
    }

    @GameTest
    public void ore(GameTestHelper test) {
        var player=survival(test);
        var pos=new net.minecraft.core.BlockPos(0,1,0);
        test.setBlock(pos,Blocks.DIAMOND_ORE);
        player.gameMode.destroyBlock(test.absolutePos(pos));
        test.assertTrue(!Core.active(player,Settings.Reaction.JOY,1),"No drop with bare hands");
        player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND,
                new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_PICKAXE));
        test.setBlock(pos,Blocks.DEEPSLATE_DIAMOND_ORE);
        player.gameMode.destroyBlock(test.absolutePos(pos));
        test.assertTrue(Core.active(player,Settings.Reaction.JOY,1),"Diamond with iron pickaxe");
        test.succeed();
    }

    @GameTest
    public void danger(GameTestHelper test) {
        var player=survival(test);
        player.getAbilities().invulnerable=false;
        player.setHealth(20);
        player.hurtServer(test.getLevel(),test.getLevel().damageSources().generic(),17);
        test.assertTrue(Core.active(player,Settings.Reaction.PANIC,1),"Crossed two hearts, hp="+player.getHealth());
        test.succeed();
    }

    @GameTest
    public void alreadyLow(GameTestHelper test) {
        var player=survival(test);
        player.setHealth(4);
        player.hurtServer(test.getLevel(),test.getLevel().damageSources().generic(),1);
        test.assertTrue(player.getHealth()==3 && !Core.active(player,Settings.Reaction.PANIC,1),"Low health chip damage");
        test.succeed();
    }

    @GameTest
    public void unverifiedHint(GameTestHelper test) {
        var player=test.makeMockServerPlayerInLevel();
        Core.hint(player,new Wire.Hint(Settings.Reaction.CONFUSION.ordinal(),-1));
        Core.hint(player,new Wire.Hint(Settings.Reaction.PANIC.ordinal(),-1));
        test.assertTrue(!Core.active(player,Settings.Reaction.CONFUSION,1),"Unconfirmed gesture");
        test.assertTrue(!Core.active(player,Settings.Reaction.PANIC,1),"Non-gesture hint");
        test.succeed();
    }

    @GameTest
    public void explosion(GameTestHelper test) {
        var player=test.makeMockServerPlayerInLevel();
        var origin=test.absoluteVec(new net.minecraft.world.phys.Vec3(.5,1.5,.5));
        player.setPos(origin.add(0,0,10));
        for (int i=0;i<3;i++) {
            var pos=new net.minecraft.core.BlockPos(i,1,0);
            test.setBlock(pos,Blocks.DIRT);
            History.placed(player,test.absolutePos(pos));
        }
        test.getLevel().explode(null,origin.x,origin.y,origin.z,4,
                net.minecraft.world.level.Level.ExplosionInteraction.TNT);
        test.assertTrue(Core.activeGloom(player,2),"Destroyed owned blocks");
        test.succeed();
    }
    @GameTest
    public void mannequin(GameTestHelper test) {
        var mannequin=test.spawn(EntityTypes.MANNEQUIN,0,1,0);
        test.assertTrue(mannequin.isAlive(),"Mannequin spawned");
        test.assertTrue(Core.emit(mannequin,Settings.Reaction.GLOOM,0,-1),"Low gloom");
        test.assertTrue(Core.emit(mannequin,Settings.Reaction.GLOOM,2,-1),"Upgrade");
        test.assertTrue(!Core.emit(mannequin,Settings.Reaction.ANGER,1,-1),"Lower priority");
        test.succeed();
    }

    @GameTest
    public void demoCycle(GameTestHelper test) {
        var mannequin=test.spawn(EntityTypes.MANNEQUIN,0,1,0);
        long now=System.nanoTime()/1000000;
        var order=new Settings.Reaction[]{Settings.Reaction.ANGER,Settings.Reaction.AWKWARDNESS,
                Settings.Reaction.SURPRISE,Settings.Reaction.CONFUSION,Settings.Reaction.BAKA,Settings.Reaction.GLOOM,
                Settings.Reaction.GLOOM,Settings.Reaction.GLOOM,Settings.Reaction.AFFECTION,Settings.Reaction.JOY,
                Settings.Reaction.PANIC,Settings.Reaction.ANGER};
        for(int i=0;i<order.length;i++) {
            Core.demo(mannequin,1,now+600*i);
            Core.demo(mannequin,1,now+600*i+100);
            test.assertTrue(Core.active(mannequin,order[i],i==5?0:i==7?2:1),"Mannequin step "+i);
        }
        test.succeed();
    }

    @GameTest
    public void visibility(GameTestHelper test) {
        var player=test.makeMockServerPlayerInLevel();
        var mannequin=test.spawn(EntityTypes.MANNEQUIN,0,1,3);
        player.setPos(test.absoluteVec(new net.minecraft.world.phys.Vec3(.5,1,.5)));
        player.setYRot(0);
        player.setXRot(0);
        test.assertTrue(Sight.scan(player,0,0).stream().anyMatch(s->s.id()==mannequin.getId() && s.central()),"Visible");
        test.setBlock(0,2,1,Blocks.STONE);
        test.assertTrue(Sight.scan(player,0,0).stream().noneMatch(s->s.id()==mannequin.getId()),"Occluded");
        test.succeed();
    }
}

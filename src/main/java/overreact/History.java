package overreact;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;

public final class History {
    private record Key(ServerLevel level,BlockPos pos) {}
    private record Placement(UUID owner,long time,Block block) {}
    private static final Map<Key,Placement> placed=new LinkedHashMap<>();
    static void clear() { placed.clear(); }
    static void expire(long now) {
        var it=placed.values().iterator();
        while (it.hasNext()) {
            if (now-it.next().time<Core.rules.historySeconds*1000L) break;
            it.remove();
        }
    }
    public static void placed(ServerPlayer player,BlockPos pos) {
        if (!Core.rules.allows(Settings.Reaction.GLOOM)) return;
        var level=player.level();
        var key=new Key(level,pos.immutable());
        placed.remove(key);
        placed.put(key,new Placement(player.getUUID(),System.nanoTime()/1000000,level.getBlockState(pos).getBlock()));
        if (placed.size()>Core.rules.historyLimit) placed.remove(placed.keySet().iterator().next());
    }
    public static void removed(ServerLevel level,BlockPos pos) { placed.remove(new Key(level,pos)); }
    public static Runnable explosion(ServerLevel level,List<BlockPos> destroyed) {
        Map<BlockPos,Placement> selected=new HashMap<>();
        for (BlockPos pos:destroyed) {
            var entry=placed.get(new Key(level,pos));
            if (entry!=null) selected.put(pos,entry);
        }
        return ()->finish(level,selected);
    }
    private static void finish(ServerLevel level,Map<BlockPos,Placement> destroyed) {
        Map<ServerPlayer,Integer> counts=new HashMap<>();
        long time=System.nanoTime()/1000000;
        for (var pos:destroyed.keySet()) {
            var placement=destroyed.get(pos);
            if (placement==null || time-placement.time>Core.rules.historySeconds*1000L ||
                    level.getBlockState(pos).getBlock()==placement.block) continue;
            if (level.getEntity(placement.owner) instanceof ServerPlayer player &&
                    player.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(pos))<=256 && counts.merge(player,1,Integer::sum)==3)
                Core.gloom(player,2);
        }
    }
}

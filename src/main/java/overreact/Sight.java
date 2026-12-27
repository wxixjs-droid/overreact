package overreact;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

final class Sight {
    static List<Gaze.Seen> scan(Player player, float yaw,float pitch) {
        var eye=player.getEyePosition();
        Vec3 view=Vec3.directionFromRotation(pitch,yaw);
        var visible=new ArrayList<Gaze.Seen>();
        for (var entity:player.level().getEntities(player,player.getBoundingBox().inflate(6),
                e->e instanceof LivingEntity && e.isAlive() && !e.isSpectator() && !e.isInvisibleTo(player))) {
            double distance=player.distanceTo(entity);
            if (distance>6 || !player.hasLineOfSight(entity)) continue;
            Vec3 offset=entity.getEyePosition().subtract(eye).normalize();
            double dot=view.dot(offset);
            boolean central=dot>=.965925826;
            boolean mutual=entity instanceof Avatar && central && entity.getLookAngle().dot(offset)<-.965925826;
            visible.add(new Gaze.Seen(entity.getId(),entity instanceof Avatar,central,dot<.5,mutual,distance));
        }
        return visible;
    }
}

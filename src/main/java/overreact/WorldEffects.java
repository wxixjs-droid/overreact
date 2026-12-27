package overreact;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.client.renderer.texture.TextureProvider2d;
import net.minecraft.server.packs.resources.ResourceManager;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionContext;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.fabricmc.fabric.api.client.rendering.v1.FabricRenderState;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import java.util.ArrayList;
import java.util.List;
import static overreact.Settings.Option.*;

public final class WorldEffects {
    private static final class Effect {
        final int playerId;
        final Motion motion;
        long replaced,previous;
        double x,y,z;
        float layoutYaw;
        boolean detached;
        Effect(int playerId, Motion.Start start) {
            this.playerId=playerId;
            motion=new Motion(start);
        }
    }
    private static final List<Effect> ACTIVE=new ArrayList<>();
    private static final Map<Integer,org.joml.Matrix4f> HEADS=new HashMap<>();
    static void clear() {
        ACTIVE.clear();
        HEADS.clear();
        releaseMaterials();
    }
    static void releaseMaterials() {
        if (MATERIALS.isEmpty()) return;
        var manager=Minecraft.getInstance().getTextureManager();
        MATERIALS.values().forEach(material->manager.release(material.id));
        MATERIALS.clear();
    }
    public static boolean hasEffect(int id) {
        for (Effect effect:ACTIVE) if (effect.playerId==id) return true;
        return false;
    }
    public static void headPose(int id,org.joml.Matrix4f matrix) {
        HEADS.put(id,new org.joml.Matrix4f(matrix));
    }

    public static void play(int playerId, Motion.Start start) {
        Settings config=Settings.current;
        if (!config.on(ENABLED) || !config.profile(start.reaction()).enabled) return;
        long time=System.nanoTime();
        for (var effect:ACTIVE) {
            if (effect.playerId==playerId && effect.replaced==0) effect.replaced=time;
        }
        while (ACTIVE.size()>=config.get(MAXIMUM)) ACTIVE.removeFirst();
        ACTIVE.add(new Effect(playerId,start));
    }

    private record Anchor(double x,double y,double z,float yaw,float pitch,int light,boolean hat,
                          boolean invisible,Identifier skin) {}
    private record Frame(int localId,Map<Integer,Anchor> anchors) {}
    private static final RenderStateDataKey<Frame> FRAME=RenderStateDataKey.create(()->"overreact:anchors");

    static void extract(LevelExtractionContext context) {
        HEADS.clear();
        var client=Minecraft.getInstance();
        ClientEvents.frame(client);
        if (ACTIVE.isEmpty()) return;
        var state=context.levelState();
        Map<Integer,Anchor> anchors=new HashMap<>();
        for (var entity:state.entityRenderStates) {
            if (entity instanceof AvatarRenderState player && hasEffect(player.id)) {
                anchors.put(player.id,new Anchor(player.x,player.y+player.eyeHeight-.125,player.z,
                        player.bodyRot+player.yRot,player.xRot,player.lightCoords,player.showHat,
                        player.isInvisibleToPlayer,player.skin.body().texturePath()));
            }
        }
        // Entity render states are culled before our effects. Keep tracking a living
        // actor off screen so a camera turn cannot end a reaction or freeze its fall.
        if (client.level!=null && client.player!=null) for (Effect effect:ACTIVE) {
            int id=effect.playerId;
            if (id<0 || id==client.player.getId() || anchors.containsKey(id)) continue;
            if (client.level.getEntity(id) instanceof net.minecraft.world.entity.Avatar actor && actor.isAlive()) {
                anchors.put(id,new Anchor(actor.getX(),actor.getEyeY()-.125,actor.getZ(),
                        actor.getYRot(),actor.getXRot(),LightCoordsUtil.FULL_BRIGHT,false,
                        actor.isInvisibleTo(client.player),null));
            }
        }
        ((FabricRenderState)state).setData(FRAME,new Frame(client.player==null?-1:client.player.getId(),anchors));
    }

    static void render(LevelSubmitContext context) {
        if (ACTIVE.isEmpty()) return;
        var state=context.levelState();
        var camera=state.cameraRenderState;
        Frame frame=((FabricRenderState)state).getData(FRAME);
        if (frame==null) return;
        Settings config=Settings.current;
        long now=System.nanoTime();
        while (ACTIVE.size()>config.get(MAXIMUM)) ACTIVE.removeFirst();
        ACTIVE.removeIf(effect -> {
            var start=effect.motion.start();
            if (!config.on(ENABLED) || !config.profile(start.reaction()).enabled) return true;
            double fade=effect.replaced==0?1:1-(now-effect.replaced)/180000000.;
            if (fade<=0) return true;
            Anchor avatar=frame.anchors.get(effect.playerId);
            boolean own=effect.playerId>=0 && effect.playerId==frame.localId;
            boolean first=own && camera.isFirstPerson;
            if (effect.playerId>=0) {
                if (own?!config.on(OWN):!config.on(OTHERS)) return true;
                if (avatar!=null && avatar.invisible) return true;
                if (avatar==null && !first && !effect.detached) return true;
            }
            var head=HEADS.get(effect.playerId);
            if (!effect.detached) {
                double oldX=effect.x,oldY=effect.y,oldZ=effect.z;
                effect.x=start.x();
                effect.y=start.y();
                effect.z=start.z();
                if (first) {
                    var offset=camera.orientation.transform(new org.joml.Vector3f(0,-.38f,-1.7f));
                    effect.x+=camera.pos.x+offset.x;
                    effect.y+=camera.pos.y+offset.y;
                    effect.z+=camera.pos.z+offset.z;
                } else if (avatar!=null) {
                    effect.x+=avatar.x;
                    effect.y+=avatar.y;
                    effect.z+=avatar.z;
                    if (head!=null) {
                        effect.x=start.x()+camera.pos.x+head.m30();
                        effect.y=start.y()+camera.pos.y+head.m31();
                        effect.z=start.z()+camera.pos.z+head.m32();
                    }
                }
                if (effect.previous>0 && !first && config.get(INERTIA)>0) {
                    double step=Math.clamp((now-effect.previous)*1e-9,0,.15);
                    double lag=Math.exp(-step*35/config.get(INERTIA));
                    if (Math.abs(oldX-effect.x)+Math.abs(oldY-effect.y)+Math.abs(oldZ-effect.z)<1.5) {
                        effect.x+=(oldX-effect.x)*lag;
                        effect.y+=(oldY-effect.y)*lag;
                        effect.z+=(oldZ-effect.z)*lag;
                    }
                }
                effect.previous=now;
                // The camera's horizontal basis defines both the layout and the fall path.
                // Keep the last basis after release so turning the camera cannot move debris.
                effect.layoutYaw=180-camera.yRot;
                effect.motion.orient(effect.layoutYaw);
                effect.detached=effect.motion.detached(now,config);
            }
            var pose=context.poseStack();
            pose.pushPose();
            pose.translate(effect.x-camera.pos.x,effect.y-camera.pos.y,effect.z-camera.pos.z);
            boolean visible=(!first || config.on(FIRST)) && (!config.on(CULL) ||
                    camera.pos.distanceToSqr(effect.x,effect.y,effect.z)<=Math.pow(config.get(DISTANCE),2));
            if (camera.cullFrustum!=null) {
                var bounds=new net.minecraft.world.phys.AABB(effect.x-1.3,effect.y-3,effect.z-1.3,
                        effect.x+1.3,effect.y+1.4,effect.z+1.3);
                visible &= camera.cullFrustum.isVisible(bounds);
            }
            var renderer=new Renderer(context.submitNodeCollector(),pose,config,start.reaction(),avatar,visible,
                    first,head,effect.layoutYaw,fade,effect,camera.orientation);
            boolean alive=effect.motion.frame(now,config,renderer);
            pose.popPose();
            return !alive;
        });
    }

    private record Material(Identifier id,int color,double saturation) {}
    private static final Map<String,Material> MATERIALS=new HashMap<>();

    private static Identifier texture(String name,Settings config,Settings.Reaction reaction) {
        Identifier id=Client.id("textures/reactions/"+name+".png");
        int color=config.profile(reaction).color;
        double saturation=config.get(SATURATION);
        Material previous=MATERIALS.get(name);
        if (name.equals("ink") || name.endsWith("_ink") || (color==reaction.color && saturation==1)) {
            if (previous!=null) {
                Minecraft.getInstance().getTextureManager().release(previous.id);
                MATERIALS.remove(name);
            }
            return id;
        }
        if (previous!=null && previous.color==color && previous.saturation==saturation) return previous.id;
        Identifier custom=Client.id("dynamic/"+name);
        var manager=Minecraft.getInstance().getTextureManager();
        manager.registerProvider(custom,new TextureProvider2d() {
            @Override public TextureContents prepareState(ResourceManager resources,Identifier path) {
                Art.Image image=Art.images.get(name);
                NativeImage output=new NativeImage(image.width(),image.height(),false);
                for (int y=0;y<image.height();y++) for (int x=0;x<image.width();x++) {
                    int pixel=image.pixels()[y*image.width()+x];
                    output.setPixel(x,y,Art.recolor(pixel,config,reaction));
                }
                return new TextureContents(output,null);
            }
        });
        MATERIALS.put(name,new Material(custom,color,saturation));
        return custom;
    }

    private record Renderer(SubmitNodeCollector collector, PoseStack stack, Settings config,
                            Settings.Reaction reaction, Anchor avatar, boolean visible,
                            boolean first,org.joml.Matrix4f head,float layoutYaw,double fade,Effect effect,org.joml.Quaternionf camera)
            implements Motion.Sink, Art.Drawer {
        public double surface(double x,double y,double z) {
            var client=Minecraft.getInstance();
            if (client.level==null || client.player==null) return Double.NEGATIVE_INFINITY;
            double radians=Math.toRadians(layoutYaw);
            var origin=new net.minecraft.world.phys.Vec3(effect.x+x*Math.cos(radians)+z*Math.sin(radians),
                    effect.y+y,effect.z-x*Math.sin(radians)+z*Math.cos(radians));
            var trace=new net.minecraft.world.level.ClipContext(origin,origin.add(0,-32,0),
                    net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,client.player);
            var hit=client.level.clip(trace);
            return hit.getType()==net.minecraft.world.phys.HitResult.Type.BLOCK?
                    hit.getLocation().y-effect.y:Double.NEGATIVE_INFINITY;
        }
        public void draw(Motion.Part part) {
            if (visible) Art.draw(config,reaction,part,this);
        }
        public void layer(Motion.Part part, Art.Mesh mesh, String texture, double size, double thickness, int color) {
            stack.pushPose();
            double radians=Math.toRadians(layoutYaw);
            double cos=Math.cos(radians),sin=Math.sin(radians);
            stack.translate(part.x()*cos+part.z()*sin,part.y(),part.z()*cos-part.x()*sin);
            stack.rotate(camera);
            if (texture.endsWith("_face")) stack.translate(0,0,thickness==0?.001:.0015);
            stack.rotate(Axis.ZP,(float)part.roll());
            stack.rotate(Axis.YP,(float)part.yaw());
            stack.scale((float)(part.width()*size),(float)(part.height()*size),
                    (float)(Math.min(part.width(),part.height())*Math.max(.001,thickness)));
            int light=avatar!=null && config.on(LIGHT) ? avatar.light : LightCoordsUtil.FULL_BRIGHT;
            Identifier id=WorldEffects.texture(texture,config,reaction);
            // The emissive pass does not write depth. The dark shell can otherwise
            // cover the face of a model when world lighting is turned off.
            var type=RenderTypes.entityTranslucent(id);
            boolean glossy=thickness>0 && config.on(GLOSS) && texture.endsWith("_face");
            int tint=((int)((color>>>24)*fade)<<24)|(color&0xffffff);
            collector.submitCustomGeometry(stack,type,(pose,consumer)->{
                float[] vertices=mesh.vertices();
                short[] indices=mesh.indices();
                for (int i=0;i<indices.length;i+=3) {
                    for (int j=0;j<4;j++) {
                        int k=6*Short.toUnsignedInt(indices[i+Math.min(j,2)]);
                        float x=vertices[k],y=vertices[k+1],z=vertices[k+2];
                        int shaded=tint;
                        if (glossy) {
                            double incidence=Math.clamp(vertices[k+4]*.68+vertices[k+5]*.73,0,1);
                            double square=incidence*incidence;
                            double fourth=square*square;
                            int lightness=222+(int)(33*fourth*fourth*square);
                            shaded=(tint&0xff000000)|(lightness*0x010101);
                        }
                        consumer.addVertex(pose,x,y,z).setColor(shaded).setUv(x+.5f,.5f-y)
                                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                                .setNormal(pose,vertices[k+3],vertices[k+4],vertices[k+5]);
                    }
                }
            });
            stack.popPose();
        }
        public void shadow(double strength) {
            if (!visible || avatar==null || avatar.skin==null || first || strength<=0) return;
            stack.pushPose();
            strength*=fade;
            if (head!=null) {
                stack.mulPose(new org.joml.Matrix4f(head).setTranslation(0,0,0));
            } else {
                stack.rotateDegrees(Axis.YP,-avatar.yaw);
                stack.rotateDegrees(Axis.XP,avatar.pitch);
            }
            head(strength,0,.002f,Client.id("textures/reactions/white.png"));
            if (avatar.hat) head(strength,32,.034f,avatar.skin);
            stack.popPose();
        }
        private void head(double strength,int offset,float grow,Identifier id) {
            collector.submitCustomGeometry(stack,RenderTypes.entityTranslucent(id),(pose,consumer)->
                Skins.cube((corners,u,v,w,h,flip)->{
                    for (int i=0;i<4;i++) {
                        int k=i*3;
                        float x=corners[k],y=corners[k+1],z=corners[k+2];
                        int alpha=(int)(255*Skins.shade(y,strength));
                        float tx=(u+(i>=2?w:0))/64f;
                        float ty=(v+((i==1||i==2)^flip?h:0))/64f;
                        consumer.addVertex(pose,x,y,z).setColor(alpha<<24|0x191334).setUv(tx,ty)
                                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightCoordsUtil.FULL_BRIGHT)
                                .setNormal(pose,0,1,0);
                    }
                },0,0,0,8,8,8,grow,offset,0));
        }
    }
}

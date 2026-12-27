package overreact;

import io.netty.buffer.Unpooled;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import static overreact.Settings.Reaction.*;

public final class CoreChecks {
    private static final List<Gaze.Cue> events=new ArrayList<>();
    private static Gaze gaze;
    private static void look(long ms,double yaw,boolean central,boolean mutual) {
        gaze.sample(ms,yaw,0,List.of(new Gaze.Seen(9,true,central,!central,mutual,3)),events::add);
    }
    private static void reset() {
        gaze=new Gaze();
        events.clear();
    }
    private static void expect(Settings.Reaction reaction) {
        assert events.size()==1 && events.getFirst().reaction()==reaction : events;
    }
    private static void detectors() {
        assert Gaze.delta(-179,179)==2 && Gaze.delta(179,-179)==-2;
        for (int step:new int[]{8,16,50,100}) {
            reset();
            for (int t=0;t<=800;t+=step) look(t,170,true,false);
            look(850,-169,false,false);
            look(900,-60,false,false);
            assert events.isEmpty();
            for (int t=950;t<=1950;t+=50) look(t,-60,false,false);
            expect(BAKA);
            reset();
            for (int t=0;t<=700;t+=step) look(t,0,true,false);
            look(700,0,true,false);
            look(800,120,false,false);
            look(850,146,false,false);
            expect(ANGER);
            reset();
            for (int t=0;t<=3100;t+=step) look(t,0,true,true);
            for (int t=3200;t<=3900;t+=100) look(t,(t-3100)/10.,false,false);
            expect(AWKWARDNESS);
            reset();
            for (int t=0;t<=1100;t+=step) look(t,0,false,false);
            gaze.sample(1200,60,0,List.of(new Gaze.Seen(9,false,true,false,false,5)),events::add);
            expect(SURPRISE);
            reset();
            for (int t=0;t<=1100;t+=step) look(t,0,false,false);
            for (int t=1200;t<=1900;t+=100) look(t,(t-1100)/10.,t==1900,false);
            assert events.isEmpty();
        }
        reset();
        look(0,0,false,false);
        look(100,25,false,false);
        look(200,0,false,false);
        look(300,25,false,false);
        expect(CONFUSION);
        reset();
        look(0,0,false,false);
        look(100,30,false,false);
        look(200,0,false,false);
        gaze.attack();
        look(300,30,false,false);
        assert events.isEmpty();
        assert Reactions.cooldown(SURPRISE)==4000 && Reactions.cooldown(CONFUSION)==5000;
        reset();
        for (int t=0;t<2000;t+=20) look(t,t%40==0?1:-1,false,false);
        assert events.isEmpty();
        reset();
        for (int t=0;t<=600;t+=50) look(t,0,true,false);
        look(650,150,false,false);
        for (int t=700;t<=1900;t+=50) look(t,150,false,false);
        assert events.isEmpty();
    }
    private static void priorities() {
        var gate=new Reactions();
        assert gate.accept(1000,CONFUSION,1,5000,350);
        assert !gate.accept(1200,ANGER,1,5000,350);
        assert gate.accept(1350,ANGER,1,5000,350);
        assert !gate.accept(1800,AWKWARDNESS,1,8000,350);
        assert gate.accept(1900,GLOOM,0,6000,350);
        assert gate.accept(1910,GLOOM,2,6000,350);
        assert !gate.accept(3000,GLOOM,1,6000,350);
        assert !gate.accept(7909,GLOOM,2,6000,350);
        assert gate.accept(7910,GLOOM,2,6000,350);
        for (var r:Settings.Reaction.values()) {
            var single=new Reactions();
            int cooldown=Reactions.cooldown(r);
            assert single.accept(1,r,1,cooldown,350);
            assert !single.accept(cooldown,r,1,cooldown,350);
            assert single.accept(cooldown+1,r,1,cooldown,350);
        }
    }
    private static <T> void testCodec(StreamCodec<RegistryFriendlyByteBuf,T> codec,T value) {
        var buf=new RegistryFriendlyByteBuf(Unpooled.buffer(),RegistryAccess.EMPTY);
        try {
            codec.encode(buf,value);
            assert value.equals(codec.decode(buf));
            assert buf.readableBytes()==0;
        } finally { buf.release(); }
    }
    private static void network() {
        for (var r:Settings.Reaction.values()) {
            var hint=new Wire.Hint(r.ordinal(),r==CONFUSION?-1:12);
            testCodec(Wire.Hint.CODEC,hint);
            assert hint.valid()==r.gesture();
            for (int level=0;level<3;level++) {
                var event=new Wire.Event(12,9,1234,99999,r,level,67891,-1.7f,.45f,0,level==1);
                testCodec(Wire.Event.CODEC,event);
                assert event.valid();
            }
        }
        var buf=new RegistryFriendlyByteBuf(Unpooled.buffer(),RegistryAccess.EMPTY);
        try {
            Wire.Event.CODEC.encode(buf,new Wire.Event(1,1,1,1,GLOOM,1,1,0,0,0,false));
            buf.setByte(18,255);
            assert !Wire.Event.CODEC.decode(buf).valid();
        } finally { buf.release(); }
        assert !new Wire.Hint(99,1).valid();
        assert !new Wire.Hint(ANGER.ordinal(),-1).valid();
        assert !new Wire.Event(0,0,1,1,GLOOM,1,1,Float.NaN,0,0,false).valid();
        assert !new Wire.Event(0,0,1,1,GLOOM,3,1,0,0,0,false).valid();
        testCodec(Wire.Gestures.CODEC,new Wire.Gestures(false));
        var config=new Settings();
        var manual=new Wire.Event(0,-1,1,1,PANIC,1,1,0,0,0,true);
        assert !ClientEvents.visible(config,manual);
        assert ClientEvents.visible(config,new Wire.Event(0,-1,1,1,PANIC,1,1,0,0,0,false));
        var rules=new Core.Rules();
        rules.reactions.put(ANGER,false);
        assert !rules.policy().allows(ANGER);
        assert rules.policy().allows(PANIC);
        testCodec(Wire.Policy.CODEC,rules.policy());
    }
    private static void animation() {
        var settings=new Settings();
        for (var r:Settings.Reaction.values()) for (int level=0;level<3;level++) {
            double[] last={0};
            for (int fps:new int[]{15,30,60,144,240}) {
                var motion=new Motion(new Motion.Start(r,0,99,level,0,0,0,.4,0,.3));
                var sink=new Motion.Sink() {
                    public void draw(Motion.Part part) {
                        assert Double.isFinite(part.width()+part.height()+part.x()+part.y()+part.z());
                        assert part.alpha()>0 && part.alpha()<=1;
                        last[0]=part.y();
                    }
                    public void shadow(double strength) { assert strength>=0 && strength<=.55; }
                };
                for (int t=0;t<motion.duration()*fps;t++) motion.frame((long)(t*1e9/fps),settings,sink);
                assert !motion.frame((long)(motion.duration()*1e9),settings,sink);
            }
        }
        assert settings.json().equals(settings.copy().json());
        var saved=Settings.parse("{\"options\":{\"VOLUME\":25,\"QUICK\":0,\"FIRST\":0}}");
        assert saved.get(Settings.Option.VOLUME)==25 && !saved.on(Settings.Option.FIRST);
        assert saved.voice()==Settings.Voice.TSUNDERE;
        for(var voice:Settings.Voice.values()) {
            saved.set(Settings.Option.VOICE,voice.ordinal());
            assert Settings.parse(saved.json()).voice()==voice;
        }
    }
    private static void fallingParts() {
        var config=new Settings();
        var parts=new ArrayList<Motion.Part>();
        var sink=new Motion.Sink() {
            public void draw(Motion.Part part) { parts.add(part); }
            public void shadow(double strength) {}
            public double surface(double x,double y,double z) { return -1.5; }
        };
        for (var r:List.of(SURPRISE,BAKA)) {
            var motion=new Motion(new Motion.Start(r,0,200,1,0,0,0,.4,0,.1));
            motion.frame(2650000000L,config,sink);
            var mark=parts.get(parts.size()-2);
            var dot=parts.getLast();
            assert mark.x()==dot.x() && mark.y()==dot.y() && mark.roll()==dot.roll();
            parts.clear();
        }
        var drop=new Motion(new Motion.Start(AWKWARDNESS,0,99,1,0,0,0,0,0,0));
        boolean landed=false,bounced=false;
        for (int t=1650;t<3100;t+=10) {
            parts.clear();
            drop.frame(t*1000000L,config,sink);
            var p=parts.getFirst();
            double clearance=p.y()+1.5-.48*p.height()*Math.cos(p.roll())-.06*p.width()*Math.abs(Math.sin(p.roll()));
            assert clearance>=0;
            if (clearance<.005) landed=true;
            if (landed && clearance>.10) bounced=true;
        }
        assert landed && bounced;
    }

    private static void visualChecks() throws Exception {
        Art.load();
        var image=javax.imageio.ImageIO.read(new java.io.File("art/preview_skin.png"));
        var skin=new Art.Image(64,64,image.getRGB(0,0,64,64,null,0,64));
        var settings=new Settings();
        var scene=new Scene(256,320);
        long total=0;
        for (var r:Settings.Reaction.values()) {
            String name=r.name().toLowerCase(java.util.Locale.ROOT);
            try (var audio=CoreChecks.class.getResourceAsStream("/assets/overreact/sounds/"+name+".ogg")) {
                assert audio!=null && new String(audio.readNBytes(4)).equals("OggS");
            }
            assert CoreChecks.class.getResource("/assets/overreact/textures/gui/reaction"+r.ordinal()+".png")!=null;
            for (int level=0;level<3;level++) {
                var motion=new Motion(new Motion.Start(r,0,317,level,0,0,0,0,0,0));
                for (int mode=0;mode<2;mode++) {
                    settings.set(Settings.Option.MODE,mode);
                    for (int detail=0;detail<2;detail++) {
                        settings.set(Settings.Option.DETAIL,detail);
                        scene.render(motion,650000000L,settings,skin,false,.2,1);
                        int drawn=0;
                        for (int pixel:scene.pixels) if (pixel!=0) drawn++;
                        assert drawn>5000;
                        total++;
                    }
                }
            }
        }
        var config=new Settings();
        var motion=new Motion(new Motion.Start(GLOOM,0,317,2,0,0,0,0,0,0));
        for (int i=0;i<60;i++) scene.render(motion,1100000000L,config,skin,false,.2,1);
        long start=System.nanoTime();
        for (int i=0;i<120;i++) scene.render(motion,1100000000L+i*16000000L,config,skin,false,.2,1);
        System.out.println(total+" studio renders, high Gloom 256x320 CPU ms/frame: "+(System.nanoTime()-start)/120e6);
    }
    public static void main(String[] args) throws Exception {
        detectors();
        priorities();
        network();
        animation();
        fallingParts();
        visualChecks();
        System.out.println("Overreact: detectors, priority, cooldown, wire codecs, profiles and frame checks passed");
    }
}

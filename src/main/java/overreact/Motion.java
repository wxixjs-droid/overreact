package overreact;

import static java.lang.Math.*;
import static overreact.Settings.Option.*;
import overreact.Settings.Reaction;

/** Local origin is the centre of the head. All distances are in blocks. */
public final class Motion {
    public record Start(Reaction reaction, long timeNanos, long seed, int intensity,
                        double x, double y, double z, double vx, double vy, double vz) {
        public Start {
            intensity = clamp(intensity, 0, 2);
        }
    }
    public record Part(String name, double x, double y, double z, double width, double height,
                       double roll, double yaw, double alpha) {}
    public interface Sink {
        void draw(Part part);
        void shadow(double strength);
        default double surface(double x,double y,double z) { return -1.75; }
    }

    public static final int[] STRIPES = {4, 7, 12};
    public static final double[] LENGTHS = {.3, .5, .8};
    public static final double[] SHADOWS = {.15, .35, .55};
    private final Start start;
    private double time, spring, inertia, squash, secondary, scale, alpha, phase;
    private Settings settings;
    private Sink sink;
    private final java.util.List<Fall> falls=new java.util.ArrayList<>();
    private int component;
    private double fallTime;

    private double vx,vz;

    public Motion(Start start) {
        this.start=start;
        orient(0);
    }
    void orient(float degrees) {
        double radians=toRadians(degrees);
        vx=start.vx*cos(radians)-start.vz*sin(radians);
        vz=start.vx*sin(radians)+start.vz*cos(radians);
    }

    public Start start() { return start; }
    private double mainDuration() {
        return start.reaction == Reaction.GLOOM ? 2 + 2 * start.intensity : start.reaction.seconds;
    }

    public double duration() {
        return mainDuration()+(start.reaction==Reaction.AWKWARDNESS?0:1.75);
    }
    boolean detached(long now, Settings config) {
        double elapsed=(now-start.timeNanos)*1e-9*config.get(SPEED)/config.profile(start.reaction).duration;
        return start.reaction==Reaction.BAKA || elapsed>=(start.reaction==Reaction.AWKWARDNESS?1.65:mainDuration());
    }

    private static double smooth(double v) {
        v = clamp(v, 0, 1);
        return v*v*(3-2*v);
    }
    private double elastic(double t) {
        if (t <= 0) return 0;
        return 1-exp(-11*t)*cos(16*t)*spring - exp(-11*t)*(1-spring);
    }
    private void emit(String name, double x, double y, double z, double w, double h,
                      double angle, double yaw, double opacity) {
        if (opacity <= 0 || w <= 0 || h <= 0) return;
        double drift=start.reaction==Reaction.BAKA ? inertia*(1-exp(-time*3))/3 : 0;
        x+=vx*drift;
        y+=start.vy*drift;
        z+=vz*drift;
        w*=scale;
        h*=scale;
        if (fallTime>0) {
            // The dot shares the exclamation mark's texture space and trajectory.
            boolean dot=name.equals("surprisedot") || name.equals("bangdot");
            if (!dot) {
                if (component==falls.size()) falls.add(new Fall());
                component++;
            }
            Fall body=falls.get(component-1);
            boolean drop=start.reaction==Reaction.AWKWARDNESS;
            double direction=drop?.14:.24*sin(phase+component*2.39);
            double distance=1-exp(-fallTime*3);
            x+=direction*distance+vx*inertia*distance/3;
            z+=(.24+vz*inertia/3)*distance;
            double support=settings.on(COLLISION)?sink.surface(x,y,z):Double.NEGATIVE_INFINITY;
            double radius=bottomOffset(name,w,h,angle);
            if (!dot) body.sample(fallTime,support+radius-y,settings,start.vy*inertia);
            double press=squash*(drop?.42:.16)*exp(-pow(body.sinceImpact/.08,2));
            h*=1-press;
            w*=1+press*.55;
            double bottom=bottomOffset(name,w,h,angle);
            y=max(y+body.position+bottom-radius,support+bottom+.002);
            opacity*=smooth((1.45-body.sinceImpact)/.36)*smooth((duration()-time-(drop?0:fallTime))/.28);
        }
        if (opacity>0) sink.draw(new Part(name,x,y,z,w,h,angle,yaw,opacity*alpha));
    }

    // Each anger stroke occupies one corner of its canvas. Its collision point
    // must follow the painted stroke even after the four pieces separate.
    private static double bottomOffset(String name,double width,double height,double roll) {
        double x=width*sin(roll),y=height*cos(roll);
        if (name.startsWith("anger")) {
            int corner=name.charAt(5)-'0';
            double cx=corner==0 || corner==3?-.24:.24;
            double cy=corner<2?.24:-.24;
            return .22*abs(x)+.22*abs(y)-cx*x-cy*y;
        }
        if (name.equals("drop")) return .48*abs(y)+.06*abs(x);
        return .5*(abs(x)+abs(y));
    }

    public boolean frame(long now, Settings config, Sink target) {
        settings = config;
        sink = target;
        var profile = config.profile(start.reaction);
        time = (now-start.timeNanos)*1e-9 * config.get(SPEED) / profile.duration;
        if (time < 0) return true;
        if (time >= duration()) return false;
        component=0;
        fallTime=max(0,time-(start.reaction==Reaction.AWKWARDNESS?1.65:mainDuration()));
        if (start.reaction!=Reaction.AWKWARDNESS) time=min(time,mainDuration());
        double motion = config.on(REDUCED) ? .18 : 1;
        spring = config.get(SPRING)*motion;
        inertia = config.get(INERTIA)*motion;
        squash = config.on(SQUASH) ? motion : 0;
        secondary = config.on(SECONDARY) ? motion : 0;
        scale = config.get(SCALE)*profile.scale;
        alpha = config.get(OPACITY);
        phase = (start.seed & 65535) * (2*PI/65536);
        double energy = start.reaction == Reaction.GLOOM ? 1 : .8 + .2*start.intensity;
        spring *= energy;
        scale *= .9 + .1*energy;
        switch (start.reaction) {
            case ANGER -> anger();
            case AWKWARDNESS -> awkward();
            case SURPRISE -> surprise();
            case GLOOM -> gloom();
            case CONFUSION -> confusion();
            case BAKA -> baka();
            case AFFECTION -> hearts();
            case JOY -> stars();
            case PANIC -> panic();
        }
        return true;
    }

    private static final double[] PULSES={.67,1.27};
    private void anger() {
        double size = (.58 + .42*elastic(time*1.25) + .24*spring*exp(-pow((time-.13)/.055,2)));
        for (double pulse : PULSES) {
            size -= .23*spring*exp(-pow((time-pulse)/.09,2));
            size += .11*spring*exp(-pow((time-pulse-.14)/.08,2));
        }
        double shake = secondary * .013*sin(time*53+phase);
        for (int i=0; i<4; i++) {
            double gap = .015*secondary*sin(time*12+i*PI/2);
            double width = .39*size;
            emit("anger"+i, -.32+shake+gap*(i==0||i==3?-1:1), .19+gap*(i<2?1:-1),
                    .29, width, width, -.16+shake*3, 0, smooth(time/.07));
        }
    }

    private void surprise() {
        for (int i=0; i<2; i++) {
            double t = time - i*.085*(1-smooth(time/.75));
            if (t < 0) continue;
            double rise = elastic(t*1.55);
            double stretch = 1+.28*squash*exp(-t*7)*sin(14*t);
            emit(i==0?"surprise":"surprisedot", .02, .25+.35*rise, .06,
                    .47/stretch, .47*stretch, .07*secondary*sin(t*11)*exp(-t*3),
                    0, smooth(t/.05));
        }
    }

    private void gloom() {
        double fade = smooth((mainDuration()-time)/.48);
        int n = STRIPES[start.intensity];
        if (settings.on(HEAD) && settings.on(SHADING))
            sink.shadow(alpha*SHADOWS[start.intensity]*settings.get(SHADOW)*smooth(time/.55)*fade);
        for (int i=0; i<n; i++) {
            double t = time-i*.042;
            if (t<=0) continue;
            double p = phase+i*2.39;
            double length = LENGTHS[start.intensity]*smooth(t/.45)
                    * (1+.045*cos(p)+.04*secondary*sin(t*3+p));
            double x = (i/(double)(n-1)-.5)*.64;
            double sway = .07*inertia*sin(t*2.5+p);
            double forehead=.10-.07*pow(x/.32,2);
            double top=forehead+LENGTHS[start.intensity];
            emit(i%2==0?"gloom":"violet", x+sway*length*.5, top-length*.5,
                    .31+.022*cos(p), 2.7/n, length*256/248, sway, 0, smooth(t/.19));
        }
    }

    private void confusion() {
        for (int i=0; i<3; i++) {
            double t = time-i*.14;
            if (t<=0) continue;
            double angle = phase+2*PI*i/3+time*(1.55+inertia*.42);
            double radius = .4+.125*i;
            double size = (.25+.055*i)*elastic(t);
            emit("question", radius*cos(angle), .42+radius*.42*sin(angle+i*.7),
                    radius*sin(angle), size, size, secondary*.29*sin(angle*2+i),
                    .55*secondary*cos(angle), smooth(t/.14));
        }
    }

    private void baka() {
        for (int i=0; i<3; i++) {
            double t = time-i*.06;
            if (t<=0) continue;
            double rise = elastic(t*1.15);
            double stretch = 1+.32*squash*sin(16*t)*exp(-t*6);
            double x = (i-1)*(.12+.26*rise)+.045*inertia*sin(t*5+phase);
            double y = .2+.36*rise+.04*secondary*sin(t*5+i);
            double roll = (i-1)*.19+.45*inertia*(1-rise)+.09*secondary*sin(t*6+i);
            double fade = smooth(t/.08);
            String name = i==0?"ba":i==1?"ka":"bang";
            emit(name,x,y,.12,.38/stretch,.38*stretch,roll,0,fade);
            if (i==2) emit("bangdot",x,y,.12,.38/stretch,.38*stretch,roll,0,fade);
        }
    }

    private void hearts() {
        for (int i=0;i<3;i++) {
            double t=time-i*.17;
            if (t<=0) continue;
            int side=i==0?0:i==1?-1:1;
            double pop=elastic(t);
            double beat=secondary*(.11*exp(-pow((t-.72)/.10,2))+.07*exp(-pow((t-.96)/.09,2)));
            double size=(i==0?.42:.26)*pop*(1+beat);
            emit("heart",side*.35*pop+secondary*.034*sin(3*t+phase),.27+pop*(i==0?.33:.16)
                    +.07*secondary*sin(3*t)+.06*t,.13-i*.045,size,size,
                    -side*.24+secondary*.09*sin(4*t),.22*secondary*sin(4*t+phase),smooth(t/.1));
        }
    }

    private void stars() {
        for (int i=0;i<5;i++) {
            double t=time-i*.075;
            if (t<=0) continue;
            double arc=(i-2)*.65;
            double rise=elastic(t*1.3);
            double twinkle=1+secondary*.22*sin(8*t+i*2+phase);
            double size=(.38-.079*abs(i-2))*rise*twinkle;
            emit("spark",.57*sin(arc)*rise,.19+.48*cos(arc)*rise+.032*secondary*sin(5*t+i),
                    .19-.07*cos(arc),size,size,-.25*arc+.23*secondary*sin(4*t+i),
                    secondary*.4*sin(t*5+i),smooth(t/.075));
        }
    }

    private void panic() {
        double jolt=secondary*(exp(-pow((time-.12)/.08,2))+exp(-pow((time-.46)/.08,2)));
        for (int i=0;i<3;i++) {
            double t=time-.05*i;
            if (t<=0) continue;
            double side=i-1, pop=elastic(t*1.75);
            double size=(i==1?.44:.30)*pop*(1+.21*jolt);
            double tremor=secondary*sin(phase+time*42+i)*exp(-.85*t);
            emit("shock",side*.39*pop+.025*tremor,.2+(i==1?.41:.20)*pop+.054*jolt,
                    .14,size,size,.32*side+.10*tremor,0,smooth(t/.055));
        }
    }

    private void awkward() {
        double slide = smooth(time/1.65);
        double height = .43*(1+squash*.19*slide);
        emit("drop", .32+.05*slide, .14-.36*slide, .23, .43*.43/height, height,
                -.15+.08*secondary*sin(phase+min(time,1.65)*5),0,smooth(time/.14));
    }

    private static final class Fall {
        private static final double STEP = 1.0/120;
        private int tick;
        private double velocity, previous, current, position, sinceImpact, impact = 100;
        private double gravity, bounce;
        private boolean collide;
        void sample(double time,double floor,Settings config,double launchVelocity) {
            double g = 9.81*config.get(GRAVITY);
            double b = config.on(PHYSICS) ? min(.85,config.get(BOUNCE)*1.25) : 0;
            boolean collision = config.on(COLLISION);
            if (time < (tick-1)*STEP || g!=gravity || b!=bounce || collision!=collide) {
                tick=0;
                previous=current=0;
                velocity=launchVelocity;
                impact=100;
                gravity=g;
                bounce=b;
                collide=collision;
            }
            while (tick*STEP <= time) {
                previous=current;
                velocity-=gravity*STEP;
                current+=velocity*STEP;
                tick++;
                if (collide && current < floor) {
                    current=floor;
                    if (impact==100) impact=tick*STEP;
                    velocity=velocity < -.35 ? -velocity*bounce : 0;
                }
            }
            position=previous+(current-previous)*(time/STEP-tick+1);
            sinceImpact=time-impact;
        }
    }
}

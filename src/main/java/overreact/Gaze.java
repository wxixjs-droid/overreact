package overreact;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import static overreact.Settings.Reaction.*;

/** Monotonic milliseconds. Identical state machine for frame samples and authoritative server samples. */
final class Gaze {
    record Seen(int id, boolean avatar, boolean central, boolean outside, boolean mutual, double distance) {}
    record Cue(Settings.Reaction reaction, int target) {}
    private record Turn(long time, double yaw, double pitch) {}
    private final ArrayDeque<Turn> turns=new ArrayDeque<>();
    private final ArrayDeque<Long> sweeps=new ArrayDeque<>();
    private final Map<Integer,Long> outside=new HashMap<>();
    private final java.util.Set<Integer> present=new java.util.HashSet<>();
    private long last=-1, watched, mutualSince=-1, turned=-1, pending=-1;
    private double lastYaw, yaw, startYaw, startPitch, heldYaw, heldPitch, sweep;
    private int target=-1, direction;
    private boolean mutualReady, counted;

    static double delta(double a, double b) {
        return Math.IEEEremainder(a-b,360);
    }

    void attack() {
        sweeps.clear();
        direction=0;
        sweep=0;
        counted=false;
    }

    void sample(long now,double rawYaw,double pitch,List<Seen> nearby,Consumer<Cue> emit) {
        if (now<=last) return;
        if (last>=0 && now-last>300) {
            clearTarget();
            outside.clear();
            turns.clear();
            attack();
            last=-1;
        }
        long previous=last;
        double change=last<0?0:delta(rawYaw,lastYaw);
        lastYaw=rawYaw;
        yaw+=change;
        last=now;
        if (Math.abs(change)>0.6) sweep(now,change,emit);
        turns.addLast(new Turn(now,yaw,pitch));
        while (turns.getFirst().time<now-250) turns.removeFirst();
        double rapid=0;
        for (Turn t:turns) rapid=Math.max(rapid,Math.hypot(yaw-t.yaw,pitch-t.pitch));
        Seen watchedTarget=null, focused=null;
        present.clear();
        for (Seen s:nearby) present.add(s.id);
        outside.keySet().retainAll(present);
        for (Seen s:nearby) {
            if (s.id==target) watchedTarget=s;
            if (s.avatar && s.central && s.distance<=6 && (focused==null || s.distance<focused.distance))
                focused=s;
            if (s.outside && s.distance<=5) outside.putIfAbsent(s.id,now);
            else if (s.central && s.distance<=5) {
                Long since=outside.remove(s.id);
                if (since!=null && now-since>=1000 && rapid>=60)
                    emit.accept(new Cue(SURPRISE,s.id));
            } else if (s.distance>5) outside.remove(s.id);
        }
        if (pending>=0) {
            boolean held=watchedTarget!=null && watchedTarget.distance<=6 &&
                    Math.hypot(delta(yaw,heldYaw),pitch-heldPitch)<=20;
            if (!held || now-pending>=1000) {
                emit.accept(new Cue(held?BAKA:ANGER,target));
                clearTarget();
            }
            return;
        }
        if (target<0 || watchedTarget==null || watchedTarget.distance>6) {
            clearTarget();
            if (focused==null) return;
            watchedTarget=focused;
            target=focused.id;
            watched=now;
            startYaw=yaw;
            startPitch=pitch;
        }
        Seen s=watchedTarget;
        if (turned<0) {
            if (s.mutual && s.distance>=1 && s.distance<=5) {
                if (mutualSince<0) mutualSince=now;
            } else if (s.central) mutualSince=-1;
            if (s.central && Math.hypot(yaw-startYaw,pitch-startPitch)<6) return;
            if (previous-watched<700) {
                if (!s.central) clearTarget();
                else { startYaw=yaw; startPitch=pitch; }
                return;
            }
            turned=Math.max(watched,previous);
            mutualReady=mutualSince>=0 && turned-mutualSince>=3000;
        }
        double angle=Math.hypot(yaw-startYaw,pitch-startPitch);
        long elapsed=now-turned;
        if (!s.central && angle>=120 && angle<=200 && elapsed<=350) {
            pending=now;
            heldYaw=yaw;
            heldPitch=pitch;
        } else if (mutualReady && !s.central && s.distance>=1 && s.distance<=5 &&
                elapsed>=400 && elapsed<=1200 && angle>=30 && angle<=90) {
            emit.accept(new Cue(AWKWARDNESS,target));
            clearTarget();
        } else if (angle>200 || elapsed>1200 || (!mutualReady && elapsed>350) ||
                (s.central && angle<3)) {
            clearTarget();
        }
    }

    private void sweep(long now,double change,Consumer<Cue> emit) {
        int sign=change>0?1:-1;
        if (direction!=sign) {
            direction=sign;
            sweep=0;
            counted=false;
        }
        sweep+=Math.abs(change);
        if (sweep<25 || counted) return;
        counted=true;
        while (!sweeps.isEmpty() && now-sweeps.getFirst()>2000) sweeps.removeFirst();
        sweeps.addLast(now);
        if (sweeps.size()>=3) {
            emit.accept(new Cue(CONFUSION,-1));
            sweeps.clear();
        }
    }

    private void clearTarget() {
        target=-1;
        mutualSince=turned=pending=-1;
        mutualReady=false;
    }
}

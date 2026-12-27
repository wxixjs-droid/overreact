package overreact;

import java.util.EnumMap;
import overreact.Settings.Reaction;
import static overreact.Settings.Reaction.*;

final class Reactions {
    static int cooldown(Reaction reaction) {
        return switch (reaction) {
            case ANGER, CONFUSION -> 5000;
            case SURPRISE -> 4000;
            case JOY, PANIC -> 10000;
            case AWKWARDNESS, BAKA, AFFECTION -> 8000;
            case GLOOM -> 6000;
        };
    }

    static int priority(Reaction reaction) {
        return switch (reaction) {
            case GLOOM -> 9;
            case PANIC -> 8;
            case AFFECTION -> 7;
            case JOY -> 6;
            case BAKA -> 5;
            case ANGER -> 4;
            case SURPRISE -> 3;
            case AWKWARDNESS -> 2;
            case CONFUSION -> 1;
        };
    }

    private final EnumMap<Reaction,Long> ready=new EnumMap<>(Reaction.class);
    private long until, next;
    private Reaction current;
    private int intensity;

    boolean active(long now,Reaction reaction,int level) {
        return current==reaction && now<until && intensity==level;
    }

    boolean accept(long now,Reaction reaction,int level,int cooldown,int spacing) {
        boolean active=now<until;
        boolean upgrade=active && reaction==GLOOM && current==GLOOM && level>intensity;
        boolean loss=active && reaction==GLOOM && level==2 && current!=GLOOM;
        if (!upgrade && ((!loss && now<next) || now<ready.getOrDefault(reaction,0L) ||
                (active && priority(reaction)<=priority(current)))) return false;
        record(now,reaction,level,cooldown,spacing);
        return true;
    }

    void record(long now,Reaction reaction,int level,int cooldown,int spacing) {
        current=reaction;
        intensity=level;
        until=now+(reaction==GLOOM?2000L+2000L*level:(long)(reaction.seconds*1000));
        next=now+spacing;
        ready.put(reaction,now+cooldown);
    }
}

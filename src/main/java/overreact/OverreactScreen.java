package overreact;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.DoubleConsumer;
import static com.mojang.blaze3d.platform.InputConstants.*;
import static java.lang.Math.*;
import static overreact.Settings.Option.*;
import overreact.Settings.Option;
import overreact.Settings.Reaction;
import overreact.Settings.Profile;

final class OverreactScreen extends Screen {
    private static final String[] TABS={"general","reactions","appearance","animation","performance","audio","about","studio"};
    private static final Option[][] GROUPS={
        {ENABLED,MODE,OWN,OTHERS,FIRST,GESTURES,SCALE,FREQUENCY}, {},
        {OPACITY,OUTLINE,BORDER,THICKNESS,GLOSS,LIGHT,HEAD,SHADOW,SATURATION},
        {SPEED,SPRING,INERTIA,SQUASH,SECONDARY,GRAVITY,BOUNCE,COLLISION,REDUCED},
        {MAXIMUM,DISTANCE,DETAIL,PHYSICS,SHADING,CULL}, {SOUNDS,VOICES,VOICE,VOLUME}, {}
    };
    private static final int CREAM=0xfffff1d8, WHITE=0xfff6f7fa, MUTED=0xffb7bbc6, RED=0xffef5445,
            INK=0xff16161c, STONE=0xff35363e, LIGHT_EDGE=0xff777982, GREEN=0xff62bd68;
    private static final int[] SWATCHES={0xff3941,0xf96c38,0xffcb32,0xc0e650,0x52db8c,0x44ddd1,
            0x4abcff,0x687dff,0x9569e4,0xdb68c6,0xff8fba,0xffeed9,0xc0c6d0,0x596071,0x222331};
    private final Screen parent;
    private final Studio studio=new Studio();
    private final long opened=System.nanoTime();
    private final String version=Client.version();
    private final List<Widget> widgets=new ArrayList<>();
    private final Map<String,Double> switches=new HashMap<>();
    private Settings draft=Settings.current.copy();
    private Reaction reaction=Reaction.ANGER,expanded,palette;
    private Motion motion;
    private GuiGraphicsExtractor g;
    private long now,last,pressedAt;
    private double dt;
    private int tab,scroll,limit,contentTop,contentBottom,x,y,w,h,top,bottom,left,right,row,area,areaWidth;
    private int mx,my,clipTop,clipBottom,panelOffset;
    private boolean compact,dragStudio;
    private String savedDraft=Settings.current.json();
    private boolean changed;
    private String focused="",held="",dialog="";
    private Widget dragging;
    private record Widget(String id,int x,int y,int width,int height,int top,int bottom,
                          Runnable action,DoubleConsumer slider,double value,double step) {
        boolean inside(double px,double py) {
            return px>=x && px<x+width && py>=max(top,y) && py<min(bottom,y+height);
        }
        void slide(double px) {
            slider.accept(clamp((px-x)/width,0,1));
        }
    }

    OverreactScreen(Screen parent) {
        super(Component.literal("Overreact"));
        this.parent=parent;
        replay();
    }
    private void replay() {
        motion=new Motion(new Motion.Start(reaction,System.nanoTime(),317,draft.profile(reaction).intensity,
                0,0,0,0,0,0));
    }
    private void select(Reaction value) {
        reaction=value;
        replay();
    }
    private static String key(Option option) { return option.name().toLowerCase(java.util.Locale.ROOT); }
    private static String key(Reaction reaction) { return reaction.name().toLowerCase(java.util.Locale.ROOT); }
    private String tr(String id) { return Component.translatable("overreact."+id).getString(); }
    private void rect(int x,int y,int w,int h,int color) {
        if (w>0 && h>0) g.fill(x,y,x+w,y+h,color);
    }
    private void text(String label,int x,int y,int max,int color) {
        if (max>0) g.text(font,font.plainSubstrByWidth(label,max),x,y,color,false);
    }
    private void centered(String label,int x,int y,int width,int color) {
        text(label,x+max(0,(width-font.width(label))/2),y,width,color);
    }
    private void image(String name,int x,int y,int width,int height,int sourceWidth,int sourceHeight) {
        g.blit(GuiPipeline.TEXTURED,Client.id("textures/gui/"+name+".png"),x,y,0,0,width,height,
                sourceWidth,sourceHeight,sourceWidth,sourceHeight);
    }
    private void frame(int x,int y,int width,int height,int color) {
        rect(x,y,width,height,INK);
        rect(x+1,y+1,width-2,height-3,color);
        rect(x+2,y+1,width-4,1,LIGHT_EDGE);
        rect(x+1,y+height-3,width-2,2,0xff22232b);
        rect(x+1,y+2,1,height-5,0xff51525d);
    }
    private void panel(int x,int y,int width,int height,int index) {
        double f=clamp((now-opened)*1e-9/.29-index*.1,0,1);
        panelOffset=(int)(9*(1-f)*(1-f));
        g.pose().pushMatrix().translate(0,panelOffset);
        frame(x,y,width,height,STONE);
    }
    private boolean widget(String id,int x,int y,int width,int height,Runnable action,DoubleConsumer slide,
                           double value,double step,String tooltip) {
        Widget widget=new Widget(id,x,y+panelOffset,width,height,clipTop+panelOffset,clipBottom+panelOffset,action,slide,value,step);
        widgets.add(widget);
        boolean hover=widget.inside(mx,my) && dialog.isEmpty();
        if (hover && !tooltip.isEmpty()) g.setTooltipForNextFrame(Component.literal(tooltip),mx,my);
        if (focused.equals(id)) {
            rect(x,y,width,1,CREAM);
            rect(x,y+height-1,width,1,CREAM);
        }
        return hover;
    }
    private void button(String id,String label,int x,int y,int width,int height,boolean active,Runnable action) {
        boolean hover=widget(id,x,y,width,height,action,null,0,0,font.width(label)>width-6?label:"");
        int press=held.equals(id)?2:(int)max(0,2-(now-pressedAt)/45000000L)*(focused.equals(id)?1:0);
        int base=active?(hover?0xffff6956:0xffcb4038):(hover?0xff646772:0xff494b56);
        int start=y+press;
        rect(x,y,width,height,INK);
        rect(x+1,start+1,width-2,height-2-press,active?0xff852838:0xff2a2b33);
        rect(x+1,start+1,width-2,height-5-press,base);
        rect(x+2,start+1,width-4,1,active?0xffff9b74:0xff888b95);
        rect(x+1,start+2,1,height-7-press,active?0xfff85e4a:0xff6e707b);
        if (focused.equals(id)) rect(x+1,y+height-2,width-2,1,CREAM);
        centered(label,x+3,start+(height-11)/2,width-6,WHITE);
    }

    private void toggle(String id,int x,int y,boolean state,Runnable action) {
        boolean hover=widget(id,x,y,32,16,action,null,0,0,tr(state?"on":"off"));
        double p=switches.getOrDefault(id,state?1.:0.);
        p+=(state?1-p:-p)*min(1,dt*17);
        switches.put(id,p);
        rect(x,y,32,16,INK);
        rect(x+1,y+1,30,14,state?GREEN:0xff555761);
        rect(x+2,y+2,28,2,state?0xff34803a:0xff32343e);
        int knob=x+1+(int)round(16*p);
        frame(knob,y,14,16,hover?WHITE:0xffd5d7df);
        rect(knob+3,y+1,8,1,WHITE);
        rect(knob+3,y+12,8,1,0xff9b9eaa);
    }
    private void changeTab(int value) {
        tab=value;
        scroll=0;
        palette=null;
        focused="";
    }
    private void header() {
        panel(x,y,w,30,0);
        image("logo",x+8,y+7,59,13,59,13);
        text("v"+version,x+73,y+11,55,MUTED);
        button("close","X",x+w-25,y+5,20,20,false,this::onClose);
        if (w>310 && minecraft.level!=null) {
            String status=tr(ClientEvents.policy==null?"offline":"connected");
            text(status,x+w-33-min(170,font.width(status)),y+11,170,MUTED);
        }
        rect(x+1,y+27,w-2,2,RED);
        g.pose().popMatrix();
    }
    private void mode() {
        draft.set(MODE,draft.on(MODE)?0:1);
    }
    private void navIcon(int index,int px,int py) {
        if (index==5) {
            rect(px,py+3,3,4,CREAM);
            rect(px+3,py+2,1,6,CREAM);
            rect(px+4,py+1,1,8,CREAM);
            rect(px+6,py+3,1,4,CREAM);
            rect(px+8,py+2,1,6,CREAM);
        } else image("nav"+(index==6?5:index),px,py,9,9,9,9);
    }
    private void navigation() {
        if (compact) {
            int size=(w-2)/TABS.length;
            for (int i=0;i<TABS.length;i++) {
                int index=i;
                int px=x+1+size*i;
                button("tab"+i,"",px,top,size-1,21,i==tab,()->changeTab(index));
                if (i<7) navIcon(i,px+(size-9)/2,top+5);
                else image("icon",px+(size-14)/2,top+3,14,14,512,512);
                if (mx>=px && mx<px+size && my>=top && my<top+21)
                    g.setTooltipForNextFrame(Component.literal(tr(TABS[i])),mx,my);
            }
            top+=24;
            return;
        }
        panel(x,top,left,bottom-top,1);
        int size=min(30,(bottom-top-10)/7);
        for (int i=0;i<7;i++) {
            int index=i,py=top+5+i*size;
            int px=x+4+(i==tab?3:0);
            button("tab"+i,"",px,py,left-8,size-2,i==tab,()->changeTab(index));
            navIcon(i,px+6,py+(size-11)/2);
            text(tr(TABS[i]),px+20,py+(size-11)/2,left-31,WHITE);
        }
        g.pose().popMatrix();
    }
    private void footer() {
        panel(x,bottom+3,w,28,4);
        int size=min(82,(w-12)/5);
        String[] ids={"reset","resetAll","cancel","apply","done"};
        Runnable[] actions={this::reset,()->dialog="confirmReset",this::onClose,this::apply,
                ()->{if (apply()) exit();}};
        for (int i=0;i<5;i++) {
            int px=i<2?x+5+size*i:x+w-5-size*(5-i);
            if (i!=0 || tab!=6) button(ids[i],tr(ids[i]),px,bottom+7,size-2,20,i==4,actions[i]);
        }
        if (changed && w-5*size>22) text("*",x+size*2+9,bottom+14,12,RED);
        g.pose().popMatrix();
        panelOffset=0;
    }
    private boolean dirty() { return !draft.json().equals(savedDraft); }
    private boolean apply() {
        try {
            draft.save();
            savedDraft=draft.json();
            changed=false;
            return true;
        } catch (IOException e) {
            dialog="error";
            return false;
        }
    }
    private void reset() {
        if (tab==1) {
            for (Reaction r:Reaction.values()) draft.profiles.put(r,new Profile(r));
        } else if (tab==7) {
            studio.rotation=.32;
            studio.zoom=1;
        } else {
            for (Option o:GROUPS[tab]) draft.set(o,o.initial);
            if (tab==2) for (Reaction r:Reaction.values()) draft.profile(r).color=r.color;
        }
        replay();
    }
    private void exit() { minecraft.gui.setScreen(parent); }
    @Override public void onClose() {
        if (!dialog.isEmpty()) dialog="";
        else if (dirty()) dialog="discard";
        else exit();
    }
    @Override public void removed() {
        ReactionSounds.stopPreview();
        studio.close();
    }
    @Override public void extractBackground(GuiGraphicsExtractor graphics) {}

    private void dialog() {
        g.nextStratum();
        widgets.clear();
        rect(0,0,width,height,0xb0000000);
        int size=min(245,w-8),px=(width-size)/2,py=height/2-35;
        frame(px,py,size,70,STONE);
        centered(tr(dialog),px+5,py+13,size-10,CREAM);
        int bw=(size-18)/2;
        button("back",tr("back"),px+6,py+40,bw,21,false,()->dialog="");
        if (!dialog.equals("error")) {
            button("confirm",tr("confirm"),px+12+bw,py+40,bw,21,true,()->{
                if (dialog.equals("discard")) exit();
                else {
                    draft=new Settings();
                    replay();
                    dialog="";
                }
            });
        }
    }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics) {
        g=graphics;
        now=System.nanoTime();
        dt=min(.05,(now-last)*1e-9);
        last=now;
        mx=g.mouseX();
        my=g.mouseY();
        widgets.clear();
        clipTop=0;
        clipBottom=height;
        w=min(670,width-6);
        h=min(404,height-6);
        x=(width-w)/2;
        y=(height-h)/2;
        compact=w<452 || h<220;
        left=compact?0:w<492?88:100;
        right=compact?0:clamp(w/3,136,210);
        top=y+33;
        bottom=y+h-31;
        rect(0,0,width,height,0xd0121217);
        header();
        navigation();
        if (!compact && tab==7) tab=1;
        if (compact && tab==7) studio(x,w);
        else {
            content();
            if (!compact) studio(x+w-right,right);
        }
        footer();
        if (!dialog.isEmpty()) dialog();
    }

    private void content() {
        int px=x+(compact?0:left+3);
        int width=w-(compact?0:left+right+6);
        panel(px,top,width,bottom-top,2);
        text(tr(TABS[tab]),px+8,top+8,width-16,CREAM);
        rect(px+7,top+21,width-14,1,0xff535660);
        area=px+7;
        areaWidth=width-17;
        contentTop=top+26;
        contentBottom=bottom-5;
        clipTop=contentTop;
        clipBottom=contentBottom;
        g.enableScissor(area,clipTop,area+areaWidth,clipBottom);
        row=contentTop-scroll;
        if (tab==1) reactions();
        else if (tab==6) about();
        else if (tab==5) audio();
        else {
            if (tab>=2) presets();
            for (Option option:GROUPS[tab]) option(option);
            if (tab==2) colors();
        }
        g.disableScissor();
        clipTop=0;
        clipBottom=height;
        limit=max(0,row+scroll-contentBottom);
        scroll=clamp(scroll,0,limit);
        if (limit>0) {
            int track=contentBottom-contentTop;
            int thumb=max(9,track*track/(limit+track));
            rect(px+width-7,contentTop,3,track,INK);
            rect(px+width-7,contentTop+(track-thumb)*scroll/limit,3,thumb,0xffb1b2b9);
        }
        g.pose().popMatrix();
    }
    private void label(String value,int color) {
        text(value,area+3,row+4,areaWidth-6,color);
        row+=16;
    }
    private void option(Option option) {
        String id=option==SCALE?"globalScale":key(option);
        if (option==FREQUENCY) row+=3;
        if (option.step!=1 || option.max>1) {
            double value=draft.get(option);
            slider(id,tr(id),value,option.min,option.max,option.step,v->draft.set(option,v));
            return;
        }
        if (option==MODE || option==GLOSS || option==DETAIL) {
            String state=option==MODE?(draft.on(option)?"physical":"classic"):
                    option==GLOSS?(draft.on(option)?"glossy":"matte"):(draft.on(option)?"full":"simple");
            text(tr(id),area+3,row+7,areaWidth-105,WHITE);
            button(id,tr(state),area+areaWidth-99,row,99,20,draft.on(option),()->{
                if (option==MODE) mode();
                else draft.set(option,draft.on(option)?0:1);
            });
        } else {
            text(tr(id),area+3,row+6,areaWidth-40,WHITE);
            toggle(id,area+areaWidth-34,row+2,draft.on(option),()->{
                draft.set(option,draft.on(option)?0:1);
                if (option==VOICES || option==SOUNDS) ReactionSounds.audition(draft,reaction);
            });
        }
        row+=24;
    }
    private void slider(String id,String label,double value,double low,double high,double step,DoubleConsumer change) {
        String display=step>=1?Integer.toString((int)value):String.format(java.util.Locale.ROOT,"%.2f",value);
        if (id.equals("speed") || id.endsWith("sensitivity") || id.endsWith("scale") || id.equals("globalScale")) display+="×";
        if (id.equals("distance")) display+=" m";
        if (id.equals("frequency") || id.equals("volume")) display+="%";
        text(label,area+3,row+4,areaWidth-53,WHITE);
        text(display,area+areaWidth-6-font.width(display),row+4,48,CREAM);
        double fraction=(value-low)/(high-low);
        int length=areaWidth-14,px=area+6,py=row+17;
        widget(id,px,py-3,length,13,()->{},p->change.accept(clamp(round((low+p*(high-low))/step)*step,low,high)),
                fraction,step/(high-low),label+" "+display);
        rect(px,py+1,length,5,INK);
        rect(px,py+2,(int)(length*fraction),3,RED);
        frame(px+(int)(length*fraction)-4,py-2,9,12,0xffd6d7dc);
        row+=31;
    }
    private void presets() {
        if (tab==4) label(tr("quality"),CREAM);
        int count=tab==2?4:3;
        int cell=areaWidth/count;
        for (int i=0;i<count;i++) {
            int index=i;
            String id="preset"+tab+i;
            button(id,tr(id),area+i*cell,row,cell-2,21,false,()->preset(index));
        }
        row+=27;
    }
    private void preset(int index) {
        for (Option option:GROUPS[tab]) draft.set(option,option.initial);
        if (tab==2) {
            draft.set(SATURATION,new double[]{1,.66,0,1.5}[index]);
            draft.set(BORDER,new double[]{1,.6,1,1.3}[index]);
            draft.set(GLOSS,index==3?1:0);
            for (Reaction r:Reaction.values()) draft.profile(r).color=r.color;
        } else if (tab==3) {
            double energy=new double[]{.55,1,1.65}[index];
            draft.set(SPRING,energy);
            draft.set(INERTIA,energy);
            draft.set(SPEED,index==0?.85:index==1?1:1.2);
        } else {
            draft.set(MAXIMUM,new int[]{6,16,32}[index]);
            draft.set(DISTANCE,new int[]{24,48,96}[index]);
            draft.set(DETAIL,index==0?0:1);
            draft.set(PHYSICS,index==0?0:1);
            draft.set(SHADING,index==0?0:1);
        }
        replay();
    }

    private void colors() {
        label(tr("colors"),CREAM);
        for (Reaction r:Reaction.values()) {
            Profile profile=draft.profile(r);
            String name=key(r);
            text(tr(name),area+3,row+6,areaWidth-65,WHITE);
            button("color"+name,"",area+areaWidth-54,row,52,19,false,()->{
                palette=palette==r?null:r;
                select(r);
            });
            rect(area+areaWidth-50,row+3,44,11,0xff000000|profile.color);
            row+=23;
            if (palette!=r) continue;
            int cell=areaWidth/8;
            for (int i=0;i<SWATCHES.length;i++) {
                int color=SWATCHES[i],px=area+cell*(i%8),py=row+i/8*18;
                button("swatch"+i,"",px,py,cell-2,17,color==profile.color,()->profile.color=color);
                rect(px+3,py+3,cell-8,9,0xff000000|color);
            }
            row+=40;
            for (int shift:new int[]{16,8,0}) {
                int channel=(profile.color>>shift)&255;
                slider("rgb"+shift,shift==16?"R":shift==8?"G":"B",channel,0,255,1,
                        v->profile.color=(profile.color&~(255<<shift))|((int)v<<shift));
            }
        }
    }
    private void reactions() {
        for (Reaction r:Reaction.values()) {
            String name=key(r);
            Profile profile=draft.profile(r);
            frame(area,row,areaWidth,51,r==reaction?0xff49434b:0xff40414a);
            boolean hover=mx>=area && mx<area+areaWidth && my>=row+panelOffset && my<row+51+panelOffset;
            double pulse=hover?sin(now*1e-9*9+r.ordinal()):0;
            int size=27+(int)(pulse*(r==Reaction.ANGER?4:2));
            int sway=r==Reaction.CONFUSION || r==Reaction.BAKA ? (int)(pulse*3):0;
            int lift=r==Reaction.SURPRISE || r==Reaction.AWKWARDNESS ? (int)(pulse*3):0;
            int stretch=r==Reaction.GLOOM?(int)(pulse*4):0;
            image("reaction"+r.ordinal(),area+18-size/2+sway,row+18-size/2+lift,size,size+stretch,128,128);
            text(tr(name),area+37,row+6,areaWidth-77,CREAM);
            toggle(name+"enabled",area+areaWidth-37,row+4,profile.enabled,()->profile.enabled=!profile.enabled);
            text(tr(name+"Info"),area+37,row+19,areaWidth-43,MUTED);
            if (hover && my>=contentTop && my<contentBottom && my<row+panelOffset+30 && dialog.isEmpty())
                g.setTooltipForNextFrame(Component.translatable("overreact."+name+"Hint"),mx,my);
            int half=(areaWidth-12)/2;
            button(name+"play",tr("preview"),area+5,row+31,half,17,false,()->{
                select(r);
                ReactionSounds.preview(draft,r);
                if (compact) changeTab(7);
            });
            button(name+"expand",tr(expanded==r?"collapse":"expand"),area+7+half,row+31,half,17,false,()->{
                expanded=expanded==r?null:r;
                select(r);
            });
            row+=55;
            if (expanded!=r) continue;
            slider(name+"duration",tr("duration"),profile.duration,.5,2,.05,v->profile.duration=v);
            slider(name+"scale",tr("scale"),profile.scale,.5,2,.05,v->profile.scale=v);
            label(tr("intensity"),CREAM);
            intensity(r,area,row,areaWidth);
            row+=26;
            label(tr("local"),0xfff1b772);
            slider(name+"sensitivity",tr("sensitivity"),profile.sensitivity,0,2,.05,v->profile.sensitivity=v);
            slider(name+"cooldown",tr("cooldown"),profile.cooldown,0,10,.5,v->profile.cooldown=v);
            if (r==Reaction.GLOOM) {
                for (String event:new String[]{"events","lowEvents","placementFail","broken","highEvents","lost","explosion"}) label(tr(event),MUTED);
            }
            var policy=ClientEvents.policy;
            label(tr(policy==null?"offline":policy.allows(r)?"allowed":"blocked"),MUTED);
            row+=4;
        }
    }
    private void intensity(Reaction r,int px,int py,int width) {
        int size=width/3;
        for (int i=0;i<3;i++) {
            int index=i;
            button("intensity"+i+(px==area?"row":"studio"),tr("level"+i),px+i*size,py,size-2,20,
                    draft.profile(r).intensity==i,()->{
                        draft.profile(r).intensity=index;
                        select(r);
                    });
        }
    }
    private void audio() {
        option(SOUNDS);
        option(VOLUME);
        option(VOICES);
        row+=4;
        if (!VoiceBank.ready()) {
            label(tr("missingVoice"),MUTED);
            return;
        }
        label(tr("voiceDemo"),CREAM);
        for (var voice:Settings.Voice.values()) {
            String id="voice"+voice.ordinal();
            boolean selected=voice==draft.voice();
            int wide=min(98,areaWidth/2);
            button(id,tr(id),area,row,wide,23,selected,()->{
                draft.set(VOICE,voice.ordinal());
                replay();
                ReactionSounds.audition(draft,reaction);
            });
            text(tr(id+"Line"),area+wide+7,row+7,areaWidth-wide-9,selected?CREAM:MUTED);
            row+=26;
        }
        if (!draft.on(SOUNDS) || draft.get(VOLUME)==0) label(tr("muted"),MUTED);
        else if (!draft.on(VOICES)) label(tr("fxOnly"),MUTED);
        else label(tr("sample")+"  "+tr(key(reaction)),MUTED);
        row+=5;
        label("Voice: Amitaro's Voice Material Studio",MUTED);
    }

    private void about() {
        image("logo",area+4,row+3,118,26,59,13);
        row+=37;
        label("Overreact "+version+"  /  Fabric 26.4",CREAM);
        label("All Rights Reserved",WHITE);
        row+=6;
        label("Voice: Amitaro's Voice",CREAM);
        label("Material Studio",CREAM);
        label("https://amitaro.net/",MUTED);
        row+=6;
        label(tr("server"),CREAM);
        var rules=ClientEvents.policy;
        if (rules==null) label(tr("offline"),MUTED);
        else {
            label(tr("serverRange")+" "+rules.distance()+" m",MUTED);
            label(tr("serverInterval")+" "+rules.spacing()+" ms",MUTED);
        }
        label(tr("licenses"),CREAM);
        label("Fabric API / Loader · Apache-2.0",MUTED);
        label("Mod Menu — MIT",MUTED);
    }

    private void studio(int px,int width) {
        panel(px,top,width,bottom-top,3);
        int inner=width-12;
        px+=6;
        int start=top+22;
        int end=bottom-71;
        if (end<=start) {
            start=top+4;
            end=max(start+1,bottom-49);
        }
        if (start>top+4) centered(tr("studio"),px,top+7,inner,CREAM);
        if (end>start) {
            rect(px,start,inner,end-start,0xff262730);
            for (int i=0;i<inner;i+=12) rect(px+i,start,1,end-start,0xff2b2c35);
            for (int i=start;i<end;i+=12) rect(px,i,inner,1,0xff2b2c35);
            rect(px,start,inner,1,INK);
            widget("view",px,start,inner,end-start,()->{},null,0,0,tr("drag"));
            studio.render(g,px,start,inner,end-start,motion,now,draft);
            if ((now-motion.start().timeNanos())*1e-9*draft.get(SPEED)/draft.profile(reaction).duration > motion.duration()+.7)
                replay();
        }
        int cell=inner/Reaction.values().length;
        int icon=Math.min(15,cell-2);
        for (Reaction r:Reaction.values()) {
            int bx=px+cell*r.ordinal();
            button("pick"+r.ordinal(),"",bx,end+2,cell-1,21,r==reaction,()->{
                select(r);
                ReactionSounds.preview(draft,r);
            });
            image("reaction"+r.ordinal(),bx+(cell-icon)/2,end+4+(15-icon)/2,icon,icon,128,128);
            if (mx>=bx && mx<bx+cell && my>=end+2 && my<end+23)
                g.setTooltipForNextFrame(Component.literal(tr(key(r))),mx,my);
        }
        if (bottom-end>=71) intensity(reaction,px,end+25,inner);
        button("modeStudio",draft.on(MODE)?"3D":"2D",px,bottom-23,37,19,false,this::mode);
        int startReplay=40;
        if (bottom-end<71) {
            button("level",tr("level"+draft.profile(reaction).intensity),px+40,bottom-23,58,19,false,()->{
                var profile=draft.profile(reaction);
                profile.intensity=(profile.intensity+1)%3;
                replay();
            });
            startReplay+=61;
        }
        button("replay",tr("replay"),px+startReplay,bottom-23,inner-startReplay,19,true,()->{
            replay();
            ReactionSounds.preview(draft,reaction);
        });
        g.pose().popMatrix();
    }

    @Override public boolean mouseClicked(MouseButtonEvent event,boolean twice) {
        if (!event.isLeftMouse()) return false;
        for (Widget widget:widgets.reversed()) {
            if (!widget.inside(event.x(),event.y())) continue;
            held=focused=widget.id;
            pressedAt=System.nanoTime();
            dragging=widget;
            dragStudio=widget.id.equals("view");
            if (widget.slider!=null) widget.slide(event.x());
            else widget.action.run();
            changed=dirty();
            return true;
        }
        return false;
    }
    @Override public boolean mouseDragged(MouseButtonEvent event,double dx,double dy) {
        if (dragging==null) return false;
        if (dragStudio) studio.rotation+=dx*.025;
        else if (dragging.slider!=null) {
            dragging.slide(event.x());
            changed=dirty();
        }
        return true;
    }
    @Override public boolean mouseReleased(MouseButtonEvent event) {
        held="";
        dragging=null;
        dragStudio=false;
        pressedAt=System.nanoTime();
        return true;
    }
    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical) {
        if (!dialog.isEmpty()) return true;
        if (widgets.stream().anyMatch(widget->widget.id.equals("view") && widget.inside(x,y))) {
            studio.zoom=clamp(studio.zoom+vertical*.08,.55,1.75);
        } else scroll=clamp(scroll-(int)(vertical*28),0,limit);
        return true;
    }
    @Override public boolean keyPressed(KeyEvent event) {
        int key=event.key();
        if (key==KEY_ESCAPE) {
            onClose();
            return true;
        }
        if (widgets.isEmpty()) return false;
        int index=-1;
        for (int i=0;i<widgets.size();i++) if (widgets.get(i).id.equals(focused)) index=i;
        if (key==KEY_TAB || key==KEY_UP || key==KEY_DOWN) {
            int delta=key==KEY_UP || event.hasShiftDown() ? -1:1;
            Widget next=widgets.get(floorMod(index<0 && delta<0 ? -1:index+delta,widgets.size()));
            focused=next.id;
            if (next.top==contentTop) {
                scroll=clamp(scroll+min(0,next.y-next.top)+max(0,next.y+next.height-next.bottom),0,limit);
            }
            return true;
        }
        if (index<0) return false;
        Widget active=widgets.get(index);
        if (active.id.equals("view") && (key==KEY_EQUALS || key==KEY_MINUS)) {
            studio.zoom=clamp(studio.zoom+(key==KEY_EQUALS?.08:-.08),.55,1.75);
            return true;
        }
        if (key==KEY_RETURN || key==KEY_SPACE || key==KEY_NUMPADENTER) {
            active.action.run();
            changed=dirty();
            pressedAt=System.nanoTime();
            return true;
        }
        if ((key==KEY_LEFT || key==KEY_RIGHT) && (active.slider!=null || active.id.equals("view"))) {
            int step=key==KEY_LEFT?-1:1;
            if (active.slider!=null) active.slider.accept(clamp(active.value+step*active.step,0,1));
            else studio.rotation+=step*.15;
            changed=dirty();
            return true;
        }
        return false;
    }
}

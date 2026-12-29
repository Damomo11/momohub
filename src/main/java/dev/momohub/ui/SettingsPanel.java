package dev.momohub.ui;

import static dev.momohub.Texts.t;

import java.awt.Rectangle;
import dev.momohub.BuildInfo;
import dev.momohub.Preferences;
import dev.momohub.update.Mirror;
import dev.momohub.update.Updates;
import static dev.momohub.ui.Hub.*;
import static dev.momohub.ui.HubForms.general;
import static dev.momohub.ui.Glyph.*;
import static dev.momohub.ui.Pen.*;
import static dev.momohub.update.Updates.Phase.*;

final class SettingsPanel {
    private static final BuildInfo BUILD=BuildInfo.CURRENT;
    private static final String PROJECT_URL="https://github.com/"+BUILD.repository();
    private final java.util.function.Consumer<String> clipboard;
    private String copiedLink="";
    private long copiedUntil;
    private final Hub hub;
    private final Preferences prefs;
    private final Updates updates;
    private int settingsTab;
    private boolean choosing;

    SettingsPanel(Hub hub,Preferences prefs,Updates updates,java.util.function.Consumer<String> clipboard) {
        this.hub=hub;
        this.prefs=prefs;
        this.updates=updates;
        this.clipboard=clipboard;
    }

    boolean generalTab() { return settingsTab==0; }
    boolean choosing() { return choosing; }
    void dismiss() { choosing=false; }
    void clearCopy() { copiedLink=""; }

    boolean copyExpired() {
        return !copiedLink.isEmpty() && System.nanoTime()>=copiedUntil;
    }
    private void linkButton(Pen p,String label,String url,int x) {
        boolean hot=hub.target(label,x,169,132,42,()->{
            clipboard.accept(url);
            copiedLink=label;
            copiedUntil=System.nanoTime()+1_600_000_000L;
        });
        boolean copied=copiedLink.equals(label);
        p.fill(round(x,169,132,42,13),alpha(ON,hot?36:18));
        (copied?CHECK:COPY).at(p,x+25,190,18,ACCENT);
        p.center(p.fit(copied?t("ui.copied","已复制"):label,89,17,true),x+83,190,17,hot||copied?ACCENT:INK);
    }
    void paint(Pen p,Updates.State status) {
        for(int i=0;i<2;i++) {
            int tab=i,x=55+120*i;
            boolean hot=hub.target("settings"+i,x,169,111,42,()->settingsTab=tab);
            if(settingsTab==i||hot) p.fill(round(x,169,111,42,13),settingsTab==i?col(ACCENT):alpha(ON,19));
            p.text(i==0?t("ui.general","常规"):t("ui.updates","版本更新"),x+55,190,18,settingsTab==i?0xFFFFFF:SUB,settingsTab==i,true);
        }
        if(status.phase()==AVAILABLE || status.phase()==STAGED) p.fill(oval(270,172,8,8),GOLD);
        linkButton(p,"GitHub",PROJECT_URL,461);
        linkButton(p,t("ui.report_bug","报告 BUG"),PROJECT_URL+"/issues/new?template=bug_report.yml",605);
        hub.rule(p,56,228,680);
        if(settingsTab==1) { updatePage(p,status); return; }
        var rows=general(prefs);
        for(int i=0;i<rows.size();i++) hub.configRow(p,rows.get(i),i,272+i*68);
    }
    private void updatePage(Pen p,Updates.State status) {
        Art.pie(p,75,260,80);
        p.title("MomoHub  v"+BUILD.version(),175,283,25,INK);
        p.label(p.fit(status.message(),345,18,false),177,324,18,status.phase()==FAILED?0xAB334F:status.phase()==STAGED?ON:SUB);
        boolean busy=status.locked();
        boolean active=!busy&&hub.target("update",530,270,180,60,()->updates.start(Mirror.of(prefs.mirror),false));
        p.fill(round(530,270,180,60,13),busy?MUTED:active?ON:ACCENT);
        (status.phase()==STAGED?CHECK:status.phase()==AVAILABLE?CLOUD:RELOAD).at(p,565,300,21,BASE);
        p.center(p.fit(status.action(),124,17,true),637,299,17,BASE);
        if(status.phase()==DOWNLOADING) p.fill(round(530,345,1.8*status.progress(),5,3),ON);
        hub.rule(p,73,367,646);
        boolean auto=hub.target("automatic",65,376,664,84,()->{
            prefs.automatic=!prefs.automatic;
            hub.save();
            updates.automatic(prefs.automatic,Mirror.of(prefs.mirror));
        });
        hub.registerReset(new Rectangle(65,376,664,84),()->{
            if(prefs.automatic) {
                prefs.automatic=false;
                updates.automatic(false,Mirror.of(prefs.mirror));
            }
        });
        hub.registerReset(new Rectangle(65,474,664,96),()->prefs.mirror=0);
        RELOAD.at(p,104,418,26,ACCENT);
        p.title(t("ui.automatic_updates","自动更新"),145,417,20,INK);
        hub.toggleSwitch(p,661,418,prefs.automatic,auto);
        hub.rule(p,73,466,646);
        GLOBE.at(p,104,521,26,ACCENT);
        p.title(t("ui.download_source","下载线路"),145,520,20,INK);
        boolean pick=hub.target("mirrors",468,494,243,54,()->choosing=true);
        p.fill(round(468,494,243,54,11),pick?alpha(ON,22):alpha(0xFFFFFF,206));
        p.label(Mirror.of(prefs.mirror).displayName(),491,520,18,INK);
        DOWN.at(p,684,521,19,SUB);
    }
    void mirrorMenu(Pen p) {
        hub.scrim(p);
        int top=195, rowHeight=45;
        hub.box(p,458,top-10,263,Mirror.values().length*rowHeight+20);
        for(Mirror m:Mirror.values()) {
            int y=top+rowHeight*m.ordinal();
            boolean selected=Mirror.of(prefs.mirror)==m;
            boolean hot=hub.target("mirror"+m.ordinal(),468,y,243,rowHeight,()->{prefs.mirror=m.ordinal();hub.save();choosing=false;});
            if(hot) p.fill(round(468,y,243,rowHeight,10),alpha(ON,25));
            p.label(m.displayName(),489,y+22,18,selected?ACCENT:INK);
            if(selected) CHECK.at(p,684,y+22,20,ACCENT);
        }
    }
}

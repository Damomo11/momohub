package dev.momohub.ui;

import static dev.momohub.Texts.t;

import dev.momohub.Feature;
import dev.momohub.Preferences;
import static dev.momohub.ui.Hub.*;
import static dev.momohub.ui.Pen.*;

final class ShortcutPanel {
    private final Hub hub;
    private final Preferences prefs;
    private String recording="",warning="";

    ShortcutPanel(Hub hub,Preferences prefs) {
        this.hub=hub;
        this.prefs=prefs;
    }

    boolean recording() { return !recording.isEmpty(); }
    void cancel() { recording=""; }

    private String name(String id) {
        if(Preferences.ACTIONS.containsKey(id)) return dev.momohub.Texts.t("shortcut."+id,Preferences.ACTIONS.get(id));
        if(id.startsWith("plugin.") && prefs.plugins!=null) {
            var entry=prefs.plugins.installed().get(id.substring("plugin.".length()));
            if(entry!=null) return entry.entry().name();
        }
        return Feature.ALL.stream().filter(f->f.id().equals(id)).map(Feature::name).findFirst().orElse(t("ui.open_momohub","打开 MomoHub"));
    }
    void listen(String id) {
        recording=id;
        chordPreview="";
        warning="";
    }
    private String chordPreview="";
    void previewKeys(String value) { chordPreview=value; warning=""; }
    void capture(String combo) {
        if(!recording()||combo==null) return;
        if(combo.isEmpty()) {warning=t("ui.choose_another_key","请换一个按键");return;}
        String conflict=prefs.conflict(recording,combo);
        if(conflict!=null) {warning=t("shortcut.conflict","%s 已绑定到 %s",dev.momohub.Chords.display(combo),name(conflict));return;}
        if(combo.equals("reset")) prefs.shortcuts.remove(recording);
        else prefs.shortcuts.put(recording,combo);
        recording="";
        hub.save();
    }

    void paint(Pen p) {
        hub.scrim(p);
        hub.box(p,258,210,544,262);
        p.center(name(recording),530,256,23,INK);
        p.fill(round(302,294,456,71,12),alpha(ACCENT,23));
        p.center(warning.isEmpty()?(chordPreview.isEmpty()?t("ui.press_keys_then_release_to_confirm","按下按键，松开确认"):dev.momohub.Chords.display(chordPreview)):warning,530,329,warning.isEmpty()?21:16,ACCENT);

        boolean reset=hub.target("resetKey",348,391,160,46,()->capture("reset"));
        p.center(t("ui.clear_binding","清除绑定"),428,414,18,reset?ACCENT:INK);
        boolean cancel=hub.target("cancel",552,391,160,46,hub::escape);
        p.center(t("ui.cancel","取消"),632,414,18,cancel?ACCENT:INK);
    }
    void resetButton(Pen p,String id,int x,int y) {
        boolean active=hub.target("reset"+id,x-24,y-20,48,40,()->{prefs.shortcuts.remove(id);hub.save();});
        p.text(t("ui.reset","重置"),x,y,17,active?ACCENT:prefs.shortcuts.containsKey(id)?INK:MUTED,false,true);
    }
}

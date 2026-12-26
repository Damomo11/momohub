package dev.momohub;

import dev.momohub.platform.ScreenCompat;
import static com.mojang.blaze3d.platform.InputConstants.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import java.util.*;

public final class Keys {
    private static final Map<String,Integer> CODES=new LinkedHashMap<>();
    private static final Chords state=new Chords();
    private static Preferences prefs;
    static {
        for(int i=0;i<26;i++) CODES.put(String.valueOf((char)('A'+i)),KEY_A+i);
        for(int i=1;i<=9;i++) CODES.put(""+i,KEY_1+i-1);
        CODES.put("0",KEY_0);
        for(int i=1;i<=12;i++) CODES.put("F"+i,KEY_F1+i-1);
        for(int i=1;i<=9;i++) CODES.put("Num"+i,KEY_NUMPAD1+i-1);
        CODES.put("Num0",KEY_NUMPAD0);
        CODES.put("左Ctrl",KEY_LCONTROL); CODES.put("右Ctrl",KEY_RCONTROL);
        CODES.put("左Shift",KEY_LSHIFT); CODES.put("右Shift",KEY_RSHIFT);
        CODES.put("左Alt",KEY_LALT); CODES.put("右Alt",KEY_RALT);
        CODES.put("Space",KEY_SPACE); CODES.put("Tab",KEY_TAB);
        CODES.put("Enter",KEY_RETURN); CODES.put("NumEnter",KEY_NUMPADENTER);
        CODES.put("Up",KEY_UP); CODES.put("Down",KEY_DOWN); CODES.put("Left",KEY_LEFT); CODES.put("Right",KEY_RIGHT);
        CODES.put("Home",KEY_HOME); CODES.put("End",KEY_END); CODES.put("Ins",KEY_INSERT);
        CODES.put("PgUp",KEY_PAGEUP); CODES.put("PgDn",KEY_PAGEDOWN);
        CODES.put("[",KEY_LBRACKET); CODES.put("]",KEY_RBRACKET); CODES.put("=",KEY_EQUALS);
        CODES.put("-",KEY_MINUS); CODES.put(",",KEY_COMMA); CODES.put(".",KEY_PERIOD);
        CODES.put(";",KEY_SEMICOLON); CODES.put("~",KEY_GRAVE); CODES.put("/",KEY_SLASH);
        CODES.put("'",KEY_APOSTROPHE); CODES.put("\\",KEY_BACKSLASH);
    }

    public static String name(int code) {
        for(var e:CODES.entrySet()) if(e.getValue()==code) return e.getKey();
        return "";
    }

    public static String combo(KeyEvent event) {
        var names=new LinkedHashSet<String>();
        String name=name(event.key());
        if(name.isEmpty() || name.startsWith("右") || name.startsWith("左")) return name;
        if(event.hasControlDown()) names.add("Ctrl");
        if(event.hasAltDown()) names.add("Alt");
        if(event.hasShiftDown()) names.add("Shift");
        names.add(name);
        return Chords.format(names);
    }

    public static void configure(Preferences settings) { prefs=settings; state.clear(); }
    public static void event(long window,int action,KeyEvent event) {
        Minecraft client=Minecraft.getInstance();
        if(prefs==null || action==REPEAT || client.getWindow().handle()!=window) return;
        if(ScreenCompat.current(client)!=null || client.player==null || !client.isWindowActive()) { state.clear(); return; }
        String key=name(event.key());
        if(key.isEmpty()) { state.cancelTap(); return; }
        if(action==PRESS) state.press(key,prefs.shortcuts);
        if(action==RELEASE) state.release(key,prefs.shortcuts);
    }
    public static boolean controlScroll() {
        Minecraft client=Minecraft.getInstance();
        boolean ctrl=isKeyDown(client.getWindow(),KEY_LCONTROL)||isKeyDown(client.getWindow(),KEY_RCONTROL);
        if(ctrl) state.cancelTap();
        return ctrl;
    }
    private static boolean snap;
    public static boolean snapping() { return snap; }

    public static List<String> pressed(Minecraft client,Preferences settings,boolean allowed) {
        if(!allowed) state.clear();
        snap=allowed && state.active(settings.shortcuts.get("soul.snap"));
        return state.drain();
    }
}

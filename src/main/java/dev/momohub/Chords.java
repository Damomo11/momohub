package dev.momohub;

import java.util.*;

/** Physical keys are tracked separately. A modifier used alone retains its side. */
public final class Chords {
    private final Set<String> down=new LinkedHashSet<>();
    private final Set<String> waiting=new LinkedHashSet<>();
    private final List<String> ready=new ArrayList<>();
    private static final List<String> MODS=List.of("Ctrl","Alt","Shift");

    private static String generic(String k) {
        return k.startsWith("左") || k.startsWith("右") ? k.substring(1) : k;
    }
    private static Set<String> parts(String combo) {
        return new LinkedHashSet<>(Arrays.asList(combo.split("\\+")));
    }
    public static boolean same(String a,String b) { return parts(a).equals(parts(b)); }

    public static String display(String combo) {
        return combo.replace("左",Texts.t("shortcut.left","左"))
            .replace("右",Texts.t("shortcut.right","右"));
    }

    public static String format(Collection<String> held) {
        if(held.size()==1) return held.iterator().next();
        Set<String> names=new LinkedHashSet<>();
        for(String m:MODS) for(String k:held) if(generic(k).equals(m)) names.add(m);
        for(String k:held) if(!MODS.contains(generic(k))) names.add(k);
        return String.join("+",names);
    }
    private boolean matches(Set<String> wanted) {
        for(String k:wanted) if(!down.contains(k) && !(MODS.contains(k) &&
            (down.contains("左"+k) || down.contains("右"+k)))) return false;
        for(String key:down) {
            String mod=generic(key);
            if(MODS.contains(mod) && !wanted.contains(mod) && !wanted.contains(key)) return false;
        }
        return true;
    }
    public boolean active(String combo) { return combo!=null && matches(parts(combo)); }
    public void cancelTap() { waiting.clear(); }
    public void clear() { down.clear(); waiting.clear(); ready.clear(); }
    public void press(String key,Map<String,String> bindings) {
        if(!down.add(key)) return;
        waiting.clear();
        int longest=0;
        String chosen=null;
        Set<String> best=Set.of();
        for(var entry:bindings.entrySet()) {
            var keys=parts(entry.getValue());
            if(keys.size()<=longest || !(keys.contains(key) || keys.contains(generic(key))) || !matches(keys)) continue;
            longest=keys.size();
            best=keys;
            chosen=entry.getKey();
        }
        if(chosen==null || chosen.equals("soul.snap")) return;
        boolean defer=MODS.contains(generic(key));
        // Delay a shorter shortcut until release if it is the start of another binding.
        for(String combo:bindings.values()) {
            var other=parts(combo);
            if(other.size()>longest && other.containsAll(best)) defer=true;
        }
        if(defer) waiting.add(chosen);
        else ready.add(chosen);
    }
    public void release(String key,Map<String,String> bindings) {
        if(!down.contains(key)) return;
        for(String id:waiting) {
            var combo=bindings.get(id);
            if(combo!=null && (parts(combo).contains(key)||parts(combo).contains(generic(key))) && active(combo))
                ready.add(id);
        }
        waiting.clear();
        down.remove(key);
    }
    public List<String> drain() {
        if(ready.isEmpty()) return List.of();
        var result=List.copyOf(ready);
        ready.clear();
        return result;
    }
}

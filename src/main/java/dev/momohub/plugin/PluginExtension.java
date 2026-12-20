package dev.momohub.plugin;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** UI settings supplied by an installed Fabric add-on at client startup. */
public record PluginExtension(String version,List<Setting> settings,List<String> instructions) {
    private static final Map<String,PluginExtension> REGISTERED=new HashMap<>();

    public PluginExtension {
        settings=List.copyOf(settings);
        instructions=List.copyOf(instructions);
        if(settings.size()>5) throw new IllegalArgumentException("At most five settings");
    }

    public record Setting(String key,String label,String unit,int min,int max,int scale,int defaultValue,boolean toggle) {
        public static Setting toggle(String key,String label,boolean defaultValue) {
            return new Setting(key,label,"",0,1,1,defaultValue?1:0,true);
        }

        public static Setting number(String key,String label,String unit,int min,int max,int scale,int defaultValue) {
            return new Setting(key,label,unit,min,max,scale,defaultValue,false);
        }
    }

    public static void register(String id,PluginExtension extension) { REGISTERED.put(id,extension); }
    static PluginExtension find(String id) { return REGISTERED.get(id); }
}

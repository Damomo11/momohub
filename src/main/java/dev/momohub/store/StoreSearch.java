package dev.momohub.store;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

public final class StoreSearch {
    private static final String[] READINGS=new String[0xa000-0x4e00];
    static {
        // Single-character readings generated offline from cloud-store's MIT-licensed pinyin-pro.
        try(var in=StoreSearch.class.getResourceAsStream("/assets/momohub/pinyin.txt")) {
            if(in!=null) new BufferedReader(new InputStreamReader(in,StandardCharsets.UTF_8)).lines()
                .forEach(line->READINGS[line.charAt(0)-0x4e00]=line.substring(1).intern());
        } catch(IOException e) { System.err.println("MomoHub pinyin: "+e); }
    }
    public static String index(String name) {
        String lower=name.toLowerCase(Locale.ROOT);
        StringBuilder full=new StringBuilder(),initials=new StringBuilder();
        for(char c:lower.toCharArray()) {
            if(Character.isWhitespace(c)) continue;
            String p=c>=0x4e00 && c<0xa000?READINGS[c-0x4e00]:null;
            if(p==null) { full.append(c); initials.append(c); }
            else { full.append(p); initials.append(p.charAt(0)); }
        }
        return lower+" "+full+" "+initials;
    }
}

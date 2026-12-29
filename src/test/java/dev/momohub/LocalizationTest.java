package dev.momohub;

import dev.momohub.update.Updates;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.locale.Language;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LocalizationTest {
    private static Map<String,String> language(String id) throws Exception {
        var translations=new HashMap<String,String>();
        try(var file=LocalizationTest.class.getResourceAsStream("/assets/momohub/lang/"+id+".json")) {
            assertNotNull(file);
            Language.loadFromJson(file,translations::put);
        }
        return translations;
    }

    @Test void aLanguageReloadUpdatesSharedLabelsAndPreExistingUpdateState() throws Exception {
        var en=language("en_us");
        var zh=language("zh_cn");
        assertEquals(en.keySet(),zh.keySet());
        var feature=Feature.ALL.stream().filter(f->f.id().equals("store")).findFirst().orElseThrow();
        var updates=new Updates(null,null);
        try {
            Texts.use(en::getOrDefault);
            assertEquals("Barrel Storage",feature.name());
            assertTrue(feature.matches("BARREL STORAGE"));
            assertEquals("Updates not checked",updates.state().message());
            assertEquals("7 item types",Texts.t("store.item_types","",7));
            assertEquals("Cleared 7 local vault records within 3 blocks",Texts.t("vault.reset_result","",3,7));

            Texts.use(zh::getOrDefault);
            assertEquals("木桶仓库",feature.name());
            assertTrue(feature.matches("mtck"));
            assertEquals("尚未检查更新",updates.state().message());
            assertEquals("7 种物品",Texts.t("store.item_types","",7));
        } finally {
            Texts.use((key,fallback)->fallback);
        }
    }
}

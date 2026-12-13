package me.zer0m1nd.thaumacont.base.client.config;

import com.electronwill.nightconfig.toml.*;
import java.nio.file.*;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import me.zer0m1nd.thaumacont.base.config.TCConfig;
import static org.junit.jupiter.api.Assertions.*;

class AlchemyConfigEntryTest {
    @TempDir Path world;
    @Test void allAlchemyFieldsAreEditableAndReopenWithTheirValues()throws Exception {
        var entries=ConfigEntry.all(TCConfig.SERVER_SPEC).stream().filter(e->e.key().startsWith("alchemy."))
                .collect(Collectors.toMap(ConfigEntry::key,e->e));
        var flag=entries.get("alchemy.balance_loop_recipes");var rate=entries.get("alchemy.loop_recipe_multiplier");var mob=entries.get("alchemy.entity_essentia_multiplier");
        assertEquals(3,entries.size());assertEquals(true,flag.definition().getDefault());assertEquals("default",rate.definition().getDefault());assertEquals(4,mob.definition().getDefault());
        assertEquals(List.of("true","false"),flag.choices());assertEquals("default",rate.parse("default"));assertEquals("1",rate.parse("1"));
        for(String s:List.of("-1","garbage","NaN","Infinity"))assertThrows(IllegalArgumentException.class,()->rate.parse(s));
        assertThrows(IllegalArgumentException.class,()->mob.parse("65"));assertThrows(IllegalArgumentException.class,()->mob.parse("-1"));
        var file=world.resolve("serverconfig/thaumacontinuum-server.toml");var data=TomlFormat.newConfig();
        data.set(flag.path(),flag.parse("false"));data.set(rate.path(),rate.parse("1.25"));data.set(mob.path(),mob.parse("3"));
        ConfigFile.writeText(file,new TomlWriter().writeToString(data));var reread=new TomlParser().parse(Files.readString(file));
        assertEquals("false",flag.display(reread.get(flag.path())));assertEquals("1.25",rate.display(reread.get(rate.path())));assertEquals("3",mob.display(reread.get(mob.path())));
    }
}

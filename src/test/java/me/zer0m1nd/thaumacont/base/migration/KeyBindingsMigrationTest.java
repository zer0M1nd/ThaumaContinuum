package me.zer0m1nd.thaumacont.base.migration;

import java.nio.file.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.assertEquals;

class KeyBindingsMigrationTest {
    @Test void retainsCustomInputModifiersAndAlreadyConfiguredCurrentKeys(@TempDir Path dir) throws Exception {
        var options = dir.resolve("options.txt");
        String previous = "key_key.thaumcraft.change_focus:key.keyboard.z:SHIFT\r\n"
                + "key_key.thaumicfutures.builder_link:key.mouse.4\r\n"
                + "key_key.thaumacont_futures.builder_link:key.keyboard.x\r\nlang:zh_cn";
        Files.writeString(options, previous);
        InstanceNamespaces.migrate(dir);
        InstanceNamespaces.migrate(dir);
        assertEquals(previous.replace("thaumcraft.change_focus", "thaumacontinuum.change_focus"), Files.readString(options));
    }
}

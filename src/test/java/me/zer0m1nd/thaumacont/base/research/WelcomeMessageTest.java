package me.zer0m1nd.thaumacont.base.research;

import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class WelcomeMessageTest {
    @Test void attributionHasTwoIndependentLinksAndAnUnlinkedRemake() throws Exception {
        var message = KnowledgeSavedData.welcomeAttribution();
        var content = assertInstanceOf(TranslatableContents.class, message.getContents());
        assertNull(message.getStyle().getClickEvent());
        assertEquals(3, content.getArgs().length);
        var remake = (Component) content.getArgs()[0];
        var original = (Component) content.getArgs()[1];
        var author = (Component) content.getArgs()[2];
        assertNull(remake.getStyle().getClickEvent());
        assertNull(remake.getStyle().getHoverEvent());
        assertFalse(remake.getStyle().isUnderlined());
        assertEquals("Azanor", author.getString());
        for (var name : java.util.List.of(remake, original, author)) {
            assertEquals(TextColor.fromLegacyFormat(ChatFormatting.LIGHT_PURPLE), name.getStyle().getColor());
        }
        link(original, "https://www.curseforge.com/minecraft/mc-mods/thaumcraft/files/2227552");
        link(author, "https://www.curseforge.com/members/azanor13/projects");
        var folder = Path.of("src/generated/resources/assets/thaumacontinuum/lang");
        for (String locale : java.util.List.of("zh_cn", "en_us")) {
            var lang = JsonParser.parseString(Files.readString(folder.resolve(locale + ".json"))).getAsJsonObject();
            // Pre-4.4.1.1 servers still send both legacy translation keys.
            assertTrue(lang.has("thaumacontinuum.welcome.source"));
            assertTrue(lang.has("thaumacontinuum.welcome.remake_link"));
            var title = (TranslatableContents) remake.getContents();
            var source = (TranslatableContents) original.getContents();
            var template = lang.get(content.getKey()).getAsString();
            String rendered = template.formatted(lang.get(title.getKey()).getAsString(),
                    lang.get(source.getKey()).getAsString(), author.getString());
            if (locale.equals("zh_cn")) {
                assertEquals("《神秘承续》是《神秘时代 4》的非官方现代重制；原作由 Azanor 创作。", rendered);
            } else {
                assertEquals(content.getFallback(), template);
                assertEquals("Thauma Continuum is an unofficial modern remake of Thaumcraft 4. The original was created by Azanor.", rendered);
            }
        }
    }

    private static void link(Component name, String url) {
        var style = name.getStyle();
        assertTrue(style.isUnderlined());
        assertNotNull(style.getHoverEvent());
        assertEquals(ClickEvent.Action.OPEN_URL, style.getClickEvent().getAction());
        assertEquals(url, style.getClickEvent().getValue());
    }
}

package me.zer0m1nd.thaumacont.base.resources;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.StringDecomposer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import me.zer0m1nd.thaumacont.base.client.BookComponents;
import me.zer0m1nd.thaumacont.base.client.BookTextAmendments;
import me.zer0m1nd.thaumacont.base.research.BookTextPatches;
import me.zer0m1nd.thaumacont.base.research.ChineseBookTypography;
import me.zer0m1nd.thaumacont.base.research.ResearchText;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** Local migration comparison: the original JAR and pre-migration text never become test resources. */
class ExternalResourceParityTest {
    @TempDir Path game;

    @Test void convertedLanguagesPreserveUnchangedTranslationsAndAuthoredOverrides() throws Exception {
        Path original = Path.of("references/Thaumcraft-1.7.10-4.2.3.5.jar");
        Path baseline = Path.of(".tooling/external-resources-before");
        assumeTrue(Files.isRegularFile(original) && Files.isDirectory(baseline), "Private migration references required");
        var mapping = OriginalResources.mappings();
        var source = OriginalResources.read(original, mapping);
        assertTrue(source.reference());
        var output = ExternalResourceCache.convert(source, mapping);
        for (String locale : new String[] {"en_us", "zh_cn"}) {
            var actual = JsonParser.parseString(new String(output.get("assets/thaumacontinuum/lang/" + locale + ".json"), StandardCharsets.UTF_8)).getAsJsonObject();
            var authored = JsonParser.parseString(Files.readString(Path.of("src/generated/resources/assets/thaumacontinuum/lang/" + locale + ".json"))).getAsJsonObject();
            authored.entrySet().forEach(entry -> actual.add(entry.getKey(), entry.getValue()));
            var expected = JsonParser.parseString(Files.readString(baseline.resolve(locale + ".json")));
            for (var entry : expected.getAsJsonObject().entrySet()) {
                String key = me.zer0m1nd.thaumacont.base.migration.SeriesNamespaces.languageKey(entry.getKey());
                if (key.equals("itemGroup.thaumacontinuum")) {
                    assertEquals(locale.equals("zh_cn") ? "神秘承续" : "Thauma Continuum", actual.get(key).getAsString());
                    continue;
                }
                if (key.equals("commands.thaumacontinuum.debug.environment")) {
                    assertTrue(actual.get(key).getAsString().startsWith("Thauma Continuum"));
                    continue;
                }
                if (key.equals("commands.thaumacontinuum.debug.iron.pass")) {
                    assertFalse(actual.get(key).getAsString().contains("TC4"));
                    continue;
                }
                if (key.startsWith("block.thaumacontinuum.cultist_banner")) continue;
                // Explicit corrections to two erroneous original Chinese rod names.
                if (locale.equals("zh_cn") && java.util.Set.of("item.Wand.ice.rod","item.Wand.bone.rod").contains(entry.getKey())) continue;
                assertEquals(entry.getValue(), actual.get(key), locale + " " + entry.getKey());
            }
            authored.entrySet().forEach(entry -> assertEquals(entry.getValue(), actual.get(entry.getKey())));
        }
        Path cache = ExternalResourceCache.prepare(game, source, mapping);
        Path damaged = cache.resolve("assets/thaumacontinuum/lang/en_us.json");
        Files.writeString(damaged, "incomplete");
        assertEquals(cache, ExternalResourceCache.prepare(game, source, mapping));
        assertArrayEquals(output.get("assets/thaumacontinuum/lang/en_us.json"), Files.readAllBytes(damaged));
        for (var entry : mapping.entrySet()) assertArrayEquals(
                ExternalResourceCache.adaptMappedResource(entry.getKey(), source.resources().get(entry.getValue())),
                output.get(entry.getKey()), entry.getKey());
        String adaptedShader = new String(output.get("assets/minecraft/shaders/program/color_convolve2.fsh"), StandardCharsets.UTF_8);
        assertTrue(adaptedShader.startsWith("#version 150"));
        assertTrue(adaptedShader.contains("out vec4 fragColor;"));
        assertFalse(adaptedShader.contains("gl_FragColor"));
        assertFalse(adaptedShader.contains("texture2D"));
    }

    @Test void spanBasedBookPatchesAndResearchAmendmentsMatchExternalJarWithoutWarnings() throws Exception {
        Path original = Path.of("references/Thaumcraft-1.7.10-4.2.3.5.jar");
        assumeTrue(Files.isRegularFile(original), "Private original JAR required");
        var mapping = OriginalResources.mappings();
        var output = ExternalResourceCache.convert(OriginalResources.read(original, mapping), mapping);
        var chineseRules = BookTextPatches.decode(JsonParser.parseString(
                Files.readString(Path.of("src/main/resources/assets/thaumacontinuum/book_text/chinese.json"))).getAsJsonObject());
        var zhTwRules = BookTextPatches.decode(JsonParser.parseString(
                Files.readString(Path.of("src/main/resources/assets/thaumacontinuum/book_text/zh_tw.json"))).getAsJsonObject());
        var locales = java.util.Map.of(
                "en_us", JsonParser.parseString(new String(output.get("assets/thaumacontinuum/lang/en_us.json"), StandardCharsets.UTF_8)).getAsJsonObject(),
                "zh_cn", JsonParser.parseString(new String(output.get("assets/thaumacontinuum/lang/zh_cn.json"), StandardCharsets.UTF_8)).getAsJsonObject(),
                "zh_tw", JsonParser.parseString(new String(output.get("assets/thaumacontinuum/lang/zh_tw.json"), StandardCharsets.UTF_8)).getAsJsonObject());
        for (var patch : chineseRules.patches()) {
            for (String loc : patch.locales()) for (String key : patch.keys()) {
                String before = locales.get(loc).get(key).getAsString();
                String after = chineseRules.apply(loc, key, before, msg -> fail(msg));
                assertNotEquals(before, after, loc + " " + key);
                locales.get(loc).addProperty(key, after);
            }
        }
        String harvestZh = ChineseBookTypography.normalize(locales.get("zh_cn").get("tc.research_page.COREHARVEST.1").getAsString(), "zh_cn");
        assertTrue(harvestZh.contains("自动重新播种"));
        assertFalse(harvestZh.contains("绑定."));
        for (var span : zhTwRules.protectSpans()) {
            assertTrue(span.resolve(locales.get("zh_tw").get(span.key()).getAsString()).isPresent(), span.key());
        }
        var replacements = JsonParser.parseString(Files.readString(
                Path.of("src/main/resources/data/thaumacontinuum/research_text_replacements/thaumacontinuum.json")))
                .getAsJsonObject().getAsJsonArray("entries");
        for (var el : replacements) {
            var rule = el.getAsJsonObject();
            String key = rule.getAsJsonArray("keys").get(0).getAsString();
            var singleRule = new JsonArray();
            singleRule.add(rule);
            for (var tr : rule.getAsJsonObject("translations").entrySet()) {
                String loc = tr.getKey();
                assertFalse(tr.getValue().getAsJsonObject().has("find"), rule.get("id").getAsString());
                List<Component> parts = legacyParts(locales.get(loc).get(key).getAsString());
                var warnings = new ArrayList<String>();
                List<Component> amended = BookTextAmendments.apply(parts, singleRule, key, loc, BookComponents::decode,
                        (id, why) -> warnings.add(id + ":" + why));
                assertTrue(warnings.isEmpty(), warnings.toString());
                assertNotEquals(parts, amended, rule.get("id").getAsString() + " " + loc);
                List<Component> hidden = BookTextAmendments.apply(parts, singleRule, key, loc, BookComponents::decode,
                        (id, why) -> warnings.add(id + ":" + why), me.zer0m1nd.thaumacont.base.config.TCConfig.LegacyTextMode.HIDDEN);
                assertTrue(warnings.isEmpty(), warnings.toString());
                assertNotEquals(parts.stream().map(Component::getString).toList(),
                        hidden.stream().map(Component::getString).toList(), rule.get("id").getAsString() + " " + loc);
            }
        }
    }

    private static List<Component> legacyParts(String source) {
        var result = new ArrayList<Component>();
        var text = new StringBuilder();
        Style style = Style.EMPTY;
        boolean after = false;
        boolean any = false;
        for (var part : ResearchText.parseForDisplay(source)) {
            if (part instanceof ResearchText.Text prose) { text.append(prose.value()); after = false; }
            else if (part instanceof ResearchText.Break) { if (after) after = false; else text.append('\n'); }
            else {
                if (!text.isEmpty() && text.charAt(text.length() - 1) == '\n') text.setLength(text.length() - 1);
                if (!text.isEmpty()) {
                    result.add(plainComponent(text.toString(), style));
                    Style[] end = {style};
                    StringDecomposer.iterateFormatted(text + "\0", style, (i, s, c) -> { end[0] = s; return true; });
                    style = end[0];
                    text.setLength(0);
                }
                any = true;
                after = true;
            }
        }
        if (!text.isEmpty() || !any) result.add(plainComponent(text.toString(), style));
        return result;
    }

    private static Component plainComponent(String text, Style style) {
        var out = Component.empty();
        var run = new StringBuilder();
        Style[] current = {style};
        StringDecomposer.iterateFormatted(text, style, (index, s, code) -> {
            if (!s.equals(current[0])) {
                if (!run.isEmpty()) { out.append(Component.literal(run.toString()).withStyle(current[0])); run.setLength(0); }
                current[0] = s;
            }
            run.appendCodePoint(code);
            return true;
        });
        if (!run.isEmpty()) out.append(Component.literal(run.toString()).withStyle(current[0]));
        return out;
    }
}

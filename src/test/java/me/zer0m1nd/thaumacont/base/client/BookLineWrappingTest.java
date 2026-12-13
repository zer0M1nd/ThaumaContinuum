package me.zer0m1nd.thaumacont.base.client;

import java.util.*;
import net.minecraft.client.StringSplitter;
import net.minecraft.network.chat.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BookLineWrappingTest {
    private final StringSplitter splitter = new StringSplitter((code, style) -> code == 0x200b ? 0 : 6);

    @Test void automaticPunctuationOnlyLineKeepsTheLastChineseGlyphAndItsLink() {
        var click = new ClickEvent(ClickEvent.Action.CHANGE_PAGE, BookComponents.LINK + "research/INFUSION#");
        var style = Style.EMPTY.withUnderlined(true).withClickEvent(click);
        var text = Component.literal("需要").append(Component.literal("注魔").withStyle(style))
                .append(BookFlow.marker("end")).append("。");
        var lines = BookLineWrapping.split(splitter, text, 24);
        assertEquals(List.of("需要注", "魔\u200b。"), lines.stream().map(FormattedText::getString).toList());
        lines.get(1).visit((s, part) -> { if (part.equals("魔")) assertEquals(style, s); return Optional.empty(); }, Style.EMPTY);
        assertTrue(lines.stream().allMatch(line -> splitter.stringWidth(line) <= 24));
    }

    @Test void explicitNewlineAndEnglishWordAreNotRewritten() {
        var explicit = BookLineWrapping.split(splitter, Component.literal("注魔\n。"), 24);
        assertEquals(List.of("注魔", "。"), explicit.stream().map(FormattedText::getString).toList());
        var english = Component.literal("word。");
        assertEquals(splitter.splitLines(english, 24, Style.EMPTY).stream().map(FormattedText::getString).toList(),
                BookLineWrapping.split(splitter, english, 24).stream().map(FormattedText::getString).toList());
    }

    @Test void ordinaryLongChineseLinesRetainNativeWrapping() {
        var text = Component.literal("药水可以延长时效并提高等级");
        assertEquals(splitter.splitLines(text, 30, Style.EMPTY).stream().map(FormattedText::getString).toList(),
                BookLineWrapping.split(splitter, text, 30).stream().map(FormattedText::getString).toList());
    }

    @Test void chineseWithSpaceBeforeNumberOrLatinDoesNotBreakEarly() {
        // Exact real-world pattern from REVIVAL_LISTENING_GUIDANCE (image.png):
        // Vanilla StringSplitter rewinds all the way back to the space before '2' (only 9 chars), leaving half the line empty.
        var text = Component.literal("：直接前置的前置为 2 阶，依此类推。");
        var lines = BookLineWrapping.split(splitter, text, 96).stream().map(FormattedText::getString).toList();
        assertEquals(2, lines.size(), lines.toString());
        assertTrue(lines.get(0).contains("为 2 阶，"), "Must keep CJK+number together on line 0 instead of rewinding: " + lines);
        assertTrue(lines.stream().allMatch(l -> splitter.stringWidth(l) <= 96));
    }

    @Test void longConfigPathInsideChineseWrapsWithoutCorruptingDots() {
        var text = Component.literal("配置项 revival_features.world_generation.additional_dimensions 控制维度。");
        var lines = BookLineWrapping.split(splitter, text, 138).stream().map(FormattedText::getString).toList();
        String joined = String.join("", lines);
        assertTrue(joined.contains("revival_features.world_generation.additional_dimensions"), joined);
        assertTrue(lines.stream().allMatch(l -> splitter.stringWidth(l) <= 138));
    }

    @Test void longParagraphNeverStartsWrappedLineWithClosingPunctuation() {
        var text = Component.literal("初次体验神秘时代 4 系列的玩家，建议保留并完整阅读教程；游玩过旧版神秘时代 4 但初次接触承续版的玩家，也建议选择性阅读。");
        // Exact width matching the 16 chars "初次体验神秘时代 4 系列的玩家" (16 * 6 = 96) so '，' would otherwise start line 2.
        var lines = BookLineWrapping.split(splitter, text, 96).stream().map(FormattedText::getString).toList();
        assertTrue(lines.size() >= 3, lines.toString());
        for (int i = 1; i < lines.size(); i++) {
            String line = lines.get(i);
            assertFalse(line.startsWith("，") || line.startsWith("；") || line.startsWith("。"),
                    "Line " + i + " started with closing punctuation: " + lines);
        }
        assertTrue(lines.stream().allMatch(l -> splitter.stringWidth(l) <= 96));
    }

    @Test void closingPunctuationAfterLatinWordPullsWordToNextLine() {
        var text = Component.literal("移植到了 Minecraft 1.20.1 / Forge。");
        // Width fits up through "Forge" exactly; "。" must pull "Forge" down to avoid an orphaned "。".
        var lines = BookLineWrapping.split(splitter, text, 150).stream().map(FormattedText::getString).toList();
        assertTrue(lines.stream().noneMatch(l -> l.startsWith("。")), lines.toString());
        assertTrue(lines.get(lines.size() - 1).contains("Forge。"), lines.toString());
        assertTrue(lines.stream().allMatch(l -> splitter.stringWidth(l) <= 150));
    }

    @Test void closingPeriodAfterClosingBracketPullsPrecedingGlyphAndBracket() {
        var text = Component.literal("墙上开一个洞穿过去（需要注魔）。");
        // 15 chars * 6 = 90 fits up through "）"; "。" must pull "魔）" down together.
        var lines = BookLineWrapping.split(splitter, text, 90).stream().map(FormattedText::getString).toList();
        assertTrue(lines.stream().noneMatch(l -> l.startsWith("。") || l.startsWith("）")), lines.toString());
        assertTrue(lines.get(lines.size() - 1).contains("魔）。"), lines.toString());
        assertTrue(lines.stream().allMatch(l -> splitter.stringWidth(l) <= 90));
    }
}

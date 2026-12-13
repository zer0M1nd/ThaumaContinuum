package me.zer0m1nd.thaumacont.base.client;

import java.util.*;
import net.minecraft.client.StringSplitter;
import net.minecraft.network.chat.*;
import net.minecraft.util.StringDecomposer;
import me.zer0m1nd.thaumacont.base.research.ChineseBookTypography;

/**
 * CJK-aware line wrapper for the Thaumonomicon.
 *
 * Vanilla's StringSplitter treats any run without ASCII spaces as an unbreakable word,
 * so when a Chinese line contains a space next to an English word or number ("为 2 阶，依此类推。")
 * and overflows further down the line, vanilla rewinds all the way back to that space and leaves
 * a half-empty line. Here, CJK characters break individually while Latin words, numbers, and
 * inline aspect icon+name runs stay intact unless wider than the line itself.
 */
public final class BookLineWrapping {
    private record Glyph(int code, Style style) {}
    private static final String CLOSING = "，。！？；：、）】”’》〉」』…—.,!?;:)]";
    private static final String OPENING = "（【“‘《〈「『([";
    private BookLineWrapping() {}

    public static List<FormattedText> split(StringSplitter splitter, FormattedText text, int width) {
        var all = glyphs(text);
        if (all.isEmpty()) return List.of(Component.empty());
        // Keep exact vanilla wrapping for purely non-CJK text.
        boolean hasCjk = false;
        for (var g : all) if (isCjk(g.code())) { hasCjk = true; break; }
        if (!hasCjk) {
            var plain = new ArrayList<FormattedText>();
            splitter.splitLines(text, width, Style.EMPTY, (line, continuation) -> plain.add(line));
            return plain;
        }
        var lines = new ArrayList<List<Glyph>>();
        int start = 0;
        for (int i = 0; i <= all.size(); i++) {
            if (i == all.size() || all.get(i).code() == '\n') {
                wrapParagraph(splitter, all.subList(start, i), Math.max(1, width), lines);
                start = i + 1;
            }
        }
        var result = new ArrayList<FormattedText>(lines.size());
        for (var line : lines) result.add(component(line));
        return result;
    }

    private static void wrapParagraph(StringSplitter splitter, List<Glyph> paragraph, int width, List<List<Glyph>> out) {
        if (paragraph.isEmpty()) {
            out.add(List.of());
            return;
        }
        var atoms = tokenize(paragraph);
        int paraStart = out.size();
        var current = new ArrayList<Glyph>();
        float currentWidth = 0f;
        for (var atom : atoms) {
            boolean isSpace = isBreakSpaceAtom(atom);
            if (isSpace && current.isEmpty()) {
                // Keep leading indentation on the first line of an explicit paragraph; drop break spaces on wrapped lines.
                if (out.size() > paraStart) continue;
            }
            float atomWidth = measure(splitter, atom);
            if (currentWidth + atomWidth <= width + 1e-4f || isZeroWidth(atom)) {
                current.addAll(atom);
                currentWidth += atomWidth;
                continue;
            }
            if (isSpace) {
                // Space at wrap boundary triggers a clean line break and is consumed.
                out.add(trimTrailingBreakSpaces(current));
                current = new ArrayList<>();
                currentWidth = 0f;
                continue;
            }
            if (!current.isEmpty()) {
                // Inline kinsoku: never leave closing punctuation orphaned at line start,
                // and never leave opening punctuation orphaned at line end.
                int atomFirst = firstVisibleIndex(atom);
                int prevLast = lastVisibleIndex(current);
                int pullStart = -1;
                if (atomFirst >= 0 && isClosing(atom.get(atomFirst).code()) && prevLast > 0) {
                    // Walk back past any trailing closing punctuation (e.g. "魔）" before "。") so we pull the whole cluster.
                    int anchorIdx = prevLast;
                    while (anchorIdx > 0 && isClosing(current.get(anchorIdx).code())) {
                        int earlier = lastVisibleIndex(current.subList(0, anchorIdx));
                        if (earlier < 0) break;
                        anchorIdx = earlier;
                    }
                    int prevCode = current.get(anchorIdx).code();
                    if (anchorIdx > 0 && ChineseBookTypography.han(prevCode) && !isOpening(prevCode)) {
                        pullStart = anchorIdx;
                    } else if (anchorIdx > 0 && !isCjk(prevCode) && !isBreakSpace(prevCode) && !isOpening(prevCode)) {
                        // Also pull a short preceding Latin/digit word (e.g. "... / Forge" + "。") if it isn't the entire line.
                        int wordStart = anchorIdx;
                        while (wordStart > 0 && !isBreakSpace(current.get(wordStart - 1).code())
                                && !isCjk(current.get(wordStart - 1).code()) && !isAspectIcon(current.get(wordStart - 1))) {
                            wordStart--;
                        }
                        if (wordStart > 0) pullStart = wordStart;
                    }
                } else if (prevLast > 0 && isOpening(current.get(prevLast).code())) {
                    pullStart = prevLast;
                }
                if (pullStart > 0) {
                    var carry = new ArrayList<>(current.subList(pullStart, current.size()));
                    float carryWidth = measure(splitter, carry);
                    if (carryWidth + atomWidth <= width + 1e-4f) {
                        out.add(trimTrailingBreakSpaces(new ArrayList<>(current.subList(0, pullStart))));
                        carry.addAll(atom);
                        current = carry;
                        currentWidth = carryWidth + atomWidth;
                        continue;
                    }
                }
                out.add(trimTrailingBreakSpaces(current));
                current = new ArrayList<>();
                currentWidth = 0f;
            }
            if (atomWidth <= width + 1e-4f) {
                current.addAll(atom);
                currentWidth = atomWidth;
            } else {
                // Single token (e.g. long URL or config key) exceeds line width: break by glyph.
                for (var glyph : atom) {
                    float gw = glyphWidth(splitter, glyph);
                    if (!current.isEmpty() && currentWidth + gw > width + 1e-4f && !isAnchor(glyph)) {
                        out.add(current);
                        current = new ArrayList<>();
                        currentWidth = 0f;
                    }
                    current.add(glyph);
                    currentWidth += gw;
                }
            }
        }
        if (!current.isEmpty() || out.size() == paraStart) out.add(current);
        fixPunctuationBoundaries(splitter, out, paraStart, width);
    }

    /** Avoid orphaned closing punctuation at line starts and orphaned opening punctuation at line ends. */
    private static void fixPunctuationBoundaries(StringSplitter splitter, List<List<Glyph>> lines, int paraStart, int width) {
        for (int i = paraStart + 1; i < lines.size(); i++) {
            var prev = lines.get(i - 1);
            var curr = lines.get(i);
            int firstVisible = firstVisibleIndex(curr);
            if (firstVisible >= 0 && isClosing(curr.get(firstVisible).code())) {
                int lastVisible = lastVisibleIndex(prev);
                if (lastVisible > 0 && ChineseBookTypography.han(prev.get(lastVisible).code())
                        && !isOpening(prev.get(lastVisible).code())) {
                    // Move last Chinese glyph (and any trailing anchors attached to it) to the start of the next line.
                    var moved = new ArrayList<>(prev.subList(lastVisible, prev.size()));
                    moved.addAll(curr);
                    if (measure(splitter, moved) <= width + 1e-4f) {
                        lines.set(i - 1, new ArrayList<>(prev.subList(0, lastVisible)));
                        lines.set(i, moved);
                        continue;
                    }
                }
            }
            // Avoid orphaned opening punctuation at the end of the previous line.
            int prevLast = lastVisibleIndex(prev);
            if (prevLast > 0 && isOpening(prev.get(prevLast).code())) {
                var moved = new ArrayList<>(prev.subList(prevLast, prev.size()));
                moved.addAll(curr);
                if (measure(splitter, moved) <= width + 1e-4f) {
                    lines.set(i - 1, new ArrayList<>(prev.subList(0, prevLast)));
                    lines.set(i, moved);
                }
            }
        }
    }

    private static List<List<Glyph>> tokenize(List<Glyph> paragraph) {
        var atoms = new ArrayList<List<Glyph>>();
        int i = 0;
        while (i < paragraph.size()) {
            var g = paragraph.get(i);
            if (isAnchor(g)) {
                var atom = new ArrayList<Glyph>();
                while (i < paragraph.size() && isAnchor(paragraph.get(i))) atom.add(paragraph.get(i++));
                atoms.add(atom);
                continue;
            }
            if (isAspectIcon(g)) {
                // Keep inline aspect icon and its immediately following aspect name together.
                var atom = new ArrayList<Glyph>();
                var click = g.style().getClickEvent();
                atom.add(paragraph.get(i++));
                while (i < paragraph.size()) {
                    var next = paragraph.get(i);
                    if (isAnchor(next)) { atom.add(paragraph.get(i++)); continue; }
                    if (!isBreakSpace(next.code()) && !isCjk(next.code()) && Objects.equals(click, next.style().getClickEvent())) {
                        atom.add(paragraph.get(i++));
                    } else break;
                }
                atoms.add(atom);
                continue;
            }
            if (isBreakSpace(g.code())) {
                var atom = new ArrayList<Glyph>();
                atom.add(paragraph.get(i++));
                atoms.add(atom);
                continue;
            }
            if (isCjk(g.code())) {
                var atom = new ArrayList<Glyph>();
                atom.add(paragraph.get(i++));
                // Glue non-breaking space (\u00a0) following list markers (e.g. "·\u00a0字").
                if (i < paragraph.size() && paragraph.get(i).code() == '\u00a0') {
                    atom.add(paragraph.get(i++));
                    if (i < paragraph.size() && !isBreakSpace(paragraph.get(i).code())) atom.add(paragraph.get(i++));
                }
                atoms.add(atom);
                continue;
            }
            // Contiguous non-CJK, non-space run (Latin word, number, keybind, config path, URL, etc.).
            var atom = new ArrayList<Glyph>();
            while (i < paragraph.size()) {
                var next = paragraph.get(i);
                if (isAnchor(next)) { atom.add(paragraph.get(i++)); continue; }
                if (isBreakSpace(next.code()) || isCjk(next.code()) || isAspectIcon(next)) break;
                atom.add(paragraph.get(i++));
                if (next.code() == '\u00a0' && i < paragraph.size() && isCjk(paragraph.get(i).code())) {
                    atom.add(paragraph.get(i++));
                    break;
                }
            }
            atoms.add(atom);
        }
        return atoms;
    }

    private static List<Glyph> trimTrailingBreakSpaces(List<Glyph> line) {
        int end = line.size();
        while (end > 0 && isBreakSpace(line.get(end - 1).code())) end--;
        return end == line.size() ? line : new ArrayList<>(line.subList(0, end));
    }

    private static boolean isBreakSpace(int code) { return code == ' ' || code == '\t'; }
    private static boolean isBreakSpaceAtom(List<Glyph> atom) { return atom.size() == 1 && isBreakSpace(atom.get(0).code()); }
    private static boolean isAnchor(Glyph g) {
        String ins = BookComponents.currentAction(g.style().getInsertion());
        return g.code() == '\u200b' || (ins != null && ins.startsWith(BookFlow.ANCHOR));
    }
    private static boolean isAspectIcon(Glyph g) {
        String ins = BookComponents.currentAction(g.style().getInsertion());
        return ins != null && ins.startsWith(BookComponents.ICON);
    }
    private static boolean isZeroWidth(List<Glyph> atom) {
        for (var g : atom) if (!isAnchor(g)) return false;
        return true;
    }
    private static boolean isClosing(int code) { return CLOSING.indexOf(code) >= 0; }
    private static boolean isOpening(int code) { return OPENING.indexOf(code) >= 0; }

    private static boolean isCjk(int code) {
        if (ChineseBookTypography.han(code)) return true;
        var block = Character.UnicodeBlock.of(code);
        return block == Character.UnicodeBlock.CJK_SYMBOLS_AND_PUNCTUATION
                || block == Character.UnicodeBlock.HALFWIDTH_AND_FULLWIDTH_FORMS
                || block == Character.UnicodeBlock.HIRAGANA
                || block == Character.UnicodeBlock.KATAKANA
                || block == Character.UnicodeBlock.GENERAL_PUNCTUATION && (code == '…' || code == '—' || code == '“' || code == '”' || code == '‘' || code == '’' || code == '·' || code == '•');
    }

    private static int firstVisibleIndex(List<Glyph> line) {
        for (int i = 0; i < line.size(); i++) if (!isAnchor(line.get(i)) && !Character.isWhitespace(line.get(i).code())) return i;
        return -1;
    }

    private static int lastVisibleIndex(List<Glyph> line) {
        for (int i = line.size() - 1; i >= 0; i--) if (!isAnchor(line.get(i)) && !Character.isWhitespace(line.get(i).code())) return i;
        return -1;
    }

    private static float glyphWidth(StringSplitter splitter, Glyph glyph) {
        if (isAnchor(glyph)) return 0f;
        return splitter.stringWidth(FormattedText.of(new String(Character.toChars(glyph.code())), glyph.style()));
    }

    private static float measure(StringSplitter splitter, List<Glyph> glyphs) {
        float w = 0f;
        for (var g : glyphs) w += glyphWidth(splitter, g);
        return w;
    }

    private static List<Glyph> glyphs(FormattedText text) {
        var glyphs = new ArrayList<Glyph>();
        text.visit((style, part) -> {
            StringDecomposer.iterateFormatted(part, style, (offset, s, code) -> {
                glyphs.add(new Glyph(code, s));
                return true;
            });
            return Optional.empty();
        }, Style.EMPTY);
        return glyphs;
    }

    private static MutableComponent component(List<Glyph> glyphs) {
        var result = Component.empty();
        var run = new StringBuilder();
        Style current = null;
        for (var glyph : glyphs) {
            if (current != null && !current.equals(glyph.style())) {
                result.append(Component.literal(run.toString()).withStyle(current));
                run.setLength(0);
            }
            current = glyph.style();
            run.appendCodePoint(glyph.code());
        }
        if (!run.isEmpty() && current != null) result.append(Component.literal(run.toString()).withStyle(current));
        return result;
    }
}

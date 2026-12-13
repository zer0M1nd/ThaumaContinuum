package me.zer0m1nd.thaumacont.base.client;

import com.google.gson.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.*;
import net.minecraft.network.chat.*;
import net.minecraft.util.StringDecomposer;
import me.zer0m1nd.thaumacont.base.research.ResearchAmendments;
import me.zer0m1nd.thaumacont.base.resources.OriginalResources;
import me.zer0m1nd.thaumacont.base.config.TCConfig.LegacyTextMode;

/** Exact, counted or hash-verified span amendments to visible text; never searches tooltip or click payloads. */
public final class BookTextAmendments {
    public static final String CORRECTION = "thaumacontinuum:book_correction";
    private record Run(String text, Style style) {}
    private record Edit(int start, int end, Component replacement) {}
    private record SpanMatch(int part, int start, int end, String originalSlice) {}
    private record DeclaredSpan(int part, int start, int end, String sha256) {}
    private BookTextAmendments() {}

    public static List<Component> apply(List<Component> input, JsonArray rules, String key, String locale,
            Function<JsonElement, Component> decode, BiConsumer<String, String> warning) {
        return apply(input, rules, key, locale, decode, warning, LegacyTextMode.ALL);
    }

    public static List<Component> apply(List<Component> input, JsonArray rules, String key, String locale,
            Function<JsonElement, Component> decode, BiConsumer<String, String> warning, LegacyTextMode mode) {
        // Every rule is planned against the same original text. Inserted corrections
        // must never become another rule's input (or shift its original coordinates).
        var flattened = input.stream().map(BookTextAmendments::runs).toList();
        var edits = new ArrayList<List<Edit>>();
        for (int i = 0; i < input.size(); i++) edits.add(new ArrayList<>());
        for (var element : rules) {
            var rule = element.getAsJsonObject();
            if (!rule.getAsJsonArray("keys").contains(new JsonPrimitive(key))) continue;
            var translations = rule.getAsJsonObject("translations");
            if (!translations.has(locale)) continue; // A resource-pack translation is never corrected in another language.
            var translation = translations.getAsJsonObject(locale);
            String id = rule.get("id").getAsString();
            var matched = new ArrayList<SpanMatch>();
            if (translation.has("spans")) {
                if (translation.has("find")) throw new IllegalArgumentException("Invalid replacement: " + id);
                var spans = translation.getAsJsonArray("spans");
                if (spans.isEmpty()) throw new IllegalArgumentException("Invalid replacement: " + id);
                var declared = new ArrayList<DeclaredSpan>();
                for (var spanEl : spans) {
                    var s = spanEl.getAsJsonObject();
                    int part = s.has("part") ? s.get("part").getAsInt() : 0;
                    int start = s.get("start").getAsInt(), end = s.get("end").getAsInt();
                    String sha256 = s.get("sha256").getAsString().toLowerCase(Locale.ROOT);
                    if (part < 0 || start < 0 || end <= start || !sha256.matches("[0-9a-f]{64}"))
                        throw new IllegalArgumentException("Invalid replacement span: " + id);
                    for (var prev : declared)
                        if (prev.part == part && start < prev.end && end > prev.start)
                            throw new IllegalArgumentException("Overlapping spans in replacement: " + id);
                    declared.add(new DeclaredSpan(part, start, end, sha256));
                }
                if (flattened.isEmpty() || (flattened.size() == 1 && text(flattened.get(0)).equals(key))) continue;
                boolean alreadyAmended = flattened.stream().anyMatch(BookTextAmendments::hasCorrection);
                boolean mismatch = false;
                for (var d : declared) {
                    if (d.part >= flattened.size()) { mismatch = true; break; }
                    var runs = flattened.get(d.part);
                    String original = text(runs);
                    if (d.end > original.length() || amended(runs, d.start, d.end)) { mismatch = true; break; }
                    String slice = original.substring(d.start, d.end);
                    if (!d.sha256.equals(OriginalResources.sha256(slice.getBytes(StandardCharsets.UTF_8)))) {
                        mismatch = true;
                        break;
                    }
                    matched.add(new SpanMatch(d.part, d.start, d.end, slice));
                }
                if (mismatch) {
                    if (!alreadyAmended) warning.accept(id, "Span or SHA-256 mismatch in " + key);
                    continue;
                }
            } else {
                String find = translation.get("find").getAsString();
                int expected = translation.has("count") ? translation.get("count").getAsInt() : 1;
                if (find.isEmpty() || expected < 1) throw new IllegalArgumentException("Invalid replacement: " + id);
                for (int i = 0; i < flattened.size(); i++) {
                    var runs = flattened.get(i);
                    String original = text(runs);
                    for (int at = 0; (at = original.indexOf(find, at)) >= 0; at += find.length())
                        if (!amended(runs, at, at + find.length()))
                            matched.add(new SpanMatch(i, at, at + find.length(), find));
                }
                if (matched.isEmpty()) continue;
                if (matched.size() != expected) {
                    warning.accept(id, "Expected " + expected + " matches in " + key + ", found " + matched.size());
                    continue;
                }
            }
            boolean overlap = false;
            for (var m : matched)
                for (var edit : edits.get(m.part()))
                    if (m.start() < edit.end() && m.end() > edit.start()) overlap = true;
            if (overlap) {
                warning.accept(id, "Overlapping replacement in " + key);
                continue;
            }
            var replacement = translation.get("replace");
            for (var m : matched)
                edits.get(m.part()).add(new Edit(m.start(), m.end(), decorate(rule, replacement, m.originalSlice(), decode, mode)));
        }
        var result = new ArrayList<Component>();
        for (int i = 0; i < input.size(); i++) result.add(edits.get(i).isEmpty() ? input.get(i) : replace(flattened.get(i), edits.get(i), mode));
        return List.copyOf(result);
    }

    private static Component decorate(JsonObject rule, JsonElement replacement, String oldSlice,
            Function<JsonElement, Component> decode, LegacyTextMode mode) {
        if (mode == LegacyTextMode.HIDDEN) return markCorrection(decode.apply(replacement));
        var styled = decode.apply(ResearchAmendments.styled(rule, replacement));
        var style = styled.getStyle();
        if (mode == LegacyTextMode.HIGHLIGHT) {
            var details = style.getHoverEvent().getValue(HoverEvent.Action.SHOW_TEXT).copy();
            details.append("\n").append(Component.translatable("thaumacontinuum.book.old_text", oldSlice));
            style = style.withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, details));
        }
        return forceStyle(styled, style);
    }

    private static boolean hasCorrection(List<Run> runs) {
        for (var run : runs) if (CORRECTION.equals(run.style().getInsertion())) return true;
        return false;
    }
    private static boolean amended(List<Run> runs, int start, int end) {
        int at = 0;
        for (var run : runs) {
            int next = at + run.text().length();
            if (at < end && next > start && (run.style().isStrikethrough() || CORRECTION.equals(run.style().getInsertion()))) return true;
            at = next;
        }
        return false;
    }
    private static List<Run> runs(Component source) {
        var result = new ArrayList<Run>();
        source.visit((style, text) -> {
            var buffer = new StringBuilder(); Style[] current = {style};
            StringDecomposer.iterateFormatted(text, style, (offset, s, code) -> {
                if (!s.equals(current[0])) {
                    if (!buffer.isEmpty()) result.add(new Run(buffer.toString(), current[0]));
                    buffer.setLength(0); current[0] = s;
                }
                buffer.appendCodePoint(code); return true;
            });
            if (!buffer.isEmpty()) result.add(new Run(buffer.toString(), current[0]));
            return Optional.empty();
        }, Style.EMPTY);
        return result;
    }
    private static String text(List<Run> runs) {
        var out = new StringBuilder(); for (var run : runs) out.append(run.text()); return out.toString();
    }
    private static Component forceStyle(Component source, Style provenance) {
        var out = Component.empty();
        for (var run : runs(source)) out.append(Component.literal(run.text()).withStyle(run.style()
                .withColor(provenance.getColor()).withHoverEvent(provenance.getHoverEvent())
                .withStrikethrough(false).withInsertion(CORRECTION)));
        return out;
    }
    private static Component markCorrection(Component source) {
        var out = Component.empty();
        for (var run : runs(source)) {
            var style = run.style();
            if (style.getInsertion() == null) style = style.withInsertion(CORRECTION);
            out.append(Component.literal(run.text()).withStyle(style));
        }
        return out;
    }
    private static Component replace(List<Run> runs, List<Edit> edits, LegacyTextMode mode) {
        String text = text(runs); var out = Component.empty(); int cursor = 0;
        edits.sort(Comparator.comparingInt(Edit::start));
        for (var edit : edits) {
            slice(out, runs, cursor, edit.start(), false);
            if (mode == LegacyTextMode.ALL) slice(out, runs, edit.start(), edit.end(), true);
            var replacement = edit.replacement().copy();
            if (mode != LegacyTextMode.ALL) {
                // A replacement inside a styled link keeps that link. A match that
                // crosses unrelated links cannot safely inherit either target.
                Style common = null;
                int offset = 0;
                for (var run : runs) {
                    int end = offset + run.text().length();
                    if (end > edit.start() && offset < edit.end()) {
                        if (common == null) common = run.style();
                        else if (!common.equals(run.style())) { common = null; break; }
                    }
                    if (end >= edit.end()) break;
                    offset = end;
                }
                if (common != null) replacement.withStyle(common);
            }
            out.append(replacement); cursor = edit.end();
        }
        slice(out, runs, cursor, text.length(), false); return out;
    }
    private static void slice(MutableComponent out, List<Run> runs, int from, int to, boolean strike) {
        int offset = 0;
        for (var run : runs) {
            int start = Math.max(0, from - offset), end = Math.min(run.text().length(), to - offset);
            if (end > start) out.append(Component.literal(run.text().substring(start, end))
                    .withStyle(strike ? run.style().withStrikethrough(true) : run.style()));
            offset += run.text().length(); if (offset >= to) break;
        }
    }
}

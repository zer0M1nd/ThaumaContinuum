package me.zer0m1nd.thaumacont.base.migration;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import java.util.Set;

/** The owner in a paid research clue is length-prefixed in Java UTF-16 code units. */
public final class SavedGuidance {
    private static final Set<String> KINDS = Set.of("RESEARCH", "ITEM", "ENTITY", "ASPECT", "WARP", "SPECIAL");
    private SavedGuidance() {}

    private static boolean requirement(String text) {
        int colon = text.indexOf(':');
        return colon > 0 && KINDS.contains(text.substring(0, colon));
    }

    private static String requirementKey(String text) {
        // The bracketed part is the research definition's literal metadata, ore name and original SNBT.
        int end = text.startsWith("ITEM:") ? text.indexOf('[') : -1;
        return end < 0 ? SeriesNamespaces.reference(text)
                : SeriesNamespaces.reference(text.substring(0, end)) + text.substring(end);
    }

    public static String condition(String text) {
        if (!text.startsWith("v2:")) return requirement(text) ? requirementKey(text) : text;
        int sep = text.indexOf(':', 3);
        if (sep <= 3) return text;
        for (int i=3; i<sep; i++) if (text.charAt(i)<'0' || text.charAt(i)>'9') return text;
        int n;
        try { n = Integer.parseInt(text, 3, sep, 10); }
        catch (NumberFormatException invalid) { return text; }
        String body = text.substring(sep + 1);
        if (n > body.length() || !requirement(body.substring(n))) {
            // A pre-release build translated some owners without updating the stored length.
            int colon = body.indexOf(':');
            String previous = colon > 0 ? SeriesNamespaces.former(body.substring(0, colon)) : null;
            long corrected = previous == null ? -1L : (long)n + colon - previous.length();
            if (corrected < 0 || corrected > body.length() || !requirement(body.substring((int)corrected))) return text;
            n = (int)corrected;
        }
        String owner = SeriesNamespaces.reference(body.substring(0, n));
        return "v2:" + owner.length() + ":" + owner + requirementKey(body.substring(n));
    }

    static Tag knowledge(CompoundTag original) {
        CompoundTag converted = (CompoundTag)SavedIdentifiers.nbt(original, "");
        CompoundTag edited = null;
        ListTag players = players(original);
        for (int i=0; i<players.size(); i++) {
            ListTag old = clues(players.getCompound(i)), current = clues(players(converted).getCompound(i));
            for (int j=0; j<old.size(); j++) {
                CompoundTag row = old.getCompound(j);
                if (!row.contains("condition", Tag.TAG_STRING)) continue;
                String expected = condition(row.getString("condition"));
                if (expected.equals(current.getCompound(j).getString("condition"))) continue;
                if (edited == null) edited = converted.copy();
                clues(players(edited).getCompound(i)).getCompound(j).putString("condition", expected);
            }
        }
        return edited == null ? converted : edited;
    }

    private static ListTag players(CompoundTag root) {
        return root.getCompound("data").getList("players", Tag.TAG_COMPOUND);
    }
    private static ListTag clues(CompoundTag player) {
        return player.getCompound("knowledge").getList("guidance", Tag.TAG_COMPOUND);
    }
}

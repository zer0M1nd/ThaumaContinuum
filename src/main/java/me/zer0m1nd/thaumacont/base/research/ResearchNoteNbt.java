package me.zer0m1nd.thaumacont.base.research;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import me.zer0m1nd.thaumacont.base.aspect.AspectCatalog;
import me.zer0m1nd.thaumacont.base.migration.SeriesNamespaces;

/** Old field names; reject a damaged board as a whole so missing anchors cannot become free success. */
public  class ResearchNoteNbt {
    public record ReadResult(Optional<ResearchNote> note, List<String> problems) {
        public ReadResult { problems = List.copyOf(problems); }
    }
    private ResearchNoteNbt() {}
    public static void write(CompoundTag target, ResearchNote note) {
        target.putString("key", note.key());
        target.putInt("color", note.color());
        target.putBoolean("complete", note.complete());
        target.putInt("copies", note.copies());
        if (note.layoutSize() > 0) target.putInt("layoutSize", note.layoutSize());
        else target.remove("layoutSize");
        var grid = new ListTag();
        boolean large=note.layoutSize()>5;
        if(large)target.putBoolean("largeLayout",true);else target.remove("largeLayout");
        if(note.grid() instanceof AuthoredNoteGrid sparse) {
            target.putBoolean("implicitBlanks",true);
            for(var hex:sparse.blocked()) {
                var row=new CompoundTag();
                row.putInt("hexq",hex.q()); row.putInt("hexr",hex.r()); row.putByte("type",(byte)-1);
                grid.add(row);
            }
        } else target.remove("implicitBlanks");
        note.explicitCells().forEach((hex, cell) -> {
            var row = new CompoundTag();
            if(large){ row.putInt("hexq",hex.q());row.putInt("hexr",hex.r()); }
            else { row.putByte("hexq",(byte)hex.q());row.putByte("hexr",(byte)hex.r()); }
            row.putByte("type", (byte) cell.type());
            if (cell.aspect() != null) row.putString("aspect", cell.aspect());
            grid.add(row);
        });
        target.put("hexgrid", grid);
    }
    public static ReadResult read(CompoundTag source, AspectCatalog aspects) {
        if (source == null) return new ReadResult(Optional.empty(), List.of());
        int layoutSize = source.getInt("layoutSize");
        if (source.contains("layoutSize") && (!source.contains("layoutSize", Tag.TAG_INT)
                || layoutSize < 1)) return invalid("Invalid authored layout size");
        boolean large=layoutSize>5;
        if(large!=source.getBoolean("largeLayout"))return invalid("Inconsistent authored layout encoding");
        boolean implicit=source.getBoolean("implicitBlanks");
        if(implicit && (!large || source.getBoolean("complete")))return invalid("Invalid blank-cell encoding");
        var blocked=new java.util.HashSet<ResearchHex>();
        if (source.contains("hexgrid") && (!(source.get("hexgrid") instanceof ListTag list)
                || (!list.isEmpty() && list.getElementType() != Tag.TAG_COMPOUND))) return invalid("Invalid hexgrid list");
        var rows = source.getList("hexgrid", Tag.TAG_COMPOUND);
        if (!large && rows.size() > 61) return invalid("Oversized research grid");
        var positions = new HashMap<String, ResearchHex>();
        var cells = new HashMap<ResearchHex, ResearchNote.Cell>();
        for (int index = 0; index < rows.size(); index++) {
            var row = rows.getCompound(index);
            if (!row.contains("hexq", large ? Tag.TAG_INT : Tag.TAG_BYTE) || !row.contains("hexr", large ? Tag.TAG_INT : Tag.TAG_BYTE)
                    || !row.contains("type", Tag.TAG_BYTE)) return invalid("Invalid cell fields at " + index);
            var hex = new ResearchHex(row.getInt("hexq"), row.getInt("hexr"));
            if(implicit && row.getByte("type")==-1){if(!blocked.add(hex))return invalid("Duplicate blocked cell");continue;}
            String aspect = row.getString("aspect");
            String cellAspect = null;
            if (!aspect.isEmpty()) {
                var resolved = aspects.find(aspect);
                if (resolved.isEmpty()) return invalid("Unknown aspect at " + index);
                cellAspect = resolved.get().tag();
            }
            try {
                var cell = new ResearchNote.Cell(row.getByte("type"), cellAspect);
                positions.put(hex.legacyKey(), hex);
                cells.put(hex, cell); // Legacy duplicates use the last entry.
            } catch (IllegalArgumentException failure) { return invalid("Invalid cell at " + index); }
        }
        var grid = new LinkedHashMap<ResearchHex, ResearchNote.Cell>();
        positions.values().forEach(hex -> grid.put(hex, cells.get(hex)));
        try {
            return new ReadResult(Optional.of(new ResearchNote(SeriesNamespaces.reference(source.getString("key")), source.getInt("color"),
                    source.getBoolean("complete"), source.getInt("copies"), implicit?new AuthoredNoteGrid(layoutSize,grid,blocked):grid, layoutSize)), List.of());
        } catch (IllegalArgumentException failure) { return invalid(failure.getMessage()); }
    }
    private static ReadResult invalid(String reason) { return new ReadResult(Optional.empty(), List.of(reason)); }
}

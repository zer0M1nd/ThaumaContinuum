package me.zer0m1nd.thaumacont.base.research;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/** Immutable note state. Completed notes retain only anchors and the connected component. */
public record ResearchNote(String key, int color, boolean complete, int copies, Map<ResearchHex, Cell> grid, int layoutSize) {
    /** Zero is an automatically generated/legacy board; retain the original constructor descriptor. */
    public ResearchNote(String key, int color, boolean complete, int copies, Map<ResearchHex, Cell> grid) {
        this(key, color, complete, copies, grid, 0);
    }
    public record Cell(int type, String aspect) {
        public Cell {
            if (type < 0 || type > 3 || (type > 0 && (aspect == null || aspect.isEmpty()))) {
                throw new IllegalArgumentException("Invalid research cell");
            }
        }
        public boolean anchor() { return type == 1; }
        public boolean negative() { return type == 3; }
        public boolean fixed() { return anchor() || negative(); }
        public boolean occupied() { return type > 0; }
        public static Cell blank() { return new Cell(0, null); }
    }
    public ResearchNote {
        Objects.requireNonNull(key);
        if (copies < 0 || layoutSize < 0)
            throw new IllegalArgumentException("Invalid research note size or copy count");
        if(grid instanceof AuthoredNoteGrid large) {
            if(large.side()!=layoutSize || complete)throw new IllegalArgumentException("Invalid authored board metadata");
        } else {
            int side=layoutSize==0?5:layoutSize;
            var captured = new LinkedHashMap<ResearchHex, Cell>();
            grid.forEach((hex, cell) -> {
                if(!hex.inside(side))throw new IllegalArgumentException("Research cell outside board");
                captured.put(hex, Objects.requireNonNull(cell));
            });
            grid = Collections.unmodifiableMap(captured);
        }
    }
    public Map<ResearchHex,Cell> explicitCells() { return grid instanceof AuthoredNoteGrid g?g.occupied():grid; }
    public ResearchNote withCell(ResearchHex hex,Cell cell) {
        Map<ResearchHex,Cell> updated;
        if(grid instanceof AuthoredNoteGrid g) updated=g.withCell(hex,cell);
        else {updated=new LinkedHashMap<>(grid);updated.put(hex,cell);}
        return new ResearchNote(key,color,complete,copies,updated,layoutSize);
    }
}

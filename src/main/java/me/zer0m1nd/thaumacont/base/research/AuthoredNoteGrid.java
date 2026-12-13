package me.zer0m1nd.thaumacont.base.research;

import java.util.*;

/** Large authored hexagons have implicit blank cells. Work and save size follow the authored edits. */
public final class AuthoredNoteGrid extends AbstractMap<ResearchHex,ResearchNote.Cell> {
    private static final ResearchNote.Cell BLANK=ResearchNote.Cell.blank();
    private final int side;
    private final Map<ResearchHex,ResearchNote.Cell> occupied;
    private final Set<ResearchHex> blocked;
    public AuthoredNoteGrid(int side,Map<ResearchHex,ResearchNote.Cell> occupied,Set<ResearchHex> blocked) {
        if(side<=5)throw new IllegalArgumentException("Expected a large authored note");
        this.side=side;
        var copy=new LinkedHashMap<ResearchHex,ResearchNote.Cell>();
        occupied.forEach((h,c)->{
            if(!h.inside(side) || blocked.contains(h) || !c.occupied())throw new IllegalArgumentException("Invalid occupied cell");
            copy.put(h,c);
        });
        if(blocked.stream().anyMatch(h->!h.inside(side)))throw new IllegalArgumentException("Blocked cell outside board");
        this.occupied=Collections.unmodifiableMap(copy);
        this.blocked=Set.copyOf(blocked);
    }
    public int side(){return side;}
    public Map<ResearchHex,ResearchNote.Cell> occupied(){return occupied;}
    public Set<ResearchHex> blocked(){return blocked;}
    public AuthoredNoteGrid withCell(ResearchHex h,ResearchNote.Cell c) {
        if(!containsKey(h))throw new IllegalArgumentException("Cell is outside the writing area");
        var copy=new LinkedHashMap<>(occupied);
        if(c.occupied())copy.put(h,c);else copy.remove(h);
        return new AuthoredNoteGrid(side,copy,blocked);
    }
    @Override public ResearchNote.Cell get(Object key) {
        if(!(key instanceof ResearchHex h)||!h.inside(side)||blocked.contains(h))return null;
        return occupied.getOrDefault(h,BLANK);
    }
    @Override public boolean containsKey(Object key){return get(key)!=null;}
    @Override public int size(){
        if(side>50000)return Integer.MAX_VALUE;
        return (int)Math.min(Integer.MAX_VALUE,1L+3L*side*(side-1L)-blocked.size());
    }
    @Override public int hashCode() {
        // With blank cells the full hexagon's hash is zero: opposite axial coordinates have opposite hashes.
        int result=0;
        for(var h:blocked)result-=h.hashCode();
        for(var e:occupied.entrySet())result+=(e.getKey().hashCode()^e.getValue().hashCode())-e.getKey().hashCode();
        return result;
    }
    @Override public boolean equals(Object other){
        if(other==this)return true;
        if(other instanceof AuthoredNoteGrid g)return side==g.side && occupied.equals(g.occupied) && blocked.equals(g.blocked);
        return super.equals(other);
    }
    @Override public Set<Entry<ResearchHex,ResearchNote.Cell>> entrySet() {
        return new AbstractSet<>() {
            public int size(){return AuthoredNoteGrid.this.size();}
            public Iterator<Entry<ResearchHex,ResearchNote.Cell>> iterator(){
                long radius=side-1L;
                return java.util.stream.LongStream.rangeClosed(-radius,radius).boxed().flatMap(q->
                        java.util.stream.LongStream.rangeClosed(Math.max(-radius,-q-radius),Math.min(radius,-q+radius))
                                .mapToObj(r->new ResearchHex(q.intValue(),(int)r)))
                        .filter(h->!blocked.contains(h)).map(h->Map.entry(h,get(h))).iterator();
            }
        };
    }
}

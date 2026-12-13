package me.zer0m1nd.thaumacont.base.client;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import me.zer0m1nd.thaumacont.base.aspect.AspectCatalog;
import me.zer0m1nd.thaumacont.base.research.ResearchHex;
import me.zer0m1nd.thaumacont.base.research.ResearchNote;

/** Geometry and the original depth-first connection highlight; no client/world dependency. */
public  class ResearchTableView {
    public record Point(double x, double y) {}
    public record Edge(ResearchHex from, ResearchHex to) {}
    public record Connections(List<Edge> edges, Set<ResearchHex> lit) {}
    private ResearchTableView() {}
    /** Flat-topped outline from hex1.png, normalized from its 32px artwork to a 16px cell. */
    public static List<Point> cellOutline() {
        return List.of(new Point(.5,8),new Point(4,14.5),new Point(12,14.5),
                new Point(15.5,8),new Point(12,1.5),new Point(4,1.5));
    }
    public static Point pixel(ResearchHex hex) { return new Point(13.5 * hex.q(), 9 * Math.sqrt(3) * (hex.r() + hex.q() / 2.0)); }
    public static ResearchHex hex(double x, double y) {
        double a = x / 13.5, b = (-y / Math.sqrt(3) - x / 3) / 9, c = -a - b;
        if(!Double.isFinite(a)||!Double.isFinite(b)||!Double.isFinite(c)||Math.max(Math.abs(a),Math.max(Math.abs(b),Math.abs(c)))>Integer.MAX_VALUE+2d)
            return new ResearchHex(Integer.MIN_VALUE,Integer.MIN_VALUE);
        long ia = Math.round(a), ib = Math.round(b), ic = Math.round(c);
        double da = Math.abs(ia - a), db = Math.abs(ib - b), dc = Math.abs(ic - c);
        if (da > db && da > dc) ia = -ib - ic;
        else if (db > dc) ib = -ia - ic;
        else ic = -ia - ib;
        if(ia<Integer.MIN_VALUE||ia>Integer.MAX_VALUE||ic<Integer.MIN_VALUE||ic>Integer.MAX_VALUE)
            return new ResearchHex(Integer.MIN_VALUE,Integer.MIN_VALUE);
        return new ResearchHex((int)ia, (int)ic);
    }
    public static int lastPage(int count) { return Math.max(0, (count - 20) / 5); }
    public static int aspectIndex(int page, double x, double y) {
        if (x < 0 || y < 0 || x >= 80 || y >= 80) return -1;
        return page * 5 + (int) (x / 16) * 5 + (int) (y / 16);
    }
    /** Coordinates are relative to the centre of the parchment. */
    public static final class Camera {
        public double zoom=1, panX, panY;
        public void reset(){zoom=1;panX=panY=0;}
        public void pan(double dx,double dy,int side){
            double x=13.5*(side-1d)*zoom, y=9*Math.sqrt(3)*(side-1d)*zoom;
            panX=Math.max(-x,Math.min(x,panX+dx));panY=Math.max(-y,Math.min(y,panY+dy));
        }
        public void zoomAt(double x,double y,double steps,int side){
            double old=zoom;zoom=Math.max(.25,Math.min(4,old*Math.pow(1.25,steps)));
            panX=x-(x-panX)*zoom/old;panY=y-(y-panY)*zoom/old;pan(0,0,side);
        }
        public ResearchHex at(double x,double y){return hex((x-panX)/zoom,(y-panY)/zoom);}
        /** Subtract the camera origin in double precision before submitting small floats to the GPU. */
        public Point relative(ResearchHex h){var p=pixel(h);return new Point(p.x()+panX/zoom,p.y()+panY/zoom);}
        public boolean nearPaper(Point p){return Math.abs(p.x())<=75/zoom+20 && Math.abs(p.y())<=75/zoom+20;}
        public Iterable<java.util.Map.Entry<ResearchHex,ResearchNote.Cell>> visible(ResearchNote note){
            if(note.layoutSize()<=5)return note.grid().entrySet();
            // Only visit cells whose icons intersect the paper even on a very large implicit board.
            var cells=new ArrayList<java.util.Map.Entry<ResearchHex,ResearchNote.Cell>>();
            long radius=note.layoutSize()-1L;
            long q0=Math.max(-radius,(long)Math.floor(((-75-panX)/zoom-9)/13.5));
            long q1=Math.min(radius,(long)Math.ceil(((75-panX)/zoom+9)/13.5));
            double pitch=9*Math.sqrt(3);
            for(long q=q0;q<=q1;q++){
                long r0=Math.max(-radius,(long)Math.floor(((-75-panY)/zoom-9)/pitch-q/2d));
                long r1=Math.min(radius,(long)Math.ceil(((75-panY)/zoom+9)/pitch-q/2d));
                for(long r=r0;r<=r1;r++){var h=new ResearchHex((int)q,(int)r);var c=note.grid().get(h);if(c!=null)cells.add(java.util.Map.entry(h,c));}
            }
            return cells;
        }
    }
    public static Connections connections(ResearchNote note, AspectCatalog aspects, Predicate<String> known) {
        var visited = new HashSet<ResearchHex>(); var edges = new ArrayList<Edge>(); var lit = new HashSet<ResearchHex>();
        for (var entry : note.explicitCells().entrySet()) if (entry.getValue().type() == 1 && known.test(entry.getValue().aspect()))
            visit(entry.getKey(), note, aspects, known, visited, edges, lit);
        return new Connections(List.copyOf(edges), Set.copyOf(lit));
    }
    private static void visit(ResearchHex hex, ResearchNote note, AspectCatalog aspects, Predicate<String> known,
            Set<ResearchHex> visited, List<Edge> edges, Set<ResearchHex> lit) {
        record Step(ResearchHex hex,int direction) {}
        var pending=new java.util.ArrayDeque<Step>();
        visited.add(hex);pending.push(new Step(hex,0));
        while(!pending.isEmpty()) {
            var step=pending.pop();
            if(step.direction()>=6)continue;
            pending.push(new Step(step.hex(),step.direction()+1));
            var next=step.hex().neighbor(step.direction());var cell=note.grid().get(next);
            if(visited.contains(next) || cell==null || !cell.occupied() || !known.test(cell.aspect()))continue;
            if(!aspects.areRelated(aspects.require(note.grid().get(step.hex()).aspect()),aspects.require(cell.aspect())))continue;
            edges.add(new Edge(step.hex(),next));lit.add(next);
            if(!cell.negative()){visited.add(next);pending.push(new Step(next,0));}
        }
    }
}

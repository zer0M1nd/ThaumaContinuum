package me.zer0m1nd.thaumacont.base.research;

import java.util.*;
import me.zer0m1nd.thaumacont.base.aspect.Aspect;
import me.zer0m1nd.thaumacont.base.aspect.AspectCatalog;

/** Find an actual assignment connecting the rim anchors before removing cells from a generated note. */
final class ResearchNoteRoutes {
    private final Map<String, List<String>> neighbors = new LinkedHashMap<>();
    // For each destination and exact length, remember the next aspect of a walk to it.
    private final Map<String, List<Map<String, String>>> walks = new HashMap<>();

    ResearchNoteRoutes(AspectCatalog catalog) {
        for (Aspect aspect : catalog.all()) neighbors.put(aspect.tag(), new ArrayList<>());
        for (Aspect aspect : catalog.all()) {
            for (String parent : aspect.components()) {
                if (neighbors.containsKey(parent)) {
                    neighbors.get(aspect.tag()).add(parent);
                    neighbors.get(parent).add(aspect.tag());
                }
            }
        }
    }

    Optional<Map<ResearchHex, String>> witness(Map<ResearchHex, ResearchNote.Cell> board) {
        var anchors = board.keySet().stream().filter(hex -> board.get(hex).anchor()).toList();
        if (anchors.isEmpty()) return Optional.empty();
        for (int root = 0; root < anchors.size(); root++) {
            var joined = new LinkedHashMap<ResearchHex, String>();
            joined.put(anchors.get(root), board.get(anchors.get(root)).aspect());
            var remaining = new ArrayList<>(anchors);
            remaining.remove(root);
            while (!remaining.isEmpty()) {
                boolean advanced = false;
                for (var it = remaining.iterator(); it.hasNext();) {
                    var start = it.next();
                    if (attach(board, joined, start, root)) {
                        it.remove();
                        advanced = true;
                        break;
                    }
                }
                if (!advanced) break;
            }
            if (remaining.isEmpty()) return Optional.of(joined);
        }
        return Optional.empty();
    }

    private boolean attach(Map<ResearchHex, ResearchNote.Cell> board, Map<ResearchHex, String> joined,
                           ResearchHex start, int rotation) {
        var queue = new ArrayDeque<ResearchHex>();
        var parent = new HashMap<ResearchHex, ResearchHex>();
        parent.put(start, start);
        queue.add(start);
        while (!queue.isEmpty()) {
            var cell = queue.remove();
            for (int side = 0; side < 6; side++) {
                var next = cell.neighbor((side + rotation) % 6);
                if (!board.containsKey(next) || parent.containsKey(next)) continue;
                if (joined.containsKey(next)) {
                    var path = new ArrayList<ResearchHex>();
                    path.add(next);
                    for (var at = cell;; at = parent.get(at)) {
                        path.add(at);
                        if (at.equals(start)) break;
                    }
                    Collections.reverse(path);
                    String from = board.get(start).aspect(), to = joined.get(next);
                    // A shortest geometric path may have too few cells or the wrong parity.
                    while (true) {
                        var steps = walk(from, to, path.size() - 1);
                        if (steps != null) {
                            for (int i = 0; i < path.size(); i++) joined.put(path.get(i), steps.get(i));
                            return true;
                        }
                        if (!detour(path, board, joined, rotation)) break;
                    }
                } else if (!board.get(next).fixed()) {
                    parent.put(next, cell);
                    queue.add(next);
                }
            }
        }
        return false;
    }

    private static boolean detour(List<ResearchHex> path, Map<ResearchHex, ResearchNote.Cell> board,
                                  Map<ResearchHex, String> joined, int rotation) {
        for (int i = 1; i < path.size(); i++) {
            for (int side = 0; side < 6; side++) {
                var extra = path.get(i - 1).neighbor((side + rotation) % 6);
                var cell = board.get(extra);
                if (cell != null && !cell.fixed() && !joined.containsKey(extra)
                        && !path.contains(extra) && extra.distance(path.get(i)) == 1) {
                    path.add(i, extra);
                    return true;
                }
            }
        }
        return false;
    }

    private List<String> walk(String from, String to, int length) {
        var layers = walks.computeIfAbsent(to, tag -> new ArrayList<>(List.of(Map.of(tag, tag))));
        while (layers.size() <= length) {
            var layer = new LinkedHashMap<String, String>();
            for (String tag : layers.get(layers.size() - 1).keySet())
                for (String other : neighbors.getOrDefault(tag, List.of())) layer.putIfAbsent(other, tag);
            layers.add(layer);
        }
        if (!layers.get(length).containsKey(from)) return null;
        var steps = new ArrayList<String>();
        steps.add(from);
        for (int i = length; i > 0; i--) steps.add(from = layers.get(i).get(from));
        return steps;
    }
}

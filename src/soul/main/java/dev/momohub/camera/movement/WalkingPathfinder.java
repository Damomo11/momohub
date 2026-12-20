package dev.momohub.camera.movement;

import java.util.*;

/** Bounded A* over cardinal walking steps; never plans a fall of more than one block. */
public final class WalkingPathfinder {
    public record Point(int x, int y, int z) {
        public Point offset(int dx, int dy, int dz) {
            return new Point(x + dx, y + dy, z + dz);
        }
    }

    public interface Terrain {
        boolean canStand(Point point);
        boolean canPass(Point from, Point to);
    }

    private record Entry(Point point, double cost, double score) {}
    private static final int[][] DIRECTIONS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    private WalkingPathfinder() {}

    public static List<Point> find(Point start, Point goal, Terrain terrain, int range, int maxNodes) {
        if (!terrain.canStand(goal) || distance(start, goal) > range) return List.of();
        PriorityQueue<Entry> open = new PriorityQueue<>(Comparator.comparingDouble(Entry::score));
        Map<Point, Double> costs = new HashMap<>();
        Map<Point, Point> parents = new HashMap<>();
        costs.put(start, 0.0);
        open.add(new Entry(start, 0, distance(start, goal)));
        int visited = 0;
        while (!open.isEmpty() && visited < maxNodes) {
            Entry current = open.remove();
            if (current.cost() > costs.getOrDefault(current.point(), Double.POSITIVE_INFINITY)) continue;
            visited++;
            if (current.point().equals(goal)) {
                LinkedList<Point> path = new LinkedList<>();
                for (Point p = goal; p != null; p = parents.get(p)) path.addFirst(p);
                return List.copyOf(path);
            }
            for (int[] dir : DIRECTIONS) {
                for (int dy : new int[]{0, 1, -1}) {
                    Point next = current.point().offset(dir[0], dy, dir[1]);
                    if (distance(start, next) > range || !terrain.canStand(next)
                            || !terrain.canPass(current.point(), next)) continue;
                    double cost = current.cost() + 1 + Math.abs(dy) * 0.5;
                    if (cost >= costs.getOrDefault(next, Double.POSITIVE_INFINITY)) continue;
                    costs.put(next, cost);
                    parents.put(next, current.point());
                    open.add(new Entry(next, cost, cost + distance(next, goal)));
                }
            }
        }
        return List.of();
    }

    private static double distance(Point a, Point b) {
        return Math.abs(a.x() - b.x()) + Math.abs(a.z() - b.z()) + Math.abs(a.y() - b.y()) * 0.5;
    }
}

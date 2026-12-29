package dev.momohub.store;

import java.util.ArrayList;
import java.util.List;

/** Two barrel walls and a barrel ceiling around a one-wide, two-high aisle. */
public final class AislePlan {
    public static final int BARRELS_PER_SECTION = 5;

    private AislePlan() {}

    public record Cell(int across, int up, int forward) {}

    public static List<Cell> build(double reach, double acrossEye, double eyeHeight, double forwardEye) {
        var result = new ArrayList<Cell>();
        for (int z = 0; z <= Math.ceil(reach); z++) {
            var section = List.of(new Cell(-1, 0, z), new Cell(1, 0, z),
                new Cell(-1, 1, z), new Cell(1, 1, z), new Cell(0, 2, z));
            if (section.stream().anyMatch(cell -> distance(cell, acrossEye, eyeHeight, forwardEye) > reach)) break;
            result.addAll(section);
        }
        return List.copyOf(result);
    }

    static double distance(Cell cell, double acrossEye, double eyeHeight, double forwardEye) {
        double x = gap(cell.across(), acrossEye);
        double y = gap(cell.up(), eyeHeight);
        double z = gap(cell.forward(), forwardEye);
        return Math.sqrt(x * x + y * y + z * z);
    }

    private static double gap(int block, double eye) {
        return Math.max(0, Math.abs(block + .5 - eye) - .499);
    }
}

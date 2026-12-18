package dev.renderbridge.feature.world.silt;

import java.util.ArrayList;
import java.util.List;

/**
 * The placement maths behind the cart cannon, in plain numbers: no Minecraft types, so the
 * geometry can be unit tested.
 *
 * <p>A {@link Cell} here is an air cell a rail can sit in — a rail is always placed on the block
 * below it, so every candidate has to be one block above a solid floor. Nothing in this class
 * looks at the world; the caller filters the candidates it returns.
 */
public final class LatticeGeometry {
    /** An integer block cell. */
    public record Cell(int x, int y, int z) {
        public Cell offset(int dx, int dy, int dz) {
            return new Cell(x + dx, y + dy, z + dz);
        }

        public double centreX() {
            return x + 0.5;
        }

        public double centreY() {
            return y + 0.5;
        }

        public double centreZ() {
            return z + 0.5;
        }
    }

    private LatticeGeometry() {
    }

    /** The cell a position is in, floored the way the game does it (negatives go down). */
    public static Cell cellOf(double x, double y, double z) {
        return new Cell(floor(x), floor(y), floor(z));
    }

    /** The cell an entity's feet are in — on the ground its Y is exactly the block top. */
    public static Cell feetOf(double x, double y, double z) {
        return cellOf(x, y, z);
    }

    /** The cell in front of a block face, given the face's own unit vector. */
    public static Cell inFrontOf(Cell block, int faceX, int faceY, int faceZ) {
        return block.offset(faceX, faceY, faceZ);
    }

    /**
     * One horizontal cell from {@code from} towards the given point, along the dominant axis, so a
     * diagonal line steps in a straight staircase instead of cutting the corner through a wall.
     */
    public static Cell stepToward(Cell from, double x, double z) {
        double dx = x - from.centreX();
        double dz = z - from.centreZ();
        if (Math.abs(dx) < 1.0E-6 && Math.abs(dz) < 1.0E-6) {
            return from;
        }
        if (Math.abs(dx) >= Math.abs(dz)) {
            return from.offset(dx < 0 ? -1 : 1, 0, 0);
        }
        return from.offset(0, 0, dz < 0 ? -1 : 1);
    }

    /**
     * The cell {@code blocks} steps along the horizontal look direction, following the true ray
     * (so a diagonal look gives a diagonal cell, not a staircase). Minecraft yaw 0 looks towards
     * +Z and yaw 90 towards -X.
     */
    public static Cell aheadOf(Cell from, double yawDegrees, double blocks) {
        double radians = Math.toRadians(yawDegrees);
        return cellOf(
                from.centreX() + -Math.sin(radians) * blocks,
                from.y(),
                from.centreZ() + Math.cos(radians) * blocks);
    }

    /**
     * Rail cells to try under an entity, best first.
     *
     * @param atFeet {@code true} keeps the cell the entity stands in, so the cart spawns against
     *               them; {@code false} steps onto your side of them, so the cart detonates next
     *               to the target instead of inside it.
     */
    public static List<Cell> feetCandidates(Cell feet, double playerX, double playerZ, boolean atFeet) {
        Cell toward = stepToward(feet, playerX, playerZ);
        List<Cell> cells = new ArrayList<>(4);
        if (atFeet) {
            cells.add(feet);
        }
        cells.add(toward);
        cells.add(stepToward(toward, playerX, playerZ));
        if (!atFeet) {
            cells.add(feet);
        }
        return cells;
    }

    /** Distance from an eye position to a cell's centre. */
    public static double eyeDistance(double eyeX, double eyeY, double eyeZ, Cell cell) {
        double dx = cell.centreX() - eyeX;
        double dy = cell.centreY() - eyeY;
        double dz = cell.centreZ() - eyeZ;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /** Whether a cell is within arm's length of an eye position. */
    public static boolean withinReach(double eyeX, double eyeY, double eyeZ, Cell cell, double reach) {
        return eyeDistance(eyeX, eyeY, eyeZ, cell) <= reach;
    }

    private static int floor(double value) {
        return (int) Math.floor(value);
    }
}

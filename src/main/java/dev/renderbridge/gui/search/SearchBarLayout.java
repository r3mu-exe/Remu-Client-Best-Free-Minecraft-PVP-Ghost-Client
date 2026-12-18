package dev.renderbridge.gui.search;

public final class SearchBarLayout {
    private SearchBarLayout() {
    }

    public record Position(int x, int y) {
    }

    public record Bounds(int x, int y, int width, int height) {
        public boolean contains(int mouseX, int mouseY) {
            return mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + height;
        }
    }

    public static Position defaultPosition(int canvasWidth, int canvasHeight,
                                           int barWidth, int barHeight, int margin) {
        return clamp(new Position((canvasWidth - barWidth) / 2,
            canvasHeight - barHeight - margin), canvasWidth, canvasHeight, barWidth, barHeight);
    }

    public static Position clamp(Position position, int canvasWidth, int canvasHeight,
                                 int barWidth, int barHeight) {
        return new Position(
            Math.max(0, Math.min(position.x(), Math.max(0, canvasWidth - barWidth))),
            Math.max(0, Math.min(position.y(), Math.max(0, canvasHeight - barHeight)))
        );
    }

    public static double[] normalize(Position position, int canvasWidth, int canvasHeight) {
        return new double[]{position.x() / (double) Math.max(1, canvasWidth),
            position.y() / (double) Math.max(1, canvasHeight)};
    }

    public static Position restore(double[] saved, int canvasWidth, int canvasHeight, Position fallback) {
        if (saved == null || saved.length < 2) return fallback;
        int x = (int) Math.round(saved[0] > 1.0 ? saved[0] : saved[0] * canvasWidth);
        int y = (int) Math.round(saved[1] > 1.0 ? saved[1] : saved[1] * canvasHeight);
        return new Position(x, y);
    }

    public static Bounds resultsAbove(Position position, int width, int preferredHeight, int gap) {
        int height = Math.min(preferredHeight, Math.max(0, position.y() - gap));
        return new Bounds(position.x(), position.y() - gap - height, width, height);
    }

    public static Position clampWithDropdownBelow(Position position,
                                                   int canvasWidth, int canvasHeight,
                                                   int barWidth, int barHeight,
                                                   int dropdownHeight, int gap) {
        Position clamped = clamp(position, canvasWidth, canvasHeight, barWidth, barHeight);
        int maxY = Math.max(0, canvasHeight - barHeight - gap - dropdownHeight);
        return new Position(clamped.x(), Math.min(clamped.y(), maxY));
    }

    public static Bounds resultsBelow(Position position, int width, int barHeight,
                                      int resultsHeight, int gap) {
        return new Bounds(position.x(), position.y() + barHeight + gap, width, resultsHeight);
    }
}

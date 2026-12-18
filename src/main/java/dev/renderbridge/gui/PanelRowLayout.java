package dev.renderbridge.gui;

import java.util.Arrays;

public final class PanelRowLayout {
    private PanelRowLayout() {
    }

    public static int[] centeredXs(int canvasWidth, int panelCount, int panelWidth, int gap) {
        if (panelCount <= 0) return new int[0];
        int totalWidth = panelCount * panelWidth + (panelCount - 1) * gap;
        int startX = Math.max(0, (canvasWidth - totalWidth) / 2);
        int[] positions = new int[panelCount];
        for (int index = 0; index < panelCount; index++) {
            positions[index] = startX + index * (panelWidth + gap);
        }
        return positions;
    }

    public static int[] ensureMinimumGaps(
            int canvasWidth, int[] positions, int panelWidth, int gap) {
        int[] original = positions.clone();
        if (positions.length < 2) return original;

        int[] sorted = positions.clone();
        Arrays.sort(sorted);
        int requiredDistance = panelWidth + gap;
        for (int index = 1; index < sorted.length; index++) {
            if (sorted[index] - sorted[index - 1] < requiredDistance) {
                return centeredXs(canvasWidth, positions.length, panelWidth, gap);
            }
        }
        return original;
    }
}

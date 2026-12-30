package io.github.azenenen.akashic.gui;

import java.util.ArrayList;
import java.util.List;

/** Where the weapons of each type are in the menu. */
public final class MenuRows {

    static final int COLUMNS = 9;
    /** The last row of the menu belongs to the buttons. */
    static final int ROWS = 5;

    private MenuRows() {
    }

    /**
     * The first slot of each group. Every group starts in a new row. If there are not enough rows, the smallest
     * neighbors share one, with a gap between them. If that is not enough either, there are no gaps at all.
     *
     * @param sizes of the groups, none of them empty
     */
    public static List<Integer> starts(List<Integer> sizes) {
        List<List<Integer>> lines = new ArrayList<>(sizes.stream().map(List::of).toList());
        while (lines.stream().mapToInt(line -> rows(width(line))).sum() > ROWS) {
            int best = -1;
            for (int i = 0; i + 1 < lines.size(); i++) {
                int width = shared(lines, i);
                if (width <= COLUMNS && (best < 0 || width < shared(lines, best))) {
                    best = i;
                }
            }
            if (best < 0) {
                return oneAfterAnother(sizes);
            }
            List<Integer> line = new ArrayList<>(lines.get(best));
            line.addAll(lines.remove(best + 1));
            lines.set(best, line);
        }
        List<Integer> starts = new ArrayList<>();
        int row = 0;
        for (List<Integer> line : lines) {
            int slot = row * COLUMNS;
            for (int size : line) {
                starts.add(slot);
                slot += size + 1;
            }
            row += rows(width(line));
        }
        return starts;
    }

    private static List<Integer> oneAfterAnother(List<Integer> sizes) {
        List<Integer> starts = new ArrayList<>();
        int slot = 0;
        for (int size : sizes) {
            starts.add(slot);
            slot += size;
        }
        return starts;
    }

    /** The width of a line together with the next one. */
    private static int shared(List<List<Integer>> lines, int index) {
        return width(lines.get(index)) + 1 + width(lines.get(index + 1));
    }

    /** With a gap between groups that share a row. */
    private static int width(List<Integer> line) {
        return line.stream().mapToInt(Integer::intValue).sum() + line.size() - 1;
    }

    private static int rows(int slots) {
        return (slots + COLUMNS - 1) / COLUMNS;
    }
}

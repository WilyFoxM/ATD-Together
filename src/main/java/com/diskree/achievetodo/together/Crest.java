package com.diskree.achievetodo.together;

import java.util.Random;
import java.util.UUID;

/** Stable numeric IDs shared by the save file and the editor. Frames are derived from progress. */
public record Crest(
        int shape, int pattern, int symbol, int fieldColor, int patternColor, int symbolColor) {
    public static final int SYMBOLS = 48;
    private static final int[] POINTS = {0, 100, 250, 500, 750, 1000, 1500};

    /** Cosmetic reward beyond the ordinary score ladder. */
    public static final int SERAPH = POINTS.length;

    public static int tierFor(int score) {
        int i = 0;
        while (i + 1 < POINTS.length && score >= POINTS[i + 1]) i++;
        return i;
    }

    public static int threshold(int tier) {
        return POINTS[tier];
    }

    public Crest {
        if (shape < 0
                || shape >= 6
                || pattern < 0
                || pattern >= 6
                || symbol < 0
                || symbol >= SYMBOLS
                || fieldColor < 0
                || fieldColor >= 16
                || patternColor < 0
                || patternColor >= 16
                || symbolColor < 0
                || symbolColor >= 16) throw new IllegalArgumentException("Invalid crest");
    }

    public String encode() {
        return shape
                + ","
                + pattern
                + ","
                + symbol
                + ","
                + fieldColor
                + ","
                + patternColor
                + ","
                + symbolColor;
    }

    public static Crest decode(String value) {
        if (value == null || value.length() > 15) return null;
        String[] parts = value.split(",", -1);
        if (parts.length != 6) return null;
        try {
            var crest =
                    new Crest(
                            Integer.parseInt(parts[0]),
                            Integer.parseInt(parts[1]),
                            Integer.parseInt(parts[2]),
                            Integer.parseInt(parts[3]),
                            Integer.parseInt(parts[4]),
                            Integer.parseInt(parts[5]));
            return crest.encode().equals(value) ? crest : null;
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    static Crest initial(UUID id) {
        var rng = new Random(id.getLeastSignificantBits() ^ id.getMostSignificantBits());
        return new Crest(
                rng.nextInt(6),
                rng.nextInt(6),
                rng.nextInt(SYMBOLS),
                11,
                9,
                rng.nextBoolean() ? 4 : 0);
    }
}

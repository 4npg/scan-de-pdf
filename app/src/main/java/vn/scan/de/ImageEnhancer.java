package vn.scan.de;

final class ImageEnhancer {
    interface Rows {
        void read(int y, int[] row);
        void write(int y, int[] row);
    }

    static void apply(int width, int height, Rows pixels) {
        int tile = Math.max(8, (Math.max(width, height) + 47) / 48);
        int columns = (width + tile - 1) / tile;
        int rows = (height + tile - 1) / tile;
        int stride = Math.max(1, tile / 8);
        int[][] counts = new int[columns * rows][256];
        int[] totals = new int[counts.length];
        int[] line = new int[width];
        for (int y = 0; y < height; y = Math.min(y + stride, (y / tile + 1) * tile)) {
            pixels.read(y, line);
            for (int x = 0; x < width; x = Math.min(x + stride, (x / tile + 1) * tile)) {
                int cell = (y / tile) * columns + x / tile;
                counts[cell][luma(line[x])]++;
                totals[cell]++;
            }
        }

        float[] paper = new float[counts.length];
        for (int cell = 0; cell < counts.length; cell++) {
            // A high percentile estimates the paper where strokes cover part of a tile.
            int remaining = (totals[cell] + 4) / 5;
            int value = 255;
            while (value > 0 && remaining > counts[cell][value]) remaining -= counts[cell][value--];
            paper[cell] = Math.max(52, value);
        }

        int[] left = new int[width];
        int[] right = new int[width];
        float[] across = new float[width];
        for (int x = 0; x < width; x++) {
            float column = Math.max(0, Math.min(columns - 1, (x + .5f) / tile - .5f));
            left[x] = (int) column;
            right[x] = Math.min(columns - 1, left[x] + 1);
            across[x] = column - left[x];
        }
        for (int y = 0; y < height; y++) {
            float row = Math.max(0, Math.min(rows - 1, (y + .5f) / tile - .5f));
            int top = (int) row;
            int bottom = Math.min(rows - 1, top + 1);
            float down = row - top;
            pixels.read(y, line);
            for (int x = 0; x < width; x++) {
                float upper = mix(paper[top * columns + left[x]], paper[top * columns + right[x]], across[x]);
                float lower = mix(paper[bottom * columns + left[x]], paper[bottom * columns + right[x]], across[x]);
                float background = mix(upper, lower, down);
                int color = line[x];
                float relative = luma(color) / background;
                float gain = 251f / background * (.68f + .32f * Math.min(1f, relative));
                line[x] = (color & 0xff000000) | channel((color >>> 16) & 255, gain) << 16
                        | channel((color >>> 8) & 255, gain) << 8 | channel(color & 255, gain);
            }
            pixels.write(y, line);
        }
    }

    private static int luma(int argb) {
        return (77 * ((argb >>> 16) & 255) + 150 * ((argb >>> 8) & 255) + 29 * (argb & 255)) >> 8;
    }

    private static float mix(float a, float b, float fraction) {
        return a + (b - a) * fraction;
    }

    private static int channel(int value, float gain) {
        return Math.min(255, Math.round(value * gain));
    }
}

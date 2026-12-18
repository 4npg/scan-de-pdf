package vn.scan.de;

import java.util.ArrayList;
import java.util.List;

final class PageGeometry {
    static int swipe(float dx, float dy, float minimum) {
        if (Math.abs(dx) < minimum || Math.abs(dx) <= 1.5f * Math.abs(dy)) return 0;
        return dx < 0 ? 1 : -1;
    }

    static float[] full() {
        return new float[]{0, 0, 1, 0, 1, 1, 0, 1};
    }

    static boolean valid(float[] points) {
        if (points == null || points.length != 8) return false;
        for (float coordinate : points) {
            if (!(coordinate >= 0 && coordinate <= 1)) return false;
        }
        for (int i = 0; i < 8; i += 2) {
            int j = (i + 2) % 8;
            int k = (i + 4) % 8;
            float dx = points[j] - points[i];
            float dy = points[j + 1] - points[i + 1];
            float cross = dx * (points[k + 1] - points[j + 1]) - dy * (points[k] - points[j]);
            if (cross < .004f) return false;
        }
        return true;
    }

    static float[] detect(int[] pixels, int width, int height) {
        if (Math.min(width, height) < 36) return null;
        float[] standard = fit(luminance(pixels), width, height, null, 16);
        float[] stacked = StackedPage.detect(pixels, width, height);
        if (stacked == null) return standard == null ? detectByColor(pixels, width, height) : standard;
        if (standard == null) return stacked;
        boolean sameTop = Math.abs(standard[0] - stacked[0]) < .055f && Math.abs(standard[1] - stacked[1]) < .045f
                && Math.abs(standard[2] - stacked[2]) < .055f && Math.abs(standard[3] - stacked[3]) < .045f;
        return sameTop && stacked[5] < standard[5] - .025f && stacked[7] < standard[7] - .025f ? stacked : standard;
    }

    private static float[] detectByColor(int[] pixels, int width, int height) {
        int[] chroma = new int[pixels.length];
        for (int i = 0; i < pixels.length; i++) {
            int color = pixels[i];
            // Paper and warm backgrounds can have the same brightness while differing in red and green.
            chroma[i] = 510 + 2 * ((color >>> 8 & 255) - (color >>> 16 & 255));
        }
        float[] crop = fit(chroma, width, height, null, 16);
        if (crop == null) return null;
        int paper = 0;
        for (int row = 1; row <= 5; row++) {
            float acrossY = row / 6f;
            for (int column = 1; column <= 5; column++) {
                float acrossX = column / 6f;
                float topX = crop[0] + (crop[2] - crop[0]) * acrossX;
                float topY = crop[1] + (crop[3] - crop[1]) * acrossX;
                float bottomX = crop[6] + (crop[4] - crop[6]) * acrossX;
                float bottomY = crop[7] + (crop[5] - crop[7]) * acrossX;
                int color = sample(pixels, width, height, (width - 1) * (topX + (bottomX - topX) * acrossY),
                        (height - 1) * (topY + (bottomY - topY) * acrossY));
                int red = color >>> 16 & 255, green = color >>> 8 & 255, blue = color & 255;
                int low = Math.min(red, Math.min(green, blue));
                if (low >= 110 && Math.max(red, Math.max(green, blue)) - low <= 72) paper++;
            }
        }
        return paper >= 18 ? crop : null;
    }

    static float[] retry(int[] pixels, int width, int height, List<float[]> hints) {
        if (Math.min(width, height) < 36) return null;
        int[] gray = luminance(pixels);
        for (float[] hint : hints) {
            float[] crop = fit(gray, width, height, hint, 8);
            if (crop != null) return crop;
        }
        return fit(gray, width, height, null, 10);
    }

    private static int[] luminance(int[] pixels) {
        int[] gray = new int[pixels.length];
        for (int i = 0; i < pixels.length; i++) {
            int color = pixels[i];
            gray[i] = (((color >> 16) & 255) * 77 + ((color >> 8) & 255) * 150 + (color & 255) * 29) >> 8;
        }
        return gray;
    }

    private static float[] fit(int[] gray, int width, int height, float[] hint, int contrast) {
        Line left = edge(gray, width, height, true, false, hint, 0, 6, contrast);
        Line right = edge(gray, width, height, true, true, hint, 2, 4, contrast);
        Line top = edge(gray, width, height, false, false, hint, 0, 2, contrast);
        Line bottom = edge(gray, width, height, false, true, hint, 6, 4, contrast);
        if (left == null || right == null || top == null || bottom == null) return null;
        float[] points = new float[8];
        corner(points, 0, left, top, width, height);
        corner(points, 2, right, top, width, height);
        corner(points, 4, right, bottom, width, height);
        corner(points, 6, left, bottom, width, height);
        if (!valid(points) || points[2] - points[0] < .19f || points[7] - points[1] < .24f) return null;
        for (int i = 0; i < 8; i += 2) {
            if (!supportedSide(gray, width, height, points, i, contrast)) return null;
        }
        float centerX = (points[0] + points[2] + points[4] + points[6]) / 4;
        float centerY = (points[1] + points[3] + points[5] + points[7]) / 4;
        for (int i = 0; i < 8; i += 2) {
            points[i] = clamp(points[i] + .025f * (points[i] - centerX));
            points[i + 1] = clamp(points[i + 1] + .025f * (points[i + 1] - centerY));
        }
        return valid(points) ? points : null;
    }

    private static float clamp(float coordinate) {
        return Math.max(0f, Math.min(1f, coordinate));
    }

    private static boolean supportedSide(int[] gray, int width, int height, float[] corners, int start, int contrast) {
        int end = (start + 2) % 8;
        float x = corners[start] * (width - 1);
        float y = corners[start + 1] * (height - 1);
        float dx = corners[end] * (width - 1) - x;
        float dy = corners[end + 1] * (height - 1) - y;
        float length = (float) Math.hypot(dx, dy);
        float distance = Math.max(3f, Math.min(width, height) * .017f);
        float nx = -dy * distance / length;
        float ny = dx * distance / length;
        int minimum = Math.max(7, contrast - 4);
        int support = 0;
        for (int i = 1; i < 16; i++) {
            float sx = x + dx * i / 16;
            float sy = y + dy * i / 16;
            int inside = sample(gray, width, height, sx + nx, sy + ny);
            int outside = sample(gray, width, height, sx - nx, sy - ny);
            int farther = sample(gray, width, height, sx - 2 * nx, sy - 2 * ny);
            if (outside >= 0 && farther >= 0 && inside - Math.max(outside, farther) >= minimum) support++;
        }
        return support >= (contrast == 16 ? 9 : 11);
    }

    private static int sample(int[] gray, int width, int height, float x, float y) {
        int ix = Math.round(x);
        int iy = Math.round(y);
        return ix < 0 || ix >= width || iy < 0 || iy >= height ? -1 : gray[iy * width + ix];
    }

    private static void corner(float[] points, int i, Line vertical, Line horizontal, int width, int height) {
        float x = (vertical.intercept + vertical.slope * horizontal.intercept)
                / (1 - vertical.slope * horizontal.slope);
        points[i] = x / (width - 1);
        points[i + 1] = horizontal.at(x) / (height - 1);
    }

    private static Line edge(int[] gray, int width, int height, boolean vertical, boolean reverse,
            float[] hint, int from, int to, int minimumContrast) {
        int length = vertical ? width : height;
        int span = vertical ? height : width;
        int stride = vertical ? 1 : width;
        int stepSize = Math.max(1, length / 125);
        int tolerance = Math.max(2, Math.round(length * .012f));
        int band = Math.round(length * .11f);
        int axis = vertical ? 1 : 0;
        float a = hint == null ? 0 : hint[from + axis];
        float b = hint == null ? 1 : hint[to + axis];
        if (b <= a) return null;
        List<Point> hits = new ArrayList<>();
        for (int i = 1; i < 40; i++) {
            int along = span * i / 40;
            int lo = 5 * stepSize;
            int hi = length - 5 * stepSize;
            if (hint != null) {
                float progress = along / (float) (span - 1);
                if (progress < a - .08f || progress > b + .08f) continue;
                float fraction = clamp((progress - a) / (b - a));
                int across = Math.round((length - 1) * (hint[from + 1 - axis] * (1 - fraction)
                        + hint[to + 1 - axis] * fraction));
                int expected = reverse ? length - 1 - across : across;
                lo = Math.max(lo, expected - band);
                hi = Math.min(hi, expected + band + 1);
            }
            int start = vertical ? along * width : along;
            int step = reverse ? -stride : stride;
            if (reverse) start += (length - 1) * stride;
            int offset = stepSize * step;
            int best = -1;
            int contrast = minimumContrast - 1;
            for (int j = lo; j < hi; j++) {
                int pixel = start + j * step;
                int outside = Math.max((gray[pixel - offset] + gray[pixel - 2 * offset]) / 2,
                        (gray[pixel - 4 * offset] + gray[pixel - 5 * offset]) / 2);
                int inside = (gray[pixel + offset] + gray[pixel + 2 * offset] + gray[pixel + 4 * offset]) / 3;
                int change = inside - outside;
                if (change > contrast) {
                    best = j;
                    contrast = change;
                }
            }
            if (best >= 0) {
                hits.add(new Point(along, reverse ? length - 1 - best : best));
            }
        }
        Line best = null;
        int support = 7;
        float error = Float.POSITIVE_INFINITY;
        for (Point first : hits) {
            for (Point last : hits) {
                if (last.along - first.along < span / 7) continue;
                float slope = (float) (last.across - first.across) / (last.along - first.along);
                if (Math.abs(slope) > .9f) continue;
                Line line = new Line(slope, first.across - slope * first.along);
                int total = 0;
                float residual = 0;
                for (Point hit : hits) {
                    float difference = Math.abs(line.at(hit.along) - hit.across);
                    if (difference > tolerance) continue;
                    total++;
                    residual += difference;
                }
                if (total > support || (total == support && residual < error)) {
                    support = total;
                    error = residual;
                    best = line;
                }
            }
        }
        return best;
    }

    private record Point(int along, int across) {}

    private record Line(float slope, float intercept) {
        float at(float along) {
            return slope * along + intercept;
        }
    }
}

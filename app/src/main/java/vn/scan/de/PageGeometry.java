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
        int[] gray = new int[pixels.length];
        for (int i = 0; i < pixels.length; i++) {
            int color = pixels[i];
            gray[i] = (((color >> 16) & 255) * 77 + ((color >> 8) & 255) * 150 + (color & 255) * 29) >> 8;
        }
        Line left = edge(gray, width, height, true, false);
        Line right = edge(gray, width, height, true, true);
        Line top = edge(gray, width, height, false, false);
        Line bottom = edge(gray, width, height, false, true);
        if (left == null || right == null || top == null || bottom == null) return null;
        float[] points = new float[8];
        corner(points, 0, left, top, width, height);
        corner(points, 2, right, top, width, height);
        corner(points, 4, right, bottom, width, height);
        corner(points, 6, left, bottom, width, height);
        if (!valid(points) || points[2] - points[0] < .36f || points[7] - points[1] < .36f) return null;
        return points;
    }

    private static void corner(float[] points, int i, Line vertical, Line horizontal, int width, int height) {
        float x = (vertical.intercept + vertical.slope * horizontal.intercept)
                / (1 - vertical.slope * horizontal.slope);
        points[i] = x / (width - 1);
        points[i + 1] = horizontal.at(x) / (height - 1);
    }

    private static Line edge(int[] gray, int width, int height, boolean vertical, boolean reverse) {
        int length = vertical ? width : height;
        int span = vertical ? height : width;
        int stride = vertical ? 1 : width;
        List<Point> hits = new ArrayList<>();
        for (int i = 0; i < 25; i++) {
            int along = span * (24 + 2 * i) / 100;
            int start = vertical ? along * width : along;
            int step = reverse ? -stride : stride;
            if (reverse) start += (length - 1) * stride;
            for (int j = 8; j < length * 2 / 5; j++) {
                int pixel = start + j * step;
                int outside = (gray[pixel - 3 * step] + gray[pixel - 2 * step]) / 2;
                int background = Math.max(gray[pixel - 8 * step], gray[pixel - 5 * step]);
                int inside = (gray[pixel + 2 * step] + gray[pixel + 3 * step] + gray[pixel + 4 * step]) / 3;
                if (inside >= 120 && inside - outside >= 34 && inside - background >= 26) {
                    int padded = j - 1;
                    hits.add(new Point(along, reverse ? length - 1 - padded : padded));
                    break;
                }
            }
        }
        Line best = null;
        int support = 15;
        float error = Float.POSITIVE_INFINITY;
        for (Point first : hits) {
            for (Point last : hits) {
                if (last.along - first.along < span / 4) continue;
                float slope = (float) (last.across - first.across) / (last.along - first.along);
                if (Math.abs(slope) > .38f) continue;
                Line line = new Line(slope, first.across - slope * first.along);
                int total = 0;
                float residual = 0;
                for (Point hit : hits) {
                    float difference = Math.abs(line.at(hit.along) - hit.across);
                    if (difference > Math.max(2, length * .012f)) continue;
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

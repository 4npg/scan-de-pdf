package vn.scan.de;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

final class StackedPage {
    private static final float A4_RATIO = 1.4142f;
    private static final int SAMPLE_COUNT = 24;

    static float[] detect(int[] pixels, int width, int height) {
        if (Math.min(width, height) < 100) return null;
        Evidence leftEdges = new Evidence(pixels, width, height, true, false);
        Evidence rightEdges = new Evidence(pixels, width, height, true, true);
        Evidence topEdges = new Evidence(pixels, width, height, false, false);
        Evidence bottomEdges = new Evidence(pixels, width, height, false, true);
        List<Line> lefts = leftEdges.candidates();
        List<Line> rights = rightEdges.candidates();
        List<Line> tops = topEdges.candidates();
        float[] best = null;
        float bestScore = Float.NEGATIVE_INFINITY;
        for (Line left : lefts) {
            for (Line right : rights) {
                for (Line top : tops) {
                    float topY = top.at(width * .5f);
                    float topWidth = right.at(topY) - left.at(topY);
                    if (topWidth < width * .52f) continue;
                    boolean exterior = topEdges.hasExterior(top, left.at(topY), right.at(topY))
                            || leftEdges.hasExterior(left, topY, height * .76f)
                            || rightEdges.hasExterior(right, topY, height * .76f);
                    if (!exterior) continue;
                    float target = topWidth * A4_RATIO / (1 - (right.slope - left.slope) * A4_RATIO / 2);
                    int minimum = Math.round(topY + Math.max(target * .88f, height * .53f));
                    int maximum = Math.min(height - 5, Math.round(topY + target * 1.12f));
                    for (int middle = minimum; middle <= maximum; middle++) {
                        for (int tilt = -3; tilt <= 3; tilt++) {
                            float slope = top.slope + tilt * .03f;
                            Line bottom = new Line(slope, middle - slope * width * .5f, 0);
                            float start = left.at(middle);
                            float end = right.at(middle);
                            float bottomScore = bottomEdges.seamScore(bottom, start, end);
                            if (bottomScore < 0) continue;
                            float score = 2.5f * (left.score + right.score + top.score) + bottomScore
                                    - 65 * Math.abs((middle - topY) / target - 1) - 1.35f * Math.abs(tilt);
                            if (score <= bestScore) continue;
                            float[] crop = outline(left, right, top, bottom, width, height);
                            if (crop != null && preservesInk(pixels, width, height, crop)) {
                                bestScore = score;
                                best = crop;
                            }
                        }
                    }
                }
            }
        }
        return best;
    }

    private static float[] outline(Line left, Line right, Line top, Line bottom, int width, int height) {
        float[] points = new float[8];
        corner(points, 0, left, top);
        corner(points, 2, right, top);
        corner(points, 4, right, bottom);
        corner(points, 6, left, bottom);
        float centerX = (points[0] + points[2] + points[4] + points[6]) / 4;
        float centerY = (points[1] + points[3] + points[5] + points[7]) / 4;
        for (int i = 0; i < 8; i += 2) {
            if (points[i] < -3 || points[i] > width + 2 || points[i + 1] < -3 || points[i + 1] > height + 2) return null;
            points[i] = normalized(points[i], centerX, width, false);
            points[i + 1] = normalized(points[i + 1], centerY, height, i >= 4);
        }
        return PageGeometry.valid(points) ? points : null;
    }

    private static float normalized(float coordinate, float center, int size, boolean seam) {
        float margin = Math.max(2f, Math.abs(coordinate - center) * (seam ? .014f : .025f));
        return Math.max(0f, Math.min(1f, (coordinate + Math.copySign(margin, coordinate - center)) / (size - 1)));
    }

    private static void corner(float[] points, int index, Line vertical, Line horizontal) {
        float x = (vertical.intercept + vertical.slope * horizontal.intercept) / (1 - vertical.slope * horizontal.slope);
        points[index] = x;
        points[index + 1] = horizontal.at(x);
    }

    private static boolean preservesInk(int[] pixels, int width, int height, float[] corners) {
        for (int i = 0; i < 8; i += 2) {
            int end = (i + 2) % 8;
            float x = corners[i] * (width - 1);
            float y = corners[i + 1] * (height - 1);
            float dx = corners[end] * (width - 1) - x;
            float dy = corners[end + 1] * (height - 1) - y;
            float length = (float) Math.hypot(dx, dy);
            float nx = -dy / length;
            float ny = dx / length;
            int cuts = 0;
            for (int j = 5; j < length - 5; j++) {
                float sx = x + dx * j / length;
                float sy = y + dy * j / length;
                int inside = pixel(pixels, width, height, sx + nx, sy + ny);
                int outside = pixel(pixels, width, height, sx - nx, sy - ny);
                if (inside >= 0 && outside >= 0 && light(inside) < 145 && light(outside) < 145) {
                    int paper = pixel(pixels, width, height, sx + nx * 4, sy + ny * 4);
                    int beyond = pixel(pixels, width, height, sx - nx * 4, sy - ny * 4);
                    if (paper >= 0 && beyond >= 0 && light(paper) > 190 && light(beyond) > 190 && ++cuts >= 3) return false;
                }
            }
        }
        return true;
    }

    private static int pixel(int[] pixels, int width, int height, float x, float y) {
        int ix = Math.round(x);
        int iy = Math.round(y);
        return ix < 0 || ix >= width || iy < 0 || iy >= height ? -1 : pixels[iy * width + ix] & 0xffffff;
    }

    private static int light(int color) {
        return ((color >>> 16 & 255) + (color >>> 8 & 255) + (color & 255)) / 3;
    }

    private static boolean palePaper(int color) {
        int red = color >>> 16 & 255;
        int green = color >>> 8 & 255;
        int blue = color & 255;
        int low = Math.min(red, Math.min(green, blue));
        return low > 166 && Math.max(red, Math.max(green, blue)) - low < 32;
    }

    private record Line(float slope, float intercept, float score) {
        float at(float along) {
            return intercept + slope * along;
        }
    }

    private static final class Evidence {
        private final int span;
        private final int length;
        private final boolean reverse;
        private final float[] edges;
        private final float[] seams;
        private final boolean[] paperBeyond;

        Evidence(int[] pixels, int width, int height, boolean vertical, boolean reverse) {
            this.reverse = reverse;
            span = vertical ? height : width;
            length = vertical ? width : height;
            edges = new float[span * length];
            seams = !vertical && reverse ? new float[edges.length] : null;
            paperBeyond = new boolean[edges.length];
            int stride = vertical ? 1 : width;
            int inward = reverse ? -stride : stride;
            for (int along = 0; along < span; along++) {
                int start = vertical ? along * width : along;
                for (int across = 7; across < length - 7; across++) {
                    int index = start + across * stride;
                    int inner = pixels[index + inward * 3];
                    int outer = pixels[index - inward * 2];
                    int far = pixels[index - inward * 5];
                    float inside = (light(inner) + light(pixels[index + inward * 4])) * .5f;
                    float outside = (light(outer) + light(pixels[index - inward * 3])) * .5f;
                    int tint = Math.max(Math.abs((inner >>> 16 & 255) - (outer >>> 16 & 255)),
                            Math.abs((inner & 255) - (outer & 255)));
                    float band = Math.max(Math.min(inside - outside, 25), Math.min(tint, 18) * .8f);
                    float bright = Math.max(0f, Math.min(1f, (inside - 145) / 60));
                    float shadow = Math.max(.22f, Math.min(1f, (inside - light(far) + 18) / 18));
                    int cell = along * length + across;
                    edges[cell] = band * bright * shadow;
                    paperBeyond[cell] = palePaper(outer) && palePaper(far) && inside > 185;
                    // A seam leaves a tonal step across two light surfaces. An ink rule returns to the same paper tone.
                    if (seams != null && paperBeyond[cell] && palePaper(pixels[index])
                            && palePaper(pixels[index - inward]) && palePaper(pixels[index + inward])
                            && palePaper(pixels[index - inward * 6])) {
                        float farther = (light(far) + light(pixels[index - inward * 6])) * .5f;
                        seams[cell] = Math.max(0, Math.min(inside - outside, inside - farther));
                    }
                }
            }
        }

        List<Line> candidates() {
            List<Line> peaks = new ArrayList<>();
            for (int offset = 7; offset < length * .48f; offset++) {
                int center = reverse ? length - 1 - offset : offset;
                Line best = null;
                for (int tilt = -16; tilt <= 16; tilt++) {
                    float slope = tilt * .03f;
                    Line line = new Line(slope, center - slope * span * .5f, 0);
                    float score = score(line, span * .16f, span * .84f, false);
                    if (score >= 9 && (best == null || score > best.score)) best = new Line(slope, line.intercept, score);
                }
                if (best != null) peaks.add(best);
            }
            peaks.sort(Comparator.comparingDouble(Line::score).reversed());
            List<Line> choices = new ArrayList<>(4);
            for (Line line : peaks) {
                boolean distinct = true;
                for (Line prior : choices) {
                    if (Math.abs(line.at(span * .5f) - prior.at(span * .5f)) < length * .023f) distinct = false;
                }
                if (distinct) choices.add(line);
                if (choices.size() == 4) break;
            }
            return choices;
        }

        float seamScore(Line bottom, float start, float end) {
            return score(bottom, start + .08f * (end - start), end - .08f * (end - start), true);
        }

        boolean hasExterior(Line line, float start, float end) {
            int visible = 0;
            for (int i = 2; i < SAMPLE_COUNT - 2; i++) {
                int along = Math.round(start + (end - start) * i / SAMPLE_COUNT);
                int across = Math.round(line.at(along));
                if (along < 0 || along >= span || across < 7 || across >= length - 7) continue;
                int index = along * length + across;
                if (!paperBeyond[index] && edges[index] >= 5) visible++;
            }
            return visible >= 9;
        }

        private float score(Line line, float start, float end, boolean seam) {
            int hits = 0;
            int overlap = 0;
            float strength = 0;
            float[] map = seam ? seams : edges;
            for (int i = 0; i < SAMPLE_COUNT; i++) {
                int along = Math.round(start + (end - start) * (i + .5f) / SAMPLE_COUNT);
                int across = Math.round(line.at(along));
                if (along < 0 || along >= span || across < 2 || across >= length - 2) continue;
                int index = along * length + across;
                float point = map[index];
                for (int shift = 1; shift <= 2; shift++) {
                    point = Math.max(point, Math.max(map[index - shift], map[index + shift]) * (1 - .1f * shift));
                }
                if (point >= (seam ? 2.5f : 4f)) hits++;
                if (paperBeyond[index]) overlap++;
                strength += Math.min(seam ? 11 : 16, point);
            }
            if (seam && (hits < 13 || overlap < 18)) return -1;
            return (strength + 5 * hits) / SAMPLE_COUNT;
        }
    }
}

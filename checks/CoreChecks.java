package vn.scan.de;

import java.awt.image.BufferedImage;
import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import javax.imageio.ImageIO;

public final class CoreChecks {
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    public static void main(String[] args) throws IOException {
        checkEnhancement();
        check(PageGeometry.swipe(-90, 20, 64) == 1, "swipe left advances");
        check(PageGeometry.swipe(90, -20, 64) == -1, "swipe right goes back");
        check(PageGeometry.swipe(60, 0, 64) == 0 && PageGeometry.swipe(-90, 70, 64) == 0,
                "short and diagonal gestures do not turn pages");
        int width = 160;
        int height = 180;
        int[] pixels = new int[width * height];
        Arrays.fill(pixels, 0xff292929);
        for (int y = 20; y < 155; y++) {
            for (int x = 23 + y / 16; x < 140 - y / 19; x++) {
                pixels[y * width + x] = y % 9 == 0 && x > 39 && x < 115 ? 0xff333333 : 0xffece8de;
            }
        }
        float[] crop = PageGeometry.detect(pixels, width, height);
        check(crop != null && PageGeometry.valid(crop), "skewed, text-filled page");
        check(Math.abs(crop[0] - .15f) < .03f && Math.abs(crop[1] - .11f) < .03f, "top left edge");
        check(Math.abs(crop[4] - .82f) < .04f && Math.abs(crop[5] - .86f) < .04f, "bottom right edge");
        Arrays.fill(pixels, 0xffdddddd);
        check(PageGeometry.detect(pixels, width, height) == null, "uncertain edge preserves original");
        int square = 256;
        int[] printedFrame = new int[square * square];
        Arrays.fill(printedFrame, 0xfff3f3f3);
        for (int i = 42; i <= 213; i++) {
            for (int stroke : new int[]{42, 43, 212, 213}) {
                printedFrame[i * square + stroke] = 0xff222222;
                printedFrame[stroke * square + i] = 0xff222222;
            }
        }
        check(PageGeometry.detect(printedFrame, square, square) == null, "printed border is not a paper edge");
        check(PageGeometry.retry(printedFrame, square, square,
                List.of(new float[]{.16f, .16f, .84f, .16f, .84f, .84f, .16f, .84f})) == null,
                "retry does not turn a printed frame into a paper edge");
        checkWideAngleCrop();
        checkCropRetry();
        checkTopSheet();
        checkColorBoundary();
        checkBlur();
        check(!PageGeometry.valid(new float[]{0, 0, 1, 1, 1, 0, 0, 1}), "crossed crop");
        check(PageGeometry.valid(new float[]{0,0, 1,0, 1,1, 0,1}), "original crop");

        PdfWriter.Fit landscape = PdfWriter.fitA4(4000, 1000);
        check(Math.abs(landscape.width() - PdfWriter.A4_WIDTH) < .001 && Math.abs(landscape.x()) < .001,
                "wide image fits paper width");
        check(Math.abs(landscape.width() / landscape.height() - 4) < .001
                && Math.abs(landscape.y() * 2 + landscape.height() - PdfWriter.A4_HEIGHT) < .001,
                "wide image keeps its ratio and symmetric whitespace");
        PdfWriter.Fit portrait = PdfWriter.fitA4(500, 1800);
        check(Math.abs(portrait.height() - PdfWriter.A4_HEIGHT) < .001
                && Math.abs(portrait.x() * 2 + portrait.width() - PdfWriter.A4_WIDTH) < .001,
                "tall image fits paper height and is centered");

        for (int count : new int[]{1, 15, 20}) {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            PdfWriter.write(output, count, index -> {
                BufferedImage image = new BufferedImage(50 + index, 80, BufferedImage.TYPE_INT_RGB);
                java.awt.Graphics2D graphics = image.createGraphics();
                graphics.setColor(new Color(20 + index * 8, 90, 150));
                graphics.fillRect(0, 0, image.getWidth(), image.getHeight());
                graphics.dispose();
                ByteArrayOutputStream jpeg = new ByteArrayOutputStream();
                ImageIO.write(image, "jpeg", jpeg);
                return new PdfWriter.Image(image.getWidth(), image.getHeight(), jpeg.toByteArray());
            });
            String pdf = output.toString(StandardCharsets.ISO_8859_1);
            check(pdf.contains("/Count " + count + " "), "PDF page count");
            check(pdf.split("/MediaBox \\[0 0 595\\.2756 841\\.8898\\]", -1).length == count + 1,
                    "every page has exact A4 dimensions");
            int previous = -1;
            for (int index = 0; index < count; index++) {
                int marker = pdf.indexOf("/Width " + (50 + index) + " /Height 80");
                check(marker > previous, "PDF image order");
                previous = marker;
            }
            int reference = Integer.parseInt(pdf.substring(pdf.lastIndexOf("startxref\n") + 10).split("\n")[0]);
            check(pdf.startsWith("xref\n", reference), "cross-reference byte offset");
            if (args.length != 0 && count == 20) {
                java.nio.file.Files.write(java.nio.file.Path.of(args[0]), output.toByteArray());
            }
        }
        try {
            PdfWriter.write(OutputStream.nullOutputStream(), 21, index -> null);
            throw new AssertionError("limit");
        } catch (IllegalArgumentException expected) {
            // The image supplier must never run for a rejected count.
        }
        try {
            PdfWriter.write(OutputStream.nullOutputStream(), 1, index -> { throw new IOException("unreadable"); });
            throw new AssertionError("source failure");
        } catch (IOException expected) {
            check("unreadable".equals(expected.getMessage()), "original failure");
        }
        System.out.println("Core checks passed");
    }

    private static void checkWideAngleCrop() {
        int size = 256;
        int[] photo = new int[size * size];
        int[] xs = {129, 209, 172, 92};
        int[] ys = {69, 93, 187, 163};
        java.awt.Polygon paper = new java.awt.Polygon(xs, ys, 4);
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                int gray = 90 + y / 4 + (paper.contains(x, y) ? 27 : 0);
                photo[y * size + x] = 0xff000000 | gray * 0x010101;
            }
        }
        float[] crop = PageGeometry.detect(photo, size, size);
        check(crop != null, "small, off-center, tilted page across shadow");
        for (int corner = 0; corner < 4; corner++) {
            check(Math.abs(crop[2 * corner] * (size - 1) - xs[corner]) < 5
                    && Math.abs(crop[2 * corner + 1] * (size - 1) - ys[corner]) < 5,
                    "wide-angle corner " + corner);
        }
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                photo[y * size + x] = y < 145 && x > 54 && x < 205 ? 0xffeeeeee : 0xff606060;
            }
        }
        check(PageGeometry.detect(photo, size, size) == null, "page with edge outside frame stays uncropped");
    }

    private static void checkBlur() {
        int size = 256;
        int[] sharp = new int[size * size];
        int[] blurry = new int[sharp.length];
        for (int y = 0; y < size; y++) {
            int line = Math.abs(y % 30 - 15);
            for (int x = 0; x < size; x++) {
                int crisp = line <= 2 ? 70 : 240;
                int soft = Math.min(240, 125 + line * 14);
                sharp[y * size + x] = 0xff000000 | crisp * 0x010101;
                blurry[y * size + x] = 0xff000000 | soft * 0x010101;
            }
        }
        check(!ImageEnhancer.isBlurry(sharp, size, size), "sharp strokes do not raise blur warning");
        check(ImageEnhancer.isBlurry(blurry, size, size), "blurred strokes raise warning");
        Arrays.fill(blurry, 0xffdddddd);
        check(!ImageEnhancer.isBlurry(blurry, size, size), "blank paper does not raise blur warning");
    }

    private static void checkTopSheet() {
        int width = 282, height = 340;
        int[] pixels = new int[width * height];
        Arrays.fill(pixels, 0xffba935b);
        for (int y = 55; y < 310; y++) {
            Arrays.fill(pixels, y * width + 65, y * width + 240, 0xffeae8ed);
        }
        for (int y = 24; y < 272; y++) {
            Arrays.fill(pixels, y * width + 54, y * width + 230, 0xfffaf9fa);
        }
        for (int x = 89; x < 213; x += 9) {
            for (int y = 263; y <= 270; y++) {
                pixels[y * width + x] = 0xff303030;
            }
            pixels[282 * width + x] = 0xff303030;
        }
        float[] crop = PageGeometry.detect(pixels, width, height);
        check(crop != null, "single image of a stack detects the top sheet");
        check(Math.abs(crop[0] * (width - 1) - 54) < 13 && Math.abs(crop[2] * (width - 1) - 229) < 13,
                "side corners follow the top sheet");
        for (int i : new int[]{5, 7}) {
            float lowerEdge = crop[i] * (height - 1);
            check(lowerEdge > 270 && lowerEdge < 282, "bottom keeps ink on top sheet and excludes lower page text");
        }
    }

    private static void checkCropRetry() {
        int size = 256;
        int[] first = new int[size * size];
        int[] next = new int[size * size];
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                int value = x >= 74 && x < 199 && y >= 48 && y < 217 ? 109 : 100;
                first[y * size + x] = 0xff000000 | value * 0x010101;
                next[y * size + x] = x >= 58 && x < 180 && y >= 42 && y < 213 ? 0xffdedede : 0xff858585;
            }
        }
        check(PageGeometry.detect(first, size, size) == null, "weak first page triggers second pass");
        float[] hint = PageGeometry.detect(next, size, size);
        check(hint != null, "later page provides an automatic guide");
        float[] recovered = PageGeometry.retry(first, size, size, List.of(hint));
        check(recovered != null && Math.abs(recovered[0] * 255 - 74) < 4
                && Math.abs(recovered[4] * 255 - 199) < 4, "first page uses its own offset edges");
        check(PageGeometry.retry(first, size, size, List.of()) == null, "weak page needs matching evidence from a guide");

        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                int value = x >= 74 && x < 199 && y >= 48 && y < 217 ? 113 : 100;
                first[y * size + x] = 0xff000000 | value * 0x010101;
            }
        }
        check(PageGeometry.retry(first, size, size, List.of()) != null, "single weak page gets an independent retry");
        for (int y = 48; y < 217; y++) {
            Arrays.fill(first, y * size + 199, (y + 1) * size, 0xff717171);
        }
        check(PageGeometry.retry(first, size, size, List.of(hint)) == null, "guide cannot invent a missing right edge");
    }

    private static void checkEnhancement() {
        int width = 320, height = 240;
        int[] photo = new int[width * height];
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int paper = (x < width / 2 ? 78 : 172) + y / 5;
                int gray = y % 17 == 0 ? paper * 36 / 100 : paper;
                photo[y * width + x] = 0xff000000 | gray * 0x010101;
            }
        }
        photo[91 * width + 48] = 0xff274982;
        ImageEnhancer.apply(width, height, new ImageEnhancer.Rows() {
            @Override public void read(int y, int[] row) { System.arraycopy(photo, y * width, row, 0, width); }
            @Override public void write(int y, int[] row) { System.arraycopy(row, 0, photo, y * width, width); }
        });
        for (int y : new int[]{18, 120, 222}) {
            int shadow = photo[y * width + 48] & 255;
            int lit = photo[y * width + 272] & 255;
            check(shadow >= 238 && lit >= 238 && Math.abs(shadow - lit) <= 6, "paper bright on both sides");
        }
        for (int x : new int[]{48, 272}) {
            check((photo[102 * width + x] & 255) < 90, "fine text stays dark");
        }
        int color = photo[91 * width + 48];
        check((color & 255) > (color >> 8 & 255) && (color >> 8 & 255) > (color >> 16 & 255),
                "color ordering stays intact");

        int paper = 225;
        int fadedInk = 178;
        Arrays.fill(photo, 0xff000000 | paper * 0x010101);
        Arrays.fill(photo, 90 * width + 30, 90 * width + 100, 0xff000000 | fadedInk * 0x010101);
        ImageEnhancer.apply(width, height, new ImageEnhancer.Rows() {
            @Override public void read(int y, int[] row) { System.arraycopy(photo, y * width, row, 0, width); }
            @Override public void write(int y, int[] row) { System.arraycopy(row, 0, photo, y * width, width); }
        });
        check((photo[89 * width + 52] & 255) - (photo[90 * width + 52] & 255) >= 76,
                "faded fine ink gains contrast against nearby paper");
    }

    private static void checkColorBoundary() {
        int width = 290, height = 384;
        int[] pixels = new int[width * height];
        Arrays.fill(pixels, 0xffffee99);
        int[] xs = {61, 255, 241, 38};
        int[] ys = {55, 79, 350, 345};
        java.awt.Polygon paper = new java.awt.Polygon(xs, ys, 4);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if (paper.contains(x, y)) pixels[y * width + x] = 0xffd6eeff;
            }
        }
        float[] crop = PageGeometry.detect(pixels, width, height);
        check(crop != null, "tinted page against wood with similar luminance");
        for (int i = 0; i < 4; i++) {
            check(Math.abs(crop[i * 2] * (width - 1) - xs[i]) < 9
                    && Math.abs(crop[i * 2 + 1] * (height - 1) - ys[i]) < 9, "color boundary corner " + i);
        }
    }
}

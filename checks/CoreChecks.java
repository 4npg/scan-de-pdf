package vn.scan.de;

import java.awt.image.BufferedImage;
import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import javax.imageio.ImageIO;

public final class CoreChecks {
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    public static void main(String[] args) throws IOException {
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
}

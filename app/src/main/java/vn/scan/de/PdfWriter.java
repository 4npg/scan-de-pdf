package vn.scan.de;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

final class PdfWriter {
    static final int MAX_PAGES = 20;
    static final double A4_WIDTH = 595.2756;
    static final double A4_HEIGHT = 841.8898;

    record Image(int width, int height, byte[] jpeg) {}
    record Fit(double x, double y, double width, double height) {}

    static Fit fitA4(int width, int height) {
        double scale = Math.min(A4_WIDTH / width, A4_HEIGHT / height);
        double fittedWidth = scale * width;
        double fittedHeight = scale * height;
        return new Fit((A4_WIDTH - fittedWidth) / 2, (A4_HEIGHT - fittedHeight) / 2,
                fittedWidth, fittedHeight);
    }

    interface Source {
        Image load(int index) throws IOException;
    }

    static void write(OutputStream output, int count, Source source) throws IOException {
        if (count < 1 || count > MAX_PAGES) throw new IllegalArgumentException("Invalid page count");
        PdfWriter pdf = new PdfWriter(output, 2 + count * 3);
        pdf.text("%PDF-1.4\n%âãÏÓ\n");
        pdf.object(1, "<< /Type /Catalog /Pages 2 0 R >>\n");
        StringBuilder pages = new StringBuilder("<< /Type /Pages /Count ").append(count).append(" /Kids [");
        for (int i = 0; i < count; i++) pages.append(3 + i * 3).append(" 0 R ");
        pdf.object(2, pages.append("] >>\n").toString());
        for (int i = 0; i < count; i++) pdf.page(3 + i * 3, source.load(i));
        pdf.finish();
    }

    private final OutputStream output;
    private final long[] offsets;
    private long size;

    private PdfWriter(OutputStream output, int lastObject) {
        this.output = output;
        offsets = new long[lastObject + 1];
    }

    private void page(int number, Image image) throws IOException {
        if (image == null || image.width <= 0 || image.height <= 0 || image.jpeg.length == 0) {
            throw new IOException("Invalid PDF image");
        }
        Fit fit = fitA4(image.width, image.height);
        object(number, "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 " + A4_WIDTH + " " + A4_HEIGHT
                + "] /Resources << /XObject << /Im0 " + (number + 1) + " 0 R >> >> /Contents "
                + (number + 2) + " 0 R >>\n");
        stream(number + 1, "/Type /XObject /Subtype /Image /Width " + image.width + " /Height "
                + image.height + " /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode ",
                image.jpeg);
        String draw = String.format(Locale.ROOT, "q %.6f 0 0 %.6f %.6f %.6f cm /Im0 Do Q",
                fit.width, fit.height, fit.x, fit.y);
        stream(number + 2, "", draw.getBytes(StandardCharsets.US_ASCII));
    }

    private void finish() throws IOException {
        long reference = size;
        text("xref\n0 " + offsets.length + "\n0000000000 65535 f \n");
        for (int i = 1; i < offsets.length; i++) {
            text(String.format(Locale.ROOT, "%010d 00000 n \n", offsets[i]));
        }
        text("trailer\n<< /Size " + offsets.length + " /Root 1 0 R >>\nstartxref\n" + reference + "\n%%EOF\n");
    }

    private void object(int number, String body) throws IOException {
        start(number);
        text(body + "endobj\n");
    }

    private void stream(int number, String attributes, byte[] contents) throws IOException {
        start(number);
        text("<< " + attributes + "/Length " + contents.length + " >>\nstream\n");
        bytes(contents);
        text("\nendstream\nendobj\n");
    }

    private void start(int number) throws IOException {
        offsets[number] = size;
        text(number + " 0 obj\n");
    }

    private void text(String value) throws IOException {
        bytes(value.getBytes(StandardCharsets.ISO_8859_1));
    }

    private void bytes(byte[] value) throws IOException {
        output.write(value);
        size += value.length;
    }
}

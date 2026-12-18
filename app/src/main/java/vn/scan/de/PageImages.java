package vn.scan.de;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorSpace;
import android.graphics.ImageDecoder;
import android.graphics.Matrix;
import android.graphics.Paint;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;

final class PageImages {
    static Bitmap decode(File file, int limit) throws IOException {
        return ImageDecoder.decodeBitmap(ImageDecoder.createSource(file), (decoder, info, source) -> {
            decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
            decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB));
            int width = info.getSize().getWidth();
            int height = info.getSize().getHeight();
            float scale = Math.min(1f, (float) limit / Math.max(width, height));
            decoder.setTargetSize(Math.max(1, Math.round(width * scale)), Math.max(1, Math.round(height * scale)));
        });
    }

    record Analysis(float[] corners, boolean blurry) {}

    static Analysis analyze(File file) throws IOException {
        return analyze(file, null);
    }

    static Analysis retryCrop(File file, List<float[]> hints) throws IOException {
        return analyze(file, hints);
    }

    private static Analysis analyze(File file, List<float[]> hints) throws IOException {
        Bitmap image = decode(file, 960);
        Bitmap sample = image;
        Bitmap paper = image;
        try {
            float scale = Math.min(1f, 384f / Math.max(image.getWidth(), image.getHeight()));
            sample = Bitmap.createScaledBitmap(image, Math.max(1, Math.round(image.getWidth() * scale)),
                    Math.max(1, Math.round(image.getHeight() * scale)), true);
            int[] preview = pixels(sample);
            int width = sample.getWidth();
            int height = sample.getHeight();
            float[] corners = hints == null ? PageGeometry.detect(preview, width, height)
                    : PageGeometry.retry(preview, width, height, hints);
            if (hints != null && corners == null) return null;
            if (corners != null) paper = render(image, corners, 0, false);
            return new Analysis(corners == null ? PageGeometry.full() : corners,
                    ImageEnhancer.isBlurry(pixels(paper), paper.getWidth(), paper.getHeight()));
        } finally {
            if (paper != image) paper.recycle();
            if (sample != image) sample.recycle();
            image.recycle();
        }
    }

    private static int[] pixels(Bitmap image) {
        int width = image.getWidth();
        int height = image.getHeight();
        int[] pixels = new int[width * height];
        image.getPixels(pixels, 0, width, 0, 0, width, height);
        return pixels;
    }

    static PdfWriter.Image pdfImage(File file, Draft.Page page) throws IOException {
        Bitmap original = decode(file, 3200);
        Bitmap corrected = original;
        try {
            corrected = render(original, page.corners(), page.rotation(), page.enhanced());
            ByteArrayOutputStream jpeg = new ByteArrayOutputStream();
            if (!corrected.compress(Bitmap.CompressFormat.JPEG, 96, jpeg)) throw new IOException("JPEG");
            return new PdfWriter.Image(corrected.getWidth(), corrected.getHeight(), jpeg.toByteArray());
        } finally {
            if (corrected != original) corrected.recycle();
            original.recycle();
        }
    }

    static Bitmap render(Bitmap original, float[] corners, int rotation, boolean enhanced) {
        if (!enhanced && rotation == 0 && !original.hasAlpha() && Arrays.equals(corners, PageGeometry.full())) {
            return original;
        }
        float[] source = corners.clone();
        for (int i = 0; i < 8; i += 2) {
            source[i] *= original.getWidth();
            source[i + 1] *= original.getHeight();
        }
        int width = Math.max(1, Math.round((distance(source, 0, 2) + distance(source, 6, 4)) / 2));
        int height = Math.max(1, Math.round((distance(source, 0, 6) + distance(source, 2, 4)) / 2));
        int turns = rotation / 90;
        int outWidth = turns % 2 == 0 ? width : height;
        int outHeight = turns % 2 == 0 ? height : width;
        float[] outline = {0, 0, outWidth, 0, outWidth, outHeight, 0, outHeight};
        float[] target = new float[8];
        for (int i = 0; i < 8; i++) target[i] = outline[(i + turns * 2) % 8];
        Matrix transform = new Matrix();
        transform.setPolyToPoly(source, 0, target, 0, 4);
        Bitmap result = Bitmap.createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888);
        result.eraseColor(Color.WHITE);
        new Canvas(result).drawBitmap(original, transform, new Paint(Paint.FILTER_BITMAP_FLAG));
        if (enhanced) {
            ImageEnhancer.apply(outWidth, outHeight, new ImageEnhancer.Rows() {
                @Override public void read(int y, int[] row) {
                    result.getPixels(row, 0, outWidth, 0, y, outWidth, 1);
                }
                @Override public void write(int y, int[] row) {
                    result.setPixels(row, 0, outWidth, 0, y, outWidth, 1);
                }
            });
        }
        return result;
    }

    private static float distance(float[] points, int a, int b) {
        return (float) Math.hypot(points[a] - points[b], points[a + 1] - points[b + 1]);
    }
}

package vn.scan.de;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;

final class PagePreview extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF bounds = new RectF();
    private final RectF imageBounds = new RectF();
    private final Path crop = new Path();
    private final Path mask = new Path();
    private final ScaleGestureDetector pinch;
    private Bitmap bitmap;
    private float[] corners;
    private boolean paper;
    private PdfWriter.Fit paperFit;
    private int handle = -1;
    private float zoom = 1, offsetX, offsetY, lastX, lastY;
    private float downX, downY;
    private boolean pageSwipe;
    private java.util.function.IntConsumer pageChange;

    void onPageSwipe(java.util.function.IntConsumer pageChange) {
        this.pageChange = pageChange;
    }

    PagePreview(Context context) {
        super(context);
        setBackgroundColor(0xffd8e1d8);
        pinch = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScale(ScaleGestureDetector gesture) {
                float next = Math.max(1, Math.min(6, zoom * gesture.getScaleFactor()));
                float change = next / zoom;
                offsetX = gesture.getFocusX() - getWidth() / 2f
                        + (getWidth() / 2f + offsetX - gesture.getFocusX()) * change;
                offsetY = gesture.getFocusY() - getHeight() / 2f
                        + (getHeight() / 2f + offsetY - gesture.getFocusY()) * change;
                zoom = next;
                clampOffset();
                invalidate();
                return true;
            }
        });
    }

    void display(Bitmap bitmap, float[] editableCorners) {
        display(bitmap, editableCorners, false);
    }

    void display(Bitmap bitmap, float[] editableCorners, boolean paper) {
        this.bitmap = bitmap;
        corners = editableCorners;
        this.paper = paper && bitmap != null && corners == null;
        paperFit = this.paper ? PdfWriter.fitA4(bitmap.getWidth(), bitmap.getHeight()) : null;
        zoom = 1;
        offsetX = 0;
        offsetY = 0;
        setContentDescription(this.paper ? "Trang A4. Chụm hai ngón để phóng to."
                : corners == null ? "Ảnh xem trước. Chụm hai ngón để phóng to."
                : "Khung cắt. Kéo bốn góc để chỉnh mép giấy.");
        invalidate();
    }

    private void fitBounds() {
        float margin = corners != null ? Ui.dp(getContext(), 22) : paper ? Ui.dp(getContext(), 16) : 0;
        float width = paper ? (float) PdfWriter.A4_WIDTH : bitmap.getWidth();
        float height = paper ? (float) PdfWriter.A4_HEIGHT : bitmap.getHeight();
        float fit = Math.max(0, Math.min((getWidth() - 2 * margin) / width, (getHeight() - 2 * margin) / height));
        float halfWidth = fit * width * zoom / 2;
        float halfHeight = fit * height * zoom / 2;
        bounds.set(getWidth() / 2f + offsetX - halfWidth, getHeight() / 2f + offsetY - halfHeight,
                getWidth() / 2f + offsetX + halfWidth, getHeight() / 2f + offsetY + halfHeight);
    }

    private void clampOffset() {
        fitBounds();
        float maxX = Math.max(0, (bounds.width() - getWidth()) / 2);
        float maxY = Math.max(0, (bounds.height() - getHeight()) / 2);
        offsetX = Math.min(maxX, Math.max(-maxX, offsetX));
        offsetY = Math.min(maxY, Math.max(-maxY, offsetY));
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (bitmap == null) return;
        fitBounds();
        paint.setColor(Color.WHITE);
        if (paper) {
            canvas.drawRect(bounds, paint);
            double scale = bounds.width() / PdfWriter.A4_WIDTH;
            float left = bounds.left + (float) (paperFit.x() * scale);
            float top = bounds.top + (float) (paperFit.y() * scale);
            imageBounds.set(left, top, left + (float) (paperFit.width() * scale),
                    top + (float) (paperFit.height() * scale));
            canvas.drawBitmap(bitmap, null, imageBounds, paint);
        } else {
            canvas.drawBitmap(bitmap, null, bounds, paint);
        }
        if (corners == null) return;
        crop.reset();
        for (int i = 0; i < 8; i += 2) {
            float x = x(i);
            float y = y(i);
            if (i == 0) crop.moveTo(x, y); else crop.lineTo(x, y);
        }
        crop.close();
        mask.reset();
        mask.setFillType(Path.FillType.EVEN_ODD);
        mask.addRect(bounds, Path.Direction.CW);
        mask.addPath(crop);
        paint.setColor(0x850e2117);
        canvas.drawPath(mask, paint);
        paint.setStrokeWidth(Ui.dp(getContext(), 2));
        paint.setColor(0xff98ffc9);
        paint.setStyle(Paint.Style.STROKE);
        canvas.drawPath(crop, paint);
        paint.setStyle(Paint.Style.FILL);
        float radius = Ui.dp(getContext(), 9);
        for (int i = 0; i < 8; i += 2) {
            paint.setColor(Ui.GREEN);
            canvas.drawCircle(x(i), y(i), radius, paint);
            paint.setColor(Color.WHITE);
            canvas.drawCircle(x(i), y(i), radius / 2, paint);
        }
    }

    private float x(int i) { return bounds.left + corners[i] * bounds.width(); }
    private float y(int i) { return bounds.top + corners[i + 1] * bounds.height(); }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (bitmap == null) return false;
        float x = event.getX();
        float y = event.getY();
        if (corners == null) {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                downX = x;
                downY = y;
                pageSwipe = zoom == 1 && pageChange != null;
            }
            if (event.getPointerCount() > 1) pageSwipe = false;
            pinch.onTouchEvent(event);
            if (event.getActionMasked() == MotionEvent.ACTION_MOVE && event.getPointerCount() == 1 && !pinch.isInProgress()) {
                offsetX += x - lastX;
                offsetY += y - lastY;
                clampOffset();
                invalidate();
            }
            if (event.getActionMasked() == MotionEvent.ACTION_UP && pageSwipe) {
                int direction = PageGeometry.swipe(x - downX, y - downY, Ui.dp(getContext(), 64));
                if (direction != 0) pageChange.accept(direction);
            }
        } else if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            double distance = Ui.dp(getContext(), 36);
            handle = -1;
            for (int i = 0; i < 8; i += 2) {
                double delta = Math.hypot(x - x(i), y - y(i));
                if (delta < distance) {
                    handle = i;
                    distance = delta;
                }
            }
        } else if (event.getActionMasked() == MotionEvent.ACTION_MOVE && handle >= 0) {
            float[] candidate = corners.clone();
            candidate[handle] = Math.min(1, Math.max(0, (x - bounds.left) / bounds.width()));
            candidate[handle + 1] = Math.min(1, Math.max(0, (y - bounds.top) / bounds.height()));
            if (PageGeometry.valid(candidate)) {
                System.arraycopy(candidate, 0, corners, 0, corners.length);
                invalidate();
            }
        }
        lastX = x;
        lastY = y;
        if (event.getActionMasked() == MotionEvent.ACTION_UP) performClick();
        return true;
    }

    @Override public boolean performClick() {
        super.performClick();
        return true;
    }
}

package vn.scan.de;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.hardware.Camera;
import android.os.Bundle;
import android.view.Gravity;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@SuppressWarnings("deprecation")
public final class CaptureActivity extends Activity implements SurfaceHolder.Callback {
    static final String LIMIT = "limit";
    static final String IMAGES = "images";
    private final ArrayList<String> images = new ArrayList<>();
    private Camera camera;
    private SurfaceView surface;
    private FrameLayout preview;
    private Button shutter;
    private TextView counter;
    private boolean taking;
    private int limit;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        limit = Math.max(1, Math.min(PdfWriter.MAX_PAGES, getIntent().getIntExtra(LIMIT, 1)));
        if (state != null && state.getStringArrayList(IMAGES) != null) images.addAll(state.getStringArrayList(IMAGES));
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            finish();
            return;
        }
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xff14231c);
        Ui.insets(root);
        counter = new TextView(this);
        counter.setTextColor(Color.WHITE);
        counter.setTextSize(18);
        counter.setGravity(Gravity.CENTER);
        root.addView(counter, new LinearLayout.LayoutParams(-1, Ui.dp(this, 55)));
        preview = new FrameLayout(this);
        root.addView(preview, new LinearLayout.LayoutParams(-1, 0, 1));
        surface = new SurfaceView(this);
        preview.addView(surface, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        surface.getHolder().addCallback(this);
        LinearLayout actions = new LinearLayout(this);
        shutter = Ui.button(this, "Chụp", true);
        shutter.setOnClickListener(view -> take());
        actions.addView(shutter, new LinearLayout.LayoutParams(0, Ui.dp(this, 56), 1));
        Button done = Ui.button(this, "Xong", false);
        done.setOnClickListener(view -> finishCapture());
        actions.addView(done, new LinearLayout.LayoutParams(0, Ui.dp(this, 56), 1));
        root.addView(actions, new LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(root);
        update();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        state.putStringArrayList(IMAGES, new ArrayList<>(images));
        super.onSaveInstanceState(state);
    }

    @Override protected void onResume() {
        super.onResume();
        if (surface != null && surface.getHolder().getSurface().isValid()) start(surface.getHolder());
    }

    @Override protected void onPause() {
        release();
        super.onPause();
    }

    @Override public void onBackPressed() { finishCapture(); }
    @Override public void surfaceCreated(SurfaceHolder holder) { start(holder); }
    @Override public void surfaceDestroyed(SurfaceHolder holder) { release(); }
    @Override public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {}

    private void start(SurfaceHolder holder) {
        if (camera != null || isFinishing()) return;
        try {
            int selected = -1;
            Camera.CameraInfo info = new Camera.CameraInfo();
            for (int i = 0; i < Camera.getNumberOfCameras(); i++) {
                Camera.getCameraInfo(i, info);
                if (selected < 0) selected = i;
                if (info.facing == Camera.CameraInfo.CAMERA_FACING_BACK) {
                    selected = i;
                    break;
                }
            }
            if (selected < 0) throw new IOException("Camera");
            Camera.getCameraInfo(selected, info);
            camera = Camera.open(selected);
            Camera.Parameters settings = camera.getParameters();
            Camera.Size photo = settings.getPictureSize();
            for (Camera.Size size : settings.getSupportedPictureSizes()) {
                if ((long) size.width * size.height > (long) photo.width * photo.height) photo = size;
            }
            settings.setPictureSize(photo.width, photo.height);
            Camera.Size best = settings.getPreviewSize();
            double bestScore = Double.MAX_VALUE;
            double ratio = (double) photo.width / photo.height;
            for (Camera.Size size : settings.getSupportedPreviewSizes()) {
                double score = 4 * Math.abs((double) size.width / size.height - ratio)
                        + Math.abs(size.width - 1280) / 4000.0;
                if (score < bestScore) {
                    bestScore = score;
                    best = size;
                }
            }
            settings.setPreviewSize(best.width, best.height);
            settings.setJpegQuality(96);
            settings.setRotation(info.orientation);
            List<String> modes = settings.getSupportedFocusModes();
            if (modes != null && modes.contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE)) {
                settings.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE);
            }
            camera.setParameters(settings);
            boolean front = info.facing == Camera.CameraInfo.CAMERA_FACING_FRONT;
            camera.setDisplayOrientation(front ? (360 - info.orientation) % 360 : info.orientation);
            int rotated = info.orientation % 180;
            int pictureWidth = rotated == 90 ? best.height : best.width;
            int pictureHeight = rotated == 90 ? best.width : best.height;
            preview.post(() -> {
                float scale = Math.min((float) preview.getWidth() / pictureWidth, (float) preview.getHeight() / pictureHeight);
                if (scale > 0) surface.setLayoutParams(new FrameLayout.LayoutParams(
                        Math.round(pictureWidth * scale), Math.round(pictureHeight * scale), Gravity.CENTER));
            });
            camera.setPreviewDisplay(holder);
            camera.startPreview();
        } catch (IOException | RuntimeException failure) {
            release();
            Toast.makeText(this, "Không mở được camera", Toast.LENGTH_LONG).show();
            finishCapture();
        }
        update();
    }

    private void take() {
        if (camera == null || taking || images.size() >= limit) return;
        taking = true;
        update();
        try {
            camera.takePicture(null, null, (data, source) -> {
                String name = UUID.randomUUID() + ".jpg";
                File file = new File(getCacheDir(), name);
                try (FileOutputStream output = new FileOutputStream(file)) {
                    if (data == null || data.length == 0) throw new IOException("Capture");
                    output.write(data);
                } catch (IOException error) {
                    file.delete();
                    name = null;
                    Toast.makeText(this, "Không lưu được ảnh. Hãy chụp lại.", Toast.LENGTH_LONG).show();
                }
                if (name != null) images.add(name);
                taking = false;
                if (images.size() >= limit) {
                    finishCapture();
                } else if (camera == source) {
                    try {
                        source.startPreview();
                    } catch (RuntimeException failure) {
                        finishCapture();
                    }
                }
                update();
            });
        } catch (RuntimeException failure) {
            taking = false;
            Toast.makeText(this, "Không chụp được ảnh", Toast.LENGTH_SHORT).show();
            finishCapture();
        }
    }

    private void update() {
        if (counter != null) counter.setText("Đã chụp " + images.size() + " / " + limit + " ảnh");
        if (shutter != null) shutter.setEnabled(camera != null && !taking && images.size() < limit);
    }

    private void release() {
        if (camera != null) {
            camera.release();
            camera = null;
        }
        taking = false;
        update();
    }

    private void finishCapture() {
        if (taking) return;
        if (!images.isEmpty()) setResult(RESULT_OK, new Intent().putStringArrayListExtra(IMAGES, images));
        finish();
    }
}

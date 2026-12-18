package vn.scan.de;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.Bundle;
import android.os.Build;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.view.DragEvent;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@SuppressWarnings("deprecation")
public final class MainActivity extends Activity {
    private static final int IMPORT = 1, CAMERA = 2, SAVE = 3, CAMERA_PERMISSION = 4;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Map<String, Thumbnail> thumbnails = new HashMap<>();
    private Draft draft;
    private List<Draft.Page> pages = new ArrayList<>();
    private int replacement = -1;
    private boolean busy, draftUnavailable;
    private File pendingSave;
    private List<Uri> stagedCapture;
    private int stagedReplacement;
    private String status = "";
    private LinearLayout list;
    private ScrollView scroll;
    private Dialog previewDialog;

    private record Thumbnail(Draft.Page page, Bitmap image) {}

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        draft = new Draft(this);
        if (state != null) {
            replacement = state.getInt("replacement", -1);
            String pending = state.getString("pending");
            if (pending != null) pendingSave = new File(ExportProvider.directory(this), pending);
            ArrayList<String> staged = state.getStringArrayList("stagedCapture");
            if (staged != null) {
                List<Uri> recovered = new ArrayList<>();
                for (String name : staged) {
                    Uri uri = Uri.parse(name);
                    if (uri.getPath() != null && new File(uri.getPath()).isFile()) recovered.add(uri);
                }
                if (!recovered.isEmpty()) {
                    stagedCapture = recovered;
                    stagedReplacement = state.getInt("stagedReplacement", -1);
                }
            }
        }
        try {
            pages = draft.read();
        } catch (IOException failed) {
            draftUnavailable = true;
            status = "Không đọc được bản nháp. Ảnh vẫn được giữ trên thiết bị.";
        }
        File[] exports = ExportProvider.directory(this).listFiles();
        if (exports != null) {
            long cutoff = System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000;
            for (File file : exports) if (file.lastModified() < cutoff && !file.equals(pendingSave)) file.delete();
        }
        show();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        state.putInt("replacement", replacement);
        if (pendingSave != null) state.putString("pending", pendingSave.getName());
        if (stagedCapture != null) {
            ArrayList<String> staged = new ArrayList<>();
            for (Uri uri : stagedCapture) staged.add(uri.toString());
            state.putStringArrayList("stagedCapture", staged);
            state.putInt("stagedReplacement", stagedReplacement);
        }
        super.onSaveInstanceState(state);
    }

    @Override public void onBackPressed() {
        if (!busy && stagedCapture == null) super.onBackPressed();
    }

    @Override protected void onDestroy() {
        if (previewDialog != null) previewDialog.dismiss();
        worker.shutdown();
        super.onDestroy();
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private int dp(int value) { return Ui.dp(this, value); }

    private void show() {
        if (isDestroyed() || isFinishing()) return;
        int scrollY = scroll == null ? 0 : scroll.getScrollY();
        LinearLayout root = column();
        root.setBackgroundColor(Ui.BG);
        Ui.insets(root);
        LinearLayout content = column();
        content.setPadding(dp(20), dp(16), dp(20), dp(12));
        root.addView(content, new LinearLayout.LayoutParams(-1, -1));

        boolean canAdd = !busy && stagedCapture == null && !draftUnavailable && pages.size() < PdfWriter.MAX_PAGES;
        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout headings = column();
        TextView title = Ui.text(this, "Quét Đề PDF", 32, Ui.INK, true);
        title.setTypeface(android.graphics.Typeface.create("serif", android.graphics.Typeface.BOLD));
        headings.addView(title);
        TextView count = Ui.text(this, pages.size() + " / " + PdfWriter.MAX_PAGES + " trang · A4 dọc", 14, Ui.MUTED, false);
        headings.addView(count);
        header.addView(headings, new LinearLayout.LayoutParams(0, -2, 1));
        if (Build.VERSION.SDK_INT >= 33) {
            Button files = Ui.button(this, "Từ tệp", false);
            files.setEnabled(canAdd);
            files.setOnClickListener(view -> pickFiles(-1));
            header.addView(files, new LinearLayout.LayoutParams(dp(74), dp(48)));
        }
        content.addView(header);

        LinearLayout sources = new LinearLayout(this);
        action(sources, "Chọn nhiều ảnh", true, canAdd, () -> pick(-1));
        action(sources, "Chụp ảnh", false, canAdd, () -> capture(-1));
        sources.setPadding(0, dp(14), 0, 0);
        content.addView(sources);
        if (!busy && stagedCapture != null) {
            LinearLayout retry = new LinearLayout(this);
            action(retry, "Thử lưu ảnh chụp", true, true, () -> importPages(stagedCapture, stagedReplacement, true));
            action(retry, "Bỏ ảnh chụp", false, true, () -> new AlertDialog.Builder(this)
                    .setTitle("Bỏ ảnh vừa chụp?")
                    .setNegativeButton("Hủy", null)
                    .setPositiveButton("Bỏ ảnh", (dialog, which) -> {
                        for (Uri uri : stagedCapture) new File(uri.getPath()).delete();
                        stagedCapture = null;
                        status = "";
                        show();
                    }).show());
            content.addView(retry);
        }
        if (!status.isEmpty()) {
            TextView message = Ui.text(this, status, 14, Ui.MUTED, false);
            message.setPadding(0, dp(10), 0, 0);
            message.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            content.addView(message);
        }

        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        list = column();
        list.setPadding(0, dp(14), 0, dp(8));
        scroll.addView(list);
        content.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        if (pages.isEmpty()) {
            LinearLayout empty = column();
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(22), dp(20), dp(22), dp(20));
            empty.setBackground(Ui.shape(this, Ui.SOFT, 24));
            ImageView icon = new ImageView(this);
            icon.setImageResource(vn.scan.de.R.drawable.ic_scan);
            empty.addView(icon, new LinearLayout.LayoutParams(dp(48), dp(48)));
            TextView heading = Ui.text(this, "Bộ đề trống", 22, Ui.INK, true);
            heading.setPadding(0, dp(16), 0, dp(4));
            empty.addView(heading);
            TextView hint = Ui.text(this, Build.VERSION.SDK_INT >= 33 ? "Chọn cả bộ ảnh một lần để bắt đầu."
                    : "Trong trình chọn tệp, nhấn giữ ảnh đầu tiên để chọn thêm ảnh.", 15, Ui.MUTED, false);
            hint.setGravity(Gravity.CENTER);
            empty.addView(hint);
            list.addView(empty, new LinearLayout.LayoutParams(-1, -1));
        }
        if (!pages.isEmpty()) {
            LinearLayout listHeader = new LinearLayout(this);
            listHeader.setGravity(Gravity.CENTER_VERTICAL);
            TextView section = Ui.text(this, "Các trang", 18, Ui.INK, true);
            listHeader.addView(section, new LinearLayout.LayoutParams(0, -2, 1));
            boolean allEnhanced = pages.stream().allMatch(Draft.Page::enhanced);
            Button enhance = Ui.button(this, allEnhanced ? "Tắt làm rõ" : "Làm rõ cả bộ", false);
            enhance.setEnabled(!busy && stagedCapture == null);
            enhance.setOnClickListener(view -> {
                List<Draft.Page> next = new ArrayList<>(pages.size());
                for (Draft.Page page : pages) {
                    next.add(new Draft.Page(page.id(), page.corners(), page.rotation(), !allEnhanced, page.blurry()));
                }
                commit(next, allEnhanced ? "Đã tắt làm rõ cho cả bộ." : "Đã bật làm rõ cho cả bộ.");
            });
            listHeader.addView(enhance, new LinearLayout.LayoutParams(dp(110), dp(48)));
            Button clear = Ui.button(this, "Xóa bộ đề", false);
            clear.setEnabled(!busy && stagedCapture == null);
            clear.setOnClickListener(view -> confirmClear());
            listHeader.addView(clear, new LinearLayout.LayoutParams(dp(100), dp(48)));
            LinearLayout.LayoutParams listHeaderSize = new LinearLayout.LayoutParams(-1, -2);
            listHeaderSize.bottomMargin = dp(10);
            list.addView(listHeader, listHeaderSize);
            int columns = getResources().getConfiguration().screenWidthDp >= 600 ? 3 : 2;
            GridLayout grid = new GridLayout(this);
            grid.setColumnCount(columns);
            list.addView(grid);
            for (int i = 0; i < pages.size(); i++) addTile(grid, i, columns);
            for (int i = pages.size(); i % columns != 0; i++) {
                grid.addView(new View(this), tileSize(i, columns));
            }
        }
        if (scrollY > 0) {
            ScrollView current = scroll;
            current.post(() -> current.scrollTo(0, scrollY));
        }

        LinearLayout bottom = new LinearLayout(this);
        action(bottom, "Xem đề A4", false, !busy && !pages.isEmpty(), this::previewDraft);
        action(bottom, "Xuất PDF", true, !busy && !pages.isEmpty(), this::export);
        content.addView(bottom);
        setContentView(root);
    }

    private Button action(LinearLayout row, String label, boolean primary, boolean enabled, Runnable task) {
        Button button = Ui.button(this, label, primary);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(48), 1);
        if (row.getChildCount() > 0) params.setMarginStart(dp(8));
        button.setEnabled(enabled);
        if (!enabled) button.setAlpha(.45f);
        button.setOnClickListener(view -> task.run());
        row.addView(button, params);
        return button;
    }

    private GridLayout.LayoutParams tileSize(int index, int columns) {
        GridLayout.LayoutParams size = new GridLayout.LayoutParams(GridLayout.spec(index / columns),
                GridLayout.spec(index % columns, 1f));
        size.width = 0;
        size.height = dp(198);
        size.setMargins(dp(4), 0, dp(4), dp(8));
        return size;
    }

    private void addTile(GridLayout grid, int index, int columns) {
        Draft.Page page = pages.get(index);
        LinearLayout row = column();
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(8), dp(8), dp(8), dp(4));
        row.setBackground(Ui.shape(this, Ui.WHITE, 16));
        grid.addView(row, tileSize(index, columns));
        ImageView thumbnail = new ImageView(this);
        thumbnail.setScaleType(ImageView.ScaleType.FIT_CENTER);
        android.graphics.drawable.GradientDrawable paper = Ui.shape(this, Ui.WHITE, 2);
        paper.setStroke(dp(1), Ui.SOFT);
        thumbnail.setBackground(paper);
        LinearLayout.LayoutParams paperSize = new LinearLayout.LayoutParams(dp(96), dp(136));
        paperSize.gravity = Gravity.CENTER_HORIZONTAL;
        row.addView(thumbnail, paperSize);
        Thumbnail cached = thumbnails.get(page.id());
        if (cached != null && cached.page == page) {
            thumbnail.setImageBitmap(cached.image);
        } else {
            worker.execute(() -> {
                try {
                    Bitmap original = PageImages.decode(draft.file(page.id()), 180);
                    Bitmap image = PageImages.render(original, page.corners(), page.rotation(), page.enhanced());
                    if (original != image) original.recycle();
                    runOnUiThread(() -> {
                        if (pages.contains(page)) {
                            thumbnails.put(page.id(), new Thumbnail(page, image));
                            thumbnail.setImageBitmap(image);
                        }
                    });
                } catch (IOException | RuntimeException error) {
                    runOnUiThread(() -> thumbnail.setImageResource(android.R.drawable.ic_dialog_alert));
                }
            });
        }
        TextView label = Ui.text(this, "Trang " + (index + 1), 17, Ui.INK, true);
        label.setPadding(dp(4), 0, dp(4), 0);
        LinearLayout controls = new LinearLayout(this);
        controls.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(controls, new LinearLayout.LayoutParams(-1, dp(48)));
        controls.addView(label, new LinearLayout.LayoutParams(0, -2, 1));
        Button grip = Ui.button(this, "↕", false);
        grip.setContentDescription("Đổi thứ tự trang " + (index + 1));
        controls.addView(grip, new LinearLayout.LayoutParams(dp(48), dp(48)));
        if (busy || stagedCapture != null) return;
        row.setOnClickListener(view -> previewDraft(index));
        grip.setOnClickListener(view -> new AlertDialog.Builder(this).setTitle("Di chuyển trang " + (index + 1))
                .setSingleChoiceItems(pageNumbers(), index, (dialog, target) -> {
                    dialog.dismiss();
                    move(index, target);
                }).show());
        grip.setOnLongClickListener(view -> view.startDragAndDrop(
                ClipData.newPlainText("Trang PDF", ""), new View.DragShadowBuilder(row), index, 0));
        row.setOnDragListener((view, event) -> {
            if (!(event.getLocalState() instanceof Integer)) return false;
            switch (event.getAction()) {
                case DragEvent.ACTION_DRAG_ENTERED -> row.setBackground(Ui.shape(this, Ui.SOFT, 16));
                case DragEvent.ACTION_DRAG_EXITED, DragEvent.ACTION_DRAG_ENDED ->
                        row.setBackground(Ui.shape(this, Ui.WHITE, 16));
                case DragEvent.ACTION_DROP -> move((Integer) event.getLocalState(), index);
                default -> { }
            }
            return true;
        });
    }

    private String[] pageNumbers() {
        String[] positions = new String[pages.size()];
        for (int i = 0; i < positions.length; i++) positions[i] = "Vị trí " + (i + 1);
        return positions;
    }

    private void move(int from, int to) {
        if (from == to || busy) return;
        List<Draft.Page> next = new ArrayList<>(pages);
        next.add(to, next.remove(from));
        commit(next, "");
    }

    private boolean commit(List<Draft.Page> next, String message) {
        try {
            draft.write(next);
        } catch (IOException error) {
            status = "Không lưu được thay đổi. Bộ đề trước đó vẫn còn.";
            show();
            return false;
        }
        List<Draft.Page> old = pages;
        pages = next;
        for (Draft.Page page : old) {
            if (next.stream().noneMatch(current -> current.id().equals(page.id()))) {
                thumbnails.remove(page.id());
                draft.file(page.id()).delete();
            }
        }
        status = message;
        show();
        return true;
    }

    private void confirmClear() {
        new AlertDialog.Builder(this).setTitle("Xóa bộ đề đang làm?")
                .setMessage("Các trang trong bản nháp sẽ bị xóa.")
                .setNegativeButton("Hủy", null).setPositiveButton("Xóa", (dialog, which) -> commit(new ArrayList<>(), ""))
                .show();
    }

    private void pick(int page) {
        replacement = page;
        if (Build.VERSION.SDK_INT >= 33) {
            Intent photos = new Intent(MediaStore.ACTION_PICK_IMAGES).setType("image/*");
            int available = PdfWriter.MAX_PAGES - pages.size();
            if (page < 0 && available > 1) {
                photos.putExtra(MediaStore.EXTRA_PICK_IMAGES_MAX,
                        Math.min(available, MediaStore.getPickImagesMaxLimit()));
            }
            try {
                startActivityForResult(photos, IMPORT);
                return;
            } catch (ActivityNotFoundException ignored) {
                // Devices without Photo Picker can use the system file chooser.
            }
        }
        pickFiles(page);
    }

    private void pickFiles(int page) {
        replacement = page;
        Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*")
                .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_ALLOW_MULTIPLE, page < 0);
        launch(picker, IMPORT);
    }

    private void capture(int page) {
        replacement = page;
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.CAMERA}, CAMERA_PERMISSION);
        } else {
            launchCapture();
        }
    }

    private void launchCapture() {
        launch(new Intent(this, CaptureActivity.class).putExtra(CaptureActivity.LIMIT,
                replacement >= 0 ? 1 : PdfWriter.MAX_PAGES - pages.size()), CAMERA);
    }

    private void launch(Intent intent, int request) {
        try {
            startActivityForResult(intent, request);
        } catch (ActivityNotFoundException unavailable) {
            status = "Thiết bị không có ứng dụng hỗ trợ thao tác này.";
            show();
        }
    }

    @Override public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(request, permissions, results);
        if (request != CAMERA_PERMISSION) return;
        if (results.length == 1 && results[0] == PackageManager.PERMISSION_GRANTED) {
            launchCapture();
        } else {
            status = "Hãy cấp quyền camera để chụp ảnh.";
            show();
        }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (result != RESULT_OK || data == null) return;
        if (request == SAVE && pendingSave != null && data.getData() != null) {
            save(pendingSave, data.getData());
        } else if (!busy && !draftUnavailable && (request == IMPORT || request == CAMERA)) {
            List<Uri> sources = new ArrayList<>();
            if (request == IMPORT) {
                ClipData selection = data.getClipData();
                if (selection != null) {
                    for (int i = 0; i < selection.getItemCount(); i++) sources.add(selection.getItemAt(i).getUri());
                } else if (data.getData() != null) {
                    sources.add(data.getData());
                }
            } else {
                List<String> files = data.getStringArrayListExtra(CaptureActivity.IMAGES);
                if (files != null) {
                    for (String file : files) {
                        if (file.matches("[a-f0-9-]{36}\\.jpg")) sources.add(Uri.fromFile(new File(getCacheDir(), file)));
                    }
                }
            }
            if (!sources.isEmpty()) importPages(sources, replacement, request == CAMERA);
        }
    }

    private String sourceName(Uri uri, int index) {
        if (uri == null || !"content".equals(uri.getScheme())) return "Ảnh " + (index + 1);
        try (android.database.Cursor result = getContentResolver().query(uri,
                new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (result != null && result.moveToFirst() && result.getString(0) != null) return result.getString(0);
        } catch (RuntimeException ignored) {
            // Providers may expose content without metadata.
        }
        return "Ảnh " + (index + 1);
    }

    private void importPages(List<Uri> sources, int replace, boolean capture) {
        if (replace >= pages.size()) return;
        List<Draft.Page> next = new ArrayList<>(pages);
        List<Draft.Page> added = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        int limit = replace >= 0 ? 1 : PdfWriter.MAX_PAGES - next.size();
        if (capture) {
            stagedCapture = sources;
            stagedReplacement = replace;
        }
        busy = true;
        status = "Đang đọc và căn ảnh…";
        show();
        worker.execute(() -> {
            for (int i = 0; i < sources.size(); i++) {
                Uri uri = sources.get(i);
                if (added.size() == limit) {
                    errors.add("Vượt giới hạn · " + sourceName(uri, i));
                    continue;
                }
                String id = UUID.randomUUID().toString();
                File file = draft.file(id);
                try {
                    File folder = file.getParentFile();
                    if (!folder.isDirectory() && !folder.mkdirs()) throw new IOException("Draft directory");
                    try (InputStream input = getContentResolver().openInputStream(uri)) {
                        if (input == null) throw new IOException("Image source");
                        Files.copy(input, file.toPath());
                    }
                    PageImages.Analysis analysis = PageImages.analyze(file);
                    added.add(new Draft.Page(id, analysis.corners(), 0, true, analysis.blurry()));
                } catch (IOException | RuntimeException error) {
                    file.delete();
                    errors.add("Không đọc được · " + sourceName(uri, i));
                }
            }
            if (!added.isEmpty()) {
                retryUncroppedPages(added, false);
                if (replace >= 0) next.set(replace, added.get(0)); else next.addAll(added);
            }
            runOnUiThread(() -> {
                if (isDestroyed() || isFinishing()) {
                    for (Draft.Page page : added) draft.file(page.id()).delete();
                    return;
                }
                busy = false;
                boolean saved = commit(next, added.isEmpty() ? "Chưa thêm được ảnh." : "");
                if (saved) {
                    if (capture && !added.isEmpty()) {
                        for (Uri source : sources) new File(source.getPath()).delete();
                        stagedCapture = null;
                        show();
                    }
                } else {
                    for (Draft.Page page : added) draft.file(page.id()).delete();
                }
                Runnable review = () -> {
                    if (saved && !added.isEmpty() && !isFinishing() && !isDestroyed()) {
                        previewDraft(replace >= 0 ? replace : next.size() - added.size());
                    }
                };
                if (!errors.isEmpty() && !isFinishing() && !isDestroyed()) {
                    new AlertDialog.Builder(this).setTitle("Ảnh chưa được thêm")
                            .setItems(errors.toArray(new String[0]), null).setPositiveButton("Đóng", null)
                            .setOnDismissListener(dialog -> review.run()).show();
                } else review.run();
            });
        });
    }

    private void retryUncroppedPages(List<Draft.Page> added, boolean recheck) {
        List<Draft.Page> firstPass = new ArrayList<>(added);
        for (int i = 0; i < firstPass.size(); i++) {
            Draft.Page page = firstPass.get(i);
            if (!page.needsCropReview()) continue;
            List<float[]> hints = new ArrayList<>(2);
            for (int step : new int[]{-1, 1}) {
                for (int j = i + step; j >= 0 && j < firstPass.size(); j += step) {
                    Draft.Page neighbor = firstPass.get(j);
                    if (!neighbor.needsCropReview()) {
                        hints.add(neighbor.corners());
                        break;
                    }
                }
            }
            try {
                File file = draft.file(page.id());
                PageImages.Analysis recovered = recheck ? PageImages.analyze(file) : null;
                if (recovered == null || java.util.Arrays.equals(recovered.corners(), PageGeometry.full())) {
                    recovered = PageImages.retryCrop(file, hints);
                }
                if (recovered != null) {
                    added.set(i, new Draft.Page(page.id(), recovered.corners(), page.rotation(),
                            page.enhanced(), recovered.blurry()));
                }
            } catch (IOException | RuntimeException ignored) {
                // The source already passed import. Keep its first-pass result if retry fails.
            }
        }
    }

    private void recropDraft(int firstPage) {
        List<Draft.Page> next = new ArrayList<>(pages);
        busy = true;
        status = "Đang dò lại mép giấy…";
        show();
        worker.execute(() -> {
            retryUncroppedPages(next, true);
            runOnUiThread(() -> {
                if (isDestroyed() || isFinishing()) return;
                busy = false;
                if (next.equals(pages)) {
                    status = "Chưa đủ dấu hiệu để tự cắt các trang còn lại.";
                    show();
                } else if (commit(next, "")) {
                    previewDraft(firstPage);
                }
            });
        });
    }

    private void edit(int index) {
        Draft.Page page = pages.get(index);
        busy = true;
        status = "Đang mở trang…";
        show();
        worker.execute(() -> {
            try {
                Bitmap bitmap = PageImages.decode(draft.file(page.id()), 2300);
                runOnUiThread(() -> {
                    busy = false;
                    status = "";
                    show();
                    if (!isFinishing() && !isDestroyed()) new PageEditor(this, bitmap, page, index).open();
                });
            } catch (IOException | RuntimeException error) {
                runOnUiThread(() -> {
                    busy = false;
                    status = "Không đọc được ảnh trang " + (index + 1) + ".";
                    show();
                    if (!isFinishing() && !isDestroyed()) replacementMenu(index);
                });
            }
        });
    }

    void applyEdit(int index, Draft.Page page) {
        List<Draft.Page> next = new ArrayList<>(pages);
        next.set(index, page);
        if (commit(next, "")) previewDraft(index);
    }

    void replacementMenu(int index) {
        new AlertDialog.Builder(this).setTitle("Thay ảnh trang " + (index + 1))
                .setItems(new String[]{"Chụp ảnh", "Chọn ảnh"}, (dialog, item) -> {
                    if (item == 0) capture(index); else pick(index);
                }).setNegativeButton("Hủy", null).show();
    }

    void remove(int index) {
        List<Draft.Page> next = new ArrayList<>(pages);
        next.remove(index);
        commit(next, "");
    }

    private void export() {
        List<Draft.Page> snapshot = new ArrayList<>(pages);
        busy = true;
        status = "Đang tạo PDF…";
        show();
        worker.execute(() -> {
            File folder = ExportProvider.directory(this);
            String filename = "De-thi-" + System.currentTimeMillis() + "-" + UUID.randomUUID().toString().substring(0, 8);
            File temporary = new File(folder, filename + ".part");
            File completed = new File(folder, filename + ".pdf");
            try {
                if (!folder.isDirectory() && !folder.mkdirs()) throw new IOException("Export directory");
                try (BufferedOutputStream output = new BufferedOutputStream(new FileOutputStream(temporary))) {
                    PdfWriter.write(output, snapshot.size(), index -> {
                        Draft.Page page = snapshot.get(index);
                        return PageImages.pdfImage(draft.file(page.id()), page);
                    });
                }
                if (!temporary.renameTo(completed)) throw new IOException("Finalize PDF");
                runOnUiThread(() -> {
                    busy = false;
                    status = "Đã tạo PDF · " + snapshot.size() + " trang";
                    show();
                    if (!isFinishing() && !isDestroyed()) exportMenu(completed);
                });
            } catch (IOException | RuntimeException error) {
                temporary.delete();
                runOnUiThread(() -> {
                    busy = false;
                    status = "Không xuất được PDF. Bộ đề vẫn còn để thử lại.";
                    show();
                });
            }
        });
    }

    private void exportMenu(File file) {
        new AlertDialog.Builder(this).setTitle("PDF đã sẵn sàng")
                .setItems(new String[]{"Mở PDF", "Lưu vào thiết bị", "Chia sẻ"}, (dialog, item) -> {
                    if (item == 0) previewPdf(file);
                    if (item == 1) {
                        pendingSave = file;
                        launch(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                                .setType("application/pdf").putExtra(Intent.EXTRA_TITLE, file.getName()), SAVE);
                    }
                    if (item == 2) {
                        Uri uri = Uri.parse("content://" + getPackageName() + ".pdf/" + file.getName());
                        Intent send = new Intent(Intent.ACTION_SEND).setType("application/pdf")
                                .putExtra(Intent.EXTRA_STREAM, uri)
                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        send.setClipData(ClipData.newRawUri("PDF", uri));
                        launch(Intent.createChooser(send, "Chia sẻ PDF"), 0);
                    }
                }).setNegativeButton("Đóng", null).show();
    }

    private void save(File file, Uri destination) {
        busy = true;
        status = "Đang lưu PDF…";
        show();
        worker.execute(() -> {
            String message;
            try (OutputStream stream = getContentResolver().openOutputStream(destination, "wt")) {
                if (stream == null) throw new IOException("PDF destination");
                Files.copy(file.toPath(), stream);
                stream.flush();
                message = "Đã lưu PDF.";
            } catch (IOException | RuntimeException error) {
                try {
                    DocumentsContract.deleteDocument(getContentResolver(), destination);
                } catch (IOException | RuntimeException ignored) {
                    // Some providers cannot delete incomplete output through the granted URI.
                }
                message = "Không lưu được tại vị trí đã chọn. Hãy chọn nơi khác để thử lại.";
            }
            String result = message;
            runOnUiThread(() -> {
                busy = false;
                status = result;
                show();
                if (!isFinishing() && !isDestroyed()) exportMenu(file);
            });
        });
    }

    private void previewDraft() {
        previewDraft(0);
    }

    void previewDraft(int firstPage) {
        List<Draft.Page> snapshot = new ArrayList<>(pages);
        previewPages(snapshot.size(), firstPage, true, index -> {
            Draft.Page page = snapshot.get(index);
            Bitmap original = PageImages.decode(draft.file(page.id()), 2000);
            Bitmap corrected = null;
            try {
                corrected = PageImages.render(original, page.corners(), page.rotation(), page.enhanced());
                return corrected;
            } finally {
                if (corrected != original) original.recycle();
            }
        }, this::edit, null, null, snapshot);
    }

    private void previewPdf(File file) {
        final PdfRenderer renderer;
        try {
            ParcelFileDescriptor descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
            try {
                renderer = new PdfRenderer(descriptor);
            } catch (IOException | RuntimeException error) {
                descriptor.close();
                throw error;
            }
        } catch (IOException | RuntimeException error) {
            new AlertDialog.Builder(this).setMessage("Không mở được bản xem PDF.").setPositiveButton("Đóng", null).show();
            return;
        }
        previewPages(renderer.getPageCount(), 0, false, index -> {
            synchronized (renderer) {
                try (PdfRenderer.Page page = renderer.openPage(index)) {
                    float scale = 1400f / Math.max(page.getWidth(), page.getHeight());
                    Bitmap image = Bitmap.createBitmap(Math.max(1, Math.round(page.getWidth() * scale)),
                            Math.max(1, Math.round(page.getHeight() * scale)), Bitmap.Config.ARGB_8888);
                    image.eraseColor(Ui.WHITE);
                    try {
                        page.render(image, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                        return image;
                    } catch (RuntimeException error) {
                        image.recycle();
                        throw error;
                    }
                }
            }
        }, null, () -> {
            synchronized (renderer) {
                renderer.close();
            }
        }, () -> exportMenu(file), List.of());
    }

    private interface PreviewSource {
        Bitmap load(int index) throws IOException;
    }

    private void previewPages(int total, int firstPage, boolean draftPreview, PreviewSource source,
            java.util.function.IntConsumer editPage, Runnable release, Runnable afterClose, List<Draft.Page> draftPages) {
        Dialog dialog = new Dialog(this, android.R.style.Theme_Material_Light_NoActionBar);
        LinearLayout root = column();
        root.setBackgroundColor(Ui.BG);
        Ui.insets(root);
        LinearLayout toolbar = new LinearLayout(this);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.setPadding(dp(16), dp(6), dp(12), dp(6));
        TextView title = Ui.text(this, draftPreview ? "Xem đề A4" : "Xem PDF", 23, Ui.INK, true);
        toolbar.addView(title, new LinearLayout.LayoutParams(0, -2, 2));
        action(toolbar, "Đóng", false, true, dialog::dismiss);
        root.addView(toolbar);
        PagePreview preview = new PagePreview(this);
        root.addView(preview, new LinearLayout.LayoutParams(-1, 0, 1));
        TextView count = Ui.text(this, "", 15, Ui.INK, true);
        count.setGravity(Gravity.CENTER);
        count.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        count.setMinHeight(dp(32));
        root.addView(count, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout pager = new LinearLayout(this);
        pager.setPadding(dp(12), 0, dp(12), dp(10));
        int[] index = {firstPage};
        Bitmap[] image = {null};
        Button previous = action(pager, "Trang trước", false, false, () -> {});
        Button edit = editPage == null ? null : action(pager, "Chỉnh trang", false, true, () -> {
            dialog.dismiss();
            editPage.accept(index[0]);
        });
        Button next = action(pager, "Trang sau", false, false, () -> {});
        if (draftPreview) {
            LinearLayout output = new LinearLayout(this);
            output.setPadding(dp(12), 0, dp(12), dp(10));
            if (draftPages.stream().anyMatch(Draft.Page::needsCropReview)) {
                action(output, "Tự căn lại", false, true, () -> {
                    dialog.dismiss();
                    recropDraft(index[0]);
                });
            }
            action(output, "Xuất PDF A4", true, true, () -> {
                dialog.dismiss();
                export();
            });
            root.addView(pager);
            root.addView(output);
        } else root.addView(pager);
        Runnable render = () -> {
            int selected = index[0];
            Draft.Page draftPage = draftPreview ? draftPages.get(selected) : null;
            if (edit != null) edit.setText(draftPage.needsCropReview() ? "Kiểm tra mép" : "Chỉnh trang");
            count.setText("Đang mở trang " + (selected + 1) + " / " + total + "…");
            previous.setEnabled(false);
            next.setEnabled(false);
            preview.display(null, null);
            if (image[0] != null) image[0].recycle();
            image[0] = null;
            worker.execute(() -> {
                Bitmap loaded = null;
                try {
                    loaded = source.load(selected);
                } catch (IOException | RuntimeException ignored) {
                    // Keep navigation available when one source page cannot be opened.
                }
                Bitmap result = loaded;
                runOnUiThread(() -> {
                    if (!dialog.isShowing() || isDestroyed()) {
                        if (result != null) result.recycle();
                        return;
                    }
                    image[0] = result;
                    preview.display(result, null, draftPreview);
                    String label = result == null ? "Không mở được trang " + (selected + 1)
                            : "Trang " + (selected + 1) + " / " + total;
                    if (result != null && draftPage != null && draftPage.blurry()) {
                        label += "\nẢnh mờ · Kiểm tra chữ hoặc chụp lại";
                    }
                    count.setText(label);
                    previous.setEnabled(selected > 0);
                    previous.setAlpha(selected > 0 ? 1f : .45f);
                    next.setEnabled(selected + 1 < total);
                    next.setAlpha(selected + 1 < total ? 1f : .45f);
                });
            });
        };
        previous.setOnClickListener(view -> { index[0]--; render.run(); });
        next.setOnClickListener(view -> { index[0]++; render.run(); });
        preview.onPageSwipe(direction -> {
            Button target = direction < 0 ? previous : next;
            if (target.isEnabled()) target.performClick();
        });
        dialog.setContentView(root);
        dialog.setOnDismissListener(closed -> {
            if (release != null) {
                if (worker.isShutdown()) release.run(); else worker.execute(release);
            }
            previewDialog = null;
            preview.display(null, null);
            if (image[0] != null) image[0].recycle();
            if (afterClose != null && !isFinishing() && !isDestroyed()) afterClose.run();
        });
        previewDialog = dialog;
        dialog.show();
        render.run();
    }
}

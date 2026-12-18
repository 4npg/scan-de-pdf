package vn.scan.de;

import android.app.AlertDialog;
import android.app.Dialog;
import android.graphics.Bitmap;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

final class PageEditor {
    private final MainActivity activity;
    private final Bitmap original;
    private final Draft.Page page;
    private final int index;
    private final Dialog dialog;
    private final PagePreview preview;
    private final TextView hint;
    private Button toggle;
    private Button enhance;
    private Bitmap corrected;
    private float[] corners;
    private int rotation;
    private boolean cutting;
    private boolean enhanced;

    PageEditor(MainActivity activity, Bitmap original, Draft.Page page, int index) {
        this.activity = activity;
        this.original = original;
        this.page = page;
        this.index = index;
        corners = page.corners().clone();
        rotation = page.rotation();
        enhanced = page.enhanced();
        cutting = page.needsCropReview();
        dialog = new Dialog(activity, android.R.style.Theme_Material_Light_NoActionBar);
        preview = new PagePreview(activity);
        hint = Ui.text(activity, "", 14, Ui.MUTED, false);
    }

    void open() {
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BG);
        Ui.insets(root);
        LinearLayout header = row();
        TextView title = Ui.text(activity, "Trang " + (index + 1), 22, Ui.INK, true);
        title.setGravity(Gravity.CENTER_VERTICAL);
        header.addView(title, new LinearLayout.LayoutParams(0, -1, 1));
        add(header, "Hủy", false, () -> {
            dialog.dismiss();
            activity.previewDraft(index);
        });
        add(header, "Lưu", true, () -> {
            dialog.dismiss();
            activity.applyEdit(index, new Draft.Page(page.id(), corners.clone(), rotation, enhanced, page.blurry()));
        });
        root.addView(header);
        hint.setPadding(dp(16), dp(4), dp(16), dp(10));
        root.addView(hint);
        root.addView(preview, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout edits = row();
        toggle = add(edits, "Cắt mép", false, () -> {
            cutting = !cutting;
            refresh();
        });
        add(edits, "Xoay 90°", false, () -> {
            rotation = (rotation + 90) % 360;
            cutting = false;
            refresh();
        });
        add(edits, "Ảnh gốc", false, () -> {
            corners = PageGeometry.full();
            rotation = 0;
            enhanced = false;
            cutting = false;
            refresh();
        });
        root.addView(edits);
        LinearLayout options = row();
        enhance = add(options, "Làm rõ", false, () -> {
            enhanced = !enhanced;
            cutting = false;
            refresh();
        });
        add(options, "Thay ảnh", false, () -> {
            dialog.dismiss();
            activity.replacementMenu(index);
        });
        add(options, "Xóa trang", false, () -> new AlertDialog.Builder(activity).setTitle("Xóa trang " + (index + 1) + "?")
                .setNegativeButton("Hủy", null).setPositiveButton("Xóa", (prompt, which) -> {
                    dialog.dismiss();
                    activity.remove(index);
                }).show());
        root.addView(options);
        dialog.setContentView(root);
        dialog.setOnDismissListener(closed -> {
            preview.display(null, null);
            if (corrected != null && corrected != original) corrected.recycle();
            original.recycle();
        });
        dialog.show();
        refresh();
    }

    private void refresh() {
        if (corrected != null && corrected != original) corrected.recycle();
        corrected = cutting ? null : PageImages.render(original, corners, rotation, enhanced);
        preview.display(cutting ? original : corrected, cutting ? corners : null, !cutting);
        toggle.setText(cutting ? "Xem trước" : "Cắt mép");
        enhance.setText(enhanced ? "Tắt làm rõ" : "Làm rõ");
        hint.setText(cutting ? "Kéo bốn góc để chỉnh mép giấy." : "Xem trên khung A4 · Chụm hai ngón để phóng to.");
    }

    private LinearLayout row() {
        LinearLayout row = new LinearLayout(activity);
        row.setPadding(dp(12), dp(6), dp(12), dp(6));
        return row;
    }

    private Button add(LinearLayout row, String label, boolean primary, Runnable task) {
        Button button = Ui.button(activity, label, primary);
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(0, dp(48), 1);
        if (row.getChildCount() > 0) size.setMarginStart(dp(6));
        row.addView(button, size);
        button.setOnClickListener(view -> task.run());
        return button;
    }

    private int dp(int value) { return Ui.dp(activity, value); }
}

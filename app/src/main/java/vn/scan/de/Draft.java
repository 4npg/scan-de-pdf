package vn.scan.de;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

final class Draft {
    record Page(String id, float[] corners, int rotation, boolean enhanced, boolean blurry) {
        boolean needsCropReview() {
            return Arrays.equals(corners, PageGeometry.full());
        }
    }

    private final File directory;
    private final File index;

    Draft(Context context) {
        directory = new File(context.getFilesDir(), "draft");
        index = new File(directory, "pages.json");
    }

    File file(String id) {
        if (!id.matches("[a-f0-9-]{36}")) throw new IllegalArgumentException("Page ID");
        return new File(directory, id + ".img");
    }

    List<Page> read() throws IOException {
        List<Page> pages = new ArrayList<>();
        if (!index.exists()) return pages;
        try {
            JSONArray array = new JSONArray(new String(Files.readAllBytes(index.toPath()), StandardCharsets.UTF_8));
            for (int i = 0; i < Math.min(array.length(), PdfWriter.MAX_PAGES); i++) {
                JSONObject entry = array.getJSONObject(i);
                JSONArray coordinates = entry.getJSONArray("corners");
                float[] corners = new float[8];
                for (int j = 0; j < 8; j++) corners[j] = (float) coordinates.getDouble(j);
                String id = entry.getString("id");
                file(id);
                int rotation = entry.getInt("rotation");
                if (!PageGeometry.valid(corners) || rotation < 0 || rotation >= 360 || rotation % 90 != 0) {
                    throw new IOException("Invalid page geometry");
                }
                pages.add(new Page(id, corners, rotation, entry.optBoolean("enhanced", false),
                        entry.optBoolean("blurry", false)));
            }
        } catch (JSONException | IllegalArgumentException invalid) {
            throw new IOException(invalid);
        }
        return pages;
    }

    void write(List<Page> pages) throws IOException {
        JSONArray array = new JSONArray();
        try {
            for (Page page : pages) {
                JSONArray corners = new JSONArray();
                for (float point : page.corners) corners.put(point);
                array.put(new JSONObject().put("id", page.id).put("rotation", page.rotation)
                        .put("corners", corners).put("enhanced", page.enhanced).put("blurry", page.blurry));
            }
        } catch (JSONException invalid) {
            throw new IOException(invalid);
        }
        Files.createDirectories(directory.toPath());
        File pending = File.createTempFile("pages-", ".tmp", directory);
        try {
            try (FileOutputStream data = new FileOutputStream(pending)) {
                data.write(array.toString().getBytes(StandardCharsets.UTF_8));
                data.getFD().sync();
            }
            Files.move(pending.toPath(), index.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            pending.delete();
        }
    }
}

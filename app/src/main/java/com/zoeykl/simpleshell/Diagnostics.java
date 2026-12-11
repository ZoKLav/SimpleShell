package com.zoeykl.simpleshell;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Typeface;
import android.util.Log;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class Diagnostics {
    private static final int LIMIT = 48 * 1024;
    private final ExecutorService writer = Executors.newSingleThreadExecutor();
    private final File current;
    private final File previous;

    Diagnostics(Context context) {
        current = new File(context.getFilesDir(), "simpleshell.log");
        previous = new File(context.getFilesDir(), "simpleshell.previous.log");
    }

    synchronized void add(String area, String message) {
        if (writer.isShutdown()) return;
        String clean = String.valueOf(message).replace('\r', ' ').replace('\n', ' ').trim();
        if (clean.length() > 1600) clean = clean.substring(0, 1600) + "…";
        String entry = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.ROOT).format(new Date())
                + " [" + area + "] " + clean + "\n";
        Log.i("SimpleShell", entry.trim());
        byte[] bytes = entry.getBytes(StandardCharsets.UTF_8);
        writer.execute(() -> {
            try {
                if (current.length() + bytes.length > LIMIT) {
                    if (previous.exists() && !previous.delete()) throw new IOException("Could not rotate log");
                    if (!current.renameTo(previous)) throw new IOException("Could not archive log");
                }
                try (FileOutputStream out = new FileOutputStream(current, true)) {
                    out.write(bytes);
                }
            } catch (IOException e) {
                Log.w("SimpleShell", "Could not write diagnostic log", e);
            }
        });
    }

    private String read(File file) throws IOException {
        if (!file.exists()) return "";
        ByteArrayOutputStream result = new ByteArrayOutputStream();
        try (InputStream in = new FileInputStream(file)) {
            byte[] bytes = new byte[4096];
            while (result.size() < LIMIT + 4096) {
                int length = in.read(bytes);
                if (length < 0) break;
                result.write(bytes, 0, length);
            }
        }
        return new String(result.toByteArray(), StandardCharsets.UTF_8);
    }

    void show(Desk desk) {
        writer.execute(() -> {
            String snapshot;
            try {
                snapshot = read(previous) + read(current);
            } catch (IOException e) {
                snapshot = "Could not read the log: " + e.getMessage();
            }
            String content = snapshot.isEmpty() ? "No diagnostic events yet." : snapshot;
            desk.h.runOnUiThread(() -> {
                if (!desk.isAttachedToWindow()) return;
                LinearLayout view = desk.row(true);
                TextView log = desk.label(content, 12);
                log.setTypeface(Typeface.MONOSPACE);
                log.setTextIsSelectable(true);
                view.addView(desk.scroll(log), desk.fill());
                LinearLayout tools = desk.row(false);
                tools.addView(desk.button("Copy log", () -> {
                    ClipboardManager clipboard = desk.h.getSystemService(ClipboardManager.class);
                    clipboard.setPrimaryClip(ClipData.newPlainText("SimpleShell log", content));
                    desk.toast("Diagnostic log copied.");
                }), desk.dp(110), desk.dp(40));
                tools.addView(desk.button("Refresh", () -> {
                    for (Desk.Pane pane : new java.util.ArrayList<>(desk.panes)) if (pane.body == view) pane.close();
                    show(desk);
                }), desk.dp(90), desk.dp(40));
                view.addView(tools, -1, desk.dp(40));
                desk.pane("Diagnostic log", view, 760, 480, -1);
            });
        });
    }

    synchronized void close() {
        writer.shutdown();
    }
}

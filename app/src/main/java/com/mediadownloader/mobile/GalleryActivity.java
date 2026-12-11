package com.mediadownloader.mobile;

import android.app.Activity;
import android.graphics.ImageDecoder;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.AnimatedImageDrawable;
import android.os.Bundle;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public final class GalleryActivity extends Activity {
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private Future<?> pending;
    private File[] files;
    private int index;
    private ImageView image;
    private TextView title;
    private Button previous, next;
    private int previewWidth, previewHeight;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        Store.load(this);
        Job job = Store.find(getIntent().getStringExtra("id"));
        files = job == null || !job.kind.equals("image") ? new File[0] : job.mediaFiles(this);
        if (files.length == 0) {
            finish();
            return;
        }
        if (state != null) index = Math.min(state.getInt("index"), files.length - 1);

        var metrics = getResources().getDisplayMetrics();
        previewWidth = metrics.widthPixels;
        previewHeight = metrics.heightPixels;
        LinearLayout root = Ui.column(this);
        root.setBackgroundColor(Ui.BG);
        setContentView(root);
        Ui.inset(this, root);
        LinearLayout toolbar = Ui.row(this);
        Ui.pad(this, toolbar, 12);
        Button back = Ui.button(this, "Back", false);
        back.setOnClickListener(view -> finish());
        toolbar.addView(back);
        title = Ui.text(this, "", 14, Ui.TEXT, true);
        title.setMaxLines(2);
        Ui.weighted(this, toolbar, title);
        root.addView(toolbar);

        image = new ImageView(this);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        root.addView(image, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout controls = Ui.row(this);
        Ui.pad(this, controls, 12);
        previous = Ui.button(this, "Previous", false);
        next = Ui.button(this, "Next", false);
        previous.setOnClickListener(view -> show(index - 1));
        next.setOnClickListener(view -> show(index + 1));
        Ui.weighted(this, controls, previous);
        Ui.weighted(this, controls, next);
        root.addView(controls);
        show(index);
    }

    private void show(int position) {
        index = position;
        previous.setEnabled(position > 0);
        next.setEnabled(position + 1 < files.length);
        File file = files[position];
        String label = (position + 1) + " / " + files.length + "  ·  " + file.getName();
        title.setText(label);
        Drawable old = image.getDrawable();
        if (old instanceof AnimatedImageDrawable animation) animation.stop();
        image.setImageDrawable(null);
        if (pending != null) pending.cancel(false);
        pending = io.submit(() -> {
            try {
                Drawable decoded = ImageDecoder.decodeDrawable(ImageDecoder.createSource(file),
                    (decoder, info, source) -> {
                        int width = info.getSize().getWidth(), height = info.getSize().getHeight();
                        double scale = Math.min(1, Math.min((double) previewWidth / width, (double) previewHeight / height));
                        decoder.setTargetSize(Math.max(1, (int) (width * scale)), Math.max(1, (int) (height * scale)));
                    });
                runOnUiThread(() -> {
                    if (index != position || isFinishing() || isDestroyed()) return;
                    image.setImageDrawable(decoded);
                    if (decoded instanceof AnimatedImageDrawable animation) animation.start();
                });
            } catch (Exception error) {
                runOnUiThread(() -> {
                    if (index == position && !isFinishing() && !isDestroyed()) title.setText("Preview unavailable · " + label);
                });
            }
        });
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        state.putInt("index", index);
        super.onSaveInstanceState(state);
    }

    @Override protected void onDestroy() {
        io.shutdownNow();
        super.onDestroy();
    }
}

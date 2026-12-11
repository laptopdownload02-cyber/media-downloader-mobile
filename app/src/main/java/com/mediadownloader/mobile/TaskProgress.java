package com.mediadownloader.mobile;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.View;

final class TaskProgress extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Job job;
    private final boolean wave;
    private final boolean glow;

    TaskProgress(Context context, Job job, boolean wave, boolean glow) {
        super(context);
        this.job = job;
        this.wave = wave;
        this.glow = glow;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override protected void onDraw(Canvas canvas) {
        float width = getWidth(), center = getHeight() / 2f;
        float radius = center * .84f;
        long now = SystemClock.uptimeMillis();
        if (wave && job.progress > 0 && !job.live) {
            float surface = getHeight() * (1 - job.progress / 100f);
            Path water = new Path();
            water.moveTo(0, getHeight());
            for (int step = 0; step <= 40; step++) {
                float x = step * width / 40;
                float ripple = (float) Math.sin(step * .4 + now / 180d) * center * .12f;
                water.lineTo(x, surface + ripple);
            }
            water.lineTo(width, getHeight());
            water.close();
            paint.setColor(0x508aaaff);
            canvas.drawPath(water, paint);
        }

        RectF ring = new RectF(width / 2 - radius, center - radius, width / 2 + radius, center + radius);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(2, center * .10f));
        paint.setColor(0x448aaaff);
        canvas.drawOval(ring, paint);
        paint.setColor(Ui.ACCENT);
        if (glow) paint.setShadowLayer(center * .20f, 0, 0, Ui.ACCENT);
        boolean moving = job.live && job.state.equals("Recording");
        canvas.drawArc(ring, moving ? now % 1200 * .3f : -90,
            moving ? 105 : Math.max(0, job.progress) * 3.6f, false, paint);
        paint.clearShadowLayer();
        paint.setStyle(Paint.Style.FILL);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(center * .48f);
        paint.setColor(Ui.TEXT);
        String label = job.live ? (moving ? "REC" : "LIVE") : (job.progress < 0 ? "…" : job.progress + "%");
        canvas.drawText(label, width / 2, center - (paint.ascent() + paint.descent()) / 2, paint);
        if (moving || wave && job.progress > 0) postInvalidateDelayed(45);
    }
}

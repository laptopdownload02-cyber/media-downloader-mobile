package com.mediadownloader.mobile;

import android.content.Context;
import android.graphics.Bitmap;
import android.media.MediaMetadataRetriever;
import java.io.File;
import java.io.IOException;

final class VideoSnapshots {
    private VideoSnapshots() {}

    static int saveSeries(Context context, File media, String jobId, int count) throws Exception {
        int saved = 0;
        try (MediaMetadataRetriever retriever = new MediaMetadataRetriever()) {
            retriever.setDataSource(media.getAbsolutePath());
            String metadata = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            if (metadata == null) return 0;
            long duration = Long.parseLong(metadata);
            String title = Rules.safeName(media.getName().replaceFirst("\\.[^.]+$", ""));
            for (int index = 1; index <= count; index++) {
                long position = duration * index / (count + 1);
                Bitmap frame = retriever.getFrameAtTime(position * 1000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
                if (frame == null) continue;
                try {
                    String name = title + " - " + jobId.substring(0, 8) + " - " + index + ".png";
                    MediaFiles.save(context, name, "image/png", "Screenshots/Automatic", output -> {
                        if (!frame.compress(Bitmap.CompressFormat.PNG, 100, output)) throw new IOException("PNG write failed");
                    });
                    saved++;
                } finally {
                    frame.recycle();
                }
            }
        }
        return saved;
    }
}

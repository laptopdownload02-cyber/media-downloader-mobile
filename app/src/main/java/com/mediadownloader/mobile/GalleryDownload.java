package com.mediadownloader.mobile;

import android.content.Context;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.file.Files;
import java.util.Locale;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

final class GalleryDownload {
    private static final String IMAGE_FILTER =
        "extension.lower() in ('jpg','jpeg','png','webp','gif','avif','bmp','heic','heif','tif','tiff','jxl')";

    private GalleryDownload() {}

    static boolean run(Context context, Job job) throws Exception {
        if (Rules.imageFile(URI.create(job.url).getPath()) && direct(job, context)) return true;
        if (job.stop) return false;
        DownloadService.initDownloader(context);
        File modules = installModules(context);
        if (job.stop) return false;
        String source = resolveFacebookShare(job.url);
        if (job.stop) return false;
        int exit = download(context, job, source, modules, null);
        if (job.stop) return false;
        File cookies = Store.cookies(context);
        if ((exit != 0 || job.mediaFiles(context).length == 0) && cookies.isFile()) {
            File copy = File.createTempFile("gallery-", ".cookies", context.getCacheDir());
            try {
                Files.copy(cookies.toPath(), copy.toPath(), StandardCopyOption.REPLACE_EXISTING);
                if (!job.stop) exit = download(context, job, source, modules, copy);
            } finally {
                copy.delete();
            }
        }
        if (job.stop) return false;
        int count = job.mediaFiles(context).length;
        if (count == 0) throw new IOException("No images found. Check the post link or site login.");
        if (exit != 0) throw new IOException("Gallery incomplete. Downloaded images are available.");
        return true;
    }

    private static String resolveFacebookShare(String original) {
        if (!Rules.site(original).equals("Facebook")) return original;
        URI current = URI.create(original);
        if (!current.getPath().startsWith("/share/p/")) return original;
        try {
            for (int hop = 0; hop < 4; hop++) {
                HttpURLConnection connection = (HttpURLConnection) current.toURL().openConnection();
                try {
                    connection.setConnectTimeout(5000);
                    connection.setReadTimeout(5000);
                    connection.setInstanceFollowRedirects(false);
                    connection.setRequestProperty("User-Agent", Resolver.UA);
                    int status = connection.getResponseCode();
                    if (status < 300 || status >= 400) break;
                    String location = connection.getHeaderField("Location");
                    if (location == null) break;
                    URI target = URI.create(Rules.url(current.resolve(location).toString()));
                    if (!Rules.site(target.toString()).equals("Facebook")) break;
                    if (Rules.imageLink(target.toString()) && !target.getPath().startsWith("/share/"))
                        return target.toString();
                    current = target;
                } finally {
                    connection.disconnect();
                }
            }
        } catch (IOException | IllegalArgumentException ignored) {
            // Let gallery-dl handle the original share link.
        }
        return original;
    }

    private static boolean direct(Job job, Context context) throws IOException {
        URI url = URI.create(job.url);
        for (int hop = 0; hop < 5 && !job.stop; hop++) {
            HttpURLConnection connection = (HttpURLConnection) url.toURL().openConnection();
            try {
                connection.setConnectTimeout(15_000);
                connection.setReadTimeout(20_000);
                connection.setInstanceFollowRedirects(false);
                connection.setRequestProperty("Accept", "image/*");
                int response = connection.getResponseCode();
                if (response >= 300 && response < 400) {
                    String location = connection.getHeaderField("Location");
                    if (location == null) return false;
                    url = URI.create(Rules.url(url.resolve(location).toString()));
                    continue;
                }
                String contentType = connection.getContentType();
                if (response != 200 || contentType == null) return false;
                String mime = contentType.split(";", 2)[0].trim().toLowerCase(Locale.ROOT);
                if (!mime.startsWith("image/") || mime.equals("image/svg+xml")) return false;
                String extension = android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(mime);
                if (extension == null || !Rules.imageFile("file." + extension)) return false;
                String path = url.getPath();
                String name = path.substring(path.lastIndexOf('/') + 1).replaceFirst("\\.[^.]+$", "");
                File output = new File(job.folder(context), Rules.safeName(name) + "." + extension);
                File temporary = new File(job.folder(context), "image.part");
                try {
                    job.detail = "Downloading image";
                    try (InputStream input = connection.getInputStream();
                         OutputStream file = Files.newOutputStream(temporary.toPath())) {
                        byte[] buffer = new byte[16384];
                        int size;
                        while (!job.stop && (size = input.read(buffer)) != -1) file.write(buffer, 0, size);
                    }
                    if (job.stop || temporary.length() == 0) return false;
                    Files.move(temporary.toPath(), output.toPath(), StandardCopyOption.REPLACE_EXISTING);
                    return true;
                } finally {
                    temporary.delete();
                }
            } finally {
                connection.disconnect();
            }
        }
        return false;
    }

    private static synchronized File installModules(Context context) throws IOException {
        File target = new File(context.getNoBackupFilesDir(), "gallery-python-1.30.10.zip");
        if (target.isFile() && target.length() > 0) return target;
        File temporary = new File(target.getParentFile(), target.getName() + ".tmp");
        try {
            try (InputStream asset = context.getAssets().open("gallery-python.zip")) {
                Files.copy(asset, temporary.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
            Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
            return target;
        } finally {
            temporary.delete();
        }
    }

    private static int download(Context context, Job job, String source, File modules, File cookies)
            throws IOException, InterruptedException {
        File pythonHome = new File(context.getNoBackupFilesDir(), "youtubedl-android/packages/python/usr");
        File python = new File(context.getApplicationInfo().nativeLibraryDir, "libpython.so");
        var arguments = new ArrayList<>(List.of(python.getAbsolutePath(), "-m", "gallery_dl",
            "--config-ignore", "--no-input", "--no-colors", "--no-postprocessors",
            "--http-timeout", "20", "--retries", "2", "--filter", IMAGE_FILTER,
            "-D", job.folder(context).getAbsolutePath()));
        if (cookies != null) {
            arguments.add("--cookies");
            arguments.add(cookies.getAbsolutePath());
        }
        arguments.add("--");
        arguments.add(source);
        var builder = new ProcessBuilder(arguments).directory(context.getCacheDir()).redirectErrorStream(true);
        builder.environment().put("PYTHONHOME", pythonHome.getAbsolutePath());
        builder.environment().put("PYTHONPATH", modules.getAbsolutePath());
        builder.environment().put("LD_LIBRARY_PATH", new File(pythonHome, "lib").getAbsolutePath());
        builder.environment().put("HOME", context.getFilesDir().getAbsolutePath());
        builder.environment().put("TMPDIR", context.getCacheDir().getAbsolutePath());
        builder.environment().put("PYTHONUNBUFFERED", "1");
        Process process = builder.start();
        job.process = process;
        try {
            try (OutputStream stdin = process.getOutputStream()) { /* No interactive input. */ }
            if (job.stop) process.destroy();
            job.detail = cookies == null ? "Downloading images" : "Downloading images with site cookies";
            try (InputStream output = process.getInputStream()) {
                byte[] buffer = new byte[8192];
                while (output.read(buffer) != -1) {
                    if (job.stop) process.destroy();
                }
            }
            return process.waitFor();
        } finally {
            if (process.isAlive()) process.destroyForcibly();
            job.process = null;
        }
    }
}

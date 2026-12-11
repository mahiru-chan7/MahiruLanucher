package net.kdt.pojavlaunch.services;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.ContentValues;
import android.content.ContentResolver;
import android.net.Uri;
import android.provider.MediaStore;
import android.content.pm.ServiceInfo;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.MediaRecorder;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Environment;
import android.os.IBinder;
import android.util.DisplayMetrics;
import android.view.WindowManager;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

import java.io.File;
import java.io.FileInputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class MahiruRecorderService extends Service {
    public static final String ACTION_START = "net.kdt.pojavlaunch.recorder.START";
    public static final String ACTION_STOP = "net.kdt.pojavlaunch.recorder.STOP";
    public static final String ACTION_PAUSE = "net.kdt.pojavlaunch.recorder.PAUSE";
    public static final String ACTION_RESUME = "net.kdt.pojavlaunch.recorder.RESUME";
    public static final String EXTRA_RESULT_CODE = "result_code";
    public static final String EXTRA_RESULT_DATA = "result_data";
    private static final String CHANNEL_ID = "mahiru_recorder";
    private static final int NOTIFICATION_ID = 7301;

    private MediaProjection projection;
    private MediaRecorder recorder;
    private VirtualDisplay virtualDisplay;
    private File outputFile;
    private boolean recording;
    private boolean paused;
    private boolean stopping;

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) { stopSelf(); return START_NOT_STICKY; }
        if (ACTION_STOP.equals(intent.getAction())) { stopRecording(); return START_NOT_STICKY; }
        if (ACTION_PAUSE.equals(intent.getAction())) { if (recording && !paused && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) { recorder.pause(); paused = true; } return START_NOT_STICKY; }
        if (ACTION_RESUME.equals(intent.getAction())) { if (recording && paused && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) { recorder.resume(); paused = false; } return START_NOT_STICKY; }
        if (ACTION_START.equals(intent.getAction()) && !recording) {
            int resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, 0);
            Intent resultData = intent.getParcelableExtra(EXTRA_RESULT_DATA);
            if (resultData == null) { stopSelf(); return START_NOT_STICKY; }
            createNotificationChannel();
            Notification notification = new NotificationCompat.Builder(this, CHANNEL_ID)
                    .setSmallIcon(android.R.drawable.presence_video_online)
                    .setContentTitle("Mahiru Recorder")
                    .setContentText("Recording Minecraft gameplay")
                    .setOngoing(true)
                    .setUsesChronometer(true)
                    .setWhen(System.currentTimeMillis())
                    .addAction(android.R.drawable.ic_media_pause, "Stop", PendingIntent.getService(this, 7302,
                            new Intent(this, MahiruRecorderService.class).setAction(ACTION_STOP),
                            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE))
                    .setCategory(NotificationCompat.CATEGORY_SERVICE)
                    .build();
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
            } else {
                startForeground(NOTIFICATION_ID, notification);
            }
            try { startRecording(resultCode, resultData); }
            catch (Exception error) { stopRecording(); }
        }
        return START_NOT_STICKY;
    }

    private void startRecording(int resultCode, Intent resultData) throws Exception {
        MediaProjectionManager manager = (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
        projection = manager.getMediaProjection(resultCode, resultData);
        if (projection == null) throw new IllegalStateException("Screen capture permission was not granted");

        DisplayMetrics metrics = new DisplayMetrics();
        WindowManager wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        wm.getDefaultDisplay().getRealMetrics(metrics);
        int width = metrics.widthPixels & ~1;
        int height = metrics.heightPixels & ~1;
        int density = metrics.densityDpi;

        File directory = new File(getExternalFilesDir(Environment.DIRECTORY_MOVIES), "MahiruRecorder");
        if (!directory.exists() && !directory.mkdirs()) throw new IllegalStateException("Cannot create recording folder");
        String stamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        outputFile = new File(directory, "Mahiru_" + stamp + ".mp4");

        recorder = new MediaRecorder();
        recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE);
        recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
        recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264);
        recorder.setVideoSize(width, height);
        int fps = getSharedPreferences("mahiru_recorder", MODE_PRIVATE).getInt("fps", 30);
        if (fps != 30 && fps != 60) fps = 30;
        recorder.setVideoFrameRate(fps);
        recorder.setVideoEncodingBitRate(fps == 60 ? 16_000_000 : 8_000_000);
        recorder.setOutputFile(outputFile.getAbsolutePath());
        recorder.prepare();

        virtualDisplay = projection.createVirtualDisplay("MahiruRecorder",
                width, height, density, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                recorder.getSurface(), null, null);
        recorder.start();
        recording = true;
        paused = false;
        projection.registerCallback(new MediaProjection.Callback() {
            @Override public void onStop() { stopRecording(); }
        }, null);
    }

    private void stopRecording() {
        if (stopping) return;
        stopping = true;
        if (recorder != null) {
            try { if (recording) recorder.stop(); } catch (RuntimeException ignored) {}
            try { recorder.reset(); recorder.release(); } catch (Exception ignored) {}
            recorder = null;
        }
        recording = false;
        paused = false;
        if (virtualDisplay != null) { virtualDisplay.release(); virtualDisplay = null; }
        if (projection != null) { try { projection.stop(); } catch (Exception ignored) {} projection = null; }
        if (outputFile != null && outputFile.exists() && outputFile.length() > 0) {
            if (getSharedPreferences("mahiru_recorder", MODE_PRIVATE).getBoolean("auto_save_gallery", true)) {
                publishToGallery(outputFile);
            }
            Intent scan = new Intent(Intent.ACTION_MEDIA_SCANNER_SCAN_FILE);
            scan.setData(android.net.Uri.fromFile(outputFile));
            sendBroadcast(scan);
        }
        outputFile = null;
        stopForeground(true);
        stopSelf();
        stopping = false;
    }

    private void publishToGallery(File source) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return;
        ContentResolver resolver = getContentResolver();
        ContentValues values = new ContentValues();
        values.put(MediaStore.Video.Media.DISPLAY_NAME, source.getName());
        values.put(MediaStore.Video.Media.MIME_TYPE, "video/mp4");
        values.put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/MahiruRecorder");
        values.put(MediaStore.Video.Media.IS_PENDING, 1);
        Uri uri = null;
        try {
            uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values);
            if (uri == null) return;
            try (FileInputStream input = new FileInputStream(source);
                 OutputStream output = resolver.openOutputStream(uri)) {
                if (output == null) throw new IllegalStateException("Cannot open gallery output");
                byte[] buffer = new byte[64 * 1024];
                int count;
                while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
                output.flush();
            }
            ContentValues ready = new ContentValues();
            ready.put(MediaStore.Video.Media.IS_PENDING, 0);
            resolver.update(uri, ready, null, null);
        } catch (Exception error) {
            if (uri != null) resolver.delete(uri, null, null);
        }
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(CHANNEL_ID, "Mahiru Recorder", NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("Shows when Mahiru gameplay recording is active");
            ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(channel);
        }
    }

    @Nullable @Override public IBinder onBind(Intent intent) { return null; }
    @Override public void onDestroy() {
        // Do not call stopSelf() recursively while Android is already destroying the service.
        if (!stopping) {
            stopping = true;
            if (recorder != null) {
                try { if (recording) recorder.stop(); } catch (RuntimeException ignored) {}
                try { recorder.release(); } catch (Exception ignored) {}
                recorder = null;
            }
            recording = false;
            paused = false;
            if (virtualDisplay != null) { virtualDisplay.release(); virtualDisplay = null; }
            if (projection != null) { try { projection.stop(); } catch (Exception ignored) {} projection = null; }
            if (outputFile != null && outputFile.exists() && outputFile.length() > 0
                    && getSharedPreferences("mahiru_recorder", MODE_PRIVATE).getBoolean("auto_save_gallery", true)) {
                publishToGallery(outputFile);
            }
            outputFile = null;
            stopForeground(true);
        }
        super.onDestroy();
    }
}

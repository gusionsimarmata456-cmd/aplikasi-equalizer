package com.rajul.equalizer;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

/**
 * Foreground service that keeps the system-wide equalizer alive while the
 * user uses other apps. Shows a persistent notification with Open / Stop.
 */
public class EqService extends Service {

    public static final String ACTION_START = "com.rajul.equalizer.START";
    public static final String ACTION_STOP = "com.rajul.equalizer.STOP";
    public static final String ACTION_REFRESH = "com.rajul.equalizer.REFRESH";

    private static final String CHANNEL_ID = "equalizer_system";
    private static final int NOTIF_ID = 4201;

    private static volatile boolean running = false;

    public static boolean isRunning() {
        return running;
    }

    public static void start(Context ctx) {
        Intent i = new Intent(ctx, EqService.class).setAction(ACTION_START);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ctx.startForegroundService(i);
        } else {
            ctx.startService(i);
        }
    }

    public static void refresh(Context ctx) {
        if (!running) return;
        try {
            ctx.startService(new Intent(ctx, EqService.class).setAction(ACTION_REFRESH));
        } catch (Throwable ignored) {
            // Background start restrictions: the service is already running,
            // the controller state is updated regardless.
        }
    }

    public static void stop(Context ctx) {
        try {
            ctx.startService(new Intent(ctx, EqService.class).setAction(ACTION_STOP));
        } catch (Throwable ignored) {
            ctx.stopService(new Intent(ctx, EqService.class));
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        EqController.get().load(this);
        createChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent != null ? intent.getAction() : null;

        if (ACTION_STOP.equals(action)) {
            EqController.get().setEnabled(this, false);
            running = false;
            stopForeground(true);
            stopSelf();
            return START_NOT_STICKY;
        }

        // START / REFRESH / restart with null intent (START_STICKY).
        EqController controller = EqController.get();
        controller.load(this);
        if (!controller.isEnabled()) {
            // Sticky restart after the user had turned it off: don't revive.
            running = false;
            stopSelf();
            return START_NOT_STICKY;
        }
        controller.ensureEffects();
        // Re-apply persisted state by toggling through updateState path:
        // setEnabled(true) re-creates + applies without changing the flag.
        controller.setEnabled(this, true);

        Notification notification = buildNotification();
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIF_ID, notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
            } else {
                startForeground(NOTIF_ID, notification);
            }
            running = true;
        } catch (Throwable t) {
            // e.g. FGS start restrictions on newer Android when revived
            // from background. Effects may still be applied; don't crash.
            running = false;
            stopSelf();
            return START_NOT_STICKY;
        }
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        running = false;
        // Keep effects only while the service lives; if the system kills us,
        // release cleanly. If the user turned mode off, already released.
        if (!EqController.get().isEnabled()) {
            EqController.get().releaseEffects();
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm == null) return;
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID, "Equalizer Sistem", NotificationManager.IMPORTANCE_LOW);
        channel.setDescription("Menjaga equalizer tetap jalan di latar belakang untuk aplikasi lain");
        channel.setShowBadge(false);
        nm.createNotificationChannel(channel);
    }

    private Notification buildNotification() {
        Intent openIntent = new Intent(this, MainActivity.class);
        openIntent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int piFlags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            piFlags |= PendingIntent.FLAG_IMMUTABLE;
        }
        PendingIntent openPi = PendingIntent.getActivity(this, 1, openIntent, piFlags);

        Intent stopIntent = new Intent(this, EqService.class).setAction(ACTION_STOP);
        PendingIntent stopPi = PendingIntent.getService(this, 2, stopIntent, piFlags);

        Notification.Builder builder;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            builder = new Notification.Builder(this, CHANNEL_ID);
        } else {
            builder = new Notification.Builder(this);
        }
        builder.setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle("Equalizer lagi jalan")
                .setContentText(EqController.get().statusText())
                .setContentIntent(openPi)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .addAction(android.R.drawable.ic_menu_view, "Buka", openPi)
                .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Matikan", stopPi);
        return builder.build();
    }
}

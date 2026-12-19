package com.radioplayer;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Binder;
import android.os.Build;
import android.os.IBinder;

import androidx.media3.common.MediaItem;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;

/** 前台播放服务：ExoPlayer 放在服务里，切后台不被杀，通知栏可播放/暂停/停止 */
public class RadioService extends Service {
    public static final String ACTION_UPDATE = "com.radioplayer.UPDATE";
    public static final String ACTION_PLAY_PAUSE = "com.radioplayer.PLAY_PAUSE";
    public static final String ACTION_STOP = "com.radioplayer.STOP";

    private static final String CHANNEL_ID = "radio_playback";
    private static final int NOTIF_ID = 1001;

    private ExoPlayer player;
    private String currentName = "";
    private boolean prepared = false;

    public class RadioBinder extends Binder {
        public RadioService getService() {
            return RadioService.this;
        }
    }
    private final RadioBinder binder = new RadioBinder();

    private final BroadcastReceiver controlReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context ctx, Intent intent) {
            String a = intent.getAction();
            if (ACTION_PLAY_PAUSE.equals(a)) {
                togglePlayPause();
            } else if (ACTION_STOP.equals(a)) {
                stopPlayback();
            }
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        player = new ExoPlayer.Builder(this).build();
        player.addListener(new Player.Listener() {
            @Override
            public void onIsPlayingChanged(boolean isPlaying) {
                broadcastUpdate();
                refreshNotification();
            }
        });

        IntentFilter filter = new IntentFilter();
        filter.addAction(ACTION_PLAY_PAUSE);
        filter.addAction(ACTION_STOP);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(controlReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(controlReceiver, filter);
        }
        createChannel();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return binder;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        // Android 8+ 要求前台服务启动后 5 秒内调用 startForeground，否则 ANR
        startForeground(NOTIF_ID, buildNotification());
        return START_STICKY;
    }

    /** 开始播放指定电台 */
    public void play(String url, String name) {
        currentName = (name == null) ? "" : name;
        player.setMediaItem(MediaItem.fromUri(url));
        player.prepare();
        player.setPlayWhenReady(true);
        prepared = true;
        startForeground(NOTIF_ID, buildNotification());
        broadcastUpdate();
    }

    public void togglePlayPause() {
        if (player == null) return;
        if (player.isPlaying()) {
            player.pause();
        } else if (prepared) {
            player.play();
        }
        broadcastUpdate();
        refreshNotification();
    }

    public void resume() {
        if (player != null && prepared) player.play();
        broadcastUpdate();
        refreshNotification();
    }

    public void stopPlayback() {
        if (player != null) {
            player.stop();
            prepared = false;
        }
        currentName = "";
        broadcastUpdate();
        refreshNotification();
    }

    public boolean isPlaying() {
        return player != null && player.isPlaying();
    }

    public boolean hasTrack() {
        return prepared;
    }

    public String getCurrentName() {
        return currentName;
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL_ID, getString(R.string.channel_name),
                    NotificationManager.IMPORTANCE_LOW);
            NotificationManager nm =
                    (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            nm.createNotificationChannel(ch);
        }
    }

    private PendingIntent actionIntent(String action) {
        Intent i = new Intent(action);
        i.setPackage(getPackageName());
        int flag = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) flag |= PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getBroadcast(this, action.hashCode(), i, flag);
    }

    private Notification buildNotification() {
        Notification.Builder b = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);
        b.setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle(getString(R.string.notification_title))
                .setContentText(currentName.isEmpty()
                        ? getString(R.string.no_station) : currentName)
                .setOngoing(true)
                .setOnlyAlertOnce(true);

        Intent open = new Intent(this, MainActivity.class);
        int flag = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) flag |= PendingIntent.FLAG_IMMUTABLE;
        b.setContentIntent(PendingIntent.getActivity(this, 0, open, flag));
        b.addAction(android.R.drawable.ic_media_play,
                getString(R.string.play), actionIntent(ACTION_PLAY_PAUSE));
        b.addAction(android.R.drawable.ic_menu_close_clear_cancel,
                getString(R.string.stop), actionIntent(ACTION_STOP));
        return b.build();
    }

    private void refreshNotification() {
        NotificationManager nm =
                (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        nm.notify(NOTIF_ID, buildNotification());
    }

    private void broadcastUpdate() {
        sendBroadcast(new Intent(ACTION_UPDATE).setPackage(getPackageName()));
    }

    @Override
    public void onDestroy() {
        if (player != null) {
            player.release();
            player = null;
        }
        unregisterReceiver(controlReceiver);
        super.onDestroy();
    }
}

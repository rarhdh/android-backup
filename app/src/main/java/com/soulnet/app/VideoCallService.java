package com.soulnet.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;
import android.util.Log;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

public class VideoCallService extends Service {
    private static final String TAG = "VideoCallService";
    private static final String CHANNEL_ID = "video_call_foreground";
    private static final String CHANNEL_NAME = "视频通话";
    private static final int NOTIFICATION_ID = 8888;

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannel();
        Log.d(TAG, "✅ VideoCallService 已创建");
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) {
            Log.d(TAG, "系统重启 Service，但 App 可能已退出，停止");
            stopSelf();
            return START_NOT_STICKY;
        }

        startForegroundWithNotification(); // ✅ 现在它找得到这个方法了
        Log.d(TAG, "✅ 视频通话前台服务已启动");
        return START_NOT_STICKY;
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onDestroy() {
        Log.d(TAG, "🛑 视频通话前台服务已停止");
        stopForeground(true);
        super.onDestroy();
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) {
                NotificationChannel channel = new NotificationChannel(
                        CHANNEL_ID,
                        CHANNEL_NAME,
                        NotificationManager.IMPORTANCE_LOW
                );
                channel.setDescription("视频通话进行中的前台服务通知");
                channel.setShowBadge(false);
                manager.createNotificationChannel(channel);
            }
        }
    }

    // ✅ 这就是刚才报错说找不到的方法，现在补上了
    private void startForegroundWithNotification() {
        Intent notificationIntent = new Intent(this, MainActivity.class);
        PendingIntent pendingIntent = PendingIntent.getActivity(
                this, 0, notificationIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        Notification notification = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle("SoulNet 视频通话")
                .setContentText("正在通话中...")
                .setSmallIcon(android.R.drawable.ic_menu_call)
                .setContentIntent(pendingIntent)
                .setOngoing(true) // 不可滑动清除
                .build();

        startForeground(NOTIFICATION_ID, notification);
    }
}
package com.soulnet.app;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.util.Log;
import android.webkit.GeolocationPermissions;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;

import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.core.app.ActivityCompat;
import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;

import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {

    private static final int LOCATION_PERMISSION_REQUEST_CODE = 100;
    private static final int NOTIFICATION_PERMISSION_REQUEST_CODE = 200;
    private static final int CAMERA_PERMISSION_REQUEST_CODE = 300;
    private static final int MIC_PERMISSION_REQUEST_CODE = 400;

    private static final String TAG = "MainActivity";
    private static final String CHANNEL_ID = "soulnet_notification_channel";
    private static final String CHANNEL_NAME = "SoulNet 通知";

    private android.webkit.ValueCallback<Uri[]> filePathCallback;
    private static final int FILE_CHOOSER_RESULT_CODE = 10001;

    // ✅ 保存临时授权请求
    private android.webkit.PermissionRequest pendingPermissionRequest = null;

    // ✅ 后台标记（避免重复派发 app:foreground）
    private boolean isInBackground = false;

    private View customView;
    private WebChromeClient.CustomViewCallback customViewCallback;

    private void startVideoCallServiceInternal() {
        try {
            Intent intent = new Intent(MainActivity.this, VideoCallService.class);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                MainActivity.this.startForegroundService(intent);
            } else {
                MainActivity.this.startService(intent);
            }
            Log.d(TAG, "✅ 前台服务已启动");
        } catch (Exception e) {
            Log.e(TAG, "❌ 启动前台服务失败: " + e.getMessage(), e);
        }
    }

    // ============================================================
    // ✅ Native Bridge - 供 JavaScript 调用
    // ============================================================
    public class NativeBridge {

        @JavascriptInterface
        public void showNotification(String title, String body, String data) {
            Log.d(TAG, "📨 收到通知请求: " + title + " - " + body);
            sendSystemNotification(title, body, data);
        }

        @JavascriptInterface
        public void requestPermission() {
            Log.d(TAG, "📨 请求通知权限");
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ActivityCompat.requestPermissions(
                        MainActivity.this,
                        new String[]{Manifest.permission.POST_NOTIFICATIONS},
                        NOTIFICATION_PERMISSION_REQUEST_CODE
                );
            }
        }

        @JavascriptInterface
        public boolean hasPermission() {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                return ContextCompat.checkSelfPermission(
                        MainActivity.this,
                        Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED;
            }
            return true;
        }

        @JavascriptInterface
        public void requestLocationPermission() {
            Log.d(TAG, "📍 请求系统定位权限");
            requestLocationPermissionInternal();
        }

        @JavascriptInterface
        public boolean hasLocationPermission() {
            return ContextCompat.checkSelfPermission(
                    MainActivity.this,
                    Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED;
        }

        @JavascriptInterface
        public void openLocationSettings() {
            try {
                Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                intent.setData(Uri.parse("package:" + getPackageName()));
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(intent);
            } catch (Exception e) {
                Log.e(TAG, "打开设置失败", e);
            }
        }

        @JavascriptInterface
        public void openAppSettings() {
            openAppSettingsInternal();
        }

        @JavascriptInterface
        public void openSettings() {
            openAppSettingsInternal();
        }

        @JavascriptInterface
        public void requestCameraPermission() {
            Log.d(TAG, "📷 请求摄像头权限");
            if (ContextCompat.checkSelfPermission(MainActivity.this, Manifest.permission.CAMERA)
                    != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(
                        MainActivity.this,
                        new String[]{Manifest.permission.CAMERA},
                        CAMERA_PERMISSION_REQUEST_CODE
                );
            }
        }

        @JavascriptInterface
        public void requestMicPermission() {
            Log.d(TAG, "🎤 请求麦克风权限");
            if (ContextCompat.checkSelfPermission(MainActivity.this, Manifest.permission.RECORD_AUDIO)
                    != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(
                        MainActivity.this,
                        new String[]{Manifest.permission.RECORD_AUDIO},
                        MIC_PERMISSION_REQUEST_CODE
                );
            }
        }

        @JavascriptInterface
        public boolean hasCameraPermission() {
            return ContextCompat.checkSelfPermission(MainActivity.this, Manifest.permission.CAMERA)
                    == PackageManager.PERMISSION_GRANTED;
        }

        @JavascriptInterface
        public boolean hasMicPermission() {
            return ContextCompat.checkSelfPermission(MainActivity.this, Manifest.permission.RECORD_AUDIO)
                    == PackageManager.PERMISSION_GRANTED;
        }

        // ✅ 启动视频通话前台服务（会先确保通知权限）
        @JavascriptInterface
        public void startVideoCallService() {
            Log.d(TAG, "🎥 启动视频通话前台服务");

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                if (ContextCompat.checkSelfPermission(
                        MainActivity.this, Manifest.permission.POST_NOTIFICATIONS)
                        != PackageManager.PERMISSION_GRANTED) {

                    Log.w(TAG, "⚠️ 通知权限未授予，先申请权限");
                    ActivityCompat.requestPermissions(
                            MainActivity.this,
                            new String[]{Manifest.permission.POST_NOTIFICATIONS},
                            NOTIFICATION_PERMISSION_REQUEST_CODE
                    );
                    return;
                }
            }

            startVideoCallServiceInternal();
        }

        @JavascriptInterface
        public void stopVideoCallService() {
            Log.d(TAG, "🎥 停止视频通话前台服务");
            try {
                Intent intent = new Intent(MainActivity.this, VideoCallService.class);
                MainActivity.this.stopService(intent);
            } catch (Exception e) {
                Log.e(TAG, "❌ 停止前台服务失败: " + e.getMessage(), e);
            }
        }

        @JavascriptInterface
        public String getDeviceInfo() {
            return "Android " + Build.VERSION.RELEASE + " (" + Build.MODEL + ")";
        }

        @JavascriptInterface
        public void share(String title, String text, String url) {
            Log.d(TAG, "📤 收到分享请求: " + title + " - " + url);
            runOnUiThread(() -> {
                try {
                    Intent shareIntent = new Intent(Intent.ACTION_SEND);
                    shareIntent.setType("text/plain");
                    shareIntent.putExtra(Intent.EXTRA_SUBJECT, title);
                    shareIntent.putExtra(Intent.EXTRA_TEXT, text + "\n" + url);
                    Intent chooser = Intent.createChooser(shareIntent, "分享到");
                    chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(chooser);
                    Log.d(TAG, "✅ 分享面板已打开");
                } catch (Exception e) {
                    Log.e(TAG, "❌ 分享失败: " + e.getMessage(), e);
                }
            });
        }

        @JavascriptInterface
        public void closeApp() {
            Log.d(TAG, "👋 收到关闭 App 请求");
            runOnUiThread(() -> {
                try {
                    moveTaskToBack(true);   // ✅ 最小化到后台
                } catch (Exception e) {
                    Log.e(TAG, "最小化失败", e);
                }
            });
        }

        @JavascriptInterface
        public void shareImage(String title, String text, String imageUrl) {
            Log.d(TAG, "📤 收到图片分享请求: " + title + " - " + imageUrl);
            runOnUiThread(() -> {
                try {
                    Intent shareIntent = new Intent(Intent.ACTION_SEND);
                    shareIntent.setType("image/*");
                    shareIntent.putExtra(Intent.EXTRA_SUBJECT, title);
                    shareIntent.putExtra(Intent.EXTRA_TEXT, text);
                    Intent chooser = Intent.createChooser(shareIntent, "分享图片到");
                    chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(chooser);
                } catch (Exception e) {
                    Log.e(TAG, "❌ 分享图片失败: " + e.getMessage(), e);
                }
            });
        }
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        // 1. 注册指纹插件
        registerPlugin(NativeFingerprintPlugin.class);

        // 2. 调用父类 onCreate
        super.onCreate(savedInstanceState);

        // 3. 初始化
        createNotificationChannel();
        setupWebView();
        setupNativeBridge();

        // ✅ 4. 启动时检查并主动申请定位权限（新增）
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this,
                    new String[]{
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                    },
                    LOCATION_PERMISSION_REQUEST_CODE);
        }

        Log.d(TAG, "✅ MainActivity onCreate completed");
    }

    @Override
    public void onPause() {
        super.onPause();
        // ✅ 用 onPause 更早触发，避免 WebView 被冻结后事件送不到
        if (!isChangingConfigurations()) {
            isInBackground = true;
            notifyWebView("app:background");
            Log.d(TAG, "📴 App 进入后台，通知 WebView 暂停视频");
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (isInBackground) {
            isInBackground = false;
            notifyWebView("app:foreground");
            Log.d(TAG, "📱 App 回到前台，通知 WebView 恢复视频");
        }
    }

    @Override
    public void onBackPressed() {
        // 如果当前有全屏视频，优先退出全屏，不退出 App
        if (customView != null) {
            if (customViewCallback != null) {
                customViewCallback.onCustomViewHidden();
            }
            return;
        }

        // 如果没有全屏视频，执行 Capacitor 的默认返回逻辑
        super.onBackPressed();
    }

    @Override
    public void onDestroy() {
        Log.d(TAG, "MainActivity onDestroy（不停 Service，交给 onTaskRemoved）");
        super.onDestroy();
    }

    public void onTaskRemoved(Intent rootIntent) {
        Log.d(TAG, "App 从最近任务移除，停止前台服务");
        try {
            stopService(new Intent(this, VideoCallService.class));
        } catch (Exception e) {
            Log.e(TAG, "停止服务失败", e);
        }
        // ✅ 把 super.onTaskRemoved(rootIntent); 这一行删掉！删掉！删掉！
    }

    // ============================================================
    // ✅ 向前端派发事件
    // ============================================================

    private void notifyWebView(String eventName) {
        try {
            WebView webView = bridge.getWebView();
            if (webView != null) {
                // ✅ 直接 evaluateJavascript，不 post，争取在冻结前执行
                String js = String.format(
                        "window.dispatchEvent(new CustomEvent('%s'));",
                        eventName
                );
                webView.evaluateJavascript(js, null);
                Log.d(TAG, "✅ 已派发事件: " + eventName);
            } else {
                Log.w(TAG, "⚠️ WebView 为 null，无法派发: " + eventName);
            }
        } catch (Exception e) {
            Log.e(TAG, "notifyWebView 失败: " + eventName, e);
        }
    }

    // ============================================================
    // ✅ 打开 App 设置页
    // ============================================================

    private void openAppSettingsInternal() {
        try {
            Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            intent.setData(Uri.parse("package:" + getPackageName()));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
            Log.d(TAG, "✅ 已打开 App 设置页");
        } catch (Exception e) {
            Log.e(TAG, "❌ 打开设置页失败: " + e.getMessage(), e);
            try {
                Intent fallback = new Intent(Settings.ACTION_SETTINGS);
                fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(fallback);
            } catch (Exception e2) {
                Log.e(TAG, "❌ 兜底打开设置也失败: " + e2.getMessage(), e2);
            }
        }
    }

    // ============================================================
    // ✅ 通知通道（Android 8+）
    // ============================================================

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                NotificationManager manager =
                        (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
                NotificationChannel channel = new NotificationChannel(
                        CHANNEL_ID,
                        CHANNEL_NAME,
                        NotificationManager.IMPORTANCE_HIGH
                );
                channel.setDescription("SoulNet 系统通知，包括消息、点赞、评论等");
                channel.enableVibration(true);
                channel.enableLights(true);
                channel.setLightColor(0xFF22D3EE);
                manager.createNotificationChannel(channel);
                Log.d(TAG, "✅ 通知通道已创建");
            } catch (Exception e) {
                Log.e(TAG, "❌ 创建通知通道失败: " + e.getMessage());
            }
        }
    }

    // ============================================================
    // ✅ WebView 配置
    // ============================================================

    private void setupWebView() {
        try {
            WebView webView = bridge.getWebView();
            if (webView == null) {
                Log.e(TAG, "❌ WebView is null!");
                return;
            }

            WebView.setWebContentsDebuggingEnabled(true);
            Log.d(TAG, "✅ WebView debugging enabled");

            WebSettings settings = webView.getSettings();
            settings.setDomStorageEnabled(true);
            settings.setJavaScriptEnabled(true);
            settings.setAllowFileAccess(true);
            settings.setAllowContentAccess(true);
            settings.setLoadWithOverviewMode(true);
            settings.setUseWideViewPort(true);
            settings.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
            settings.setGeolocationEnabled(true);
            settings.setGeolocationDatabasePath(getFilesDir().getPath());
            settings.setMediaPlaybackRequiresUserGesture(false);

            webView.setWebChromeClient(new WebChromeClient() {
                @Override
                public boolean onConsoleMessage(android.webkit.ConsoleMessage consoleMessage) {
                    Log.d(TAG, "Console: " + consoleMessage.message() + " -- From line "
                            + consoleMessage.lineNumber() + " of " + consoleMessage.sourceId());
                    return true; // ✅ 必须返回 true
                }

                @Override
                public void onGeolocationPermissionsShowPrompt(
                        String origin, GeolocationPermissions.Callback callback) {
                    callback.invoke(origin, true, false);
                    Log.d(TAG, "✅ Geolocation permission granted for: " + origin);
                }

                @Override
                public void onPermissionRequest(android.webkit.PermissionRequest request) {
                    Log.d(TAG, "📷 onPermissionRequest called: " + request.getOrigin());

                    String[] resources = request.getResources();
                    boolean hasCamera = false;
                    boolean hasAudio = false;

                    for (String resource : resources) {
                        Log.d(TAG, "  Requested resource: " + resource);
                        if (android.webkit.PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(resource)) {
                            hasCamera = true;
                        }
                        if (android.webkit.PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(resource)) {
                            hasAudio = true;
                        }
                    }

                    boolean systemHasCamera = ContextCompat.checkSelfPermission(
                            MainActivity.this, Manifest.permission.CAMERA)
                            == PackageManager.PERMISSION_GRANTED;
                    boolean systemHasMic = ContextCompat.checkSelfPermission(
                            MainActivity.this, Manifest.permission.RECORD_AUDIO)
                            == PackageManager.PERMISSION_GRANTED;

                    if (hasCamera && !systemHasCamera) {
                        pendingPermissionRequest = request;
                        ActivityCompat.requestPermissions(
                                MainActivity.this,
                                new String[]{Manifest.permission.CAMERA},
                                CAMERA_PERMISSION_REQUEST_CODE
                        );
                        return;
                    }

                    if (hasAudio && !systemHasMic) {
                        pendingPermissionRequest = request;
                        ActivityCompat.requestPermissions(
                                MainActivity.this,
                                new String[]{Manifest.permission.RECORD_AUDIO},
                                MIC_PERMISSION_REQUEST_CODE
                        );
                        return;
                    }

                    if (hasCamera || hasAudio) {
                        request.grant(resources);
                        Log.d(TAG, "✅ Camera/Microphone permissions granted");
                    } else {
                        request.deny();
                        Log.d(TAG, "❌ Unknown permission request, denied");
                    }
                }

                // 处理前端 <input type="file"> 点击
                @Override
                public boolean onShowFileChooser(
                        WebView webView,
                        android.webkit.ValueCallback<Uri[]> filePathCallback,
                        FileChooserParams fileChooserParams) {

                    Log.d(TAG, "📁 前端请求打开相册/文件选择器");

                    // 如果之前有未处理完的请求，先取消掉
                    if (MainActivity.this.filePathCallback != null) {
                        MainActivity.this.filePathCallback.onReceiveValue(null);
                    }
                    MainActivity.this.filePathCallback = filePathCallback;

                    try {
                        // 调起系统文件选择器（支持传入 mime type，比如 image/*）
                        Intent intent = fileChooserParams.createIntent();
                        startActivityForResult(intent, FILE_CHOOSER_RESULT_CODE);
                    } catch (android.content.ActivityNotFoundException e) {
                        MainActivity.this.filePathCallback = null;
                        Log.e(TAG, "❌ 无法打开文件选择器", e);
                        return false;
                    }
                    return true;
                }

                @Override
                public void onPermissionRequestCanceled(android.webkit.PermissionRequest request) {
                    Log.d(TAG, "❌ Permission request canceled: " + request.getOrigin());
                    if (pendingPermissionRequest == request) {
                        pendingPermissionRequest = null;
                    }
                }

                @Override
                public void onShowCustomView(View view, WebChromeClient.CustomViewCallback callback) {
                    if (customView != null) {
                        callback.onCustomViewHidden();
                        return;
                    }
                    customView = view;
                    customViewCallback = callback;

                    // ✅ 新增 1：进入全屏时，强制设为横屏（如果你希望它能自动旋转，也可以用 SCREEN_ORIENTATION_SENSOR_LANDSCAPE）
                    setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);

                    // 把原生视频控件添加到底部，铺满屏幕
                    FrameLayout decor = (FrameLayout) getWindow().getDecorView();
                    // 建议把背景设为黑色，这样就算视频比例没撑满，留白也是黑色的
                    decor.setBackgroundColor(android.graphics.Color.BLACK);

                    decor.addView(customView, new FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                    ));

                    // 隐藏其他内容（比如网页）
                    bridge.getWebView().setVisibility(View.GONE);

                    // ✅ 新增 2：隐藏状态栏和导航栏，解决顶部/左侧留白
                    View decorView = getWindow().getDecorView();
                    decorView.setSystemUiVisibility(
                            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                                    | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                                    | View.SYSTEM_UI_FLAG_FULLSCREEN
                    );
                }

                // ✅ 核心修复：退出全屏
                @Override
                public void onHideCustomView() {
                    if (customView == null) return;

                    FrameLayout decor = (FrameLayout) getWindow().getDecorView();
                    decor.removeView(customView);
                    decor.setBackgroundColor(0); // 恢复背景色
                    customView = null;
                    if (customViewCallback != null) {
                        customViewCallback.onCustomViewHidden();
                        customViewCallback = null;
                    }

                    // 恢复网页
                    bridge.getWebView().setVisibility(View.VISIBLE);

                    // ✅ 新增 3：退出全屏时，恢复竖屏
                    setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);

                    // ✅ 新增 4：恢复系统状态栏和导航栏
                    View decorView = getWindow().getDecorView();
                    decorView.setSystemUiVisibility(
                            View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    );
                }

            });

            Log.d(TAG, "✅ WebView setup completed");

        } catch (Exception e) {
            Log.e(TAG, "❌ setupWebView error: " + e.getMessage(), e);
        }
    }

    // ============================================================
    // ✅ Native Bridge 注入
    // ============================================================

    private void setupNativeBridge() {
        try {
            WebView webView = bridge.getWebView();
            if (webView != null) {
                webView.addJavascriptInterface(new NativeBridge(), "SoulNetNative");
                Log.d(TAG, "✅ Native Bridge 已注入");
            }
        } catch (Exception e) {
            Log.e(TAG, "❌ setupNativeBridge error: " + e.getMessage(), e);
        }
    }

    // ============================================================
    // ✅ 发送系统通知
    // ============================================================

    private void sendSystemNotification(String title, String body, String data) {
        try {
            Intent intent = new Intent(this, MainActivity.class);
            intent.putExtra("notification_data", data);
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);

            PendingIntent pendingIntent = PendingIntent.getActivity(
                    this,
                    0,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
            );

            NotificationCompat.Builder builder = new NotificationCompat.Builder(this, CHANNEL_ID)
                    .setSmallIcon(android.R.drawable.ic_dialog_info)
                    .setContentTitle(title)
                    .setContentText(body)
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setAutoCancel(true)
                    .setContentIntent(pendingIntent)
                    .setDefaults(NotificationCompat.DEFAULT_ALL);

            NotificationManager manager =
                    (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            manager.notify((int) System.currentTimeMillis(), builder.build());
            Log.d(TAG, "✅ 系统通知已发送: " + title);

        } catch (Exception e) {
            Log.e(TAG, "❌ 发送通知失败: " + e.getMessage(), e);
        }
    }

    // ============================================================
    // ✅ 权限请求
    // ============================================================

    private void requestLocationPermissionInternal() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this,
                    new String[]{
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                    },
                    LOCATION_PERMISSION_REQUEST_CODE);
        }
    }

    @Override
    public void onRequestPermissionsResult(
            int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);

        if (requestCode == LOCATION_PERMISSION_REQUEST_CODE) {
            boolean granted = grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            Log.d(TAG, granted ? "✅ Location permission granted" : "⚠️ Location permission denied");

            // ✅ 广播给 WebView
            if (bridge != null && bridge.getWebView() != null) {
                String eventName = granted ? "location:permission:granted" : "location:permission:denied";
                String js = "window.dispatchEvent(new CustomEvent('" + eventName + "'))";
                bridge.getWebView().evaluateJavascript(js, null);
            }
        }

        if (requestCode == NOTIFICATION_PERMISSION_REQUEST_CODE) {
            if (grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                Log.d(TAG, "✅ Notification permission granted");
                startVideoCallServiceInternal();

                if (bridge != null && bridge.getWebView() != null) {
                    bridge.getWebView().loadUrl(
                            "javascript:window.dispatchEvent("
                                    + "new CustomEvent('notification:permission:granted'))");
                }
            } else {
                Log.w(TAG, "⚠️ Notification permission denied");
                if (bridge != null && bridge.getWebView() != null) {
                    bridge.getWebView().loadUrl(
                            "javascript:window.dispatchEvent("
                                    + "new CustomEvent('notification:permission:denied'))");
                }
            }
        }

        if (requestCode == CAMERA_PERMISSION_REQUEST_CODE) {
            boolean granted = grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            Log.d(TAG, "📷 Camera permission result: " + granted);

            if (pendingPermissionRequest != null) {
                if (granted) {
                    pendingPermissionRequest.grant(
                            pendingPermissionRequest.getResources());
                } else {
                    pendingPermissionRequest.deny();
                }
                pendingPermissionRequest = null;
            }
        }

        if (requestCode == MIC_PERMISSION_REQUEST_CODE) {
            boolean granted = grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            Log.d(TAG, "🎤 Mic permission result: " + granted);

            if (pendingPermissionRequest != null) {
                if (granted) {
                    pendingPermissionRequest.grant(
                            pendingPermissionRequest.getResources());
                } else {
                    pendingPermissionRequest.deny();
                }
                pendingPermissionRequest = null;
            }
        }
    }

    // 处理相册返回的结果
    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == FILE_CHOOSER_RESULT_CODE) {
            if (filePathCallback != null) {
                // 解析用户选择的文件 URI 并回传给 WebView
                filePathCallback.onReceiveValue(
                        WebChromeClient.FileChooserParams.parseResult(resultCode, data)
                );
                filePathCallback = null;
            }
            return;
        }
        // 别忘了调用 super，否则 Capacitor 的其他功能可能失效
        super.onActivityResult(requestCode, resultCode, data);
    }
}
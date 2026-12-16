package com.soulnet.app;

import android.content.Intent;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.WindowManager;
import android.widget.TextView;
import android.widget.VideoView;

import androidx.appcompat.app.AppCompatActivity;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class SplashActivity extends AppCompatActivity {

    private static final String TAG = "SplashActivity";

    private VideoView splashVideo;
    private TextView versionText;
    private TextView loadingStatusText;

    private Handler handler = new Handler(Looper.getMainLooper());
    private boolean isNavigated = false;

    private void fetchServerVersion() {
        new Thread(() -> {
            try {
                java.net.URL url = new java.net.URL("https://soulnet.fun/app-dist/version.json");
                java.net.HttpURLConnection conn = (java.net.HttpURLConnection) url.openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(3000);
                conn.setReadTimeout(3000);

                if (conn.getResponseCode() == 200) {
                    java.io.BufferedReader in = new java.io.BufferedReader(new java.io.InputStreamReader(conn.getInputStream()));
                    StringBuilder response = new StringBuilder();
                    String inputLine;
                    while ((inputLine = in.readLine()) != null) {
                        response.append(inputLine);
                    }
                    in.close();

                    // 解析 JSON 拿 version
                    org.json.JSONObject json = new org.json.JSONObject(response.toString());
                    final String remoteVersion = json.optString("version");

                    if (remoteVersion != null && !remoteVersion.isEmpty()) {
                        runOnUiThread(() -> {
                            versionText.setText("V" + remoteVersion);
                        });
                    }
                }
            } catch (Exception e) {
                Log.e(TAG, "拉取服务器版本号失败", e);
            }
        }).start();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // ✅ 设置全屏
        getWindow().setFlags(
                WindowManager.LayoutParams.FLAG_FULLSCREEN,
                WindowManager.LayoutParams.FLAG_FULLSCREEN
        );

        setContentView(R.layout.activity_splash);

        // 绑定 UI 控件
        splashVideo = findViewById(R.id.splashVideo);
        versionText = findViewById(R.id.versionText);
        loadingStatusText = findViewById(R.id.loadingStatusText);

        // 动态读取并显示 H5 版本号
        // 先显示本地内置的版本号（防断网）
        String localVersion = getH5VersionFromAssets();
        versionText.setText("V" + localVersion);

        //  异步拉取服务器的 version.json，成功则覆盖显示
        fetchServerVersion();

        loadingStatusText.setText("正在连接 Neo-Reality...");

        // 准备并随机播放本地视频
        playSplashVideo();
    }

    private void playSplashVideo() {
        try {
            // ✅ 获取随机视频资源 ID
            int videoResourceId = getRandomVideoResource();

            // 获取对应资源的 URI
            Uri videoUri = Uri.parse("android.resource://" + getPackageName() + "/" + videoResourceId);
            splashVideo.setVideoURI(videoUri);

            splashVideo.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
                @Override
                public void onPrepared(MediaPlayer mp) {
                    mp.setLooping(false);
                    // ✅ 如果你的视频比例和手机屏幕不一样，取消下面这行的注释以铺满全屏
                    // mp.setVideoScalingMode(MediaPlayer.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING);
                    splashVideo.start();

                    // ✅ 超时兜底保护（设置 6 秒强制跳转，无论视频是几秒）
                    handler.postDelayed(SplashActivity.this::navigateToMain, 6000);
                }
            });

            splashVideo.setOnCompletionListener(mp -> navigateToMain());

            splashVideo.setOnErrorListener((mp, what, extra) -> {
                Log.e(TAG, "视频播放失败，错误码：" + what);
                navigateToMain();
                return true;
            });

        } catch (Exception e) {
            Log.e(TAG, "视频初始化异常", e);
            navigateToMain();
        }
    }

    /**
     * ✅ 随机获取一个视频资源 ID
     */
    private int getRandomVideoResource() {
        // 把所有的视频资源 ID 放到一个数组里
        int[] videoResources = {
                R.raw.splash_video_1,
                R.raw.splash_video_2
                // 如果以后有更多，继续往这里加，比如 R.raw.splash_video_3
        };

        // 生成 0 到 数组长度-1 的随机索引
        int randomIndex = new Random().nextInt(videoResources.length);
        Log.d(TAG, "随机播放视频 Index: " + randomIndex);

        return videoResources[randomIndex];
    }

    /**
     * 跳转到主界面
     */
    private void navigateToMain() {
        if (isNavigated || isFinishing() || isDestroyed()) return;
        isNavigated = true;

        Intent intent = new Intent(SplashActivity.this, MainActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        finish();
    }

    /**
     * 从 assets 中读取 H5 打包注入的版本号
     */
    private String getH5VersionFromAssets() {
        try {
            InputStream is = getAssets().open("public/index.html");
            BufferedReader reader = new BufferedReader(new InputStreamReader(is, "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line);
            }
            reader.close();

            Pattern pattern = Pattern.compile("<meta\\s+name=\"app-version\"\\s+content=\"([^\"]+)\"");
            Matcher matcher = pattern.matcher(sb.toString());

            if (matcher.find()) {
                return matcher.group(1);
            }
        } catch (Exception e) {
            Log.e(TAG, "读取 H5 版本号失败", e);
        }
        return "1.0.0";
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        handler.removeCallbacksAndMessages(null);
        if (splashVideo != null) {
            splashVideo.stopPlayback();
        }
    }
}
package com.soulnet.app;

import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import androidx.annotation.NonNull;
import androidx.biometric.BiometricManager;
import androidx.biometric.BiometricPrompt;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.FragmentActivity;

import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.ECGenParameterSpec;

@CapacitorPlugin(name = "NativeFingerprint")
public class NativeFingerprintPlugin extends Plugin {

    private static final String KEYSTORE_PROVIDER = "AndroidKeyStore";

    @PluginMethod
    public void isAvailable(PluginCall call) {
        BiometricManager biometricManager = BiometricManager.from(getContext());
        int authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG;
        int canAuthenticate = biometricManager.canAuthenticate(authenticators);

        JSObject ret = new JSObject();
        ret.put("available", canAuthenticate == BiometricManager.BIOMETRIC_SUCCESS);
        ret.put("code", canAuthenticate);
        call.resolve(ret);
    }

    @PluginMethod
    public void hasKey(PluginCall call) {
        String alias = call.getString("alias");
        try {
            KeyStore keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER);
            keyStore.load(null);
            JSObject ret = new JSObject();
            ret.put("exists", keyStore.containsAlias(alias));
            call.resolve(ret);
        } catch (Exception e) {
            call.reject("检查Key失败", e);
        }
    }

    @PluginMethod
    public void createKey(PluginCall call) {
        String alias = call.getString("alias");
        try {
            KeyStore keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER);
            keyStore.load(null);
            if (keyStore.containsAlias(alias)) {
                PublicKey publicKey = keyStore.getCertificate(alias).getPublicKey();
                returnPublicKey(call, publicKey);
                return;
            }

            KeyPairGenerator kpg = KeyPairGenerator.getInstance(
                    KeyProperties.KEY_ALGORITHM_EC, KEYSTORE_PROVIDER);

            KeyGenParameterSpec spec = new KeyGenParameterSpec.Builder(
                    alias,
                    KeyProperties.PURPOSE_SIGN | KeyProperties.PURPOSE_VERIFY)
                    .setDigests(KeyProperties.DIGEST_SHA256)
                    .setAlgorithmParameterSpec(new ECGenParameterSpec("secp256r1")) // ES256
                    .setUserAuthenticationRequired(true)
                    .setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG)
                    .build();

            kpg.initialize(spec);
            KeyPair kp = kpg.generateKeyPair();
            returnPublicKey(call, kp.getPublic());
        } catch (Exception e) {
            call.reject("生成Key失败", e);
        }
    }

    @PluginMethod
    public void sign(PluginCall call) {
        String alias = call.getString("alias");
        String challenge = call.getString("challenge");
        String title = call.getString("title", "验证指纹");

        FragmentActivity activity = (FragmentActivity) getActivity();
        activity.runOnUiThread(() -> {
            BiometricPrompt.PromptInfo promptInfo = new BiometricPrompt.PromptInfo.Builder()
                    .setTitle(title)
                    .setNegativeButtonText("取消")
                    .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
                    .build();

            BiometricPrompt biometricPrompt = new BiometricPrompt(activity, ContextCompat.getMainExecutor(getContext()),
                    new BiometricPrompt.AuthenticationCallback() {
                        @Override
                        public void onAuthenticationSucceeded(@NonNull BiometricPrompt.AuthenticationResult result) {
                            super.onAuthenticationSucceeded(result);
                            try {
                                KeyStore keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER);
                                keyStore.load(null);
                                PrivateKey privateKey = (PrivateKey) keyStore.getKey(alias, null);

                                // 使用 SHA256withECDSA 签名
                                Signature s = Signature.getInstance("SHA256withECDSA");
                                s.initSign(privateKey);
                                // ✅ 后端要求对 challenge 字符串的 UTF-8 字节签名
                                s.update(challenge.getBytes("UTF-8"));
                                byte[] signatureBytes = s.sign();

                                // ✅ Android 默认生成的就是 DER 格式的签名
                                String base64Sig = Base64.encodeToString(signatureBytes, Base64.NO_WRAP);

                                JSObject ret = new JSObject();
                                ret.put("signature", base64Sig);
                                ret.put("algorithm", "ES256");
                                call.resolve(ret);
                            } catch (Exception e) {
                                call.reject("签名失败", e);
                            }
                        }

                        @Override
                        public void onAuthenticationError(int errorCode, @NonNull CharSequence errString) {
                            super.onAuthenticationError(errorCode, errString);
                            call.reject("AUTH_ERROR: " + errString);
                        }
                    });

            biometricPrompt.authenticate(promptInfo);
        });
    }

    @PluginMethod
    public void deleteKey(PluginCall call) {
        String alias = call.getString("alias");
        try {
            KeyStore keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER);
            keyStore.load(null);
            keyStore.deleteEntry(alias);
            call.resolve();
        } catch (Exception e) {
            call.reject("删除Key失败", e);
        }
    }

    private void returnPublicKey(PluginCall call, PublicKey publicKey) {
        try {
            // ✅ publicKey.getEncoded() 返回的正是后端需要的 SPKI DER 格式
            String base64PubKey = Base64.encodeToString(publicKey.getEncoded(), Base64.NO_WRAP);
            JSObject ret = new JSObject();
            ret.put("publicKey", base64PubKey);
            ret.put("algorithm", "ES256");
            ret.put("keyFormat", "spki");
            call.resolve(ret);
        } catch (Exception e) {
            call.reject("导出公钥失败", e);
        }
    }
}
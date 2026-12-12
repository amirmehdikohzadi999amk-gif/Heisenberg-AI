package com.heisenberg.ai;

import android.app.Activity;
import android.os.Bundle;
import android.webkit.*;
import android.view.*;
import android.content.pm.PackageManager;
import android.Manifest;
import android.speech.tts.TextToSpeech;
import java.util.Locale;
import java.util.HashMap;
import java.util.Map;

public class MainActivity extends Activity {
    private WebView webView;
    private TextToSpeech tts;
    private boolean ttsReady = false;
    private final Map<String,String> callbacks = new HashMap<>();

    @Override public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        webView = new WebView(this);
        setContentView(webView);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(true);
        webView.setWebChromeClient(new WebChromeClient() {
            @Override public void onPermissionRequest(PermissionRequest request) {
                runOnUiThread(() -> {
                    String[] resources = request.getResources();
                    boolean audio = false;
                    for (String resource : resources) if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(resource)) audio = true;
                    if (audio && checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
                        request.grant(resources);
                    else request.deny();
                });
            }
        });
        webView.addJavascriptInterface(new NativeTTS(), "AndroidTTS");
        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                int result = tts.setLanguage(new Locale("fa", "IR"));
                if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                    result = tts.setLanguage(new Locale("fa"));
                }
                ttsReady = result != TextToSpeech.LANG_MISSING_DATA && result != TextToSpeech.LANG_NOT_SUPPORTED;
                tts.setSpeechRate(1.0f);
                tts.setOnUtteranceProgressListener(new android.speech.tts.UtteranceProgressListener() {
                    @Override public void onStart(String utteranceId) {}
                    @Override public void onDone(String utteranceId) { notifyJs(utteranceId, true, ""); }
                    @Override public void onError(String utteranceId) { notifyJs(utteranceId, false, "خطا در موتور تبدیل متن به گفتار اندروید"); }
                });
            }
        });
        if (android.os.Build.VERSION.SDK_INT >= 23 && checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 101);
        webView.loadUrl("file:///android_asset/index.html");
    }

    private void notifyJs(String id, boolean ok, String message) {
        String safeId = JSONObjectQuote(id);
        String safeMessage = JSONObjectQuote(message);
        runOnUiThread(() -> webView.evaluateJavascript("window.onNativeTtsDone && window.onNativeTtsDone("+safeId+","+ok+","+safeMessage+")", null));
    }
    private String JSONObjectQuote(String s) {
        if (s == null) return "null";
        return org.json.JSONObject.quote(s);
    }

    private class NativeTTS {
        @JavascriptInterface public void speakText(String text, String callbackId) {
            runOnUiThread(() -> {
                if (!ttsReady) { notifyJs(callbackId, false, "صدای فارسی در موتور TTS گوشی آماده یا پشتیبانی نمی‌شود."); return; }
                tts.stop();
                android.os.Bundle params = new android.os.Bundle();
                params.putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, callbackId);
                int result = tts.speak(text, TextToSpeech.QUEUE_FLUSH, params, callbackId);
                if (result == TextToSpeech.ERROR) notifyJs(callbackId, false, "خطا هنگام اجرای Android TextToSpeech");
            });
        }
        @JavascriptInterface public void stopText() { runOnUiThread(() -> { if (tts != null) tts.stop(); }); }
    }

    @Override public void onBackPressed() {
        if (webView != null && webView.canGoBack()) webView.goBack(); else super.onBackPressed();
    }
    @Override protected void onDestroy() {
        if (tts != null) { tts.stop(); tts.shutdown(); }
        if (webView != null) webView.destroy();
        super.onDestroy();
    }
}

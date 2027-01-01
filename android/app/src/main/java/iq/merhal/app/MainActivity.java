package iq.merhal.app;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.webkit.*;
import java.util.ArrayList;

public class MainActivity extends Activity {
    static volatile boolean visible;
    static volatile String fcm = "";
    static final String HOST = "obaidamgeed-ctrl.github.io";
    static final String BASE = "https://" + HOST + "/merhal-web/";
    private WebView web;
    private ValueCallback<Uri[]> files;
    private GeolocationPermissions.Callback geo;
    private String geoOrigin;
    private PermissionRequest mic;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().setStatusBarColor(0xFF173B75);
        getWindow().setNavigationBarColor(0xFF173B75);
        web = new WebView(this);
        setContentView(web);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setGeolocationEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        if (BuildConfig.PAGE.equals("driver.html")) web.addJavascriptInterface(new Bridge(), "Android");
        web.addJavascriptInterface(new PushBridge(), "Push");
        web.addJavascriptInterface(new CallAudio(), "CallAudio");
        com.google.firebase.messaging.FirebaseMessaging.getInstance().getToken()
            .addOnCompleteListener(t -> { if (t.isSuccessful() && t.getResult() != null) fcm = t.getResult(); });
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                if (HOST.equals(u.getHost())) return false;
                /* phone calls, WhatsApp and navigation open in their own apps */
                if (r.isForMainFrame()) { try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception e) { } return true; }
                return false;
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public void onGeolocationPermissionsShowPrompt(String origin, GeolocationPermissions.Callback cb) {
                if (!origin.contains(HOST)) { cb.invoke(origin, false, false); return; }
                if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) cb.invoke(origin, true, false);
                else { geo = cb; geoOrigin = origin; ask(); }
            }
            /* in-app voice call: only our own page may use the microphone */
            @Override public void onPermissionRequest(PermissionRequest req) {
                runOnUiThread(() -> {
                    boolean audio = false;
                    for (String x : req.getResources()) if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(x)) audio = true;
                    if (!audio || !HOST.equals(req.getOrigin().getHost())) { req.deny(); return; }
                    if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
                        req.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE});
                    else { mic = req; requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 2); }
                });
            }
            @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (files != null) files.onReceiveValue(null);
                files = cb;
                try { startActivityForResult(p.createIntent(), 7); } catch (Exception e) { files = null; return false; }
                return true;
            }
        });
        ask();
        if (saved == null || web.restoreState(saved) == null) web.loadUrl(BASE + BuildConfig.PAGE);
    }

    private void ask() {
        ArrayList<String> need = new ArrayList<>();
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            need.add(Manifest.permission.ACCESS_FINE_LOCATION);
            need.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            need.add(Manifest.permission.POST_NOTIFICATIONS);
        if (!need.isEmpty()) requestPermissions(need.toArray(new String[0]), 1);
    }

    @Override public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        if (code == 2 && mic != null) {
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) mic.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE});
            else mic.deny();
            mic = null;
        }
        if (geo != null) {
            geo.invoke(geoOrigin, checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED, false);
            geo = null;
        }
    }

    @Override protected void onActivityResult(int code, int result, Intent data) {
        if (code == 7 && files != null) { files.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result, data)); files = null; }
    }

    @Override public void onBackPressed() {
        if (web.canGoBack()) web.goBack(); else moveTaskToBack(true);
    }

    @Override protected void onSaveInstanceState(Bundle out) { super.onSaveInstanceState(out); web.saveState(out); }

    @Override protected void onResume() { super.onResume(); visible = true; }
    @Override protected void onPause() { visible = false; super.onPause(); }

    /* the page registers this phone for notifications that arrive while the app is closed */
    class PushBridge {
        @JavascriptInterface public String token() { return fcm; }
    }

    /* in-app call: route the voice like a phone call, to the earpiece or the loudspeaker */
    class CallAudio {
        @JavascriptInterface public void route(boolean speaker) { runOnUiThread(() -> audio(true, speaker)); }
        @JavascriptInterface public void stop() { runOnUiThread(() -> audio(false, false)); }
    }

    private boolean inCall;

    private void audio(boolean on, boolean speaker) {
        AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
        try {
            if (!on) {
                if (!inCall) return;
                inCall = false;
                if (Build.VERSION.SDK_INT >= 31) am.clearCommunicationDevice(); else am.setSpeakerphoneOn(false);
                am.setMode(AudioManager.MODE_NORMAL);
                setVolumeControlStream(AudioManager.USE_DEFAULT_STREAM_TYPE);
                return;
            }
            inCall = true;
            am.setMode(AudioManager.MODE_IN_COMMUNICATION);
            setVolumeControlStream(AudioManager.STREAM_VOICE_CALL);
            if (Build.VERSION.SDK_INT >= 31) {
                AudioDeviceInfo want = null;
                boolean headset = false;
                for (AudioDeviceInfo d : am.getAvailableCommunicationDevices()) {
                    int t = d.getType();
                    if (t == AudioDeviceInfo.TYPE_WIRED_HEADSET || t == AudioDeviceInfo.TYPE_WIRED_HEADPHONES || t == AudioDeviceInfo.TYPE_USB_HEADSET || t == AudioDeviceInfo.TYPE_BLUETOOTH_SCO) headset = true;
                    if (t == (speaker ? AudioDeviceInfo.TYPE_BUILTIN_SPEAKER : AudioDeviceInfo.TYPE_BUILTIN_EARPIECE)) want = d;
                }
                /* a connected headset wins over the earpiece */
                if (!speaker && headset) am.clearCommunicationDevice(); else if (want != null) am.setCommunicationDevice(want);
            } else am.setSpeakerphoneOn(speaker);
        } catch (Exception e) { }
    }

    @Override protected void onDestroy() { audio(false, false); super.onDestroy(); }

    class Bridge {
        /* called by the captain page: keep sending my place while online or on a ride */
        @JavascriptInterface public void key(String k) { TripService.key = k == null ? "" : k; }
        @JavascriptInterface public void state(boolean online, String ride, String token) {
            runOnUiThread(() -> {
                TripService.online = online;
                TripService.ride = ride == null ? 0 : Long.parseLong(ride.isEmpty() ? "0" : ride);
                TripService.token = token;
                boolean on = (online || TripService.ride > 0) && !token.isEmpty();
                Intent i = new Intent(MainActivity.this, TripService.class);
                if (!on) { stopService(i); return; }
                if (TripService.running || checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return;
                try { if (Build.VERSION.SDK_INT >= 26) startForegroundService(i); else startService(i); } catch (Exception e) { }
            });
        }
        @JavascriptInterface public void ring(String title, String text) { TripService.ring(MainActivity.this, title, text); }
    }
}

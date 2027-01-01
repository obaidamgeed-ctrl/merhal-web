package iq.merhal.app;

import android.app.*;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.*;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Runs while the captain is online, so the rider keeps seeing the car with the screen off. */
public class TripService extends Service implements LocationListener {
    static final String API = "https://nibngozxjbsogbwptpln.supabase.co/rest/v1/rpc/";
    static final String KEY = "sb_publishable_usSUhjkxTxrmS_RVPBQ-Uw_MUm7a2Iv"; /* public key, same as the web page */
    static volatile boolean online, running;
    static volatile long ride;
    static volatile String token = "";
    /* set by the page: still works after the login token expires in the background */
    static volatile String key = "";
    private final ExecutorService net = Executors.newSingleThreadExecutor();
    private PowerManager.WakeLock lock;
    private long sent, gpsAt;

    @Override public IBinder onBind(Intent i) { return null; }

    static void channel(Context c, String id, String name, int level) {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(id, name, level);
            if (level >= NotificationManager.IMPORTANCE_HIGH) { ch.enableVibration(true); ch.setVibrationPattern(new long[]{0, 400, 200, 400, 200, 400}); }
            c.getSystemService(NotificationManager.class).createNotificationChannel(ch);
        }
    }

    static Notification note(Context c, String ch, String title, String text) {
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, ch) : new Notification.Builder(c);
        PendingIntent open = PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        return b.setSmallIcon(android.R.drawable.ic_menu_mylocation).setContentTitle(title).setContentText(text).setContentIntent(open).build();
    }

    static void ring(Context c, String title, String text) {
        channel(c, "ride", "طلبات ورسائل", NotificationManager.IMPORTANCE_HIGH);
        Notification n = note(c, "ride", title, text);
        n.flags |= Notification.FLAG_AUTO_CANCEL;
        if (Build.VERSION.SDK_INT < 26) n.defaults = Notification.DEFAULT_ALL;
        c.getSystemService(NotificationManager.class).notify(2, n);
    }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        channel(this, "trip", "الكابتن متاح", NotificationManager.IMPORTANCE_LOW);
        Notification n = note(this, "trip", "كابتن مرحال شغال", "دنرسل موقعك حتى توصلك الطلبات");
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION);
            else startForeground(1, n);
            LocationManager lm = (LocationManager) getSystemService(LOCATION_SERVICE);
            lm.removeUpdates(this);
            for (String p : new String[]{LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER})
                if (lm.getAllProviders().contains(p)) lm.requestLocationUpdates(p, 1000, 0, this, Looper.getMainLooper());
            if (lock == null) { lock = ((PowerManager) getSystemService(POWER_SERVICE)).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "merhal:trip"); lock.acquire(12 * 60 * 60 * 1000L); }
            running = true;
        } catch (SecurityException e) { stopSelf(); }
        return START_NOT_STICKY;
    }

    @Override public void onLocationChanged(Location l) {
        long now = SystemClock.elapsedRealtime(), r = ride;
        /* skip rough network fixes: they would jump the car and inflate open-trip distance */
        if (l.hasAccuracy() && l.getAccuracy() > 60) return;
        /* rough network fixes between good GPS ones make the car zigzag */
        if (LocationManager.GPS_PROVIDER.equals(l.getProvider())) gpsAt = now; else if (now - gpsAt < 10000) return;
        if (now - sent < (r > 0 ? 1900 : 20000)) return;
        sent = now;
        final String t = token, k = key;
        final String fn = !k.isEmpty() ? "ping_key" : r > 0 ? "set_driver_location" : "ping_location";
        final String body = !k.isEmpty() ? String.format(Locale.US, "{\"k\":\"%s\",\"ride\":%d,\"lat\":%f,\"lng\":%f}", k, r, l.getLatitude(), l.getLongitude()) : String.format(Locale.US, r > 0 ? "{\"ride\":" + r + ",\"lat\":%f,\"lng\":%f}" : "{\"lat\":%f,\"lng\":%f}", l.getLatitude(), l.getLongitude());
        net.execute(() -> {
            try {
                HttpURLConnection h = (HttpURLConnection) new URL(API + fn).openConnection();
                h.setRequestMethod("POST"); h.setDoOutput(true); h.setConnectTimeout(10000); h.setReadTimeout(10000);
                h.setRequestProperty("apikey", KEY); if (k.isEmpty()) h.setRequestProperty("Authorization", "Bearer " + t); h.setRequestProperty("Content-Type", "application/json");
                try (OutputStream o = h.getOutputStream()) { o.write(body.getBytes("UTF-8")); }
                h.getResponseCode(); h.disconnect();
            } catch (Exception e) { }
        });
    }

    @Override public void onStatusChanged(String p, int s, Bundle b) { }
    @Override public void onProviderEnabled(String p) { }
    @Override public void onProviderDisabled(String p) { }

    @Override public void onTaskRemoved(Intent i) { stopSelf(); }

    @Override public void onDestroy() {
        running = false;
        ((LocationManager) getSystemService(LOCATION_SERVICE)).removeUpdates(this);
        if (lock != null && lock.isHeld()) lock.release();
        net.shutdown();
    }
}

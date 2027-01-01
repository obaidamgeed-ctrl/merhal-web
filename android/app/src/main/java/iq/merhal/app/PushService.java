package iq.merhal.app;

import android.app.Notification;
import android.app.NotificationManager;
import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;
import java.util.Map;

/** Shows the server's notifications, also when the app is closed. */
public class PushService extends FirebaseMessagingService {
    @Override public void onNewToken(String token) { MainActivity.fcm = token; }

    @Override public void onMessageReceived(RemoteMessage m) {
        Map<String, String> d = m.getData();
        String title = d.get("title"), text = d.get("body"), kind = d.get("kind");
        if (title == null) return;
        boolean live = "chat".equals(kind) || "call".equals(kind) || "new_ride".equals(kind) || "remind".equals(kind);
        /* the open page already rings for these */
        if (live && MainActivity.visible) return;
        TripService.channel(this, "ride", "طلبات ورسائل", NotificationManager.IMPORTANCE_HIGH);
        Notification n = TripService.note(this, "ride", title, text == null ? "" : text);
        n.flags |= Notification.FLAG_AUTO_CANCEL;
        if (android.os.Build.VERSION.SDK_INT < 26) n.defaults = Notification.DEFAULT_ALL;
        /* id 2 is shared with the page's own ring, so one event never shows twice */
        getSystemService(NotificationManager.class).notify(live ? 2 : (int) (System.currentTimeMillis() % 100000) + 10, n);
    }
}

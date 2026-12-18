package com.korazol.app;

import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import java.util.HashSet;
import java.util.Set;

// Handles the "كتم المباراة" notification action: remembers the match key
// locally so later alerts for the same match are dropped on arrival, and
// dismisses the notification that was tapped.
public class MuteMatchReceiver extends BroadcastReceiver {
    static String matchKey(String tag) {
        if (tag == null) return "korazol";
        int cut = tag.indexOf(':');
        return cut > 0 ? tag.substring(0, cut) : tag;
    }

    static boolean isMuted(Context context, String tag) {
        Set<String> muted = NativePush.prefs(context).getStringSet("muted_matches", null);
        return muted != null && muted.contains(matchKey(tag));
    }

    @Override public void onReceive(Context context, Intent intent) {
        String tag = intent.getStringExtra("tag");
        if (tag == null) return;
        SharedPreferences prefs = NativePush.prefs(context);
        Set<String> muted = new HashSet<>(prefs.getStringSet("muted_matches", new HashSet<>()));
        if (muted.size() > 300) muted.clear();
        muted.add(matchKey(tag));
        prefs.edit().putStringSet("muted_matches", muted).apply();
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager != null) manager.cancel(tag, 1);
    }
}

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

    private static final String NATIVE_MUTES = "native_muted_matches_v1";

    static boolean isNativeMatchMuted(Context context, String key) {
        Set<String> muted = NativePush.prefs(context).getStringSet(NATIVE_MUTES, null);
        return muted != null && muted.contains(key);
    }

    @Override public void onReceive(Context context, Intent intent) {
        String tag = intent.getStringExtra("tag");
        if (tag == null) return;
        SharedPreferences prefs = NativePush.prefs(context);
        String key = intent.getStringExtra("nativeMatchKey");
        if (key != null) {
            if (!key.matches("ss:[A-Za-z0-9_-]{1,50}\\|[0-9]{8}")) return;
            Set<String> nativeMuted = new HashSet<>(prefs.getStringSet(NATIVE_MUTES, new HashSet<>()));
            if (nativeMuted.size() >= 300) nativeMuted.clear();
            nativeMuted.add(key);
            prefs.edit().putStringSet(NATIVE_MUTES, nativeMuted).apply();
            NotificationManager manager = context.getSystemService(NotificationManager.class);
            if (manager != null) manager.cancel(tag, 90032);
            return;
        }
        Set<String> muted = new HashSet<>(prefs.getStringSet("muted_matches", new HashSet<>()));
        if (muted.size() > 300) muted.clear();
        muted.add(matchKey(tag));
        prefs.edit().putStringSet("muted_matches", muted).apply();
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager != null) manager.cancel(tag, 1);
    }
}

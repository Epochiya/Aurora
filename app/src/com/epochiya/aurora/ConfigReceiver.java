package com.epochiya.aurora;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import java.util.ArrayList;
import java.util.List;

/**
 * Lets a computer configure the launcher over ADB, e.g.
 * adb shell am broadcast -n com.epochiya.aurora/.ConfigReceiver --es favorites pkg.one,pkg.two --ei accent 2
 * Protected by the DUMP permission, which the ADB shell has and regular apps cannot get.
 */
public class ConfigReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent intent) {
        Prefs prefs = new Prefs(c);
        StringBuilder result = new StringBuilder();

        String favorites = intent.getStringExtra("favorites");
        if (favorites != null) {
            List<AppEntry> apps = AppEntry.query(c);
            List<String> keys = new ArrayList<>();
            for (String pkg : favorites.split(",")) {
                for (AppEntry a : apps) {
                    if (a.packageName.equals(pkg.trim())) {
                        keys.add(a.key);
                        break;
                    }
                }
            }
            prefs.markSeeded();
            prefs.setFavorites(keys);
            result.append("favorites=").append(keys.size()).append(' ');
        }
        for (String key : Prefs.INT_KEYS) {
            if (intent.hasExtra(key)) {
                prefs.set(key, intent.getIntExtra(key, 0));
                result.append(key).append(' ');
            }
        }
        setResultData(result.length() == 0 ? "nothing changed" : "set " + result.toString().trim());
    }
}

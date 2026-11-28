package com.epochiya.aurora;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Brings the night light back after the TV restarts. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent intent) {
        if (Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) NightLight.sync(c);
    }
}

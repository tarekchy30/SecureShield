package com.sadcoding.secureshield;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) {
            Log.d("BootReceiver", "Boot completed, starting shake service");
            startShakeService(context);
        }
    }

    private void startShakeService(Context context) {
        Intent serviceIntent = new Intent(context, ShakeDetectionService.class);
        context.startForegroundService(serviceIntent);
    }
}
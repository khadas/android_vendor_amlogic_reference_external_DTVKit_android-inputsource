package com.droidlogic.dtvkit.inputsource.searchguide;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.os.SystemProperties;
import android.util.Log;

import com.droidlogic.app.DataProviderManager;
import org.droidlogic.dtvkit.DtvkitGlueClient;
import com.droidlogic.fragment.ParameterManager;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

public class DtvkitActivity extends Activity {
    private final String TAG = "DtvKitActivity";
    @Override
    protected void onStart() {
        super.onStart();
        String currentInputId = DataProviderManager.getStringValue(this, "tv_current_inputid", "");
        if (currentInputId.contains("dtvkit.inputsource")) {
            if (isReady()) {
                Log.d(TAG, "continue:" + currentInputId);
            } else {
                finish();
            }
        } else  {
            Log.e(TAG, "wrong source:" + currentInputId);
            finish();
        }
    }

    private boolean isReady() {
        boolean isTv = SystemProperties.getBoolean("ro.vendor.platform.has.tvuimode", false);
        if (!isTv) {
            return true;
        }
        try {
            JSONArray args = new JSONArray();
            JSONObject resp = DtvkitGlueClient.getInstance().request("Dvb.getDtvDeviceState", args);
            boolean ok = resp.optBoolean("data");
            if (!ok) {
                Log.e(TAG, "DtvDevice not ready");
                return false;
            }
        } catch (Exception ignored) {
            // legacy compatible
            return true;
        }
        return true;
    }

    protected void showScanSelectDialog() {
        AlertDialog dialog = new AlertDialog.Builder(this)
        .setTitle("You already scanned for channels")
        .setCancelable(false)
        .setMessage("Choose 'Scan again' to keep channel settings and channel list.\n" +
                "Alternatively, choose 'Start again' to clear your channel settings and channel list.")
        .setPositiveButton("Start again", new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface dialog, int which) {
                onPositiveSelect();
                dialog.dismiss();
            }
        })
        .setNegativeButton("Scan again", new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface dialog, int which) {
                onNegativeSelect();
                dialog.dismiss();
            }
        }).create();
        Log.i(TAG, "showScanSelectDialog");
        dialog.show();
    }

    public void onPositiveSelect() {
    }

    public void onNegativeSelect() {
    }
}

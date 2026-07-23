package com.droidlogic.dtvkit.inputsource.searchguide;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.util.TypedValue;
import android.view.View;
import android.view.WindowManager;
import android.widget.ListView;
import android.widget.SimpleAdapter;
import android.widget.TextView;
import android.widget.Toast;

import com.droidlogic.dtvkit.inputsource.R;
import com.droidlogic.dtvkit.inputsource.TargetRegionManager;
import com.droidlogic.fragment.ParameterManager;

import org.dtvkit.inputsource.fvp.ClmManager;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/*
* handle LCN Conflict or Region Setup, IP Scan
* */
public class DvbConflictHandler {
    private final static String TAG = "DvbLcnConflictHandler";
    private final Context mContext;
    private final ParameterManager mParameterManager;
    private ClmManager mClmManager;
    private Callback mCallback;
    private final boolean mIsBackground;
    public DvbConflictHandler(Context context, ParameterManager manager, boolean isBackground) {
        mContext = context;
        mParameterManager = manager;
        mIsBackground = isBackground;
    }

    public void setCallback(Callback callback) {
        mCallback = callback;
    }

    public void show(int type, JSONArray array) {
        if (type == 0) {
            showLcnConflictServiceConfirmDialog(array);
        } else if (type == 1) {
            showNetworkInfoConfirmDialog(array);
        } else {
            Toast.makeText(mContext, "Not support type " + type, Toast.LENGTH_SHORT).show();
        }
    }

    public boolean checkNeedIpScan(Activity activity, int scanType) {
        if (!checkNeedIpScan(activity)) {
            return false;
        }
        startIpScan(scanType);
        return true;
    }

    public boolean checkNeedIpScan(Activity activity) {
        if (mClmManager == null) {
            mClmManager = new ClmManager(activity);
        }
        return mClmManager.checkNeedIpScan();
    }

    public void startIpScan(int scanType) {
        Callback callback = mCallback;
        startIpScan(scanType, result -> {
            if (callback != null) {
                callback.onCallback(result == IpScanResult.USE_CLM_RESULT);
            }
        });
    }

    public boolean checkNeedIpScan(Activity activity, int scanType, IpScanResultCallback callback) {
        if (!checkNeedIpScan(activity)) {
            return false;
        }
        startIpScan(scanType, callback);
        return true;
    }

    public void stopIpScan(boolean needRevert) {
        if (mClmManager != null) {
            mClmManager.stopIpScan(needRevert);
        }
    }

    private void startIpScan(int scanType, IpScanResultCallback callback) {
        Log.i(TAG,"handle ip scan");
        mClmManager.addFinishCallback(new ClmManager.ClmFinishCallback() {
            @Override
            public void onClmFinishSuccess() {
                if (callback != null) {
                    callback.onFinished(IpScanResult.USE_CLM_RESULT);
                }
            }
            @Override
            public void onClmFinishFailed(boolean needRevert) {
                Log.i(TAG,"onClmFinishFailed needRevert : " + needRevert);
                if (callback != null) {
                    callback.onFinished(needRevert
                            ? IpScanResult.USE_BROADCAST_RESULT
                            : IpScanResult.USE_CLM_RESULT);
                }
            }
        });
        runOnUiThread(() -> mClmManager.clmHandleStart(scanType));
    }

    /* this feature only support dvb-t now */
    public boolean needSetTargetRegion() {
        boolean result = false;
        try {
            JSONArray countryArray = mParameterManager.getTargetRegions(TargetRegionManager.TARGET_REGION_COUNTRY, -1, -1, -1);
            JSONArray primaryArray = mParameterManager.getTargetRegions(TargetRegionManager.TARGET_REGION_PRIMARY,
                    countryArray.length() > 0 ? (int) (((JSONObject) (countryArray.get(0))).get("country_code")) : -1, -1, -1);
            JSONArray secondaryArray = mParameterManager.getTargetRegions(TargetRegionManager.TARGET_REGION_SECONDARY,
                    countryArray.length() > 0 ? (int) (((JSONObject) (countryArray.get(0))).get("country_code")) : -1,
                    primaryArray.length() > 0 ? (int) (((JSONObject) (primaryArray.get(0))).get("region_code")) : -1,
                    -1);
            JSONArray tertiaryArray = mParameterManager.getTargetRegions(TargetRegionManager.TARGET_REGION_TERTIARY,
                    countryArray.length() > 0 ? (int) (((JSONObject) (countryArray.get(0))).get("country_code")) : -1,
                    primaryArray.length() > 0 ? (int) (((JSONObject) (primaryArray.get(0))).get("region_code")) : -1,
                    secondaryArray.length() > 0 ? (int) (((JSONObject) (secondaryArray.get(0))).get("region_code")) : -1);
            result = mParameterManager.needConfirmTargetRegion(countryArray, primaryArray, secondaryArray, tertiaryArray);
        } catch (Exception e) {
            Log.i(TAG,"getTargetRegions error " + e.getMessage());
        }
        return result;
    }

    public void regionSetup() {
        Log.d(TAG, "regionSetup start");
        final TargetRegionManager regionManager = new TargetRegionManager(mContext);
        regionManager.setRegionCallback(new TargetRegionManager.TargetRegionsCallbacks() {
            @Override
            public Map<String, Integer> requestRegionList(int target_id) {
                HashMap<String, Integer> map = new HashMap<>();
                JSONArray array = null;
                switch (target_id) {
                    case TargetRegionManager.TARGET_REGION_COUNTRY:
                        array = mParameterManager.getTargetRegions(target_id, -1, -1, -1);
                        break;
                    case TargetRegionManager.TARGET_REGION_PRIMARY:
                        array = mParameterManager.getTargetRegions(target_id,
                                regionManager.getRegionCode(TargetRegionManager.TARGET_REGION_COUNTRY),
                                -1, -1);
                        break;
                    case TargetRegionManager.TARGET_REGION_SECONDARY:
                        array = mParameterManager.getTargetRegions(target_id,
                                regionManager.getRegionCode(TargetRegionManager.TARGET_REGION_COUNTRY),
                                regionManager.getRegionCode(TargetRegionManager.TARGET_REGION_PRIMARY),
                                -1);
                        break;
                    case TargetRegionManager.TARGET_REGION_TERTIARY:
                        array = mParameterManager.getTargetRegions(target_id,
                                regionManager.getRegionCode(TargetRegionManager.TARGET_REGION_COUNTRY),
                                regionManager.getRegionCode(TargetRegionManager.TARGET_REGION_PRIMARY),
                                regionManager.getRegionCode(TargetRegionManager.TARGET_REGION_SECONDARY));
                        break;
                }
                if (array != null && array.length() > 0) {
                    JSONObject region;
                    String region_name;
                    int region_code;
                    for (int i = 0; i < array.length(); i++) {
                        region = mParameterManager.getJSONObjectFromJSONArray(array, i);
                        region_name = mParameterManager.getTargetRegionName(target_id, region);
                        region_code = mParameterManager.getTargetRegionCode(target_id, region);
                        map.put(region_name, region_code);
                    }
                } else {
                    Log.d(TAG, "No regions for target_id " + target_id);
                }
                if (!map.isEmpty())
                    return map;
                return null;
            }

            @Override
            public boolean onRegionSelected(int target_id, int selection_id) {
                return true;
            }

            @Override
            public void onFinishWithSelections(int country, int primary, int secondary, int tertiary) {
                if (country != -1) {
                    mParameterManager.setTargetRegionSelection(
                            TargetRegionManager.TARGET_REGION_COUNTRY, country);
                }

                if (primary != -1) {
                    mParameterManager.setTargetRegionSelection(
                            TargetRegionManager.TARGET_REGION_PRIMARY, primary);
                }
                if (secondary != -1) {
                    mParameterManager.setTargetRegionSelection(
                            TargetRegionManager.TARGET_REGION_SECONDARY, secondary);
                }
                if (tertiary != -1) {
                    mParameterManager.setTargetRegionSelection(
                            TargetRegionManager.TARGET_REGION_TERTIARY, tertiary);
                }
                if (mCallback != null) {
                    mCallback.onCallback(true);
                }
            }
        });
        runOnUiThread(() -> regionManager.start(!mIsBackground));
    }

    private void showNetworkInfoConfirmDialog(final JSONArray networkArray) {
        Log.d(TAG, "showNetworkInfoConfirmDialog networkArray = " + networkArray);
        final AlertDialog.Builder builder = new AlertDialog.Builder(mContext);
        final AlertDialog alert = builder.create();
        final View dialogView = View.inflate(mContext, R.layout.confirm_region_network, null);
        final TextView title = dialogView.findViewById(R.id.dialog_title);
        final ListView listView = dialogView.findViewById(R.id.lv_dialog);
        final List<HashMap<String, Object>> dataList = new ArrayList<>();
        if (networkArray != null && networkArray.length() > 0) {
            JSONObject networkObj;
            String name;
            for (int i = 0; i < networkArray.length(); i++) {
                HashMap<String, Object> map = new HashMap<>();
                networkObj = mParameterManager.getJSONObjectFromJSONArray(networkArray, i);
                name = mParameterManager.getNetworkName(networkObj);
                map.put("name", name);
                dataList.add(map);
            }
        } else {
            Log.d(TAG, "showNetworkInfoConfirmDialog no networkArray");
            return;
        }
        SimpleAdapter adapter = new SimpleAdapter(mContext, dataList,
                R.layout.region_network_list,
                new String[] {"name"},
                new int[] {R.id.name});

        listView.setAdapter(adapter);
        listView.setSelection(mParameterManager.getCurrentNetworkIndex(networkArray));
        title.setText(R.string.search_confirm_network);
        listView.setOnItemClickListener((adapterView, view, position, id) -> {
            int currentNetWorkIndex = mParameterManager.getCurrentNetworkIndex(networkArray);
            if (currentNetWorkIndex == position) {
                Log.d(TAG, "showNetworkInfoConfirmDialog same position = " + position);
                alert.dismiss();
                return;
            }
            //execute by child thread
            new Thread(() -> {
                Log.d(TAG, "showNetworkInfoConfirmDialog onItemClick position = " + position);
                mParameterManager.setNetworkPreferredOfRegion(mParameterManager.getNetworkId(networkArray, position));
                runOnUiThread(alert::dismiss);
            }).start();
        });
        alert.setOnDismissListener(dialog -> {
            Log.d(TAG, "showNetworkInfoConfirmDialog onDismiss");
            runOnUiThread(() -> {
                if (mCallback != null) {
                    mCallback.onCallback(true);
                }
            });
        });
        if (mIsBackground) {
            alert.getWindow().setType(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY);
        } else {
            alert.getWindow().setType(WindowManager.LayoutParams.TYPE_APPLICATION_ATTACHED_DIALOG);
        }
        alert.setView(dialogView);
        alert.show();
        WindowManager.LayoutParams params = alert.getWindow().getAttributes();
        params.width = (int)TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 500, mContext.getResources().getDisplayMetrics());
        params.height = WindowManager.LayoutParams.WRAP_CONTENT;
        alert.getWindow().setAttributes(params);
        //alert.getWindow().setBackgroundDrawableResource(R.drawable.dialog_background);
    }

    private void showLcnConflictServiceConfirmDialog(final JSONArray lcnConflictArray) {
        Log.d(TAG, "showLcnConflictServiceConfirmDialog lcnConflictArray = " + lcnConflictArray);
        final AlertDialog.Builder builder = new AlertDialog.Builder(mContext);
        final AlertDialog alert = builder.create();
        final View dialogView = View.inflate(mContext, R.layout.confirm_region_network, null);
        final TextView title = dialogView.findViewById(R.id.dialog_title);
        final ListView listView = dialogView.findViewById(R.id.lv_dialog);
        final List<HashMap<String, Object>> DATALIST = new ArrayList<>();
        final int[] DealtIndex = {0, 0};
        final int[] FinalIndex = {0};
        final boolean[] NeedShowNext = {false};
        if (lcnConflictArray != null && lcnConflictArray.length() > 0) {
            int[] updateDefaultIndex = getLcnConflictDataList(DATALIST, lcnConflictArray, DealtIndex[0]);
            DealtIndex[0] = updateDefaultIndex[0];
            DealtIndex[1] = updateDefaultIndex[1];
        } else {
            Log.d(TAG, "showLcnConflictServiceConfirmDialog no lcnConflictArray");
            return;
        }

        listView.setAdapter(getLcnConflictDataListSimpleAdapter(mContext, DATALIST));
        title.setText(R.string.search_confirm_lcn);
        listView.setOnItemClickListener((adapterView, view, position, id) -> {
            if (DATALIST.size() < position) {
                Log.d(TAG, "showLcnConflictServiceConfirmDialog invalid position = " + position);
                return;
            } else if (DATALIST.size() - 1 == position) {
                //select end
                Log.d(TAG, "showLcnConflictServiceConfirmDialog finalSelect position = " + position);
            }
            int realIndex = DealtIndex[0] + position;
            JSONObject serviceObj = mParameterManager.getJSONObjectFromJSONArray(lcnConflictArray, realIndex);
            if (serviceObj == null) {
                Log.d(TAG, "showLcnConflictServiceConfirmDialog service not found");
                return;
            } else {
                Log.d(TAG, "showLcnConflictServiceConfirmDialog serviceObj = " + serviceObj);
            }
            FinalIndex[0] = realIndex;
            //execute by child thread
            new Thread(() -> {
                Log.d(TAG, "showLcnConflictServiceConfirmDialog onItemClick"
                        + " position = " + position
                        + ", DealtIndex[0] = " + DealtIndex[0]
                        + ", DealtIndex[1] = " + DealtIndex[1]
                        + ", FinalIndex[0] = " + FinalIndex[0]);
                String uri = null;
                String tunerType = null;
                try {
                    uri = serviceObj.getString("uri");
                    tunerType = serviceObj.getString("sig_name");
                } catch (Exception e) {
                    Log.e(TAG, "showLcnConflictServiceConfirmDialog get uri Exception = " + e.getMessage());
                }
                if (uri != null && tunerType != null) {
                    Log.d(TAG, "showLcnConflictServiceConfirmDialog selectServiceKeepConflictLcn");
                    mParameterManager.selectServiceKeepConflictLcn(uri, tunerType);
                    //ui need to be updated in main handler
                    if (mParameterManager.hasSelectToEnd(lcnConflictArray, FinalIndex[0])) {
                        NeedShowNext[0] = false;
                    } else {
                        NeedShowNext[0] = true;
                    }
                    runOnUiThread(() -> {
                        //turn to next lcn
                        if (NeedShowNext[0]) {
                            Log.d(TAG, "showLcnConflictServiceConfirmDialog onItemClick select next");
                            int[] updateDefaultIndex = getLcnConflictDataList(DATALIST, lcnConflictArray, DealtIndex[1]);
                            DealtIndex[0] = updateDefaultIndex[0];
                            DealtIndex[1] = updateDefaultIndex[1];
                            listView.setAdapter(getLcnConflictDataListSimpleAdapter(mContext, DATALIST));
                        } else {
                            Log.d(TAG, "showLcnConflictServiceConfirmDialog onItemClick select over");
                            alert.dismiss();
                        }
                    });
                }
            }).start();
        });
        alert.setOnDismissListener(dialog -> {
            if (mParameterManager.hasSelectToEnd(lcnConflictArray, FinalIndex[0])) {
                Log.d(TAG, "showLcnConflictServiceConfirmDialog select over onDismiss");
                if (mCallback != null) {
                    mCallback.onCallback(true);
                }
            } else {
                Log.d(TAG, "showLcnConflictServiceConfirmDialog select default for the rest");
                new Thread(() -> {
                    mParameterManager.dealRestLcnConflictAsDefault(lcnConflictArray, DealtIndex[0]);
                    if (mCallback != null) {
                        mCallback.onCallback(true);
                    }
                }).start();
            }
        });
        if (mIsBackground) {
            alert.getWindow().setType(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY);
        } else {
            alert.getWindow().setType(WindowManager.LayoutParams.TYPE_APPLICATION_ATTACHED_DIALOG);
        }
        alert.setView(dialogView);
        alert.show();
        WindowManager.LayoutParams params = alert.getWindow().getAttributes();
        params.width = (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 500, mContext.getResources().getDisplayMetrics());
        params.height = WindowManager.LayoutParams.WRAP_CONTENT;
        alert.getWindow().setAttributes(params);
        //alert.getWindow().setBackgroundDrawableResource(R.drawable.dialog_background);
    }

    /*
     * return start index and next new index that need to be dealt
     */
    private int[] getLcnConflictDataList(List<HashMap<String, Object>> source, JSONArray values, int index) {
        int[] result = {-1, -1};
        result[0] = index;
        if (source != null && values != null && values.length() > 0 && values.length() > index && index > -1) {
            source.clear();
            JSONObject lcnConflictObj;
            String name;
            int lcn;
            int previousLcn = -1;
            for (int i = index; i < values.length(); i++) {
                HashMap<String, Object> map = new HashMap<>();
                lcnConflictObj = mParameterManager.getJSONObjectFromJSONArray(values, i);
                name = mParameterManager.getLcnServiceName(lcnConflictObj);
                lcn = mParameterManager.getLcnServiceLcnValue(lcnConflictObj);
                if (previousLcn != -1 && previousLcn != lcn) {
                    //record new start index
                    result[1] = i;
                    break;
                } else if (i == (values.length() - 1)) {
                    //search to the end
                    result[1] = values.length() - 1;
                }
                previousLcn = lcn;
                map.put("name", lcn + "  " + name);
                source.add(map);
            }
        }
        Log.d(TAG, "getLcnConflictDataList result[0] = " + result[0] + ", result[1] = " + result[1]);
        return result;
    }

    private SimpleAdapter getLcnConflictDataListSimpleAdapter(Context context, List<HashMap<String, Object>> source) {
        SimpleAdapter result = null;
        if (context != null && source != null && !source.isEmpty()) {
            result = new SimpleAdapter(context, source,
                    R.layout.region_network_list,
                    new String[] {"name"},
                    new int[] {R.id.name});
        }
        return result;
    }

    private void runOnUiThread(Runnable runnable) {
        new Handler(Looper.getMainLooper()).post(runnable);
    }

    public interface Callback {
        void onCallback(boolean finish);
    }

    public enum IpScanResult {
        USE_CLM_RESULT,
        USE_BROADCAST_RESULT
    }

    public interface IpScanResultCallback {
        void onFinished(IpScanResult result);
    }
}

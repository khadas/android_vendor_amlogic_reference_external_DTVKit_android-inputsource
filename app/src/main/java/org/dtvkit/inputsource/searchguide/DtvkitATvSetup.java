package com.droidlogic.dtvkit.inputsource.searchguide;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.tv.TvInputService;
import android.media.tv.tuner.Tuner;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Message;
import android.os.SystemClock;
import android.support.v4.content.LocalBroadcastManager;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.Log;
import android.view.KeyEvent;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;

import com.droidlogic.dtvkit.companionlibrary.EpgSyncJobService;
import com.droidlogic.dtvkit.inputsource.DataManager;
import com.droidlogic.dtvkit.inputsource.DtvkitEpgSync;
import com.droidlogic.dtvkit.inputsource.R;
import com.droidlogic.fragment.ParameterManager;
import com.droidlogic.settings.PropSettingManager;
import droidlogic.dtvkit.tuner.TunerAdapter;
import org.droidlogic.dtvkit.DtvkitGlueClient;
import org.dtvkit.inputsource.searchguide.BrSearchEntity;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class DtvkitATvSetup extends com.droidlogic.dtvkit.inputsource.searchguide.DtvkitActivity implements BrSearchEntity {
    private static final String TAG = DtvkitATvSetup.class.getSimpleName();
    private DataManager mDataManager;
    private boolean mStartSync = false;
    private boolean mStartSearch = false;
    private boolean mSyncFinish = false;
    private boolean mFinish = false;
    private TunerAdapter mTunerAdapter = null;
    private HandlerThread mHandlerThread = null;
    private Handler mThreadHandler = null;
    private final JSONArray mServiceList = new JSONArray();
    private final static int MSG_START_SEARCH = 1;
    private final static int MSG_STOP_SEARCH = 2;
    private final static int MSG_FINISH_SEARCH = 3;
    private final static int MSG_ON_SIGNAL = 4;
    private final static int MSG_FINISH = 5;
    private final static int MSG_GET_ATV_FREQUENCY_LIST = 9;
    private UIElement UI;
    private JSONArray mFrequencyList = new JSONArray();

    private final DtvkitGlueClient.SignalHandler mHandler = (signal, data) -> {
        boolean valid = TextUtils.equals("AtvSearchProgress", signal);
        if (valid) {
            sendOnSignal(data);
        }
    };

    private void sendOnSignal(final JSONObject data) {
        if (mThreadHandler != null) {
            mThreadHandler.removeMessages(MSG_ON_SIGNAL);
            Message mess = mThreadHandler.obtainMessage(MSG_ON_SIGNAL, 0, 0, data);
            mThreadHandler.sendMessageDelayed(mess, 0);
        }
    }

    private final BroadcastReceiver mReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, final Intent intent) {
            String status = intent.getStringExtra(EpgSyncJobService.SYNC_STATUS);
            if (EpgSyncJobService.SYNC_FINISHED.equals(status)
                    || EpgSyncJobService.SYNC_ERROR.equals(status)) {
                UI.setSearchStatus("Finished");
                mStartSync = false;
                mSyncFinish = true;
                sendFinish();
            }
        }
    };

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        Log.i(TAG, "key " + KeyEvent.keyCodeToString(keyCode));
        if (mStartSync) {
            Toast.makeText(this, R.string.sync_tv_provider, Toast.LENGTH_SHORT).show();
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            if (mStartSearch) {
                sendFinishSearch();
            } else {
                stopMonitoringSearch();
                sendStopSearch();
                sendFinish();
            }
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.atv_setup);
        mDataManager = new DataManager(getApplicationContext());
        if (com.droidlogic.dtvkit.inputsource.util.FeatureUtil.getFeatureSupportTunerFramework()) {
            Tuner tuner = new Tuner(this, null, TvInputService.PRIORITY_HINT_USE_CASE_TYPE_SCAN);
            mTunerAdapter = new TunerAdapter(tuner, TunerAdapter.TUNER_TYPE_SCAN);
        }
        UI = new UIElement();
        UI.initOrUpdateView();
        initHandler();
    }

    @Override
    protected void onStart() {
        super.onStart();
    }

    @Override
    public void onStop() {
        super.onStop();
        Log.d(TAG, "onStop");
        if (mStartSearch) {
            sendFinishSearch();
        } else if (!mFinish) {
            stopMonitoringSearch();
            sendStopSearch();
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        Log.d(TAG, "onDestroy");
        releaseHandler();
        if (mStartSearch) {
            onSearchFinished();
        }
        stopMonitoringSearch();
        stopMonitoringSync();
    }

    @Override
    public void finish() {
        //send search info to livetv if found any
        Log.d(TAG, "finish");
        Intent intent = new Intent();
        intent.putExtra(DtvkitDvbScanSelect.SEARCH_TYPE_MANUAL_AUTO, UI.mSearchMode);
        intent.putExtra(DtvkitDvbScanSelect.SEARCH_TYPE_DVBS_DVBT_DVBC, DtvkitDvbScanSelect.SEARCH_TYPE_DVBT);
        int foundServiceNumber = mServiceList.length();
        intent.putExtra(DtvkitDvbScanSelect.SEARCH_FOUND_SERVICE_NUMBER, foundServiceNumber);
        if (foundServiceNumber > 0) {
            String firstServiceName = getFirstServiceName();
            intent.putExtra(DtvkitDvbScanSelect.SEARCH_FOUND_FIRST_SERVICE, firstServiceName);
            Log.d(TAG, "finish firstServiceName = " + firstServiceName);
            setResult(RESULT_OK, intent);
        } else {
            setResult(RESULT_CANCELED, mSyncFinish ? intent : null);
        }
        if (null != mTunerAdapter) {
            mTunerAdapter.release();
            mTunerAdapter = null;
        }
        super.finish();
    }

    private String getFirstServiceName() {
        String firstServiceName = "";
        for (int i = 0; i < mServiceList.length(); i++) {
            JSONObject service = mServiceList.optJSONObject(i);
            int freq = service.optInt("Freq");
            boolean isMatched = UI.mSearchMode == DataManager.VALUE_PUBLIC_SEARCH_MODE_AUTO
                    || (freq != 0 && Math.abs(UI.mManualFrequency - freq) < 500000);
            if (isMatched) {
                firstServiceName = service.optString("Name");
                if (firstServiceName.isEmpty()) {
                    firstServiceName = String.valueOf(service.optInt("Lcn"));
                }
                if (TextUtils.isDigitsOnly(firstServiceName)) {
                    firstServiceName = "Analog" + firstServiceName;
                }
                break;
            }
        }
        return firstServiceName;
    }

    private void getATvFreqList() {
        int county_code = ('i' << 16 | 'n' << 8 | 'd') & 0xFFFFFF;
        JSONArray list = ParameterManager.getRfChannelTable(
                county_code, ParameterManager.ATV_TYPE_ATV, false);
        if (list == null || list.length() == 0) {
            Log.d(TAG, "updateChannelNameContainer can't find channel freq table");
        }
        mFrequencyList = list;
        if (UI != null) {
            UI.updateChannelNameContainer(list);
        }
    }

    private void initHandler() {
        Log.d(TAG, "initHandler");
        mHandlerThread = new HandlerThread("ATV_Setup");
        mHandlerThread.start();
        mThreadHandler = new Handler(mHandlerThread.getLooper(), msg -> {
            Log.d(TAG, "mThreadHandler handleMessage " + msg.what + " start");
            switch (msg.what) {
                case MSG_START_SEARCH: {
                    startSearch();
                    break;
                }
                case MSG_STOP_SEARCH: {
                    stopSearch();
                    break;
                }
                case MSG_FINISH_SEARCH: {
                    onSearchFinished();
                    break;
                }
                case MSG_ON_SIGNAL: {
                    dealOnSignal((JSONObject) msg.obj);
                    break;
                }
                case MSG_FINISH: {
                    finish();
                    break;
                }
                case MSG_GET_ATV_FREQUENCY_LIST:
                    getATvFreqList();
                    break;
                default:
                    break;
            }
            Log.d(TAG, "mThreadHandler handleMessage " + msg.what + " over");
            return true;
        });
        mThreadHandler.sendEmptyMessage(MSG_GET_ATV_FREQUENCY_LIST);
    }

    private void releaseHandler() {
        Log.d(TAG, "releaseHandler");
        mThreadHandler.removeCallbacksAndMessages(null);
        mHandlerThread.getLooper().quitSafely();
    }

    private void dealOnSignal(JSONObject map) {
        Log.d(TAG, "dealOnSignal map = " + map);
        if (map == null) {
            Log.d(TAG, "dealOnSignal null map");
            return;
        }

        int freq = map.optInt("frequency");
        if (UI.mSearchMode == DataManager.VALUE_PUBLIC_SEARCH_MODE_MANUAL) {
            if (freq > 0) {
                UI.mManualFrequency = freq;
            }
        }
        int progress = map.optInt("progress");
        Log.d(TAG, "onSignal progress = " + progress);
        String sFreq = String.format(Locale.ENGLISH, " Frequency %.2fMhz", (float) freq / (1000 * 1000));
        UI.setSearchStatus(String.format(Locale.ENGLISH, "Searching (%d%%)\t\t", progress) + sFreq);
        try {
            JSONObject obj = DtvkitGlueClient.getInstance().request("Atv.getNumberOfServices", new JSONArray());
            int found = obj.getInt("data");
            UI.setATvProgress(progress, found);
        } catch (Exception e) {

        }
        if (progress == 100) {
            sendFinishSearch();
        }
    }

    private void startSearch() {
        UI.setSearchStatus("Searching");
        UI.setSearchProgressIndeterminate(false);
        startMonitoringSearch();
        String failReason = null;
        JSONArray args = new JSONArray();
        if (initSearchParameter(args)) {
            boolean result = false;
            try {
                if (isAutoSearch()) {
                    DtvkitGlueClient.getInstance().request("Atv.startAutoSearch", args);
                } else if (UI.mSearchMethod == DataManager.VALUE_FREQUENCY_MODE) {
                    DtvkitGlueClient.getInstance().request("Atv.startManualSearchByFreq", args);
                } else {
                    DtvkitGlueClient.getInstance().request("Atv.startManualSearchById", args);
                }
                result = true;
            } catch (Exception e) {
                failReason = "Failed to start search:" + e.getMessage();
            }
            mStartSearch = result;
        } else {
            failReason = "parameter not complete!";
        }
        UI.setEnabled(failReason != null);
        if (failReason != null) {
            stopMonitoringSearch();
            UI.setSearchStatus(failReason);
        }
        // after startSearch then update status.
        if (mStartSearch) {
            UI.updateSearchButton(false);
            onSearchStarted(getApplicationContext());
        }
    }

    private void stopSearch() {
        mStartSearch = false;
        try {
            JSONArray args = new JSONArray();
            DtvkitGlueClient.getInstance().request("Atv.finishSearch", args);
        } catch (Exception e) {
            UI.setSearchStatus("Failed to finish search\t" + e.getMessage());
        }
    }

    private boolean isAutoSearch() {
        return DataManager.VALUE_PUBLIC_SEARCH_MODE_MANUAL != UI.mSearchMode;
    }

    private void startMonitoringSearch() {
        DtvkitGlueClient.getInstance().registerSignalHandler(mHandler);
    }

    private void stopMonitoringSearch() {
        DtvkitGlueClient.getInstance().unregisterSignalHandler(mHandler);
    }

    private void startMonitoringSync() {
        mStartSync = true;
        LocalBroadcastManager.getInstance(this).registerReceiver(mReceiver,
                new IntentFilter(EpgSyncJobService.ACTION_SYNC_STATUS_CHANGED));
    }

    private void stopMonitoringSync() {
        mStartSync = false;
        LocalBroadcastManager.getInstance(this).unregisterReceiver(mReceiver);
    }

    private void sendStopSearch() {
        if (mThreadHandler != null) {
            mThreadHandler.removeMessages(MSG_STOP_SEARCH);
            boolean info = mThreadHandler.sendEmptyMessage(MSG_STOP_SEARCH);
            Log.d(TAG, "sendMessage MSG_STOP_SEARCH " + info);
        }
    }

    private void sendStartSearch() {
        if (mThreadHandler != null) {
            mThreadHandler.removeMessages(MSG_START_SEARCH);
            Message mess = mThreadHandler.obtainMessage(MSG_START_SEARCH, 0, 0, null);
            boolean info = mThreadHandler.sendMessageDelayed(mess, 0);
            Log.d(TAG, "sendMessage MSG_START_SEARCH " + info);
        }
    }

    private void sendFinish() {
        if (mThreadHandler != null) {
            mFinish = true;
            mThreadHandler.removeMessages(MSG_FINISH);
            Message mess = mThreadHandler.obtainMessage(MSG_FINISH, 0, 0, null);
            boolean info = mThreadHandler.sendMessageDelayed(mess, 0);
            Log.d(TAG, "sendMessage MSG_FINISH " + info);
        }
    }

    private void sendFinishSearch() {
        if (mThreadHandler != null) {
            mThreadHandler.removeMessages(MSG_FINISH_SEARCH);
            Message mess = mThreadHandler.obtainMessage(MSG_FINISH_SEARCH, 0, 0, null);
            boolean info = mThreadHandler.sendMessageDelayed(mess, 0);
            Log.d(TAG, "sendMessage MSG_FINISH_SEARCH " + info);
        }
    }

    private void onSearchFinished() {
        UI.setEnabled(false);
        UI.setSearchStatus("Finishing search");
        UI.setSearchProgressIndeterminate(true);
        if (!mStartSearch) {
            Log.w(TAG, "stopped...");
            return;
        }
        stopMonitoringSearch();
        stopSearch();
        onSearchStopped(getApplicationContext());
        try {
            JSONArray aTvList = DtvkitEpgSync.getAtvServicesList();
            DtvkitEpgSync.setATvServicesToSync(aTvList);
            for (int i = 0; i < aTvList.length(); i++) {
                JSONObject item = aTvList.getJSONObject(i);
                mServiceList.put(item);
            }
            Log.d(TAG, "mServiceList Total Number:" + mServiceList.length());
        } catch (Exception ignored) {}
        UI.setSearchStatus("Updating guide");
        startMonitoringSync();

        Bundle parameters = new Bundle();
        if (DataManager.VALUE_PUBLIC_SEARCH_MODE_MANUAL == UI.mSearchMode) {
            Log.i(TAG, "Manual Frequency:" + UI.mManualFrequency);
            if (UI.mSearchMethod == DataManager.VALUE_FREQUENCY_MODE) {
                parameters.putInt(EpgSyncJobService.BUNDLE_KEY_SYNC_SEARCHED_FREQUENCY, getParameter() * 1000);
            } else {
                parameters.putInt(EpgSyncJobService.BUNDLE_KEY_SYNC_SEARCHED_FREQUENCY, getChannelNumberSearchFrequency());
            }
            parameters.putString(EpgSyncJobService.BUNDLE_KEY_SYNC_SEARCHED_MODE, EpgSyncJobService.BUNDLE_VALUE_SYNC_SEARCHED_MODE_MANUAL);
        } else {
            parameters.putString(EpgSyncJobService.BUNDLE_KEY_SYNC_SEARCHED_MODE, EpgSyncJobService.BUNDLE_VALUE_SYNC_SEARCHED_MODE_AUTO);
        }
        parameters.putInt(EpgSyncJobService.BUNDLE_KEY_SYNC_HYBRID_MODE, 1 /* ATV only */);
        parameters.putString(EpgSyncJobService.BUNDLE_KEY_SYNC_SEARCHED_SIGNAL_TYPE, "ATV");

        Intent intent = new Intent(this, com.droidlogic.dtvkit.inputsource.DtvkitEpgSync.class);
        intent.putExtra("inputId", EpgSyncJobService.DTVKIT_INPUTID);
        intent.putExtra(EpgSyncJobService.BUNDLE_KEY_SYNC_FROM, TAG);
        intent.putExtra(EpgSyncJobService.BUNDLE_KEY_SYNC_SEARCHED_CHANNEL, (mServiceList.length() > 0));
        intent.putExtra(EpgSyncJobService.BUNDLE_KEY_SYNC_PARAMETERS, parameters);
        startService(intent);
    }

    private boolean initSearchParameter(JSONArray args) {
        Log.d(TAG, "initSearchParameter autoSearch:" + isAutoSearch()
                + ", SearchMethod:" + UI.mSearchMethod);
        args.put(0);
        if (!isAutoSearch()) {
            int parameter = getParameter();
            if (parameter < 0) {
                Toast.makeText(this, R.string.manual_search_range, Toast.LENGTH_SHORT).show();
            }
            if (parameter >= 0) {
                if (DataManager.VALUE_FREQUENCY_MODE == UI.mSearchMethod) {
                    args.put(parameter * 1000);//khz to hz
                } else {
                    args.put(parameter); // chName
                }
            } else {
                Log.e(TAG, "invalid parameters");
            }
            return parameter >= 0;
        }
        return true;
    }

    private int getParameter() {
        int parameter = -1;
        if (UI.mSearchMethod != DataManager.VALUE_FREQUENCY_MODE) {
            parameter = getChannelIndex();
        } else {
            Editable editable = UI.et_manual_frequency.getText();
            if (editable != null) {
                String value = editable.toString();
                if (!TextUtils.isEmpty(value)/* && TextUtils.isDigitsOnly(value)*/) {
                    //float for frequency
                    Log.i(TAG, "mMinFreq=" + UI.mMinFreq + " mMaxAtvFreq=" + UI.mMaxFreq);
                    float toFloat = Float.parseFloat(value);
                    if (toFloat >= UI.mMinFreq && toFloat <= UI.mMaxFreq) {
                        parameter = (int) (toFloat * 1000.0f);//khz
                    }
                }
            }
        }
        return parameter;
    }

    private int getChannelNumberSearchFrequency() {
        if (DataManager.VALUE_PUBLIC_SEARCH_MODE_MANUAL != UI.mSearchMode) {
            return -1;
        }
        int freq = -1;
        String chName = (String) UI.spinner_manual_number.getSelectedItem();
        if (!TextUtils.isEmpty(chName)) {
            freq = Integer.parseInt(chName.substring(chName.lastIndexOf(" ") + 1, chName.indexOf("Hz")));
            Log.d(TAG, "getChannelFreq = " + freq);
        }
        if (freq < 0) {
            Log.w(TAG, "getChannelFreq failed");
        }
        return freq;
    }

    private int getChannelIndex() {
        int index = -1;
        String chName = (String) UI.spinner_manual_number.getSelectedItem();
        if (!TextUtils.isEmpty(chName)) {
            index = Integer.parseInt(chName.substring(chName.indexOf(" ") + 1, chName.lastIndexOf(" "))); // chName
            int freq = Integer.parseInt(chName.substring(chName.lastIndexOf(" ") + 1, chName.indexOf("Hz")));
            Log.d(TAG, "getChannelIndex channel index = " + index
                    + ", freq = " + freq/1000 + "kHz");
        }
        if (index < 0) {
            Log.w(TAG, "getChannelIndex failed");
        }
        return index;
    }


    private final class UIElement {
        ProgressBar mProgress;
        TextView atv_number;
        TextView tv_search_status;
        Spinner spinner_search_mode;
        Spinner spinner_search_method;
        LinearLayout ll_search_method_container;
        LinearLayout ll_manual_frequency;
        EditText et_manual_frequency;
        LinearLayout ll_manual_number;
        Spinner spinner_manual_number;
        Button btn_option;
        Button btn_search;
        int mSearchMode;
        int mSearchMethod;
        int mChannelNumberI;
        long clickLastTime;
        float mMaxFreq = 1000f;
        float mMinFreq = 0f;
        int mManualFrequency = 0;

        TextWatcher mTextWatcher = new TextWatcher() {
            private String mText;
            private int mCursor;
            private boolean charAdd = true;
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {

            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                Log.i(TAG,"onTextChanged text[" + s.toString() + "] start[" + start
                        + "] before[" + before +"]" + "] count[" + count +"]");
                mCursor = start;
                mText = s.toString();
                charAdd = count > 0;
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (!mText.contains(".") && charAdd) {
                    et_manual_frequency.removeTextChangedListener(this);
                    s.append(".25");
                    et_manual_frequency.setSelection(mCursor + 1);
                    et_manual_frequency.addTextChangedListener(this);
                }
            }
        };

        public UIElement() {
            mProgress = findViewById(R.id.atv_search_progress);
            atv_number = findViewById(R.id.atv_number);
            tv_search_status = findViewById(R.id.tv_search_status);
            spinner_search_mode = findViewById(R.id.public_search_mode_spinner);
            spinner_search_method = findViewById(R.id.search_method_spinner);
            ll_search_method_container = findViewById(R.id.search_method_container);
            ll_manual_frequency = findViewById(R.id.manual_frequency_search);
            et_manual_frequency = findViewById(R.id.edtTxt_chFrequency_in);
            ll_manual_number = findViewById(R.id.manual_number_search);
            spinner_manual_number = findViewById(R.id.search_chNumber_in);
            btn_option = findViewById(R.id.option_set_btn);
            btn_search = findViewById(R.id.btn_start_search);
        }

        public void setEnabled(boolean enable) {
            runOnUiThread(() -> {
                spinner_search_mode.setEnabled(enable);
                spinner_search_method.setEnabled(enable);
                spinner_manual_number.setEnabled(enable);
                btn_option.setEnabled(enable);
            });
        }

        private void initOrUpdateView() {
            mChannelNumberI = getChannelNumberI();
            mSearchMethod = getSearchMethod();
            mSearchMode = getSearchMode();
            //if (mSearchMode == DataManager.VALUE_PUBLIC_SEARCH_MODE_MANUAL) {
                Log.i(TAG, "initOrUpdateView SearchMethod:" + mSearchMethod
                    + " SearchMethod:" + mSearchMethod + "ChannelNumberI:" + mChannelNumberI);
            //}
            spinner_search_mode.setSelection(mSearchMode);
            spinner_search_mode.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
                @Override
                public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                    if (position == mSearchMode) {
                        return;
                    }
                    Log.d(TAG, "spinner_search_mode " + position);
                    mDataManager.saveIntParameters(DataManager.KEY_PUBLIC_SEARCH_MODE, position);
                    setSearchMode(position);
                    initOrUpdateView();
                }

                @Override
                public void onNothingSelected(AdapterView<?> parent) {

                }
            });
            spinner_search_method.setSelection(mSearchMethod);
            spinner_search_method.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
                @Override
                public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                    if (position == mSearchMethod) {
                        return;
                    }
                    Log.d(TAG, "spinner_search_method " + position);
                    mDataManager.saveIntParameters(DataManager.KEY_IS_FREQUENCY, position);
                    setSearchMethod(position);
                    if (position == DataManager.VALUE_FREQUENCY_MODE) {
                        updateChannelNameContainer(mFrequencyList);
                    }
                }

                @Override
                public void onNothingSelected(AdapterView<?> parent) {

                }
            });
            spinner_manual_number.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
                @Override
                public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                    if (position == mChannelNumberI) {
                        return;
                    }
                    Log.d(TAG, "spinner_manual_number " + position);
                    setChannelNumberI(position);
                }

                @Override
                public void onNothingSelected(AdapterView<?> parent) {

                }
            });
            et_manual_frequency.removeTextChangedListener(mTextWatcher);
            et_manual_frequency.addTextChangedListener(mTextWatcher);
            btn_option.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Intent intentSet = new Intent();
                    intentSet.setClassName(DataManager.KEY_PACKAGE_NAME, DataManager.KEY_ACTIVITY_SETTINGS);
                    startActivity(intentSet);
                }
            });
            btn_search.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    long currentTime = SystemClock.elapsedRealtime();
                    if (currentTime - clickLastTime > 500) {
                        clickLastTime = currentTime;
                        if (mStartSync) {
                            return;
                        }
                        if (mStartSearch) {
                            sendFinishSearch();
                            disableSearchButton();
                        } else {
                            sendStopSearch();
                            sendStartSearch();
                        }
                    }
                }
            });
            setSearchMode(mSearchMode);
            UI.updateSearchButton(true);
        }

        private void disableSearchButton() {
            btn_search.setEnabled(false);
        }

        private void setATvProgress(int progress, int number) {
            runOnUiThread(() -> {
                mProgress.setProgress(progress);
                atv_number.setText("Total:" + number);
            });
        }

        private void updateSearchButton(final boolean strStart) {
            runOnUiThread(() -> {
                if (strStart) {
                    if (isAutoSearch()) {
                        btn_search.setText(R.string.strStartSearch);
                    } else {
                        btn_search.setText(R.string.strManualSearch);
                    }
                } else {
                    btn_search.setText(R.string.strStopSearch);
                }
            });
        }

        private void setSearchProgressIndeterminate(final Boolean indeterminate) {
            runOnUiThread(() -> mProgress.setIndeterminate(indeterminate));
        }

        private void setSearchStatus(String status) {
            runOnUiThread(() -> tv_search_status.setText(status));
        }

        private void updateChannelNameContainer(JSONArray list) {
            runOnUiThread(() -> {
                List<String> newList = new ArrayList<>();
                try {
                    int max = 0;
                    int min = Integer.MAX_VALUE;
                    for (int i = 0; i < list.length(); i++) {
                        JSONObject channelTable = (JSONObject)list.get(i);
                        int freq = channelTable.optInt("freq", 0);
                        int channelNumber = channelTable.optInt("index", 0);
                        String name = channelTable.optString("name", "ch" + channelNumber);
                        newList.add("NO." + channelNumber + " " + name + " " + freq + "Hz");
                        max = Math.max(max, freq);
                        min = Math.min(min, freq);
                    }
                    UI.mMaxFreq = max / 1000000f;
                    UI.mMinFreq = min / 1000000f;
                    Log.d(TAG, "updateChannelNameContainer " + UI.mMinFreq + " ~ " + UI.mMaxFreq);
                } catch (Exception e) {
                    Log.e(TAG, "got invalid channel freq table");
                    return;
                }

                ArrayAdapter adapter = new ArrayAdapter<>(DtvkitATvSetup.this, android.R.layout.simple_spinner_item, newList);
                adapter.setDropDownViewResource(android.R.layout.simple_list_item_single_choice);
                spinner_manual_number.setAdapter(adapter);
                int select = (mChannelNumberI < list.length()) ? mChannelNumberI : 0;
                spinner_manual_number.setSelection(select);
            });
        }

        private void setSearchMode(int mode) {
            if (mode == DataManager.VALUE_PUBLIC_SEARCH_MODE_MANUAL) {
                ll_search_method_container.setVisibility(View.VISIBLE);
                if (mSearchMethod == DataManager.VALUE_FREQUENCY_MODE) {
                    ll_manual_number.setVisibility(View.GONE);
                    ll_manual_frequency.setVisibility(View.VISIBLE);
                } else {
                    ll_manual_number.setVisibility(View.VISIBLE);
                    ll_manual_frequency.setVisibility(View.GONE);
                }
            } else {
                ll_manual_number.setVisibility(View.GONE);
                ll_manual_frequency.setVisibility(View.GONE);
                ll_search_method_container.setVisibility(View.GONE);
            }

            mSearchMethod = mode;
        }

        private int getSearchMode() {
            return mDataManager.getIntParameters(DataManager.KEY_PUBLIC_SEARCH_MODE);
        }

        private void setSearchMethod(int position) {
            if (position == DataManager.VALUE_FREQUENCY_MODE) {
                ll_manual_number.setVisibility(View.GONE);
                ll_manual_frequency.setVisibility(View.VISIBLE);
            } else {
                ll_manual_frequency.setVisibility(View.GONE);
                ll_manual_number.setVisibility(View.VISIBLE);
                if (spinner_manual_number.getCount() > mChannelNumberI) {
                    spinner_manual_number.setSelection(mChannelNumberI);
                } else if (spinner_manual_number.getCount() > 0){
                    spinner_manual_number.setSelection(0);
                }
            }
            mSearchMethod = position;
        }

        private int getSearchMethod() {
            return mDataManager.getIntParameters(DataManager.KEY_IS_FREQUENCY);
        }

        private int getChannelNumberI() {
            return mDataManager.getIntParameters(DataManager.KEY_SEARCH_ISDBT_CHANNEL_NAME);
        }

        private void setChannelNumberI(int position) {
            mChannelNumberI = position;
            mDataManager.saveIntParameters(DataManager.KEY_SEARCH_ISDBT_CHANNEL_NAME, position);
        }
    }
}

package com.droidlogic.dtvkit.inputsource.searchguide;

import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.tv.TvInputInfo;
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
import android.util.TypedValue;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.AdapterView;
import android.widget.AdapterView.OnItemSelectedListener;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.SimpleAdapter;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import com.droidlogic.dtvkit.companionlibrary.EpgSyncJobService;
import com.droidlogic.dtvkit.inputsource.searchguide.DvbConflictHandler;
import com.droidlogic.dtvkit.inputsource.DataManager;
import com.droidlogic.dtvkit.inputsource.DtvKitScanSignalPresenter;
import com.droidlogic.dtvkit.inputsource.DtvkitEpgSync;
import com.droidlogic.dtvkit.inputsource.PvrStatusConfirmManager;
import com.droidlogic.dtvkit.inputsource.R;
import com.droidlogic.dtvkit.inputsource.TargetRegionManager;
import com.droidlogic.dtvkit.inputsource.searchguide.DtvkitDvbScanSelect;
import com.droidlogic.fragment.ParameterManager;
import com.droidlogic.settings.ConstantManager;
import com.droidlogic.settings.PropSettingManager;

import org.dtvkit.inputsource.fvp.ClmManager;
import org.droidlogic.dtvkit.DtvkitGlueClient;
import org.dtvkit.inputsource.searchguide.BrSearchEntity;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

import com.droidlogic.dtvkit.inputsource.util.FeatureUtil;
import droidlogic.dtvkit.tuner.TunerAdapter;

public class DtvkitDvbtSetup extends com.droidlogic.dtvkit.inputsource.searchguide.DtvkitActivity implements BrSearchEntity {
    private static final String TAG = "DtvkitDvbtSetup";

    private boolean mIsDvbt = false;
    private DataManager mDataManager;
    private ParameterManager mParameterManager = null;
    private boolean mStartSync = false;
    private boolean mStartSearch = false;
    private boolean mSyncFinish = false;
    private boolean mFinish = false;
    private boolean mInAutomaticMode = false;
    private JSONArray mServiceList = null;
    private int mFoundServiceNumber = 0;
    private int mSearchManualAutoType = -1;// 0 manual 1 auto
    private int mSearchDvbcDvbtType = -1;
    private PvrStatusConfirmManager mPvrStatusConfirmManager = null;
    private DtvKitScanSignalPresenter mDtvKitScanSignalPresenter = null;
    // private String[] DVBC_AUTO_SCANTYPE = {"network", "quick", "full", "blind"};

    private final String KEY_DVBC_AUTO_SCAN_TYPE = "DVBC_AUTO_SCAN_TYPE";
    private final String KEY_DVBC_AUTO_OPERATOR_INDEX = "DVBC_AUTO_OPERATOR_INDEX";
    private final String KEY_DVBC_AUTO_NETWORK_INDEX = "DVBC_AUTO_NETWORK_INDEX";
    private final String KEY_DVBC_CHANNEL_FREQUENCY = "DVBC_CHANNEL_FREQUENCY";
    private final String KEY_DVBC_ZIGGO_QUICK_FREQUENCY = "DVBC_ZIGGO_QUICK_FREQUENCY";
    private final String KEY_DVBT_CHANNEL_FREQUENCY = "DVBT_CHANNEL_FREQUENCY";

    protected HandlerThread mHandlerThread = null;
    protected Handler mThreadHandler = null;

    private final static int MSG_START_SEARCH = 1;
    private final static int MSG_STOP_SEARCH = 2;
    private final static int MSG_FINISH_SEARCH = 3;
    private final static int MSG_ON_SIGNAL = 4;
    private final static int MSG_FINISH = 5;
    private final static int MSG_RELEASE= 6;
    private final static int MSG_START_BY_AUTOMATIC_MODE = 7;
    private final static int MSG_UPDATE_MSG_STATUS = 8;

    private long clickLastTime = 0;
    private JSONArray mChannelFreqTable = null;
    private boolean mUpdateSearchFlag = false;
    private final AtomicBoolean mSearchCompletionStarted = new AtomicBoolean(false);
    private volatile boolean mUserCancelledSearch = false;
    private TunerAdapter mTunerAdapter = null;
    // operatorList for dvb-c only
    private JSONArray mOperatorList;
    private final int ZIGGO_OPERATOR_CODE = 2560;
    private boolean mIsZiggo = false;
    // channel search flag
    private int mKeepChannel = 0;
    private UIElement UI;

    private final DtvkitGlueClient.SignalHandler mHandler = (signal, data) -> {
        Map<String, Object> map = new HashMap<String,Object>();
        map.put("signal", signal);
        map.put("data", data);
        sendOnSignal(map);
    };

    private final BroadcastReceiver mReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, final Intent intent) {
            String status = intent.getStringExtra(EpgSyncJobService.SYNC_STATUS);
            if (status.equals(EpgSyncJobService.SYNC_FINISHED)
                    || status.equals(EpgSyncJobService.SYNC_ERROR)) {
                setSearchStatus("Finished", "");
                setStrengthAndQualityStatus("","");
                mStartSync = false;
                mSyncFinish = true;
                sendFinish();
            }
        }
    };

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (mStartSync) {
            Toast.makeText(DtvkitDvbtSetup.this, R.string.sync_tv_provider, Toast.LENGTH_SHORT).show();
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_BACK
                && (mUserCancelledSearch || mSearchCompletionStarted.get())) {
            Log.d(TAG, "ignore key while finishing search");
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            if (mStartSearch) {
                //onSearchFinished();
                sendCancelSearch();
                mStartSync = true;
                return true;
            } else {
                stopMonitoringSearch();
                //stopSearch();
                sendStopSearch();
                //finish();
                sendFinish();
                return true;
            }
        }

        return super.onKeyDown(keyCode, event);
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.auto_setup);
        mDataManager = new DataManager(this);
        mParameterManager = new ParameterManager(this, DtvkitGlueClient.getInstance());
        mPvrStatusConfirmManager = new PvrStatusConfirmManager(this, mDataManager);
        Intent intent = getIntent();
        if (intent != null) {
            mIsDvbt = intent.getBooleanExtra(DataManager.KEY_IS_DVBT, false);
            String status = intent.getStringExtra(ConstantManager.KEY_LIVETV_PVR_STATUS);
            mPvrStatusConfirmManager.setPvrStatus(status);
            mInAutomaticMode = intent.getBooleanExtra(DataManager.KEY_START_SCAN_FOR_AUTOMATIC, false);
            if (mInAutomaticMode) {
                mDataManager.saveIntParameters(DataManager.KEY_PUBLIC_SEARCH_MODE, DataManager.VALUE_PUBLIC_SEARCH_MODE_AUTO);
            }
            Log.d(TAG, "onCreate mIsDvbt = " + mIsDvbt + ", status = " + status + ", isAutomaticMode= " + mInAutomaticMode);
        }
        UI = new UIElement(getIntent());
        ((TextView)findViewById(R.id.dvb_search)).setText(mIsDvbt ? R.string.strSearchDvbtDescription : R.string.strSearchDvbcDescription);
        initHandler();
        if (mInAutomaticMode) {
            if (mThreadHandler != null) {
                mThreadHandler.sendEmptyMessageDelayed(MSG_START_BY_AUTOMATIC_MODE, 2000);
            }
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        /************For tuner framework***************/
        if (FeatureUtil.getFeatureSupportTunerFramework()) {
            Tuner tuner = new Tuner(this, null, TvInputService.PRIORITY_HINT_USE_CASE_TYPE_SCAN);
            mTunerAdapter = new TunerAdapter(tuner, TunerAdapter.TUNER_TYPE_SCAN);
        }
        Log.d(TAG, "onStart");
        if (!isPipOrFccEnable()) {
            mDtvKitScanSignalPresenter = new DtvKitScanSignalPresenter(mParameterManager, mDataManager, mIsDvbt);
            mDtvKitScanSignalPresenter.registerUpdateView(
                    (strength, quality) -> setStrengthAndQualityStatus(String.format(Locale.ENGLISH, "Strength: %d%%", strength),
                            String.format(Locale.ENGLISH, "Quality: %d%%", quality)));
        }
        mChannelFreqTable = mParameterManager.getChannelTable(ParameterManager.getCurrentCountryCode(), mIsDvbt, mDataManager.getIntParameters(DataManager.KEY_DVBT_TYPE) == 1);
        if (!mIsDvbt) {
            mOperatorList = mParameterManager.getOperatorsTypeList(ParameterManager.SIGNAL_QAM);
        }
        UI.updateUi();
    }

    @Override
    protected void onResume() {
        super.onResume();
        Log.d(TAG, "onResume");
        mPvrStatusConfirmManager.registerCommandReceiver();
    }

    @Override
    protected void onPause() {
        super.onPause();
        Log.d(TAG, "onPause");
        mPvrStatusConfirmManager.unRegisterCommandReceiver();
    }

    @Override
    public void finish() {
        //send search info to livetv if found any
        Log.d(TAG, "finish");
        Intent intent = new Intent();
        intent.putExtra(DtvkitDvbScanSelect.SEARCH_TYPE_MANUAL_AUTO, mSearchManualAutoType);
        intent.putExtra(DtvkitDvbScanSelect.SEARCH_TYPE_DVBS_DVBT_DVBC, mSearchDvbcDvbtType);
        intent.putExtra(DtvkitDvbScanSelect.SEARCH_FOUND_SERVICE_NUMBER, mFoundServiceNumber);
        if (mFoundServiceNumber > 0) {
            String firstServiceName = "";
            try {
                if (mServiceList != null && mServiceList.length() > 0) {
                    firstServiceName = mServiceList.getJSONObject(0).getString("name");
                    int freq = -1;
                    if (mSearchManualAutoType == 0) {
                        freq = getManualFrequency();
                    }
                    Log.e(TAG, "finish freq = " + freq);
                    for (int i = 0;i < mServiceList.length();i++) {
                        if (mServiceList.getJSONObject(i).getBoolean("hidden") == false && (freq == (mServiceList.getJSONObject(i).optInt("freq")))) {
                            firstServiceName = mServiceList.getJSONObject(i).getString("name");
                            break;
                        }
                    }
                }
            } catch (JSONException e) {
                Log.e(TAG, "finish JSONException = " + e.getMessage());
            }
            intent.putExtra(DtvkitDvbScanSelect.SEARCH_FOUND_FIRST_SERVICE, firstServiceName);
            if (mParameterManager != null) {
                intent.putExtra(DtvkitDvbScanSelect.SEARCH_FOUND_LCN_STATE, mParameterManager.getAutomaticOrderingEnabled());
            }
            Log.d(TAG, "finish firstServiceName = " + firstServiceName);
            setResult(RESULT_OK, intent);
        } else {
            setResult(RESULT_CANCELED, mSyncFinish ? intent : null);
        }
        sendScanFinishBroadcast();
        super.finish();
    }

    @Override
    public void onStop() {
        super.onStop();
        Log.d(TAG, "onStop");
        mOperatorList = null;
        if (null != mDtvKitScanSignalPresenter) {
            mDtvKitScanSignalPresenter.releaseSignalCheckResource();
        }
        if (null != mTunerAdapter) {
            mTunerAdapter.release();
            mTunerAdapter = null;
        }
        if (mStartSearch) {
            //onSearchFinished();
            sendFinishSearch(true);
        } else if (!mFinish && !mSearchCompletionStarted.get()) {
            stopMonitoringSearch();
            //stopSearch();
            sendStopSearch();
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        Log.d(TAG, "onDestroy");
        releaseHandler();
        if (mStartSearch && mSearchCompletionStarted.compareAndSet(false, true)) {
            // Do not start CLM from a destroyed Activity.
            mUserCancelledSearch = false;
            onSearchFinished(true);
        }
        stopMonitoringSearch();
        stopMonitoringSync();
    }

    private void initHandler() {
        Log.d(TAG, "initHandler");
        mHandlerThread = new HandlerThread("DtvkitDvbtSetup");
        mHandlerThread.start();
        mThreadHandler = new Handler(mHandlerThread.getLooper(), new Handler.Callback() {
            @Override
            public boolean handleMessage(Message msg) {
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
                        prepareSearchFinished(msg.arg1 == 1);
                        break;
                    }
                    case MSG_UPDATE_MSG_STATUS:
                    case MSG_ON_SIGNAL: {
                        dealOnSignal((Map<String, Object>)msg.obj);
                        break;
                    }
                    case MSG_FINISH: {
                        finish();
                        break;
                    }
                    case MSG_RELEASE: {
                        releaseInThread();
                        break;
                    }
                    case MSG_START_BY_AUTOMATIC_MODE: {
                        onStartSearchClick();
                        break;
                    }
                    default:
                        break;
                }
                Log.d(TAG, "mThreadHandler handleMessage " + msg.what + " over");
                return true;
            }
        });
    }

    private void onStartSearchClick() {
        if (returnFvpTouRequiredIfNeeded()) {
            return;
        }
        int searchMode = mDataManager.getIntParameters(DataManager.KEY_PUBLIC_SEARCH_MODE);
        boolean autoSearch = (DataManager.VALUE_PUBLIC_SEARCH_MODE_AUTO == searchMode);
        int number = 0;
        if (!mInAutomaticMode && mIsDvbt && autoSearch) {
            int countryCode = ParameterManager.getCurrentCountryCode();
            boolean isUK = "gbr".equals(ParameterManager.getIso3NameByCountryCode(countryCode));
            if (isUK) {
                number = getFoundServiceNumber();
            }
        }
        int finalNumber = number;
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (finalNumber > 0) {
                    showScanSelectDialog();
                    return;
                }
                mPvrStatusConfirmManager.setSearchType(autoSearch ? ConstantManager.KEY_DTVKIT_SEARCH_TYPE_AUTO : ConstantManager.KEY_DTVKIT_SEARCH_TYPE_MANUAL);
                boolean checkPvr = mPvrStatusConfirmManager.needDeletePvrRecordings();
                if (checkPvr) {
                    mPvrStatusConfirmManager.showDialogToAppoint(DtvkitDvbtSetup.this, autoSearch);
                } else {
                    sendStartSearch(true);
                }
            }
        });
    }

    private boolean returnFvpTouRequiredIfNeeded() {
        if (!shouldReturnFvpTouRequired()) {
            return false;
        }
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                finishWithFvpTouRequired();
            }
        });
        return true;
    }

    private void finishWithFvpTouRequired() {
        Intent data = new Intent();
        data.putExtra(ConstantManager.EXTRA_FVP_TOU_REQUIRED, true);
        setResult(ConstantManager.RESULT_FVP_TOU_REQUIRED, data);
        mFinish = true;
        super.finish();
    }

    private boolean shouldReturnFvpTouRequired() {
        Intent intent = getIntent();
        if (intent == null
                || !intent.getBooleanExtra(ConstantManager.EXTRA_FVP_TOU_RESULT_CONTRACT, false)
                || intent.getBooleanExtra(ConstantManager.EXTRA_FVP_TOU_CHECKED_FOR_SCAN, false)) {
            return false;
        }
        if (!mIsDvbt) {
            return false;
        }
        if (mParameterManager == null || !mParameterManager.checkIsFvpUkCountry()) {
            return false;
        }
        return !isFvpTouAccepted();
    }

    private boolean isFvpTouAccepted() {
        try {
            JSONObject obj = DtvkitGlueClient.getInstance()
                    .request("Fvp.FVPGetTouStatus", new JSONArray());
            if (obj != null && obj.optBoolean("accepted", false)) {
                return obj.optBoolean("data", false);
            }
        } catch (Exception e) {
            Log.e(TAG, "isFvpTouAccepted failed", e);
        }
        return false;
    }

    private void sendRelease() {
        if (mThreadHandler != null) {
            mThreadHandler.removeMessages(MSG_RELEASE);
            Message mess = mThreadHandler.obtainMessage(MSG_RELEASE, 0, 0, null);
            boolean info = mThreadHandler.sendMessageDelayed(mess, 0);
            Log.d(TAG, "sendMessage MSG_RELEASE " + info);
        }
    }

    private void releaseInThread() {
        Log.d(TAG, "releaseInThread");
        new Thread(new Runnable() {
            @Override
            public void run() {
                Log.d(TAG, "releaseInThread start");
                releaseHandler();
                Log.d(TAG, "releaseInThread end");
            }
        }).start();
    }

    private void releaseHandler() {
        Log.d(TAG, "releaseHandler");
        mHandlerThread.getLooper().quitSafely();
        mThreadHandler.removeCallbacksAndMessages(null);
        mHandlerThread = null;
        mThreadHandler = null;
    }

    private JSONArray initDvbcAutoScanParamsEx() {
        String scanType = UI.spinner_4_dvbc_auto_scan_type.getSelectedItem()
            .toString().toLowerCase(Locale.ENGLISH);
        String operator = "none";
        if (mOperatorList != null && mOperatorList.length() > 0) {
            operator = UI.spinner_2_dvbc_operator.getSelectedItem().toString();
        }
        JSONArray array = new JSONArray();
        array.put(scanType);
        array.put(operator);
        array.put(true);//retune, clear db
        array.put(DataManager.VALUE_DVBC_MODE_LIST[isAutoSearch() ? 5 : UI.dvbMode]);
        if (UI.mDvbcNitAutoEdit != null) {
            array.put(UI.mDvbcNitAutoEdit.getValue());
        } else {
            array.put(0);
        }
        try {
            array.put(UI.mDvbFreqAutoEdit != null ? UI.mDvbFreqAutoEdit.getFloatValue() * 1000 *1000 : 0);//hz
        } catch (Exception e) {
            Log.d(TAG, "initDvbcScanParamsEx put DvbcFreq error");
        }
        if (UI.mDvbcSymAutoEdit != null) {
            array.put(UI.mDvbcSymAutoEdit.getValue());
        } else {
            array.put(0);
        }
        return array;
    }

    private JSONArray initSearchParameter(JSONArray args) {
        if (args != null) {
            if (DataManager.VALUE_PUBLIC_SEARCH_MODE_AUTO != UI.searchMode) {
                int parameter;
                if (DataManager.VALUE_FREQUENCY_MODE == UI.isFrequencyMode) {
                    parameter = getManualFrequency();
                } else {
                    parameter = getChannelIndex();
                }
                if (parameter >= 0) {
                    if (DataManager.VALUE_FREQUENCY_MODE != UI.isFrequencyMode) {
                        args.put(Integer.valueOf(parameter));
                    } else {
                        if (mIsDvbt) {
                            args.put(false);//nit not used, default false
                            args.put(parameter);
                            args.put(DataManager.VALUE_DVBT_BANDWIDTH_LIST[UI.dvbtBandwidth]);
                            args.put(DataManager.VALUE_DVBT_MODE_LIST[UI.dvbMode]);
                            args.put(DataManager.VALUE_DVBT_TYPE_LIST[UI.dvbtType]);
                        } else {
                            args.put(false);//nit not used, default false
                            args.put(parameter);//khz to hz
                            args.put(DataManager.VALUE_DVBC_MODE_LIST[UI.dvbMode]);
                            args.put(UI.getUpdatedDvbcSymbolRate());
                        }
                    }
                    return args;
                } else {
                    return null;
                }
            } else {
                if (mIsDvbt) {
                    args.put(false);//nit not used, default false
                } else {
                    return initDvbcAutoScanParamsEx();
                }
                return args;
            }
        } else {
            return null;
        }
    }

    // for country changed before dvb-c auto search
    private void setOperatorsType() {
        if (mOperatorList == null || mOperatorList.length() == 0) {
            return;
        }
        int searchMode = mDataManager.getIntParameters(DataManager.KEY_PUBLIC_SEARCH_MODE);
        if (!mIsDvbt && DataManager.VALUE_PUBLIC_SEARCH_MODE_AUTO == searchMode) {
            try {
                if (UI.spinner_2_dvbc_operator.getVisibility() == View.VISIBLE) {
                    int index = UI.spinner_2_dvbc_operator.getSelectedItemPosition();
                    int operators_value = ((JSONObject) mOperatorList.get(index)).optInt("operators_value");
                    mParameterManager.setOperatorType(ParameterManager.SIGNAL_QAM, operators_value);
                }
            } catch (Exception ignored) {
            }
        }
    }

    private int getManualFrequency() {
        int parameter = -1;
        if (DataManager.VALUE_FREQUENCY_MODE == UI.isFrequencyMode) {
            float editableVal = 0;
            if (UI.mDvbFreqAutoEdit != null) {
                editableVal = UI.mDvbFreqAutoEdit.getFloatValue();
            }
            Log.i(TAG, "UI DvbFreqAutoEdit: " + editableVal);
            if (editableVal > 0) {
                if (editableVal > UI.mDvbFreqAutoEdit.mMaxNumber) {
                    Log.e(TAG, "UI DvbFreqAutoEdit MaxNumber " + UI.mDvbFreqAutoEdit.mMaxNumber);
                    Toast.makeText(DtvkitDvbtSetup.this, R.string.manual_search_range, Toast.LENGTH_SHORT).show();
                    return -1;
                }
                parameter = (int)(editableVal * 1000 * 1000);//khz
            }
        } else {
            JSONObject channelInfo = null;
            int index = UI.dvbSearchChannelNumber;
            if (mChannelFreqTable == null) {
                Log.e(TAG, "UI mChannelFreqTable is null");
                return -1;
            }
            try {
                channelInfo = (index < mChannelFreqTable.length()) ? (JSONObject)(mChannelFreqTable.get(index)) : null;
            } catch (Exception ignored) {
            }
            if (channelInfo != null) {
                parameter = channelInfo.optInt("freq");
                Log.d(TAG, "getManualFrequency freq = " + parameter +
                        ", name = " + channelInfo.optString("name", "ch" + parameter) +
                        ", freq = " + channelInfo.optInt("freq", 0) + "Hz");
            }
        }
        return parameter;
    }

    private int getChannelIndex() {
        int result = -1;
        JSONObject channelInfo = null;
        int index = UI.dvbSearchChannelNumber;
        if (mChannelFreqTable == null) {
            return -1;
        }
        try {
            channelInfo = (index < mChannelFreqTable.length()) ? (JSONObject)(mChannelFreqTable.get(index)) : null;
        } catch (Exception ignored) {
        }
        if (channelInfo != null) {
            result = channelInfo.optInt("index");
            Log.d(TAG, "getChannelIndex channel index = " +result +
                ", name = " + channelInfo.optString("name", "ch" +result) +
                ", freq = " + channelInfo.optInt("freq", 0)/1000 + "kHz");
        }
        return result;
    }

    private int getParamIndexFromChannelTable(int channelIndex, String param) {
        JSONObject channelTable = null;
        int index = 0;

        if (mChannelFreqTable == null || mChannelFreqTable.length() == 0 || channelIndex >= mChannelFreqTable.length()) {
            Log.d(TAG, "getParamIndexFroChannelTable can't find channel freq table");
            return index;
        }
        try {
            channelTable = (JSONObject)mChannelFreqTable.get(channelIndex);
            if ("bandWidth".equalsIgnoreCase(param)) {
                String bandWidth = channelTable.optString("bandWidth", "");
                index = bandWidthStrToInt(bandWidth);
            } else if ("mode".equalsIgnoreCase(param)) {
                String transmission = channelTable.optString("mode", "");
                index = transmissionStrToInt(transmission);
            } else if ("modulation".equalsIgnoreCase(param)) {
                String modulation = channelTable.optString("modulation", "");
                index = modulationStrToInt(modulation);
            } else if ("symbol".equalsIgnoreCase(param)) {
                index = channelTable.optInt("symbol", 0);
            }
        } catch (Exception e){
        }

        return index;
    }

    private void sendStartSearch(boolean clearRecordings) {
        if (clearRecordings) {
            mPvrStatusConfirmManager.sendDvrCommand(DtvkitDvbtSetup.this);
        }
        if (mThreadHandler != null) {
            mThreadHandler.removeMessages(MSG_START_SEARCH);
            Message mess = mThreadHandler.obtainMessage(MSG_START_SEARCH, 0, 0, null);
            boolean info = mThreadHandler.sendMessageDelayed(mess, 0);
            Log.d(TAG, "sendMessage MSG_START_SEARCH " + info);
        }
    }

    @Override
    public void onNegativeSelect() {
        Log.d(TAG, "sendMessage onNegativeSelect");
        mKeepChannel = -1;
        sendStartSearch(false);
    }

    @Override
    public void onPositiveSelect() {
        Log.d(TAG, "sendMessage onPositiveSelect");
        mKeepChannel = 1;
        sendStartSearch(true);
    }

    private void startSearch() {
        setSearchStatus("Searching", "");
        mDataManager.saveIntParameters(ConstantManager.KEY_LCN_STATE, mParameterManager.getAutomaticOrderingEnabled() ? 1 : 0);
        setSearchProgressIndeterminate(false);
        startMonitoringSearch();
        mFoundServiceNumber = 0;
        updateSearchButton(false);
        try {
            JSONArray args = new JSONArray();
            args.put(false); // Commit
            DtvkitGlueClient.getInstance().request(mIsDvbt ? "Dvbt.finishSearch" : "Dvbc.finishSearch", args);
        } catch (Exception e) {
            setSearchStatus("Failed to finish search", e.getMessage());
            return;
        }
        int searchMode = mDataManager.getIntParameters(DataManager.KEY_PUBLIC_SEARCH_MODE);
        if (mKeepChannel >= 0 && mIsDvbt && DataManager.VALUE_PUBLIC_SEARCH_MODE_AUTO == searchMode) {
            try {
                JSONArray args = new JSONArray();
                args.put(ParameterManager.SIGNAL_COFDM);
                DtvkitGlueClient.getInstance().request("Dvb.clearServices", args);
            } catch (Exception e) {
                setSearchStatus("Failed to clearServices", e.getMessage());
                return;
            }
        }

        try {
            JSONArray args = new JSONArray();
            args.put(mKeepChannel >= 0); // retune
            args = initSearchParameter(args);
            if (args != null) {
                String command = null;
                int isFrequencySearch = mDataManager.getIntParameters(DataManager.KEY_IS_FREQUENCY);
                if (!(DataManager.VALUE_PUBLIC_SEARCH_MODE_AUTO == searchMode)) {
                    if (isFrequencySearch == DataManager.VALUE_FREQUENCY_MODE) {
                        command = (mIsDvbt ? "Dvbt.startManualSearchByFreq" : "Dvbc.startManualSearchByFreq");
                    } else {
                        command = (mIsDvbt ? "Dvbt.startManualSearchById" : "Dvbc.startManualSearchById");
                    }
                    mSearchManualAutoType = DtvkitDvbScanSelect.SEARCH_TYPE_MANUAL;
                } else {
                    command = (mIsDvbt ? "Dvbt.startSearch" : "Dvbc.startSearchEx");
                    mSearchManualAutoType = DtvkitDvbScanSelect.SEARCH_TYPE_AUTO;
                }
                if (mIsDvbt) {
                    mSearchDvbcDvbtType = DtvkitDvbScanSelect.SEARCH_TYPE_DVBT;
                } else {
                    mSearchDvbcDvbtType = DtvkitDvbScanSelect.SEARCH_TYPE_DVBC;
                    setOperatorsType();
                }
                UI.saveNetworkIdAndFrequency();
                Log.d(TAG, "command = " + command + ", args = " + args.toString());
                DtvkitGlueClient.getInstance().request(command, args);
                mSearchCompletionStarted.set(false);
                mUserCancelledSearch = false;
                mStartSearch = true;
                onSearchStarted(getApplicationContext());
                mParameterManager.saveChannelIdForSource(-1);
            } else {
                stopMonitoringSearch();
                setSearchStatus("parameter not complete", "");
                stopSearch();
            }
        } catch (Exception e) {
            stopMonitoringSearch();
            setSearchStatus("Failed to start search", e.getMessage());
            stopSearch();
        }
    }

    private void sendStopSearch() {
        if (mThreadHandler != null) {
            mThreadHandler.removeMessages(MSG_STOP_SEARCH);
            Message mess = mThreadHandler.obtainMessage(MSG_STOP_SEARCH, 0, 0, null);
            boolean info = mThreadHandler.sendMessageDelayed(mess, 0);
            Log.d(TAG, "sendMessage MSG_STOP_SEARCH " + info);
        }
    }

    private boolean stopSearch() {
        updateSearchButton(true);
        try {
            return finishSearch();
        } finally {
            mStartSearch = false;
        }
    }

    private boolean finishSearch() {
        try {
            JSONArray args = new JSONArray();
            args.put(true); // Commit
            if (mIsDvbt) {
                args.put(false); // Foreground search
            }
            DtvkitGlueClient.getInstance().request(mIsDvbt ? "Dvbt.finishSearch" : "Dvbc.finishSearch", args);
        } catch (Exception e) {
            setSearchStatus("Failed to finish search", e.getMessage());
            return false;
        }
        return true;
    }

    private void sendCancelSearch() {
        mUserCancelledSearch = true;
        findViewById(R.id.btn_terrestrial_start_search).setEnabled(false);
        sendFinishSearch(false);
    }

    private void sendFinishSearch(boolean skipConfirmNetwork) {
        if (mThreadHandler != null) {
            mThreadHandler.removeMessages(MSG_FINISH_SEARCH);
            Message mess = mThreadHandler.obtainMessage(MSG_FINISH_SEARCH, skipConfirmNetwork ? 1 : 0, 0, null);
            boolean info = mThreadHandler.sendMessageDelayed(mess, 1000);
            Log.d(TAG, "sendMessage MSG_FINISH_SEARCH " + info);
        }
    }

    private void prepareSearchFinished(boolean skipConfirmNetwork) {
        if (!mSearchCompletionStarted.compareAndSet(false, true)) {
            Log.w(TAG, "ignore duplicate search completion");
            return;
        }
        if (mThreadHandler != null) {
            mThreadHandler.removeMessages(MSG_FINISH_SEARCH);
        }
        stopMonitoringSearch();
        runOnUiThread(() -> findViewById(R.id.btn_terrestrial_start_search).setEnabled(false));

        boolean autoSearch = mDataManager.getIntParameters(DataManager.KEY_PUBLIC_SEARCH_MODE) == DataManager.VALUE_PUBLIC_SEARCH_MODE_AUTO;

        if (!autoSearch || !mIsDvbt) {
            onSearchFinished(skipConfirmNetwork);
            return;
        }

        DvbConflictHandler conflictHandler = new DvbConflictHandler(DtvkitDvbtSetup.this, mParameterManager, false);
        boolean needSetTargetRegion = conflictHandler.needSetTargetRegion();
        conflictHandler.setCallback(finish -> {
            if (finish) {
                onSearchFinished(true);
            } else if (needSetTargetRegion && !skipConfirmNetwork) {
                conflictHandler.regionSetup();
            } else {
                onSearchFinished(true);
            }
        });

        boolean needIpScan = conflictHandler.checkNeedIpScan(DtvkitDvbtSetup.this);
        boolean earlyFinishSearch = mUserCancelledSearch && needIpScan;
        if (earlyFinishSearch) {
            if (!finishSearch()) {
                mSearchCompletionStarted.set(false);
                mUserCancelledSearch = false;
                mStartSync = false;
                startMonitoringSearch();
                runOnUiThread(() -> findViewById(R.id.btn_terrestrial_start_search).setEnabled(true));
                return;
            }
            mStartSearch = false;
        }

        int scanType = mKeepChannel < 0
                ? ClmManager.INTERACTIVE_RETUNE_SCAN : ClmManager.FTI_SCAN;
        if (needIpScan) {
            conflictHandler.startIpScan(scanType);
            setSearchStatus("Handle IP Scan", "");
        } else if (needSetTargetRegion && !skipConfirmNetwork) {
            Log.i(TAG,"not handle ip scan");
            conflictHandler.regionSetup();
        } else {
            Log.i(TAG,"normal finish search");
            onSearchFinished(skipConfirmNetwork);
        }
    }

    private void onSearchFinished(boolean skipConfirmNetwork) {
        Log.i(TAG,"onSearchFinished skipConfirmNetwork=" + skipConfirmNetwork);
        mStartSearch = false;
        runOnUiThread(() -> findViewById(R.id.btn_terrestrial_start_search).setEnabled(false));
        updateSearchButton(true);
        setSearchStatus("Finishing search", "");
        setStrengthAndQualityStatus("","");
        setSearchProgressIndeterminate(true);
        stopMonitoringSearch();

        boolean autoSearch = mDataManager.getIntParameters(DataManager.KEY_PUBLIC_SEARCH_MODE) == DataManager.VALUE_PUBLIC_SEARCH_MODE_AUTO;
        if (!stopSearch()) {
            return;
        }
        final int toMode;
        JSONArray array = mParameterManager.getConflictLcn();
        if (!autoSearch) {
            toMode = -1;
        } else if (mParameterManager.needConfirmLcnInformation(array)) {
            toMode = 0;
        } else {
            array = mParameterManager.getNetworksOfRegion();
            if (autoSearch && !skipConfirmNetwork && mParameterManager.needConfirmNetWorkInformation(array)) {
                toMode = 1;
            } else {
                toMode = -1;
            }
        }
        final JSONArray jsonArray = array;
        if (toMode < 0) {
            updateChannelList();
        } else {
            DvbConflictHandler conflictHandler = new DvbConflictHandler(DtvkitDvbtSetup.this, mParameterManager, false);
            conflictHandler.setCallback(value -> updateChannelList());
            runOnUiThread(() -> { conflictHandler.show(toMode, jsonArray); });
        }
        onSearchStopped(getApplicationContext());
    }

    private void updateChannelList() {
        updateChannelListAndCheckLcn(false);
    }

    private void updateChannelListAndCheckLcn(boolean needCheckLcn) {
        //update search results as After the search is finished, the lcn will be reordered
        try {
            mServiceList = DtvkitEpgSync.getServicesList();
            DtvkitEpgSync.setServicesToSync(mServiceList);
        } catch (Exception ignored) {}
        mFoundServiceNumber = getFoundServiceNumber();
        if (mFoundServiceNumber == 0 && mServiceList != null && mServiceList.length() > 0) {
            Log.d(TAG, "mFoundServiceNumber erro use mServiceList length = " + mServiceList.length());
            mFoundServiceNumber = mServiceList.length();
        }
        setSearchStatus("Updating guide", "");
        setStrengthAndQualityStatus("","");
        startMonitoringSync();

        // If the intent that started this activity is from Live Channels app
        String inputId = this.getIntent().getStringExtra(TvInputInfo.EXTRA_INPUT_ID);
        Log.i(TAG, String.format("inputId: %s", inputId));
        //EpgSyncJobService.requestImmediateSync(this, inputId, true, new ComponentName(this, DtvkitEpgSync.class)); // 12 hours
        Bundle parameters = new Bundle();
        if (needCheckLcn) {
            parameters.putBoolean(EpgSyncJobService.BUNDLE_KEY_SYNC_SEARCHED_LCN_CONFLICT, false);
        }
        int searchMode = mDataManager.getIntParameters(DataManager.KEY_PUBLIC_SEARCH_MODE);
        int isFrequencySearch = mDataManager.getIntParameters(DataManager.KEY_IS_FREQUENCY);
        if (DataManager.VALUE_PUBLIC_SEARCH_MODE_MANUAL == searchMode) {
            parameters.putInt(EpgSyncJobService.BUNDLE_KEY_SYNC_SEARCHED_FREQUENCY, getManualFrequency());
            parameters.putString(EpgSyncJobService.BUNDLE_KEY_SYNC_SEARCHED_MODE, EpgSyncJobService.BUNDLE_VALUE_SYNC_SEARCHED_MODE_MANUAL);
        } else {
            if (mKeepChannel < 0) {
                parameters.putString(EpgSyncJobService.BUNDLE_KEY_SYNC_SEARCHED_MODE, EpgSyncJobService.BUNDLE_VALUE_SYNC_SEARCHED_MODE_UPDATE);
            } else {
                parameters.putString(EpgSyncJobService.BUNDLE_KEY_SYNC_SEARCHED_MODE, EpgSyncJobService.BUNDLE_VALUE_SYNC_SEARCHED_MODE_AUTO);
            }
        }
        parameters.putString(EpgSyncJobService.BUNDLE_KEY_SYNC_SEARCHED_SIGNAL_TYPE, mIsDvbt ? "DVB-T" : "DVB-C");

        Intent intent = new Intent(this, com.droidlogic.dtvkit.inputsource.DtvkitEpgSync.class);
        intent.putExtra("inputId", inputId);
        intent.putExtra(EpgSyncJobService.BUNDLE_KEY_SYNC_FROM, TAG);
        intent.putExtra(EpgSyncJobService.BUNDLE_KEY_SYNC_SEARCHED_CHANNEL, (mFoundServiceNumber > 0));
        intent.putExtra(EpgSyncJobService.BUNDLE_KEY_SYNC_PARAMETERS, parameters);
        startService(intent);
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

    private void setSearchStatus(final String status, final String description) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                Log.i(TAG, String.format("Search status \"%s\"", status));
                final TextView text = (TextView) findViewById(R.id.tv_search_status);
                text.setText(String.format("%s\t%s",status,description));
            }
        });
    }

    private void setStrengthAndQualityStatus(final String strengthStatus, final String qualityStatus) {
        setStrengthAndQualityStatus(strengthStatus, qualityStatus, "");
    }

    private void setStrengthAndQualityStatus(final String strengthStatus, final String qualityStatus, final String channel) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (TextUtils.isEmpty(strengthStatus) && TextUtils.isEmpty(qualityStatus)) {
                    findViewById(R.id.channel_holder).setVisibility(View.GONE);
                } else {
                    findViewById(R.id.channel_holder).setVisibility(View.VISIBLE);
                }
                Log.i(TAG, String.format("Strength: %s", strengthStatus));
                Log.i(TAG, String.format("Quality: %s", qualityStatus));
                TextView channelInfo = findViewById(R.id.tv_scan_info);
                TextView channelNumber = findViewById(R.id.tv_scan_ch_number);
                channelInfo.setText(strengthStatus + "\t\t" + qualityStatus + "\t\t");
                if (channel != null) {
                    channelNumber.setText(channel);
                }
            }
        });
    }

    private void setSearchProgress(final int progress) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                final ProgressBar bar = (ProgressBar) findViewById(R.id.proBar_search_progress);
                bar.setProgress(progress);
            }
        });
    }

    private void setSearchProgressIndeterminate(final Boolean indeterminate) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                final ProgressBar bar = (ProgressBar) findViewById(R.id.proBar_search_progress);
                bar.setIndeterminate(indeterminate);
            }
        });
    }

    private boolean isAutoSearch() {
        return DataManager.VALUE_PUBLIC_SEARCH_MODE_AUTO == mDataManager.getIntParameters(DataManager.KEY_PUBLIC_SEARCH_MODE);
    }

    private void updateSearchButton(final boolean strStart) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                ((Button) findViewById(R.id.btn_terrestrial_start_search)).setText(strStart ? (isAutoSearch() ? R.string.strStartSearch : R.string.strManualSearch) : R.string.strStopSearch);
            }
        });
    }

    private int getFoundServiceNumber() {
        int found = 0;
        try {
            JSONObject obj = DtvkitGlueClient.getInstance().request("Dvb.getNumberOfServices", new JSONArray());
            found = obj.getInt("data");
            Log.i(TAG, "getFoundServiceNumber found = " + found);
        } catch (Exception ignore) {
            Log.e(TAG, "getFoundServiceNumber Exception = " + ignore.getMessage());
        }
        return found;
    }

        private int getFoundServiceNumberOnSearch() {
        int found = 0;
        try {
            JSONObject obj = DtvkitGlueClient.getInstance().request("Dvb.getCategoryNumberOfServices", new JSONArray());
            JSONObject data = obj.getJSONObject("data");
            found = data.getInt("total_num");
            Log.i(TAG, "getFoundServiceNumberOnSearch found = " + found);
        } catch (Exception ignore) {
            Log.e(TAG, "getFoundServiceNumberOnSearch Exception = " + ignore.getMessage());
        }
        return found;
    }

    private int getSearchProcess(JSONObject data) {
        int progress = 0;
        if (data == null) {
            return progress;
        }
        try {
            //Log.e("SearchProcess", "" + data.toString());
            progress = data.getInt("progress");
        } catch (JSONException ignore) {
            Log.e(TAG, "getSearchProcess Exception = " + ignore.getMessage());
        }
        return progress;
    }

    private void sendOnSignal(final Map<String, Object> map) {
        if (mThreadHandler == null) return;

        String signal = (String) map.get("signal");
        int what;

        if (TextUtils.equals(signal, "DvbtStatusChanged") || TextUtils.equals(signal, "DvbcStatusChanged")) {
            what = MSG_ON_SIGNAL;
        } else if (TextUtils.equals(signal, "UpdateMsgStatus")) {
            what = MSG_UPDATE_MSG_STATUS;
        } else {
            return;
        }

        mThreadHandler.removeMessages(what);
        Message mess = mThreadHandler.obtainMessage(what, 0, 0, map);
        boolean info = mThreadHandler.sendMessageDelayed(mess, 0);

        Log.d(TAG, "sendMessage " + signal + " what=" + what + " result=" + info);
    }

    private void dealOnSignal(final Map<String, Object> map) {
        if (map == null) {
            Log.d(TAG, "dealOnSignal null map");
            return;
        }

        String signal = (String) map.get("signal");
        JSONObject data = (JSONObject) map.get("data");

        if (signal == null) return;

        int strengthStatus = mParameterManager.getStrengthStatus();
        int qualityStatus = mParameterManager.getQualityStatus();
        int found = 0;
        if (mSearchManualAutoType == DtvkitDvbScanSelect.SEARCH_TYPE_MANUAL) {
            if (getSearchProcess(data) >= 100) {
                found = getFoundServiceNumberOnSearch();
            }
        } else {
            found = getFoundServiceNumberOnSearch();
        }

        if ((mIsDvbt && signal.equals("DvbtStatusChanged")) || (!mIsDvbt && signal.equals("DvbcStatusChanged"))) {
            int progress = getSearchProcess(data);
            Log.d(TAG, "onSignal progress = " + progress);

            setSearchProgress(progress);
            setSearchStatus(String.format(Locale.ENGLISH, "Searching (%d%%)", progress), "");
            setStrengthAndQualityStatus(
                    String.format(Locale.ENGLISH, "Strength: %d%%", strengthStatus),
                    String.format(Locale.ENGLISH, "Quality: %d%%", qualityStatus),
                    String.format(Locale.ENGLISH, "Channel: %d", found)
            );

            if (progress >= 100) {
                sendFinishSearch(false);
            }
            return;
        }

        if ("UpdateMsgStatus".equals(signal)) {
            Log.d(TAG, String.format(Locale.getDefault(), "UpdateMsgStatus: StrengthStatus=%d%%, qualityStatus=%d%%", strengthStatus, qualityStatus));
            setStrengthAndQualityStatus(
                    String.format(Locale.getDefault(), "Strength: %d%%", strengthStatus),
                    String.format(Locale.getDefault(), "Quality: %d%%", qualityStatus),
                    null
            );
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

    private void trylockForScanParaChange(){
        if (isPipOrFccEnable()) {
            Log.d(TAG, "Pip and Fcc can't start signal check");
            return;
        }

        if (DataManager.VALUE_PUBLIC_SEARCH_MODE_AUTO == UI.searchMode) {
            Log.d(TAG, "trylockForScanParaChange auto not need trylock");
            return;
        }
        if (null != mDtvKitScanSignalPresenter) {
            if (DataManager.VALUE_FREQUENCY_MODE == UI.isFrequencyMode) {
                String freq = "0";
                if (UI.mDvbFreqAutoEdit != null) {
                    freq = String.valueOf(UI.mDvbFreqAutoEdit.getFloatValue());
                }
                if (mIsDvbt) {
                    mDtvKitScanSignalPresenter.freqTunerTryLock(freq);
                } else {
                    String dvbcSymbol = String.valueOf(DataManager.VALUE_DVBC_SYMBOL_RATE);
                    if (UI.mDvbcSymAutoEdit != null) {
                        dvbcSymbol = String.valueOf(UI.mDvbcSymAutoEdit.getValue());
                    }
                    mDtvKitScanSignalPresenter.dvbcSymbolTryLock(dvbcSymbol, freq);
                }
            } else {
                mDtvKitScanSignalPresenter.channelTunerTryLock();
            }
        } else {
            Log.e(TAG, "trylockForScanParaChange DtvKitScanSignalPresenter is null");
        }
    }

    private int bandWidthStrToInt(String bandWidthStr) {
        int ret = 3;

        if ("5MHZ".equalsIgnoreCase(bandWidthStr)) {
            ret = 0;
        } else if ("6MHZ".equalsIgnoreCase(bandWidthStr)) {
            ret = 1;
        } else if ("7MHZ".equalsIgnoreCase(bandWidthStr)) {
            ret = 2;
        } else if ("8MHZ".equalsIgnoreCase(bandWidthStr)) {
            ret = 3;
        } else if ("10MHZ".equalsIgnoreCase(bandWidthStr)) {
            ret = 4;
        }

        return ret;
    }

    private int transmissionStrToInt(String transmission) {
        int ret = 3;

        if ("1K".equalsIgnoreCase(transmission)) {
            ret = 0;
        } else if ("2K".equalsIgnoreCase(transmission)) {
            ret = 1;
        } else if ("4K".equalsIgnoreCase(transmission)) {
            ret = 2;
        } else if ("8K".equalsIgnoreCase(transmission)) {
            ret = 3;
        } else if ("16K".equalsIgnoreCase(transmission)) {
            ret = 4;
        } else if ("32K".equalsIgnoreCase(transmission)) {
            ret = 5;
        }

        return ret;
    }

    private int modulationStrToInt(String modulation) {
        int ret = 5;//default auto

        if ("QAM16".equalsIgnoreCase(modulation)) {
            ret = 0;
        } else if ("QAM32".equalsIgnoreCase(modulation)) {
            ret = 1;
        } else if ("QAM64".equalsIgnoreCase(modulation)) {
            ret = 2;
        } else if ("QAM128".equalsIgnoreCase(modulation)) {
            ret = 3;
        } else if ("QAM256".equalsIgnoreCase(modulation)) {
            ret = 4;
        }

        return ret;
    }

    private void sendScanFinishBroadcast() {
        if (mParameterManager.checkIsFvpUkCountry()) {
            com.droidlogic.dtvkit.inputsource.searchguide.FvpSearchBroadcast.sendBroadcast(this);
        }
    }

    private boolean isPipOrFccEnable(){
        if (PropSettingManager.getBoolean(PropSettingManager.ENABLE_FULL_PIP_FCC_ARCHITECTURE, false)) {
            if (PropSettingManager.getBoolean(PropSettingManager.ENABLE_PIP_SUPPORT, false) || PropSettingManager.getBoolean(PropSettingManager.ENABLE_FCC_SUPPORT, false)) {
                return true;
            }
        }
        return false;
    }

    interface InvalidEditInputListener {
        public void onInputInvalid();
    }

    class AutoNumberEditText {
        private EditText mEditText;
        private int mDefault;
        private String mDefaultHint;
        private int mMinNumber;
        private int mMaxNumber;
        private String mUnit = "";
        private InvalidEditInputListener mListener;
        public AutoNumberEditText(EditText editText, int defaultVal, int min, int max, String unit, InvalidEditInputListener listener) throws Exception {
            if (editText != null) {
                mEditText = editText;
                if (defaultVal < min || defaultVal > max)
                    defaultVal = 0;
                if (min > max) {
                    min = max - 1;
                }
                if (unit == null) {
                    unit = "";
                }
                mDefault = defaultVal;
                mMinNumber = min;
                mMaxNumber = max;
                mListener = listener;
                mUnit = unit;
                mDefaultHint = (defaultVal == 0) ? "Auto" : defaultVal + " " + unit;
                editText.setHint(mDefaultHint);
                editText.setText("");
                editText.setEnabled(true);
            } else {
                throw new Exception("Cannot use null EditText here.");
            }
            mEditText.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                @Override
                public void onFocusChange(View v, boolean hasFocus) {
                    if (hasFocus) {
                        mEditText.setHint("" + mMinNumber + "~" + mMaxNumber + " " + mUnit);
                    } else {
                        String strValue = mEditText.getText().toString();
                        float value = mDefault;
                        try {
                            value = Float.parseFloat(strValue);
                        } catch (Exception e) {
                        }
                        if (value > mMaxNumber || value < mMinNumber) {
                            if (mListener != null && value != mDefault) {
                                mListener.onInputInvalid();
                            }
                            mEditText.setHint(mDefaultHint);
                            mEditText.setText("");
                        } else {
                            if (mDefault != value) {
                                mEditText.setHint(strValue);
                            } else {
                                mEditText.setHint(mDefaultHint);
                            }
                        }
                    }
                }
            });
        }
        public void updateDefault(int defaultVal) {
            if (defaultVal < mMinNumber || defaultVal > mMaxNumber)
                defaultVal = 0;
            if (defaultVal != mDefault) {
                mDefault = defaultVal;
                mDefaultHint = (defaultVal == 0) ? "Auto" : defaultVal + " " + mUnit;
            }
            mEditText.setHint(mDefaultHint);
            mEditText.setText("");
        }
        public int getValue() {
            int ret = mDefault;
            String strValue = mEditText.getText().toString();
            if (TextUtils.isEmpty(strValue)) {
                if (mEditText.getHint() != null) {
                    strValue = mEditText.getHint().toString();
                }
                if (TextUtils.isEmpty(strValue)) {
                    return ret;
                }
            }
            try {
                ret = Integer.parseInt(strValue);
            } catch (Exception e) {
                return mDefault;
            }
            if (ret > mMaxNumber || ret < mMinNumber) {
                ret = mDefault;
            }
            return ret;
        }

        public float getFloatValue() {
            float ret = mDefault;
            String strValue = mEditText.getText().toString();
            if (TextUtils.isEmpty(strValue)) {
                if (mEditText.getHint() != null) {
                    strValue = mEditText.getHint().toString();
                }
                if (TextUtils.isEmpty(strValue)) {
                    return ret;
                }
            }
            try {
                ret = Float.parseFloat(strValue);
            } catch (Exception e) {
                return mDefault;
            }
            if (ret > mMaxNumber || ret < mMinNumber) {
                ret = mDefault;
            }
            return ret;
        }

        public void setEnabled(boolean enable) {
            mEditText.setEnabled(enable);
        }
    }

    // UI layout
    /*
     *** DVB-C AUTO
     * LCN On
     * Search Mode| Operator| AutoScanType(Quick/Network/Full/Blind)
     * Network ID:---
     * Channel Frequency:---
     * => Network ID, Channel Frequency is invisible for Full/Blind
     *** DVB-C MANUAL
     * Search Mode| Search Method(Number/Frequency)
     * Symbol Rate:---
     * Channel Number(or Channel Frequency):---
     * => Symbol Rate is invisible for Channel Number
     *** DVB-T AUTO
     * LCN On
     * Search Mode
     *** DVB-T MANUAL
     * Search Mode| Search Method(Number/Frequency)| Bandwidth(5MHz/6Mhz/...)| Mode(1K/2K/...)| Type(DVB-T/DVB-T2)
     * Channel Number(or Channel Frequency):---
     * => Bandwidth , Mode, Type is unavailable for Frequency
     */
    private final class UIElement {
        Intent mIntent;
        CheckBox checkBoxLcnOrNit;
        Spinner spinner_search_mode;
        // ll_option_mode_1
        LinearLayout layout_1_search_method;
        TextView textView_1_search_method;
        Spinner spinner_1_search_method;
        // ll_option_mode_2
        LinearLayout layout_2_dvbc_operator, layout_2_dvbt_bandwidth;
        TextView textView_2_dvbc_operator, textView_2_dvbt_bandwidth;
        Spinner spinner_2_dvbc_operator, spinner_2_dvbt_bandwidth;
        // ll_option_mode_3
        LinearLayout layout_3_qam_mode;
        TextView textView_3_qam_mode;
        Spinner spinner_3_qam_mode;
        // ll_option_mode_4
        LinearLayout layout_4_dvbt_type, layout_4_dvbc_auto_scan_type;
        TextView textView_4_dvbt_type, textView_4_dvbc_auto_scan_type;
        Spinner spinner_4_dvbt_type, spinner_4_dvbc_auto_scan_type;

        LinearLayout ll_symbol_rate_Nid;
        TextView textView_symbol_rate_Nid;
        EditText editText_symbol_rate_Nid;
        LinearLayout ll_channel_frequency;
        TextView textView_channel_frequency;
        EditText editText_channel_frequency;
        LinearLayout ll_channel_number;
        Spinner spinner_channel_number;
        Button btn_option_set;
        Button btn_terrestrial_search;

        AutoNumberEditText mDvbcNitAutoEdit = null;
        AutoNumberEditText mDvbcSymAutoEdit = null;
        AutoNumberEditText mDvbFreqAutoEdit = null;

        int searchMode = DataManager.VALUE_PUBLIC_SEARCH_MODE_AUTO;
        int isFrequencyMode = DataManager.VALUE_FREQUENCY_MODE;
        int dvbSearchChannelNumber = 0;
        int dvbtBandwidth = 0;
        int dvbMode = 0;
        int dvbtType = 0;
        public UIElement(Intent intent) {
            mIntent = new Intent(intent);
            checkBoxLcnOrNit = findViewById(R.id.lcn_nit_switch);
            spinner_search_mode = findViewById(R.id.search_mode_spinner);
            layout_1_search_method = findViewById(R.id.ll_option_mode_1);
            layout_2_dvbt_bandwidth = findViewById(R.id.ll_option_mode_2);
            layout_2_dvbc_operator = layout_2_dvbt_bandwidth;
            layout_3_qam_mode = findViewById(R.id.ll_option_mode_3);
            layout_4_dvbt_type = findViewById(R.id.ll_option_mode_4);
            layout_4_dvbc_auto_scan_type = layout_4_dvbt_type;

            textView_1_search_method = findViewById(R.id.option_mode_1_text);
            textView_2_dvbt_bandwidth = findViewById(R.id.option_mode_2_text);
            textView_2_dvbc_operator = textView_2_dvbt_bandwidth;
            textView_3_qam_mode = findViewById(R.id.option_mode_3_text);
            textView_4_dvbt_type = findViewById(R.id.option_mode_4_text);
            textView_4_dvbc_auto_scan_type = textView_4_dvbt_type;

            spinner_1_search_method = findViewById(R.id.search_mode_1_spinner);
            spinner_2_dvbt_bandwidth = findViewById(R.id.search_mode_2_spinner);
            spinner_2_dvbc_operator = spinner_2_dvbt_bandwidth;
            spinner_3_qam_mode = findViewById(R.id.search_mode_3_spinner);
            spinner_4_dvbt_type = findViewById(R.id.search_mode_4_spinner);
            spinner_4_dvbc_auto_scan_type = spinner_4_dvbt_type;

            ll_symbol_rate_Nid = findViewById(R.id.ll_edit_layout_1);
            textView_symbol_rate_Nid = findViewById(R.id.edit_textview_1);
            editText_symbol_rate_Nid = findViewById(R.id.edit_text_1);

            ll_channel_frequency = findViewById(R.id.ll_edit_layout_2);
            textView_channel_frequency = findViewById(R.id.edit_textview_2);
            editText_channel_frequency = findViewById(R.id.edit_text_2);

            ll_channel_number = findViewById(R.id.ll_channel_number_container);
            spinner_channel_number = findViewById(R.id.public_search_channel_spinner);

            btn_option_set = findViewById(R.id.option_set_btn);
            btn_terrestrial_search = findViewById(R.id.btn_terrestrial_start_search);

            initView();
        }

        void initView() {
            final String inputId;
            final String pvrStatus;
            if (mIntent != null) {
                inputId = mIntent.getStringExtra(TvInputInfo.EXTRA_INPUT_ID);
                pvrStatus = mIntent.getStringExtra(ConstantManager.KEY_LIVETV_PVR_STATUS);
            } else {
                inputId = null;
                pvrStatus = null;
            }

            searchMode = mDataManager.getIntParameters(DataManager.KEY_PUBLIC_SEARCH_MODE);
            isFrequencyMode = mDataManager.getIntParameters(DataManager.KEY_IS_FREQUENCY);
            dvbSearchChannelNumber = mDataManager.getIntParameters(
                    mIsDvbt ? DataManager.KEY_SEARCH_DVBT_CHANNEL_NAME : DataManager.KEY_SEARCH_DVBC_CHANNEL_NAME);
            btn_option_set.setOnClickListener(v -> {
                Intent intentSet = new Intent();
                if (inputId != null) {
                    intentSet.putExtra(TvInputInfo.EXTRA_INPUT_ID, inputId);
                }
                String pvrFlag = PvrStatusConfirmManager.read(DtvkitDvbtSetup.this, PvrStatusConfirmManager.KEY_PVR_CLEAR_FLAG);
                if (pvrStatus != null && PvrStatusConfirmManager.KEY_PVR_CLEAR_FLAG_FIRST.equals(pvrFlag)) {
                    intentSet.putExtra(ConstantManager.KEY_LIVETV_PVR_STATUS, pvrStatus);
                } else {
                    intentSet.putExtra(ConstantManager.KEY_LIVETV_PVR_STATUS, "");
                }
                intentSet.setClassName(DataManager.KEY_PACKAGE_NAME, DataManager.KEY_ACTIVITY_SETTINGS);
                startActivity(intentSet);
                mDataManager.saveIntParameters(DataManager.KEY_SELECT_SEARCH_ACTIVITY, DataManager.SELECT_SETTINGS);
            });
            btn_terrestrial_search.setEnabled(true);
            btn_terrestrial_search.setOnClickListener(v -> {
                long currentTime = SystemClock.elapsedRealtime();
                if (currentTime - clickLastTime > 500) {
                    clickLastTime = currentTime;
                    if (!mInAutomaticMode) {
                        if (mStartSearch) {
                            sendCancelSearch();
                        } else {
                            btn_terrestrial_search.setText(R.string.strStopSearch);
                            onStartSearchClick();
                            if (null != mDtvKitScanSignalPresenter) {
                                mDtvKitScanSignalPresenter.stopMonitorSignal();
                            }
                        }
                    }
                }
            });
            btn_terrestrial_search.requestFocus();

            checkBoxLcnOrNit.setOnClickListener(
                    v -> mParameterManager.setAutomaticOrderingEnabled(checkBoxLcnOrNit.isChecked()));

            spinner_3_qam_mode.setOnItemSelectedListener(new OnItemSelectedListener() {
                @Override
                public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                    if (searchMode != DataManager.VALUE_PUBLIC_SEARCH_MODE_AUTO) {
                        if (position == dvbMode) {
                            Log.d(TAG, "spinner_3_qam_mode select same position = " + position);
                            return;
                        }
                        Log.d(TAG, "spinner_3_qam_mode onItemSelected position = " + position);
                        dvbMode = position;
                        if (isFrequencyMode == DataManager.VALUE_FREQUENCY_MODE) {
                            mDataManager.saveIntParameters(mIsDvbt ? DataManager.KEY_DVBT_MODE : DataManager.KEY_DVBC_MODE, position);
                            trylockForScanParaChange();
                        }
                    }
                }

                @Override
                public void onNothingSelected(AdapterView<?> parent) {
                    // TODO Auto-generated method stub
                }
            });

            spinner_search_mode.setSelection(searchMode);
            spinner_search_mode.setOnItemSelectedListener(new OnItemSelectedListener() {
                @Override
                public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                    if (position == searchMode) {
                        Log.d(TAG, "spinner_search_mode select same position = " + position);
                        return;
                    }
                    searchMode = position;
                    Log.d(TAG, "spinner_search_mode onItemSelected position = " + position);
                    mDataManager.saveIntParameters(DataManager.KEY_PUBLIC_SEARCH_MODE, position);
                    updateUi();
                }

                @Override
                public void onNothingSelected(AdapterView<?> parent) {
                    // TODO Auto-generated method stub
                }
            });

            spinner_1_search_method.setOnItemSelectedListener(new OnItemSelectedListener() {
                @Override
                public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                    if (position == isFrequencyMode) {
                        Log.d(TAG, "spinner_1_search_method select same position = " + position);
                        return;
                    }
                    isFrequencyMode = position;
                    Log.d(TAG, "spinner_1_search_method onItemSelected position = " + position);
                    mDataManager.saveIntParameters(DataManager.KEY_IS_FREQUENCY, position);
                    updateUi();
                    if (isFrequencyMode != DataManager.VALUE_FREQUENCY_MODE) {
                        if (mIsDvbt) {
                            int bandwidthPosition = getParamIndexFromChannelTable(UI.dvbSearchChannelNumber, "bandWidth");
                            spinner_2_dvbt_bandwidth.setSelection(bandwidthPosition);
                            mDataManager.saveIntParameters(DataManager.KEY_DVBT_BANDWIDTH, bandwidthPosition);
                        } else {
                            int modulationPosition = getParamIndexFromChannelTable(UI.dvbSearchChannelNumber, "modulation");
                            spinner_3_qam_mode.setSelection(modulationPosition);
                            mDataManager.saveIntParameters(DataManager.KEY_DVBC_MODE, modulationPosition);
                            if (mDvbcSymAutoEdit != null) {
                                mDvbcSymAutoEdit.updateDefault(getParamIndexFromChannelTable(UI.dvbSearchChannelNumber, "symbol"));
                            }
                        }
                    }
                }

                @Override
                public void onNothingSelected(AdapterView<?> parent) {
                    // TODO Auto-generated method stub
                }
            });

            spinner_channel_number.setOnItemSelectedListener(new OnItemSelectedListener() {
                @Override
                public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                    if (position == dvbSearchChannelNumber) {
                        if (mIsDvbt ? (dvbtBandwidth == getParamIndexFromChannelTable(position, "bandWidth") &&
                                dvbMode == getParamIndexFromChannelTable(position, "mode"))
                                : (getParamIndexFromChannelTable(position, "modulation") == dvbMode)) {
                            Log.d(TAG, "spinner_channel_number select same position = " + position);
                            return;
                        }
                    }
                    dvbSearchChannelNumber = position;
                    Log.d(TAG, "spinner_channel_number onItemSelected position = " + position);
                    if (mIsDvbt) {
                        mDataManager.saveIntParameters(DataManager.KEY_SEARCH_DVBT_CHANNEL_NAME, position);
                        int bandwidthPosition = getParamIndexFromChannelTable(position, "bandWidth");
                        spinner_2_dvbt_bandwidth.setSelection(bandwidthPosition);
                        mDataManager.saveIntParameters(DataManager.KEY_DVBT_BANDWIDTH, bandwidthPosition);
                        int modePosition = getParamIndexFromChannelTable(position, "mode");
                        spinner_3_qam_mode.setSelection(modePosition);
                        mDataManager.saveIntParameters(DataManager.KEY_DVBT_MODE, modePosition);
                    } else {
                        mDataManager.saveIntParameters(DataManager.KEY_SEARCH_DVBC_CHANNEL_NAME, position);
                        int modulationPosition = getParamIndexFromChannelTable(position, "modulation");
                        spinner_3_qam_mode.setSelection(modulationPosition);
                        mDataManager.saveIntParameters(DataManager.KEY_DVBC_MODE, modulationPosition);
                        if (mDvbcSymAutoEdit != null) {
                            mDvbcSymAutoEdit.updateDefault(getParamIndexFromChannelTable(position, "symbol"));
                        }
                    }
                    trylockForScanParaChange();
                }

                @Override
                public void onNothingSelected(AdapterView<?> parent) {
                    // TODO Auto-generated method stub
                }
            });

            if (mIsDvbt) {
                spinner_2_dvbt_bandwidth.setOnItemSelectedListener(new OnItemSelectedListener() {
                    @Override
                    public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                        if (searchMode != DataManager.VALUE_PUBLIC_SEARCH_MODE_AUTO) {
                            if (position == dvbtBandwidth) {
                                Log.d(TAG, "spinner_2_dvbt_bandwidth select same position = " + position);
                                return;
                            }
                            dvbtBandwidth = position;
                            Log.d(TAG, "spinner_2_dvbt_bandwidth onItemSelected position = " + position);
                            if (isFrequencyMode == DataManager.VALUE_FREQUENCY_MODE) {
                                mDataManager.saveIntParameters(DataManager.KEY_DVBT_BANDWIDTH, position);
                                trylockForScanParaChange();
                            }
                        }
                    }

                    @Override
                    public void onNothingSelected(AdapterView<?> parent) {
                        // TODO Auto-generated method stub
                    }
                });

                spinner_4_dvbt_type.setOnItemSelectedListener(new OnItemSelectedListener() {
                    @Override
                    public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                        if (position == dvbtType) {
                            Log.d(TAG, "spinner_4_dvbt_type same position = " + position);
                            return;
                        }
                        dvbtType = position;
                        Log.d(TAG, "spinner_4_dvbt_type onItemSelected position = " + position);
                        mDataManager.saveIntParameters(DataManager.KEY_DVBT_TYPE, position);
                        trylockForScanParaChange();
                    }

                    @Override
                    public void onNothingSelected(AdapterView<?> parent) {
                        // TODO Auto-generated method stub
                    }
                });
            } else {
                spinner_4_dvbc_auto_scan_type.setOnItemSelectedListener(new OnItemSelectedListener() {
                    @Override
                    public void onItemSelected(AdapterView<?> adapterView, View view, int position, long id) {
                        String value = mDataManager.getPrefs(KEY_DVBC_AUTO_SCAN_TYPE);
                        int oldPos = 0;
                        try {
                            oldPos = Integer.parseInt(value);
                        } catch (NumberFormatException ignored) {}
                        if (position == oldPos) {
                            Log.i(TAG, "spinner_4_dvbc_auto_scan_type same position=" + position);
                            return;
                        }
                        Log.d(TAG, "spinner_4_dvbc_auto_scan_type onItemSelected position = " + position);
                        mDataManager.setPrefs(KEY_DVBC_AUTO_SCAN_TYPE, String.valueOf(position));
                        updateDvbcNetworkIdAndFrequencyInput();
                    }

                    @Override
                    public void onNothingSelected(AdapterView<?> adapterView) {
                    }
                });

                spinner_2_dvbc_operator.setOnItemSelectedListener(new OnItemSelectedListener() {
                    @Override
                    public void onItemSelected(AdapterView<?> adapterView, View view, int i, long l) {
                        int idx = getDvbCOperatorIndex();
                        if (i == idx) {
                            Log.i(TAG, "spinner_2_dvbc_operator same position=" + i);
                            return;
                        }
                        mDataManager.setPrefs(KEY_DVBC_AUTO_OPERATOR_INDEX, String.valueOf(i));
                        String operator = (String) adapterView.getSelectedItem();
                        Log.i(TAG, "operator_spinner :" + operator + ", i=" + i + ", l=" + l);
                        try {
                            if (mOperatorList != null && mOperatorList.length() > 0) {
                                for (int j = 0; j < mOperatorList.length(); j++) {
                                    JSONObject object = (JSONObject) mOperatorList.get(j);
                                    if (object != null) {
                                        if (object.optString("operators_name").equals(operator)) {
                                            mParameterManager.setOperatorType(ParameterManager.SIGNAL_QAM,
                                                    object.getInt("operators_value"));
                                            break;
                                        }
                                    }
                                }
                            }
                        } catch (Exception e) {
                        }
                        updateUi();
                    }

                    @Override
                    public void onNothingSelected(AdapterView<?> adapterView) {
                    }
                });
            }

            editText_channel_frequency.addTextChangedListener (new TextWatcher(){
                private String mText;
                private int mCursor;
                private boolean charAdd = true;
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                }

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                    mCursor = start;
                    mText = s.toString();
                    charAdd = count > 0;
                }

                @Override
                public void afterTextChanged(Editable s) {
                    if (!TextUtils.isEmpty(s)) {
                        Log.d(TAG, "frequency afterTextChanged = " + s);
                        if (!mText.contains(".") && charAdd) {
                            editText_channel_frequency.removeTextChangedListener(this);
                            s.append(".00");
                            editText_channel_frequency.setSelection(mCursor + 1);
                            editText_channel_frequency.addTextChangedListener(this);
                        }
                        trylockForScanParaChange();
                    }
                }
            });

            editText_symbol_rate_Nid.addTextChangedListener (new TextWatcher(){
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                }

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                }

                @Override
                public void afterTextChanged(Editable s) {
                    if (null != s) {
                        Log.d(TAG, "dvbc_symbol_edit afterTextChanged = " + s.toString());
                        trylockForScanParaChange();
                    }
                }
            });
        }

        void updateUi() {
            updateCheckBoxLcnOrNit();
            if (mIsDvbt) {
                dvbMode = mDataManager.getIntParameters(DataManager.KEY_DVBT_MODE);
                dvbtType = mDataManager.getIntParameters(DataManager.KEY_DVBT_TYPE);
                dvbtBandwidth = mDataManager.getIntParameters(DataManager.KEY_DVBT_BANDWIDTH);
                if (searchMode == DataManager.VALUE_PUBLIC_SEARCH_MODE_AUTO) {
                    update_T_Auto();
                } else {
                    update_T_Manual();
                }
            } else {
                dvbMode = mDataManager.getIntParameters(DataManager.KEY_DVBC_MODE);
                if (searchMode == DataManager.VALUE_PUBLIC_SEARCH_MODE_AUTO) {
                    update_C_Auto();
                } else {
                    update_C_Manual();
                }
            }
            // after Operator update
            createEditTextWrapper();
            trylockForScanParaChange();
            if (searchMode == DataManager.VALUE_PUBLIC_SEARCH_MODE_AUTO) {
                if (!isPipOrFccEnable()) {
                    findViewById(R.id.channel_holder).setVisibility(View.GONE);
                    if (null != mDtvKitScanSignalPresenter) {
                        mDtvKitScanSignalPresenter.stopMonitorSignal();
                    }
                }
            } else {
                if (!isPipOrFccEnable()) {
                    findViewById(R.id.channel_holder).setVisibility(View.VISIBLE);
                    if (null != mDtvKitScanSignalPresenter) {
                        mDtvKitScanSignalPresenter.startMonitorSignal();
                    }
                }
            }
        }

        private void createEditTextWrapper() {
            try {
                InvalidEditInputListener listener = () -> Toast.makeText(DtvkitDvbtSetup.this, "Invalid input numbers!", Toast.LENGTH_SHORT).show();
                if (!mIsDvbt) {
                    boolean autoMode = searchMode == DataManager.VALUE_PUBLIC_SEARCH_MODE_AUTO;
                    int freq = getChannelFrequency(474);
                    if (autoMode) {
                        mDvbcSymAutoEdit = null;
                        mDvbcNitAutoEdit = new AutoNumberEditText(editText_symbol_rate_Nid,
                                getDvbcNetworkId(0),
                                mIsZiggo ? 0 : 1, mIsZiggo ? 65535 : 99999, "", listener);
                        mDvbFreqAutoEdit = new AutoNumberEditText(editText_channel_frequency, mIsZiggo ? freq : 0, 44, 870, "MHz", listener);
                    } else {
                        int symbol = mDataManager.getIntParameters(DataManager.KEY_DVBC_SYMBOL_RATE);
                        mDvbcNitAutoEdit = null;
                        mDvbcSymAutoEdit = new AutoNumberEditText(editText_symbol_rate_Nid,
                                symbol, 1, 10000, "", listener);
                        mDvbFreqAutoEdit = new AutoNumberEditText(editText_channel_frequency, freq, 44, 870, "MHz", listener);
                    }
                } else {
                    int freq = getChannelFrequency(474);
                    mDvbFreqAutoEdit = new AutoNumberEditText(editText_channel_frequency, freq, 44, 870, "MHz", listener);
                }
            } catch (Exception ignored) {
            }
        }

        private int getChannelFrequency(int defaultValue) {
            int freq = defaultValue;
            if (DataManager.VALUE_PUBLIC_SEARCH_MODE_AUTO == UI.searchMode) {
                if (mIsZiggo) {
                    freq = getOrSetIntData(KEY_DVBC_ZIGGO_QUICK_FREQUENCY, false, 474);
                }
            } else {
                if (mIsDvbt) {
                    freq = getOrSetIntData(KEY_DVBT_CHANNEL_FREQUENCY, false, 474);
                } else {
                    freq = getOrSetIntData(KEY_DVBC_CHANNEL_FREQUENCY, false, 474);
                }
            }
            return freq;
        }

        private int getDvbcNetworkId(int defaultValue) {
            int id = defaultValue;
            if (DataManager.VALUE_PUBLIC_SEARCH_MODE_AUTO == UI.searchMode && mIsZiggo) {
                id = getOrSetIntData(KEY_DVBC_AUTO_NETWORK_INDEX, false, 5555);
            }
            return id;
        }

        private int getDvbCOperatorIndex() {
            String ret = mDataManager.getPrefs(KEY_DVBC_AUTO_OPERATOR_INDEX);
            int idx = 0;
            try {
                idx = Integer.parseInt(ret);
            } catch (NumberFormatException ignored) {}
            return idx;
        }

        private void updateCheckBoxLcnOrNit() {
            if (searchMode == DataManager.VALUE_PUBLIC_SEARCH_MODE_AUTO) {
                checkBoxLcnOrNit.setVisibility(View.VISIBLE);
            } else {
                checkBoxLcnOrNit.setVisibility(View.GONE);
            }
            if (mParameterManager.checkIsFvpUkCountry()) {
                checkBoxLcnOrNit.setChecked(true);
                checkBoxLcnOrNit.setText("Update Search");
                checkBoxLcnOrNit.setOnClickListener(v -> mUpdateSearchFlag = checkBoxLcnOrNit.isChecked());
            } else {
                checkBoxLcnOrNit.setText(R.string.strLcnOnOff);
                checkBoxLcnOrNit.setChecked(mParameterManager.getAutomaticOrderingEnabled());
            }
        }

        private void update_T_Auto() {
            layout_1_search_method.setVisibility(View.INVISIBLE);
            layout_2_dvbt_bandwidth.setVisibility(View.INVISIBLE);
            layout_3_qam_mode.setVisibility(View.INVISIBLE);
            layout_4_dvbt_type.setVisibility(View.INVISIBLE);
            ll_symbol_rate_Nid.setVisibility(View.GONE);
            ll_channel_frequency.setVisibility(View.GONE);
            ll_channel_number.setVisibility(View.GONE);
            btn_terrestrial_search.setText(R.string.strAutoSearch);
        }

        private void update_T_Manual() {
            layout_1_search_method.setVisibility(View.VISIBLE);
            layout_2_dvbt_bandwidth.setVisibility(View.VISIBLE);
            ll_symbol_rate_Nid.setVisibility(View.GONE);

            btn_terrestrial_search.setText(R.string.strManualSearch);
            spinner_1_search_method.setSelection(isFrequencyMode);
            spinner_2_dvbt_bandwidth.setSelection(dvbtBandwidth);
            spinner_3_qam_mode.setSelection(dvbMode);
            spinner_4_dvbt_type.setSelection(dvbtType);

            if (isFrequencyMode == DataManager.VALUE_FREQUENCY_MODE) {
                layout_3_qam_mode.setVisibility(View.VISIBLE);
                layout_4_dvbt_type.setVisibility(View.VISIBLE);
                ll_channel_frequency.setVisibility(View.VISIBLE);
                ll_channel_number.setVisibility(View.GONE);
            } else {
                layout_3_qam_mode.setVisibility(View.INVISIBLE);
                layout_4_dvbt_type.setVisibility(View.INVISIBLE);
                ll_channel_frequency.setVisibility(View.GONE);
                ll_channel_number.setVisibility(View.VISIBLE);
            }

            if (layout_3_qam_mode.getVisibility() == View.VISIBLE) {
                ArrayAdapter<String> adapter = new ArrayAdapter<>(DtvkitDvbtSetup.this,
                        android.R.layout.simple_spinner_item,
                        getResources().getStringArray(R.array.dvbt_mode_entries));
                adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
                spinner_3_qam_mode.setAdapter(adapter);
                spinner_3_qam_mode.setSelection(dvbMode);
            }
            if (layout_4_dvbt_type.getVisibility() == View.VISIBLE) {
                ArrayAdapter<String> adapter = new ArrayAdapter<>(DtvkitDvbtSetup.this,
                        android.R.layout.simple_spinner_item,
                        getResources().getStringArray(R.array.dvbt_type_entries));
                adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
                spinner_4_dvbt_type.setAdapter(adapter);
                spinner_4_dvbt_type.setSelection(dvbtType);
            }
            fillChannelTableSpinner();
        }

        private void update_C_Auto() {
            layout_1_search_method.setVisibility(View.GONE);
            textView_2_dvbc_operator.setText(R.string.strOperator);
            textView_4_dvbc_auto_scan_type.setText(R.string.strDvbcAutoScanType);
            if (mOperatorList == null || mOperatorList.length() == 0) {
                layout_2_dvbc_operator.setVisibility(View.GONE);
            } else {
                layout_2_dvbc_operator.setVisibility(View.VISIBLE);
            }
            layout_3_qam_mode.setVisibility(View.GONE);
            layout_4_dvbc_auto_scan_type.setVisibility(View.VISIBLE);
            ll_channel_number.setVisibility(View.GONE);
            textView_symbol_rate_Nid.setText(R.string.strDvbcNetworkId);

            btn_terrestrial_search.setText(R.string.strAutoSearch);
            int operatorIndex = updateDvbCOperatorSpinner();
            // setEnabled after flag changed
            spinner_search_mode.setEnabled(!mIsZiggo);
            updateDvbcAutoScanTypeSpinner();
            updateDvbcNetworkIdAndFrequencyInput();
            updateDvbcOperator(operatorIndex);
        }

        private void update_C_Manual() {
            spinner_search_mode.setEnabled(true);
            layout_1_search_method.setVisibility(View.VISIBLE);
            layout_2_dvbc_operator.setVisibility(View.GONE);
            layout_3_qam_mode.setVisibility(View.VISIBLE);
            layout_4_dvbc_auto_scan_type.setVisibility(View.GONE);
            ll_symbol_rate_Nid.setVisibility(View.VISIBLE);

            btn_terrestrial_search.setText(R.string.strManualSearch);
            textView_symbol_rate_Nid.setText(R.string.dvbt_search_symbol_rate);
            ArrayAdapter<String> adapter = new ArrayAdapter<>(DtvkitDvbtSetup.this,
                    android.R.layout.simple_spinner_item,
                    getResources().getStringArray(R.array.public_search_method_entries));
            adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            spinner_1_search_method.setAdapter(adapter);
            spinner_1_search_method.setSelection(isFrequencyMode);

            adapter = new ArrayAdapter<>(DtvkitDvbtSetup.this,
                    android.R.layout.simple_spinner_item,
                    getResources().getStringArray(R.array.dvbc_mode_entries));
            adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            spinner_3_qam_mode.setAdapter(adapter);
            spinner_3_qam_mode.setSelection(dvbMode);

            if (isFrequencyMode == DataManager.VALUE_FREQUENCY_MODE) {
                ll_channel_frequency.setVisibility(View.VISIBLE);
                ll_channel_number.setVisibility(View.GONE);
            } else {
                ll_channel_frequency.setVisibility(View.GONE);
                ll_channel_number.setVisibility(View.VISIBLE);
            }

            if (isFrequencyMode == DataManager.VALUE_FREQUENCY_MODE) {
                spinner_3_qam_mode.setEnabled(true);
                if (mDvbcSymAutoEdit != null) {
                    mDvbcSymAutoEdit.setEnabled(true);
                    mDvbcSymAutoEdit.updateDefault(mDataManager.getIntParameters(DataManager.KEY_DVBC_SYMBOL_RATE));
                }
            } else {
                spinner_3_qam_mode.setEnabled(false);
                if (mDvbcSymAutoEdit != null) {
                    mDvbcSymAutoEdit.setEnabled(false);
                    mDvbcSymAutoEdit.updateDefault(getParamIndexFromChannelTable(
                            spinner_channel_number.getSelectedItemPosition(), "symbol"));
                }
            }
            fillChannelTableSpinner();
        }

        private void fillChannelTableSpinner() {
            List<String> newList = new ArrayList<>();
            int select = UI.dvbSearchChannelNumber;
            if (mChannelFreqTable == null || mChannelFreqTable.length() == 0) {
                Log.e(TAG, "updateChannelNameContainer can't find channel freq table");
                return;
            }
            try {
                for (int i = 0; i < mChannelFreqTable.length(); i++) {
                    JSONObject channelTable = (JSONObject)mChannelFreqTable.get(i);
                    int freq = channelTable.optInt("freq", 0);
                    int channelNumber = channelTable.optInt("index", 0);
                    String name = channelTable.optString("name", "ch" + channelNumber);
                    newList.add("NO." + channelNumber + " " + name + " " + freq + "Hz");
                }
            } catch (Exception e) {
                Log.d(TAG, "got invalid channel freq table");
            }
            ArrayAdapter<String> adapter = new ArrayAdapter<>(DtvkitDvbtSetup.this, android.R.layout.simple_spinner_item, newList);
            adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            spinner_channel_number.setAdapter(adapter);
            select = (select < mChannelFreqTable.length()) ? select : 0;
            spinner_channel_number.setSelection(select);
        }

        private void updateDvbcNetworkIdAndFrequencyInput() {
            String value = mDataManager.getPrefs(KEY_DVBC_AUTO_SCAN_TYPE);
            int pos = 0;
            try {
                pos = Integer.parseInt(value);
            } catch (NumberFormatException ignored) {}
            if (pos <= 1) {
                ll_symbol_rate_Nid.setVisibility(View.VISIBLE);
                ll_channel_frequency.setVisibility(View.VISIBLE);
            } else {
                ll_symbol_rate_Nid.setVisibility(View.GONE);
                ll_channel_frequency.setVisibility(View.GONE);
            }
        }

        private String getOrSetStringData(String key, boolean set, String value) {
            String result = "";
            if (set) {
                mDataManager.setPrefs(key, value);
            } else {
                result = mDataManager.getPrefs(key);
                if (TextUtils.isEmpty(result)) {
                    result = value;
                }
            }
            return result;
        }

        private int getOrSetIntData(String key, boolean set, int val) {
            String result = getOrSetStringData(key, set, String.valueOf(val));
            if (set) {
                return 0;
            } else {
                if (TextUtils.isEmpty(result) || !TextUtils.isDigitsOnly(result)) {
                    return val;
                }
                return Integer.parseInt(result);
            }
        }

        private void saveNetworkIdAndFrequency() {
            float freqInput = 0;
            if (mDvbFreqAutoEdit != null) {
                freqInput = mDvbFreqAutoEdit.getFloatValue();
            }
            if (UI.searchMode == DataManager.VALUE_PUBLIC_SEARCH_MODE_AUTO) {
                if (mIsZiggo) {
                    getOrSetIntData(KEY_DVBC_AUTO_NETWORK_INDEX, true, mDvbcNitAutoEdit.getValue());
                    if (freqInput > 0) {
                        getOrSetIntData(KEY_DVBC_ZIGGO_QUICK_FREQUENCY, true, (int) freqInput);
                    }
                }
            } else {
                if (freqInput > 0) {
                    getOrSetIntData(mIsDvbt ? KEY_DVBT_CHANNEL_FREQUENCY : KEY_DVBC_CHANNEL_FREQUENCY, true, (int) freqInput);
                }
            }
        }

        private int getUpdatedDvbcSymbolRate() {
            int parameter = DataManager.VALUE_DVBC_SYMBOL_RATE;
            if (mDvbcSymAutoEdit != null) {
                parameter = mDvbcSymAutoEdit.getValue();
            }
            mDataManager.saveIntParameters(DataManager.KEY_DVBC_SYMBOL_RATE, parameter);

            return parameter;
        }

        private void updateDvbcOperator(int index) {
            if (mOperatorList != null && mOperatorList.length() > index) {
                JSONObject operator = mOperatorList.optJSONObject(index);
                if (operator != null) {
                    int networkID = operator.optInt("Networkid", 0);
                    int symbolRate = operator.optInt("SymbolRate", 0);
                    int freq = operator.optInt("Frequency", 0);
                    freq = freq / 1000;
                    networkID = getDvbcNetworkId(networkID);
                    freq = getChannelFrequency(freq);
                    updateDvbcEditInfo(networkID, symbolRate, freq);
                } else {
                    updateDvbcEditInfo(0, 0, 0);
                }
            }
        }

        private void updateDvbcEditInfo(int networkid, int symbolRate, int freq) {
            if (mDvbcNitAutoEdit != null) {
                mDvbcNitAutoEdit.updateDefault(networkid);
            }
            if (mDvbcSymAutoEdit != null) {
                mDvbcSymAutoEdit.updateDefault(symbolRate);
            }
            if (mDvbFreqAutoEdit != null) {
                mDvbFreqAutoEdit.updateDefault(freq);
            }
        }

        /* after country change, KEY_DVBC_AUTO_OPERATOR_INDEX may be Inconsistent with DTVKit given */
        /* update ziggo flag */
        private int updateDvbCOperatorSpinner() {
            mIsZiggo = false;
            if (mOperatorList == null || mOperatorList.length() == 0) {
                return 0;
            }
            int saved_idx = getDvbCOperatorIndex();
            List<String> operatorStrList = new ArrayList<>();
            int operator_code = -1;
            int newIndex = 0;
            try {
                for (int i = 0; i < mOperatorList.length(); i++) {
                    JSONObject operator = (JSONObject) mOperatorList.get(i);
                    String name = operator.optString("operators_name");
                    operatorStrList.add(name);
                }
                newIndex = saved_idx < mOperatorList.length() ? saved_idx : 0;
                JSONObject operator = (JSONObject) mOperatorList.get(newIndex);
                operator_code = operator.optInt("operators_value");
            } catch (Exception ignored) {
            }
            mIsZiggo = operator_code == ZIGGO_OPERATOR_CODE;
            Log.d(TAG, "update isZiggo:" + mIsZiggo);
            ArrayAdapter<String> adapter = new ArrayAdapter<>(DtvkitDvbtSetup.this,
                    android.R.layout.simple_spinner_item, operatorStrList);
            adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            spinner_2_dvbc_operator.setAdapter(adapter);
            spinner_2_dvbc_operator.setSelection(newIndex);
            return newIndex;
        }

        private void updateDvbcAutoScanTypeSpinner() {
            if (mIsDvbt) {
                return;
            }
            List<String> list = new ArrayList<>();
            if (mIsZiggo) {
                list.add("Quick");
            } else {
                list.addAll(Arrays.asList(getResources().getStringArray(R.array.dvbc_scantype_entries)));
            }
            int autoScanTypePos = 0;
            Log.d(TAG, "size: " + spinner_4_dvbc_auto_scan_type.getCount() + " IsZiggo:" + mIsZiggo);
            if (spinner_4_dvbc_auto_scan_type.getCount() != list.size()) {
                ArrayAdapter<String> adapter = new ArrayAdapter<>(DtvkitDvbtSetup.this, android.R.layout.simple_spinner_item, list);
                adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
                spinner_4_dvbc_auto_scan_type.setAdapter(adapter);
                if (list.size() > 1) {
                    String type = mDataManager.getPrefs(KEY_DVBC_AUTO_SCAN_TYPE);
                    if (!TextUtils.isEmpty(type) && TextUtils.isDigitsOnly(type)) {
                        autoScanTypePos = Integer.parseInt(type);
                        if (autoScanTypePos >= list.size()) {
                            autoScanTypePos = 0;
                        }
                    }
                }
                spinner_4_dvbc_auto_scan_type.setSelection(autoScanTypePos);
            }
        }
    }
}

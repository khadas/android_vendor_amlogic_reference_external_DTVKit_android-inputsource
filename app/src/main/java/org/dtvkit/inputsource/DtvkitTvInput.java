package com.droidlogic.dtvkit.inputsource;

import static com.droidlogic.dtvkit.inputsource.DtvkitOverlayView.COMPONENT_CC_SUBTITLE;
import static com.droidlogic.dtvkit.inputsource.DtvkitOverlayView.COMPONENT_SUBTITLE;

import android.app.AlarmManager;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.ContentProviderClient;
import android.content.ContentProviderOperation;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.content.DialogInterface;
import android.content.pm.PackageManager;
import android.content.Intent;
import android.content.IntentFilter;
import android.database.Cursor;
import android.database.ContentObserver;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Icon;
import android.media.AudioManager;
import android.media.PlaybackParams;
import android.media.tv.CommandRequest;
import android.media.tv.CommandResponse;
import android.media.tv.TvContentRating;
import android.media.tv.TvContract;
import android.media.tv.TvInputHardwareInfo;
import android.media.tv.TvInputInfo;
import android.media.tv.TvInputManager;
import android.media.tv.TvInputManager.Hardware;
import android.media.tv.TvInputManager.HardwareCallback;
import android.media.tv.TvInputService;
import android.media.tv.TvStreamConfig;
import android.media.tv.TvTrackInfo;
import android.media.tv.tuner.Tuner;
import android.media.tv.BroadcastInfoRequest;
import android.media.tv.BroadcastInfoResponse;
import android.media.tv.AdRequest;
import android.media.tv.AdResponse;
import android.media.tv.AitInfo;
import android.media.tv.interactive.TvInteractiveAppServiceInfo;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.Network;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Looper;
import android.os.Message;
import android.os.PowerManager;
import android.os.Process;
import android.os.SystemClock;
import android.os.Trace;
import android.os.UserManager;
import android.provider.Settings;
import android.support.v4.content.LocalBroadcastManager;
import android.text.TextUtils;
import android.util.Log;
import android.util.TypedValue;
import android.view.KeyEvent;
import android.view.Surface;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.CaptioningManager;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.MainThread;
import androidx.annotation.NonNull;

import com.amlogic.wrapper.JarWrapperFactory;
import com.amlogic.wrapper.HbbTvManagerWrapper;
import com.amlogic.wrapper.OpAppManagerWrapper;
import com.droidlogic.app.DroidAudioManager;
import com.droidlogic.app.DataProviderManager;
import com.droidlogic.app.SystemControlEvent;
import com.droidlogic.app.SystemControlManager;
import com.droidlogic.app.tv.DroidLogicTvUtils;
import com.droidlogic.dtvkit.companionlibrary.EpgSyncJobService;
import com.droidlogic.dtvkit.companionlibrary.model.Channel;
import com.droidlogic.dtvkit.companionlibrary.model.InternalProviderData;
import com.droidlogic.dtvkit.companionlibrary.model.Program;
import com.droidlogic.dtvkit.companionlibrary.model.RecordedProgram;
import com.droidlogic.dtvkit.companionlibrary.utils.TvContractUtils;
import com.droidlogic.dtvkit.inputsource.DtvkitOverlayView;
import com.droidlogic.dtvkit.inputsource.parental.ContentRatingSystem;
import com.droidlogic.dtvkit.inputsource.parental.ContentRatingsManager;
import com.droidlogic.dtvkit.inputsource.util.FeatureUtil;
import com.droidlogic.dtvkit.inputsource.util.MediaPlayerUtil;
import com.droidlogic.fragment.ParameterManager;
import com.droidlogic.settings.ConstantManager;
import com.droidlogic.settings.ConvertSettingManager;
import com.droidlogic.settings.CountryTimeZone;
import com.droidlogic.settings.PropSettingManager;
import com.droidlogic.settings.SysSettingManager;
import com.droidlogic.broadcastinfo.TIASRequestManager;
import com.amlogic.tiasextension.TiasInteractionImpl;
import com.amlogic.extension.tias.ITiasInteraction;

import org.droidlogic.dtvkit.DtvkitGlueClient;
import org.droidlogic.dtvkit.DtvkitHelper;
import org.droidlogic.dtvkit.IndentingPrintWriter;
import org.droidlogic.dtvkit.TvChannelSetting;
import org.droidlogic.dtvkit.TvMTSSetting;
import org.droidlogic.dtvkit.GingaWrapper;
import org.droidlogic.dtvkit.ginga.GingaManager;
import org.droidlogic.dtvkit.ginga.TIASGingaSetting;
import org.dtvkit.inputsource.DTvKitInputApp;
import org.dtvkit.inputsource.audio.AdExtraSettings;
import org.dtvkit.inputsource.caption.CaptionTool;
import org.dtvkit.inputsource.caption.CustomerFont;
import org.dtvkit.inputsource.cas.CasHelper;
import org.dtvkit.inputsource.eas.AtscEasHandler;
import org.dtvkit.inputsource.parental.ContentRatingAtscManager;
import org.dtvkit.inputsource.HbbtvUseragent;

import com.droidlogic.dtvkit.inputsource.parental.Rrt5DataBaseManager;
import com.droidlogic.dtvkit.inputsource.parental.RrtEvent;

import org.dtvkit.inputsource.utils.UserHandleDataSync;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileDescriptor;
import java.io.PrintWriter;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import droidlogic.dtvkit.tuner.TunerAdapter;

public class DtvkitTvInput extends TvInputService implements SystemControlEvent.DisplayModeListener {
    private static final String TAG = "DtvkitTvInput";

    private static final int ASPECT_MODE_AUTO = 0;
    private static final int ASPECT_MODE_CUSTOM = 5;
    private static final int DISPLAY_MODE_NORMAL = 6;

    private static final int TTX_MODE_NORMAL = 0;
    private static final int TTX_MODE_TRANSPARENT = 1;
    private static final int TTX_MODE_SEPARATE = 2;

    private static final int NOT_SUPPORT_GINGA = 0;
    private static final int SUPPORT_TIS_GIGNA = 1;
    private static final int SUPPORT_TIAS_GIGNA = 2;

    private static final String GINGA_IGNORE_AUTO_FLAG = "persist.vendor.tv.ginga_ignore_auto";
    private static final String GINGA_AUTH_FLAG = "persist.vendor.tv.ginga.auth";

    protected TvInputInfo mDefaultTvInputInfo;
    protected TvInputInfo mAirInputInfo;
    protected TvInputInfo mCableInputInfo;
    protected TvInputInfo mSatelliteInputInfo;
    protected TvInputInfo mAtvInputInfo;
    protected TvInputInfo mPipTvInputInfo;

    private TvInputHardwareInfo mDefaultTvInputHardwareInfo;
    private TvInputHardwareInfo mAirTvInputHardwareInfo;
    private TvInputHardwareInfo mCableTvInputHardwareInfo;
    private TvInputHardwareInfo mSatelliteTvInputHardwareInfo;
    private TvInputHardwareInfo mAtvTvInputHardwareInfo;
    private TvInputHardwareInfo mPipTvInputHardwareInfo;

    private SysSettingManager mSysSettingManager;
    private SystemControlEvent mSystemControlEvent;

    protected HandlerThread mHandlerThread;
    protected Handler mInputThreadHandler;

    private Channel mMainDvbChannel;
    private Channel mPipDvbChannel;

    private final int HARDWARE_MAIN_DEVICE_ID = 19;
    private final int HARDWARE_AIR_DEVICE_ID = 20;
    private final int HARDWARE_CABLE_DEVICE_ID = 21;
    private final int HARDWARE_SATELLITE_DEVICE_ID = 22;
    private final int HARDWARE_ATV_DEVICE_ID = 23;
    private final int HARDWARE_PIP_DEVICE_ID = 119;
    private Hardware mPipHardware = null;

    /*associate audio*/
    protected boolean mAudioADAutoStart = false;
    protected int mAudioADMixingLevel = 50;
    protected int mAudioADVolume = 100;
    private static int iAudioOutputId = 0;

    private int mDefaultDtvCc = 0;
    private int mDefaultAtvCc = 0;
    /*teletext region id*/
    private int mRegionId = 0;

    // Mutex for all mutable shared state.
    private final Object mLock = new Object();

    //ci authentication
    private boolean mCiAuthenticatedStatus = false;
    private boolean bKeyDisabled = false;

    private ContentResolver mContentResolver;
    private ContentObserver mChannelObserver;
    private TvInputManager mTvInputManager;

    private ContentRatingsManager mContentRatingsManager;
    private String mCurrentRatingSystem = "DVB";

    private TvMTSSetting mTvMTSSetting;

    private enum SessionState {
        NONE, TUNED, RELEASING, RELEASED
    }

    private enum PlayerState {
        STOPPED, STARTING, PLAYING, BLOCKED, SCRAMBLED,
    }

    private enum RecorderState {
        STOPPED, STARTING, RECORDING
    }

    private enum State {
        NO, YES, DISABLED
    }

    private RecorderState timeshiftRecorderState = RecorderState.STOPPED;
    private boolean mIsTimeshiftingPlayed = false;
    private int numRecorders = 0;
    private int numActiveRecordings = 0;

    private static long mDtvkitTvInputSessionCount = 0;
    private static long mDtvkitRecordingSessionCount = 0;
    private boolean recordingPending = false;

    private DataManager mDataManager;
    private ParameterManager mParameterManager;

    SystemControlManager mSystemControlManager;

    public final int SUBTITLE_CTL_HK_DVB_SUB = 0x02;
    public final int SUBTITLE_CTL_HK_TTX_SUB = 0x04;
    public final int SUBTITLE_CTL_HK_SCTE27 = 0x08;
    public final int SUBTITLE_CTL_HK_TTX_PAG = 0x10;
    public final int SUBTITLE_CTL_HK_CC = 0x20;
    public final int SUBTITLE_CTL_HK_MHEG5S = 0x40;
    private static final String ACTION_HBBTV_RELOAD_REGULAR_APP = "hbbtv_reload_regular_app";
    private static final String ACTION_HBBTV_CLOSE_TELETEXT_APP = "hbbtv_close_teletext_app";
    private static final String ACTION_DTVKIT_TO_APP = "com.amlogic.interactive.ACTION_DTVKIT_TO_APP";
    public final int Default_SubCtlFlg = (SUBTITLE_CTL_HK_DVB_SUB | SUBTITLE_CTL_HK_SCTE27
            | SUBTITLE_CTL_HK_TTX_SUB | SUBTITLE_CTL_HK_TTX_PAG
            /*SUBTITLE_CTL_HK_CC*/);

    //record all sessions by index
    private DtvkitRecordingSession mRecordingSession = null;
    private final Map<Long, DtvkitTvInputSession> mTunerSessions = new HashMap<>();

    private boolean mRecordingStarted = false;
    private final Object mTunerSessionLock = new Object();

    private static final int INDEX_FOR_MAIN = 0;
    private static final int INDEX_FOR_PIP = 1;

    //stream change and update dialog
    private AlertDialog mStreamChangeUpdateDialog = null;

    private AlarmManager mAlarmManager = null;

    private int mCusFeatureSubtitleCfg = 0;
    private int mCusFeatureAudioCfg = 0;

    private boolean mCusEnableDtvAutoTime = false;
    private AutoTimeManager mAutoTimeManager = null;
    private String mPinCode = null;

    private ConnectivityManager mConnectivityManager;

    private HbbTvManagerWrapper mHbbTvManager = null;
    private DtvKitScheduleManager mDtvKitScheduleManager = null;
    public static TunerAdapter gBackgroundTuner = null;
    private TunerAdapter mBackgroundTuner = gBackgroundTuner;
    private TunerAdapter mMainTuner = null;
    private final Object mMainTunerResourceLock = new Object();
    private Rrt5DataBaseManager mRrt5DataBaseManager = null;
    private static volatile boolean mHbbtvInited = false; // keep alive
    private GingaManager mGingaManager = null;
    private volatile int mSupportGingaMethod = NOT_SUPPORT_GINGA;
    private final Map<String, IBinder> mCustomizationExtensionBinderMap = new ConcurrentHashMap<>();
    private TiasInteractionImpl mTiasInteraction = null;
    private TiasInteractionImpl.CommandDispatcher mTiasCommandHandler = new TiasInteractionImpl.CommandDispatcher() {
        @Override
        public String handleTiasCommand(String command, String params, Bundle params2) {
            //TBD handle tias private command
            Log.i(TAG, "handleTiasCommand command: " + command + " params: " + params);
            String result = "";
            switch (command) {
                case "call_dtvkit_interface": {
                    try {
                        JSONObject jsonObject = new JSONObject(params);
                        String method = jsonObject.getString("method");
                        if (method.equals("Hbbtv.HBBSetResourceOwnedByBr")) {
                            boolean value = jsonObject.getJSONArray("request").getBoolean(0);
                            if (value) {
                                DtvkitTvInputSession session = getMainTunerSession();
                                if (session != null) {
                                    session.updateBroadcastTrack();
                                }
                            }
                        }
                        JSONArray request = jsonObject.getJSONArray("request");
                        JSONObject response = DtvkitGlueClient.getInstance().request(method, request);
                        if (response != null) {
                            result = response.toString();
                        }
                    } catch(Exception e) {
                        Log.d(TAG, "handleTiasCommand Exception " + e.getMessage());
                    }
                    break;
                }
                case "unSelectTrack": {
                    try {
                        JSONObject jsonObject = new JSONObject(params);
                        int trackType = jsonObject.getInt("trackType");
                        DtvkitTvInputSession session = getMainTunerSession();
                        if (session != null) {
                            session.onSelectTrack(trackType, null);
                        }
                    } catch(Exception e) {
                        Log.d(TAG, "handleTiasCommand Exception " + e.getMessage());
                    }
                    break;
                }
                case "selectTrack": {
                    try {
                        JSONObject jsonObject = new JSONObject(params);
                        int trackType = jsonObject.getInt("trackType");
                        String trackId = jsonObject.getString("trackId");
                        DtvkitTvInputSession session = getMainTunerSession();
                        if (session != null) {
                            session.onSelectTrack(trackType, trackId);
                        }
                    } catch(Exception e) {
                        Log.d(TAG, "handleTiasCommand Exception " + e.getMessage());
                    }
                    break;
                }
                case "getDataInParameterManager": {
                    try {
                        JSONObject jsonObject = new JSONObject(params);
                        String key = jsonObject.getString("key");
                        String value_type  = jsonObject.getString("value_type");
                        JSONObject response = new JSONObject();
                        if (mParameterManager != null) {
                            response.put("accepted", true);
                            if (value_type != null && value_type.equals("int")) {
                                int data = mParameterManager.getIntParameters(key);
                                response.put("data", data);
                            } else if (value_type != null && value_type.equals("string")) {
                                String data = mParameterManager.getStringParameters(key);
                                response.put("data", data);
                            } else {
                                Log.i(TAG, "unknown value type is " + value_type);
                                response.put("data", "unknown value_type");
                            }
                        } else {
                            response.put("accepted", false);
                            response.put("data", "unknown value_type");
                        }
                        if (response != null) {
                            result = response.toString();
                        }
                    } catch(Exception e) {
                        Log.d(TAG, "handleTiasCommand Exception " + e.getMessage());
                    }
                    break;
                }
                case "saveDataInParameterManager": {
                    try {
                        JSONObject jsonObject = new JSONObject(params);
                        String key = jsonObject.getString("key");
                        String value_type  = jsonObject.getString("value_type");
                        JSONObject response = new JSONObject();
                        if (mParameterManager != null) {
                            response.put("accepted", true);
                            if (value_type != null && value_type.equals("int")) {
                                int value  = jsonObject.getInt("value");
                                mParameterManager.saveIntParameters(key, value);
                                response.put("data", true);
                            } else if (value_type != null && value_type.equals("string")) {
                                String value = jsonObject.getString("value");
                                mParameterManager.saveStringParameters(key, value);
                                response.put("data", true);
                            } else {
                                Log.i(TAG, "unknown value type is " + value_type);
                                response.put("data", false);
                            }
                        } else {
                            response.put("accepted", false);
                            response.put("data", false);
                        }
                        if (response != null) {
                            result = response.toString();
                        }
                    } catch(Exception e) {
                        Log.d(TAG, "handleTiasCommand Exception " + e.getMessage());
                    }
                    break;
                }
                case "getDataInAudioManager": {
                    try {
                        JSONObject jsonObject = new JSONObject(params);
                        String key = jsonObject.getString("key");
                        String value_type  = jsonObject.getString("value_type");
                        JSONObject response = new JSONObject();
                        DtvkitTvInputSession session = getMainTunerSession();
                        if (session != null && session.mAudioManager != null) {
                            response.put("accepted", true);
                            if (value_type != null && value_type.equals("int")) {
                                int data = Integer.parseInt(session.mAudioManager.getParameters(key));
                                response.put("data", data);
                            } else if (value_type != null && value_type.equals("string")) {
                                String data = session.mAudioManager.getParameters(key);
                                response.put("data", data);
                            } else {
                                Log.i(TAG, "unknown value type is " + value_type);
                                response.put("data", "unknown value_type");
                            }
                        } else {
                            response.put("accepted", false);
                            response.put("data", "unknown value_type");
                        }
                        if (response != null) {
                            result = response.toString();
                        }
                    } catch(Exception e) {
                        Log.d(TAG, "handleTiasCommand Exception " + e.getMessage());
                    }
                    break;
                }
                case "setDataInAudioManager": {
                    try {
                        JSONObject jsonObject = new JSONObject(params);
                        String key = jsonObject.getString("key");
                        String value_type  = jsonObject.getString("value_type");
                        JSONObject response = new JSONObject();
                        DtvkitTvInputSession session = getMainTunerSession();
                        if (session != null && session.mAudioManager != null) {
                            response.put("accepted", true);
                            if (value_type != null && value_type.equals("int")) {
                                int value = jsonObject.getInt("value");
                                //session.mAudioManager.setParameters(key+"="+value);
                                response.put("data", true);
                            } else if (value_type != null && value_type.equals("string")) {
                                String value = jsonObject.getString("value");
                                session.mAudioManager.setParameters(key+"="+value);
                                response.put("data", true);
                            } else {
                                Log.i(TAG, "unknown value type is " + value_type);
                                response.put("data", "unknown value_type");
                            }
                        } else {
                            response.put("accepted", false);
                            response.put("data", false);
                        }
                        if (response != null) {
                            result = response.toString();
                        }
                    } catch(Exception e) {
                        Log.d(TAG, "handleTiasCommand Exception " + e.getMessage());
                    }
                    break;
                }
                case "requestParentalControlApproval": {
                    try {
                        DtvkitTvInputSession session = getMainTunerSession();
                        if (params == null ) {
                            Log.d(TAG, "requestParentalControlApproval params is null");
                            if (session != null) {
                                session.notifySessionEvent("request_parental_control_approval", null);
                            }
                        } else {
                            JSONObject jsonObject = new JSONObject(params);
                            String key = jsonObject.getString("key");
                            String value  = jsonObject.getString("value");
                            Bundle eventBundle = new Bundle();
                            eventBundle.putString("key", key);        //parental control system
                            eventBundle.putString("value", value);    //parental control system rating
                            if (session != null) {
                                session.notifySessionEvent("request_parental_control_approval", eventBundle);
                            }
                        }
                    } catch(Exception e) {
                        Log.d(TAG, "handleTiasCommand Exception " + e.getMessage());
                    }
                    break;
                }
                case "tracks_list_update_ui": {
                    try {
                        DtvkitTvInputSession session = getMainTunerSession();
                        if (params == null ) {
                            Log.e(TAG, "it's an invalid situation");
                        } else {
                            JSONObject jsonObject = new JSONObject(params);
                            String method = jsonObject.getString("method");
                            if (method!= null && method.equals("notifyTracksChanged")) {
                                if (params2 != null) {
                                    List<TvTrackInfo> trackList = params2.getParcelableArrayList("tracks");
                                    if (session != null) {
                                        session.notifyTracksChanged(trackList);
                                        session.mResourceOwnedByBr = false;
                                    } else {
                                        Log.e(TAG, "session is null");
                                    }
                                } else {
                                    Log.e(TAG, "tracks is null");
                                }
                            } else if (method!= null && method.equals("notifyTrackSelected")) {
                                int trackType  = jsonObject.getInt("trackType");
                                String trackId = jsonObject.getString("trackId");
                                if (session != null) {
                                    session.notifyTrackSelected(trackType, trackId);
                                } else {
                                    Log.e(TAG, "session is null");
                                }
                            } else {
                                Log.e(TAG, "invalid case and method is " + method);
                            }
                        }
                    } catch(Exception e) {
                        Log.d(TAG, "handleTiasCommand Exception " + e.getMessage());
                    }
                    break;
                }
                case "replaceUIElements": {
                    DtvkitTvInputSession session = getMainTunerSession();
                    if (session != null) {
                        session.notifyTvMessage(TvInputManager.TV_MESSAGE_TYPE_OTHER, params2);
                    } else {
                        Log.d(TAG,"session is null");
                    }
                    break;
                }
                case "loadApplicationStatus": {
                    DtvkitTvInputSession session = getMainTunerSession();
                    if (session != null) {
                        session.notifySessionEvent(ConstantManager.ACTION_HBBTV_APPLICATION_RUNNING, params2);
                    } else {
                        Log.d(TAG,"session is null");
                    }
                    break;
                }
                case "sendAppExitCommand": {
                    DtvkitTvInputSession session = getMainTunerSession();
                    if (session != null) {
                        session.notifyTvMessage(TvInputManager.TV_MESSAGE_TYPE_OTHER, params2);
                    } else {
                        Log.d(TAG,"session is null");
                    }
                    break;
                }
                case "requestAitMessage": {
                    DtvkitTvInputSession session = getMainTunerSession();
                    if (null != session) {
                        if (checkTunerLocked()) {
                            try {
                                JSONObject jsonObject = new JSONObject(params);
                                String method = jsonObject.getString("method");
                                JSONArray request = jsonObject.getJSONArray("request");
                                JSONObject response = DtvkitGlueClient.getInstance().request(method, request);
                                if (response != null) {
                                    result = response.toString();
                                }
                            } catch(Exception e) {
                                Log.d(TAG, "handleTiasCommand Exception " + e.getMessage());
                            }
                        }
                    } else {
                        Log.d(TAG,"session is null");
                    }
                    break;
                }
                default:
                    Log.d(TAG, "not handle tias command: " + command);
                break;
            }
            return result;
        }
    };

    private boolean isBackgroundTuning = false;

    public DtvkitTvInput() {
        Log.i(TAG, "newInstance");
    }

    @Override
    protected void dump(FileDescriptor fd, PrintWriter writer, String[] args) {
        final IndentingPrintWriter pw = new IndentingPrintWriter(writer, "  ");
        if (args != null && args.length > 0) {
            // todo: do more thing
            pw.println(Arrays.toString(args));
            if (TextUtils.equals(args[0], "cmd") && args.length > 1) {
                try {
                    JSONObject cmd = new JSONObject(args[1]);
                    JSONObject result = DtvkitGlueClient.getInstance().request(
                            cmd.getString("command"), cmd.getJSONArray("json"));
                    pw.println(result.toString());
                } catch (Exception e) {
                    pw.println(e.getMessage());
                    e.printStackTrace();
                }
                return;
            } else if (TextUtils.equals(args[0], "signal") && args.length > 2) {
                DtvkitGlueClient.getInstance().notifyDvbCallback(args[1], args[2], 0);
                return;
            }
        }
        if (mMainHandler != null) {
            mMainHandler.dump(pw, "");
        }
        pw.println("Current RecordingSession:");
        pw.increaseIndent();
        pw.println("RecordingStarted:" + mRecordingStarted);
        if (mRecordingSession != null) {
            mRecordingSession.dump(fd, writer, args);
        }
        pw.decreaseIndent();
        pw.println("Current TvSession:");
        pw.increaseIndent();
        for (DtvkitTvInputSession session : mTunerSessions.values()) {
            session.dump(fd, writer, args);
        }
        pw.decreaseIndent();
        pw.println("Information of Signal Handler:");
        pw.increaseIndent();
        for (String s : DtvkitGlueClient.getInstance().getSignalHandlerInfo()) {
            pw.println(s);
        }
        pw.decreaseIndent();
    }

    private void updateParentalControl() {
        boolean isParentControlEnabled = mTvInputManager.isParentalControlsEnabled();
        Log.d(TAG, "updateParentalControl isParentControlEnabled = " + isParentControlEnabled);
        if (isParentControlEnabled != getParentalControlOn()) {
            setParentalControlOn(isParentControlEnabled);
        }
        if (isParentControlEnabled != getATVParentalControlOn()) {
            setATVParentalControlOn(isParentControlEnabled);
        }

        int DtvSystem = DtvkitHelper.getDtvSystem();

        if (DtvSystem == DtvkitHelper.DTV_SYS_ATSC ||
            DtvSystem == DtvkitHelper.DTV_SYS_ISDB ||
            DtvSystem == DtvkitHelper.DTV_SYS_ATV ) {
            List<TvContentRating> ratingList = mTvInputManager.getBlockedRatings();
            ContentRatingAtscManager.updateUserRatingsToAtv(ratingList);
        }

        if (DtvSystem == DtvkitHelper.DTV_SYS_ATSC) {
            List<TvContentRating> ratingList = mTvInputManager.getBlockedRatings();
            ContentRatingAtscManager.updateUserRatingsToDtv(ratingList, mRrt5DataBaseManager);
        } else {
            int rating = getCurrentMinAgeByBlockedRatings();
            Log.d(TAG, "Current dvb main rating = " + rating);
            if (getParentalControlAge() != rating && isParentControlEnabled) {
                setParentalControlAge(rating);
            }
            if (FeatureUtil.isReferencePlusTv() && DtvkitHelper.getDtvSystem() == DtvkitHelper.DTV_SYS_ISDB && isParentControlEnabled) {
                int contentIndex = getBlockedRatingContentIndex();
                if (getParentalControlContentIndex() != contentIndex) {
                    setParentalControlContentIndex(contentIndex);
                }
            }
        }
    }

    protected final BroadcastReceiver mParentalControlsBroadcastReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null) {
                return;
            }
            String action = intent.getAction();
            if (action.equals(TvInputManager.ACTION_BLOCKED_RATINGS_CHANGED)
                    || action.equals(TvInputManager.ACTION_PARENTAL_CONTROLS_ENABLED_CHANGED)) {
                Log.d(TAG, "BLOCKED_RATINGS_CHANGED");
                updateParentalControl();
            }
        }
    };

    protected final BroadcastReceiver mStorageEventReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null) {
                return;
            }
            if (intent.getAction().equals(Intent.ACTION_MEDIA_EJECT)) {
                Uri uri = intent.getData();
                if (uri != null) {
                    String ejectPath = uri.getPath();
                    Log.d(TAG, "mStorageEventReceiver, Ejecting device at path: " + ejectPath);
                    Message mess = mInputThreadHandler.obtainMessage(MSG_CHECK_EJECT_DISK_PATH, 0, 0, ejectPath);
                    boolean info = mInputThreadHandler.sendMessageDelayed(mess, 0);
                }
            } else {
                Log.d(TAG, "mStorageEventReceiver other action");
            }
        }
    };

    protected final BroadcastReceiver mEwsTestBroadcastReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (!PropSettingManager.getBoolean(PropSettingManager.EWS_TEST, false)) {
                Log.w(TAG, "EWS_CASE hasn't been enabled");
                return;
            }
            if (intent == null) {
                return;
            }
            try {
                if (ConstantManager.ACTION_EWS.equals(intent.getAction())) {
                    String command = intent.getStringExtra("ews_command");
                    DtvkitTvInputSession mainSession = getMainTunerSession();
                    if (ConstantManager.ACTION_EWS_NOTIFY.equals(command)) {
                        //am broadcast -a "action_ews" --es ews_command "action_ews_notify"
                        if (mainSession != null) {
                            Bundle EWSEvent = new Bundle();
                            EWSEvent.putInt("disaster_code", intent.getIntExtra("disaster_code", 0));
                            EWSEvent.putInt("authority", intent.getIntExtra("authority",0));
                            EWSEvent.putInt("location_type_code", intent.getIntExtra("location_type_code", 0));
                            EWSEvent.putString("disaster_code_str", "Corresponding disaster code string");
                            EWSEvent.putString("location_code", "location_code");
                            EWSEvent.putString("disaster_position", "disaster_position");
                            EWSEvent.putString("disaster_date", "disaster_date");
                            EWSEvent.putString("disaster_characteristic", "disaster_characteristic");
                            EWSEvent.putString("information_message", "information_message");
                            mainSession.notifySessionEvent(ConstantManager.ACTION_EWS_NOTIFY, EWSEvent);
                        }
                    } else if (ConstantManager.ACTION_EWS_CLOSE.equals(command)) {
                        //am broadcast -a "action_ews" --es ews_command "action_ews_close"
                        if (mainSession != null) {
                            mainSession.notifySessionEvent(ConstantManager.ACTION_EWS_CLOSE, new Bundle());
                        }
                    }
                }
            } catch (Exception e) {
                Log.d(TAG, "mEwsTestBroadcastReceiver Exception = " + e.getMessage());
            }
        }
    };

    protected final BroadcastReceiver mCiTestBroadcastReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (!PropSettingManager.getBoolean(PropSettingManager.CI_PROFILE_TEST, false)) {
                Log.w(TAG, "TEST_CASE hasn't been enabled");
                return;
            }
            if (intent == null) {
                return;
            }
            try {
                String action = intent.getAction();
                if (ConstantManager.ACTION_CI_PLUS_INFO.equals(action)) {
                    String command = intent.getStringExtra(ConstantManager.CI_PLUS_COMMAND);
                    DtvkitTvInputSession mainSession = getMainTunerSession();
                    switch (command) {
                        case ConstantManager.VALUE_CI_PLUS_COMMAND_SEARCH_REQUEST:
                            //op search request
                            //am broadcast -a ci_plus_info --es command "search_request" --ei search_module 1
                            showToast(ConstantManager.VALUE_CI_PLUS_COMMAND_SEARCH_REQUEST);
                            if (mainSession != null) {
                                Bundle request = new Bundle();
                                request.putInt(ConstantManager.VALUE_CI_PLUS_SEARCH_MODULE,
                                        intent.getIntExtra(ConstantManager.VALUE_CI_PLUS_SEARCH_MODULE, -1));
                                request.putString(ConstantManager.CI_PLUS_COMMAND,
                                        ConstantManager.VALUE_CI_PLUS_COMMAND_SEARCH_REQUEST);
                                mainSession.sendBundleToAppByTif(action, request);
                            }
                            break;
                        case ConstantManager.VALUE_CI_PLUS_COMMAND_SEARCH_FINISHED:
                            //op search finished
                            //am broadcast -a ci_plus_info --es command "search_finished"
                            showToast(ConstantManager.VALUE_CI_PLUS_COMMAND_SEARCH_FINISHED);
                            if (mainSession != null) {
                                Bundle request = new Bundle();
                                request.putString(ConstantManager.CI_PLUS_COMMAND,
                                        ConstantManager.VALUE_CI_PLUS_COMMAND_SEARCH_FINISHED);
                                request.putBoolean(ConstantManager.VALUE_CI_PLUS_SEARCH_RESULT_IS_OPERATOR_PROFILE_SUPPORTED,
                                        isOperatorProfileSupported());
                                mainSession.sendBundleToAppByTif(action, request);
                            }
                            break;
                        case ConstantManager.VALUE_CI_PLUS_COMMAND_CHANNEL_UPDATED:
                            //op search finished
                            //am broadcast -a ci_plus_info --es command "channel_updated"
                            showToast(ConstantManager.VALUE_CI_PLUS_COMMAND_CHANNEL_UPDATED);
                            if (mainSession != null) {
                                Bundle request = new Bundle();
                                request.putString(ConstantManager.CI_PLUS_COMMAND,
                                        ConstantManager.VALUE_CI_PLUS_COMMAND_CHANNEL_UPDATED);
                                mainSession.sendBundleToAppByTif(action, request);
                            }
                            break;
                        case ConstantManager.VALUE_CI_PLUS_COMMAND_HOST_CONTROL:
                            //op search finished
                            //am broadcast -a ci_plus_info --es command "host_control" --el host_control_channel 1 --es tune_type "service_tune"
                            showToast(ConstantManager.VALUE_CI_PLUS_COMMAND_HOST_CONTROL);
                            if (mainSession != null) {
                                Bundle request = new Bundle();
                                request.putLong(ConstantManager.VALUE_CI_PLUS_CHANNEL,
                                        intent.getLongExtra(ConstantManager.VALUE_CI_PLUS_CHANNEL, -1));
                                request.putString(ConstantManager.VALUE_CI_PLUS_TUNE_TYPE,
                                        intent.getStringExtra(ConstantManager.VALUE_CI_PLUS_TUNE_TYPE));
                                request.putString(ConstantManager.CI_PLUS_COMMAND,
                                        ConstantManager.VALUE_CI_PLUS_COMMAND_HOST_CONTROL);
                                request.putInt(ConstantManager.VALUE_CI_PLUS_TUNE_QUIETLY,
                                        intent.getIntExtra(ConstantManager.VALUE_CI_PLUS_TUNE_QUIETLY, 0));
                                mainSession.sendBundleToAppByTif(action, request);
                            }
                            break;
                        case ConstantManager.VALUE_CI_PLUS_COMMAND_IGNORE_INPUT:
                            //op search finished
                            //am broadcast -a ci_plus_info --es command "ignore_input"
                            showToast(ConstantManager.VALUE_CI_PLUS_COMMAND_IGNORE_INPUT);
                            if (mainSession != null) {
                                Bundle request = new Bundle();
                                request.putString(ConstantManager.CI_PLUS_COMMAND,
                                        ConstantManager.VALUE_CI_PLUS_COMMAND_IGNORE_INPUT);
                                mainSession.sendBundleToAppByTif(action, request);
                            }
                            break;
                        case ConstantManager.VALUE_CI_PLUS_COMMAND_RECEIVE_INPUT:
                            //op search finished
                            //am broadcast -a ci_plus_info --es command "receive_input"
                            showToast(ConstantManager.VALUE_CI_PLUS_COMMAND_RECEIVE_INPUT);
                            if (mainSession != null) {
                                Bundle request = new Bundle();
                                request.putString(ConstantManager.CI_PLUS_COMMAND,
                                        ConstantManager.VALUE_CI_PLUS_COMMAND_RECEIVE_INPUT);
                                mainSession.sendBundleToAppByTif(action, request);
                            }
                            break;
                        case ConstantManager.VALUE_CI_PLUS_COMMAND_PVR_PLAYBACK_STATUS:
                            //playback license
                            //am broadcast -a "ci_plus_info" --es command "PvrPlaybackStatus" --es tips "stop for no license" --ei errcode 1
                            showToast(ConstantManager.VALUE_CI_PLUS_COMMAND_PVR_PLAYBACK_STATUS);
                            if (mainSession != null) {
                                Bundle request = new Bundle();
                                request.putString(ConstantManager.CI_PLUS_COMMAND,
                                        ConstantManager.VALUE_CI_PLUS_COMMAND_PVR_PLAYBACK_STATUS);
                                request.putString("playback", intent.getStringExtra("tips"));
                                request.putInt("errcode", intent.getIntExtra("errcode", 0));
                                mainSession.sendBundleToAppByTif(action, request);
                            }
                            break;
                        case ConstantManager.VALUE_CI_PLUS_COMMAND_TRICK_LIMIT:
                            //trick limit
                            //am broadcast -a "ci_plus_info" --es command "trick_limit" --es "trick_limit" "content protection record" --ei errcode 1
                            showToast(ConstantManager.VALUE_CI_PLUS_COMMAND_TRICK_LIMIT);
                            if (mainSession != null) {
                                Bundle request = new Bundle();
                                request.putString(ConstantManager.CI_PLUS_COMMAND, ConstantManager.VALUE_CI_PLUS_COMMAND_TRICK_LIMIT);
                                request.putString("trick_limit", intent.getStringExtra("trick_limit"));
                                request.putInt("trick_limit", intent.getIntExtra("errcode", 0));
                                mainSession.sendBundleToAppByTif(action, request);
                            }
                            break;
                        case ConstantManager.VALUE_CI_PLUS_COMMAND_DO_PVR_LIMITED:
                            //pvr start failed
                            //am broadcast -a "ci_plus_info" --es command "DoPVRLimited" --es "do_pvr_limited" "content protection record" --ei errcode 1
                            showToast(ConstantManager.VALUE_CI_PLUS_COMMAND_DO_PVR_LIMITED);
                            if (mainSession != null) {
                                Bundle request = new Bundle();
                                request.putString(ConstantManager.CI_PLUS_COMMAND, ConstantManager.VALUE_CI_PLUS_COMMAND_DO_PVR_LIMITED);
                                request.putString("do_pvr_limited", intent.getStringExtra("do_pvr_limited"));
                                request.putInt("do_pvr_limited", intent.getIntExtra("errcode", 0));
                                mainSession.sendBundleToAppByTif(action, request);
                            }
                            break;
                        case ConstantManager.VALUE_CI_PLUS_COMMAND_ECI_CONTENT_PROTECTION:
                            //eci content protection
                            //am broadcast -a "ci_plus_info" --es command "eci_content_protection" --es "content_protection" "content_protection"
                            if (mainSession != null) {
                                Bundle request = new Bundle();
                                request.putString(ConstantManager.CI_PLUS_COMMAND, ConstantManager.VALUE_CI_PLUS_COMMAND_ECI_CONTENT_PROTECTION);
                                request.putBoolean("is_content_protection", intent.getStringExtra("content_protection").equals("content_protection"));
                                mainSession.sendBundleToAppByTif(action, request);
                            }
                            break;
                        case ConstantManager.VALUE_CI_PLUS_COMMAND_TRICK_CONTROL:
                            //CIPLUS_HAS_TRICK_CONTROL
                            //am broadcast -a "ci_plus_info" --es command "track_control"
                            if (mainSession != null) {
                                Bundle playbackBundle = new Bundle();
                                playbackBundle.putString(ConstantManager.CI_PLUS_COMMAND, ConstantManager.VALUE_CI_PLUS_COMMAND_TRICK_CONTROL);
                                mainSession.sendBundleToAppByTif(ConstantManager.ACTION_CI_PLUS_INFO, playbackBundle);
                            }
                            break;
                        default:
                            break;
                    }
                }
            } catch (Exception e) {
                Log.d(TAG, "mCiTestBroadcastReceiver Exception = " + e.getMessage());
            }
        }
    };

    private final BroadcastReceiver syncReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null) {
                return;
            }
            String status = intent.getStringExtra(EpgSyncJobService.SYNC_STATUS);
            if (EpgSyncJobService.SYNC_FINISHED.equals(status)) {
                String from = intent.getStringExtra(EpgSyncJobService.BUNDLE_KEY_SYNC_FROM);
                DtvkitTvInputSession mainSession = getMainTunerSession();
                Bundle bundle = new Bundle();
                if (TextUtils.equals("DvbUpdatedChannel", from)
                        || TextUtils.equals("TVStatusChanged", from)
                        || TextUtils.equals("CiplusUpdateService", from)) {
                    sendEmptyMessageToInputThreadHandler(MSG_STOP_MONITOR_SYNCING);
                    if (mainSession != null) {
                        mainSession.sendBundleToAppByTif(ConstantManager.EVENT_CHANNEL_LIST_UPDATED, bundle);
                        mainSession.sendMsgTsUpdate(1000);
                    }
                } else {
                    Log.d(TAG, "syncReceiver, ignore Msg is from:" + from);
                }
            }
        }
    };

    private Handler mMainHandler = new Handler(Looper.getMainLooper());

    private void runOnMainThread(Runnable r) {
        // Android MainThread is the first thread, same as pid.
        if (Process.myPid() != Process.myTid()) {
            mMainHandler.post(r);
        } else {
            r.run();
        }
    }

    public void sendBroadcastUseragentToTias(Context context, HbbtvUseragent hbbtvUseragent) {
        try {
            // 1. Create Intent
            Intent broadcastIntent = new Intent();

            // 2. Set Action
            broadcastIntent.setAction("com.amlogic.interactive.broadcast.useragent");

            // 3. add data
            broadcastIntent.putExtra("chromium-useragent", hbbtvUseragent.getChromiumUserAgent());
            broadcastIntent.putExtra("hbbtv", hbbtvUseragent.getHbbtvUserAgent());
            broadcastIntent.putExtra("fvp", hbbtvUseragent.getFvpUserAgent());
            broadcastIntent.putExtra("suffix", hbbtvUseragent.getSuffix());

            // 4. set receiver package name
            broadcastIntent.setPackage("com.amlogic.interactive");

            // 5. include stopped applications
            broadcastIntent.addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES);

            // 6. send broadcast
            context.sendBroadcast(broadcastIntent, "com.amlogic.permission.SEND_USERAGENT");

            Log.d(TAG, "Broadcast sent successfully, Action: " + broadcastIntent.getAction());

        } catch (Exception e) {
            Log.e(TAG, "Failed to send broadcast", e);
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        Log.i(TAG, "onCreate");
        mHandlerThread = new HandlerThread("DtvkitInputWorker");
        mHandlerThread.start();

        if (mBackgroundTuner == null && FeatureUtil.getFeatureSupportTunerFramework()) {
            Tuner tuner = new Tuner(this, null, PRIORITY_HINT_USE_CASE_TYPE_BACKGROUND);
            mBackgroundTuner = new TunerAdapter(tuner, TunerAdapter.TUNER_TYPE_BACKGROUND);
        }

        mRrt5DataBaseManager = new Rrt5DataBaseManager(getApplicationContext());
        initInputThreadHandler();
        mTvInputManager = (TvInputManager) this.getSystemService(Context.TV_INPUT_SERVICE);
        mContentRatingsManager = new ContentRatingsManager(getApplicationContext(), mTvInputManager);
        mContentResolver = getContentResolver();
        mChannelObserver = new ContentObserver(mInputThreadHandler) {
            @Override
            public void onChange(boolean selfChange) {
                TvContractUtils.clearChannelCache();
            }
        };
        mContentResolver.registerContentObserver(TvContract.Channels.CONTENT_URI, true, mChannelObserver);
        mAlarmManager = (AlarmManager) getSystemService(ALARM_SERVICE);

        mConnectivityManager = (ConnectivityManager) this.getSystemService(ConnectivityManager.class);
        mSystemControlManager = SystemControlManager.getInstance();
        mTvMTSSetting = TvMTSSetting.getInstance();

        IntentFilter parentalControl = new IntentFilter();
        parentalControl.addAction(TvInputManager.ACTION_BLOCKED_RATINGS_CHANGED);
        parentalControl.addAction(TvInputManager.ACTION_PARENTAL_CONTROLS_ENABLED_CHANGED);
        registerReceiver(mParentalControlsBroadcastReceiver, parentalControl, 2/*RECEIVER_EXPORTED*/);

        IntentFilter ciTest = new IntentFilter();
        ciTest.addAction(ConstantManager.ACTION_CI_PLUS_INFO);
        registerReceiver(mCiTestBroadcastReceiver, ciTest, 4/*RECEIVER_NOT_EXPORTED*/);

        IntentFilter storage = new IntentFilter();
        storage.addAction(Intent.ACTION_MEDIA_EJECT);
        storage.addDataScheme(ContentResolver.SCHEME_FILE);
        registerReceiver(mStorageEventReceiver, storage);

        IntentFilter ewsTest = new IntentFilter();
        ewsTest.addAction(ConstantManager.ACTION_EWS);
        registerReceiver(mEwsTestBroadcastReceiver, ewsTest, 4/*RECEIVER_NOT_EXPORTED*/);

        setDnsProp();
        sendEmptyMessageToInputThreadHandler(MSG_START_CA_SETTINGS_SERVICE);
        sendEmptyMessageToInputThreadHandler(MSG_CHECK_TV_PROVIDER_READY);
        sendEmptyMessageToInputThreadHandler(MSG_UPDATE_GINGA_SERVICE_STATE);
        //sendEmptyMessageToInputThreadHandler(MSG_UPDATE_DTVKIT_DATABASE);

        Settings.Global.putInt(getContentResolver(), "tv_eas_state", 0);

        new Thread(() -> {
            Log.i(TAG, "Interactive manager preloading start on thread: " + Thread.currentThread().getName());
            long startTime = System.currentTimeMillis();
            createHbbTvManager();
            //createGingaManager(); android:directBootAware="true" lead to bind failed.
            HbbtvUseragent hbbtvUseragent = HbbtvUseragent.getInstance();
            OpAppManagerWrapper opAppManager = JarWrapperFactory.getInstance().getWrapper(OpAppManagerWrapper.class);
            hbbtvUseragent.setUserAgentToJson("none", "none");
            if (FeatureUtil.getSupportTvInterActiveViewFramework()) {
                sendBroadcastUseragentToTias(DtvkitTvInput.this, hbbtvUseragent);
            } else {
                if (opAppManager != null) {
                    opAppManager.setDiscoveryUserAgent(hbbtvUseragent.getUseragent());
                }
            }
            Log.i(TAG, "Interactive manager preloading end, cost: " + (System.currentTimeMillis() - startTime) + "ms");
        }, "HbbtvInitThread").start();
        prepareCustomizationExtension();

        CasHelper.BackgroundTuneCallback backgroundTuneCallback = new CasHelper.BackgroundTuneCallback() {
            @Override
            public boolean doBackgroundTune(long channelId) {
                return DtvkitTvInput.this.doBackgroundTune(channelId);
            }

            @Override
            public void stopBackgroundTune() {
                DtvkitTvInput.this.stopBackgroundTune();
            }
        };
        CasHelper.getInstance().setBackgroundTuneCallback(backgroundTuneCallback);
    }

    //input work handler define
    //dtvkit init message 1~50
    protected static final int MSG_START_CA_SETTINGS_SERVICE = 1;
    protected static final int MSG_CHECK_TV_PROVIDER_READY = 2;
    protected static final int MSG_CHECK_DTVKIT_SATELLITE = 3;
    protected static final int MSG_CHECK_EJECT_DISK_PATH = 4;
    protected static final int MSG_UPDATE_DTVKIT_DATABASE = 5;
    protected static final int MSG_START_MONITOR_SYNCING = 6;
    protected static final int MSG_STOP_MONITOR_SYNCING = 7;
    protected static final int MSG_CHECK_PIN_CODE_CHANGED = 8;
    protected static final int MSG_UPDATE_GINGA_SERVICE_STATE = 9;

    protected static final int PERIOD_RIGHT_NOW = 0;
    protected static final int PERIOD_CHECK_TV_PROVIDER_DELAY = 200;
    protected static final int PERIOD_TIPS_FOR_TOO_MUCH_TIME_MAX = 1500;

    //dtvkit tune session message 51~100

    private void initInputThreadHandler() {
        mInputThreadHandler = new Handler(mHandlerThread.getLooper(), (msg) -> {
            long startSystemMills = System.currentTimeMillis();
            switch (msg.what) {
                case MSG_START_CA_SETTINGS_SERVICE: {
                    //startCaSettingServices();
                    break;
                }
                case MSG_CHECK_TV_PROVIDER_READY: {
                    if (!checkTvProviderAvailable()) {
                        sendDelayedEmptyMessageToInputThreadHandler(MSG_CHECK_TV_PROVIDER_READY,
                                PERIOD_CHECK_TV_PROVIDER_DELAY);
                    } else {
                        Log.i(TAG, "initInputThreadHandler，initDtvkitTvInput");
                        mContentRatingsManager.update();
                        updateParentalControl();
                        initDtvkitTvInput();
                        sendDelayedEmptyMessageToInputThreadHandler(MSG_UPDATE_DTVKIT_DATABASE, 5000);
                    }
                    break;
                }
                case MSG_CHECK_DTVKIT_SATELLITE: {
                    checkDtvkitSatelliteUpdateStatus();
                    break;
                }
                case MSG_UPDATE_DTVKIT_DATABASE: {
                    updateDtvkitDatabase();
                    break;
                }
                case MSG_START_MONITOR_SYNCING: {
                    LocalBroadcastManager.getInstance(getApplicationContext()).registerReceiver(syncReceiver,
                            new IntentFilter(EpgSyncJobService.ACTION_SYNC_STATUS_CHANGED));
                    break;
                }
                case MSG_STOP_MONITOR_SYNCING: {
                    LocalBroadcastManager.getInstance(getApplicationContext()).unregisterReceiver(syncReceiver);
                    break;
                }
                case MSG_CHECK_PIN_CODE_CHANGED: {
                    // move to livetv
                    break;
                }
                case MSG_CHECK_EJECT_DISK_PATH: {
                    if (null == msg.obj) {
                        break;
                    }
                    Log.d(TAG, "MSG_CHECK_EJECT_DISK_PATH");
                    String ejectPath = (String)msg.obj;
                    String pvrRecordPath = mDataManager.getStringParameters(DataManager.KEY_PVR_RECORD_PATH);
                    if (SysSettingManager.isStoragePath(ejectPath)) {
                        boolean needStopRecordingAndTimeshift = true;
                        String[] split = ejectPath.split("/");
                        if (split != null && split.length >= 3) {
                            for (int i = 2; i < split.length; i++) {
                                if (!pvrRecordPath.contains(split[i])) {
                                    needStopRecordingAndTimeshift = false;
                                }
                            }
                        }
                        if (needStopRecordingAndTimeshift) {
                            if (mRecordingStarted) {
                                mRecordingSession.notifyDiskEject();
                            }
                            if (FeatureUtil.isReferencePlusTv()) {
                                if (mRecordingStarted) {
                                    mRecordingSession.doStopRecording();
                                }
                            }
                            if (getMainTunerSession() != null) {
                                getMainTunerSession().sendMsgTryStopTimeshift(0);
                            }
                        }
                    }
                    break;
                } case MSG_UPDATE_GINGA_SERVICE_STATE: {
                    gingaSupportMethod();
                    createGingaManager();
                    break;
                }
                default:
                    break;
            }
            long cost = System.currentTimeMillis() - startSystemMills;
            if (cost > PERIOD_TIPS_FOR_TOO_MUCH_TIME_MAX) {
                Log.w(TAG, "mInputThreadHandler ---> " + msg.what + " over cost = " + cost + " !!!");
            }
            return true;
        });
    }

    private void updateDtvkitDatabase() {
        Log.i(TAG, "update Dtvkit Database start");
        checkAndUpdateLcn();
        int dvbSource = getCurrentDvbSource();
        EpgSyncJobService.setChannelTypeFilter(TvContractUtils.dvbSourceToChannelTypeString(dvbSource));
        Bundle parameters = new Bundle();
        parameters.putString(EpgSyncJobService.BUNDLE_KEY_SYNC_SEARCHED_SIGNAL_TYPE, "full");
        Intent intent = new Intent(this, DtvkitEpgSync.class);
        //intent.putExtra("inputId", mInputId);
        intent.putExtra(EpgSyncJobService.BUNDLE_KEY_SYNC_FROM, "updateDtvkitDatabase");
        intent.putExtra(EpgSyncJobService.BUNDLE_KEY_SYNC_PARAMETERS, parameters);
        startService(intent);
    }

    private boolean sendEmptyMessageToInputThreadHandler(int what) {
        boolean result = false;
        Message mess = null;
        if (mInputThreadHandler != null) {
            mess = mInputThreadHandler.obtainMessage(what, 0, 0, null);
            Log.d(TAG, "sendEmpty message to InputThreadHandler, message: " + mess);
            result = mInputThreadHandler.sendMessageDelayed(mess, 0);
        }
        return result;
    }

    private boolean sendDelayedEmptyMessageToInputThreadHandler(int what, int delay) {
        boolean result = false;
        Message mess = null;
        if (mInputThreadHandler != null) {
            mess = mInputThreadHandler.obtainMessage(what, 0, 0, null);
            result = mInputThreadHandler.sendMessageDelayed(mess, delay);
        }
        return result;
    }

    private void removeMessageInInputThreadHandler(int what) {
        if (mInputThreadHandler != null) {
            mInputThreadHandler.removeMessages(what);
        }
    }

    private boolean mIsInited = false;
    private int mCheckTvProviderTimeOut = 5 * 1000;//10s

    private boolean checkTvProviderAvailable() {
        boolean result = false;
        ContentProviderClient tvProvider = this.getContentResolver()
                .acquireContentProviderClient(TvContract.AUTHORITY);
        if (tvProvider != null && UserHandleDataSync.checkDataMovedForCurrentUser(getApplicationContext())) {
            result = true;
            tvProvider.close();
            Log.d(TAG, "checkTvProviderAvailable ready");
        } else {
            mCheckTvProviderTimeOut -= 10;
            if (mCheckTvProviderTimeOut < 0) {
                Log.d(TAG, "checkTvProviderAvailable timeout");
            } else if (mCheckTvProviderTimeOut % 500 == 0) {//update per 500ms
                Log.d(TAG, "checkTvProviderAvailable wait count = "
                        + ((5 * 1000 - mCheckTvProviderTimeOut) / 10));
            }
        }
        return result;
    }

    private int getSubtitleFlag() {
        int ret = Default_SubCtlFlg;
        if (mSystemControlManager != null) {
            ret = mSystemControlManager.getPropertyInt("persist.vendor.tif.subtitleflg", Default_SubCtlFlg);
        }

        return ret;
    }

    private void firstSync() {
        final String firstProp = "persist.vendor.tv.first_search";
        boolean first = PropSettingManager.getBoolean(firstProp, true);
        if (first) {
            mInputThreadHandler.post(() -> {
                // default standby mode
                mParameterManager.saveIntParameters(ParameterManager.AUTO_SEARCHING_MODE, 1);
                if (!FeatureUtil.isReferencePlusTv()) {
                    String iso = ParameterManager.getCurrentCountryIso3Name();
                    CountryTimeZone zone = new CountryTimeZone();
                    String[] time = zone.getTimezone(iso);
                    if (time != null) {
                        int timeOffset = TimeZone.getTimeZone(time[0]).getRawOffset();
                        Log.i(TAG, "country:" + iso + ", timezone:" + timeOffset / 1000);
                        mParameterManager.setTimeZone(timeOffset / 1000);
                        if (time.length > 1) {
                            mParameterManager.setCountryRegionId(1); // The default is 1, currently only Russia and Brazil will match
                        }
                        AlarmManager mAlarmManager = (AlarmManager) this.getSystemService(Context.ALARM_SERVICE);
                        mAlarmManager.setTimeZone(time[0]);
                    }
                }
                String language = Locale.getDefault().getISO3Language();
                if (!TextUtils.isEmpty(language)) {
                    mParameterManager.dvbSetLocalLanguage(language);
                    mParameterManager.setCIHostLanguageId(language);
                }
                PropSettingManager.setProp(firstProp, "false");
            });
        }
    }

    private synchronized void initDtvkitTvInput() {
        boolean hasInitFont = false;
        if (mIsInited) {
            Log.d(TAG, "initDtvkitTvInput already");
            return;
        }
        Log.d(TAG, "initDtvkitTvInput start");
        mSysSettingManager = new SysSettingManager(this);
        mDataManager = new DataManager(this);
        mSystemControlEvent = SystemControlEvent.getInstance(null);
        mSystemControlEvent.setDisplayModeListener(this);
        if (mSystemControlManager != null) {
            mSystemControlManager.setListener(mSystemControlEvent);
        }
        DtvkitGlueClient.getInstance().registerSignalHandler(mChannelUpdateHandler);
        mParameterManager = new ParameterManager(this, DtvkitGlueClient.getInstance());
        if (null == mDtvKitScheduleManager) {
            mDtvKitScheduleManager = new DtvKitScheduleManager(this, DtvkitGlueClient.getInstance(), true);
        }
        updateRecorderNumber();
        sendEmptyMessageToInputThreadHandler(MSG_CHECK_DTVKIT_SATELLITE);

        int subFlg = getSubtitleFlag();
        if (subFlg >= SUBTITLE_CTL_HK_DVB_SUB) {
            if ((subFlg & SUBTITLE_CTL_HK_CC) == SUBTITLE_CTL_HK_CC) {
                CustomerFont.initFontInTread(getApplicationContext());
                hasInitFont = true;
                //enable colosed caption
                try {
                    JSONArray args = new JSONArray();
                    args.put(true);
                    DtvkitGlueClient.getInstance().request("Dvb.enableClosedCaption", args);
                } catch (Exception ignore){}
            }
        }
        CaptionTool.SubtitleStatusCallback subStatusCallback = new CaptionTool.SubtitleStatusCallback() {
            @Override
            public void subtitleStatusChanged(int enable) {
                Log.d(TAG, "subtitle default status changed enable =" + enable);
                DtvkitTvInputSession mainSession = getMainTunerSession();
                if (mainSession == null) {
                    Log.d(TAG, "playback session is null");
                    return;
                }
                if (mainSession.playerState == PlayerState.PLAYING) {
                    playerSetSubtitlesOn(1 == enable);
                } else {
                    Log.d(TAG, "player state =" + mainSession.playerState);
                }
            }
        };

        CaptionTool.getInstance().startInit(getApplicationContext(), subStatusCallback);
        if (DtvkitHelper.supportAtv()) {
            if (!hasInitFont) {
                CustomerFont.initFontInTread(getApplicationContext());
            }
        }
        AdExtraSettings.getInstance().startInit(getApplicationContext());
        mParameterManager.initTextCharSet();
        mCusFeatureSubtitleCfg = getCustomFeatureSubtitleCfg();
        mCusFeatureAudioCfg = getCustomFeatureAudioCfg();
        mCusEnableDtvAutoTime = (getCustomFeatureAutoTimeCfg() > 0);
        mPinCode = mParameterManager.getStringParameters(ParameterManager.SECURITY_PASSWORD);
        if (mCusEnableDtvAutoTime) {
            AutoTimeManager.AutoManagerCallback autoManagerCallback = new AutoTimeManager.AutoManagerCallback() {
                @Override
                public long getDtvRealTime() {
                    return getDtvUTCTime();
                }

                @Override
                public void enableDtvTimeSync(boolean enable) {
                    enableDtvAutoTimeSync(enable);
                }

                @Override
                public void onTimeChangedBySystem() {
                    Log.d(TAG, "System time changed by network or manual, disable dtv time.");
                    enableDtvAutoTimeSync(false);
                    //if (getMainTunerSession() != null) {
                    //    getMainTunerSession().onTimeChangedBySystem();
                    //}
                }
            };
            mAutoTimeManager = new AutoTimeManager(DtvkitTvInput.this, autoManagerCallback);
            mAutoTimeManager.start();
        }
        firstSync();
        Log.d(TAG, "initDtvkitTvInput end");
        mIsInited = true;
    }

    private synchronized void updateRecorderNumber() {
        Log.d(TAG, "updateRecorderNumber start");
        numRecorders = recordingGetNumRecorders();
    }

    private synchronized void updateTunerNumber(TvInputInfo tvInputInfo) {
        Log.d(TAG, "updateTunerNumber start");
        int realNumTuners = getNumTuners();
        int numTuners = realNumTuners;
        int hwId = HARDWARE_MAIN_DEVICE_ID;
        if (numTuners > 0) {
            boolean multiFrequencySupport = false;
            boolean supportPip = FeatureUtil.getFeatureSupportPip();
            boolean supportFcc = FeatureUtil.getFeatureSupportFcc();
            Log.d(TAG, "updateTunerNumber new count " + numTuners
                    + ", supportPip = " + supportPip
                    + ", supportFcc = " + supportFcc);
            //1.currently ohm_mxl258c has 4 tuner and can server for pip or fcc by configure,
            //    besides, it can support play multi frequency
            //    match for one record one play and one pip
            //2.currently ohm has 2 tuner but can only match for single frequency, besides,
            //    it can only debug pip or fcc
            //    match for one record and one play and pip
            //3.one tuner and only can play and record within same frequency
            //    match for one record and one play
            if (numTuners > 2) {
                multiFrequencySupport = true;
                if (supportFcc) {
                    numTuners = 2;//2 tuners that can work in two different frequency
                }
                if (supportPip) {
                    numTuners = 3;//3 tuners that can work in three different frequency
                }
            }
            boolean noChange = true;
            if (tvInputInfo != null) {
                Bundle bundle = tvInputInfo.getExtras();
                if (bundle != null) {
                    hwId = bundle.getInt("hwId");
                    if (supportPip != bundle.getBoolean(PropSettingManager.ENABLE_PIP_SUPPORT, false)) {
                        Log.d(TAG, "updateTunerNumber pip support new status = " + supportPip);
                        noChange = false;
                    }
                    if (supportFcc != bundle.getBoolean(PropSettingManager.ENABLE_FCC_SUPPORT, false)) {
                        Log.d(TAG, "updateTunerNumber fcc support new status = " + supportFcc);
                        noChange = false;
                    }
                }
                if (tvInputInfo.getTunerCount() != numTuners) {
                    Log.d(TAG, "updateTunerNumber new tunerCount = " + numTuners
                            + ", old tunerCount = " + tvInputInfo.getTunerCount());
                    noChange = false;
                } else {
                    TvInputInfo latestInfo = mTvInputManager.getTvInputInfo(tvInputInfo.getId());
                    if (latestInfo != null && latestInfo.getTunerCount() != numTuners) {
                        Log.d(TAG, "updateTunerNumber getTunerCount in TIF = " + latestInfo.getTunerCount());
                        noChange = false;
                    }
                }
            } else {
                noChange = false;
            }
            if (noChange) {
                Log.d(TAG, "updateTunerNumber noChange");
                return;
            }
            Bundle extras = new Bundle();
            extras.putInt("hwId", hwId);
            extras.putBoolean(PropSettingManager.ENABLE_PIP_SUPPORT, supportPip);
            extras.putBoolean(PropSettingManager.ENABLE_FCC_SUPPORT, supportFcc);
            extras.putBoolean(PropSettingManager.ENABLE_MULTI_FREQUENCY_SUPPORT, multiFrequencySupport);
            extras.putInt(PropSettingManager.ENABLE_TUNER_NUMBER, realNumTuners);
            tvInputInfo = buildTvInputInfo(getHardwareInfo(tvInputInfo), numTuners, false, extras);
        } else {
            Bundle extras = new Bundle();
            extras.putInt("hwId", hwId);
            tvInputInfo = buildTvInputInfo(getHardwareInfo(tvInputInfo), 1, false, extras);
        }
        mTvInputManager.updateTvInputInfo(tvInputInfo);
        Log.d(TAG, "updateTunerNumber end");
    }

    private void checkDtvkitSatelliteUpdateStatus() {
        if (mDataManager != null && mParameterManager != null) {
            if (mDataManager.getIntParameters(DataManager.DTVKIT_IMPORT_SATELLITE_FLAG) > 0) {
                Log.d(TAG, "checkDtvkitSatelliteUpdateStatus has imported already");
            } else {
                if (mParameterManager.importSatellitesAndLnbs()) {
                    mDataManager.saveIntParameters(DataManager.DTVKIT_IMPORT_SATELLITE_FLAG, 1);
                }
            }
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        Log.i(TAG, "onDestroy");
        unregisterReceiver(mParentalControlsBroadcastReceiver);
        unregisterReceiver(mCiTestBroadcastReceiver);
        unregisterReceiver(mEwsTestBroadcastReceiver);
        unregisterReceiver(mStorageEventReceiver);
        if (mAutoTimeManager != null) {
            mAutoTimeManager.release();
        }
        DtvkitGlueClient.getInstance().unregisterSignalHandler(mChannelUpdateHandler);
        //DtvkitGlueClient.getInstance().setSystemControlHandler(null);
        mHandlerThread.getLooper().quitSafely();
        mHandlerThread = null;
        mInputThreadHandler.removeCallbacksAndMessages(null);
        mInputThreadHandler = null;
        if (null != mDtvKitScheduleManager) {
            mDtvKitScheduleManager.release();
            mDtvKitScheduleManager = null;
        }

        CasHelper.getInstance().setBackgroundTuneCallback(null);

        if (mChannelObserver != null) {
            getContentResolver().unregisterContentObserver(mChannelObserver);
        }
        Settings.Global.putInt(getContentResolver(), "tv_eas_state", 0);
    }

    private boolean setTVAspectMode(int mode) {
        boolean used = false;
        try {
            JSONArray args = new JSONArray();
            args.put(mode);
            used = DtvkitGlueClient.getInstance().request("Dvb.setTVAspectMode", args)
                    .getBoolean("data");
            Log.i(TAG, "dvb setTVAspectMode, used:" + used);
        } catch (Exception e) {
            Log.e(TAG, e.getMessage());
        }
        return used;
    }

    private void createHbbTvManager() {
        Log.d(TAG, "createHbbTvManager start on thread: " + Thread.currentThread().getName());
        long startTime = System.currentTimeMillis();
        if (mHbbTvManager != null) {
            Log.d(TAG,"hbbtv manager has been created");
            return;
        }
        int dvbSource = getCurrentDvbSource();
        if (ParameterManager.SIGNAL_ISDBT == dvbSource
            || ParameterManager.SIGNAL_ATSC_T == dvbSource
            || ParameterManager.SIGNAL_ATSC_C == dvbSource
            || ParameterManager.SIGNAL_ANALOG == dvbSource
            || ParameterManager.SIGNAL_DTMB == dvbSource) {
            Log.d(TAG, "createHbbTvManager not dvb source");
            return;
        }
        if (FeatureUtil.getFeatureSupportHbbTV() && !FeatureUtil.getSupportTvInterActiveViewFramework()) {
            mHbbTvManager = DTvKitInputApp.getHbbTvManager();
            if (mHbbTvManager == null) {
                Log.w(TAG, "mHbbTvManager was not preloaded in DTvKitInputApp; loading synchronously");
                mHbbTvManager = JarWrapperFactory.getInstance().getWrapper(HbbTvManagerWrapper.class);
            }
            if (this.mHbbTvManager == null) {
                Log.e(TAG, "mHbbTvManager Wrapper init failed");
            } else {
                Log.d(TAG, "mHbbTvManager Wrapper obtained successfully");
            }
        }
        Log.d(TAG, "createHbbTvManager end, cost: " + (System.currentTimeMillis() - startTime) + "ms");
    }

    @Override
    public void onSetDisplayMode(int mode) {
        Log.i(TAG, "onSetDisplayMode " + mode);
        setTVAspectMode(mode == DISPLAY_MODE_NORMAL ? ASPECT_MODE_AUTO : ASPECT_MODE_CUSTOM);
    }

    @Override
    public Session onCreateSession(String inputId, String sessionId) {
        Trace.beginSection("DtvkitTvInput#onCreateSession");
        try {
            Log.i(TAG, "onCreateSession " + inputId + " sessionId : " + sessionId);
            DtvkitTvInputSession session = null;

            if (inputId.contains(String.valueOf(HARDWARE_PIP_DEVICE_ID))) {
                if (FeatureUtil.getFeatureSupportPip()) {
                    initDtvkitTvInput();
                    session = new DtvkitPipTvSession(this, inputId, sessionId);
                }
            } else {
                initDtvkitTvInput();
                session = new DtvkitMainTvSession(this, inputId, sessionId);
                createGingaManager();
            }
            addTunerSession(session);
            mInputThreadHandler.post(() -> {
                setCIPlusServiceReady();
            });
            return session;
        } finally {
            Trace.endSection();
        }
    }

    @Override
    public final Session onCreateSession(String inputId) {
        Trace.beginSection("DtvkitTvInput#onCreateSession_legacy");
        try {
            Log.i(TAG, "onCreateSession " + inputId);
            DtvkitTvInputSession session = null;
            initDtvkitTvInput();
            if (inputId.contains(String.valueOf(HARDWARE_PIP_DEVICE_ID))) {
                if (FeatureUtil.getFeatureSupportPip()) {
                    session = new DtvkitPipTvSession(this, inputId);
                }
            } else {
                session = new DtvkitMainTvSession(this, inputId);
            }
            addTunerSession(session);
            mInputThreadHandler.post(() -> {
                setCIPlusServiceReady();
            });
            return session;
        } finally {
            Trace.endSection();
        }
    }

    @Override
    public List<String> getAvailableExtensionInterfaceNames() {
        return new ArrayList<>(mCustomizationExtensionBinderMap.keySet());
    }

    @Override
    public IBinder getExtensionInterface(String name) {
        Log.d(TAG, "getExtensionInterface " + name);
        if (null != name) {
            if (!mCustomizationExtensionBinderMap.containsKey(name)) {
                prepareCustomizationExtension();
            }
            IBinder binder =  mCustomizationExtensionBinderMap.get(name);
            Log.d(TAG, "getExtensionInterface: " + name + " IBinder : " + binder);
            return binder;
        } else {
            return null;
        }
    }

    private void prepareCustomizationExtension() {
        Log.d(TAG, "prepareCustomizationExtension ");
        mTiasInteraction = TiasInteractionProvider.getTiasInteractionInstance();
        mTiasInteraction.setCommandDispatcher(mTiasCommandHandler);
        //mTiasInteraction = new TiasInteractionImpl(mTiasCommandHandler);
        IBinder binder = mTiasInteraction;
        Log.d(TAG, "prepareCustomizationExtension: " + ITiasInteraction.NAME + " IBinder : " + binder);
        mCustomizationExtensionBinderMap.put(ITiasInteraction.NAME, binder);
    }

    private void addTunerSession(DtvkitTvInputSession session) {
        if (session == null) {
            return;
        }
        synchronized (mTunerSessionLock) {
            mTunerSessions.put(session.mCurrentSessionIndex, session);
            Log.i(TAG, "addTunerSession " + session);
        }
    }

    private void removeTunerSession(DtvkitTvInputSession session) {
        if (session == null) {
            return;
        }
        synchronized (mTunerSessionLock) {
            mTunerSessions.remove(session.mCurrentSessionIndex);
            Log.i(TAG, "removeTunerSession " + session);
        }
    }

    private boolean hasAnotherSession(DtvkitTvInputSession thiz, boolean ignoreSurface) {
        synchronized (mTunerSessionLock) {
            DtvkitTvInputSession session;
            for (Map.Entry<Long, DtvkitTvInputSession> entry : mTunerSessions.entrySet()) {
                session = entry.getValue();
                if ((thiz != session)
                    && (thiz.isPipSession() == session.isPipSession())
                    && (session.mSurface != null || ignoreSurface)) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean hasAnotherSession(DtvkitTvInputSession thiz) {
        return hasAnotherSession(thiz, false);
    }


    private DtvkitTvInputSession getMainTunerSession() {
        DtvkitTvInputSession result = null;
        synchronized (mTunerSessionLock) {
            DtvkitTvInputSession session;
            long index;
            for (Map.Entry<Long, DtvkitTvInputSession> entry : mTunerSessions.entrySet()) {
                index = entry.getKey();
                session = entry.getValue();
                if (!session.isPipSession() && session.isSessionAvailable()) {
                    result = session;
                    Log.i(TAG, "getMainTunerSession index = " + index);
                }
            }
        }
        return result;
    }

    private DtvkitTvInputSession getPipTunerSession() {
        DtvkitTvInputSession result = null;
        synchronized (mTunerSessionLock) {
            DtvkitTvInputSession session;
            long index;
            for (Map.Entry<Long, DtvkitTvInputSession> entry : mTunerSessions.entrySet()) {
                index = entry.getKey();
                session = entry.getValue();
                if (session.isPipSession() && session.isTuned()) {
                    result = session;
                    Log.i(TAG, "getPipTunerSession index = " + index);
                }
            }
        }
        return result;
    }

    protected void setInputId(String name) {
        //mInputId = name;
        //Log.d(TAG, "set input id to " + mInputId);
    }
/*
    private class DtvkitOverlayView extends FrameLayout {
        private MhegOverlayView nativeOverlayView;
        private CiMenuView ciOverlayView;
        private TextView mText;
        private ImageView mTuningImage;
        private RelativeLayout mRelativeLayout;
        private CCSubtitleView mCCSubView = null;
        private SubtitleServerView mSubServerView;
        private TextView mCasOsm;
        private int w;
        private int h;
        private FrameLayout mHbbTvFrameLayout = null;

        private boolean mhegTookKey = false;
        private KeyEvent lastMhegKey = null;
        final private static int MHEG_KEY_INTERVAL = 65;
        private int mCasOsmDisplayMode = 0;

        public DtvkitOverlayView(Context context, Handler mainHandler) {
            super(context);
            Log.i(TAG, "Created" + this);
            int subFlg = getSubtitleFlag();
            boolean enableCC = false;
            if (subFlg >= SUBTITLE_CTL_HK_DVB_SUB) {
                if ((subFlg & SUBTITLE_CTL_HK_CC) == SUBTITLE_CTL_HK_CC) {
                    enableCC = true;
                }
            }
            mHbbTvFrameLayout = new FrameLayout(getContext());
            addView(mHbbTvFrameLayout);
            mSubServerView = new SubtitleServerView(getContext(), mainHandler);
            addView(mSubServerView);
            nativeOverlayView = new MhegOverlayView(getContext(), mainHandler);
            addView(nativeOverlayView);

            if (enableCC) {
                mCCSubView = new CCSubtitleView(getContext());
                addView(mCCSubView);
            }
            initRelativeLayout();
            mCasOsm = new TextView(getContext());
            addView(mCasOsm);
            mCasOsm.setVisibility(View.GONE);
            ciOverlayView = new CiMenuView(getContext());
            addView(ciOverlayView);
        }

        public void destroy() {
            Log.i(TAG, "Destroy " + this);
            if (mSubServerView != null) {
                mSubServerView.destroy();
                removeView(mSubServerView);
                mSubServerView = null;
            }
            if (nativeOverlayView != null) {
                nativeOverlayView.destroy();
                removeView(nativeOverlayView);
                nativeOverlayView = null;
            }
            if (ciOverlayView != null) {
                ciOverlayView.destroy();
                removeView(ciOverlayView);
                ciOverlayView = null;
            }
            if (mRelativeLayout != null) {
                removeView(mRelativeLayout);
                mText = null;
                mTuningImage = null;
                mRelativeLayout = null;
            }
            if (mCCSubView != null) {
                removeView(mCCSubView);
                mCCSubView = null;
            }
            if (mCasOsm != null) {
                removeView(mCasOsm);
                mCasOsm = null;
            }
            removeView(mHbbTvFrameLayout);
        }

        public void hideOverLay() {
            setVisibility(View.GONE);
            Log.d(TAG, "hideOverLay");
        }

        public void showOverLay() {
            setVisibility(View.VISIBLE);
            Log.d(TAG, "showOverLay");
        }

        private void initRelativeLayout() {
            if (mText == null && mRelativeLayout == null) {
                Log.d(TAG, "initRelativeLayout");
                mRelativeLayout = new RelativeLayout(getContext());
                mText = new TextView(getContext());
                mTuningImage = new ImageView(getContext());
                ViewGroup.LayoutParams linearLayoutParams = new ViewGroup.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT);
                mRelativeLayout.setLayoutParams(linearLayoutParams);
                mRelativeLayout.setBackgroundColor(Color.TRANSPARENT);

                //add scrambled text
                RelativeLayout.LayoutParams textLayoutParams = new RelativeLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                textLayoutParams.addRule(RelativeLayout.CENTER_IN_PARENT, RelativeLayout.TRUE);
                mText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 30);
                mText.setGravity(Gravity.CENTER);
                mText.setTypeface(Typeface.DEFAULT_BOLD);
                mText.setTextColor(Color.WHITE);
                //mText.setText("RelativeLayout");
                mText.setVisibility(View.GONE);
                //add tuning view
                RelativeLayout.LayoutParams imageLayoutParams = new RelativeLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT);
                ColorDrawable colorDrawable = new ColorDrawable();
                colorDrawable.setColor(Color.argb(255, 0, 0, 0));
                mTuningImage.setImageDrawable(colorDrawable);
                mTuningImage.setVisibility(View.GONE);

                mRelativeLayout.addView(mTuningImage, imageLayoutParams);
                mRelativeLayout.addView(mText, textLayoutParams);
                this.addView(mRelativeLayout);
            } else {
                Log.d(TAG, "initRelativeLayout already");
            }
        }

        public void setTeletextMix(int status) {
            int subFlg = getSubtitleFlag();
            if (subFlg >= SUBTITLE_CTL_HK_DVB_SUB) {
                mSubServerView.setTeletextTransparent(status == TTX_MODE_TRANSPARENT);
                if (status == TTX_MODE_SEPARATE) {
                    mSubServerView.setSize(1920 / 2, 0, 1920, 1080);
                } else {
                    mSubServerView.setSize(0, 0, 1920, 1080);
                }
            } else if (status == TTX_MODE_SEPARATE) {
                nativeOverlayView.setSize(1920 / 2, 0, 1920, 1080);
            } else {
                nativeOverlayView.setSize(0, 0, 1920, 1080);
            }
        }

        public void showBlockedText(String text, boolean isPip) {
            if (mText != null && mRelativeLayout != null) {
                Log.d(TAG, "showText:" + text);

                mText.setText(text);
                if (!TextUtils.isEmpty(text) && mText.getVisibility() != View.VISIBLE) {
                    mText.setVisibility(View.VISIBLE);
                }
                //display black background
                ColorDrawable colorDrawable = new ColorDrawable();
                int color = Color.argb(255, 0, 0, 0);
                if (mSystemControlManager != null) {
                    if (mSystemControlManager.getScreenColorForSignalChange() == 0) {
                        color = Color.argb(255, 0, 0, 0); //black
                    } else {
                        color = Color.argb(255, 3, 0, 247); //blue
                    }
                }
                colorDrawable.setColor(color);
                showTuningImage(colorDrawable);
            }
        }

        public void hideBlockedText() {
            try {
                DtvkitTvInputSession mainSession = getMainTunerSession();
                mainSession.mView.mSubServerView.clearSubtitle();
            } catch (Exception e) {
                Log.e(TAG, e.getMessage());
            }
            if (mText != null && mRelativeLayout != null) {
                Log.d(TAG, "hideText");
                mText.setText("");
                if (mText.getVisibility() != View.GONE) {
                    mText.setVisibility(View.GONE);
                    //hide black background
                    hideTuningImage();
                }
            }
        }

        public void addHbbTvView(View view) {
            mHbbTvFrameLayout.addView(view);
        }

        public void showTuningImage(Drawable drawable) {
            if (mTuningImage != null && mRelativeLayout != null) {
                Log.d(TAG, "showTuningImage");
                if (drawable != null) {
                    mTuningImage.setImageDrawable(drawable);
                }
                if (mTuningImage.getVisibility() != View.VISIBLE) {
                    mTuningImage.setVisibility(View.VISIBLE);
                }
            }
        }

        public void hideTuningImage() {
            try {
                DtvkitTvInputSession mainSession = getMainTunerSession();
                mainSession.mView.mSubServerView.clearSubtitle();
            } catch (Exception e) {
                Log.e(TAG, e.getMessage());
            }
            if (mTuningImage != null && mRelativeLayout != null) {
                Log.d(TAG, "hideTuningImage");
                if (mTuningImage.getVisibility() != View.GONE) {
                    mTuningImage.setVisibility(View.GONE);
                }
            }
        }

        public void setSize(int width, int height) {
            w = width;
            h = height;
            nativeOverlayView.setSize(width, height);
            mSubServerView.setSize(width, height);
        }

        public void setSize(int x, int y, int width, int height) {
            Log.i(TAG, "setSize for hbbtv in");
            nativeOverlayView.setSize(x, y, width, height);
            mSubServerView.setSize(x, y, width, height);
            Log.i(TAG, "setSize for hbbtv out");
        }

        public void showCCSubtitle(String json) {
            if (mCCSubView != null) {
                mCCSubView.showJsonStr(json);
            }
        }

        public void hideCCSubtitle() {
            if (mCCSubView != null) {
                mCCSubView.hide();
            }
        }

        public void prepareCasWindow(String msg, int osdMode, int anchor_x,
                                     int anchor_y, int w, int h, int bg, int alpah, int fg) {
            if (mCasOsm != null) {
                LayoutParams layoutParams = (LayoutParams) mCasOsm.getLayoutParams();
                if (osdMode == 8 || w == 0 || h == 0) {
                    layoutParams.width = ViewGroup.LayoutParams.WRAP_CONTENT;
                    layoutParams.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                } else {
                    layoutParams.width = w;
                    layoutParams.height = h;
                }
                layoutParams.gravity = Gravity.NO_GRAVITY;
                float ax = (float) (anchor_x);
                float ay = (float) (anchor_y);
                float tx = (float) (this.w);
                float ty = (float) (this.h);
                if (ax / tx > 0.3 && ax / tx < 0.7) {
                    layoutParams.gravity |= Gravity.CENTER_HORIZONTAL;
                } else if (ax / tx <= 0.3) {
                    layoutParams.gravity |= Gravity.LEFT;
                } else if (ax / tx >= 0.7) {
                    layoutParams.gravity |= Gravity.RIGHT;
                }
                if (ay / ty > 0.3 && ay / ty < 0.7) {
                    layoutParams.gravity |= Gravity.CENTER_VERTICAL;
                } else if (ay / ty <= 0.3) {
                    layoutParams.gravity |= Gravity.TOP;
                } else if (ay / ty >= 0.7) {
                    layoutParams.gravity |= Gravity.BOTTOM;
                }
                mCasOsm.setLayoutParams(layoutParams);

                mCasOsm.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
                mCasOsm.setTypeface(Typeface.DEFAULT_BOLD);
                mCasOsm.setTextColor(Color.WHITE);

                mCasOsm.setText(msg);
                mCasOsm.setVisibility(View.GONE);
            }
        }

        public void showCasMessage(int displayMode) {
            if (mCasOsm != null) {
                mCasOsm.setVisibility(View.VISIBLE);
                mCasOsmDisplayMode = displayMode;
            }
        }

        public void clearCasView() {
            if (mCasOsm != null) {
                mCasOsm.setText("");
                mCasOsm.setVisibility(View.GONE);
                mCasOsmDisplayMode = 0;
            }
        }

        public int getCasOsmDisplayMode() {
            return mCasOsmDisplayMode;
        }

        public boolean checkMhegKeyLimit(KeyEvent event) {
            if (lastMhegKey == null)
                return false;
            if (lastMhegKey.getKeyCode() != event.getKeyCode())
                return false;
            if (event.getEventTime() - lastMhegKey.getEventTime() > MHEG_KEY_INTERVAL)
                return false;
            return true;
        }

        public boolean handleKeyDown(int keyCode, KeyEvent event) {
            boolean result;
            if (ciOverlayView.handleKeyDown(keyCode, event)) {
                mhegTookKey = false;
                result = true;
            } else if (!(checkMhegKeyLimit(event)) && mhegKeypress(keyCode)) {
                mhegTookKey = true;
                result = true;
                lastMhegKey = event;
            } else if (mCasOsm.getVisibility() == View.VISIBLE && ((mCasOsmDisplayMode & 0x1) == 0)) {
                clearCasView();
                result = true;
            } else if (mHbbTvManager != null && mHbbTvManager.handleKeyDown(keyCode, event)) {
                result = true;
                mhegTookKey = false;
                Log.d(TAG, "hbbtv manager the handle key down result = " + result);
            } else {
                mhegTookKey = false;
                result = false;
            }
            return result;
        }

        public boolean handleKeyUp(int keyCode, KeyEvent event) {
            boolean result;
            if (ciOverlayView.handleKeyUp(keyCode, event) || mhegTookKey) {
                result = true;
            } else if (mHbbTvManager != null && mHbbTvManager.handleKeyUp(keyCode, event)) {
                result = true;
                Log.d(TAG, "hbbtv manager the handle key up result = " + result);
            } else {
                result = false;
            }
            mhegTookKey = false;
            lastMhegKey = null;
            return result;
        }

        private boolean mhegKeypress(int keyCode) {
            boolean used = false;
            try {
                JSONArray args = new JSONArray();
                args.put(keyCode);
                used = DtvkitGlueClient.getInstance().request("Mheg.notifyKeypress", args)
                        .getBoolean("data");
                Log.i(TAG, "Mheg keypress, used:" + used);
            } catch (Exception e) {
                Log.e(TAG, e.getMessage());
            }
            return used;
        }
    }
*/

    private void resetCcIndex() {
        CaptionTool.getInstance().saveCcIndex(getApplicationContext(), mDefaultAtvCc, true);
        CaptionTool.getInstance().saveCcIndex(getApplicationContext(), mDefaultDtvCc, false);
    }

    private final DtvkitGlueClient.SignalHandler mChannelUpdateHandler = (signal, data) -> {
        if (signal.equals("DvbUpdatedChannel")) {
            Log.i(TAG, "DvbUpdatedChannel");
            bKeyDisabled = false;
            DtvkitTvInputSession mainSession = getMainTunerSession();
            if (mainSession != null) {
                mainSession.mTuneInfo.update = true;
                mainSession.mTuneInfo.isDTv = true;
                mainSession.mTuneInfo.dvbUri = data.optString("uri");
            }
            sendEmptyMessageToInputThreadHandler(MSG_START_MONITOR_SYNCING);
        } else if (signal.equals("CiplusUpdateService")) {
            //update CiOpSearchRequest search result
            Log.i(TAG, "CiplusUpdateService");
            sendEmptyMessageToInputThreadHandler(MSG_START_MONITOR_SYNCING);
        } else if (signal.equals("CIPLUS_PROFILE_SCAN_REQUIRED")) {
            //tell app to search related module
            try {
                int module = data.getInt("value");
                Log.d(TAG, "Ci operator request, need yes/no. module no. " + module);
                if (getMainTunerSession() != null) {
                    Bundle searchBundle = new Bundle();
                    searchBundle.putString(ConstantManager.CI_PLUS_COMMAND, ConstantManager.VALUE_CI_PLUS_COMMAND_SEARCH_REQUEST);
                    searchBundle.putInt(ConstantManager.VALUE_CI_PLUS_SEARCH_MODULE, module);
                    getMainTunerSession().sendBundleToAppByTif(ConstantManager.ACTION_CI_PLUS_INFO, searchBundle);
                }
            } catch (Exception e) {
                Log.e(TAG, "CiOpSearchRequest Exception = " + e.getMessage());
            }
        } else if (signal.equals("CIPLUS_PROFILE_SCAN_PROGRESS")) {
            // only a status and skip it for the moment
            try {
                if (data.getInt("value") == 3 && getMainTunerSession() != null) {
                    Log.d(TAG, "Ci operator search has finished");
                    Bundle finishBundle = new Bundle();
                    finishBundle.putString(ConstantManager.CI_PLUS_COMMAND, ConstantManager.VALUE_CI_PLUS_COMMAND_SEARCH_FINISHED);
                    finishBundle.putBoolean(ConstantManager.VALUE_CI_PLUS_SEARCH_RESULT_IS_OPERATOR_PROFILE_SUPPORTED, isOperatorProfileSupported());
                    getMainTunerSession().sendBundleToAppByTif(ConstantManager.ACTION_CI_PLUS_INFO, finishBundle);
                }
            } catch (Exception e) {
                Log.e(TAG, "CiOpSearchFinished Exception = " + e.getMessage());
            }
        }
    };

    @Override
    public RecordingSession onCreateRecordingSession(String inputId) {
        Log.d(TAG, "onCreateRecordingSession initDtvkitTvInput");
        initDtvkitTvInput();
        mDtvkitRecordingSessionCount++;
        mRecordingSession = new DtvkitRecordingSession(this, inputId);
        return mRecordingSession;
    }

    class DtvkitRecordingSession extends RecordingSession {
        private final String TAG = "DtvkitRecordingSession" + "@" + mDtvkitRecordingSessionCount;
        private Uri mChannelUri;
        private Uri mProgramUri;
        private Channel mChannel = null;
        private Program mProgram = null;
        private Context mContext;
        private String mInputId;
        private TvInputInfo mTvInputInfo;
        private long startRecordTimeMillis = 0;

        private String recordingUri = null;
        private Uri mRecordedProgramUri = null;
        private boolean mTuned = false;
        private int mPath = -1;
        protected HandlerThread mRecordingHandlerThread = null;
        private Handler mRecordingProcessHandler = null;
        private long mCurrentRecordIndex = 0;
        private boolean mRecordStopAndSaveReceived = false;
        private boolean mIsNonAvProgram = false;
        protected TunerAdapter mRecordTunerAdapter = null;

        protected static final int MSG_RECORD_ON_TUNE = 0;
        protected static final int MSG_RECORD_ON_START = 1;
        protected static final int MSG_RECORD_ON_STOP = 2;
        protected static final int MSG_RECORD_UPDATE_RECORDING = 3;
        protected static final int MSG_RECORD_ON_RELEASE = 4;
        protected static final int MSG_RECORD_DO_FINAL_RELEASE = 5;
        private final String[] MSG_STRING = {
                "RECORD_ON_TUNE", "RECORD_ON_START", "RECORD_ON_STOP",
                "RECORD_UPDATE_RECORDING", "RECORD_ONR_RELEASE", "DO_FINAL_RELEASE"};

        protected static final int MSG_RECORD_UPDATE_RECORD_PERIOD = 3000;

        public DtvkitRecordingSession(Context context, String inputId) {
            super(context);
            initDvrRecordTuner(context);
            mContext = context;
            mInputId = inputId;
            mTvInputInfo = mTvInputManager.getTvInputInfo(mInputId);
            mCurrentRecordIndex = mDtvkitRecordingSessionCount;
            if (numRecorders == 0) {
                updateRecorderNumber();
            }
            updateTunerNumber(mTvInputInfo);
            initRecordWorkThread();
            Log.i(TAG, "DtvkitRecordingSession create");
        }

        protected void initRecordWorkThread() {
            mRecordingHandlerThread = new HandlerThread("DtvkitRecordingSession-" + mCurrentRecordIndex);
            mRecordingHandlerThread.start();
            mRecordingProcessHandler = new Handler(mRecordingHandlerThread.getLooper(), new Handler.Callback() {
                @Override
                public boolean handleMessage(Message msg) {
                    if (msg.what >= 0 && MSG_STRING.length > msg.what) {
                        Log.d(TAG, "handleMessage " + MSG_STRING[msg.what] + " start, index = " + mCurrentRecordIndex);
                    } else {
                        Log.d(TAG, "handleMessage " + msg.what + " start, index = " + mCurrentRecordIndex);
                    }
                    switch (msg.what) {
                        case MSG_RECORD_ON_TUNE: {
                            Uri uri = (Uri) msg.obj;
                            doTune(uri);
                            break;
                        }
                        case MSG_RECORD_ON_START: {
                            Uri uri = (Uri) msg.obj;
                            doStartRecording(uri);
                            break;
                        }
                        case MSG_RECORD_ON_STOP: {
                            doStopRecording();
                            doRelease();
                            break;
                        }
                        case MSG_RECORD_UPDATE_RECORDING: {
                            boolean check = (msg.arg2 == 1);
                            updateRecordingToDb(check, msg.obj);
                            break;
                        }
                        case MSG_RECORD_ON_RELEASE: {
                            break;
                        }
                        case MSG_RECORD_DO_FINAL_RELEASE: {
                            doFinalReleaseByThread();
                            break;
                        }
                        default:
                            break;
                    }
                    if (msg.what >= 0 && MSG_STRING.length > msg.what) {
                        Log.d(TAG, "handleMessage " + MSG_STRING[msg.what] + " over , index = " + mCurrentRecordIndex);
                    } else {
                        Log.d(TAG, "handleMessage " + msg.what + " over , index = " + mCurrentRecordIndex);
                    }
                    return true;
                }
            });
        }

        @Override
        public void onTune(Uri uri) {
            if (mRecordingProcessHandler != null) {
                mRecordingProcessHandler.removeMessages(MSG_RECORD_ON_TUNE);
                Message mess = mRecordingProcessHandler.obtainMessage(MSG_RECORD_ON_TUNE, 0, 0, uri);
                boolean result = mRecordingProcessHandler.sendMessage(mess);
                Log.d(TAG, "onTune sendMessage result " + result + ", index = " + mCurrentRecordIndex);
            } else {
                Log.e(TAG, "onTune null mRecordingProcessHandler" + ", index = " + mCurrentRecordIndex);
            }
        }

        @Override
        public void onStartRecording(Uri uri) {
            if (mRecordingProcessHandler != null) {
                mRecordingProcessHandler.removeMessages(MSG_RECORD_ON_START);
                Message mess = mRecordingProcessHandler.obtainMessage(MSG_RECORD_ON_START, 0, 0, uri);
                boolean result = mRecordingProcessHandler.sendMessage(mess);
                Log.d(TAG, "onStartRecording sendMessage result " + result + ", index = " + mCurrentRecordIndex);
            } else {
                Log.e(TAG, "onStartRecording null mRecordingProcessHandler" + ", index = " + mCurrentRecordIndex);
            }
        }

        @Override
        public void onStopRecording() {
            if (mRecordingProcessHandler != null) {
                // sync db once before stop
                mRecordingProcessHandler.removeMessages(MSG_RECORD_UPDATE_RECORDING);
                mRecordingProcessHandler.sendEmptyMessage(MSG_RECORD_UPDATE_RECORDING);
                mRecordingProcessHandler.removeMessages(MSG_RECORD_ON_STOP);
                boolean result = mRecordingProcessHandler.sendEmptyMessage(MSG_RECORD_ON_STOP);
                Log.d(TAG, "onStopRecording sendMessage result " + result + ", index = " + mCurrentRecordIndex);
            } else {
                Log.e(TAG, "onStopRecording null mRecordingProcessHandler" + ", index = " + mCurrentRecordIndex);
            }
        }

        @Override
        public void onRelease() {
            if (mRecordingProcessHandler != null) {
                mRecordingProcessHandler.removeMessages(MSG_RECORD_ON_RELEASE);
                boolean result = mRecordingProcessHandler.sendEmptyMessage(MSG_RECORD_ON_RELEASE);
                Log.d(TAG, "onRelease sendMessage result " + result + ", index = " + mCurrentRecordIndex);
            } else {
                Log.w(TAG, "onRelease null mRecordingProcessHandler" + ", index = " + mCurrentRecordIndex);
            }
            releaseDvrRecordTuner();
        }

        public void doTune(Uri uri) {
            Log.i(TAG, "doTune for recording " + uri);
            if (ContentUris.parseId(uri) == -1) {
                Log.e(TAG, "DtvkitRecordingSession doTune invalid uri = " + uri);
                notifyError(TvInputManager.RECORDING_ERROR_UNKNOWN);
                return;
            }

            mTuned = false;
            mRecordingStarted = false;
            resetRecordingPath(true);
            numActiveRecordings = recordingGetNumActiveRecordings();
            Log.i(TAG, "numActiveRecordings: " + numActiveRecordings);

            /*want of resource*/
            if (numActiveRecordings >= numRecorders
                    || numActiveRecordings >= getNumRecordersLimit()) {
                if (FeatureUtil.getFeatureSupportTimeshifting()
                        && timeshiftRecorderState != RecorderState.STOPPED
                        && FeatureUtil.getFeatureTimeshiftingPriorityHigh()) {
                    Log.i(TAG, "No recording path available, no recorder");
                    Bundle event = new Bundle();
                    event.putString(ConstantManager.KEY_INFO, "No recording path available, no recorder");
                    notifySessionEvent(ConstantManager.EVENT_RESOURCE_BUSY, event);
                    notifyError(TvInputManager.RECORDING_ERROR_RESOURCE_BUSY);
                    return;
                } else {
                    recordingPending = true;
                    boolean return_to_livetv = timeshiftRecorderState != RecorderState.STOPPED;
                    if (return_to_livetv) {
                        Log.i(TAG, "stopping timeshift [return live:" + return_to_livetv + "]");
                        playerStopTimeshiftRecording(return_to_livetv);
                    }
                    timeshiftRecorderState = RecorderState.STOPPED;
                    mIsTimeshiftingPlayed = false;
                }
            }

            boolean available = false;
            boolean tunerUsing = mParameterManager.isTunerInputConflictWithDtvKit();
            if (tunerUsing) {
                Log.i(TAG, "doTune Stop record due to tuner resource busy");
                Bundle event = new Bundle();
                event.putString(ConstantManager.KEY_INFO, "Stop record due to tuner resource busy");
                notifySessionEvent(ConstantManager.EVENT_RESOURCE_BUSY, event);
                notifyError(TvInputManager.RECORDING_ERROR_RESOURCE_BUSY);
                return;
            }

            mChannelUri = uri;
            mChannel = TvContractUtils.getChannel(mContentResolver, uri);
            PowerManager powerManager = (PowerManager) mContext.getSystemService(Context.POWER_SERVICE);
            if (!powerManager.isInteractive()) {
                //In standby mode, schedule recording on other source(for example HDMI), need to call this interface
                //Otherwise, all interfaces of Dvb cannot return, and an ANR exception occurs.
                DvbRequestDtvDevice();
            }
            if (recordingCheckAvailability(getChannelInternalDvbUri(mChannel))) {
                Log.i(TAG, "recording path available");
                StringBuffer tuneResponse = new StringBuffer();

                DtvkitGlueClient.getInstance().registerSignalHandler(mRecordingHandler);

                JSONObject tuneStat = recordingTune(getChannelInternalDvbUri(mChannel), tuneResponse);
                if (tuneStat != null) {
                    mTuned = getRecordingTuned(tuneStat);
                    mPath = getRecordingTunePath(tuneStat);
                    if (mTuned) {
                        Log.i(TAG, "recording tuned ok.");
                        notifyTuned(uri);
                    } else {
                        Log.i(TAG, "recording (path:" + mPath + ") tunning...");
                    }
                    available = true;
                } else {
                    if (tuneResponse.toString().equals("Failed to get a tuner to record")) {
                        Log.i(TAG, "record error no tuner to record");
                    } else if (tuneResponse.toString().equals("Invalid resource")) {
                        Log.i(TAG, "record error invalid channel");
                    }
                }
            }

            if (!available) {
                Log.i(TAG, "No recording path available, no tuner/demux");
                Bundle event = new Bundle();
                event.putString(ConstantManager.KEY_INFO, "No recording path available, no tuner/demux");
                notifySessionEvent(ConstantManager.EVENT_RESOURCE_BUSY, event);
                notifyError(TvInputManager.RECORDING_ERROR_RESOURCE_BUSY);
            }
        }

        private void doStartRecording(Uri uri) {
            Log.i(TAG, "doStartRecording " + uri);
            mProgramUri = uri;
            mProgram = getProgram(uri);
            startRecordTimeMillis = PropSettingManager.getCurrentStreamTime(true);//start record time always is equal to the current stream time
            String dvbUri = getChannelInternalDvbUri(mChannel);
            StringBuffer recordingResponse = new StringBuffer();
            Log.i(TAG, "startRecording path:" + mPath);
            if (!recordingStartRecording(dvbUri, mPath, recordingResponse)) {
                Log.e(TAG, "record error : " + recordingResponse.toString());
                if (recordingResponse.toString().equals("Could not start record")) {
                    notifyError(TvInputManager.RECORDING_ERROR_UNKNOWN);
                } else if (recordingResponse.toString().equals("Limited by minimum free disk space")) {
                    notifyError(TvInputManager.RECORDING_ERROR_INSUFFICIENT_SPACE);
                } else {
                    notifyError(TvInputManager.RECORDING_ERROR_UNKNOWN);
                }
            } else {
                mRecordingStarted = true;
                recordingUri = recordingResponse.toString();
                Log.i(TAG, "Recording started:" + recordingUri);
                if (getRecordProgram(recordingUri) == null) {
                    insertNewRecording(recordingUri);
                }
                updateRecordProgramInfo();
            }
            recordingPending = false;
        }

        private void doStopRecording() {
            mRecordingSession = null;
            Log.i(TAG, "doStopRecording Started:" + mRecordingStarted);

            DtvkitGlueClient.getInstance().unregisterSignalHandler(mRecordingHandler);
            //update record status firstly to get accurate duration time
            if (mRecordingProcessHandler != null) {
                mRecordingProcessHandler.removeMessages(MSG_RECORD_UPDATE_RECORDING);
                boolean result = mRecordingProcessHandler.sendMessage(mRecordingProcessHandler.obtainMessage(MSG_RECORD_UPDATE_RECORDING, 0, 0));
                Log.d(TAG, "doStopRecording sendMessage MSG_RECORD_UPDATE_RECORDING = " + result + ", index = " + mCurrentRecordIndex);
                if (result) {
                    mRecordStopAndSaveReceived = true;
                }
            } else {
                Log.i(TAG, "doStopRecording sendMessage MSG_RECORD_UPDATE_RECORDING null, index = " + mCurrentRecordIndex);
            }
            if (!recordingStopRecording(recordingUri)) {
                notifyError(TvInputManager.RECORDING_ERROR_UNKNOWN);
            } else {
                Log.i(TAG, "doStopRecording succeed, index = " + mCurrentRecordIndex);
            }
            mRecordingStarted = false;
            recordingPending = false;
        }

        private void notifyDiskEject() {
            Log.i(TAG, "notifyDiskEject path:" + mPath);
            try {
                JSONArray args = new JSONArray();
                args.put(mPath);
                args.put(0x113);
                DtvkitGlueClient.getInstance().request("Recording.notify", args);
            } catch (Exception e) {
                Log.e(TAG, "Recording.notify error: " + e.getMessage());
            }
        }

        private void updateRecordingToDb(boolean check, Object obj) {
            Log.d(TAG, "updateRecordingToDb:" + recordingUri);
            if (recordingUri == null) {
                // startRecording failed, so do Release
                if (mRecordingProcessHandler != null) {
                    mRecordingProcessHandler.removeMessages(MSG_RECORD_UPDATE_RECORDING);
                    mRecordingProcessHandler.removeMessages(MSG_RECORD_ON_STOP);
                    mRecordingProcessHandler.sendEmptyMessage(MSG_RECORD_ON_STOP);
                }
                return;
            }

            long recordingDataSize = 0;
            long recordingDurationMillis = 0;
            JSONArray activeRecordings = recordingGetActiveRecordings();
            if (activeRecordings != null) {
                JSONObject recordingObj = null;
                for (int i = 0; i < activeRecordings.length(); i++) {
                    try {
                        if (TextUtils.equals(recordingUri, activeRecordings.getJSONObject(i).getString("uri"))) {
                            recordingObj = activeRecordings.getJSONObject(i);
                            recordingDataSize = recordingObj.optInt("size");
                            recordingDurationMillis = recordingObj.optLong("length") * 1000;
                            break;
                        }
                    } catch (JSONException e) {
                        Log.e(TAG, e.getMessage());
                    }
                }
            }
            Log.d(TAG, "updateRecordingToDb recordingDurationMillis:" + recordingDurationMillis);
            ContentValues values = new ContentValues();
            if (mRecordedProgramUri != null) {
                if (recordingDurationMillis > 0) {
                    values.put(TvContract.RecordedPrograms.COLUMN_END_TIME_UTC_MILLIS, startRecordTimeMillis + recordingDurationMillis);
                    values.put(TvContract.RecordedPrograms.COLUMN_RECORDING_DURATION_MILLIS, recordingDurationMillis);
                }
                if (recordingDataSize > 0) {
                    values.put(TvContract.RecordedPrograms.COLUMN_RECORDING_DATA_BYTES, recordingDataSize);
                }
                mContext.getContentResolver().update(mRecordedProgramUri,
                        values, null, null);
            } else {
                Log.i(TAG, "updateRecordingToDb update mRecordedProgramUri null");
            }

            //recordingUri = null;
            if (!check) {
                boolean delete = false;
                if (obj != null && obj instanceof Bundle) {
                    delete = ((Bundle) obj).getBoolean("delete", false);
                }
                if (delete) {
                    Log.d(TAG, "updateRecordingToDb delete" + " index = " + mCurrentRecordIndex);
                    recordingStopRecording(recordingUri);
                    recordingRemoveRecording(recordingUri);
                    if (mRecordedProgramUri != null)
                        mContext.getContentResolver().delete(mRecordedProgramUri, null, null);
                    if (mRecordingProcessHandler != null)
                        mRecordingProcessHandler.removeMessages(MSG_RECORD_UPDATE_RECORDING);
                } else {
                    Log.d(TAG, "updateRecordingToDb notify stop mRecordedProgramUri = " + mRecordedProgramUri
                        + " mRecordingStarted = " + mRecordingStarted
                        + " index = " + mCurrentRecordIndex);
                    notifyRecordingStopped(mRecordedProgramUri);
                    if (mRecordStopAndSaveReceived || mRecordingStarted) {
                        if (mRecordingProcessHandler != null) {
                            mRecordingProcessHandler.removeMessages(MSG_RECORD_UPDATE_RECORDING);
                            boolean result = mRecordingProcessHandler.sendEmptyMessage(MSG_RECORD_DO_FINAL_RELEASE);
                            Log.d(TAG, "updateRecordingToDb sendMessage result = " + result + ", index = " + mCurrentRecordIndex);
                        } else {
                            Log.i(TAG, "updateRecordingToDb sendMessage null mRecordingProcessHandler" + ", index = " + mCurrentRecordIndex);
                        }
                    }
                }
            } else {
                if (mRecordingProcessHandler != null) {
                    boolean result = mRecordingProcessHandler.sendMessageDelayed(mRecordingProcessHandler.obtainMessage(MSG_RECORD_UPDATE_RECORDING, 0, 1), MSG_RECORD_UPDATE_RECORD_PERIOD);
                    Log.d(TAG, "updateRecordingToDb continue sendMessage MSG_RECORD_UPDATE_RECORDING = " + result + ", index = " + mCurrentRecordIndex);
                } else {
                    Log.i(TAG, "updateRecordingToDb sendMessage MSG_RECORD_UPDATE_RECORDING null, index = " + mCurrentRecordIndex);
                }
            }
        }

        private void doRelease() {
            Log.i(TAG, "doRelease");

            recordingPending = false;

            String uri = "";
            if (mChannel != null) {
                uri = getChannelInternalDvbUri(mChannel);
            } else if (mProgram != null) {
                uri = getChannelInternalDvbUri(
                        TvContractUtils.getChannel(mContentResolver,
                                TvContract.buildChannelUri(mProgram.getChannelId())));
            } else {
                return;
            }

            DtvkitGlueClient.getInstance().unregisterSignalHandler(mRecordingHandler);
            if ((mRecordingStarted && !mRecordStopAndSaveReceived) || mIsNonAvProgram) {
                if (mRecordingProcessHandler != null) {
                    Bundle b = null;
                    if (mIsNonAvProgram) {
                        b = new Bundle();
                        b.putBoolean("delete", true);
                        Log.d(TAG, "doRelease none Av Program");
                    }
                    //need update and stop record directly
                    updateRecordingToDb(false, b);
                    mRecordingProcessHandler.removeMessages(MSG_RECORD_UPDATE_RECORDING);
                } else {
                    Log.i(TAG, "doRelease sendMessage null mRecordingProcessHandler" + ", index = " + mCurrentRecordIndex);
                }
            }
            if (mRecordingProcessHandler != null) {
                mRecordingProcessHandler.removeMessages(MSG_RECORD_DO_FINAL_RELEASE);
                boolean result = mRecordingProcessHandler.sendEmptyMessage(MSG_RECORD_DO_FINAL_RELEASE);
                Log.d(TAG, "doRelease sendMessage result = " + result + ", index = " + mCurrentRecordIndex);
            }
            if (!mRecordingStarted && mTuned) {
                recordingUnTune(mPath);
                return;
            }

            JSONArray scheduledRecordings = recordingGetListOfScheduledRecordings();
            if (scheduledRecordings != null) {
                for (int i = 0; i < scheduledRecordings.length(); i++) {
                    try {
                        if (getScheduledRecordingUri(scheduledRecordings.getJSONObject(i)).equals(uri)) {
                            Log.i(TAG, "removing recording uri from schedule: " + uri);
                            recordingRemoveScheduledRecording(uri);
                            break;
                        }
                    } catch (JSONException e) {
                        Log.e(TAG, e.getMessage());
                    }
                }
            }
        }

        private void doFinalReleaseByThread() {
            runOnMainThread(() -> {
                Log.d(TAG, "doFinalReleaseByThread start index = " + mCurrentRecordIndex);
                if (mRecordingHandlerThread != null) {
                    mRecordingHandlerThread.getLooper().quitSafely();
                    mRecordingHandlerThread = null;
                }
                if (mRecordingProcessHandler != null) {
                    mRecordingProcessHandler.removeCallbacksAndMessages(null);
                }
                mRecordingProcessHandler = null;
                Log.d(TAG, "doFinalReleaseByThread end  index = " + mCurrentRecordIndex);
            });
        }

        public boolean renameRecord(String name, String dvbUri) {
            try {
                JSONArray args = new JSONArray();
                args.put(dvbUri);
                args.put(name);
                DtvkitGlueClient.getInstance().request("Recording.renameRecording", args);
            } catch (Exception e) {
                Log.e(TAG, e.getMessage());
                return false;
            }
            return true;
        }

        private String getRecordName(Channel channel, Program program) {
            String name = "";
            if (channel != null) {
                name = channel.getDisplayName();
            }

            if (program == null) {
                program = getCurrentStreamProgram(mChannelUri, PropSettingManager.getCurrentStreamTime(true));
            }

            if (program != null) {
                String title = program.getTitle();
                if (title != null && title.length() > 0) {
                    name = name +" [" + title + "]";
                }
            }

            return name;
        }


        private Program getProgram(Uri uri) {
            Program program = null;
            Cursor cursor = null;
            try {
                if (uri != null) {
                    cursor = mContext.getContentResolver().query(uri, Program.PROJECTION, null, null, null);
                }
                while (null != cursor && cursor.moveToNext()) {
                    program = Program.fromCursor(cursor);
                }
            } catch (Exception e) {
                Log.e(TAG, "getProgram query Failed = " + e.getMessage());
            } finally {
                if (cursor != null) {
                    cursor.close();
                }
            }
            return program;
        }

        private void insertNewRecording(String recordDataUri) {
            Program program = mProgram;
            Channel channel = mChannel;
            if (program == null) {
                program = getCurrentStreamProgram(mChannelUri, PropSettingManager.getCurrentStreamTime(true));
            }
            long id = -1;
            if (channel != null) {
                id = channel.getId();
            }
            RecordedProgram.Builder builder;
            if (program == null) {
                builder = new RecordedProgram.Builder()
                        .setChannelId(id)
                        .setTitle(channel != null ? channel.getDisplayName() : null);
            } else {
                String name = getRecordName(channel, program);
                builder = new RecordedProgram.Builder(program).setChannelId(id).setTitle(name);
                renameRecord(name, recordingUri);
            }
            String[] splitUri = TextUtils.split(recordDataUri, "~");
            if (splitUri.length == 2) {
                startRecordTimeMillis = Long.parseLong(splitUri[1]) * 1000;
            }
            builder.setStartTimeUtcMillis(startRecordTimeMillis);
            builder.setEndTimeUtcMillis(startRecordTimeMillis);
            InternalProviderData data = new InternalProviderData();
            String currentPath = mDataManager.getStringParameters(DataManager.KEY_PVR_RECORD_PATH);
            int pathExist = 0;
            if (mSysSettingManager.isDeviceExist(currentPath)) {
                pathExist = 1;
            }
            if (SysSettingManager.isMediaPath(currentPath)) {
                currentPath = SysSettingManager.toMountedPath(currentPath);
            }
            try {
                data.put(RecordedProgram.RECORD_FILE_PATH, currentPath);
                data.put(RecordedProgram.RECORD_STORAGE_EXIST, pathExist);
                data.put(RecordedProgram.RECORD_LOCKED, mChannel.isLocked() ? 1 : 0);
                data.put(RecordedProgram.RECORD_SERVICE_TYPE,
                        channel.getServiceType().equals(TvContract.Channels.SERVICE_TYPE_AUDIO) ? TvContract.Channels.SERVICE_TYPE_AUDIO : TvContract.Channels.SERVICE_TYPE_AUDIO_VIDEO);
            } catch (Exception e) {
                Log.e(TAG, "insertNewRecording Exception = " + e.getMessage());
            }
            RecordedProgram recording = builder.setInputId(mInputId)
                .setRecordingDataUri(recordDataUri)
                .setRecordingDataBytes(1024 * 1024L)
                .setRecordingDurationMillis(-1)
                .setInternalProviderData(data)
                .build();
            mRecordedProgramUri = mContext.getContentResolver().insert(TvContract.RecordedPrograms.CONTENT_URI,
                    recording.toContentValues());
            Log.d(TAG, "insertNewRecording insert " + mRecordedProgramUri);
            Bundle event = new Bundle();
            event.putString(ConstantManager.EVENT_RECORD_DATA_URI, recordDataUri != null ? recordDataUri : null);
            event.putString(ConstantManager.EVENT_RECORD_PROGRAM_URI, mRecordedProgramUri != null ? mRecordedProgramUri.toString() : null);
            notifySessionEvent(ConstantManager.EVENT_RECORD_PROGRAM_URI, event);
        }

        private void updateRecordProgramInfo() {
            if (mRecordingProcessHandler != null) {
                mRecordingProcessHandler.removeMessages(MSG_RECORD_UPDATE_RECORDING);
                Log.d(TAG, "updateRecordProgramInfo update");
                Message msg = mRecordingProcessHandler.obtainMessage(MSG_RECORD_UPDATE_RECORDING,
                        0, 1, null);
                mRecordingProcessHandler.sendMessageDelayed(msg, 1000);
            }
        }

        private RecordedProgram getRecordProgram(String recordDataUri) {
            RecordedProgram result = null;
            Cursor cursor = null;
            if (TextUtils.isEmpty(recordDataUri)) {
                return null;
            }
            try {
                cursor = mContext.getContentResolver().query(TvContract.RecordedPrograms.CONTENT_URI,
                        RecordedProgram.PROJECTION, TvContract.RecordedPrograms.COLUMN_RECORDING_DATA_URI + "=?",
                        new String[]{recordDataUri}, null);
                while (null != cursor && cursor.moveToNext()) {
                    result = RecordedProgram.fromCursor(cursor);
                    break;
                }
            } catch (Exception e) {
                Log.e(TAG, "getRecordProgram query Failed = " + e.getMessage());
            } finally {
                if (cursor != null) {
                    cursor.close();
                }
            }
            return result;
        }

        private Program getCurrentProgram(Uri channelUri) {
            return TvContractUtils.getCurrentProgram(mContext.getContentResolver(), channelUri);
        }

        private Program getCurrentStreamProgram(Uri channelUri, long streamTime) {
            return TvContractUtils.getCurrentProgramExt(mContext.getContentResolver(), channelUri, streamTime);
        }

        private void stopRecording(boolean delete) {
            Bundle b = null;

            if (delete) {
                b = new Bundle();
                b.putBoolean("delete", true);
            }
            if (mRecordingProcessHandler != null) {
                mRecordingProcessHandler.removeMessages(MSG_RECORD_UPDATE_RECORDING);
                boolean result = mRecordingProcessHandler.sendMessage(
                        mRecordingProcessHandler.obtainMessage(MSG_RECORD_UPDATE_RECORDING, 0, 0, b));
                Log.d(TAG, "stopRecording " + ", index = " + mCurrentRecordIndex);
                if (result) {
                    mRecordStopAndSaveReceived = true;
                }
            } else {
                Log.e(TAG, "stopRecording mRecordingProcessHandler is null, index = " + mCurrentRecordIndex);
            }
        }

        private final DtvkitGlueClient.SignalHandler mRecordingHandler = (signal, data) -> {
            Log.i(TAG, "recording onSignal: " + signal + " : " + data);
            if (signal.equals("TuneStatusChanged")) {
                String state = "fail";
                int path = -1;
                try {
                    state = data.getString("state");
                    path = data.getInt("path");
                } catch (JSONException ignore) {
                }
                Log.i(TAG, "tune to: " + path + ", " + state);
                if (path == -1 || path == 255 )
                    return;

                if ("ok".equals(state)) {
                    if (!mTuned) {
                        notifyTuned(mChannelUri);
                        mTuned = true;
                    }
                }
            } else if (signal.equals("RecordingStatusChanged")) {
                if (!recordingIsRecordingPathActive(data, mPath)) {
                    Log.d(TAG, "RecordingStatusChanged, stopped[path:" + mPath + "]");
                    if (mRecordingStarted) {
                        stopRecording(false);
                        doStopRecording();
                    }
                } else if (checkActiveRecordings(recordingGetActiveRecordings(data),
                        /*check the record_av_only rule*/
                        new Predicate<JSONObject>() {
                            @Override
                            public boolean test(JSONObject recording) {
                                return TextUtils.equals(recording.optString("serviceuri", "null"),
                                        getChannelInternalDvbUri(mChannel))
                                        && FeatureUtil.getFeatureSupportRecordAVServiceOnly()
                                        && !recording.optBoolean("is_av", true);
                            }
                        })) {
                    /*stop the recording*/
                    Log.i(TAG, "recording stopped due to non-AV service, feature rec_av_only enabled");
                    //stop recording in release by flag mIsNonAvProgram as record may be starting when receive this message
                    mIsNonAvProgram = true;
                    //stopRecording(true);

                    Bundle event = new Bundle();
                    event.putString(ConstantManager.KEY_INFO, "not allowed to record a non-av service");
                    notifySessionEvent(ConstantManager.EVENT_RESOURCE_BUSY, event);
                    notifyError(TvInputManager.RECORDING_ERROR_RESOURCE_BUSY);
                }
            } else if (signal.equals("RecordingDiskFull")) {
                //tell application to deal current running pvr
                notifyError(TvInputManager.RECORDING_ERROR_INSUFFICIENT_SPACE);
            } else if (signal.equals("RecordingsDiskRm")) {
                //tell application current pvr disk remove now
                Bundle event = new Bundle();
                event.putString(ConstantManager.KEY_INFO, "Stop record due to disk remove");
                notifySessionEvent(ConstantManager.EVENT_RESOURCE_BUSY, event);
                doStopRecording();
            } else if (signal.equals("TuneResourceBusy")) {
                //tell application TuneResourceBusy and need to stop
                Bundle event = new Bundle();
                event.putString(ConstantManager.KEY_INFO, "Stop record due to tuner resource busy");
                notifySessionEvent(ConstantManager.EVENT_RESOURCE_BUSY, event);
                doStopRecording();
            } else if (signal.equals("DvbNetworkChange") || signal.equals("DvbUpdatedService")) {
                if (mTvInputInfo != null && mTvInputInfo.getTunerCount() < 2) {
                    doStopRecording();
                }
            } else if (signal.equals("pvr start failed")) {
                //schedule and background record, if not create main session so need handle this message in record session
                Bundle recordBundle = new Bundle();
                recordBundle.putString(ConstantManager.CI_PLUS_COMMAND, ConstantManager.VALUE_CI_PLUS_COMMAND_DO_PVR_LIMITED);
                notifySessionEvent(ConstantManager.ACTION_CI_PLUS_INFO, recordBundle);
            }
        };

        protected void dump(FileDescriptor fd, PrintWriter writer, String[] args) {
            final IndentingPrintWriter pw = new IndentingPrintWriter(writer, "  ");
            pw.increaseIndent();
            pw.println("recordingUri:" + mRecordedProgramUri);
            pw.println("startRecord       TimeMillis:" + startRecordTimeMillis);
            pw.decreaseIndent();
        }

        private void initDvrRecordTuner(Context context) {
            if (FeatureUtil.getFeatureSupportTunerFramework()) {
                Log.i(TAG, "initDvrRecordTuner");
                Tuner tuner = new Tuner(context, null, PRIORITY_HINT_USE_CASE_TYPE_RECORD);
                mRecordTunerAdapter = new TunerAdapter(tuner, TunerAdapter.TUNER_TYPE_DVR_RECORD);
            }
        }

        private void releaseDvrRecordTuner() {
            if (FeatureUtil.getFeatureSupportTunerFramework()) {
                Log.i(TAG, "releaseDvrRecordTuner");
                if (null != mRecordTunerAdapter) {
                    mRecordTunerAdapter.release();
                    mRecordTunerAdapter = null;
                    //background record finish need release frontend resource if not have live play
                    if (null == getMainTunerSession()) {
                        Log.i(TAG, "MainTuner : " + mMainTuner);
                        if (null != mMainTuner) {
                            mMainTuner.release();
                            mMainTuner = null;
                        }
                    }
                }
            }
        }
    }

    public class DtvkitPipTvSession extends DtvkitTvInputSession {

        DtvkitPipTvSession(DtvkitTvInput service, String inputId, String sessionId) {
            super(service, sessionId, true);
        }

        DtvkitPipTvSession(DtvkitTvInput service, String inputId) {
            super(service, inputId, true);
        }

        @Override
        public boolean onSetSurface(Surface surface) {
            if (mPipTvInputInfo == null) {
                Log.e(TAG, "resource not ready!");
                return false;
            }
            if (surface != null) {
                acquireTvHardware();
            } else {
                if (!hasAnotherSession(this)) {
                    onFinishAsync(false, false);
                    if (mPipHardware != null) {
                        mPipHardware.setSurface(null, null);
                    }
                    releaseTvHardware();
                }
            }
            return super.onSetSurface(surface);
        }

        @MainThread
        protected void acquireTvHardware() {
            if (mPipHardware != null) {
                return;
            }
            Hardware hardware = mTvInputManager.acquireTvInputHardware(HARDWARE_PIP_DEVICE_ID,
                    mPipTvInputInfo, mHardwareCallback);
            if (hardware == null) {
                Log.e(TAG, "Failed to acquire TvHardware:" + HARDWARE_PIP_DEVICE_ID);
            } else {
                hardware.setStreamVolume(1.0f);
            }
            mPipHardware = hardware;
        }

        @MainThread
        protected void releaseTvHardware() {
            super.releaseTvHardware();
            if (mPipHardware != null) {
                mTvInputManager.releaseTvInputHardware(HARDWARE_PIP_DEVICE_ID, mPipHardware);
                mPipHardware = null;
            }
        }

        @Override
        protected void preFirstTune() {
            super.preFirstTune();
            setSurfaceTunnelId(INDEX_FOR_PIP, 2);
        }

        @Override
        public boolean readyToPlay() {
            if (mSurface != null && mPipHardware != null && mPipStreamConfig != null && mCanPlay) {
                return true;
            }
            Log.d(TAG, "Surface:" + mSurface + ", PipHardware:" + mPipHardware
                + ", PipStreamConfig:" + mPipStreamConfig +", ready:" + mCanPlay);
            return false;
        }

        @Override
        protected boolean doTune(Channel oldChannel, Channel newChannel, Uri channelUri,
                                 String dvbUri, boolean mhegTune) {
            onFinish(false, false);
            // MUST double check
            if (!isSessionAvailable()) {
                Log.e(TAG, "Abort tune because session is releasing...");
                return false;
            }
            DtvkitGlueClient.getInstance().registerSignalHandler(mHandler, INDEX_FOR_PIP);
            mTunedChannel = newChannel; // before play
            boolean playResult = playerPlay(INDEX_FOR_PIP, dvbUri, mAudioADAutoStart,
                    true, 0, "", "").equals("ok");
            if (!playResult) {
                mTunedChannel = null;
            }
            return playResult;
        }

        @Override
        protected void onFinish(boolean noStopATv, boolean ignoreFcc) {
            mParameterManager.prepareParametersForLockStatus(1);
            playerPipStop();
        }
    }

    public class DtvkitMainTvSession extends DtvkitTvInputSession {
        private Uri mFccPreviousBufferUri = null;
        private Uri mFccNextBufferUri = null;
        private boolean isDvrSession = false;

        DtvkitMainTvSession(DtvkitTvInput service, String inputId, String sessionId) {
            super(service, inputId, sessionId, false);
            init();
        }

        DtvkitMainTvSession(DtvkitTvInput service, String inputId) {
            super(service, inputId, false);
            init();
        }

        private void init() {
            setOverlayViewEnabled(true);
            if (hasAnotherSession(this)) {
                DtvkitTvInputSession oldSession = getMainTunerSession();
                // As early as possible to stop oldSession.
                // bugfix : from launcher to livetv, livetv splash launcher video once.
                if (oldSession != null && oldSession.isTuned()) {
                    Log.e(TAG, "stop old session!");
                    oldSession.onFinish(false, false);
                }
            }
        }

        public void setFccBufferUri(Uri previous, Uri next) {
            mFccPreviousBufferUri = previous;
            mFccNextBufferUri = next;
        }

        public List<Uri> getFccBufferUri() {
            List<Uri> uriList = new ArrayList<>();
            uriList.add(mFccPreviousBufferUri);
            uriList.add(mFccNextBufferUri);
            return uriList;
        }

        @MainThread
        protected void acquireTvHardware() {
            if (mMainHardware != null) {
                return;
            }
            Hardware hardware = mTvInputManager.acquireTvInputHardware(getHardwareId(mTvInputInfo),
                    mTvInputInfo, mHardwareCallback);
            if (hardware == null) {
                Log.e(TAG, "Failed to acquire TvHardware:" + getHardwareId(mTvInputInfo));
            } else {
                hardware.setStreamVolume(1.0f);
            }
            mMainHardware = hardware;
        }

        @MainThread
        protected void releaseTvHardware() {
            super.releaseTvHardware();
            Hardware hardware = mMainHardware;
            mMainHardware = null;
            if (hardware != null) {
                mTvInputManager.releaseTvInputHardware(getHardwareId(mTvInputInfo), hardware);
            }
        }

        @Override
        protected void preFirstTune() {
            super.preFirstTune();
            setSurfaceTunnelId(INDEX_FOR_MAIN, 1);
            int aspect_mode = PQFeatureCompat.getInstance(mContext).getDisplayMode(SystemControlManager.SourceInput.DTV.toInt());
            setTVAspectMode(aspect_mode == DISPLAY_MODE_NORMAL ? ASPECT_MODE_AUTO : ASPECT_MODE_CUSTOM);
            int subFlg = getSubtitleFlag();
            DtvkitGlueClient.getInstance().destroySubtitleCtl();
            DtvkitGlueClient.getInstance().attachSubtitleCtl(subFlg & 0xFF);
        }

        @Override
        public boolean onSetSurface(Surface surface) {
            Log.d(TAG, "onSetSurface surface : " + surface);

            if (mTvInputInfo == null) {
                Log.e(TAG, "resource not ready!");
                return false;
            }
            if (surface != null) {
                DroidAudioManager.getInstance(getApplication()).setTvSourceType(DroidAudioManager.AUDIO_OUTPUT_DELAY_SOURCE_DTV);
                acquireTvHardware();
            } else {
                if (!FeatureUtil.getFeatureSupportTunerFramework()) {
                    if (!hasAnotherSession(this)) {
                        if (mMainHardware != null) {
                            onFinishAsync(false, false); // can't block setSurface here!
                            mMainHardware.setSurface(null, null);
                        }
                        releaseTvHardware();
                    }
                } else {
                    mCanPlay = false;
                }
                writeSysFs("/sys/class/input_filter/filter_mode", "0");
                MediaPlayerUtil.getInstance(getApplicationContext()).destroy();
            }
            return super.onSetSurface(surface);
        }

        @Override
        public void onTimeShiftPlay(Uri uri) {
            isDvrSession = true;
            super.onTimeShiftPlay(uri);
        }

        @Override
        public boolean readyToPlay() {
            if (mSurface != null && mMainHardware != null && mMainStreamConfig != null && mCanPlay) {
                return true;
            }
            Log.d(TAG, "Surface:" + mSurface + ", MainHardware:" + mMainHardware
                + ", MainStreamConfig:" + Arrays.toString(mMainStreamConfig) + ", ready:" + mCanPlay);
            return false;
        }

        @Override
        public boolean onTune(Uri channelUri, Bundle params) {
            Trace.beginSection("DtvkitMainTvSession#onTune");
            try {
                if (isDvrSession) {
                    Log.e(TAG, "onTune isDvrSession, ignore");
                    return false;
                }
                if (params != null) {
                    String previous = params.getString("previous_buffer_uri");
                    String next = params.getString("next_buffer_uri");
                    Log.d(TAG, "test onTune previous = " + previous
                            + ", channelUri = " + channelUri
                            + ", next = " + next);
                    if (FeatureUtil.getFeatureSupportFcc()) {
                        Uri p = previous != null ? Uri.parse(previous) : null;
                        Uri n = next != null ? Uri.parse(next) : null;
                        setFccBufferUri(p, n);
                    }
                }
                return super.onTune(channelUri, params);
            } finally {
                Trace.endSection();
            }
        }

        @Override
        protected boolean doTune(Channel oldChannel, Channel newChannel, Uri channelUri,
                                 String dvbUri, boolean mhegTune) {
            Trace.beginSection("DtvkitMainTvSession#doTune");
            try {
                return doTuneInternal(oldChannel, newChannel, channelUri, dvbUri, mhegTune);
            } finally {
                Trace.endSection();
            }
        }

        private boolean doTuneInternal(Channel oldChannel, Channel newChannel, Uri channelUri,
                                 String dvbUri, boolean mhegTune) {
            if (newChannel != null) {
                String previousCiNumber = null;
                String previousCiProfileVersion = null;
                String previousProfileName = null;
                if (oldChannel != null) {
                    previousCiNumber = TvContractUtils.getStringFromChannelInternalProviderData(
                            oldChannel, Channel.KEY_CHANNEL_CI_NUMBER, null);
                    previousProfileName = TvContractUtils.getStringFromChannelInternalProviderData(
                            oldChannel, Channel.KEY_CHANNEL_PROFILE, null);
                    previousCiProfileVersion = TvContractUtils.getStringFromChannelInternalProviderData(
                            oldChannel, Channel.KEY_CHANNEL_CI_PROFILE_VERSION, null);
                }
                String ciNumber = TvContractUtils.getStringFromChannelInternalProviderData(
                        newChannel, Channel.KEY_CHANNEL_CI_NUMBER, null);
                String profileName = TvContractUtils.getStringFromChannelInternalProviderData(
                        newChannel, Channel.KEY_CHANNEL_PROFILE, null);
                String ciProfileVersion = TvContractUtils.getStringFromChannelInternalProviderData(
                        newChannel, Channel.KEY_CHANNEL_CI_PROFILE_VERSION, null);
                if (!TextUtils.equals(previousCiNumber, ciNumber)) {
                    Log.i(TAG, "onTuneByHandlerThreadHandle ci changed = " + ciNumber
                            + "(" + (ciNumber == null ? "not ci channel" : "ci channel)"));
                    if ("v2".equalsIgnoreCase(previousCiProfileVersion)) {
                        playerNotifyCiProfileEvent("leave", previousCiNumber, previousProfileName, "v2");
                    }
                    if ("v2".equalsIgnoreCase(ciProfileVersion)) {
                        playerNotifyCiProfileEvent("enter", ciNumber, profileName, "v2");
                    }
                } else {
                    Log.i(TAG, "onTuneByHandlerThreadHandle ci ("
                            + (ciNumber == null ? "not ci channel" : "same ciNumber") + ")");
                }
            }
            // MUST double check
            if (!readyToPlay()) {
                Log.e(TAG, "Abort tune because session is releasing...");
                return false;
            }
            if (mhegTune) {
                notifyChannelRetuned(channelUri);
                //mhegSuspend();
                //if (mhegGetNextTuneInfo(dvbUri) == 0) {
                //    notifyChannelRetuned(channelUri);
                //}
            }
            mParameterManager.prepareParametersForLockStatus(0);
            if (null != mGingaManager) {
                mGingaManager.gingaServiceUnTuned(oldChannel, newChannel);
            }
            boolean mainMuteStatus = !FeatureUtil.getFeatureSupportFcc(); //Except for FCC, the Mute status of other scenes is controlled by LiveTV
            onFinish(Channel.isATV(newChannel), FeatureUtil.getFeatureSupportFcc() && !getFccBufferUri().isEmpty());
            userDataStatus(false);

            // start tune flow
            String previousUriStr = getChannelInternalDvbUriForFcc(mFccPreviousBufferUri);
            String nextUriStr = getChannelInternalDvbUriForFcc(mFccNextBufferUri);

            DtvkitGlueClient.getInstance().registerSignalHandler(mHandler);
            boolean OpappInstallState = false;
            if (mHbbTvManager != null) {
                mHbbTvManager.setTuneChannelUri(channelUri);
                OpappInstallState = mHbbTvManager.getOpappInstallState();
            }
            mTunedChannel = newChannel; // before play
            boolean playResult = false;
            Log.d(TAG, "onTuneByHandlerThreadHandle dvbUri = " + dvbUri + " channelUri = " + channelUri + " OpappInstallState = " +
                OpappInstallState);

            if (null == dvbUri && channelUri != null) {
                if (FeatureUtil.getSupportTvInterActiveViewFramework()) {
                       sendTisToTiasCommand("play_ip_channel");
                        playResult = true;
                } else {
                    if (!OpappInstallState) {
                        clearPlayIpAppMessage();
                        String AppLinkIntentUri = "";
                        try {
                            InternalProviderData provider = newChannel.getInternalProviderData();
                            if (provider != null && provider.get("linkedAppUrl") != null) {
                                AppLinkIntentUri = (String)provider.get("linkedAppUrl");
                                Log.d(TAG, "Do Ip Channel Tune : " + AppLinkIntentUri);
                            }
                        } catch (InternalProviderData.ParseException e) {
                            Log.e(TAG, "Unable to get info for channel " + newChannel.toString() + ", " + e.getMessage());
                        }
                        //Ip channel load url
                        if (null != mHbbTvManager) {
                            if (!mHbbtvInited) {
                                Bundle data = new Bundle();// channelUri, url
                                data.putParcelable("channelUri", channelUri);
                                data.putString("AppLinkIntentUri", AppLinkIntentUri);
                                sendPlayIpAppMessage(data, 2000);
                            }
                            mHbbTvManager.playIpChannel(channelUri, AppLinkIntentUri);
                            playResult = true;
                        } else {
                            Log.d(TAG, "Do Ip Channel Tune error, hbbtv not init");
                            }
                    } else {
                        playResult = true;
                    }

                }


            } else {
                if (!isPipSession() && Channel.isATV(oldChannel) != Channel.isATV(newChannel)) {
                    // when ATV/DTV change, relese audio_patch first
                    if (Channel.isATV(newChannel)) {
                        Log.d(TAG, "init atv play status");
                        atvPlayerStop();
                    }
                    // affect atv to dtv blue func
                    //mMainHardware.setSurface(null, null);
                    if (Channel.isATV(newChannel)) {
                        Log.d(TAG, "result=" + mMainHardware.setSurface(mSurface, mMainStreamConfig[1]));
                    } else if (!FeatureUtil.getFeatureSupportTunerFramework()) {
                        Log.d(TAG, "result=" + mMainHardware.setSurface(mSurface, mMainStreamConfig[0]));
                    } else {
                        // ATF dtv play needs release audio_patch created by ATV play
                    }
                }
                if (!isPipSession() && Channel.isATV(oldChannel) != Channel.isATV(newChannel)) {
                    PQFeatureCompat.getInstance(mContext).setCurrentSourceInfo(
                            Channel.isATV(newChannel) ? SystemControlManager.SourceInput.TV : SystemControlManager.SourceInput.DTV, 0, 0);
                }
                if (Channel.isATV(newChannel)) {
                    InternalProviderData internalProviderData = newChannel.getInternalProviderData();
                    String uniqueStr = TvContractUtils.getUniqueStrForChannel(internalProviderData, newChannel.getType(),
                            newChannel.getOriginalNetworkId(), newChannel.getTransportStreamId(), newChannel.getServiceId(),
                            newChannel.getScrambled());
                    int channelOutMode = TvContractUtils.getAtvAudioOutModePrefs(getApplicationContext(), uniqueStr);
                    playResult = playerPlay_ATV(newChannel, channelOutMode);
                } else {
                    playResult = playerPlay(INDEX_FOR_MAIN, dvbUri, mAudioADAutoStart,
                            mainMuteStatus, 0, previousUriStr, nextUriStr).equals("ok");
                }
            }
            mParameterManager.saveChannelIdForSource(newChannel.getId());
            if (getMainHandle() != null) {
                getMainHandle().removeMessages(MSG_INIT_HBBTV_RESOURCE);
            }
            //// hbbtv init at first tune
            if (!mSessionHbbtvInited && DtvkitHelper.getDtvSystem() == DtvkitHelper.DTV_SYS_DVB) {
                if (mContext.getSystemService(UserManager.class).isUserUnlocked()) {
                    Log.d(TAG,"do tune User unlocked, deferring HbbTV init until notifyVideoAvailable");
                } else {
                    Log.d(TAG, "User is locked, register USER_UNLOCKED receiver to delay HbbTV init");
                    registerUserUnlockedReceiver(channelUri);
                }
            }
            if (playResult) {
                userDataStatus(true);
                if (null != mGingaManager) {
                    mGingaManager.gingaServiceTuned(mTunedChannel);
                }
            } else {
                mTunedChannel = null;
                if (mHbbTvManager != null) {
                    mHbbTvManager.setTuneChannelUri(null);
                }
                if (mDataManager.getIntParameters(DroidLogicTvUtils.TV_SEARCHING_STATE) != 0) {
                    //Channel switching will fail during background search
                    Log.i(TAG, "onTuneByHandlerThreadHandle : isBackGroundSearching");
                    Bundle event = new Bundle();
                    notifySessionEvent(ConstantManager.EVENT_PLAY_FAILED, event);
                }
            }
            return playResult;
        }

        @Override
        protected void onFinish(boolean noStopATv, boolean ignoreFcc) {
            Log.i(TAG, "onFinish noStopATv:" + noStopATv + ", ignoreFcc:" + ignoreFcc);
            if (noStopATv && Channel.isATV(mTunedChannel)) {
                Log.d(TAG, "onFinish No need to stop!");
            } else if (Channel.isATV(mTunedChannel)) {
                atvPlayerStop();
            } else {
                stopTimeshiftIfNeeded();
                if (!ignoreFcc) {
                    playerStop();
                }
                playerSetSubtitlesOn(false);
                playerSetTeletextOn(false, -1);
            }
        }
    }

    public abstract class DtvkitTvInputSession extends Session {
        protected final String TAG = getClass().getSimpleName() + "@" + mDtvkitTvInputSessionCount;

        protected static final int HBBTV_INIT_DELAY_MS = 5000;
        protected static final int HBBTV_INIT_DELAY_AFTER_VIDEO_AVAILABLE_MS = 1000;

        protected String mInputId = null;
        protected TvInputInfo mTvInputInfo = null;
        protected Hardware mMainHardware;
        protected Channel mTunedChannel = null;
        protected Channel mBakChannel = null;
        protected final Context mContext;
        private boolean mCaptionEnabled = false; // control subtitle view
        private List<TvTrackInfo> mTunedTracks = new ArrayList<>();
        private Uri recordProgramUri = null;
        private long originalStartPosition = TvInputManager.TIME_SHIFT_INVALID_TIME;
        private long startPosition = TvInputManager.TIME_SHIFT_INVALID_TIME;
        private long currentPosition = TvInputManager.TIME_SHIFT_INVALID_TIME;
        private volatile long mLastSeekPositionMs = 0;
        private volatile long mLastSeekRealtimeMs = 0;
        // Workaround: position may be inaccurate right after seek.
        // Use last seek target within this stabilization window.
        private int mSeekStabilizationDurationMs = 1000;
        private float playSpeed = 0;
        private PlayerState playerState = PlayerState.STOPPED;
        private AvailableState timeshiftAvailable = new AvailableState();
        private int timeshiftBufferSizeMins = 60;
        private int timeshiftBufferSizeMBs = 0;
        private int timeshiftStartMode = 1; // auto or pause

        protected DtvkitOverlayView mView = null;
        protected boolean mSessionHbbtvInited = false;
        private BroadcastReceiver mUserUnlockedReceiver = null;
        private final Object mUserUnlockedReceiverLock = new Object();

        private boolean mTeleTextMixNormal = true;

        private boolean mTimeShiftInited = false;
        private boolean mResourceOwnedByBr = true;
        private int mBroadcastDisplayMode = -1;

        private final long mCurrentSessionIndex;
        private HandlerThread mLivingHandlerThread = null;
        private Handler mHandlerThreadHandle = null;
        private Handler mMainHandle = null;

        private volatile SessionState mSessionState = SessionState.NONE;
        private boolean mIsPip;
        protected TvStreamConfig[] mMainStreamConfig = null;
        protected TvStreamConfig mPipStreamConfig = null;

        protected Surface mSurface;
        protected boolean mCanPlay = false;

        private int mWinWidth = 0;
        private int mWinHeight = 0;

        private DtvkitTvInput outService;
        private Uri mPendingTuneUri = null;

        private CaptioningManager mCaptioningManager = null;
        private final DroidAudioManager mDroidAudioManager;
        private AudioManager mAudioManager;
        private int mCurrentAudioTrackId = -1;
        private ProviderSync mProviderSync = null;
        private long mLastTuneTime = 0;
        private boolean mIsTeletextStarted = false;
        private boolean mIsMhepAppStarted = false;
        private AlertDialog mProDialog;
        private AtscEasHandler mEasHandler = null;
        private boolean hasTunedToBarkerChannel = false;
        private Channel mPreviousChannel = null;
        private boolean mNeedReTuneSubtitle = true;
        private String mCurrentBiAppUrl = null;
        private String mCurrentAppPrivateAction = null;

        private final TuneInfo mTuneInfo = new TuneInfo();
        private final class TuneInfo {
            public boolean update = false;
            public boolean isDTv = true;
            public int frequency = 0;
            public String dvbUri = "";
        }
        protected TunerAdapter mPipTunerAdapter = null;
        protected TunerAdapter mDvrTimeShiftRecordTuner = null;
        protected TunerAdapter mDvrPlaybackTuner = null;
        protected TunerAdapter mTunerAdapterFCCNext = null;
        protected TunerAdapter mTunerAdapterFCCPrev = null;

        protected TIASRequestManager mTIASRequestManager = null;
        private volatile boolean mTiasNotificationEnabled = false;

        private final class AvailableState {
            AvailableState() {
                state = State.NO;
            }

            public void setYes() {
                setYes(false);
            }

            public void setNo() {
                setNo(false);
            }

            public void setYes(boolean force) {
                set(State.YES, force);
            }

            public void setNo(boolean force) {
                set(State.NO, force);
            }

            public void disable() {
                set(State.DISABLED, true);
            }

            public boolean isAvailable() {
                return state == State.YES;
            }

            public String toString() {
                return state == State.NO ? "no" : (state == State.YES ? "yes" : "disabled");
            }

            private void set(State stat, boolean force) {
                if (force || state != State.DISABLED)
                    state = stat;
            }

            private State state;
        }

        DtvkitTvInputSession(DtvkitTvInput service, String inputId, String sessionId, boolean isPip) {
            this(service, inputId, isPip);
            initLiveTuner(service, sessionId, isPip);
        }

        DtvkitTvInputSession(DtvkitTvInput service, String inputId, boolean isPip) {
            super(service.getApplicationContext());
            mContext = service.getApplicationContext();
            mInputId = inputId;
            mTvInputInfo = mTvInputManager.getTvInputInfo(inputId);
            outService = service;
            mIsPip = isPip;
            mCurrentSessionIndex = mDtvkitTvInputSessionCount++;
            Log.i(TAG, "created " + this);
            mDroidAudioManager = DroidAudioManager.getInstance(getApplicationContext());
            mCaptioningManager =
                    (CaptioningManager) outService.getSystemService(Context.CAPTIONING_SERVICE);
            mAudioManager = outService.getSystemService(AudioManager.class);
            mAudioManager.setParameters("hal_param_dtv_tuner_type=" + getCurrentDvbSource());
            mAudioManager.setParameters("hal_param_dtv_country_name=" + ParameterManager.getCurrentCountryIso3Name());
            initWorkThread();
            if (!mIsPip) {
                mProviderSync = new ProviderSync();
                mProviderSync.run(new FvpChannelEnhancedInfoSync(outService, FvpChannelEnhancedInfoSync.FVP_SYNC_ALL_INFO, mInputId));
            }
            if ((DtvkitHelper.getDtvSystem() == DtvkitHelper.DTV_SYS_ATSC) && !mIsPip) {
                mEasHandler = new AtscEasHandler(mHandlerThreadHandle);
                Settings.Global.putInt(getContentResolver(), "tv_eas_state", 0);
                AtscEasHandler.AtscEasCallback easCallback = new AtscEasHandler.AtscEasCallback() {
                    @Override
                    public void onEasState(boolean state, Uri uri, String text) {
                        super.onEasState(state, uri, text);
                        Bundle bundle = new Bundle();
                        Settings.Global.putInt(getContentResolver(), "tv_eas_state", state ? 1:0);
                        bundle.putInt(AtscEasHandler.SIG_INFO_EAS_STATUS, state ? 1: 0);
                        bundle.putString("eas_text", text);
                        notifySessionEvent(AtscEasHandler.SIG_INFO_EAS_EVENT, bundle);
                        if (mHandlerThreadHandle != null) {
                            mHandlerThreadHandle.obtainMessage(
                                    MSG_ON_TUNE, 0, 0, uri).sendToTarget();
                        }
                    }

                    @Override
                    public void onUpdateEasText(String text) {
                        super.onUpdateEasText(text);
                        runOnMainThread(()-> {
                            if (mView != null) {
                                mView.updateEasText(text);
                            }
                        });
                    }
                };
                mEasHandler.setCallback(easCallback);
            }
        }

        public boolean isPipSession() {
            return mIsPip;
        }

        public boolean isTuned() {
            return mSessionState == SessionState.TUNED;
        }

        public boolean isSessionAvailable() {
            return mSessionState == SessionState.NONE
                    || mSessionState == SessionState.TUNED;
        }

        private void initTimeShift() {
            if (!mTimeShiftInited && !mIsPip) {
                mTimeShiftInited = true;
                numActiveRecordings = recordingGetNumActiveRecordings();
                Log.i(TAG, "numActiveRecordings: " + numActiveRecordings);

                if (numRecorders == 0) {
                    updateRecorderNumber();
                }
                updateTunerNumber(mTvInputInfo);
                if (numActiveRecordings < numRecorders) {
                    timeshiftAvailable.setYes(true);
                } else {
                    timeshiftAvailable.setNo(true);
                }

                playerSetTimeshiftBufferSize(getTimeshiftBufferSizeMins(), getTimeshiftBufferSizeMBs());
            }
        }

        protected final HardwareCallback mHardwareCallback = new HardwareCallback() {
            final int STREAM_ID_NORMAL = 1;
            final int STREAM_ID_PIP    = 3;
            int streamId = 1;

            @Override
            public void onReleased() {
                runOnMainThread(() -> {
                    if (streamId == STREAM_ID_NORMAL) {
                        mMainStreamConfig = null;
                        Log.d(TAG, "MainHardware onReleased");
                    }
                    if (streamId == STREAM_ID_PIP) {
                        mPipStreamConfig = null;
                        Log.d(TAG, "PipHardware onReleased");
                    }
                });
            }

            @Override
            public void onStreamConfigChanged(TvStreamConfig[] configs) {
                if (configs == null || configs.length == 0) {
                    Log.w(TAG, "onStreamConfigChanged null");
                    return;
                }
                runOnMainThread(() -> {
                    Log.d(TAG, "onStreamConfigChanged configs : " + Arrays.toString(configs));
                    streamId = configs[0].getStreamId();
                    if (streamId == STREAM_ID_NORMAL) {
                        mMainStreamConfig = configs;
                        Message msg =  mMainHandle.obtainMessage(MSG_SET_SURFACE);
                        msg.arg1 = INDEX_FOR_MAIN;
                        mMainHandle.sendMessage(msg);
                    } else if (streamId == STREAM_ID_PIP) {
                        mPipStreamConfig = configs[0];
                        Message msg =  mMainHandle.obtainMessage(MSG_SET_SURFACE);
                        msg.arg1 = INDEX_FOR_PIP;
                        mMainHandle.sendMessage(msg);
                    } else {
                        Log.e(TAG, "onStreamConfigChanged, SHOULD NOT come here, streamId:" + streamId);
                    }
                });
            }
        };

        @Override
        public void onSetStreamVolume(float volume) {
            Log.i(TAG, "onSetStreamVolume " + volume);
//            int value = (int)(volume * 100);
            if (volume > 0.0f) {
                iAudioOutputId = mIsPip ? INDEX_FOR_PIP : INDEX_FOR_MAIN;
            }
            Message msg = mHandlerThreadHandle.obtainMessage(MSG_SET_STREAM_VOLUME);
            msg.arg1 = mIsPip ? INDEX_FOR_PIP : INDEX_FOR_MAIN;
            msg.obj = volume;
            mHandlerThreadHandle.sendMessage(msg);
        }

        private void setStreamVolume(int index, float volume) {
            if (!mTuneInfo.isDTv) {
                if (volume == 1.0f) {
                    mDroidAudioManager.openTvAudio(DroidAudioManager.SOURCE_TYPE_ATV);
                }
                try {
                    if (mMainHardware != null) {
                        mMainHardware.setStreamVolume(volume);
                    }
                } catch (IllegalStateException ignored) {}
            } else {
                if (volume == 0) {
                    playerSetMute(true, index);
                } else {
                    playerSetMute(false, index);
                    // set volume
                    if (FeatureUtil.getFeatureSupportTunerFramework()) {
                         if (mIsPip) {
                             playerSetPipVolume((int)(volume * 100));
                         } else {
                            playerSetMainAudioVolume((int)(volume * 100));
                         }
                    } else {
                        try {
                            if (mIsPip && mPipHardware != null) {
                                mPipHardware.setStreamVolume(volume);
                            } else if (mMainHardware != null) {
                                mMainHardware.setStreamVolume(volume);
                            }
                        } catch (IllegalStateException ignored) {}
                    }
                }
            }
        }

        @Override
        public void onSetMain(boolean isMain) {
            Log.d(TAG, "onSetMain, isMain: " + isMain);
        }

        @Override
        public View onCreateOverlayView() {
            if (mIsPip) {
                return null;
            }
            Log.d(TAG, "onCreateOverlayView");
            if (mView == null) {
                mView = new DtvkitOverlayView(outService, mMainHandle, checkEnableCC());
                mView.setSize(mWinWidth, mWinHeight);
            }
            mView.setOverlayTarget();
            mView.setOverlaySubtitleListener();
            mView.hideCcOverLay(); // hide default

            if (mHbbtvInited && ParameterManager.getCurrentCountryIso3Name().equals("gbr")) {
                initHbbtvResource();
            }
            //setWindowToken();
            mHandlerThreadHandle.sendEmptyMessage(MSG_GINGA_LAUNCH);
            return mView;
        }

        private void doDestroyOverlay() {
            if (mIsPip) {
                return;
            }
            if (mView != null) {
                mView.destroy();
            }
            mView = null;
        }

        private void setWindowToken() {
            int dvbSource = getCurrentDvbSource();
            if (ParameterManager.SIGNAL_ISDBT != dvbSource) {
                Log.d(TAG, "don't create GingaManager, because not ISDB source");
                return;
            }
            if ((false == FeatureUtil.getFeatureSupportGinga()) || (!PropSettingManager.getBoolean(GINGA_AUTH_FLAG, true))) {
                Log.d(TAG, "GINGA is disabled or GINGA_AUTH_FLAG is false, not launch ginga");
                return;
            }
            try {
                IBinder token = null;
                TvInputService.Session session = DtvkitTvInputSession.this;
                Class cls = session.getClass();
                Field filed = cls.getSuperclass().getSuperclass().getDeclaredField("mWindowToken");
                filed.setAccessible(true);
                token = (IBinder) filed.get(session);
                if (null != token) {
                    Rect frame = new Rect(0, 0, mWinWidth, mWinHeight);
                    launchGinga(mIsPip, this, token, frame);
                }
                Log.d(TAG, "setWindowToken " + token);
            } catch (Exception e) {
                Log.e(TAG, "setWindowToken failed:" + e.getMessage());
            }
        }

        @Override
        public boolean onSetSurface(Surface surface) {
            Log.i(TAG, "onSetSurface " + surface);

            setLiveTunerSurface(surface, mIsPip);
            if (false == mIsPip) {
                setFCCTunerSurface(surface);
            }

            mSurface = surface;
            if (surface != null && !surface.isValid()) {
                Log.d(TAG, "onSetSurface set invalid surface");
            } else if (surface != null) {
                Message msg =  mMainHandle.obtainMessage(MSG_SET_SURFACE);
                msg.arg1 = mIsPip ? INDEX_FOR_PIP : INDEX_FOR_MAIN;
                mMainHandle.sendMessage(msg);
            } else {
                if (!mIsPip && !hasAnotherSession(this)) {
                    PQFeatureCompat.getInstance(mContext).setDtvKitSourceEnable(false);
                    PQFeatureCompat.getInstance(mContext).setCurrentSourceInfo(SystemControlManager.SourceInput.MPEG, 0, 0);
                }
            }
            return true;
        }

        private void fillSurfaceWithFixColor() {
            Rect frame = null;
            if (mView != null) {
                frame = getViewFrameOnScreen(mView);
            }
            if (mSurface == null || frame == null) {
                Log.w(TAG, "skip fillSurfaceWithFixColor, surface: " + mSurface
                        + ", frame: " + frame);
                return;
            }

            boolean lockCanvas = false;
            Canvas canvas = null;
            try {
                canvas = mSurface.lockCanvas(frame);
                lockCanvas = true;
                if (canvas != null) {
                    int color = FeatureUtil.getFeatureSupportFillSurfaceColor();
                    Log.d(TAG, "fillSurfaceWithFixColor color = " + Integer.toHexString(color));
                    canvas.drawColor(color);
                }
            } catch (Exception e) {
                Log.e(TAG, "fillSurfaceWithFixColor Exception = " + e.getMessage());
            } finally {
                if (lockCanvas) {
                    mSurface.unlockCanvasAndPost(canvas);
                } else {
                    Log.w(TAG, "fillSurfaceWithFixColor fail to lock surface");
                }
            }
        }

        private Rect getViewFrameOnScreen(View view) {
            Rect frame = new Rect();
            view.getGlobalVisibleRect(frame);
            RectF frameF = new RectF(frame);
            view.getMatrix().mapRect(frameF);
            frameF.round(frame);
            return frame;
        }

        private void sendFillSurface() {
            if (mMainHandle != null) {
                mMainHandle.removeMessages(MSG_FILL_SURFACE);
                mMainHandle.sendEmptyMessage(MSG_FILL_SURFACE);
            }
        }

        @Override
        public void onSurfaceChanged(int format, int width, int height) {
            Log.i(TAG, "onSurfaceChanged format:" + format + ", "
                + "(w=" + width + ",h=" + height + ")");
        }

        @Override
        public void onOverlayViewSizeChanged(int width, int height) {
            Log.i(TAG, "onOverlayViewSizeChanged "
                    + "from (w=" + mWinWidth + ",h=" + mWinHeight + ") "
                    + "to (w=" + width + ",h=" + height + ").");
            if (mWinWidth == width && mWinHeight == height) {
                return;
            }
            mWinWidth = width;
            mWinHeight = height;
            if (FeatureUtil.isReferencePlusTv()) {
                if (mHandlerThreadHandle != null) {
                    mHandlerThreadHandle.removeMessages(MSG_CHECK_BAEKER_CHANNEL);
                    mHandlerThreadHandle.sendEmptyMessage(MSG_CHECK_BAEKER_CHANNEL);
                }
            }
            if (mView != null) {
                mView.setSize(width, height);
            }
        }

        @Override
        public boolean onTune(Uri channelUri, Bundle params) {
            if (params != null) {
                mDefaultAtvCc = params.getInt(CaptionTool.ATV_CC_TRACK_INDEX, mDefaultAtvCc);
                mDefaultDtvCc = params.getInt(CaptionTool.DTV_CC_TRACK_INDEX, mDefaultDtvCc);
            }
            if (params != null && params.getBoolean("from_ginga")) {
                if (params.getBoolean("cancel")) {
                    mHandlerThreadHandle.removeMessages(MSG_ON_TUNE);
                } else if (params.getBoolean("bSync")) {
                    onTuneByHandlerThreadHandle(channelUri, false);
                } else {
                    innerTune(channelUri);
                }
            } else if (readyToPlay()) {
                innerTune(channelUri);
            } else {
                mPendingTuneUri = channelUri;
                return false;
            }
            return true;
        }

        @Override
        public boolean onTune(Uri channelUri) {
            innerTune(channelUri);
            return true;
        }

        private void innerTune(Uri channelUri) {
            Trace.beginSection("DtvkitTvInputSession#innerTune");
            try {
                if (mHandlerThreadHandle != null) {
                    mHandlerThreadHandle.removeMessages(MSG_ON_TUNE);
                    Message mess = mHandlerThreadHandle.obtainMessage(MSG_ON_TUNE, 0, 0, channelUri);
                    mHandlerThreadHandle.sendMessage(mess);
                    Log.i(TAG, "onTune " + channelUri);
                }
                mIsTeletextStarted = false;
                mIsMhepAppStarted = false;
            } finally {
                Trace.endSection();
            }
        }


        public Handler getMainHandle() {
            return mMainHandle;
        }
/********************For TIAF Extend Method, not add Override*****************************/
        public void onSetInteractiveAppNotificationEnabled(boolean enabled) {
            int dvbSource = getCurrentDvbSource();
            AitInfo aitInfo;
            Log.i(TAG, "onSetInteractiveAppNotificationEnabled send AIT Update enabled : " + enabled + " dvbSource : " + dvbSource
                + " mTiasNotificationEnabled : " + mTiasNotificationEnabled);
            if (enabled != mTiasNotificationEnabled) {
                mTiasNotificationEnabled = enabled;
                if (enabled) {
                    if (ParameterManager.SIGNAL_ISDBT == dvbSource) {
                        aitInfo = new AitInfo(TvInteractiveAppServiceInfo.INTERACTIVE_APP_TYPE_GINGA, 0);
                        notifyAitInfoUpdated(aitInfo);
                    } else if ((ParameterManager.SIGNAL_QPSK == dvbSource) || (ParameterManager.SIGNAL_COFDM == dvbSource)
                        || (ParameterManager.SIGNAL_QAM == dvbSource)) {
                        aitInfo = new AitInfo(TvInteractiveAppServiceInfo.INTERACTIVE_APP_TYPE_HBBTV, 0);
                        notifyAitInfoUpdated(aitInfo);
                    } else {
                        //TBD ATSC3.0 AIT
                        Log.i(TAG, "this source not need ait info");
                    }
                } else {
                    //TBD:close AIT table check from PMT for HBBTV by Tuner Framework
                }
            }
        }

        public void onRequestBroadcastInfo(BroadcastInfoRequest request) {
            Log.i(TAG, "onRequestBroadcastInfo request : " + request.toString());
            if (null == mTIASRequestManager) {
                if (null != mMainTuner) {
                    mTIASRequestManager = new TIASRequestManager(outService, mMainTuner.getTuenr(), this);
                } else {
                    mTIASRequestManager = new TIASRequestManager(outService, null, this);
                }
            }
            mTIASRequestManager.request(request);

           //BroadcastInfoManagerHelp broadcastInfoManagerHelp = new BroadcastInfoManagerHelp(outService, null, this);
        }

        public void onRemoveBroadcastInfo(int requestId) {
            Log.i(TAG, "onRemoveBroadcastInfo request : " + requestId);
            if (null == mTIASRequestManager) {
                if (null != mMainTuner) {
                    mTIASRequestManager = new TIASRequestManager(outService, mMainTuner.getTuenr(), this);
                } else {
                    mTIASRequestManager = new TIASRequestManager(outService, null, this);
                }
                Log.i(TAG, "not receive broadcast request so not remove");
            } else {
                mTIASRequestManager.remove(requestId);
            }
        }

        public void onRequestAd(AdRequest request) {
            Log.i(TAG, "onRequestAd request : " + request);
            if (null == mTIASRequestManager) {
                if (null != mMainTuner) {
                    mTIASRequestManager = new TIASRequestManager(outService, mMainTuner.getTuenr(), this);
                } else {
                    mTIASRequestManager = new TIASRequestManager(outService, null, this);
                }
            }
            mTIASRequestManager.adRequest(request);
        }
/*************************************************/

        private void setResourceOwnedByBrCallback() {
            if (mHbbTvManager != null ) {
                HbbTvManagerWrapper.HbbTvResourceOwnedByBrCallBack hbbTvResourceOwnedByBrCallback = new HbbTvManagerWrapper.HbbTvResourceOwnedByBrCallBack() {
                    public void onResourceOwnedByBr(boolean resourceOwnedByBr) {
                        Log.d(TAG,"onResourceOwnedByBr and flag is " + resourceOwnedByBr);
                        if (resourceOwnedByBr != mResourceOwnedByBr) {
                            mResourceOwnedByBr = resourceOwnedByBr;
                            /*if (resourceOwnedByBr == true) {
                                if (mBroadcastDisplayMode >= 0) {
                                    PQFeatureCompat.getInstance(mContext).setDisplayMode(SystemControlManager.SourceInput.DTV.toInt(), SystemControlManager.Display_Mode.values()[mBroadcastDisplayMode], 1);
                                }
                            } else {
                                mBroadcastDisplayMode = mSystemControlManager.GetDisplayMode(SystemControlManager.SourceInput.DTV.toInt());
                                PQFeatureCompat.getInstance(mContext).setDisplayMode(SystemControlManager.SourceInput.DTV.toInt(), SystemControlManager.Display_Mode.DISPLAY_MODE_NORMAL, 1);
                            }*/
                        }
                    }
                };
                mHbbTvManager.registerHbbTvResourceOwnedByBrCallBack(hbbTvResourceOwnedByBrCallback);
            }
        }

        private void setHbbTvCallTisFunctionRealiseByCallBack() {
            if (mHbbTvManager != null ) {
                HbbTvManagerWrapper.HbbTvCallTisFunctionRealiseByCallBack hbbTvCallTisFunctionRealiseByCallBack = new HbbTvManagerWrapper.HbbTvCallTisFunctionRealiseByCallBack() {
                    public JSONObject functionRealise(JSONObject request) {
                        Log.d(TAG, "functionRealise request " + request.toString());
                        JSONObject result = new JSONObject();
                        if (request == null || !request.has("method")) {
                            Log.e(TAG, "request == null || request contain method");
                            return result;
                        }
                        try {
                            String method = request.getString("method");
                            switch (method) {
                                case "saveStringInParameterManager": {
                                        String key = request.getString("key");
                                        String value = request.getString("value");
                                        if (mParameterManager != null) {
                                            mParameterManager.saveStringParameters(key, value);
                                        }
                                        break;
                                    }
                                case "saveIntInParameterManager": {
                                        String key = request.getString("key");
                                        int value = request.getInt("value");
                                        if (mParameterManager != null) {
                                            mParameterManager.saveIntParameters(key, value);
                                        }
                                        break;
                                    }
                                case "getStringInParameterManager": {
                                        String key = request.getString("key");
                                        if (mParameterManager != null) {
                                            String data = mParameterManager.getStringParameters(key);
                                            result.put("data", data);
                                        }
                                        break;
                                    }
                                case "getIntInParameterManager": {
                                        String key = request.getString("key");
                                        if (mParameterManager != null) {
                                            int data = mParameterManager.getIntParameters(key);
                                            result.put("data", data);
                                        }
                                        break;
                                    }
                                case "getDataInAudioManager": {
                                        String key = request.getString("key");
                                        if (mAudioManager != null) {
                                            String data = mAudioManager.getParameters(key);
                                            result.put("data", data);
                                        }
                                        break;
                                    }
                                case "setDataInAudioManager": {
                                        String key   = request.getString("key");
                                        String value = request.getString("value");
                                        if (mAudioManager != null) {
                                            mAudioManager.setParameters(key+"="+value);
                                        }
                                        break;
                                    }
                                default: {
                                        Log.d(TAG, "functionRealise unknown method: " + method);
                                        break;
                                    }
                            }
                        } catch (Exception e) {
                            Log.e(TAG, "functionRealise Exception " + e.getMessage());
                        }
                        Log.d(TAG, "functionRealise result " + result.toString());
                        return result;
                    }
                };
                mHbbTvManager.registerHbbTvCallTisFunctionRealiseByCallBack(hbbTvCallTisFunctionRealiseByCallBack);
            }
        }

        private void setHbbTvUiSettingManagerByCallback() {
            if (mHbbTvManager != null) {
                HbbTvManagerWrapper.HbbTvUiSettingManagerByCallback HbbTvUiSettingManagerByCallback = new HbbTvManagerWrapper.HbbTvUiSettingManagerByCallback() {
                    public int getAudioMode() {
                        Log.d(TAG, "setHbbTvUiSettingManagerByCallback() Hbbtv getAudioMode");
                        int result = 0;
                        result = mDroidAudioManager.getDigitalAudioMode();
                        return result;
                    }
                };
                mHbbTvManager.registerHbbTvUiSettingManagerCallback(HbbTvUiSettingManagerByCallback);
            }
        }

        public void initHbbtvResource() {
            if (mIsPip) {
                return;
            }
            if (mHbbTvManager == null) {
                Log.w(TAG, "initHbbtvResource: mHbbTvManager is null; instantiating in background");
                createHbbTvManager();
            }
            if (mHbbTvManager != null && mView != null) {
                Log.d(TAG, "init HbbtvResource");
                try {
                    if (!mHbbtvInited && ParameterManager.getCurrentCountryIso3Name().equals("gbr")) {
                        mHbbTvManager.initBrowserResource(this, mInputId,outService.getApplicationContext());
                    } else {
                        Log.d(TAG,"no lifecycle solution or hbbtv has been init");
                    }

                    mHbbTvManager.setHbbTvManagerParams(this, mInputId,outService.getApplicationContext());
                    mHbbTvManager.initHbbTvResource();
                    mHbbTvManager.initBrowser();
                    setResourceOwnedByBrCallback();
                    setHbbTvCallTisFunctionRealiseByCallBack();
                    setHbbTvUiSettingManagerByCallback();
                    mView.addHbbTvView(mHbbTvManager);
                    if (mCurrentBiAppUrl != null) {
                        Log.d(TAG,"terminate Bi application");
                        mHbbTvManager.releaseHbbTvApplication(mCurrentBiAppUrl);
                    }
                    if (mCurrentAppPrivateAction != null && (mCurrentAppPrivateAction.equals("com.amazon.tv.opappmanager.OPEN_OPAPP") ||
                        mCurrentAppPrivateAction.equals("com.tv.opappmanager.OPEN_OPAPP"))) {
                        Log.d(TAG,"terminate Bi application Kill the app before entering the live");
                        mHbbTvManager.terminateBBCApplication();
                    }
                    HbbTvManagerWrapper.HbbTvApplicationStartCallBack hbbTvApplicationCallback = new HbbTvManagerWrapper.HbbTvApplicationStartCallBack() {
                        public void onHbbtvApplicationStart(boolean applicationStatus) {
                            Log.d(TAG,"onHbbtvApplicationStart");
                            Bundle request = new Bundle();
                            request.putString("isRunning", applicationStatus ? "true" : "false");
                            sendBundleToAppByTif(ConstantManager.ACTION_HBBTV_APPLICATION_RUNNING, request);
                            //work around for Amazon HBBTV
                            hbbtvBroadcastStatusNotify(applicationStatus);
                        }
                    };
                    mHbbTvManager.registerHbbtvApplicationStartCallBack(hbbTvApplicationCallback);
                } catch(Exception e) {
                    Log.d(TAG,"hbbtv init error" + e.getMessage());
                }
                Log.d(TAG,"init HbbTv resource end");
            }
        }

        @MainThread
        private void deInitHbbtvResource() {
            if (mIsPip) {
                return;
            }

            if (mHbbTvManager != null) {
                Log.d(TAG, "deInit HbbtvResource");
                mHbbTvManager.releaseHbbTvResource();
                if (!ParameterManager.getCurrentCountryIso3Name().equals("gbr")) {
                    mHbbtvInited = false;
                    mSessionHbbtvInited = false;
                    HbbTvManagerWrapper.resetInstance();
                    JarWrapperFactory.getInstance().releaseWrapper(HbbTvManagerWrapper.class);
                    DTvKitInputApp.setHbbTvManager(null);
                    mHbbTvManager = null;
                }
            }
        }

        protected void registerUserUnlockedReceiver(final Uri channelUri) {
            synchronized (mUserUnlockedReceiverLock) {
                if (mUserUnlockedReceiver != null) {
                    return;
                }
                mUserUnlockedReceiver = new BroadcastReceiver() {
                    @Override
                    public void onReceive(Context context, Intent intent) {
                        if (Intent.ACTION_USER_UNLOCKED.equals(intent.getAction())) {
                            Log.d(TAG, "User unlocked broadcast received, running HbbTV init on main thread");
                            unregisterUserUnlockedReceiver();
                            if (mMainHandle != null) {
                                Message hbbtvMsg = mMainHandle.obtainMessage(MSG_INIT_HBBTV_RESOURCE, channelUri);
                                mMainHandle.sendMessageDelayed(hbbtvMsg, HBBTV_INIT_DELAY_MS);
                            }
                        }
                    }
                };
                IntentFilter filter = new IntentFilter(Intent.ACTION_USER_UNLOCKED);
                mContext.registerReceiver(mUserUnlockedReceiver, filter, 4/*RECEIVER_NOT_EXPORTED*/);
            }
        }

        protected void unregisterUserUnlockedReceiver() {
            synchronized (mUserUnlockedReceiverLock) {
                if (mUserUnlockedReceiver != null) {
                    try {
                        mContext.unregisterReceiver(mUserUnlockedReceiver);
                    } catch (Exception e) {
                        Log.e(TAG, "Failed to unregister mUserUnlockedReceiver: " + e.getMessage());
                    }
                    mUserUnlockedReceiver = null;
                }
            }
        }

        boolean stopTimeshiftIfNeeded() {
            boolean ret = false;
            if (FeatureUtil.getFeatureSupportTimeshifting()) {
                if (timeshiftRecorderState != RecorderState.STOPPED) {
                    Log.i(TAG, "reset timeshiftState to STOPPED.");
                    ret = stopTimeshiftRecordingInSession(false);
                    if (ret) {
                        timeshiftRecorderState = RecorderState.STOPPED;
                    }
                }
                timeshiftAvailable.setYes(true);
                mIsTimeshiftingPlayed = false;
            }
            return ret;
        }

        protected void onTuneByHandlerThreadHandle(Uri channelUri, boolean mhegTune) {
            Trace.beginSection("DtvkitTvInputSession#onTuneByHandlerThreadHandle");
            try {
                onTuneByHandlerThreadHandleInternal(channelUri, mhegTune);
            } finally {
                Trace.endSection();
            }
        }

        private void onTuneByHandlerThreadHandleInternal(Uri channelUri, boolean mhegTune) {
            if (!isSessionAvailable()) {
                Log.e(TAG, "Abort tune because of mSessionState:" + mSessionState);
                return;
            }
            Uri updateChannelUri = channelUri;
            mSessionState = SessionState.TUNED;
            initTimeShift();
            Log.i(TAG, "onTuneByHandlerThreadHandle " + channelUri);

            if (mMainHandle != null) {
                mMainHandle.sendEmptyMessage(MSG_HIDE_BLOCKED_TEXT);
//                mMainHandle.sendEmptyMessage(MSG_SHOW_TUNING_IMAGE);
                mMainHandle.removeMessages(MSG_SET_TELETEXT_MIX_NORMAL);
                mMainHandle.sendEmptyMessage(MSG_SET_TELETEXT_MIX_NORMAL);
                mMainHandle.post(() -> { if (mView != null) mView.hideEWBSAlarmView(); });
                MediaPlayerUtil.getInstance(getApplicationContext()).destroy();
            }
            if (mHandlerThreadHandle != null) {
                mHandlerThreadHandle.removeMessages(MSG_DATA_SERVICE_EVENT);
            }
            Channel targetChannel = TvContractUtils.getChannel(mContentResolver, channelUri);
            if (FeatureUtil.isReferencePlusTv()) {
                resetCcIndex();
                if (ContentUris.parseId(channelUri) == -1) {
                    targetChannel = createDummyDTvChannel();
                }
            }
            if (channelUri == null) {
                targetChannel = createDummyATvChannel();
            } else if (2147483647 == ContentUris.parseId(channelUri)) {
                Log.d(TAG, "onTuneByHandlerThreadHandle for B-I");
                notifyTuned(channelUri); //For BI app start to need TV APP connect TIS session
                return;
            } else if (targetChannel == null) {
                int dvbSource = getCurrentDvbSource();
                Channel firstDbValidChannel = getFirstChannel(dvbSource);
                if (firstDbValidChannel == null) {
                    if (ParameterManager.SIGNAL_ISDBT == dvbSource
                        || ParameterManager.SIGNAL_ANALOG == dvbSource
                        || ParameterManager.SIGNAL_ATSC_T == dvbSource
                        || ParameterManager.SIGNAL_ATSC_C == dvbSource) {
                        if (FeatureUtil.isReferencePlusTv()) {
                            firstDbValidChannel = createDummyDTvChannel();
                        } else {
                            firstDbValidChannel = createDummyATvChannel();
                        }
                    } else {
                        //if no channel,stop play
                        onFinish(false, false);
                        Log.e(TAG, "error:no channel.");
                        sendBundleToAppByTif(ConstantManager.EVENT_NO_CHANNEL_FOUND, new Bundle());
                        if (mMainHandle != null) {
                            mMainHandle.removeMessages(MSG_EVENT_SHOW_HIDE_OVERLAY);
                            Message msg = mMainHandle.obtainMessage(MSG_EVENT_SHOW_HIDE_OVERLAY);
                            msg.arg1 = 1;
                            mMainHandle.sendMessageDelayed(msg, 100);
                        }
                        return;
                    }
                } else {
                    Log.i(TAG, "Cannot find " + channelUri
                            + ", tuneTo _ID = " + firstDbValidChannel.getId()
                            + " " + firstDbValidChannel.getDisplayName());
                    updateChannelUri = TvContract.buildChannelUri(firstDbValidChannel.getId());
                    notifyChannelRetuned(updateChannelUri);
                }
                targetChannel = firstDbValidChannel;
            }

            if (mTunedChannel != null && targetChannel.getId() == mTunedChannel.getId()) {
                long time = SystemClock.uptimeMillis();
                if (time - mLastTuneTime < 1000) {
                    Log.w(TAG, "duplicate tune, last tune is " + (time - mLastTuneTime) +  "ms ago, abort!");
                    return;
                }
            } else {
                mNeedReTuneSubtitle = true;
            }
            mLastTuneTime = SystemClock.uptimeMillis();
            Log.d(TAG, "onTuneByHandlerThreadHandle mLastTuneTime:" + mLastTuneTime);

            String dvbUri;
            boolean isVirtual = TvContractUtils.getBooleanFromChannelInternalProviderData(
                        targetChannel, Channel.KEY_CHANNEL_CI_VIRTUAL_CHANNEL, false);
            if (isVirtual) {
                Log.i(TAG, "onTuneByHandlerThreadHandle isVirtual = " + isVirtual
                        + ", getInternalProviderData = " + targetChannel.getInternalProviderData());
                dvbUri = "vc://" + TvContractUtils.getStringFromChannelInternalProviderData(
                        targetChannel, Channel.KEY_CHANNEL_CI_NUMBER, null);
            } else {
                dvbUri = getChannelInternalDvbUri(targetChannel);
            }
            Channel lastChannel = mTunedChannel;
            //mTunedChannel = targetChannel;
            if (!FeatureUtil.isReferencePlusTv() || (targetChannel != null && targetChannel.getId() != -1)) {
                mBakChannel = targetChannel;
                notifyVideoUnavailable(TvInputManager.VIDEO_UNAVAILABLE_REASON_TUNING);
            }

            if (isIpChannel(targetChannel)) {
                Log.d(TAG, "do IP channel tune");
                //for opapp channel tune need stop hbbtv
                if ((null != mHbbTvManager) && (mHbbTvManager.isHbbTvApplicationRunning())) {
                    mHbbTvManager.terminateApplication();
                }
                dvbUri = null;

                // pr lock needs to be restored for ip channel, otherwise app is hidden, see TV-204293
                if (mMainHandle != null) {
                    mMainHandle.removeMessages(MSG_EVENT_SHOW_HIDE_OVERLAY);
                    Message msg = mMainHandle.obtainMessage(MSG_EVENT_SHOW_HIDE_OVERLAY);
                    msg.arg1 = 1;
                    mMainHandle.sendMessageDelayed(msg, 0);
                }
            }

            //comment it as need add pip
            //writeSysFs("/sys/class/video/video_global_output", "0");
            mAudioADAutoStart = playerGetAudioDescriptionOn(iAudioOutputId);
            if (!FeatureUtil.getFeatureSupportTunerFramework()) {
                mDroidAudioManager.setAudioCmdParam(
                        DroidAudioManager.DROID_AUDIO_CMD_AD_SWITCH_ENABLE, mAudioADAutoStart ? 1 : 0, 0, 0);
            }
            mTuneInfo.isDTv = !Channel.isATV(targetChannel);
            mTuneInfo.dvbUri = dvbUri;
            boolean playResult = doTune(lastChannel, targetChannel, updateChannelUri, dvbUri, mhegTune);
            if (updateChannelUri == null && Channel.isATV(targetChannel)) {
                notifySessionEvent(ConstantManager.EVENT_TUNE_ATV_SNOW, null);
            }
            if (!isSessionAvailable()) {
                return;
            }
            if (!Channel.isATV(targetChannel)) {
                String curTypeFilter = EpgSyncJobService.getChannelTypeFilter();
                String targetType = targetChannel.getType();
                if (curTypeFilter == null) {
                    int dvbSource = getCurrentDvbSource();
                    curTypeFilter = TvContractUtils.dvbSourceToChannelTypeString(dvbSource);
                    EpgSyncJobService.setChannelTypeFilter(curTypeFilter);
                    Log.i(TAG, "Lazily initialized EpgSyncJobService channelTypeFilter to: " + curTypeFilter);
                }
                if (targetType != null && !targetType.contains(curTypeFilter)) {
                    int dvbSource = getCurrentDvbSource();
                    String dest = TvContractUtils.dvbSourceToChannelTypeString(dvbSource);
                    EpgSyncJobService.setChannelTypeFilter(dest);
                    Log.i(TAG, "setChannelTypeFilter from " + curTypeFilter + " to " + dest);
                }
            }
            if (!playResult) {
                notifyVideoUnavailable(TvInputManager.VIDEO_UNAVAILABLE_REASON_UNKNOWN);
                notifyTimeShiftStatusChanged(TvInputManager.TIME_SHIFT_STATUS_UNAVAILABLE);

                Log.e(TAG, "No play path available");
                Bundle event = new Bundle();
                event.putString(ConstantManager.KEY_INFO, "No play path available");
                notifySessionEvent(ConstantManager.EVENT_RESOURCE_BUSY, event);
            } else {
                notifyTuned(updateChannelUri);
                if (FeatureUtil.isReferencePlusTv()) {
                    updateTrackAndSelect(true); // update track in advance for cltv
                }
            }
            if (FeatureUtil.getFeatureSupportFillSurface()) {
                sendFillSurface();
            }
            Log.i(TAG, "onTuneByHandlerThreadHandle Done");
            return;
        }

        @Override
        public void onRelease() {
            Log.i(TAG, "onRelease");
            unregisterUserUnlockedReceiver();
            bKeyDisabled = false;
            if (!isSessionAvailable()) {
                Log.w(TAG, "Session is released!!!");
                return;
            }
            releaseTvHardware();
            if (null != mTIASRequestManager) {
                mTIASRequestManager.releaseResource();
            }

            mSessionState = SessionState.RELEASING;
            exitNumberSearch();
            doDestroyOverlay();
            if (!mTeleTextMixNormal) {
                mHandlerThreadHandle.sendEmptyMessage(MSG_SET_RECTANGLE);
            }
            mMainHandle.removeCallbacksAndMessages(null);
            if (!hasAnotherSession(this)) {
                deInitHbbtvResource();
                terminateGinga(false);
            }
            if (FeatureUtil.getFeatureSupportTunerFramework()) {
                if (mMainHardware != null) {
                    mMainHardware.setSurface(null, null);
                    releaseTvHardware();
                }
            }
            mHandlerThreadHandle.sendEmptyMessage(MSG_DO_RELEASE);
        }

        private void doRelease() {
            Log.i(TAG, "doRelease");
            DtvkitGlueClient.getInstance().unregisterSignalHandler(mHandler);
            if (!hasAnotherSession(this)) {
                onFinish(true, false);
            }

            releaseLiveTuner(mIsPip);
            releaseFCCTuner();
            releaseDvrPlaybackTuner();
            releaseDvrTimeshiftTuner();

            finalReleaseWorkThread();
            removeTunerSession(this);
            mSessionState = SessionState.RELEASED;
            if (null != mProviderSync) {
                mProviderSync.shutDown();
            }
            Log.i(TAG, "doRelease over");
        }

        protected abstract boolean doTune(Channel oldChannel, Channel newChannel,
                                          Uri channelUri, String dvbUri, boolean mhegTune);

        protected abstract void onFinish(boolean noStopATv, boolean ignoreFcc);
        @MainThread
        protected void onFinishAsync(final boolean noStopATv, final boolean ignoreFcc) {
            if (mHandlerThreadHandle != null) {
                mHandlerThreadHandle.removeMessages(MSG_ON_TUNE);
                mHandlerThreadHandle.post(() -> onFinish(noStopATv, ignoreFcc));
            }
        }

        protected abstract boolean readyToPlay();

        @MainThread
        protected void acquireTvHardware() {}

        @MainThread
        protected void releaseTvHardware() {
            mCanPlay = false;
        }

        protected void preFirstTune() {
            Log.d(TAG, "preFirstTune");
        }

        protected void tunePendingIfNeeded() {
            if (mPendingTuneUri != null) {
                Log.d(TAG, "tunePending " + mPendingTuneUri);
                Uri uri = mPendingTuneUri;
                if (TvContract.isRecordedProgramUri(mPendingTuneUri)) {
                    mHandlerThreadHandle.removeMessages(MSG_TIMESHIFT_PLAY);
                    Message mess = mHandlerThreadHandle.obtainMessage(MSG_TIMESHIFT_PLAY, 0, 0, uri);
                    boolean info = mHandlerThreadHandle.sendMessageDelayed(mess, 0);
                } else {
                    onTune(uri);
                }
                mPendingTuneUri = null;
            }
        }

        private synchronized void finalReleaseWorkThread() {
            Log.d(TAG, "finalReleaseWorkThread");
            if (mHandlerThreadHandle != null) {
                mHandlerThreadHandle.removeCallbacksAndMessages(null);
            }
            //don't set it to none
            //mMainHandle = null;
            //mHandlerThreadHandle = null;
            if (mLivingHandlerThread != null) {
                mLivingHandlerThread.quitSafely();
                mLivingHandlerThread = null;
            }
        }

        private Channel createDummyDTvChannel() {
            InternalProviderData data = new InternalProviderData();
            return new Channel.Builder()
                    .setType(TvContract.Channels.TYPE_ATSC_T)
                    .setDisplayNumber("0")
                    .setServiceType(TvContract.Channels.SERVICE_TYPE_AUDIO_VIDEO)
                    .setOriginalNetworkId(0)
                    .setTransportStreamId(0)
                    .setServiceId(0)
                    .setInternalProviderData(data)
                    .setLocked(0)
                    .setChannelAntennaType(0)
                    .build();
        }

        private Channel createDummyATvChannel() {
            InternalProviderData data = new InternalProviderData("ATV");
            try {
                data.put("vfmt", 0);
                data.put("frequency", 470000000);
                data.put("video_std", 0);
                data.put("audio_std", 0);
                data.put("is_auto_std", 0);
                data.put("fine_tune", 0);
                data.put("audio_compensation", 0);
                data.put("is_favourite", 0);
                data.put("multi_name", "");
                data.put("unikey", 0);
            } catch (InternalProviderData.ParseException e) {
                Log.e(TAG, e.getMessage());
            }

            return new Channel.Builder()
                    .setType(TvContract.Channels.TYPE_NTSC)
                    .setDisplayNumber("0")
                    .setServiceType(TvContract.Channels.SERVICE_TYPE_AUDIO_VIDEO)
                    .setOriginalNetworkId(0)
                    .setTransportStreamId(0)
                    .setServiceId(0)
                    .setInternalProviderData(data)
                    .setLocked(0)
                    .setChannelAntennaType(0)
                    .build();
        }

        public void onSetCaptionEnabled(boolean enabled) {
            Log.i(TAG, "onSetCaptionEnabled, oldEnabledState : " + mCaptionEnabled + ", newEnabledState : " + enabled);
            if (mCaptionEnabled != enabled) {
                mCaptionEnabled = enabled;
                if (mMainHandle != null) {
                    Message msg = mMainHandle.obtainMessage(MSG_CAPTION_SWITCH_SUBTITLE_ENABLED, enabled ? 1 : 0, 0, null);
                    mMainHandle.removeMessages(MSG_CAPTION_SWITCH_SUBTITLE_ENABLED);
                    mMainHandle.sendMessageDelayed(msg, 1000);
                }
            }
        }

        @Override
        public boolean onSelectTrack(int type, String trackId) {
            Log.i(TAG, "onSelectTrack " + type + ", " + trackId);
            //Log.d(TAG, "Backtrace:\n" + Log.getStackTraceString(new Throwable()));
            boolean resource = sendTisToTiasCommand("get_source_owned_by_br");
            if (mResourceOwnedByBr == true || resource == true) {
                mResourceOwnedByBr = true;
            } else {
                mResourceOwnedByBr = false;
            }
            boolean result = false;
            Log.i(TAG, "mResourceOwnedByBr is " + mResourceOwnedByBr + ", mHbbTvManager == null is " + (mHbbTvManager != null));

            if (mHbbTvManager != null) {
                if (mResourceOwnedByBr == false) {
                    mHbbTvManager.selectBroadbandTracksAndNotify(type, trackId);
                    return true;
                } else {
                    Log.i(TAG, "mResourceOwnedByBr is true and mHbbTvManager != null.");
                }
            } else {
                if (mResourceOwnedByBr == false && trackId != null) {
                    JSONObject paramsJson = new JSONObject();
                    try {
                        paramsJson.put("trackType", type);
                        paramsJson.put("trackId", trackId);
                    } catch (JSONException e) {
                        Log.e(TAG, "Failed to create JSON params: " + e.getMessage());
                    }
                    String params = paramsJson.toString();

                    Bundle data = new Bundle();
                    data.putInt("type", type);
                    data.putString("trackId", trackId);

                    boolean sendTisResult = false;
                    sendTisResult = sendTisToTiasCommand("select_broadband_track", params, data);
                    Log.i(TAG, "onSelectTrack sendTisToTiasCommand resullt is " + sendTisResult);
                    return true;
                } else {
                    Log.i(TAG, "mResourceOwnedByBr is true and mHbbTvManager == null.");
                }
            }

            if (mHandlerThreadHandle != null) {
                Message mess = mHandlerThreadHandle.obtainMessage(MSG_SELECT_TRACK, type, 0, trackId);
                result = mHandlerThreadHandle.sendMessage(mess);
            }
            return true;
        }

        private void doSelectTrack(int type, final String trackId) {
            Log.i(TAG, "doSelectTrack " + type + ", " + trackId);
            //Log.d(TAG, "Backtrace:\n" + Log.getStackTraceString(new Throwable()));
            if (type == TvTrackInfo.TYPE_AUDIO) {
                /*
                for (TvTrackInfo info : mTunedTracks) {
                    if (info.getType() == type && info.getId().equals(trackId)) {
                        adapterADSwitch(info);
                        break;
                    }
                }
                */
                if (Channel.isATV(mTunedChannel) && trackId != null) {
                    int modeValue = Integer.parseInt(trackId);
                    setATVMtsMode(modeValue);
                    notifyTrackSelected(type, trackId);
                    if (mTunedChannel != null) {
                        InternalProviderData internalProviderData = mTunedChannel.getInternalProviderData();
                        String uniqueStr = TvContractUtils.getUniqueStrForChannel(internalProviderData, mTunedChannel.getType(),
                                mTunedChannel.getOriginalNetworkId(), mTunedChannel.getTransportStreamId(), mTunedChannel.getServiceId(),
                                mTunedChannel.getScrambled());
                        TvContractUtils.setAtvAudioOutModePrefs(getApplicationContext(), uniqueStr, modeValue & 0xFF);
                    }
                    return;
                }
                if (playerSelectAudioTrack((null == trackId) ? 0xFFFF : Integer.parseInt(trackId))) {
                    mCurrentAudioTrackId = ((null == trackId) ? 0xFFFF : Integer.parseInt(trackId));
                    notifyTrackSelected(type, trackId);
                    if (mHbbTvManager != null) {
                        mHbbTvManager.notifyTrackSelectedToHbbtv(type, trackId);
                    }
                    gingaNotifyTrackChange(type, trackId);
                    }else{
                        if (playerSelectPrivateTrack((null == trackId) ? 0xFFFF : Integer.parseInt(trackId),type)) {
                            notifyTrackSelected(type, trackId);
                            if (mHbbTvManager != null) {
                                mHbbTvManager.notifyTrackSelectedToHbbtv(type, trackId);
                            }
                            gingaNotifyTrackChange(type, trackId);
                        }
                }
            } else if (type == TvTrackInfo.TYPE_VIDEO) {
                if (playerSelectVideoTrack((null == trackId) ? 0xFFFF : Integer.parseInt(trackId))) {
                    notifyTrackSelected(type, trackId);
                    if (mHbbTvManager != null) {
                        mHbbTvManager.notifyTrackSelectedToHbbtv(type, trackId);
                    }
                    gingaNotifyTrackChange(type, trackId);
                    }else{
                        if (playerSelectPrivateTrack((null == trackId) ? 0xFFFF : Integer.parseInt(trackId),type)) {
                            notifyTrackSelected(type, trackId);
                            if (mHbbTvManager != null) {
                                mHbbTvManager.notifyTrackSelectedToHbbtv(type, trackId);
                            }
                            gingaNotifyTrackChange(type, trackId);
                        }
                }
            } else if (type == TvTrackInfo.TYPE_SUBTITLE) {
                if (Channel.isATV(mTunedChannel)) {
                    CaptionTool.getInstance().selectAtvCCTrack(trackId);
                    notifyTrackSelected(type, trackId);
                } else {
                    int subTrackId = -1;
                    int subType = 4;//default sub
                    int isTele = 0;//default subtitle
                    if (!TextUtils.isEmpty(trackId) && !TextUtils.isDigitsOnly(trackId)) {
                        String[] nameValuePairs = trackId.split("&");
                        for (String item : nameValuePairs) {
                            String[] mapped = item.split("=");
                            if (mapped.length == 2) {
                                if (TextUtils.equals(mapped[0], "id")
                                        && TextUtils.isDigitsOnly(mapped[1])) {
                                    subTrackId = Integer.parseInt(mapped[1]);
                                } else if (TextUtils.equals(mapped[0], "type")
                                        && TextUtils.isDigitsOnly(mapped[1])) {
                                    subType = Integer.parseInt(mapped[1]);
                                } else if (TextUtils.equals(mapped[0], "teletext")
                                        && TextUtils.isDigitsOnly(mapped[1])) {
                                    isTele = Integer.parseInt(mapped[1]);
                                }
                            }
                        }
                    }
                    if ((!FeatureUtil.getFeatureSupportCaptioningManager()
                            || (mCaptioningManager != null && mCaptioningManager.isEnabled()))) {
                        if (selectSubtitleOrTeletext(isTele, subType, subTrackId)) {
                            boolean notifyOrig = subTrackId >= 0;
                            notifyTrackSelected(type, notifyOrig ? trackId : null);
                            if (mHbbTvManager != null) {
                                mHbbTvManager.notifyTrackSelectedToHbbtv(type, notifyOrig ? trackId : null);
                            }
                            gingaNotifyTrackChange(type, trackId);
                        }
                    }
                }
                mNeedReTuneSubtitle = trackId != null;
            }
        }

        private void adapterADSwitch(TvTrackInfo audioTrack) {
            boolean audioAd = audioTrack.getExtra().getBoolean(ConstantManager.KEY_TVINPUTINFO_AUDIO_AD);
            boolean audioSS = audioTrack.getExtra().getBoolean(ConstantManager.KEY_TVINPUTINFO_AUDIO_SS);
            boolean audioAdSS = audioTrack.getExtra().getBoolean(ConstantManager.KEY_TVINPUTINFO_AUDIO_AD_SS);
            boolean audioHi = audioTrack.getExtra().getBoolean(ConstantManager.KEY_TVINPUTINFO_AUDIO_HI);
            int type = playerGetAudioStreamType();
            int newType;
            Log.d(TAG, "adapterADSwitch TrackInfo: " + audioTrack.getExtra() + ", curType=" + type);
            if (audioAdSS) {
                if (type == ConstantManager.AUDIO_STREAM_TYPE.AUDIO_DESCRIPTION_SS) {
                    return;
                } else {
                    newType = ConstantManager.AUDIO_STREAM_TYPE.AUDIO_DESCRIPTION_SS;
                }
            } else if (audioSS) {
                if (type == ConstantManager.AUDIO_STREAM_TYPE.SPOKEN_SUBTITLE) {
                    return;
                } else {
                    newType = ConstantManager.AUDIO_STREAM_TYPE.SPOKEN_SUBTITLE;
                }
            } else if (audioHi) {
                if (type == ConstantManager.AUDIO_STREAM_TYPE.HEARING_IMPAIRED) {
                    return;
                } else {
                    newType = ConstantManager.AUDIO_STREAM_TYPE.HEARING_IMPAIRED;
                }
            } else if (audioAd) {
                if (type == ConstantManager.AUDIO_STREAM_TYPE.AUDIO_DESCRIPTION) {
                    return;
                } else {
                    newType = ConstantManager.AUDIO_STREAM_TYPE.AUDIO_DESCRIPTION;
                }
            } else {
                if (type == ConstantManager.AUDIO_STREAM_TYPE.NORMAL) {
                    return;
                } else {
                    newType = ConstantManager.AUDIO_STREAM_TYPE.NORMAL;
                }
            }
            // Set must be called before playerSelectAudioTrack
            if (newType == ConstantManager.AUDIO_STREAM_TYPE.AUDIO_DESCRIPTION) {
                if (!mAudioADAutoStart) {
                    mAudioADAutoStart = true;
                    mDataManager.saveIntParameters(DataManager.TV_KEY_AD_SWITCH, 1);
                }
                playerSetAdStreamType(newType);
                playerUpdateAdOnOff();
            } else {
                if (mAudioADAutoStart) {
                    mAudioADAutoStart = false;
                    mDataManager.saveIntParameters(DataManager.TV_KEY_AD_SWITCH, 0);
                }
                playerUpdateAdOnOff();
                playerSetAdStreamType(newType);
            }
        }

        private void reloadHbbTvApplication() {
            runOnMainThread(()->{
                if (mHbbTvManager != null) {
                    Log.d(TAG,"reload the application when broadcast teletext off");
                    mHbbTvManager.reloadApplication();
                }
            });
        }

        private void closeHbbtvTeleTextApplication() {
            runOnMainThread(()->{
                 if (mHbbTvManager != null) {
                     mHbbTvManager.closeTeletextApplication();
                 }
            });
        }

        /**
         * Unified TIS → TIAS command bridge when TIAF is enabled ({@code vendor.tv.dtv.hbbtv.support.tiaf}).
         * Path: {@code ITiasCallback.tiasExecuteCommand} → {@code AmlTvIAppSession.onTisCommandHandle}
         * → {@code AmlHbbtvStrategy.handlePrivateCommand}. When TIAF is disabled, legacy TIS code should
         * call {@link HbbTvManagerWrapper} directly (e.g. {@code reloadApplication} / {@code closeTeletextApplication}).
         *
         * @param command Same string as {@code tiasExecuteCommand} first argument (e.g. teletext actions).
         * @param params JSON object string; use "{}" or null when no parameters.
         * @return {@code true} if response JSON contains {@code "success": true}; {@code false} if TIAF is off or bridge fails.
         */
        private boolean sendTisToTiasCommand(String command, String params, Bundle data) {
            if (!FeatureUtil.getSupportTvInterActiveViewFramework()) {
                Log.w(TAG, "sendTisToTiasCommand skipped (TIAF off), command=" + command);
                return false;
            }
            String jsonParams = (params == null || params.trim().isEmpty()) ? "{}" : params.trim();
            Log.d(TAG, "sendTisToTiasCommand command=" + command + ", params=" + jsonParams);
            TiasInteractionImpl tias = DtvkitTvInput.this.mTiasInteraction;
            if (tias == null) {
                Log.e(TAG, "sendTisToTiasCommand failed: mTiasInteraction is null");
                return false;
            }
            String result = tias.executeTiasCommand(command, jsonParams, data);//TBD if not need Bundle data, input null
            Log.i(TAG, "sendTisToTiasCommand result " + result);
            boolean success = false;
            if (result != null && !result.isEmpty()) {
                try {
                    JSONObject jsonObject = new JSONObject(result);
                    if (command != null && command.equals("get_source_owned_by_br")) {
                        success = jsonObject.optBoolean("resource", true);
                    } else {
                        success = jsonObject.optBoolean("success", true);
                    }
                } catch (Exception e) {
                    Log.d(TAG, "sendTisToTiasCommand parse result exception " + e.getMessage());
                }
            } else {
                Log.w(TAG, "sendTisToTiasCommand empty result for command=" + command);
            }
            Log.d(TAG, "sendTisToTiasCommand done command=" + command + ", success=" + success + ", raw=" + result);
            return success;
        }

        /** Same as {@link #sendTisToTiasCommand(String, String)} with empty JSON params {@code "{}"}. */
        public boolean sendTisToTiasCommand(String command) {
            return sendTisToTiasCommand(command, "{}", null);
        }

        // return old status
        private boolean controlSubtitle(boolean start, int indexId) {
            boolean opened = playerGetSubtitlesOn();
            Log.d(TAG, "controlSubtitle " + opened + "2" + start + ", " + indexId);
            if (start) {
                if ((mCusFeatureSubtitleCfg & 0x08) == 0x08) {
                    if (!isSubtitleEnabled()) {
                        enableSubtitle(true);
                    }
                }
                playerSelectSubtitleTrack(indexId);
            } else {
                if (opened) {
                    if (DtvkitHelper.getDtvSystem() == DtvkitHelper.DTV_SYS_ATSC) {
                        // user select track, save cc index to db
                        playerSelectSubtitleTrack(-1);
                    } else {
                        playerSetSubtitlesOn(false);//close if opened
                    }
                    if ((mCusFeatureSubtitleCfg & 0x08) == 0x08) {
                        if (isSubtitleEnabled()) {
                            enableSubtitle(false);
                        }
                    }
                }
            }
            return opened;
        }

        // return old status
        private boolean controlTTx(boolean start, int indexId) {
            boolean opened = playerIsTeletextOn();
            Log.d(TAG, "controlTTx " + opened + "2" + start + ", " + indexId);
            if (start) {
                if (!opened) {
                    playerSetTeletextOn(true, indexId);
                } else if ((getSubtitleFlag() & SUBTITLE_CTL_HK_TTX_PAG) == SUBTITLE_CTL_HK_TTX_PAG) {
                    playerSetTeletextOn(true, indexId);
                } else {
                    playerSelectTeletextTrack(indexId);
                }
            } else {
                if (opened) {
                    playerSetTeletextOn(false, -1);
                }
                // when ttx stop, stack will re-tune subtitle if needed
            }
            return opened;
        }

        // when ttx off, close ttx again, don't update selected track
        private boolean selectSubtitleOrTeletext(int isTele, int type, int indexId) {
            Log.d(TAG, "selectSubtitleOrTeletext isTTx = " + isTele
                    + ", type = " + type + ", indexId = " + indexId);
            if (type == 4) {
                //sub
                controlSubtitle(indexId >= 0, indexId);
            } else if (type == 6) {
                //teletext
                boolean oldState = controlTTx(indexId >= 0, indexId);
                if (indexId < 0) {
                    mMainHandle.removeMessages(MSG_SET_TELETEXT_MIX_NORMAL);
                    mMainHandle.sendEmptyMessage(MSG_SET_TELETEXT_MIX_NORMAL);
                    return oldState;
                }
            }
            return true;
        }

        private void initSubtitleOrTeletextIfNeed() {
            StringBuilder log = new StringBuilder("initSubtitleOrTeletextIfNeed");
            if (playerIsTeletextOn()) {
                String teletextTrackId = playerGetSelectedTeleTextTrackId();
                log.append(",Teletext:On teletextTrackId:").append(teletextTrackId);
                notifyTrackSelected(TvTrackInfo.TYPE_SUBTITLE, teletextTrackId);
            } else if (playerGetSubtitlesOn()) {
                String subTrackId = playerGetSelectedSubtitleTrackId();
                log.append(",Subtitle:On subTrackId:").append(subTrackId);
                notifyTrackSelected(TvTrackInfo.TYPE_SUBTITLE, subTrackId);;
            } else {
                log.append(",Teletext:Off Subtitle:Off");
                notifyTrackSelected(TvTrackInfo.TYPE_SUBTITLE, null);
            }
            Log.d(TAG, log.toString());
        }

        public void updateBroadcastTrack() {
            mCurrentAudioTrackId = playerGetTracks(mTunedTracks, mTunedChannel, false);
            notifyTracksChanged(mTunedTracks);
        }

        private void updateTrackAndSelect(boolean force) {
            if (!force && playerState != PlayerState.PLAYING) {
                Log.w(TAG, "updateTrackAndSelect: clear Tracks, " + playerState);
                mTunedTracks.clear();
                notifyTracksChanged(mTunedTracks);
                return;
            }
            if (Channel.isATV(mTunedChannel)) {
                List<TvTrackInfo> ccTracks = CaptionTool.getInstance().getAtvCcTracks();
                List<TvTrackInfo> tracks = new ArrayList<>();
                String selectAudioTrackId = mTvMTSSetting.getAtvAudioTracks(tracks);
                tracks.addAll(ccTracks);
                notifyTracksChanged(tracks);
                notifyTrackSelected(TvTrackInfo.TYPE_AUDIO, selectAudioTrackId);
                if (ccTracks.isEmpty()) {
                    CaptionTool.getInstance().stopAtvCC();
                    notifyTrackSelected(TvTrackInfo.TYPE_SUBTITLE, null);
                } else {
                    int selected = CaptionTool.getInstance().getSavedAtvCcChannel();
                    if (selected != -1) {
                        String trackId = CaptionTool.getInstance().startAtvCC(selected);
                        notifyTrackSelected(TvTrackInfo.TYPE_SUBTITLE, trackId);
                    }
                }
            } else {
                mCurrentAudioTrackId = playerGetTracks(mTunedTracks, mTunedChannel, false);
                notifyTracksChanged(mTunedTracks);
                Log.i(TAG, "updateTrackAndSelect audio track selected: " + mCurrentAudioTrackId);
                notifyTrackSelected(TvTrackInfo.TYPE_AUDIO, Integer.toString(mCurrentAudioTrackId));
                notifyTrackSelected(TvTrackInfo.TYPE_VIDEO, "0");
                initSubtitleOrTeletextIfNeed();
            }
        }

        private void upsertChannelRatingFromPmtAndCc() {
            JSONObject ratingObject = mParameterManager.getOthersParentalRating();
            if (ratingObject != null) {
                boolean accepted = ratingObject.optBoolean("accepted", false);
                Object dataObj = ratingObject.opt("data");
                if (accepted && dataObj instanceof JSONObject) {
                    JSONObject data = (JSONObject) dataObj;
                    int ratingValue = data.optInt("value", -1);
                    String ratingSystem = data.optString("rating_system", null);
                    int regionId = data.optInt("region", -1);
                    TvContentRating locked_rating =
                            ContentRatingAtscManager.createRating(regionId, ratingSystem, ratingValue, mRrt5DataBaseManager);
                    if (locked_rating != null && mTunedChannel != null) {
                        String rating_info = locked_rating.flattenToString();
                        try {
                            InternalProviderData internalProviderData = mTunedChannel.getInternalProviderData();
                            Object savedRating_info = internalProviderData.get("content_ratings");
                            Log.d(TAG, "original_rating_info:" + savedRating_info);
                            if (!String.valueOf(savedRating_info).equals(rating_info)) {
                                internalProviderData.put("content_ratings", rating_info);
                                Channel channel = new Channel.Builder(mTunedChannel)
                                        .setInternalProviderData(internalProviderData)
                                        .build();
                                Uri uri = TvContract.buildChannelUri(channel.getId());
                                mContentResolver.update(uri, channel.toContentValues(), null, null);
                                mTunedChannel = channel;
                            }
                        } catch (Exception e) {
                            Log.d(TAG, "upsertChannelRatingFromPmtAndCc: " + e.getMessage());
                        }
                    }
                }
            }
        }

        @Override
        public void onUnblockContent(TvContentRating unblockedRating) {
            super.onUnblockContent(unblockedRating);
            if (mHandlerThreadHandle != null) {
                mHandlerThreadHandle.removeMessages(MSG_SET_UNBLOCK);
                Message mess = mHandlerThreadHandle.obtainMessage(MSG_SET_UNBLOCK, unblockedRating);
                mHandlerThreadHandle.sendMessage(mess);
            }
        }

        @Override
        public void notifyVideoAvailable() {
            Trace.beginSection("DtvkitTvInputSession#notifyVideoAvailable");
            try {
                super.notifyVideoAvailable();
                if (mMainHandle != null) {
                    mMainHandle.sendEmptyMessage(MSG_HIDE_BLOCKED_TEXT);
                    mMainHandle.sendEmptyMessage(MSG_HIDE_TUNING_IMAGE);
                }

                int subFlg = getSubtitleFlag();
                if (mMainHandle != null && subFlg >= SUBTITLE_CTL_HK_DVB_SUB) {
                    Message msg = mMainHandle.obtainMessage(MSG_SUBTITLE_SHOW_CLOSED_CAPTION, 0, 0, null);
                    mMainHandle.sendMessage(msg);
                }

                if (!mSessionHbbtvInited && DtvkitHelper.getDtvSystem() == DtvkitHelper.DTV_SYS_DVB) {
                    if (mContext.getSystemService(UserManager.class).isUserUnlocked()) {
                        if (mMainHandle != null) {
                            mMainHandle.removeMessages(MSG_INIT_HBBTV_RESOURCE);
                            Log.d(TAG, "Video is available, posting HbbTV init to Main Thread with delay");
                            Uri channelUri = mTunedChannel != null ? TvContract.buildChannelUri(mTunedChannel.getId()) : null;
                            Message hbbtvMsg = mMainHandle.obtainMessage(MSG_INIT_HBBTV_RESOURCE, channelUri);
                            mMainHandle.sendMessageDelayed(hbbtvMsg, HBBTV_INIT_DELAY_AFTER_VIDEO_AVAILABLE_MS);
                        }
                    }
                }
            } finally {
                Trace.endSection();
            }
        }

        @Override
        public void notifyVideoUnavailable(final int reason) {
            Trace.beginSection("DtvkitTvInputSession#notifyVideoUnavailable");
            try {
                boolean broadcastResource = true;
                if (mHbbTvManager != null ) {
                    broadcastResource = mHbbTvManager.isResourceOwnedByBr();
                }
                if (broadcastResource) {
                    super.notifyVideoUnavailable(reason);
                }
                if (TvInputManager.VIDEO_UNAVAILABLE_REASON_AUDIO_ONLY == reason
                        || TvInputManager.VIDEO_UNAVAILABLE_REASON_WEAK_SIGNAL == reason) {
                    if (mMainHandle != null) {
                        mMainHandle.sendEmptyMessage(MSG_HIDE_BLOCKED_TEXT);
                        mMainHandle.sendEmptyMessage(MSG_HIDE_TUNING_IMAGE);
                    }
                }
            } finally {
                Trace.endSection();
            }
        }

        @Override
        public void onAppPrivateCommand(String action, Bundle data) {
            Log.i(TAG, "onAppPrivateCommand " + action + ", " + data);
            if ("CC_INDEX_CHANGED".equals(action)) {
                mDefaultAtvCc = data.getInt(CaptionTool.ATV_CC_TRACK_INDEX);
                mDefaultDtvCc = data.getInt(CaptionTool.DTV_CC_TRACK_INDEX);
            } else if ("action_teletext_start".equals(action) && data != null) {
                boolean start = data.getBoolean("action_teletext_start", false);
                Log.d(TAG, "do private cmd: action_teletext_start: " + start);
            } else if ("action_teletext_up".equals(action) && data != null) {
                boolean actionUp = data.getBoolean("action_teletext_up", false);
                Log.d(TAG, "do private cmd: action_teletext_up: " + actionUp);
                playerNotifyTeletextEvent(16);
            } else if ("action_teletext_down".equals(action) && data != null) {
                boolean actionDown = data.getBoolean("action_teletext_down", false);
                Log.d(TAG, "do private cmd: action_teletext_down: " + actionDown);
                playerNotifyTeletextEvent(15);
            } else if ("action_teletext_number".equals(action) && data != null) {
                int number = data.getInt("action_teletext_number", -1);
                Log.d(TAG, "do private cmd: action_teletext_number: " + number);
                final int TT_EVENT_0 = 4;
                int hundred = (number % 1000) / 100;
                int decade = (number % 100) / 10;
                int unit = (number % 10);
                if (number >= 100) {
                    playerNotifyTeletextEvent(hundred + TT_EVENT_0);
                    playerNotifyTeletextEvent(decade + TT_EVENT_0);
                    playerNotifyTeletextEvent(unit + TT_EVENT_0);
                } else if (number >= 10) {
                    playerNotifyTeletextEvent(decade + TT_EVENT_0);
                    playerNotifyTeletextEvent(unit + TT_EVENT_0);
                } else {
                    playerNotifyTeletextEvent(unit + TT_EVENT_0);
                }
            } else if ("action_teletext_country".equals(action) && data != null) {
                int number = data.getInt("action_teletext_country", -1);
                Log.d(TAG, "do private cmd: action_teletext_country: " + number);
                final int TT_EVENT_0 = 4;
                int hundred = (number % 1000) / 100;
                int decade = (number % 100) / 10;
                int unit = (number % 10);
                if (number >= 100) {
                    playerNotifyTeletextEvent(hundred + TT_EVENT_0);
                    playerNotifyTeletextEvent(decade + TT_EVENT_0);
                    playerNotifyTeletextEvent(unit + TT_EVENT_0);
                } else if (number >= 10) {
                    playerNotifyTeletextEvent(decade + TT_EVENT_0);
                    playerNotifyTeletextEvent(unit + TT_EVENT_0);
                } else {
                    playerNotifyTeletextEvent(unit + TT_EVENT_0);
                }
            } else if ("quick_navigate_1".equals(action) && data != null) {
                boolean actionDown = data.getBoolean("quick_navigate_1", false);
                Log.d(TAG, "do private cmd: quick_navigate_1: " + actionDown);
                if (actionDown) {
                    playerNotifyTeletextEvent(0);
                }
            } else if ("quick_navigate_2".equals(action) && data != null) {
                boolean actionDown = data.getBoolean("quick_navigate_2", false);
                Log.d(TAG, "do private cmd: quick_navigate_2: " + actionDown);
                if (actionDown) {
                    playerNotifyTeletextEvent(1);
                }
            } else if ("quick_navigate_3".equals(action) && data != null) {
                boolean actionDown = data.getBoolean("quick_navigate_3", false);
                Log.d(TAG, "do private cmd: quick_navigate_3: " + actionDown);
                if (actionDown) {
                    playerNotifyTeletextEvent(2);
                }
            } else if ("quick_navigate_4".equals(action) && data != null) {
                boolean actionDown = data.getBoolean("quick_navigate_4", false);
                Log.d(TAG, "do private cmd: quick_navigate_4: " + actionDown);
                if (actionDown) {
                    playerNotifyTeletextEvent(3);
                }
            } else if ("previous_page".equals(action) && data != null) {
                boolean actionDown = data.getBoolean("previous_page", false);
                Log.d(TAG, "do private cmd: previous_page: " + actionDown);
                if (actionDown) {
                    playerNotifyTeletextEvent(16);
                }
            } else if ("next_page".equals(action) && data != null) {
                boolean actionDown = data.getBoolean("next_page", false);
                Log.d(TAG, "do private cmd: next_page: " + actionDown);
                if (actionDown) {
                    playerNotifyTeletextEvent(15);
                }
            } else if ("index_page".equals(action) && data != null) {
                boolean actionDown = data.getBoolean("index_page", false);
                Log.d(TAG, "do private cmd: index_page: " + actionDown);
                if (actionDown) {
                    playerNotifyTeletextEvent(14);
                }
            } else if ("next_sub_page".equals(action) && data != null) {
                boolean actionDown = data.getBoolean("next_sub_page", false);
                Log.d(TAG, "do private cmd: next_sub_page: " + actionDown);
                if (actionDown) {
                    playerNotifyTeletextEvent(17);
                }
            } else if ("previous_sub_page".equals(action) && data != null) {
                boolean actionDown = data.getBoolean("previous_sub_page", false);
                Log.d(TAG, "do private cmd: previous_sub_page: " + actionDown);
                if (actionDown) {
                    playerNotifyTeletextEvent(18);
                }
            } else if ("back_page".equals(action) && data != null) {
                boolean actionDown = data.getBoolean("back_page", false);
                Log.d(TAG, "do private cmd: back_page: " + actionDown);
                if (actionDown) {
                    playerNotifyTeletextEvent(19);
                }
            } else if ("forward_page".equals(action) && data != null) {
                boolean actionDown = data.getBoolean("forward_page", false);
                Log.d(TAG, "do private cmd: forward_page: " + actionDown);
                if (actionDown) {
                    playerNotifyTeletextEvent(20);
                }
            } else if ("hold".equals(action) && data != null) {
                boolean actionDown = data.getBoolean("hold", false);
                Log.d(TAG, "do private cmd: hold: " + actionDown);
                if (actionDown) {
                    playerNotifyTeletextEvent(21);
                }
            } else if ("reveal".equals(action) && data != null) {
                boolean actionDown = data.getBoolean("reveal", false);
                Log.d(TAG, "do private cmd: reveal: " + actionDown);
                if (actionDown) {
                    playerNotifyTeletextEvent(22);
                }
            } else if ("clear".equals(action) && data != null) {
                boolean actionDown = data.getBoolean("clear", false);
                Log.d(TAG, "do private cmd: clear: " + actionDown);
                if (actionDown) {
                    playerNotifyTeletextEvent(23);
                }
            } else if ("clock".equals(action) && data != null) {
                boolean actionDown = data.getBoolean("clock", false);
                Log.d(TAG, "do private cmd: clock: " + actionDown);
                if (actionDown) {
                    playerNotifyTeletextEvent(24);
                }
            } else if ("mix_video".equals(action) && data != null) {
                boolean actionDown = data.getBoolean("mix_video", false);
                Log.d(TAG, "do private cmd: mix_video: " + actionDown);
                if (actionDown) {
                    playerNotifyTeletextEvent(25);
                }
            } else if ("double_height".equals(action) && data != null) {
                boolean actionDown = data.getBoolean("double_height", false);
                Log.d(TAG, "do private cmd: double_height: " + actionDown);
                if (actionDown) {
                    playerNotifyTeletextEvent(26);
                }
            } else if ("double_scroll_up".equals(action) && data != null) {
                boolean actionDown = data.getBoolean("double_scroll_up", false);
                Log.d(TAG, "do private cmd: double_scroll_up: " + actionDown);
                if (actionDown) {
                    playerNotifyTeletextEvent(27);
                }
            } else if ("double_scroll_down".equals(action) && data != null) {
                boolean actionDown = data.getBoolean("double_scroll_down", false);
                Log.d(TAG, "do private cmd: double_scroll_down: " + actionDown);
                if (actionDown) {
                    playerNotifyTeletextEvent(28);
                }
            } else if ("timer".equals(action) && data != null) {
                boolean actionDown = data.getBoolean("timer", false);
                Log.d(TAG, "do private cmd: timer: " + actionDown);
                if (actionDown) {
                    playerNotifyTeletextEvent(29);
                }
            } else if (ConstantManager.ACTION_TIF_CONTROL_OVERLAY.equals(action)) {
                boolean show = data.getBoolean(ConstantManager.KEY_TIF_OVERLAY_SHOW_STATUS, false);
                Log.d(TAG, "do private cmd:" + ConstantManager.ACTION_TIF_CONTROL_OVERLAY + ", show:" + show);
            } else if (ConstantManager.ACTION_TIF_BEFORE_TUNE.equals(action)) {
                Log.d(TAG, "do private ACTION_TIF_BEFORE_TUNE");
                //comment it as block osd will cover pip video
                /*if (mView != null) {
                    mView.showTuningImage(null);
                }*/
            } else if (TextUtils.equals(DataManager.ACTION_DTV_AUDIO_STREAM_TYPE, action) && data != null) {
                int type = data.getInt(action);
                int version = data.getInt("ver");
                // 108473 : audioType
                Log.d(TAG, "do private cmd: ACTION_DTV_AUDIO_STREAM_TYPE: " + type + ", ver=" + version);
                // critical sequence
                playerSetAdStreamType(type);
            } else if (TextUtils.equals(DataManager.ACTION_DTV_ENABLE_AUDIO_AD, action) && data != null) {
                mAudioADAutoStart = data.getInt(DataManager.PARA_ENABLE) == 1;
                int type = data.getInt("type", -1);
//                 boolean recover = type != ConstantManager.AUDIO_STREAM_TYPE.NORMAL;
                Log.d(TAG, "do private cmd: ACTION_DTV_ENABLE_AUDIO_AD: " + mAudioADAutoStart
                        + ", type = " + type);
                // critical sequence
                playerUpdateAdOnOff();
                if (mHbbTvManager != null) {
                    mHbbTvManager.setAudioDescriptions();
                }
            } else if (TextUtils.equals(DataManager.ACTION_AD_MIXING_LEVEL, action)) {
                mAudioADMixingLevel = data.getInt(DataManager.PARA_VALUE1);
                Log.d(TAG, "do private cmd: ACTION_AD_MIXING_LEVEL: " + mAudioADMixingLevel);
                playerSetADMixLevel(iAudioOutputId, mAudioADMixingLevel);
            } else if (TextUtils.equals(DataManager.ACTION_AD_VOLUME_LEVEL, action)) {
                mAudioADVolume = data.getInt(DataManager.PARA_VALUE1);
                Log.d(TAG, "do private cmd: ACTION_AD_VOLUME_LEVEL: " + mAudioADVolume);
                playerSetADVolume(iAudioOutputId, mAudioADVolume);
            } else if (TextUtils.equals(PropSettingManager.ACTON_CONTROL_TIMESHIFT, action)) {
                if (data != null) {
                    boolean status = data.getBoolean(
                            PropSettingManager.VALUE_CONTROL_TIMESHIFT, false);
                    if (status) {
                        int duration = data.getInt(
                                PropSettingManager.VALUE_TIMESHIFT_DURATION, timeshiftBufferSizeMins);
                        if (duration != timeshiftBufferSizeMins) {
                            timeshiftBufferSizeMins = duration;
                        }
                        timeshiftStartMode = data.getInt(
                                PropSettingManager.VALUE_TIMESHIFT_START_MODE, 1);
                        Log.d(TAG, "VALUE_TIMESHIFT_START_MODE:" + timeshiftStartMode);
                        sendMsgTryStartTimeshift(0);
                    } else {
                        sendMsgTryStopTimeshift(0);
                    }
                }
            } else if (TextUtils.equals("delete_profile", action)) {
                String ciNumber = data.getString("ci_number");
                Log.d(TAG, "do private cmd:" + "delete_profile" + ", ciNumber:" + ciNumber);
            } else if (TextUtils.equals("focus_info", action)) {
                boolean isProfile = data.getBoolean("is_profile");
                String ciNumber = data.getString("ci_number");
                String profileName = data.getString("profile_name");
                String ciEnterStatus = data.getString("status");
                Log.d(TAG, "do private cmd:" + "focus_info" + ", isProfile:" + isProfile
                        + ", ciNumber:" + ciNumber + ", profileName:" + profileName
                        + ", ciEnterStatus = " + ciEnterStatus);
                playerNotifyCiProfileEvent(ciEnterStatus, ciNumber, profileName, "v1");
            } else if (TextUtils.equals(ConstantManager.ACTION_CI_PLUS_INFO, action)) {
                String command = data.getString(ConstantManager.CI_PLUS_COMMAND);
                if (ConstantManager.VALUE_CI_PLUS_COMMAND_SEARCH_REQUEST.equals(command)) {
                    int module = data.getInt(ConstantManager.VALUE_CI_PLUS_SEARCH_MODULE);
                    Log.d(TAG, "do private cmd:" + action + " module = " + module);
                    doOperatorSearch(module);
                } else {
                    Log.d(TAG, "do private cmd:" + action + " none");
                }
            } else if ("force_stop_record".equals(action)) {
                String uri = null;
                JSONArray activeRecordings = recordingGetActiveRecordings();
                if (activeRecordings != null) {
                    for (int i = 0; i < activeRecordings.length(); i++) {
                        try {
                            uri = activeRecordings.getJSONObject(i).getString("uri");
                        } catch (JSONException e) {
                            Log.e(TAG, e.getMessage());
                        }
                    }
                }
                if (uri != null) {
                    recordingStopRecording(uri);
                }
            } else if ("cas_request".equals(action)) {
                onCasRequest(data);
            } else if ("block_channel".equals(action)) {
                boolean lock = data.getBoolean("is_locked");
                long channelId = data.getLong("channel_id");
                requestBlockChannel(channelId, lock);
            } else if ("unblockContent".equals(action)) {
                long id = data.getLong("channel_id", -1);
                if (id >= 0) {
                    Log.w(TAG, "id:" + id + ", " + mTunedChannel);
                    if (mTunedChannel == null || id != mTunedChannel.getId()) {
                        return;
                    }
                }
                onUnblockContent(TvContentRating.createRating("com.android.tv", "DVB", "DVB_0"));
            } else if (TextUtils.equals(ConstantManager.ACTION_START_FVP_APP, action) && null != data) {
                String appUrl = data.getString("app_url");
                if (null != appUrl) {
                    if (null != mHbbTvManager) {
                        mHbbTvManager.loadUrlApplication(appUrl);
                    } else {
                        mHbbTvManager = JarWrapperFactory.getInstance().getWrapper(HbbTvManagerWrapper.class);
                        if (null != mHbbTvManager) {
                            mHbbTvManager.registerHbbTvViewInitCallback(()->{
                                if ((null != mHbbTvManager) && (null != appUrl)) {
                                    mHbbTvManager.loadUrlApplication(appUrl);
                                } else {
                                    Log.e(TAG, "ACTION_START_FVP_APP load fail");
                                }
                            });
                            Log.d(TAG, "ACTION_START_FVP_APP HbbTvManager not init, need register callback");
                        }
                    }
                } else {
                    Log.e(TAG, "ACTION_START_FVP_APP error  HbbTvManager is null");
                }
            } else if (TextUtils.equals("pvr_seek_information", action)) {
                long seekTime = data.getLong("pvr_seek_time");
                playerSeekTo(seekTime / 1000);
            } else if (ConstantManager.ACTION_ATV_SET_MTS_OUTPUT_MODE.equals(action) && data != null) {
                int value = data.getInt("mts_output_mode", 0);
                setATVMtsMode(value);
            } else if (ConstantManager.ACTION_ATV_GET_MTS_INPUT_MODE.equals(action)) {
                int value = TvMTSSetting.getInstance().getAtvMTSInModeValue();
                DataProviderManager.putIntValue(mContext, action, value);
            } else if (ConstantManager.ACTION_ATV_GET_MTS_INPUT_STD.equals(action)) {
                int value = TvMTSSetting.getInstance().getAtvMTSInSTDValue();
                DataProviderManager.putIntValue(mContext, action, value);
            } else if (ConstantManager.ACTION_ATV_GET_MTS_OUTPUT_MODE.equals(action)) {
                int value = TvMTSSetting.getInstance().getAtvMTSOutModeValue();
                DataProviderManager.putIntValue(mContext, action, value);
            } else if (TextUtils.equals("tvscan_number_search", action)) {
                int number = Integer.parseInt(data.getString("number_search_number"));
                String type = data.getString("type");
                if (!FeatureUtil.isReferencePlusTv() || data.getInt("hideTip") == 0) {
                    enterNumberSearch();
                }
                mHandlerThreadHandle.sendMessage(mHandlerThreadHandle.obtainMessage(MSG_NUMBER_SEARCH, number, 0, type));
            } else if (TextUtils.equals("action_ewbs_switch_off", action)) {
                if (mView != null) {
                    mView.hideEWBSAlarmView();
                }
                MediaPlayerUtil.getInstance(getApplicationContext()).destroy();
                if (mHandlerThreadHandle != null) {
                    Message msg = mMainHandle.obtainMessage(MSG_BLOCK_MUTE_OR_UNMUTE, 0, 0);
                    mHandlerThreadHandle.sendMessage(msg);
                }
            } else if (TextUtils.equals(ConstantManager.EVENT_TUNE_ATV_SNOW, action)) {
                if (mHandlerThreadHandle != null) {
                    Message msg = mMainHandle.obtainMessage(MSG_TUNE_ATV_SNOW, 0, 0);
                    mHandlerThreadHandle.sendMessage(msg);
                }
            } else if (TextUtils.equals(ConstantManager.ACTION_ATV_SET_VIDEO, action)) {
                if (data != null) {
                    int tune = data.getInt("video");
                    mHandlerThreadHandle.removeMessages(MSG_ATV_FINE_TUNE_VIDEO);
                    Message msg = mHandlerThreadHandle.obtainMessage(MSG_ATV_FINE_TUNE_VIDEO, tune, 0);
                    mHandlerThreadHandle.sendMessageDelayed(msg, 0);
                }
            } else if (TextUtils.equals(ConstantManager.ACTION_ATV_SET_AUDIO, action)) {
                if (data != null) {
                    int tune = data.getInt("audio");
                    mHandlerThreadHandle.removeMessages(MSG_ATV_FINE_TUNE_AUDIO);
                    Message msg = mHandlerThreadHandle.obtainMessage(MSG_ATV_FINE_TUNE_AUDIO, tune, 0);
                    mHandlerThreadHandle.sendMessageDelayed(msg, 0);
                }
            } else if (TextUtils.equals(ConstantManager.ACTION_ATV_SET_FINETUNE, action)) {
                if (data != null) {
                    int tune = data.getInt("finetune");
                    mHandlerThreadHandle.removeMessages(MSG_ATV_FINE_TUNE_STEP);
                    Message msg = mHandlerThreadHandle.obtainMessage(MSG_ATV_FINE_TUNE_STEP, tune, 0);
                    mHandlerThreadHandle.sendMessageDelayed(msg, 200);
                }
            } else if ("ginga_authed_need_start".equals(action)) {
                Log.d(TAG, "do private cmd: " + action);
                mHandlerThreadHandle.sendEmptyMessage(MSG_GINGA_CREATE_AND_LAUNCH_AND_TUNE);
            } else if ((TextUtils.equals("action_video_bound", action)) && null != data) {
                Rect rect = data.getParcelable(null, Rect.class);
                //int x = rect.left;
                //int y = rect.top;
                //int width = (rect.right - rect.left) > 0 ? (rect.right - rect.left) : 0;
                ///int height = (rect.bottom - rect.top) > 0 ? (rect.bottom - rect.top) : 0;
                Log.d(TAG, "action_video_bound : rect = " + rect);
                layoutSurface(rect.left, rect.top, rect.right, rect.bottom);
                //playerSetRectangle(x, y, width, height);
            } else if ((TextUtils.equals("com.amazon.tv.opappmanager.OPEN_OPAPP", action)) ||
                (TextUtils.equals("com.tv.opappmanager.OPEN_OPAPP", action))) {
                mCurrentAppPrivateAction = action;
                if (false == mHbbtvInited) {
                    sendOpAppLoadMessage(data, 2000);
                } else {
                    sendOpAppLoadMessage(data, 0);
                    Log.d(TAG, "not need load opapp after hbbtv init");
                }
            } else if (((TextUtils.equals("com.amazon.tv.livetv.LAUNCH_HBBTV_BI", action)) ||
                (TextUtils.equals("com.tv.livetv.LAUNCH_HBBTV_BI", action))) && null != data) {
                mCurrentBiAppUrl = data.getString("url");
                Log.d(TAG,"mCurrentBiAppUrl = " + mCurrentBiAppUrl);
                if (false == sendInitHbbtvDelayMessage(data, MSG_HBBTV_LAUNCH_BI)) {
                    sendBroadcastIndependentAppLoadMessage(data, 0);
                } else {
                    Log.d(TAG, "need load B-I App after hbbtv init");
                }
            } else if ((TextUtils.equals("com.amazon.tv.livetv.STOP_HBBTV_BI", action)) ||
                (TextUtils.equals("com.tv.livetv.STOP_HBBTV_BI", action))) {
                sendStopBroadcastIndependentAppMessage();
            } else if ((TextUtils.equals("set_hbbtv_visibility", action)) && null != data) {
                sendSetHbbtvVisibilityMessage(data);
            } else if (TextUtils.equals("action.guide.info.menu.visibility.changed", action) && null != data) {
                String view = data.getString("extra_target_view");
                String isSHow = data.getString("extra_visibility_action");
                if (null != mHbbTvManager) {
                    mHbbTvManager.notifySystemUIShown(TextUtils.equals("show", isSHow) ? true : false);
                }
            } else if (TextUtils.equals("action.KEY_INTERCEPT_STATE_CHANGED", action) && data != null) {
                boolean enabled = data.getBoolean("key_intercept_enabled", false);
                writeSysFs("/sys/class/input_filter/filter_mode", enabled ? "1" : "0");
            }
        }

        private void enterNumberSearch() {
            final AlertDialog.Builder builder = new AlertDialog.Builder(DtvkitTvInput.this);
            mProDialog = builder.create();
            final View dialogView = View.inflate(DtvkitTvInput.this, R.layout.confirm_search, null);
            final TextView title = dialogView.findViewById(R.id.dialog_title);
            dialogView.findViewById(R.id.confirm).setVisibility(View.INVISIBLE);
            dialogView.findViewById(R.id.cancel).setVisibility(View.INVISIBLE);
            title.setText(R.string.number_search_and_wait);
            mProDialog.setMessage(getResources().getString(R.string.searching));
            //prevent exit key
            mProDialog.setCancelable(false);
            mProDialog.getWindow().setType(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY);
            mProDialog.setView(dialogView);
            mProDialog.show();
            WindowManager.LayoutParams params = mProDialog.getWindow().getAttributes();
            params.width = (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP,
                    500, getResources().getDisplayMetrics());
            params.height = WindowManager.LayoutParams.WRAP_CONTENT;
            mProDialog.getWindow().setAttributes(params);
            mProDialog.getWindow().setBackgroundDrawableResource(R.drawable.dialog_background);
            Log.w(TAG, "enterNumberSearch");
        }

        private void exitNumberSearch() {
            if (mProDialog != null && mProDialog.isShowing()) {
                Log.w(TAG, "exitNumberSearch");
                mProDialog.dismiss();
            }
            mProDialog = null;
        }

        @Override
        public void onTimeShiftPlay(Uri uri) {
            Log.i(TAG, "onTimeShiftPlay " + uri);
            if (!readyToPlay()) {
                mPendingTuneUri = uri;
                return;
            }
            if (mHandlerThreadHandle != null) {
                mHandlerThreadHandle.removeMessages(MSG_TIMESHIFT_PLAY);
                Message mess = mHandlerThreadHandle.obtainMessage(MSG_TIMESHIFT_PLAY, 0, 0, uri);
                boolean info = mHandlerThreadHandle.sendMessage(mess);
                Log.d(TAG, "onTimeShiftPlay sendMessage " + info);
            }
        }

        @Override
        public void onTimeShiftPause() {
            Log.i(TAG, "onTimeShiftPause ");
            if (recordProgramUri == null && timeshiftRecorderState == RecorderState.STOPPED) {
                sendMsgTryStartTimeshift(0);
            } else {
                if (mHandlerThreadHandle != null) {
                    mHandlerThreadHandle.removeMessages(MSG_TIMESHIFT_PAUSE);
                    Message mess = mHandlerThreadHandle.obtainMessage(MSG_TIMESHIFT_PAUSE, 0, 0, null);
                    boolean info = mHandlerThreadHandle.sendMessage(mess);
                    Log.d(TAG, "onTimeShiftPause sendMessage " + info);
                }
            }
        }

        @Override
        public void onTimeShiftResume() {
            if (mHandlerThreadHandle != null) {
                mHandlerThreadHandle.removeMessages(MSG_TIMESHIFT_RESUME);
                Message mess = mHandlerThreadHandle.obtainMessage(MSG_TIMESHIFT_RESUME, 0, 0, null);
                boolean info = mHandlerThreadHandle.sendMessage(mess);
                Log.d(TAG, "onTimeShiftResume sendMessage " + info);
            }
        }

        @Override
        public void onTimeShiftSeekTo(long timeMs) {
            Log.i(TAG, "onTimeShiftSeekTo: " + timeMs);
            mLastSeekPositionMs = timeMs;
            mLastSeekRealtimeMs = SystemClock.elapsedRealtime();
            if (mHandlerThreadHandle != null) {
                mHandlerThreadHandle.removeMessages(MSG_TIMESHIFT_SEEK);
                Message mess = mHandlerThreadHandle.obtainMessage(MSG_TIMESHIFT_SEEK, 0, 0, timeMs);
                boolean info = mHandlerThreadHandle.sendMessage(mess);
                Log.d(TAG, "onTimeShiftSeekTo sendMessage " + info);
            }
        }

        @Override
        public void onTimeShiftSetPlaybackParams(PlaybackParams params) {
            Log.i(TAG, "onTimeShiftSetPlaybackParams");
            if (mHandlerThreadHandle != null) {
                mHandlerThreadHandle.removeMessages(MSG_TIMESHIFT_PLAY_SET_PLAYBACK_PARAMS);
                Message mess = mHandlerThreadHandle.obtainMessage(MSG_TIMESHIFT_PLAY_SET_PLAYBACK_PARAMS, 0, 0, params);
                boolean info = mHandlerThreadHandle.sendMessage(mess);
                Log.d(TAG, "onTimeShiftSetPlaybackParams sendMessage " + info);
            }
        }

        @Override
        public long onTimeShiftGetStartPosition() {
            String comments = "";
            if (timeshiftRecorderState != RecorderState.STOPPED) {
                long truncated = playerGetElapsedAndTruncated()[1];
                long diff = PropSettingManager.getStreamTimeDiff();

                if (originalStartPosition != 0 && originalStartPosition != TvInputManager.TIME_SHIFT_INVALID_TIME) {
                    startPosition = originalStartPosition + truncated + diff;
                }
                comments = " timeshifting. " + "(truncated:" + truncated + ", diff:" + diff + ")ms";
            }
            Log.i(TAG, "startPosition:" + startPosition + ", as date = "
                    + ConvertSettingManager.convertLongToDate(startPosition)
                    + comments);
            return startPosition;
        }

        @Override
        public long onTimeShiftGetCurrentPosition() {
            String comments = "";
            if (SystemClock.elapsedRealtime() - mLastSeekRealtimeMs < mSeekStabilizationDurationMs) {
                Log.d(TAG, "currentPosition = " + mLastSeekPositionMs + "(seek target)");
                return mLastSeekPositionMs;
            }
            if (startPosition == 0) /* Playing back recorded program */ {
                if (playerState == PlayerState.PLAYING || playerState == PlayerState.BLOCKED) {
                    long e_t_l[] = playerGetElapsedAndTruncated();
                    long length = e_t_l[2];
                    currentPosition = e_t_l[0];
                    if ((length - currentPosition) < 1000) {
                        currentPosition = length;//use length if recorder length - current play position < 1s
                    }
                    comments = "playing back record program.";
                    if (length == 0 && e_t_l[3] == -1) {
                        currentPosition = getRecordedProgram(recordProgramUri).getRecordingDurationMillis();
                        comments = "playback has stopped.";
                    }
                } else if (playerState == PlayerState.STOPPED) {
                    currentPosition = getRecordedProgram(recordProgramUri).getRecordingDurationMillis();
                    comments = "playback has stopped.";
                }
            } else if (timeshiftRecorderState == RecorderState.RECORDING) {
                long e_t_l[] = playerGetElapsedAndTruncated();
                long elapsed = e_t_l[0];
                long length = e_t_l[2];
                long diff = PropSettingManager.getStreamTimeDiff();

                if ((length - elapsed) < 1000 && playSpeed < 0.0)
                    currentPosition = PropSettingManager.getCurrentStreamTime(true);
                else
                    currentPosition = elapsed + originalStartPosition + diff;
                comments = "timeshifting." + ", (elapsed:" + elapsed + ", (length:" + length
                        + ", (playSpeed:" + playSpeed + ", diff:" + diff + ")ms";
                if (length > 0) {
                    PropSettingManager.setProp(PropSettingManager.TIMESHIFT_DURATION_PROP, String.valueOf(length));
                }
            } else if (startPosition == TvInputManager.TIME_SHIFT_INVALID_TIME) {
                currentPosition = TvInputManager.TIME_SHIFT_INVALID_TIME;
                comments = "Invalid time.";
            } else {
                if (!mIsPip) {
                    currentPosition = PropSettingManager.getCurrentStreamTime(true);/*System.currentTimeMillis()*/
                } else {
                    currentPosition = PropSettingManager.getCurrentPipStreamTime(true);
                }
                comments = "live tv.";
            }
            Log.d(TAG, "currentPosition = " + currentPosition
                    + ", as date = " + ConvertSettingManager.convertLongToDate(currentPosition)
                    + ", " + comments);
            return currentPosition;
        }

        private RecordedProgram getRecordedProgram(Uri uri) {
            RecordedProgram recordedProgram = null;
            Cursor cursor = null;
            try {
                if (uri != null) {
                    cursor = outService.getContentResolver().query(
                            uri, RecordedProgram.PROJECTION, null, null, null);
                }
                while (null != cursor && cursor.moveToNext()) {
                    recordedProgram = RecordedProgram.fromCursor(cursor);
                }
            } catch (Exception e) {
                Log.e(TAG, "getRecordedProgram query Failed = " + e.getMessage());
            } finally {
                if (cursor != null) {
                    cursor.close();
                }
            }
            return recordedProgram;
        }

        @Override
        public boolean onKeyDown(int keyCode, KeyEvent event) {
            boolean used = false;

            Log.i(TAG, "onKeyDown " + event);
            if (mCiAuthenticatedStatus) {
                Log.i(TAG, "onKeyDown skip as ci Authentication");
                showToast(R.string.play_ci_authentication);
                return true;
            } else if (bKeyDisabled) {
                showToast(R.string.string_tune_update_not_touch_remote_tip);
                return true;
            }
            /* It's possible for a keypress to be registered before the overlay is created */
            if (mView == null) {
                used = super.onKeyDown(keyCode, event);
            } else {
                if (null != mGingaManager) {
                    if (mGingaManager.gingaOnKeyDown(keyCode, event)) {
                        Log.d(TAG, "onKeyDown key has handle by ginga Key :" + event);
                        return true;
                    }
                }
                if (mView.handleKeyDown(keyCode, event, mIsMhepAppStarted)) {
                    used = true;
                } else if ((keyCode == KeyEvent.KEYCODE_ZOOM_OUT) || (keyCode == KeyEvent.KEYCODE_TV_TELETEXT)) {
                    used = true;
                } else if (keyCode == KeyEvent.KEYCODE_MENU) {
                    if (FeatureUtil.isReferencePlusTv()) {
                        controlTTx(false, 0);//for clrv
                        used = false;
                    }
                } else if (isTeletextNeedKeyCode(keyCode)) {
                    if (playerIsTeletextOn()) {
                        used = true;
                    }
                } else {
                    used = super.onKeyDown(keyCode, event);
               }
            }
            return used;
        }

        @Override
        public boolean onKeyUp(int keyCode, KeyEvent event) {
            boolean used = false;
            Log.i(TAG, "onKeyUp " + event);
            if (mCiAuthenticatedStatus) {
                Log.i(TAG, "onKeyDown skip as ci Authentication");
                showToast(R.string.play_ci_authentication);
                return true;
            } else if (bKeyDisabled) {
                showToast(R.string.string_tune_update_not_touch_remote_tip);
                return true;
            }
            /* It's possible for a keypress to be registered before the overlay is created */
            if (mView == null) {
                used = super.onKeyUp(keyCode, event);
            } else {
                if (null != mGingaManager) {
                    if (mGingaManager.gingaOnKeyUp(keyCode, event)) {
                        Log.d(TAG, "onKeyUp key has handle by ginga Key :" + event);
                        return true;
                    }
                }
                if (mView.handleKeyUp(keyCode, event)) {
                    used = true;
                } else if ((keyCode == KeyEvent.KEYCODE_ZOOM_OUT) || (keyCode == KeyEvent.KEYCODE_TV_TELETEXT)) {
                    if (controlTTx(false, 0)) {
                        mMainHandle.removeMessages(MSG_SET_TELETEXT_MIX_NORMAL);
                        mMainHandle.sendEmptyMessage(MSG_SET_TELETEXT_MIX_NORMAL);
                        notifyTrackSelected(TvTrackInfo.TYPE_SUBTITLE, null);
                        if (FeatureUtil.getSupportTvInterActiveViewFramework()) {
                            sendTisToTiasCommand(ACTION_HBBTV_RELOAD_REGULAR_APP);
                        } else if (mHbbTvManager != null) {
                            reloadHbbTvApplication();
                        }
                    } else {
                        controlTTx(true, -1);
                        if (FeatureUtil.getSupportTvInterActiveViewFramework()) {
                            sendTisToTiasCommand(ACTION_HBBTV_CLOSE_TELETEXT_APP);
                        } else if (mHbbTvManager != null) {
                            closeHbbtvTeleTextApplication();
                        }
                        if (playerIsTeletextStarted()) {
                            notifyTrackSelected(TvTrackInfo.TYPE_SUBTITLE, playerGetSelectedTeleTextTrackId());
                        } else {
                            showToast(R.string.strNoTeletext);
                        }
                    }
                    used = true;
                } else if (isTeletextNeedKeyCode(keyCode)) {
                    if (playerIsTeletextOn()) {
                        dealTeletextKeyCode(keyCode);
                        used = true;
                    }
                } else {
                    used = super.onKeyUp(keyCode, event);
                }
            }
            return used;
        }

        private boolean  isNavigateKeyCode(int keyCode) {
            return  keyCode == KeyEvent.KEYCODE_DPAD_DOWN ||
                    keyCode == KeyEvent.KEYCODE_DPAD_LEFT ||
                    keyCode == KeyEvent.KEYCODE_DPAD_RIGHT ||
                    keyCode ==  KeyEvent.KEYCODE_DPAD_CENTER ||
                    keyCode == KeyEvent.KEYCODE_DPAD_UP;
        }
        private boolean isTeletextNeedKeyCode(int keyCode) {
            return keyCode == KeyEvent.KEYCODE_BACK ||
                    keyCode == KeyEvent.KEYCODE_CAPTIONS ||
                    keyCode == KeyEvent.KEYCODE_PROG_RED ||
                    keyCode == KeyEvent.KEYCODE_PROG_GREEN ||
                    keyCode == KeyEvent.KEYCODE_PROG_YELLOW ||
                    keyCode == KeyEvent.KEYCODE_PROG_BLUE ||
                    keyCode == KeyEvent.KEYCODE_CHANNEL_UP ||
                    keyCode == KeyEvent.KEYCODE_DPAD_UP ||
                    keyCode == KeyEvent.KEYCODE_CHANNEL_DOWN ||
                    keyCode == KeyEvent.KEYCODE_DPAD_DOWN ||
                    keyCode == KeyEvent.KEYCODE_DPAD_LEFT ||
                    keyCode == KeyEvent.KEYCODE_DPAD_RIGHT ||
                    keyCode == KeyEvent.KEYCODE_MEDIA_NEXT ||
                    keyCode == KeyEvent.KEYCODE_0 ||
                    keyCode == KeyEvent.KEYCODE_1 ||
                    keyCode == KeyEvent.KEYCODE_2 ||
                    keyCode == KeyEvent.KEYCODE_3 ||
                    keyCode == KeyEvent.KEYCODE_4 ||
                    keyCode == KeyEvent.KEYCODE_5 ||
                    keyCode == KeyEvent.KEYCODE_6 ||
                    keyCode == KeyEvent.KEYCODE_7 ||
                    keyCode == KeyEvent.KEYCODE_8 ||
                    keyCode == KeyEvent.KEYCODE_9 ||
                    keyCode == KeyEvent.KEYCODE_3D_MODE;
        }

        private void dealTeletextKeyCode(int keyCode) {
            switch (keyCode) {
                case KeyEvent.KEYCODE_BACK:
                    Log.d(TAG, "dealTeletextKeyCode close teletext");
                    controlTTx(false, 0);
                    notifyTrackSelected(TvTrackInfo.TYPE_SUBTITLE, null);
                    if (!mTeleTextMixNormal) {
                        mTeleTextMixNormal = true;
                        mView.setTeletextMix(TTX_MODE_NORMAL, isSubtitleCTL());
                        Message msg = mHandlerThreadHandle.obtainMessage(MSG_SET_RECTANGLE);
                        msg.arg1 = 0;
                        mHandlerThreadHandle.sendMessage(msg);

                    }
                    break;
                case KeyEvent.KEYCODE_PROG_RED:
                    Log.d(TAG, "dealTeletextKeyCode quick_navigate_1");
                    playerNotifyTeletextEvent(0);
                    break;
                case KeyEvent.KEYCODE_PROG_GREEN:
                    Log.d(TAG, "dealTeletextKeyCode quick_navigate_2");
                    playerNotifyTeletextEvent(1);
                    break;
                case KeyEvent.KEYCODE_PROG_YELLOW:
                    Log.d(TAG, "dealTeletextKeyCode quick_navigate_3");
                    playerNotifyTeletextEvent(2);
                    break;
                case KeyEvent.KEYCODE_PROG_BLUE:
                    Log.d(TAG, "dealTeletextKeyCode quick_navigate_4");
                    playerNotifyTeletextEvent(3);
                    break;
                case KeyEvent.KEYCODE_CHANNEL_UP:
                case KeyEvent.KEYCODE_DPAD_UP:
                    Log.d(TAG, "dealTeletextKeyCode next_page");
                    playerNotifyTeletextEvent(15);
                    break;
                case KeyEvent.KEYCODE_CHANNEL_DOWN:
                case KeyEvent.KEYCODE_DPAD_DOWN:
                    Log.d(TAG, "dealTeletextKeyCode previous_page");
                    playerNotifyTeletextEvent(16);
                    break;
                case KeyEvent.KEYCODE_DPAD_LEFT:
                    playerNotifyTeletextEvent(18);
                    break;
                case KeyEvent.KEYCODE_DPAD_RIGHT:
                    playerNotifyTeletextEvent(17);
                    break;
                case KeyEvent.KEYCODE_CAPTIONS:
                    playerNotifyTeletextEvent(31);
                    break;
                case KeyEvent.KEYCODE_MEDIA_NEXT:
                    if (mParameterManager != null)
                        mParameterManager.switchNextTextCharRegion();
                    break;
                case KeyEvent.KEYCODE_0:
                case KeyEvent.KEYCODE_1:
                case KeyEvent.KEYCODE_2:
                case KeyEvent.KEYCODE_3:
                case KeyEvent.KEYCODE_4:
                case KeyEvent.KEYCODE_5:
                case KeyEvent.KEYCODE_6:
                case KeyEvent.KEYCODE_7:
                case KeyEvent.KEYCODE_8:
                case KeyEvent.KEYCODE_9: {
                    final int TT_EVENT_0 = 4;
                    int number = keyCode - KeyEvent.KEYCODE_0;
                    Log.d(TAG, "dealTeletextKeyCode number = " + number);
                    playerNotifyTeletextEvent(number + TT_EVENT_0);
                    break;
                }
                case KeyEvent.KEYCODE_3D_MODE:
                    // SUBPAGE_MODE
                    playerNotifyTeletextEvent(33);
                    break;
                default:
                    break;
            }
        }

        /**************Ginga Interface for session****************/
        private boolean getRemGingaIgnoreAutoFlag() {
            return PropSettingManager.getBoolean(GINGA_IGNORE_AUTO_FLAG, false);
        }

        private void launchGinga(boolean pipFlag, Session session,IBinder windowToken, Rect frame) {
            if (pipFlag) {
                return;
            }
            if (SUPPORT_TIAS_GIGNA == mSupportGingaMethod) {
                TIASGingaSetting.getInstance().setWindowTokenToGinga(windowToken, frame);
            } else if ((SUPPORT_TIS_GIGNA == mSupportGingaMethod) && (PropSettingManager.getBoolean(GINGA_AUTH_FLAG, true))) {
                if (null != mGingaManager) {
                    boolean ignoreAutoFlag= getRemGingaIgnoreAutoFlag();
                    mGingaManager.gingaLaunch(session, windowToken, frame, ignoreAutoFlag);
                }
            } else {
                Log.e(TAG, "not install ginga app");
            }
        }

        private void terminateGinga(boolean pipFlag) {
            if (pipFlag) {
                return;
            }
            if (null != mGingaManager) {
                mGingaManager.gingaTerminate();
            }
            if (SUPPORT_TIAS_GIGNA == mSupportGingaMethod) {
                TIASGingaSetting.getInstance().unBindService();
            }
        }

        private void gingaNotifyUnselectTrack(int type) {
            if (mIsPip) {
                return;
            }
            if (null != mGingaManager) {
                mGingaManager.gingaNotifyTrackUnselect(type);
            }
        }

        private void gingaNotifySelectTrack(int type, String trackId) {
            if (mIsPip) {
                return;
            }

            TvTrackInfo tunedTrack = null;
            for (TvTrackInfo info : mTunedTracks) {
                if (info.getType() == type && info.getId().equals(trackId)) {
                    tunedTrack = info;
                    break;
                }
            }
            Log.d(TAG, "gingaNotifySelectTrack type : " + type + " trackId : " + trackId + " tunedTrack : " + tunedTrack);
            if (null != mGingaManager) {
                mGingaManager.gingaNotifyTrackSelect(type, tunedTrack);
            }
        }

        public void gingaNotifyTrackChange(final int type, final String trackId) {
            Log.d(TAG, "gingaNotifyTrackChange ginga track notify start type :" + type + " trackId : " + trackId);
            gingaNotifyUnselectTrack(type);
            gingaNotifySelectTrack(type, trackId);
            Log.d(TAG, "gingaNotifyTrackChange ginga track notify end");
        }

        protected final DtvkitGlueClient.SignalHandler mHandler = (signal, data) -> {
            {
                if (outService == null) {
                    return;
                }
                if (signal.equals("dispatchPidData")) {
                    //Log.d(TAG, "onSignal: " + signal + " : " + data);
                } else {
                    Log.i(TAG, "onSignal: " + signal + " : " + data);
                }

                if (signal.equals("stateOfdtvkit")) {
                   int state = data.optInt("state");
                   if (state < 0) {
                        runOnMainThread(this::releaseTvHardware);
                   } else {
                        // time gap for dtvkit initialize
                        mMainHandle.postDelayed(this::acquireTvHardware, 2000);
                   }
                } else if (signal.equals("PlayerStatusChanged")) {
                    String state = "off";
                    String type = "dvblive";
                    String dvbUri = "";
                    try {
                        state = data.getString("state");
                        type = data.getString("type");
                        dvbUri = data.optString("uri");
                    } catch (JSONException e) {
                        Log.e(TAG, e.getMessage());
                    }
                    if (mTunedChannel != null) {
                        if ((!mTuneInfo.isDTv && !type.equals("ATV"))
                            || (mTuneInfo.isDTv && type.equals("ATV"))) {
                            Log.i(TAG, "Ignore signal: " + state);
                            return;
                        }
                    }
                    Log.i(TAG, "signal: " + state);
                    switch (state) {
                        case "playing":
                        case "audio_only_playing":
                            /*
                             * type: "dvblive"         -> livetv streaming
                             * type: "dvbrecording"    -> dvr playback
                             * type: "dvbtimeshifting" -> timeshift streaming
                             */

                            //enable subtitle for:
                            //every live playing
                            //first playing state of timeshift and playback
                            boolean retuneSubtitle = mNeedReTuneSubtitle;
                            boolean subtitleSwitch = (1 == CaptionTool.getInstance().getSubtitleDefaultStatus());
                            Log.d(TAG, "subtitleSwitch :" + subtitleSwitch);

                            PlayerState oldplayerState = playerState;
                            playerState = PlayerState.PLAYING;
                            if (type.equals("dvblive")) {
                                if (mTunedChannel == null) {
                                    return;
                                }
                                if (mTuneInfo.update) {
                                    mTuneInfo.dvbUri = dvbUri;
                                    mTuneInfo.update = false;
                                    sendMsgTsUpdate(100);
                                }
                                if (state.equals("audio_only_playing")) {
                                    notifyVideoUnavailable(TvInputManager.VIDEO_UNAVAILABLE_REASON_AUDIO_ONLY);
                                } else {
                                    notifyVideoAvailable();
                                    Log.d(TAG, "onVideoAvailable & onContentAllowed callback to send");
                                    sendBundleToAppByTif(ConstantManager.KEY_TVINPUTINFO_VIDEO_CODEC, getRealVideoCodec());
                                }
                                notifyContentAllowed();

                                if (mIsPip) {
                                    Log.d(TAG, "dvblive PIP only need video status");
                                    return;
                                }
                                try {
                                    if (data.getJSONObject("content").getBoolean("is_av")) {
                                        timeshiftAvailable.setYes(false);
                                    } else {
                                        timeshiftAvailable.setNo(false);
                                    }
                                } catch (JSONException e) {
                                    Log.d(TAG, "playing is_av JSONException = " + e.getMessage());
                                }
                                if (mTunedChannel.getServiceType().equals(TvContract.Channels.SERVICE_TYPE_AUDIO_VIDEO)) {
                                    if (mHandlerThreadHandle != null) {
                                        mHandlerThreadHandle.removeMessages(MSG_CHECK_RESOLUTION);
                                        mHandlerThreadHandle.sendEmptyMessageDelayed(MSG_CHECK_RESOLUTION, MSG_CHECK_RESOLUTION_PERIOD);//check resolution later
                                    }
                                }
                                if (mHandlerThreadHandle != null) {
                                    mHandlerThreadHandle.removeMessages(MSG_GET_SIGNAL_STRENGTH);
                                    mHandlerThreadHandle.sendEmptyMessageDelayed(MSG_GET_SIGNAL_STRENGTH, MSG_GET_SIGNAL_STRENGTH_PERIOD);//check signal per 1s
                                    mHandlerThreadHandle.removeMessages(MSG_UPDATE_TRACK_INFO);
                                    mHandlerThreadHandle.sendEmptyMessageDelayed(MSG_UPDATE_TRACK_INFO, MSG_UPDATE_TRACK_INFO_DELAY);
                                }
                                if (null != mGingaManager) {
                                    mGingaManager.gingaNotifySignalRecover();
                                }
                                // TV-207553: dvbrecording below ANDs retuneSubtitle with
                                // the actual current subtitle state only when this is not
                                // the first "playing" for this PlayerState (oldplayerState
                                // already PLAYING), to avoid overriding the default
                                // on-for-first-playback behavior; dvblive never did this at
                                // all, so a transient scrambled->playing recovery on the
                                // same channel (no real channel change, e.g. a CI+/CAS key
                                // rotation) could force subtitles back on even after an
                                // HbbTV app explicitly closed them via
                                // selectComponent(SUBTITLE)/overrideComponentSelection.
                                // Gate on the same oldplayerState check dvbrecording uses,
                                // so first-playback default-on behavior is unaffected.
                                if (oldplayerState == PlayerState.PLAYING) {
                                    retuneSubtitle &= playerGetSubtitlesOn();
                                }
                            } else if (type.equals("dvbrecording")) {
                                if (oldplayerState != PlayerState.PLAYING) {
                                    Message msg = mMainHandle.obtainMessage(MSG_BLOCK_MUTE_OR_UNMUTE, 0, 0);
                                    mHandlerThreadHandle.sendMessage(msg);
                                } else {
                                    retuneSubtitle &= playerGetSubtitlesOn();
                                }
                                startPosition = originalStartPosition = 0; // start position is always 0 when playing back recorded program
                                currentPosition = playerGetElapsedAndTruncated(data)[0];
                                Log.i(TAG, "dvbrecording currentPosition = " + currentPosition
                                        + "as date = " + ConvertSettingManager.convertLongToDate(startPosition));
                                if (oldplayerState != PlayerState.PLAYING) {
                                    Message msg = mMainHandle.obtainMessage(MSG_BLOCK_MUTE_OR_UNMUTE, 0, 0);
                                    mHandlerThreadHandle.sendMessage(msg);
                                    runOnMainThread(() -> {
                                        notifyTimeShiftStatusChanged(TvInputManager.TIME_SHIFT_STATUS_AVAILABLE);
                                    });
                                } else {
                                    retuneSubtitle = playerGetSubtitlesOn();
                                }
                            } else if (type.equals("dvbtimeshifting")) {
                                if (mTunedChannel == null) {
                                    return;
                                }
                                if (state.equals("audio_only_playing")) {
                                    notifyVideoUnavailable(TvInputManager.VIDEO_UNAVAILABLE_REASON_AUDIO_ONLY);
                                } else {
                                    notifyVideoAvailable();
                                    notifyContentAllowed();
                                }

                                JSONObject content = data.optJSONObject("content");
                                if (content != null) {
                                    int elapsed = content.optInt("elapsed");
                                    int length = content.optInt("length");
                                    if (elapsed > 0 || length > 0) {
                                        //not the first time into timeshift
                                        retuneSubtitle &= playerGetSubtitlesOn();
                                        Log.d(TAG, "Not the first playing state of timeshift, subtitle state:" + retuneSubtitle);
                                    }
                                }
                            } else {
                                notifyContentAllowed();
                                if (type.equals("ATV")) {
                                    setBlockMute(false);
                                    updateAtvRatingData(data);
                                }
                                notifyVideoAvailable();
                            }
                            if (mCaptionEnabled && mTuneInfo.isDTv && retuneSubtitle && subtitleSwitch) {
                                playerSetSubtitlesOn(true);
                            } else {
                                playerSetSubtitlesOn(false);
                            }
                            sendUpdateTrackMsg();
                            if (mMainHandle != null) {
                                mMainHandle.removeMessages(MSG_EVENT_SHOW_HIDE_OVERLAY);
                                Message msg = mMainHandle.obtainMessage(MSG_EVENT_SHOW_HIDE_OVERLAY);
                                msg.arg1 = 1;
                                mMainHandle.sendMessageDelayed(msg, 100);
                            }
                            break;
                        case "blocked":
                            if (mTuneInfo.update) {
                                mTuneInfo.dvbUri = dvbUri;
                                mTuneInfo.update = false;
                                sendMsgTsUpdate(100);
                            }
                            boolean isAtv = type.equals("ATV");
                            boolean isAtsc = DtvkitHelper.getDtvSystem() == DtvkitHelper.DTV_SYS_ATSC;
                            boolean isIsdb = false;
                            if (mTunedChannel != null && mTunedChannel.getType() != null) {
                                isIsdb = mTunedChannel.getType().startsWith("TYPE_ISDB");
                            }
                            playerState = PlayerState.BLOCKED;
                            if (mMainHandle != null) {
                                mMainHandle.removeMessages(MSG_EVENT_SHOW_HIDE_OVERLAY);
                                Message msg = mMainHandle.obtainMessage(MSG_EVENT_SHOW_HIDE_OVERLAY);
                                msg.arg1 = 0;
                                mMainHandle.sendMessageDelayed(msg, 0);
                                mMainHandle.removeMessages(MSG_SET_TELETEXT_MIX_NORMAL);
                                mMainHandle.sendEmptyMessage(MSG_SET_TELETEXT_MIX_NORMAL);
                            }
                            if (!mIsPip) {
                                playerSetSubtitlesOn(false);
                            }
                            if (type.equals("dvbrecording")) {
                                if (mMainHandle != null) {
                                    Message msg = mMainHandle.obtainMessage(MSG_BLOCK_MUTE_OR_UNMUTE, 1, 0);
                                    mHandlerThreadHandle.sendMessage(msg);
                                }
                                if (startPosition == TvInputManager.TIME_SHIFT_INVALID_TIME) {
                                    startPosition = originalStartPosition = 0; // start position is always 0 when playing back recorded program
                                    currentPosition = playerGetElapsedAndTruncated(data)[0];
                                    Log.i(TAG, "dvbrecording currentPosition = " + currentPosition
                                            + "as date = " + ConvertSettingManager.convertLongToDate(startPosition));
                                    runOnMainThread(() -> {
                                        notifyTimeShiftStatusChanged(TvInputManager.TIME_SHIFT_STATUS_AVAILABLE);
                                    });
                                }
                            } else {
                                if (mHandlerThreadHandle != null) {
                                    mHandlerThreadHandle.removeMessages(MSG_GET_SIGNAL_STRENGTH);
                                    mHandlerThreadHandle.sendEmptyMessageDelayed(MSG_GET_SIGNAL_STRENGTH, MSG_GET_SIGNAL_STRENGTH_PERIOD);
                                }
                            }
                            ContentRatingSystem system = mContentRatingsManager
                                .getContentRatingSystem("com.android.tv" + "/" + mCurrentRatingSystem);
                            if (isAtv) {
                                setBlockMute(true);
                                int region = data.optInt("region", 0);
                                String rating_system = data.optString("rating_system","");
                                int value = data.optInt("value", 0);

                                TvContentRating locked_rating =
                                            ContentRatingAtscManager.createRating(region, rating_system, value, mRrt5DataBaseManager);

                                if (locked_rating != null) {
                                    updateAtvRatingData(data);
                                    notifyContentBlocked(locked_rating);
                                } else {
                                    notifyContentBlocked(TvContentRating.UNRATED);
                                }
                            } else if (isAtsc) {
                                int rating = data.optInt("value", 0);
                                int region = data.optInt("region", 0);
                                int dimensionId = data.optInt("dimension", 0);
                                int major_cn = data.optInt("major_cn", -1);
                                String rating_system = null;
                                if (region >= 5) {
                                    rating_system = (major_cn == -1)
                                            ? mRrt5DataBaseManager.getDimsNameById(dimensionId)
                                            : mRrt5DataBaseManager.getDimsName(major_cn, dimensionId);
                                } else {
                                    rating_system = data.optString("rating_system", "US_TV");
                                }
                                //Log.d(TAG, "isAtsc blocked region: " + region + ", rating_system: " + rating_system + ", rating: " + rating);
                                TvContentRating locked_rating =
                                        ContentRatingAtscManager.createRating(region, rating_system, rating, mRrt5DataBaseManager);
                                if (locked_rating != null) {
                                    notifyContentBlocked(locked_rating);
                                } else {
                                    notifyContentBlocked(TvContentRating.UNRATED);
                                }
                            } else if (isIsdb) {
                                int ratingAge = data.optInt("rating", 0);
                                Object content = data.opt("content");
                                int contentValue = content instanceof Integer ? (int) content : 0;
                                if (ratingAge <= 0 && contentValue == 0) {
                                    notifyContentBlocked(TvContentRating.UNRATED);
                                    return;
                                }
                                if (ratingAge > 0 && system != null) {
                                    String nameFromSystem = system.getRatedNameByAge(ratingAge);
                                    if (!TextUtils.isEmpty(nameFromSystem)
                                            && !TextUtils.isDigitsOnly(nameFromSystem)) {
                                        TvContentRating ageRating = TvContentRating.createRating(
                                                "com.android.tv",
                                                mCurrentRatingSystem,
                                                nameFromSystem,
                                                (String) null
                                        );
                                        notifyContentBlocked(ageRating);
                                        return;
                                    }
                                }
                                int userIndex = getParentalControlContentIndex();
                                if (userIndex > 0) {
                                    String contentRatingName = null;
                                    if ((userIndex & 0x1) != 0 && (contentValue & 0x1) != 0) {
                                        contentRatingName = "D";
                                    } else if ((userIndex & 0x4) != 0 && (contentValue & 0x4) != 0) {
                                        contentRatingName = "S";
                                    } else if ((userIndex & 0x2) != 0 && (contentValue & 0x2) != 0) {
                                        contentRatingName = "V";
                                    }
                                    if (contentRatingName != null) {
                                        TvContentRating contentRating =
                                                TvContentRating.createRating(
                                                        "com.android.tv",
                                                        "Content Ratings",
                                                        mCurrentRatingSystem + "_" + contentRatingName,
                                                        (String) null
                                                );
                                        notifyContentBlocked(contentRating);
                                        return;
                                    }
                                }
                                notifyContentBlocked(TvContentRating.UNRATED);
                            } else {
                                int ratingAge = data.optInt("rating", 4);
                                String Rating = String.format(Locale.UK, "DVB_%d", ratingAge);
                                if (system != null) {
                                    String ratedName = system.getRatedNameByAge(ratingAge);
                                    if (TextUtils.isDigitsOnly(ratedName)) {
                                        ratedName = Rating;
                                    }
                                    notifyContentBlocked(TvContentRating.createRating(
                                            "com.android.tv", mCurrentRatingSystem, ratedName));
                                } else {
                                    notifyContentBlocked(TvContentRating.createRating(
                                            "com.android.tv", "DVB", Rating));
                                }
                            }
                            break;
                        case "badsignal":
                            writeSysFs("/sys/class/input_filter/filter_mode", "0");
                            MediaPlayerUtil.getInstance(getApplicationContext()).destroy();
                            notifyVideoUnavailable(TvInputManager.VIDEO_UNAVAILABLE_REASON_WEAK_SIGNAL);
                            if (mIsPip) {
                                Log.d(TAG, "badsignal PIP only need video status");
                                return;
                            }
                            boolean isTeleOn = playerIsTeletextOn();
                            playerSetSubtitlesOn(false);
                            if (isTeleOn) {
                                playerSetTeletextOn(false, -1);
                                notifyTrackSelected(TvTrackInfo.TYPE_SUBTITLE, null);
                                Log.d(TAG, "close teletext when badsignal received");
                            }
                            if (mMainHandle != null) {
                                mMainHandle.removeMessages(MSG_SET_TELETEXT_MIX_NORMAL);
                                mMainHandle.sendEmptyMessage(MSG_SET_TELETEXT_MIX_NORMAL);
                                mMainHandle.post(() -> { if (mView != null) mView.hideEWBSAlarmView(); });
                            }
                            sendUpdateTrackMsg();
                            if (null != mGingaManager) {
                                mGingaManager.gingaNotifySignalLost();
                            }
                            break;
                        case "off":
                            if (mIsPip) {
                                return;
                            }
                            if (timeshiftRecorderState != RecorderState.STOPPED) {
                                stopTimeshiftRecordingInSession(false);
                                timeshiftRecorderState = RecorderState.STOPPED;
                                notifyTimeShiftStatusChanged(TvInputManager.TIME_SHIFT_STATUS_UNAVAILABLE);
                            }
                            playerState = PlayerState.STOPPED;
                            if (recordProgramUri != null) {
                                /*trigger the playback exit*/
                                currentPosition = getRecordedProgram(recordProgramUri).getRecordingDurationMillis();
                            }
                            if (mMainHandle != null) {
                                mMainHandle.post(() -> { if (mView != null) mView.hideEWBSAlarmView(); });
                            }
                            MediaPlayerUtil.getInstance(getApplicationContext()).destroy();
                            sendBundleToAppByTif(ConstantManager.EVENT_PLAY_STOP, new Bundle());
                            break;
                        case "starting":
                            boolean isAv = true;
                            try {
                                isAv = data.getJSONObject("content").getBoolean("is_av");
                            } catch (JSONException e) {
                                Log.d(TAG, "starting is_av JSONException = " + e.getMessage());
                                return;
                            }
                            playerState = PlayerState.STARTING;
                            if (mTunedChannel != null) {
                                if (!isAv) {
                                    boolean isDateService = TvContractUtils.getBooleanFromChannelInternalProviderData(
                                        mTunedChannel, Channel.KEY_IS_DATA_SERVICE, false);
                                    Log.d(TAG, "isAv=false can not play well! isDateService : " + isDateService);
                                    if (isDateService) {
                                        Bundle msg = new Bundle();
                                        msg.putInt("tune_video_unavailable", 8);
                                        notifyTvMessage(TvInputManager.TV_MESSAGE_TYPE_OTHER, msg);
                                        mHandlerThreadHandle.sendEmptyMessageDelayed(MSG_DATA_SERVICE_EVENT, MSG_DATA_SERVICE_EVENT_PERIOD);
                                    } else {
                                        sendBundleToAppByTif("signal_is_not_av", null);
                                    }
                                }
                            } else {
                                Log.d(TAG, "on signal starting null mTunedChannel");
                            }
                            if (mMainHandle != null) {
                                mMainHandle.removeMessages(MSG_EVENT_SHOW_HIDE_OVERLAY);
                                Message msg = mMainHandle.obtainMessage(MSG_EVENT_SHOW_HIDE_OVERLAY);
                                msg.arg1 = 1;
                                mMainHandle.sendMessageDelayed(msg, 100);
                            }
                            sendUpdateTrackMsg();
                            break;
                        case "scambled":
                            Log.i(TAG, "** scrambled **");
                            playerState = PlayerState.SCRAMBLED;
                            if (mMainHandle != null) {
                                mMainHandle.sendEmptyMessage(MSG_SHOW_BLOCKED_TEXT);
                            } else {
                                Log.d(TAG, "mMainHandle is null");
                            }
                            sendBundleToAppByTif("signal_scrambled_service", null);
                            if (FeatureUtil.isReferencePlusTv()) {
                                notifyVideoUnavailable(TvInputManager.VIDEO_UNAVAILABLE_REASON_CAS_UNKNOWN);
                            }
                            if (mHandlerThreadHandle != null) {
                                mHandlerThreadHandle.removeMessages(MSG_GET_SIGNAL_STRENGTH);
                                mHandlerThreadHandle.sendEmptyMessageDelayed(MSG_GET_SIGNAL_STRENGTH, MSG_GET_SIGNAL_STRENGTH_PERIOD);
                            }
                            break;
                        case "not_running":
                            Log.i(TAG, "** not_running **");
                            sendBundleToAppByTif("signal_invalid_service", null);
                            break;
                        case "nodata":
                            boolean isDateService = TvContractUtils.getBooleanFromChannelInternalProviderData(
                                    mTunedChannel, Channel.KEY_IS_DATA_SERVICE, false);
                            if (isDateService) {
                                Bundle msg = new Bundle();
                                msg.putInt("tune_video_unavailable", 8);
                                notifyTvMessage(TvInputManager.TV_MESSAGE_TYPE_OTHER, msg);
                                mHandlerThreadHandle.sendEmptyMessageDelayed(MSG_DATA_SERVICE_EVENT, MSG_DATA_SERVICE_EVENT_PERIOD);
                            } else if (TvContract.Channels.TYPE_ISDB_T.equals(EpgSyncJobService.getChannelTypeFilter())) {
                                sendBundleToAppByTif("signal_no_data", null);
                            }
                            if (FeatureUtil.isReferencePlusTv()) {
                                notifyVideoUnavailable(TvInputManager.VIDEO_UNAVAILABLE_REASON_UNKNOWN);
                            }
                            break;
                        case "rating":
                            updateAtvRatingData(data);
                            break;
                        default:
                            Log.i(TAG, "Unhandled state: " + state);
                            break;
                    }
                } else if (signal.equals("PlayerTimeshiftRecorderStatusChanged")) {
                    switch (playerGetTimeshiftRecorderState(data)) {
                        case "recording":
                            if (timeshiftRecorderState != RecorderState.RECORDING) {
                                timeshiftRecorderState = RecorderState.RECORDING;
                                runOnMainThread(() -> {
                                    PropSettingManager.setProp(PropSettingManager.TIMESHIFT_DURATION_PROP, "0");
                                    startPosition = /*System.currentTimeMillis()*/PropSettingManager.getCurrentStreamTime(true);
                                    originalStartPosition = PropSettingManager.getCurrentStreamTime(false);//keep the original time
                                    Log.i(TAG, "recording originalStartPosition as date = "
                                        + ConvertSettingManager.convertLongToDate(originalStartPosition)
                                        + ", startPosition = "
                                        + ConvertSettingManager.convertLongToDate(startPosition));
                                    notifyTimeShiftStatusChanged(TvInputManager.TIME_SHIFT_STATUS_AVAILABLE);
                                });
                            }
                            break;
                        case "off":
                            timeshiftRecorderState = RecorderState.STOPPED;
                            PropSettingManager.setProp(PropSettingManager.TIMESHIFT_DURATION_PROP, "0");
                            tryStopTimeshifting(); // stop if "off" is not caused by user behaviour
                            startPosition = originalStartPosition = TvInputManager.TIME_SHIFT_INVALID_TIME;
                            notifyTimeShiftStatusChanged(TvInputManager.TIME_SHIFT_STATUS_UNAVAILABLE);
                            playerSetSubtitlesOn(false);
                            playerStopTeletext();
                            break;
                    }
                } else if (signal.equals("RecordingStatusChanged")) {
                    JSONArray activeRecordings = recordingGetActiveRecordings(data);

                    if (activeRecordings != null && activeRecordings.length() < numRecorders &&
                            timeshiftRecorderState == RecorderState.STOPPED) {
                        timeshiftAvailable.setYes();
                    }

                    if (checkActiveRecordings(activeRecordings,
                            new Predicate<JSONObject>() {
                                @Override
                                public boolean test(JSONObject recording) {
                                    if (TextUtils.equals(recording.optString("serviceuri", "null"), getChannelInternalDvbUri(mTunedChannel))
                                            && FeatureUtil.getFeatureSupportRecordAVServiceOnly()
                                            && !recording.optBoolean("is_av", true)) {
                                        return true;
                                    }
                                    return false;
                                }
                            })) {
                        Log.i(TAG, "timeshift stopped due to non-AV Service, feature rec_av_only enabled.");

                        Bundle event = new Bundle();
                        event.putString(ConstantManager.KEY_INFO, "not allowed to record a non-av service");
                        notifySessionEvent(ConstantManager.EVENT_RESOURCE_BUSY, event);

                        /*timeshiftAvailable will be disabled further in this tune*/
                        timeshiftAvailable.disable();

                        boolean return_to_livetv = timeshiftRecorderState != RecorderState.STOPPED;
                        if (return_to_livetv) {
                            Log.i(TAG, "stopping timeshift [return live:" + return_to_livetv + "]");
                            stopTimeshiftRecordingInSession(return_to_livetv);
                        }
                        timeshiftRecorderState = RecorderState.STOPPED;
                        mIsTimeshiftingPlayed = false;
                    }
                } else if (signal.equals("DvbUpdatedEventPeriods")) {
                    Log.i(TAG, "DvbUpdatedEventPeriods");
                    checkAndUpdateLcn();
                    int dvbSource = getCurrentDvbSource();
                    EpgSyncJobService.setChannelTypeFilter(TvContractUtils.dvbSourceToChannelTypeString(dvbSource));
                    Intent intent = new Intent(outService, DtvkitEpgSync.class);
                    intent.putExtra("inputId", mInputId);
                    intent.putExtra(EpgSyncJobService.BUNDLE_KEY_SYNC_NEED_UPDATE_CHANNEL, false);
                    intent.putExtra(EpgSyncJobService.BUNDLE_KEY_SYNC_CURRENT_PLAY_CHANNEL_ID, mTunedChannel != null ? mTunedChannel.getId() : -1);
                    try {
                        intent.putExtra(EpgSyncJobService.BUNDLE_KEY_SYNC_SEARCHED_FREQUENCY, data.getInt("frequency"));
                    } catch (Exception e) {

                    }
                    intent.putExtra(EpgSyncJobService.BUNDLE_KEY_SYNC_FROM, TAG);
                        startService(intent);
                } else if (signal.equals("DvbUpdatedEventNow")) {
                    Log.i(TAG, "DvbUpdatedEventNow");
                    checkAndUpdateLcn();
                    sendMsgChannelRatingUpdate();
                    int dvbSource = getCurrentDvbSource();
                    EpgSyncJobService.setChannelTypeFilter(TvContractUtils.dvbSourceToChannelTypeString(dvbSource));
                    Intent intent = new Intent(outService, DtvkitEpgSync.class);
                    intent.putExtra("inputId", mInputId);
                    intent.putExtra(EpgSyncJobService.BUNDLE_KEY_SYNC_NEED_UPDATE_CHANNEL, false);
                    intent.putExtra(EpgSyncJobService.BUNDLE_KEY_SYNC_CURRENT_PLAY_CHANNEL_ID, mTunedChannel != null ? mTunedChannel.getId() : -1);
                    intent.putExtra(EpgSyncJobService.BUNDLE_KEY_SYNC_SEARCHED_FREQUENCY, data.optInt("frequency"));
                    intent.putExtra(EpgSyncJobService.BUNDLE_KEY_SYNC_FROM, signal);
                        startService(intent);
                } else if (signal.equals("CiTuneServiceInfo")) {
                    //tuned by dtvkit directly and then notify app
                    int s_id = 0, t_id = 0, onet_id = 0;
                    String tune_type = "";
                    int tune_quietly = 0;
                    try {
                        s_id = data.getInt("s_id");
                        t_id = data.getInt("t_id");
                        onet_id = data.getInt("onet_id");
                        tune_type = data.getString("tune_type");
                        tune_quietly = data.getInt("tune_quietly");
                    } catch (JSONException e) {
                        Log.e(TAG, "CiTuneServiceInfo JSONException = " + e.getMessage());
                    }
                    if (ConstantManager.VALUE_CI_PLUS_TUNE_TYPE_SERVICE.equals(tune_type)) {
                        Log.d(TAG, "CiTuneServiceInfo s_id " + s_id + " t_id " + t_id + " onet_id " + onet_id + " tune_type " + tune_type);
                        Channel foundChannelById = TvContractUtils.getChannelByNetworkTransportServiceId(outService.getContentResolver(), onet_id, t_id, s_id);
                        if (foundChannelById != null) {
                            if (FeatureUtil.isReferencePlusTv()) {
                                if (tune_quietly != 1) {
                                    notifyChannelRetuned(TvContract.buildChannelUri(foundChannelById.getId()));
                                } else  {
                                    Log.d(TAG, "CiTuneServiceInfo tune_quietly");
                                }
                            } else {
                                Bundle channelBundle = new Bundle();
                                channelBundle.putString(ConstantManager.CI_PLUS_COMMAND, ConstantManager.VALUE_CI_PLUS_COMMAND_HOST_CONTROL);
                                channelBundle.putString(ConstantManager.VALUE_CI_PLUS_TUNE_TYPE, ConstantManager.VALUE_CI_PLUS_TUNE_TYPE_SERVICE);
                                channelBundle.putLong(ConstantManager.VALUE_CI_PLUS_CHANNEL, foundChannelById.getId());
                                channelBundle.putInt(ConstantManager.VALUE_CI_PLUS_TUNE_QUIETLY, tune_quietly);
                                sendBundleToAppByTif(ConstantManager.ACTION_CI_PLUS_INFO, channelBundle);
                            }
                        } else {
                            Log.d(TAG, "CiTuneServiceInfo hasn't found such channel");
                        }
                    } else if (ConstantManager.VALUE_CI_PLUS_TUNE_TYPE_TRANSPORT.equals(tune_type)) {
                        Log.d(TAG, "CiTuneServiceInfo s_id transport_tune");
                        Bundle channelBundle = new Bundle();
                        channelBundle.putString(ConstantManager.CI_PLUS_COMMAND, ConstantManager.VALUE_CI_PLUS_COMMAND_HOST_CONTROL);
                        channelBundle.putString(ConstantManager.VALUE_CI_PLUS_TUNE_TYPE, ConstantManager.VALUE_CI_PLUS_TUNE_TYPE_TRANSPORT);
                        channelBundle.putLong(ConstantManager.VALUE_CI_PLUS_CHANNEL, -1);
                        channelBundle.putInt(ConstantManager.VALUE_CI_PLUS_TUNE_QUIETLY, 0);
                        sendBundleToAppByTif(ConstantManager.ACTION_CI_PLUS_INFO, channelBundle);
                    }
                } else if (signal.equals("CIPLUS_HAS_TRICK_CONTROL")) {
                    Bundle playbackBundle = new Bundle();
                    playbackBundle.putString(ConstantManager.CI_PLUS_COMMAND, ConstantManager.VALUE_CI_PLUS_COMMAND_TRICK_CONTROL);
                    sendBundleToAppByTif(ConstantManager.ACTION_CI_PLUS_INFO, playbackBundle);
                } else if (signal.equals("ignore_input")) {
                    //tell app to disable key event
                    try {
                        // String event = data.getString("data");
                        Log.d(TAG, "System is doing " + " can not handle user input");
                        Bundle inputBundle = new Bundle();
                        inputBundle.putString(ConstantManager.CI_PLUS_COMMAND, ConstantManager.VALUE_CI_PLUS_COMMAND_IGNORE_INPUT);
                        // inputBundle.putString(ConstantManager.VALUE_CI_PLUS_EVENT_DETAIL, event);
                        sendBundleToAppByTif(ConstantManager.ACTION_CI_PLUS_INFO, inputBundle);
                        mCiAuthenticatedStatus = true;
                        writeSysFs("/sys/class/input_filter/filter_mode", "1");
                    } catch (Exception e) {
                        Log.d(TAG, "IgnoreUserInput Exception = " + e.getMessage());
                    }
                } else if (signal.equals("receive_input")) {
                    //tell app to key event can work normally
                    try {
                        Log.d(TAG, "Work complete, input can received now");
                        Bundle inputBundle = new Bundle();
                        inputBundle.putString(ConstantManager.CI_PLUS_COMMAND, ConstantManager.VALUE_CI_PLUS_COMMAND_RECEIVE_INPUT);
                        sendBundleToAppByTif(ConstantManager.ACTION_CI_PLUS_INFO, inputBundle);
                        mCiAuthenticatedStatus = false;
                        writeSysFs("/sys/class/input_filter/filter_mode", "0");
                    } catch (Exception e) {
                        Log.d(TAG, "IgnoreUserInput Exception = " + e.getMessage());
                    }
                } else if (signal.equals("PvrPlaybackStatus")
                        || signal.equals("playback_camid_mismatch")
                        || signal.equals("playback_license_timeout")
                        || signal.equals("playback_license_received_after_timeout")) {
                    //Ciplus notify that PVR can't play
                    Bundle playbackBundle = new Bundle();
                    playbackBundle.putString(ConstantManager.CI_PLUS_COMMAND, ConstantManager.VALUE_CI_PLUS_COMMAND_PVR_PLAYBACK_STATUS);
                    playbackBundle.putString("playback", data.optString("playback", ""));
                    playbackBundle.putInt("errcode", data.optInt("errcode", 0));
                    sendBundleToAppByTif(ConstantManager.ACTION_CI_PLUS_INFO, playbackBundle);
                } else if (signal.equals("content_protection")
                        || signal.equals("no_content_protection")) {
                    Bundle playbackBundle = new Bundle();
                    playbackBundle.putString(ConstantManager.CI_PLUS_COMMAND, ConstantManager.VALUE_CI_PLUS_COMMAND_ECI_CONTENT_PROTECTION);
                    playbackBundle.putBoolean("is_content_protection", signal.equals("content_protection"));
                    sendBundleToAppByTif(ConstantManager.ACTION_CI_PLUS_INFO, playbackBundle);
                } else if (signal.equals("trick_limit")) {
                    //Ciplus notify that can't FF/FB when PVR play
                    Bundle playbackBundle = new Bundle();
                    playbackBundle.putString(ConstantManager.CI_PLUS_COMMAND, ConstantManager.VALUE_CI_PLUS_COMMAND_TRICK_LIMIT);
                    playbackBundle.putString("trick_limit", data.optString("trick_limit", ""));
                    playbackBundle.putInt("trick_limit", data.optInt("errcode", 0));
                    sendBundleToAppByTif(ConstantManager.ACTION_CI_PLUS_INFO, playbackBundle);
                } else if (signal.equals("pvr start failed")) {
                    //Ciplus notify that can't PVR
                    Bundle playbackBundle = new Bundle();
                    playbackBundle.putString(ConstantManager.CI_PLUS_COMMAND, ConstantManager.VALUE_CI_PLUS_COMMAND_DO_PVR_LIMITED);
                    playbackBundle.putString("do_pvr_limited", data.optString("do_pvr_limited", ""));
                    playbackBundle.putInt("do_pvr_limited", data.optInt("errcode", 0));
                    sendBundleToAppByTif(ConstantManager.ACTION_CI_PLUS_INFO, playbackBundle);
                } else if (signal.equals("DvbUpdatedService")) {
                    sendMsgTryStopTimeshift(0);
                } else if (signal.equals("DvbUpdatedChannelData")) {
                    Log.i(TAG, "DvbUpdatedChannelData");
                    //check trackInfo update
                    sendUpdateTrackMsg();
                } else if (signal.equals("MhegAppStarted")) {
                    Log.i(TAG, "MhegAppStarted");
                    mIsMhepAppStarted = true;
                    if (mTunedChannel != null) {
                        if (mTunedChannel.getServiceType().equals(TvContract.Channels.SERVICE_TYPE_AUDIO)) {
                            notifyVideoUnavailable(TvInputManager.VIDEO_UNAVAILABLE_REASON_AUDIO_ONLY);
                        } else {
                            notifyVideoAvailable();
                        }
                    } else {
                        Log.d(TAG, "on signal MhegAppStarted null mTunedChannel");
                    }
                } else if (signal.equals("AppVideoPosition")) {
                   if (mHandlerThreadHandle != null) {
                       mHandlerThreadHandle.sendEmptyMessageDelayed(MSG_CHECK_RESOLUTION, MSG_CHECK_RESOLUTION_PERIOD);
                   }
                } else if (signal.equals("PlayerVideoChanged")) {
                    if (mHandlerThreadHandle != null) {
                        mHandlerThreadHandle.sendEmptyMessageDelayed(MSG_CHECK_VIDEO_CODEC, MSG_CHECK_VIDEO_CODEC_PERIOD);
                    }
                } else if (signal.equals("ServiceRetuned")) {
                   String dvbUri = "";
                   Channel channel;
                   Uri retuneUri;
                   boolean found = false;
                   int i;
                   long id=0;
                   try {
                      dvbUri= data.getString("uri");
                   } catch (JSONException ignore) {
                   }
                   Log.i(TAG, "ServiceRetuned " + dvbUri);
                   //find the channel URI that matches the dvb uri of the retune
                   channel = TvContractUtils.getChannelWithDvbUri(mContentResolver, mInputId, dvbUri);
                   if (channel != null) {
                       found = true;
                       id = channel.getId();
                   }
                   if (found)
                   {
                      //rebuild the Channel URI from the current channel + the new ID
                      retuneUri = Uri.parse("content://android.media.tv/channel");
                      retuneUri = ContentUris.withAppendedId(retuneUri,id);
                      Log.i(TAG, "retune to " + retuneUri);

                      if (mHandlerThreadHandle != null) {
                          mHandlerThreadHandle.obtainMessage(MSG_ON_TUNE, 1/*mhegTune*/, 0, retuneUri).sendToTarget();
                      }
                   }
                   //else
                   //{
                      //if we couldn't find the channel uri for some reason,
                      // try restarting MHEG on the new service anyway
                      //mhegSuspend();
                      //mhegStartService(dvbUri);
                      //dealt in message queue
                      //if (mHandlerThreadHandle != null) {
                      //    mHandlerThreadHandle.obtainMessage(MSG_START_MHEG5, 1/*mhegSupend*/, 0, dvbUri).sendToTarget();
                      //}
                   //}
                } else if (signal.equals("RecordingDiskFull")) {
                    if (timeshiftRecorderState != RecorderState.STOPPED) {
                        /*free disk space exceeds the property's setting*/
                        Bundle event = new Bundle();
                        event.putString(ConstantManager.KEY_INFO, "Stop timeshift due to insufficient storage");
                        notifySessionEvent(ConstantManager.EVENT_RESOURCE_BUSY, event);
                    }
                } else if (signal.equals("RecordingsDiskRm")) {
                    tryStopTimeshifting();
                } else if (signal.equals("tt_mix_separate")) {
                    mMainHandle.sendEmptyMessage(MSG_SET_TELETEXT_MIX_SEPARATE);
                } else if (signal.equals("tt_mix_normal")) {
                    mMainHandle.sendEmptyMessage(MSG_SET_TELETEXT_MIX_NORMAL);
                } else if (signal.equals("SubtitleOpened")) {
                    mHandlerThreadHandle.sendEmptyMessageDelayed(MSG_EVENT_SUBTITLE_OPENED, 2000);
                } else if (signal.equals("cas")) {
                    processCasEvents(data);
                } else if (signal.equals("EasEvent")){
                    if (mEasHandler != null && mTunedChannel != null) {
                        mEasHandler.onEasEvent(getApplicationContext(), data, mTunedChannel);
                    }
                } else if (signal.equals("DRRT_UPDATE")) {
                    JSONObject rrt5obj = mRrt5DataBaseManager.getRrt5Event();
                    //Log.i(TAG, "rrt5obj is " + rrt5obj.toString());
                    RrtEvent rrtEvent = mRrt5DataBaseManager.parseRrt5signal(rrt5obj);
                    try {
                        //Log.i(TAG, "rrt5 event: " + rrtEvent);
                        if (mTunedChannel != null) {
                            Log.i(TAG,"mTunedChannel is not null");
                            mRrt5DataBaseManager.SynchronizedUpdateRrt(mTunedChannel.getMajorChannelNumber(), rrtEvent);
                            updateParentalControl();
                        }
                    } catch (Exception e) {
                        Log.i(TAG,"rrt5Eevnt error");
                    }
                } else if (signal.equals("FVP_SERVICE_NID_DONE")) {
                    if (!mIsPip) {
                        if (null == mProviderSync) {
                            mProviderSync = new ProviderSync();
                        }
                        mProviderSync.run(new FvpChannelEnhancedInfoSync(outService, FvpChannelEnhancedInfoSync.FVP_SYNC_CHANNEL_ENHANCE_INFO, mInputId));
                    }
                } else if (signal.equals("EWSNotify")) {
                    Bundle EWSEvent = new Bundle();
                    try {
                        int locationType = data.getInt("location_type_code");
                        EWSEvent.putInt("disaster_code",data.getInt("disaster_code"));
                        EWSEvent.putInt("authority",data.getInt("authority"));
                        EWSEvent.putInt("location_type_code",locationType);
                        EWSEvent.putString("disaster_code_str",data.getString("disaster_code_str"));
                        EWSEvent.putString("location_code",data.getString("location_code"));
                        EWSEvent.putString("disaster_position",data.getString("disaster_position"));
                        EWSEvent.putString("disaster_date",data.getString("disaster_date"));
                        EWSEvent.putString("disaster_characteristic",data.getString("disaster_characteristic"));
                        EWSEvent.putString("information_message",data.getString("information_message"));
                        notifySessionEvent(ConstantManager.ACTION_EWS_NOTIFY, EWSEvent);
                        String filterValue = (locationType == 1 || locationType == 2) ? "1" : "0";
                        if (FeatureUtil.isReferencePlusTv()) {
                            writeSysFs("/sys/class/input_filter/filter_mode", filterValue);
                        }
                    } catch (Exception e) {
                        Log.i(TAG,"EWSNotify error");
                    }
                } else if (signal.equals("EWBSNotify")) {
                    if (DataProviderManager.getBooleanValue(outService, ConstantManager.EWBS_SWITCH, false)) {
                        Bundle EWBSEvent = new Bundle();
                        try {
                            int start_end_flag = data.getInt("start_end_flag");
                            Log.i(TAG,"start_end_flag " + start_end_flag);
                            if (start_end_flag == 1) {
                                mMainHandle.post(() -> {
                                    if (mView != null) {
                                        mView.showEWBSAlarmView(data);
                                    }
                                });

                                // Is there an alarm built-in sound, if there is a need to play an alarm MP3 file
                                // If the value is not 0, the mute channel sound is required, and the alarm sound is played
                                int has_builtin_sound = data.getInt("has_builtin_sound");

                                // The file ID of the current alarm sound (temporary code stream case does not support)
                                int builtin_sound_id = data.getInt("builtin_sound_id");

                                Message msg = mMainHandle.obtainMessage(MSG_BLOCK_MUTE_OR_UNMUTE, has_builtin_sound, 0);
                                mHandlerThreadHandle.sendMessage(msg);
                                EWBSEvent.putBoolean("has_builtin_sound", has_builtin_sound != 0);
                                EWBSEvent.putInt("builtin_sound_id", builtin_sound_id);
                                MediaPlayerUtil.getInstance(getApplicationContext()).init();
                                MediaPlayerUtil.getInstance(getApplicationContext()).prepareResource();
                            } else {
                                MediaPlayerUtil.getInstance(getApplicationContext()).destroy();
                                mMainHandle.post(() -> { if (mView != null) mView.hideEWBSAlarmView(); });
                                Message msg = mMainHandle.obtainMessage(MSG_BLOCK_MUTE_OR_UNMUTE, 0, 0);
                                mHandlerThreadHandle.sendMessage(msg);
                            }
                            EWBSEvent.putBoolean("start_end_flag", start_end_flag == 1);
                            notifySessionEvent(ConstantManager.ACTION_EWBS_NOTIFY, EWBSEvent);
                        } catch (JSONException e) {
                            Log.i(TAG, "EWBSNotify error ");
                        }
                    }
                } else if (signal.equals("EWSClose")) {
                    writeSysFs("/sys/class/input_filter/filter_mode", "0");
                    notifySessionEvent(ConstantManager.ACTION_EWS_CLOSE, new Bundle());
                } else if (signal.equals("hbbNotifyAuthUrlUpdated")) {
                    if (!mIsPip) {
                        sendAuthUrlUpdateBroadcast(data);
                    } else {
                        Log.d(TAG, "Pip Session not handle hbbNotifyAuthUrlUpdated message ");
                    }
                } else if (signal.equals("AudioTrackSelected")) {
                    // after track changed, should update sound mode again
                    notifySessionEvent(ConstantManager.ACTION_AUDIO_TRACK_SELECTED, null);
                    sendUpdateTrackMsg();
                } else if (signal.equals("NotifyStartRetuneUpdate")) {
                    bKeyDisabled = true;
                    mMainHandle.post(()->showToast(R.string.string_tune_update_not_touch_remote_tip));
                } else if (signal.equals("TkgsStartTuneUpdate")) {
                    mMainHandle.post(()->showToast(R.string.string_tune_update_tip));
                } else if (signal.equals("TkgsFinishTuneUpdate")) {
                    try {
                        JSONArray jsonArray = data.getJSONArray("result");
                        String msg = jsonArray.getJSONObject(0).getString("msg");
                        mMainHandle.post(()-> showTKGSUserMsgDialog(getApplicationContext(), msg));
                        boolean needRetune = jsonArray.getJSONObject(0).optBoolean("need_retune", true);
                        if (needRetune) {
                            sendEmptyMessageToInputThreadHandler(MSG_UPDATE_DTVKIT_DATABASE);
                            notifySessionEvent(ConstantManager.ACTION_TKGS_FINISH_TUNE_UPDATE, null);
                        }
                    } catch (JSONException e) {
                        e.printStackTrace();
                    }
                } else if (signal.equals("FVP_LINER_IP_SERVICE_DONE")) {
                    //TBD: to sync IP Channel URI
                     if (!mIsPip) {
                        if (null == mProviderSync) {
                            mProviderSync = new ProviderSync();
                        }
                        mProviderSync.run(new FvpChannelEnhancedInfoSync(outService, FvpChannelEnhancedInfoSync.FVP_SYNC_IP_CHANNEL_INFO, mInputId));
                    }
                } else if (signal.equals("TVStatusChanged")) {
                    boolean tvScan = false;
                    String status = "";
                    int freq = 0;
                    try {
                        tvScan = TextUtils.equals(data.getString("name"), "tv_scan");
                        status = data.getString("status");
                        freq = data.optInt("freq");
                    } catch (JSONException e) {
                        e.printStackTrace();
                    }
                    if (tvScan) {
                        if (TextUtils.equals("no_program_searched", status)) {
                            runOnMainThread(() -> {
                                exitNumberSearch();
                                if (mBakChannel != null) {
                                    Log.i(TAG,"no_program_searched:" + mBakChannel.getId() + " " + mBakChannel.getDisplayName());
                                    onTune(TvContract.buildChannelUri(mBakChannel.getId()), null);
                                }
                            });
                        } else if (TextUtils.equals("dtv_air_searched", status)
                                || TextUtils.equals("atv_air_searched", status)
                                || TextUtils.equals("dtv_cable_searched", status)
                                || TextUtils.equals("atv_cable_searched", status)) {
                            mMainHandler.postDelayed(this::exitNumberSearch, 2000);
                            if (freq != 0) {
                                mTuneInfo.update = true;
                                mTuneInfo.frequency = freq;
                                mTuneInfo.isDTv = status.contains("dtv");
                                mLastTuneTime = SystemClock.uptimeMillis();
                                resetCcIndex();
                                runOnMainThread(new Runnable() {
                                    @Override
                                    public void run() {
                                        if (mMainHardware != null) {
                                            Log.i(TAG, "update mMainStreamConfig isDTv:" + mTuneInfo.isDTv);
                                            mMainHardware.setSurface(mSurface, mTuneInfo.isDTv ? mMainStreamConfig[0] : mMainStreamConfig[1]);
                                            PQFeatureCompat.getInstance(mContext).setCurrentSourceInfo(
                                                    mTuneInfo.isDTv ? SystemControlManager.SourceInput.DTV : SystemControlManager.SourceInput.TV, 0, 0);
                                        }
                                    }
                                });
                            } else {
                                Log.e(TAG, "wrong params");
                                return;
                            }
                            Bundle parameters = new Bundle();
                            parameters.putInt(EpgSyncJobService.BUNDLE_KEY_SYNC_SEARCHED_FREQUENCY, freq);
                            parameters.putInt(EpgSyncJobService.BUNDLE_KEY_SYNC_HYBRID_MODE, mTuneInfo.isDTv ? 0 : 1);
                            parameters.putString(EpgSyncJobService.BUNDLE_KEY_SYNC_SEARCHED_MODE, EpgSyncJobService.BUNDLE_VALUE_SYNC_SEARCHED_MODE_MANUAL);
                            Intent intent = new Intent(outService, DtvkitEpgSync.class);
                            intent.putExtra("inputId", mInputId);
                            intent.putExtra(EpgSyncJobService.BUNDLE_KEY_SYNC_FROM, signal);
                            intent.putExtra(EpgSyncJobService.BUNDLE_KEY_SYNC_SEARCHED_CHANNEL, true);
                            intent.putExtra(EpgSyncJobService.BUNDLE_KEY_SYNC_PARAMETERS, parameters);
                            startService(intent);
                            sendEmptyMessageToInputThreadHandler(MSG_START_MONITOR_SYNCING);
                        }
                    } else if (("Wrong FreqID").equals(status)) {
                        runOnMainThread(() -> {
                            Toast.makeText(getApplicationContext(), R.string.number_search_error, Toast.LENGTH_SHORT).show();
                            exitNumberSearch();
                            if (mTunedChannel != null) {
                                onTune(TvContract.buildChannelUri(mTunedChannel.getId()), null);
                            }
                        });
                    }
                } else if (signal.equals("UTC_TIME_CHANGED")) {
                    //if (FeatureUtil.getFeatureSupportTunerFramework()) {
                        Log.i(TAG, "UTC_TIME_CHANGED");
                        //update epg
                        checkAndUpdateLcn();
                        int dvbSource = getCurrentDvbSource();
                        EpgSyncJobService.setChannelTypeFilter(TvContractUtils.dvbSourceToChannelTypeString(dvbSource));
                        Intent intent = new Intent(outService, DtvkitEpgSync.class);
                        intent.putExtra("inputId", mInputId);
                        intent.putExtra(EpgSyncJobService.BUNDLE_KEY_SYNC_NEED_UPDATE_CHANNEL, false);
                        intent.putExtra(EpgSyncJobService.BUNDLE_KEY_SYNC_CURRENT_PLAY_CHANNEL_ID, mTunedChannel != null ? mTunedChannel.getId() : -1);
                        intent.putExtra(EpgSyncJobService.BUNDLE_KEY_SYNC_SEARCHED_FREQUENCY,  mTunedChannel != null ? mTunedChannel.getFrequency() : -1);
                        intent.putExtra(EpgSyncJobService.BUNDLE_KEY_SYNC_FROM, signal);
                        startService(intent);
                    //}
                    mHandlerThreadHandle.postDelayed(() -> sendBundleToAppByTif(signal, new Bundle()), 1000);
                } else if (signal.equals("OadSwUpdateFound")) {
                    try {
                        Bundle parameters = new Bundle();
                        parameters.putInt("hwmode", data.getInt("hwmode"));
                        parameters.putInt("hwversion", data.getInt("hwversion"));
                        parameters.putInt("swmode", data.getInt("swmode"));
                        parameters.putInt("swversion", data.getInt("swversion"));
                        sendBundleToAppByTif("OadSwUpdateFound", parameters);
                    } catch (JSONException e) {
                        e.printStackTrace();
                    }
                } else if (signal.equals("mtsChanged")) {
                    if (mTunedChannel != null && Channel.isATV(mTunedChannel)) {
                        Log.d(TAG,"mts change callback");
                        InternalProviderData internalProviderData = mTunedChannel.getInternalProviderData();
                        String uniqueStr = TvContractUtils.getUniqueStrForChannel(internalProviderData, mTunedChannel.getType(),
                                mTunedChannel.getOriginalNetworkId(), mTunedChannel.getTransportStreamId(), mTunedChannel.getServiceId(),
                                mTunedChannel.getScrambled());
                        int channelOutMode = TvContractUtils.getAtvAudioOutModePrefs(getApplicationContext(), uniqueStr);
                        TvMTSSetting.MTSMode mtsMode = mTvMTSSetting.getAtvMTSMode();
                        if (mtsMode != null && channelOutMode != 0xFF && channelOutMode != mtsMode.getOut().getValue()) {
                            List<TvMTSSetting.Mode> mtsModeList = mtsMode.getOutList();
                            for (TvMTSSetting.Mode mode : mtsMode.getOutList()) {
                                if (channelOutMode == mode.getValue()) {
                                    Log.d(TAG, "Use prefer mode:" + channelOutMode);
                                    setATVMtsMode(channelOutMode);
                                    break;
                                }
                            }
                        }
                        sendUpdateTrackMsg();
                    }
                } else {
                    sendBundleToAppByTif(signal, new Bundle());
                }
            }
        };

        protected static final int MSG_ON_TUNE = 1;
        protected static final int MSG_CHECK_RESOLUTION = 2;
        protected static final int MSG_CHECK_PARENTAL_CONTROL = 3;
        protected static final int MSG_BLOCK_MUTE_OR_UNMUTE = 4;
        protected static final int MSG_SET_RECTANGLE = 5;
        protected static final int MSG_DO_RELEASE = 6;
        protected static final int MSG_RELEASE_WORK_THREAD = 7;
        protected static final int MSG_GET_SIGNAL_STRENGTH = 8;
        protected static final int MSG_UPDATE_TRACK_INFO = 9; // for HbbTv track update only
        protected static final int MSG_ENABLE_VIDEO = 10;
        protected static final int MSG_SET_UNBLOCK = 11;
        protected static final int MSG_CHECK_REC_PATH = 12;
        protected static final int MSG_SEND_DISPLAY_STREAM_CHANGE_DIALOG = 13;
        protected static final int MSG_TRY_START_TIMESHIFT = 14;
        protected static final int MSG_UPDATE_TRACKS_AND_SELECT = 15;
        protected static final int MSG_SELECT_TRACK = 16;
        // protected static final int MSG_DO_RELEASE_SPECIFIED_SESSION = 17;
        protected static final int MSG_TRY_STOP_TIMESHIFT = 18;
        protected static final int MSG_TS_UPDATE = 19;
        protected static final int MSG_SET_STREAM_VOLUME = 21;
        protected static final int MSG_EVENT_SUBTITLE_OPENED = 22;
        protected static final int MSG_NUMBER_SEARCH = 23;
        protected static final int MSG_TUNE_ATV_SNOW = 24;
        protected static final int MSG_UPDATE_AD_PARAMETER = 25;
        protected static final int MSG_DATA_SERVICE_EVENT = 26;
        protected static final int MSG_CHECK_VIDEO_CODEC = 27;
        protected static final int MSG_UPDATE_CHANNEL_RATING = 28;

        //timeshift
        protected static final int MSG_TIMESHIFT_PLAY = 30;
        protected static final int MSG_TIMESHIFT_RESUME = 31;
        protected static final int MSG_TIMESHIFT_PAUSE = 32;
        protected static final int MSG_TIMESHIFT_SEEK = 33;
        protected static final int MSG_CHECK_REC_PATH_DIRECTLY = 34;
        protected static final int MSG_SCHEDULE_TIMESHIFT_RECORDING_TASK = 35;
        protected static final int MSG_TIMESHIFT_PLAY_SET_PLAYBACK_PARAMS = 36;

        // atv fine tune
        protected static final int MSG_ATV_FINE_TUNE_AUDIO = 60;
        protected static final int MSG_ATV_FINE_TUNE_VIDEO = 61;
        protected static final int MSG_ATV_FINE_TUNE_STEP = 62;

        //ci plus update
        protected static final int MSG_CI_UPDATE_PROFILE_OVER = 50;
        protected static final int MSG_CI_UPDATE_PROFILE_OVER_DELAY = 3000;//3S

        //Ginga
        protected static final int MSG_GINGA_LAUNCH = 70;
        protected static final int MSG_GINGA_CREATE_AND_LAUNCH_AND_TUNE = 71;

        //hbbtv
        protected static final int MSG_HBBTV_PLAY_IP = 79; // Resolving code conflicts
        protected static final int MSG_HBBTV_OPAPP_OPEN = 80;
        protected static final int MSG_HBBTV_DELAY_INIT = 81;
        protected static final int MSG_HBBTV_LAUNCH_BI = 82;
        protected static final int MSG_HBBTV_STOP_BI = 83;
        protected static final int MSG_HBBTV_SET_VISIBILITY = 84;

        //barker channel
        protected static final int MSG_CHECK_BAEKER_CHANNEL = 90;

        protected static final int MSG_CHECK_RESOLUTION_PERIOD = 300;//MS
        protected static final int MSG_CHECK_VIDEO_CODEC_PERIOD = 500;//MS
        protected static final int MSG_UPDATE_TRACK_INFO_DELAY = 2000;//MS
        protected static final int MSG_CHECK_PARENTAL_CONTROL_PERIOD = 2000;//MS
        protected static final int MSG_BLOCK_MUTE_OR_UNMUTE_PERIOD = 100;//MS
        protected static final int MSG_GET_SIGNAL_STRENGTH_PERIOD = 1000;//MS
        protected static final int MSG_CHECK_REC_PATH_PERIOD = 1000;//MS
        protected static final int MSG_SHOW_STREAM_CHANGE_DELAY = 500;//MS
        protected static final int MSG_DATA_SERVICE_EVENT_PERIOD = 3000;//MS

        protected static final int MSG_MAIN_HANDLE_DESTROY_OVERLAY = 1;
        protected static final int MSG_SHOW_BLOCKED_TEXT = 2;
        protected static final int MSG_HIDE_BLOCKED_TEXT = 3;
        protected static final int MSG_DISPLAY_STREAM_CHANGE_DIALOG = 4;
        protected static final int MSG_SUBTITLE_SHOW_CLOSED_CAPTION = 5;
        protected static final int MSG_SET_TELETEXT_MIX_NORMAL = 6;
        protected static final int MSG_SET_TELETEXT_MIX_TRANSPARENT = 7;
        protected static final int MSG_SET_TELETEXT_MIX_SEPARATE = 8;
        protected static final int MSG_FILL_SURFACE = 9;
        /*protected static final int MSG_EVENT_SUBTITLE_OPENED = 10;*/
        protected static final int MSG_EVENT_SHOW_HIDE_OVERLAY = 11;
        protected static final int MSG_SET_SURFACE = 12;
        protected static final int MSG_INIT_HBBTV_RESOURCE = 13;

        protected static final int MSG_SHOW_TUNING_IMAGE = 20;
        protected static final int MSG_HIDE_TUNING_IMAGE = 21;
        protected static final int MSG_SHOW_SUBTITLE_VIEW = 22;
        protected static final int MSG_HIDE_SUBTITLE_VIEW = 23;


        protected static final int MSG_CAS_OSM_PREPARE_WINDOW = 30;
        protected static final int MSG_CAS_OSM_WINDOW_SHOW = 31;
        protected static final int MSG_CAS_OSM_WINDOW_CLEAR = 32;
        protected static final int MSG_CAPTION_SWITCH_SUBTITLE_ENABLED = 101;

        private void initWorkThread() {
            Log.d(TAG, "initWorkThread");
            mLivingHandlerThread = new HandlerThread(
                    "LivingThread-" + mCurrentSessionIndex);
            mLivingHandlerThread.start();
            mHandlerThreadHandle = new Handler(mLivingHandlerThread.getLooper(), (msg) -> {
                Log.d(TAG, "mHandlerThreadHandle [[[:" + msg.what);
                if (mLivingHandlerThread == null || !mLivingHandlerThread.isAlive()) {
                    Log.w(TAG, "LivingThread-" + mCurrentSessionIndex + " quit");
                    return true;
                }
                switch (msg.what) {
                    case MSG_ON_TUNE:
                        Uri channelUri = (Uri) msg.obj;
                        if (channelUri != null) {
                            onTuneByHandlerThreadHandle(channelUri, msg.arg1 != 0);
                        }
                        break;
                    case MSG_TUNE_ATV_SNOW:
                        onTuneByHandlerThreadHandle(null, false);
                        break;
                    case MSG_CHECK_RESOLUTION:
                        if (!checkRealTimeResolution()) {
                            if (mHandlerThreadHandle != null)
                                mHandlerThreadHandle.sendEmptyMessageDelayed(
                                        MSG_CHECK_RESOLUTION, MSG_CHECK_RESOLUTION_PERIOD);
                        }
                        break;
                    case MSG_CHECK_VIDEO_CODEC:
                        sendBundleToAppByTif(ConstantManager.KEY_TVINPUTINFO_VIDEO_CODEC, getRealVideoCodec());
                        break;
                    case MSG_UPDATE_AD_PARAMETER:
                        //remove for SWPL-235845
                        break;
                    case MSG_DATA_SERVICE_EVENT:
                        boolean isDateService = TvContractUtils.getBooleanFromChannelInternalProviderData(
                                mTunedChannel, Channel.KEY_IS_DATA_SERVICE, false);
                        if (isDateService && playerState == PlayerState.STARTING) {
                            sendBundleToAppByTif("signal_data_service", null);
                        }
                        break;
                    case MSG_BLOCK_MUTE_OR_UNMUTE:
                        boolean mute = msg.arg1 != 0;
                        setBlockMute(mute);
                        break;
                    case MSG_SET_STREAM_VOLUME:
                        float volume = (float) msg.obj;
                        Log.d(TAG, "MSG_SET_STREAM_VOLUME:" + volume);
                        setStreamVolume(msg.arg1, volume);
                        break;
                    case MSG_EVENT_SUBTITLE_OPENED:
                        initSubtitleOrTeletextIfNeed();
                        break;
                    case MSG_SET_RECTANGLE: {
                        //dtvkit use 1920x1080 as virtual display resolution
                        //Rectangle to dtvkit need calculated base of 1920x1080
                        if (msg.arg1 == 1) {
                            playerSetRectangle(0, 1080/4, 1920/2, 1080/2);
                        } else {
                            playerSetRectangle(0, 0, 1920, 1080);
                        }
                        break;
                    }
                    case MSG_DO_RELEASE:
                        doRelease();
                        break;
                    case MSG_GET_SIGNAL_STRENGTH:
                        sendCurrentSignalInformation();
                        if (mHandlerThreadHandle != null) {
                            mHandlerThreadHandle.removeMessages(MSG_GET_SIGNAL_STRENGTH);
                            mHandlerThreadHandle.sendEmptyMessageDelayed(MSG_GET_SIGNAL_STRENGTH,
                                    MSG_GET_SIGNAL_STRENGTH_PERIOD);//check signal per 1s
                        }
                        break;
                    case MSG_UPDATE_TRACK_INFO:
                        if (!mResourceOwnedByBr && mHbbTvManager != null) {
                            mHbbTvManager.getBroadbandTracksAndNotify();
                        }
                        if (mHandlerThreadHandle != null && mHbbTvManager != null && mHbbTvManager.getVendorOfHbbTV() == 0) {
                            mHandlerThreadHandle.removeMessages(MSG_UPDATE_TRACK_INFO);
                            mHandlerThreadHandle.sendEmptyMessageDelayed(MSG_UPDATE_TRACK_INFO,
                                    MSG_UPDATE_TRACK_INFO_DELAY);
                        }
                        break;
                    case MSG_ENABLE_VIDEO:
                        //use dtvkit video mute
                        //writeSysFs("/sys/class/video/video_global_output", msg.arg1 == 1 ? "1" : "0");
                        break;
                    case MSG_SET_UNBLOCK:
                        if (msg.obj != null && msg.obj instanceof TvContentRating) {
                            setUnBlock((TvContentRating) msg.obj);
                        }
                        if (mMainHandle != null) {
                            mMainHandle.removeMessages(MSG_EVENT_SHOW_HIDE_OVERLAY);
                            Message message = mMainHandle.obtainMessage(MSG_EVENT_SHOW_HIDE_OVERLAY);
                            message.arg1 = 1;
                            mMainHandle.sendMessageDelayed(message, 0);
                        }
                        break;
                    case MSG_SEND_DISPLAY_STREAM_CHANGE_DIALOG:
                        break;
                    case MSG_TRY_START_TIMESHIFT:
                        tryStartTimeshifting();
                        break;
                    case MSG_TRY_STOP_TIMESHIFT:
                        tryStopTimeshifting();
                        break;
                    case MSG_UPDATE_TRACKS_AND_SELECT:
                        updateTrackAndSelect(false);
                        break;
                    case MSG_SELECT_TRACK:
                        doSelectTrack(msg.arg1, (String) msg.obj);
                        break;
                    case MSG_SCHEDULE_TIMESHIFT_RECORDING_TASK:
                        timeshiftRecordingTask();
                        break;
                    case MSG_TIMESHIFT_PLAY:
                        setTimeshiftPlay((Uri) msg.obj);
                        break;
                    case MSG_TIMESHIFT_RESUME:
                        setTimeshiftResume();
                        break;
                    case MSG_TIMESHIFT_PAUSE:
                        setTimeshiftPause();
                        break;
                    case MSG_TIMESHIFT_SEEK:
                        long timeMs = (long) msg.obj;
                        setTimeshiftSeek(timeMs);
                        break;
                    case MSG_TIMESHIFT_PLAY_SET_PLAYBACK_PARAMS:
                        PlaybackParams params = (PlaybackParams) msg.obj;
                        setTimeShiftSetPlaybackParams(params);
                        break;
                    /*
                    case MSG_START_MHEG5:
                        String dvbUri = (String) msg.obj;
                        boolean mhegSuspendStatus = msg.arg1 == 1;
                        startMheg(dvbUri, mhegSuspendStatus);
                        break;
                    case MSG_STOP_MHEG5:
                        mhegStop();
                        break;
                    */
                    case MSG_CI_UPDATE_PROFILE_OVER:
                        Bundle updateEvent = new Bundle();
                        updateEvent.putString(ConstantManager.CI_PLUS_COMMAND,
                                ConstantManager.VALUE_CI_PLUS_COMMAND_CHANNEL_UPDATED);
                        sendBundleToAppByTif(ConstantManager.ACTION_CI_PLUS_INFO, updateEvent);
                        break;
                    case MSG_TS_UPDATE:
                        String newUri = mTuneInfo.dvbUri;
                        Uri retuneUri;
                        Channel channel = null;
                        List<Channel> channelList = TvContractUtils.getChannels(mContentResolver, mInputId);
                        if (!mTuneInfo.isDTv) {
                            // atv case
                            int freq = mTuneInfo.frequency;
                            Log.d(TAG, "MSG_TS_UPDATE, freq:" + freq);
                            if (mTuneInfo.frequency == 0) {
                                break;
                            }
                            int dvbSource = getCurrentDvbSource();
                            String dtvType = mDataManager.getStringParameters(DataManager.KEY_TV_DTV_TYPE);
                            for (Channel nextChannel : channelList) {
                                if (Channel.isATV(nextChannel)
                                    && TvContractUtils.isATvMatchSource(dvbSource, dtvType, nextChannel.getAntennaType())
                                    && nextChannel.getFrequency() == freq) {
                                    channel = nextChannel;
                                    break;
                                }
                            }
                        } else {
                            // some streams change, no newUri reported, but current channel delete and
                            // insert again (_ID changed), we need let app know.
                            try {
                                if (TextUtils.isEmpty(newUri)) {
                                    newUri = (String) mTunedChannel.getInternalProviderData().get("dvbUri");
                                    Log.d(TAG, "MSG_TS_UPDATE, uri:" + newUri + "(current)");
                                } else {
                                    Log.d(TAG, "MSG_TS_UPDATE, uri:" + newUri);
                                }
                            } catch (Exception e) {
                                Log.w(TAG, " " + e.getMessage());
                            }
                            String signalType = TvContractUtils.dvbSourceToChannelTypeString(getCurrentDvbSource());
                            for (Channel nextChannel : channelList) {
                                if (!Channel.isATV(nextChannel) && nextChannel.getType().contains(signalType)) {
                                    InternalProviderData data = nextChannel.getInternalProviderData();
                                    if (data == null) {
                                        continue;
                                    }
                                    String dvb = null;
                                    try {
                                        dvb = (String) data.get("dvbUri");
                                    } catch (InternalProviderData.ParseException e) {
                                        e.printStackTrace();
                                    }
                                    if (TextUtils.equals(newUri, dvb)) {
                                        channel = nextChannel;
                                        break;
                                    }
                                }
                            }
                        }
                        long id = 0;
                        boolean found = false;
                        if (channel != null) {
                            id = channel.getId();
                            if (mTunedChannel == null) {
                                found = true;
                            } else {
                                Log.d(TAG, "_ID=" + mTunedChannel.getId() + ", _ID=" + id);
                                found = mTunedChannel.getId() != id;
                            }
                        }
                        if (found) {
                            mTunedChannel = channel;
                            mBakChannel = mTunedChannel;
                            retuneUri = TvContract.buildChannelUri(id);
                            Log.i(TAG, "retune to " + retuneUri);
                            notifyChannelRetuned(retuneUri); // livetv hide "no channel"
                            runOnMainThread(this::exitNumberSearch);
                            //sync
                            if (mHbbTvManager != null) {
                                mHbbTvManager.setTuneChannelUri(retuneUri);
                            }
                            if (null != mGingaManager) {
                                mGingaManager.gingaServiceTuned(channel);
                            }
                            if (FeatureUtil.getFeatureSupportTunerFramework()) {
                                notifyTuned(retuneUri);//for change stream need to notify TIAS channel change
                            }
                            if (playerState == PlayerState.PLAYING) {
                                Log.i(TAG, "re-notifyVideoAvailable");
                                if (mTunedChannel.getServiceType().equals(TvContract.Channels.SERVICE_TYPE_AUDIO_VIDEO)) {
                                    notifyVideoAvailable();
                                }
                            }
                        } else {
                            //Modify for ginga change TS and only channel info update, dtvkit not tune.
                            if ((null != channel) && (channel.getType().contains(TvContract.Channels.TYPE_ISDB_T))) {
                                if (null != mGingaManager) {
                                    mGingaManager.gingaServiceTuned(channel);
                                }
                            }
                            Log.i(TAG,"MSG_TS_UPDATE and dtvkit not tuned");
                        }
                        break;
                    case MSG_NUMBER_SEARCH:
                        if (mSessionState == SessionState.TUNED) {
                            onFinish(false, false);
                            // update liveTv mute status.
                            notifyVideoUnavailable(TvInputManager.VIDEO_UNAVAILABLE_REASON_TUNING);
                            startNumberSearch((String) msg.obj, msg.arg1);
                        } else if (mSessionState == SessionState.NONE) {
                            mHandlerThreadHandle.sendMessageDelayed(
                                mHandlerThreadHandle.obtainMessage(MSG_NUMBER_SEARCH, msg.arg1, 0, msg.obj), 1000);
                        }
                        break;
                    case MSG_ATV_FINE_TUNE_AUDIO: {
                        TvChannelSetting test = new TvChannelSetting();
                        mTunedChannel = TvContractUtils.getChannel(mContentResolver, TvContract.buildChannelUri(mTunedChannel.getId()));
                        test.setAtvChannelAudio(getApplicationContext(), mTunedChannel, msg.arg1);
                    } break;
                    case MSG_ATV_FINE_TUNE_VIDEO: {
                        TvChannelSetting test = new TvChannelSetting();
                        mTunedChannel = TvContractUtils.getChannel(mContentResolver, TvContract.buildChannelUri(mTunedChannel.getId()));
                        test.setAtvChannelVideo(getApplicationContext(), mTunedChannel, msg.arg1);
                    } break;
                    case MSG_ATV_FINE_TUNE_STEP: {
                        //fine tune need reset MTS
                        int mMtsOutMode = TvMTSSetting.getInstance().getAtvMTSOutModeValue();
                        TvChannelSetting test = new TvChannelSetting();
                        mTunedChannel = TvContractUtils.getChannel(mContentResolver, TvContract.buildChannelUri(mTunedChannel.getId()));
                        test.setAtvFineTune(getApplicationContext(), mTunedChannel, msg.arg1);
                        setATVMtsMode(mMtsOutMode);
                    } break;
                    case MSG_GINGA_LAUNCH: {
                        Log.i(TAG,"Ginga launch start");
                        setWindowToken();
                        Log.i(TAG,"Ginga launch end");
                    } break;
                    case MSG_GINGA_CREATE_AND_LAUNCH_AND_TUNE: {
                        if (!isFullScreen()) {
                            mHandlerThreadHandle.removeMessages(MSG_GINGA_CREATE_AND_LAUNCH_AND_TUNE);
                            mHandlerThreadHandle.sendEmptyMessageDelayed(MSG_GINGA_CREATE_AND_LAUNCH_AND_TUNE, 1000);
                            break;
                        } //cltv can't set ginga window token if not full screen
                        JSONObject response;
                        Log.d(TAG, "Ginga create and launch start");
                        createGingaManager();
                        setWindowToken();
                        if (null != mGingaManager) {
                            if (mTunedChannel != null) {
                                mGingaManager.gingaServiceTuned(mTunedChannel);
                                response = playerGetStatus();
                                if (response.has("state")) {
                                    try {
                                        String state = response.getString("state");
                                        if (TextUtils.equals(state, "badsignal")) {
                                            //no signal, call ServiceunTuned
                                            mGingaManager.gingaNotifySignalLost();
                                        }
                                    } catch (Exception e) {
                                    }
                                }
                            }
                        }
                        Log.d(TAG, "Ginga create and launch end");
                    } break;
                    case MSG_HBBTV_OPAPP_OPEN: {
                        if (true == mHbbtvInited && mView != null) {
                            Bundle data = msg.getData();
                            int appId = data.getInt("app_id");
                            int orgId = data.getInt("org_id");
                            String startupLocation = data.getString("startup_location");
                            String launchLocation = data.getString("launch_location");
                            String tuneUri = data.getString("tune_uri");
                            String launchParams = data.getString("op_app_launch_params");

                            if (launchParams == null || launchParams.isEmpty()) {
                                launchParams = getOpApplunchParameter();
                            }
                            Log.d(TAG, "MSG_HBBTV_OPAPP_OPEN appId : " + appId + " orgId : " + orgId + " startupLocation : " + startupLocation
                            + " launchLocation : " + launchLocation + " tuneUri : " + tuneUri + " launchParams : " + launchParams);
                            if (null != mHbbTvManager) {
                                int result = mHbbTvManager.loadOpApp(appId, orgId, launchLocation, startupLocation, tuneUri, launchParams);
                                if (result == 0) {
                                    sendOpAppLoadMessage(data, 250);
                                }
                            }
                        } else {
                            Bundle data = msg.getData();
                            sendOpAppLoadMessage(data, 250);
                            Log.d(TAG, "MSG_HBBTV_OPAPP_OPEN need load opapp after hbbtv initfinish");
                        }
                    } break;
                    case MSG_HBBTV_DELAY_INIT: {
                        Bundle data = msg.getData();
                        int messageType = msg.arg1;
                        Log.d(TAG, "MSG_HBBTV_DELAY_INIT messageType : " + messageType);
                        if (null != mView) {
                            hbbtvNotTuneChannelLoad(data, messageType);
                        } else {
                            sendInitHbbtvDelayMessage(data, messageType);
                        }
                    } break;
                    case MSG_HBBTV_LAUNCH_BI: {
                        Bundle data = msg.getData();
                        String url = data.getString("url");
                        String appId = data.getString("app_id");
                        String deviceModel = data.getString("device_model_override", "");
                        String userAgent = data.getString("user_agent_suffix", "");
                        byte[] certificateBytes = data.getByteArray("certificate");
                        Log.d(TAG, "MSG_HBBTV_LAUNCH_BI url : " + url + " appId : " + appId + " deviceModel : " + deviceModel +
                            " userAgent : " + userAgent + " certificateBytes : " + Arrays.toString(certificateBytes));
                        if (null != mHbbTvManager) {
                            mHbbTvManager.loadUrlApplication(url, appId, deviceModel, certificateBytes, userAgent);
                        }
                    } break;
                    case MSG_HBBTV_PLAY_IP: {
                        Bundle data = msg.getData();// channelUri, AppLinkIntentUri
                        Uri IPchannelUri = data.getParcelable("channelUri");
                        String IpAppLinkIntentUri = data.getString("AppLinkIntentUri");
                        Log.d(TAG, "MSG_HBBTV_PLAY_IP channelUri : " + IPchannelUri + " AppLinkIntentUri : " + IpAppLinkIntentUri);
                        if (null != mHbbTvManager) {
                            if (!mHbbtvInited) {
                               sendPlayIpAppMessage(data, 2000);
                            } else {
                               mHbbTvManager.playIpChannel(IPchannelUri, IpAppLinkIntentUri);
                            }
                        }
                    } break;
                    case MSG_HBBTV_STOP_BI: {
                        Log.d(TAG, "MSG_HBBTV_STOP_BI");
                        if (null != mHbbTvManager) {
                            mHbbTvManager.stopUrlApplication();
                        }
                    } break;
                    case MSG_HBBTV_SET_VISIBILITY: {
                        Bundle data = msg.getData();
                        boolean visible = data.getBoolean("visible");
                        Log.d(TAG, "MSG_HBBTV_SET_VISIBILITY visible : " + visible);
                        if (null != mHbbTvManager) {
                            if (visible) {
                                mHbbTvManager.showHbbTvApplication();
                            } else {
                                mHbbTvManager.hideHbbTvApplication();
                            }
                        }
                    } break;
                    case MSG_CHECK_BAEKER_CHANNEL:
                        if (!FeatureUtil.isReferencePlusTv()) {
                            break;
                        }
                        float aspectRatio = (float) mWinWidth / mWinHeight;
                        if (!hasTunedToBarkerChannel && aspectRatio == 2f) {
                            handleBarkerStart();
                        } else if (hasTunedToBarkerChannel && aspectRatio < 2f) {
                            handleBarkerStop();
                        }
                        break;
                    case MSG_UPDATE_CHANNEL_RATING:
                        upsertChannelRatingFromPmtAndCc();
                        break;
                    default:
                        Log.d(TAG, "mHandlerThreadHandle initWorkThread default");
                        break;
                }
                Log.d(TAG, "mHandlerThreadHandle " + msg.what + " done]]]");
                return true;
            });
            mMainHandle = new Handler(Looper.getMainLooper(), new MainCallback(this));
        }

        private void startNumberSearch(String system, int channelNumber) {
            String command = null;
            JSONArray args = new JSONArray();
            Log.d(TAG, "startNumberSearch " + system + ", " + channelNumber);
            if (system == null || system.contains("ISDB")) {
                String dtvType = mDataManager.getStringParameters(DataManager.KEY_TV_DTV_TYPE);
                String type = "AIR";
                if (TextUtils.equals(TvContract.Channels.TYPE_ATSC_C, dtvType)) {
                    type = "CABLE";
                }
                command = "Tv.startManualSearchAndPlayByChannelId";
                args.put(type);
                args.put(String.valueOf(channelNumber));
            } else if (system.contains("ATSC")) {
                String searchType = mDataManager.getStringParameters(ParameterManager.TV_KEY_TV_SEARCH_TYPE);
                command = "TvScan.startChannelChange";
                args.put(channelNumber);
                args.put(true);
                // args.put("ATSC-C-AUTO".equals(searchType));
            }
            if (command != null) {
                try {
                    Log.d(TAG, "command = " + command + ", args = " + args);
                    DtvkitGlueClient.getInstance().request(command, args);
                } catch (Exception e) {
                    Toast.makeText(getApplicationContext(), R.string.number_search_error, Toast.LENGTH_SHORT).show();
                    exitNumberSearch();
                }
            }
        }

        @Override
        public void notifyChannelRetuned(Uri channelUri) {
            super.notifyChannelRetuned(channelUri);
            mTuneInfo.update = false;
            Log.d(TAG, "notifyChannelRetuned:" + channelUri);
        }

        private void setBlockMute(boolean mute) {
            Log.d(TAG, "setBlockMute = " + mute);
            if (Channel.isATV(mTunedChannel)) {
                mDroidAudioManager.openTvAudio(DroidAudioManager.SOURCE_TYPE_ATV);
                mAudioManager.setParameters("hal_param_tv_mute=" + (mute ? 1 : 0));
            } else if (mIsPip) {
                playerSetPipMute(mute);
            } else {
                playerSetMute(mute);
            }
        }

        private void setUnBlock(TvContentRating unblockedRating) {
            Log.i(TAG, "setUnBlock " + unblockedRating);
            if (mTunedChannel != null && Channel.isATV(mTunedChannel)) {
                Log.d(TAG, "set ATV UnBlock ");
                requestATVUnblockContent();
            } else {
                requestUnblockContent(mIsPip ? INDEX_FOR_PIP : INDEX_FOR_MAIN);
            }
            notifyContentAllowed();
        }

        private void playerSetAdStreamType(int type) {
            if (getPipTunerSession() != null) {
                int index = Boolean.compare(true, iAudioOutputId == INDEX_FOR_PIP);
                playerSetAudioStreamType(index, type);
            }
            playerSetAudioStreamType(iAudioOutputId, type);
        }

        private void playerUpdateAdOnOff() {
            if (getPipTunerSession() != null) {
                int index = Boolean.compare(true, iAudioOutputId == INDEX_FOR_PIP);
                playerSetAudioDescriptionOn(index, mAudioADAutoStart);
            }
            playerSetAudioDescriptionOn(iAudioOutputId, mAudioADAutoStart);
        }

        private void sendUpdateTrackMsg() {
            mHandlerThreadHandle.removeMessages(MSG_UPDATE_TRACKS_AND_SELECT);
            mHandlerThreadHandle.sendEmptyMessage(MSG_UPDATE_TRACKS_AND_SELECT);
            Log.d(TAG, "sendUpdateTrackMsg state:" + playerState);
        }

        private void sendMsgChannelRatingUpdate() {
            if (DtvkitHelper.getDtvSystem() == DtvkitHelper.DTV_SYS_ATSC) {
                mHandlerThreadHandle.removeMessages(MSG_UPDATE_CHANNEL_RATING);
                mHandlerThreadHandle.sendEmptyMessage(MSG_UPDATE_CHANNEL_RATING);
            }
        }

        private void updateAtvRatingData(JSONObject data) {

            int region = data.optInt("region", -1);
            String rating_system = data.optString("rating_system","");
            int value = data.optInt("value",-1);
            if (region == -1 && value == -1) {
                return;
            }

            TvContentRating rating =
                    ContentRatingAtscManager.createRating(region, rating_system, value, mRrt5DataBaseManager);
            if (rating == null || mTunedChannel == null) {
                return;
            }

            String rating_info = rating.flattenToString();
            try {
                InternalProviderData internalProviderData = mTunedChannel.getInternalProviderData();
                Object savedRating_info = internalProviderData.get("content_ratings");
                Log.d(TAG, "original_rating_info:" + savedRating_info);
                if (!String.valueOf(savedRating_info).equals(rating_info)) {
                    internalProviderData.put("content_ratings", rating_info);
                    Channel channel = new Channel.Builder(mTunedChannel)
                            .setInternalProviderData(internalProviderData)
                            .build();
                    Uri uri = TvContract.buildChannelUri(channel.getId());
                    mContentResolver.update(uri, channel.toContentValues(), null, null);
                    mTunedChannel = channel;
                }
            } catch (Exception e) {
                Log.d(TAG, "doSelectTrack : " + "update ATV Channel fail");
            }
        }

        private class MainCallback implements Handler.Callback {
            private final WeakReference<DtvkitTvInputSession> outSession;
            MainCallback(DtvkitTvInputSession session) {
                outSession = new WeakReference<>(session);
            }

            public boolean handleMessage(Message msg) {
                DtvkitTvInputSession session = outSession.get();
                if (session == null) {
                    return false;
                }
                Log.d(session.TAG, "MainHandler [[[:" + msg.what);
                switch (msg.what) {
                    case MSG_SET_SURFACE:
                        boolean set = false;
                        if (mCanPlay) {
                            Log.w(TAG, "already setSurface");
                            break;
                        }
                        if (msg.arg1 == INDEX_FOR_MAIN) {
                            if (mMainHardware != null && mMainStreamConfig != null) {
                                if (Channel.isATV(mTunedChannel)) {
                                    Log.i(TAG, "ATV MSG_SET_SURFACE:" + mSurface);
                                    mMainHardware.setSurface(mSurface, mMainStreamConfig[1]);
                                }
                                else if (false == FeatureUtil.getFeatureSupportTunerFramework()) {
                                    Log.i(TAG, "MSG_SET_SURFACE:" + mSurface);
                                    mMainHardware.setSurface(mSurface, mMainStreamConfig[0]);
                                } else {
                                    DvbRequestDtvDevice();
                                }
                                set = true;//ATF not need call setSurface for AudioPatch
                            }
                        }
                        if (msg.arg1 == INDEX_FOR_PIP) {
                            if (mPipHardware != null && mPipStreamConfig != null) {
                                if (false == FeatureUtil.getFeatureSupportTunerFramework()) {
                                    mPipHardware.setSurface(mSurface, mPipStreamConfig);
                                }
                                set = true;
                            }
                        }
                        if (set) {
                            mHandlerThreadHandle.post(DtvkitTvInputSession.this::preFirstTune);
                            mCanPlay = true;
                            if (mSurface != null) {
                                tunePendingIfNeeded();
                            }
                            // must be called after "setSurface"
                            /* refer this SOURCE_TYPE_DTV(1) in DroidLogicTvUtils.java */
                            PQFeatureCompat.getInstance(mContext).setDtvKitSourceEnable(true);
                            PQFeatureCompat.getInstance(mContext).setCurrentSourceInfo(SystemControlManager.SourceInput.DTV, 0, 0);
                        }
                        break;
                    case MSG_INIT_HBBTV_RESOURCE: {
                        Uri uri = (Uri) msg.obj;
                        synchronized (DtvkitTvInputSession.class) {
                            if (mSessionHbbtvInited) break;
                            initHbbtvResource();
                            if (mHbbTvManager != null && uri != null) {
                                mHbbTvManager.setTuneChannelUri(uri);
                            }
                            mSessionHbbtvInited = true;
                            mHbbtvInited = true;
                            Log.i(TAG, "Init hbbtv done");
                        }
                        break;
                    }
                    case MSG_SHOW_BLOCKED_TEXT:
                        if (session.mView != null) {
                            String text = (String) msg.obj;
                            boolean blackColor = false;
                            if (null != mSystemControlManager) {
                                if (mSystemControlManager.getScreenColorForSignalChange() == 0) {
                                    blackColor = true;
                                }
                            }
                            session.mView.showBlockedText(text, session.mIsPip, blackColor);
                        }
                        break;
                    case MSG_HIDE_BLOCKED_TEXT:
                        if (session.mView != null && !hasTunedToBarkerChannel) {
                            session.mView.hideBlockedText();
                        }
                        break;
                    case MSG_SHOW_TUNING_IMAGE:
                        if (session.mView != null) {
                            session.mView.showTuningImage(null);
                        }
                        break;
                    case MSG_HIDE_TUNING_IMAGE:
                        if (session.mView != null && !hasTunedToBarkerChannel) {
                            session.mView.hideTuningImage();
                        }
                        break;
                    case MSG_SHOW_SUBTITLE_VIEW:
                        if (session.mView != null) {
                            session.mView.clearSubtitle();
                            session.mView.hideCCSubtitle();
                            session.mView.setComponentVisibility(COMPONENT_SUBTITLE, true);
                            session.mView.setComponentVisibility(COMPONENT_CC_SUBTITLE, true);
                        }
                        break;
                    case MSG_HIDE_SUBTITLE_VIEW:
                        if (session.mView != null) {
                            session.mView.clearSubtitle();
                            session.mView.hideCCSubtitle();
                            session.mView.setComponentVisibility(COMPONENT_SUBTITLE, false);
                            session.mView.setComponentVisibility(COMPONENT_CC_SUBTITLE, false);
                        }
                        break;
                    case MSG_SET_TELETEXT_MIX_NORMAL:
                        if (!session.mTeleTextMixNormal) {
                            session.mTeleTextMixNormal = true;
                            session.mView.setTeletextMix(TTX_MODE_NORMAL, isSubtitleCTL());
                            Message msg1 = mHandlerThreadHandle.obtainMessage(MSG_SET_RECTANGLE);
                            msg1.arg1 = 0;
                            mHandlerThreadHandle.sendMessage(msg1);
                        }
                        break;
                    case MSG_SET_TELETEXT_MIX_TRANSPARENT: {
                        session.mTeleTextMixNormal = false;
                        session.mView.setTeletextMix(TTX_MODE_TRANSPARENT, isSubtitleCTL());
                        Message msg1 = mHandlerThreadHandle.obtainMessage(MSG_SET_RECTANGLE);
                        msg1.arg1 = 0;
                        mHandlerThreadHandle.sendMessage(msg1);
                    }
                    break;
                    case MSG_SET_TELETEXT_MIX_SEPARATE: {
                        session.mTeleTextMixNormal = false;
                        session.mView.setTeletextMix(TTX_MODE_SEPARATE, isSubtitleCTL());
                        Message msg1 = mHandlerThreadHandle.obtainMessage(MSG_SET_RECTANGLE);
                        msg1.arg1 = 1;
                        mHandlerThreadHandle.sendMessage(msg1);
                    }
                    break;
                    case MSG_SUBTITLE_SHOW_CLOSED_CAPTION:
                        String ccData = (String) msg.obj;
                        boolean bShow = msg.arg1 != 0;
                        if (session.mView != null) {
                            if (bShow && ccData != null) {
                                session.mView.showCCSubtitle(ccData);
                            } else {
                                session.mView.hideCCSubtitle();
                            }
                        }
                        break;
                    case MSG_FILL_SURFACE:
                        fillSurfaceWithFixColor();
                        break;
                    case MSG_EVENT_SHOW_HIDE_OVERLAY:
                        if (session.mView != null) {
                            boolean show = (msg.arg1 == 1);
                            if (show) {
                                session.mView.showOverLay();
                            } else {
                                session.mView.hideOverLay();
                            }
                        }
                        break;
                    case MSG_CAS_OSM_PREPARE_WINDOW:
                        if (session.mView != null) {
                            Bundle args = (Bundle) (msg.obj);
                            String text = args.getString("msg", "");
                            int mode = args.getInt("mode", 0);
                            int x = args.getInt("anchor_x", 0);
                            int y = args.getInt("anchor_y", 0);
                            int w = args.getInt("w", 0);
                            int h = args.getInt("h", 0);
                            int bg = args.getInt("bg", 0);
                            int alpha = args.getInt("alpah", 0);
                            int fg = args.getInt("fg", 0);
                            session.mView.prepareCasWindow(text, mode, x, y, w, h, bg, alpha, fg);
                        }
                        break;
                    case MSG_CAS_OSM_WINDOW_SHOW:
                        if (session.mView != null) {
                            Bundle args = (Bundle) (msg.obj);
                            int mode = args.getInt("mode", 0);
                            int duration = args.getInt("duration", 0);
                            session.mView.showCasMessage(mode);
                            if (duration > 0) {
                                session.mMainHandle.removeMessages(MSG_CAS_OSM_WINDOW_CLEAR);
                                session.mMainHandle.sendEmptyMessageDelayed(MSG_CAS_OSM_WINDOW_CLEAR, duration * 1000);
                            }
                        }
                        break;
                    case MSG_CAS_OSM_WINDOW_CLEAR:
                        if (session.mView != null) {
                            session.mView.clearCasView();
                        }
                        break;
                    case MSG_CAPTION_SWITCH_SUBTITLE_ENABLED:
                        if (mView != null) {
                            if (msg.arg1 == 1) {
                                mView.showCcOverLay();
                            } else {
                                if (!playerIsTeletextStarted()) {
                                    mView.hideCcOverLay();
                                }
                            }
                            if (msg.arg1 == 1) {
                                mNeedReTuneSubtitle = true;
                            }
                            if (mTuneInfo.isDTv) {
                                enableSubtitle(msg.arg1 == 1);
                                if (msg.arg1 == 1) {
                                    if (playerState == PlayerState.PLAYING) {
                                        playerSetSubtitlesOn(true);
                                    }
                                } else {
                                    playerSetSubtitlesOn(false);
                                }
                            }
                        }
                        break;
                    default:
                        Log.d(session.TAG, "MainHandler default");
                        break;
                }
                Log.d(session.TAG, "MainHandler " + msg.what + " done]]]");
                return false;
            }
        }

        private boolean checkRealTimeResolution() {
            boolean result = false;
            if (mTunedChannel == null) {
                return true;
            }
            String serviceType = mTunedChannel.getServiceType();
            //update video track resolution
            if (TvContract.Channels.SERVICE_TYPE_AUDIO_VIDEO.equals(serviceType)) {
                int[] videoSize = playerGetDTVKitVideoSize();
                String realtimeVideoFormat = null;//mSysSettingManager.getVideoFormatFromSys();
                if (videoSize[0] > 0 && videoSize[1] > 0 && videoSize[2] > 0
                        && videoSize[3] >= 0 && videoSize[3] <= 1) {
                    int realHeight = normalizeHeight(videoSize[1]);
                    realtimeVideoFormat = realHeight + (videoSize[3] == 1 ? "P" : "I");
                }
                result = !TextUtils.isEmpty(realtimeVideoFormat);
                if (result) {
                    if (TextUtils.isEmpty(mTunedChannel.getVideoFormat()) && mTunedChannel.getId() >= 0) {
                        String videoFormat = "VIDEO_FORMAT_" + realtimeVideoFormat;
                        mTunedChannel.setVideoFormat(videoFormat);
                        Uri uri = ContentUris.withAppendedId(TvContract.Channels.CONTENT_URI, mTunedChannel.getId());
                        ContentValues cv = new ContentValues();
                        cv.put(TvContract.Channels.COLUMN_VIDEO_FORMAT, videoFormat);
                        cv.put(TvContract.Channels.COLUMN_VIDEO_RESOLUTION, TvContract.Channels.getVideoResolution(videoFormat));
                        mContext.getContentResolver().update(uri, cv, null);
                    }
                    Bundle formatBundle = new Bundle();
                    formatBundle.putString(ConstantManager.PI_FORMAT_KEY, realtimeVideoFormat);
                    formatBundle.putInt(ConstantManager.PI_FRAME_RATE_KEY, videoSize[2]);
                    notifySessionEvent(ConstantManager.EVENT_STREAM_PI_FORMAT, formatBundle);
                    Log.d(TAG, "checkRealTimeResolution notify realtimeVideoFormat = "
                            + realtimeVideoFormat + ", videoSize width = " + videoSize[0]
                            + ", height = " + videoSize[1]);
                }
            }
            return result;
        }

        /**
         * Normalize raw video height to standard resolution.
         * Some decoders return aligned heights (e.g., 1088 for 1080, 544 for 540),
         * this method maps them back to standard values.
         *
         * @param height Raw height from decoder
         * @return Normalized height
         */
        private int normalizeHeight(int height) {
            if (height == 1088) return 1080;
            if (height == 544)  return 540;
            return height;
        }

        private boolean sendCurrentSignalInformation() {
            if (mTunedChannel == null) {
                return false;
            }
            int[] signalInfo = getSignalStatus();
            Bundle signalBundle = new Bundle();
            signalBundle.putInt(ConstantManager.KEY_SIGNAL_STRENGTH, signalInfo[0]);
            signalBundle.putInt(ConstantManager.KEY_SIGNAL_QUALITY, signalInfo[1]);
            notifySessionEvent(ConstantManager.EVENT_SIGNAL_INFO, signalBundle);
            Log.d(TAG, "sendCurrentSignalInformation notify signalStrength = " + signalInfo[0]
                    + ", signalQuality = " + signalInfo[1]);
            return true;
        }

        private void setAdMain(int param1) {
            boolean result = playerSelectAudioTrack(param1);
            Log.d(TAG, "setAdMain result=" + result + ", setAudioStream " + param1);
        }

        private void setTimeshiftPlay(Uri uri) {
            Log.i(TAG, "setTimeshiftPlay " + uri);

            initDvrPlaybackTuner();
            mSessionState = SessionState.TUNED;
            RecordedProgram recordedProgram = getRecordedProgram(uri);
            if (recordedProgram != null) {
                recordProgramUri = uri;
                onFinish(false, true);
                DtvkitGlueClient.getInstance().registerSignalHandler(mHandler);
                mAudioADAutoStart = playerGetAudioDescriptionOn(iAudioOutputId);
                mIsTimeshiftingPlayed = true;
                if (dvrPlay(INDEX_FOR_MAIN, recordedProgram.getRecordingDataUri(),
                        mAudioADAutoStart, true)) {
                    notifyChannelRetuned(uri);
                } else {
                    DtvkitGlueClient.getInstance().unregisterSignalHandler(mHandler);
                    notifyVideoUnavailable(TvInputManager.VIDEO_UNAVAILABLE_REASON_UNKNOWN);
                    //releaseDvrPlaybackTuner(); not need release dvr tuner here, only release with session lifecycle
                }
            }
        }

        private void setTimeshiftResume() {
            Log.i(TAG, "setTimeShiftResume ");
            if (playerResume()) {
                playSpeed = 1;
            }
        }

        private void setTimeshiftPause() {
            Log.i(TAG, "setTimeshiftPause ");
            if (playTimeshiftRecordingInSession(true, true)) {
                Log.i(TAG, "starting pause playback ");
            } else {
                Log.i(TAG, "player pause ");
                if (playerPause()) {
                    playSpeed = 0;
                }
            }
        }

        private void setTimeshiftSeek(long timeMs) {
            Log.i(TAG, "setTimeShiftSeekTo:  " + timeMs);
            if (timeshiftRecorderState == RecorderState.RECORDING) {
                if (!mIsTimeshiftingPlayed) {
                    playTimeshiftRecordingInSession(false, timeMs != startPosition);
                } else {
                    //diff time may change within 1s, add extra 1s to prevent it from playing
                    // previous program when seeking to the beginning of current in timeshift mode
                    long rawMsPosition = (timeMs - (originalStartPosition + PropSettingManager.getStreamTimeDiff()));
                    long floorPosition = rawMsPosition % 1000;
                    long position = rawMsPosition / 1000 + (floorPosition > 0 ? 1 : 0);
                    playerSeekTo(Math.max(0, position));
                }
            } else {
                playerSeekTo(timeMs / 1000);
            }
        }

        private void setTimeShiftSetPlaybackParams(PlaybackParams params) {
            Log.i(TAG, "setTimeShiftSetPlaybackParams:  " + params);
            float speed = params.getSpeed();
            Log.i(TAG, "speed: " + speed);
            if (speed != playSpeed) {
                playTimeshiftRecordingInSession(false, true);
                if (playerSetSpeed(speed)) {
                    playSpeed = speed;
                }
            }
        }

        private void playerSeekTo(long positionSecs) {
            mMainHandle.removeMessages(MSG_SHOW_SUBTITLE_VIEW);
            mMainHandle.removeMessages(MSG_HIDE_SUBTITLE_VIEW);

            mMainHandle.obtainMessage(MSG_HIDE_SUBTITLE_VIEW).sendToTarget();
            try {
                JSONArray args = new JSONArray();
                args.put(INDEX_FOR_MAIN);
                args.put(positionSecs);
                DtvkitGlueClient.getInstance().request("Player.seekTo", args);
            } catch (Exception ignored) {
            }
            Message msg = mMainHandle.obtainMessage(MSG_SHOW_SUBTITLE_VIEW);
            mMainHandle.sendMessageDelayed(msg, 1000);
        }

        // use this instead of playerPlayTimeshiftRecording directly
        private boolean playTimeshiftRecordingInSession(boolean paused,             boolean current) {
            boolean ret = false;
            if (!mIsTimeshiftingPlayed) {
                /*
                  The mheg may hold an external_control in the dtvkit,
                  which upset the normal av process following, so stop it first,
                  thus, mheg will not be valid since here to the next onTune.
                */
                //mhegStop();
                ret = playerPlayTimeshiftRecording(paused, current);
                mIsTimeshiftingPlayed = ret;
            } else {
                Log.w(TAG, "playTimeshiftRecordingInSession state:" + timeshiftRecorderState);
            }
            return ret;
        }

        // use this instead of playerStopTimeshiftRecording directly
        boolean stopTimeshiftRecordingInSession(boolean returnToLive) {
            boolean ret = playerStopTimeshiftRecording(returnToLive);
            if (ret) {
                mIsTimeshiftingPlayed = false;
            }
            return ret;
        }

        private void tryStartTimeshifting() {
            boolean success = false;
            if (FeatureUtil.getFeatureSupportTimeshifting()) {
                resetRecordingPath(true);
                initDvrTimeshiftTuner();
                if (timeshiftRecorderState == RecorderState.STOPPED) {
                    numActiveRecordings = recordingGetNumActiveRecordings();
                    Log.i(TAG, "numActiveRecordings: " + numActiveRecordings);
                    if (recordingPending) {
                        numActiveRecordings += 1;
                        Log.i(TAG, "recordingPending: +1");
                    }
                    if (numActiveRecordings >= numRecorders
                            || numActiveRecordings >= getNumRecordersLimit()) {
                        timeshiftAvailable.setNo();
                    }
                }
                playerSetTimeshiftBufferSize(getTimeshiftBufferSizeMins(), getTimeshiftBufferSizeMBs());
                Log.i(TAG, "tryStartTimeshifting timeshiftAvailable: " + timeshiftAvailable
                        + ", timeshiftRecorderState: " + timeshiftRecorderState);
                if (timeshiftAvailable.isAvailable()) {
                    if (timeshiftRecorderState != RecorderState.STOPPED) {
                        Log.w(TAG, "tryStartTimeshifting do nothing, timeshift is not stopped.");
                        //releaseDvrTimeshiftTuner(); for quickly start timeshift, not response for second time
                        return;
                    }
                    timeshiftRecorderState = RecorderState.STARTING;
                    if (playerStartTimeshiftRecording()) {
                        Log.i(TAG, "tryStartTimeshifting OK");
                        success = true;
                        if (null != mGingaManager) {
                            mGingaManager.stopAllGingaApplications();//Do timeshift stop ginga app
                        }
                    } else {
                        timeshiftRecorderState = RecorderState.STOPPED;
                        Log.e(TAG, "tryStartTimeshifting fail");
                    }
                }
                if (!success) {
                    showToast(R.string.timeshift_unavailable_program);
                }
            } else  {
                showToast(R.string.timeshift_unsupported_system);
            }
            if (!success) {
                notifyTimeShiftStatusChanged(TvInputManager.TIME_SHIFT_STATUS_UNAVAILABLE);
                releaseDvrTimeshiftTuner();
            }
        }

        private void tryStopTimeshifting() {
            if (FeatureUtil.getFeatureSupportTimeshifting()) {
                Log.i(TAG, "tryStopTimeshifting timeshiftAvailable: " + timeshiftAvailable
                        + ", timeshiftRecorderState = " + timeshiftRecorderState);
                if (timeshiftAvailable.isAvailable()) {
                    // timeshiftRecorderState maybe changed to STOPPED state due to dtvkit
                    // internal reason (when usb unplug), not by user.
                    if ((timeshiftRecorderState == RecorderState.RECORDING || mIsTimeshiftingPlayed)) {
                        if (stopTimeshiftRecordingInSession(true)) {
                            Log.d(TAG, "tryStopTimeshifting OK");
                        } else {
                            Log.d(TAG, "tryStopTimeshifting fail");
                            notifyTimeShiftStatusChanged(TvInputManager.TIME_SHIFT_STATUS_UNAVAILABLE);
                        }
                        releaseDvrTimeshiftTuner();
                    }
                } else {
                    Log.w(TAG, "tryStopTimeshifting not available");
                    notifyTimeShiftStatusChanged(TvInputManager.TIME_SHIFT_STATUS_UNAVAILABLE);
                }
            } else {
                notifyTimeShiftStatusChanged(TvInputManager.TIME_SHIFT_STATUS_UNAVAILABLE);
            }
        }

        public void sendMsgTryStartTimeshift(int delay) {
            if (mHandlerThreadHandle != null) {
                mHandlerThreadHandle.removeMessages(MSG_TRY_START_TIMESHIFT);
                mHandlerThreadHandle.sendEmptyMessageDelayed(MSG_TRY_START_TIMESHIFT, delay);
            }
        }

        public void sendMsgTryStopTimeshift(int delay) {
            if (mHandlerThreadHandle != null) {
                mHandlerThreadHandle.removeMessages(MSG_TRY_STOP_TIMESHIFT);
                mHandlerThreadHandle.sendEmptyMessageDelayed(MSG_TRY_STOP_TIMESHIFT, delay);
            }
        }

        public void sendMsgTsUpdate(int delay) {
            if (mHandlerThreadHandle != null) {
                mHandlerThreadHandle.removeMessages(MSG_TS_UPDATE);
                mHandlerThreadHandle.sendEmptyMessageDelayed(MSG_TS_UPDATE, delay);
            }
        }

        @SuppressWarnings("unused")
        private void scheduleTimeshiftRecordingTask() {
            final long SCHEDULE_TIMESHIFT_RECORDING_DELAY_MILLIS = 1000 * 2;
            Log.i(TAG, "calling scheduleTimeshiftRecordingTask");
            if (mHandlerThreadHandle != null) {
                mHandlerThreadHandle.removeMessages(MSG_SCHEDULE_TIMESHIFT_RECORDING_TASK);
                mHandlerThreadHandle.sendEmptyMessageDelayed(MSG_SCHEDULE_TIMESHIFT_RECORDING_TASK, SCHEDULE_TIMESHIFT_RECORDING_DELAY_MILLIS);
            }
        }

        @SuppressWarnings("unused")
        private void removeScheduleTimeshiftRecordingTask() {
            Log.i(TAG, "calling removeScheduleTimeshiftRecordingTask");
            if (mHandlerThreadHandle != null) {
                mHandlerThreadHandle.removeMessages(MSG_SCHEDULE_TIMESHIFT_RECORDING_TASK);
            }
        }

        private void timeshiftRecordingTask() {
            Log.i(TAG, "timeshiftRecordingTask");
            resetRecordingPath();
            tryStartTimeshifting();
        }

        private boolean getIsFixedTunnel() {
            File userDir = new File("/sys/module/dvb_demux/");
            if (userDir.exists() || (PropSettingManager.getInt("vendor.tv.fixed_tunnel", 0) == 1)) {
                return true;
            }
            return false;
        }

        private int getTimeshiftBufferSizeMins() {
            return PropSettingManager.getInt("vendor.tv.dtv.tf.mins", timeshiftBufferSizeMins);
        }

        private int getTimeshiftBufferSizeMBs() {
            return PropSettingManager.getInt("vendor.tv.dtv.tf.mbs", timeshiftBufferSizeMBs);
        }

        private void sendBundleToAppByTif(String action, Bundle event) {
            Log.d(TAG, "sendBundleToAppByTif action = " + action + ", event = " + event);
            notifySessionEvent(action, event);
        }

        private void processCasEvents(JSONObject event) {
            JSONObject casEvent = null;
            try {
                String casString = (String) (event.get("CasJsonString"));
                if (!TextUtils.isEmpty(casString)) {
                    casEvent = new JSONObject(casString.trim());
                }
            } catch (Exception e) {
            }
            if (casEvent != null) {
                String type = casEvent.optString("type");
                if ("OsdAttr".equals(type)) {
                    if (mMainHandle != null) {
                        mMainHandle.removeMessages(MSG_CAS_OSM_PREPARE_WINDOW);
                        Message message = mMainHandle.obtainMessage(MSG_CAS_OSM_PREPARE_WINDOW);
                        Bundle args = new Bundle();
                        args.putString("msg", casEvent.optString("osdContent", ""));
                        args.putInt("mode", casEvent.optInt("osdMode", 0));
                        args.putInt("anchor_x", casEvent.optInt("osdX", 0));
                        args.putInt("anchor_y", casEvent.optInt("osdY", 0));
                        args.putInt("w", casEvent.optInt("osdW", 0));
                        args.putInt("h", casEvent.optInt("osdH", 0));
                        args.putInt("bg", casEvent.optInt("osdBackground", 0));
                        args.putInt("alpah", casEvent.optInt("osdAlpha", 0));
                        args.putInt("fg", casEvent.optInt("osdForeground", 0));
                        message.obj = (Object) (args);
                        mMainHandle.sendMessage(message);
                    }
                } else if ("OsdDisplay".equals(type)) {
                    if (mMainHandle != null) {
                        mMainHandle.removeMessages(MSG_CAS_OSM_WINDOW_CLEAR);
                        mMainHandle.removeMessages(MSG_CAS_OSM_WINDOW_SHOW);
                        Message message = mMainHandle.obtainMessage(MSG_CAS_OSM_WINDOW_SHOW);
                        Bundle args = new Bundle();
                        args.putInt("mode", casEvent.optInt("osdDisplayMode", 0));
                        args.putInt("duration", casEvent.optInt("osdDisplayDuration", 0));
                        message.obj = (Object) (args);
                        mMainHandle.sendMessage(message);
                    }
                } else {
                    if ("DscState".equals(type)) {
                        int state = casEvent.optInt("DscState", 0);
                        int pathType = casEvent.optInt("pathType", 0);
                        int scrambledMsg = state + MSG_SHOW_BLOCKED_TEXT;
                        if (pathType == 0 && mMainHandle != null) {
                            mMainHandle.sendEmptyMessage(scrambledMsg);
                        }
                    }
                    Bundle bundle = new Bundle();
                    bundle.putString("cas", casEvent.toString());
                    notifySessionEvent("cas_event", bundle);
                }
            }
        }

        private void onCasRequest(Bundle request) {
            if (mParameterManager != null) {
                long session = request.getLong("session");
                String casInputJson = request.getString("CasJsonString");
                String ret = mParameterManager.casSessionRequest(session, casInputJson);
                if (!TextUtils.isEmpty(ret)) {
                    Bundle bundle = new Bundle();
                    bundle.putString("cas", ret.trim());
                    notifySessionEvent("cas_event", bundle);
                }
            }
        }

        private void requestBlockChannel(long channelId, boolean isLocked) {
            Channel channel = getChannel(channelId);
            if (channel != null) {
                if (Channel.isATV(channel)) {
                    InternalProviderData data = channel.getInternalProviderData();
                    if (data == null) {
                        Log.d(TAG, "requestBlockChannel channel data is null ");
                        return;
                    }
                    if (mParameterManager != null) {
                        try {
                            // only for trunk used
                            if (!mParameterManager.getATvSystemControlOn()) {
                                mParameterManager.setATvSystemControlOn(true);
                            }
                            int unikey = Integer.parseInt((String) data.get("unikey")); //unikey
                            mParameterManager.setATVChannelBlock(isLocked, unikey);
                        } catch (Exception e) {
                            e.printStackTrace();
                        }
                        if (mTunedChannel != null && (mTunedChannel.getId() == channelId)) {
                            if (mMainHandle != null) {
                                mMainHandle.removeMessages(MSG_EVENT_SHOW_HIDE_OVERLAY);
                                Message msg = mMainHandle.obtainMessage(MSG_EVENT_SHOW_HIDE_OVERLAY);
                                msg.arg1 = isLocked ? 0 : 1;
                                mMainHandle.sendMessageDelayed(msg, 0);
                            }
                            if (!isLocked) {
                                notifyContentAllowed();
                            }
                        }
                    }
                } else {
                    String dvbUri = getChannelInternalDvbUri(channel);
                    if (mParameterManager != null) {
                        mParameterManager.setChannelBlock(isLocked, dvbUri);
                        if (mTunedChannel != null && (mTunedChannel.getId() == channelId)) {
                            if (mMainHandle != null) {
                                mMainHandle.removeMessages(MSG_EVENT_SHOW_HIDE_OVERLAY);
                                Message msg = mMainHandle.obtainMessage(MSG_EVENT_SHOW_HIDE_OVERLAY);
                                msg.arg1 = isLocked ? 0 : 1;
                                mMainHandle.sendMessageDelayed(msg, 0);
                            }
                            if (!isLocked) {
                                notifyContentAllowed();
                            }
                        }
                    }
                }
            }
        }

        private Channel getChannel(long channelId) {
            return TvContractUtils.getChannel(mContentResolver, TvContract.buildChannelUri(channelId));
        }

        private String createQuerySelection(int dvbSource) {
            String result = null;

            switch (dvbSource) {
                case ParameterManager.SIGNAL_COFDM:
                    result = "type=\"TYPE_DVB_T\" or type=\"TYPE_DVB_T2\"";
                    break;
                case ParameterManager.SIGNAL_QAM:
                    result = "type=\"TYPE_DVB_C\"";
                    break;
                case ParameterManager.SIGNAL_QPSK:
                    result = "type=\"TYPE_DVB_S\" or type=\"TYPE_DVB_S2\"";
                    break;
                case ParameterManager.SIGNAL_ISDBT:
                    result = "type=\"TYPE_ISDB_T\" or type=\"TYPE_PAL\" or type=\"TYPE_NTSC\" or type=\"TYPE_SECAM\"";
                    break;
                case ParameterManager.SIGNAL_ANALOG:
                    result = "type=\"TYPE_PAL\" or type=\"TYPE_NTSC\" or type=\"TYPE_SECAM\"";
                    break;
                case ParameterManager.SIGNAL_DTMB:
                    result = "type=\"TYPE_DTMB\"";
                    break;
                default:
                    break;
            }
            return result;
        }

        private Channel getFirstChannel(int dvbSource) {
            Channel channel = null;
            Cursor cursor = null;
            Uri uri = TvContract.buildChannelsUriForInput(mInputId);
            String signalType = TvContractUtils.dvbSourceToChannelTypeString(dvbSource);
            String signalSelection = createQuerySelection(dvbSource);
            if (FeatureUtil.isReferencePlusTv()) {
                signalSelection = null;
            }
            try {
                if (uri != null) {
                    cursor = outService.getContentResolver().query(uri, Channel.PROJECTION, signalSelection, null, null);
                }
                if (cursor == null || cursor.getCount() == 0) {
                    Log.w(TAG, "getFirstChannel total=0");
                    return null;
                }

                int ATvFlag = 10; // see DTvKitEpgSync
                boolean ignoreDTv = false;
                if (dvbSource == ParameterManager.SIGNAL_COFDM
                    || dvbSource == ParameterManager.SIGNAL_QAM
                    || dvbSource == ParameterManager.SIGNAL_QPSK
                    || dvbSource == ParameterManager.SIGNAL_DTMB) {
                    ATvFlag = -1;
                } else if (dvbSource == ParameterManager.SIGNAL_ISDBT) {
                    String dtvType = mDataManager.getStringParameters(DataManager.KEY_TV_DTV_TYPE);
                    if (TextUtils.equals(TvContract.Channels.TYPE_ATSC_C, dtvType)) {
                        ATvFlag = 7;
                        ignoreDTv = true;
                    } else {
                        ATvFlag = 6;
                    }
                } else if (dvbSource == ParameterManager.SIGNAL_ATSC_T) {
                    ATvFlag = 0;
                } else if (dvbSource == ParameterManager.SIGNAL_ATSC_C) {
                    ATvFlag = 1;
                }

                while (cursor.moveToNext()) {
                    Channel nextChannel = Channel.fromCursor(cursor);
                    if (!nextChannel.isSearchable() || !nextChannel.isBrowsable()) {
                        continue;
                    }
                    if (Channel.isATV(nextChannel) && nextChannel.getAntennaType() == ATvFlag) {
                        channel = nextChannel;
                        break;
                    } else if (!ignoreDTv && !Channel.isATV(nextChannel) && nextChannel.getType().contains(signalType)) {
                        channel = nextChannel;
                        break;
                    }
                }
            } catch (Exception e) {
                Log.e(TAG, " " + e.getMessage());
            } finally {
                if (cursor != null) {
                    cursor.close();
                }
            }
            return channel;
        }

        protected void dump(FileDescriptor fd, PrintWriter writer, String[] args) {
            final IndentingPrintWriter pw = new IndentingPrintWriter(writer, "  ");
            pw.increaseIndent();
            pw.println(this);
            pw.increaseIndent();
            if (mHandlerThreadHandle != null) {
                mHandlerThreadHandle.dump(pw, "");
            }
            pw.println("Session   state:" + mSessionState);
            pw.println("TimeShift state:" + timeshiftRecorderState);
            pw.println("LiveTv    state:" + playerState);
            pw.println("Current:" + mTunedChannel);
            pw.println("CaptionEnabled :" + mCaptionEnabled);
            if (mView != null) {
                pw.println("OverlayView:" + mWinWidth + "x" + mWinHeight);
                pw.println(mView);
                mView.test(args);
            }
            pw.println("Surface:" + mSurface);
            if (mHbbTvManager != null) {
                pw.println("HbbTv: enabled");
            }
            pw.decreaseIndent();
        }

        @Override
        public String toString() {
            return "[" + getClass().getSimpleName()
                    + ", index=" + mCurrentSessionIndex
                    + ", instance=0x" + Integer.toHexString(System.identityHashCode(this))
                    + "]";
        }

        private void sendAuthUrlUpdateBroadcast(JSONObject data) {
            if (null == data) {
                Log.d(TAG, "sendAuthUrlUpdateBroadcast error not have Auth Url");
                return;
            }
            try {
                if (true == data.getBoolean("accepted")) {
                    String authUrl = data.getString("auth_url");
                    Log.d(TAG, "sendAuthUrlUpdateBroadcast authUrl : " + authUrl);
                    Intent intent = new Intent();
                    Bundle fvpData = new Bundle();
                    fvpData.putString("auth_url", authUrl);
                    intent.setAction("com.android.tv.fvp.INTENT_ACTION");
                    intent.setComponent(new ComponentName("com.droidlogic.android.tv", "com.android.tv.fvp.FvpIntentReceiver"));
                    intent.putExtra("FVP_TYPE", "auth_update");
                    intent.putExtra("FVP_CONFIG", fvpData);
                    outService.sendBroadcast(intent);
                } else {
                    Log.d(TAG, "sendAuthUrlUpdateBroadcast accepted false ");
                }
            } catch (Exception e) {
                Log.i(TAG, "prepareAuthUrl Exception = " + e.getMessage());
            }
        }

        private boolean isIpChannel(Channel channel) {
            boolean isIpChannel = false;
            InternalProviderData data = channel.getInternalProviderData();
            if (null != data) {
                try {
                    String serviceType = (String)data.get("service_type");
                    if (null != serviceType) {
                        isIpChannel = serviceType.contains("IP");
                    }
                } catch (Exception e) {
                    Log.d(TAG, "isIpChannel Exception : " + e);
                }
            }
            return isIpChannel;
        }

        private boolean playerSelectSubtitleTrack(int index) {
            return playerSelectSubtitleTrackById(INDEX_FOR_MAIN, index);
        }

        private boolean playerPipSelectSubtitleTrack(int index) {
            return playerSelectSubtitleTrackById(INDEX_FOR_PIP, index);
        }

        private boolean playerSelectSubtitleTrackById(int id, int index) {
            if (DtvkitHelper.getDtvSystem() == DtvkitHelper.DTV_SYS_ATSC) {
                CaptionTool.getInstance().saveCcIndex(getApplicationContext(), index, false);
            }
            try {
                JSONArray args = new JSONArray();
                args.put(id);
                args.put(index);
                DtvkitGlueClient.getInstance().request("Player.setSubtitleStream", args);
            } catch (Exception e) {
                Log.e(TAG, "playerSelectSubtitleTrack = " + e.getMessage());
                return false;
            }
            return true;
        }

        private boolean playerSelectTeletextTrack(int index) {
            return playerSelectTeletextTrackById(INDEX_FOR_MAIN, index);
        }

        private boolean playerPipSelectTeletextTrack(int index) {
            return playerSelectTeletextTrackById(INDEX_FOR_PIP, index);
        }

        private boolean playerSelectTeletextTrackById(int id, int index) {
            try {
                JSONArray args = new JSONArray();
                args.put(id);
                args.put(index);
                DtvkitGlueClient.getInstance().request("Player.setTeletextStream", args);
            } catch (Exception e) {
                Log.e(TAG, "playerSelectTeletextTrack = " + e.getMessage());
                return false;
            }
            return true;
        }

        private boolean playerStartTeletext(int index) {
            return playerStartTeletextById(INDEX_FOR_MAIN, index);
        }

        private boolean playerPipStartTeletext(int index) {
            return playerStartTeletextById(INDEX_FOR_PIP, index);
        }

        //called when teletext on
        private boolean playerStartTeletextById(int id, int index) {
            try {
                JSONArray args = new JSONArray();
                args.put(id);
                args.put(index);
                mIsTeletextStarted = DtvkitGlueClient.getInstance().request("Player.startTeletext", args).getBoolean("data");
            } catch (Exception e) {
                Log.e(TAG, "playerStartTeletext = " + e.getMessage());
                return false;
            }
            return true;
        }

        private boolean playerStopTeletext() {
            return playerStopTeletext(INDEX_FOR_MAIN);
        }

        private boolean playerPipStopTeletext() {
            return playerStopTeletext(INDEX_FOR_PIP);
        }

        //called when teletext off
        private boolean playerStopTeletext(int index) {
            try {
                JSONArray args = new JSONArray();
                args.put(index);
                DtvkitGlueClient.getInstance().request("Player.stopTeletext", args);
            } catch (Exception e) {
                Log.e(TAG, "playerStopTeletext = " + e.getMessage());
                return false;
            }
            return true;
        }

        private boolean playerPauseTeletext() {
            return playerPauseTeletext(INDEX_FOR_MAIN);
        }

        private boolean playerPipPauseTeletext() {
            return playerPauseTeletext(INDEX_FOR_PIP);
        }

        private boolean playerPauseTeletext(int index) {
            try {
                JSONArray args = new JSONArray();
                args.put(index);
                DtvkitGlueClient.getInstance().request("Player.pauseTeletext", args);
            } catch (Exception e) {
                Log.e(TAG, "playerPauseTeletext = " + e.getMessage());
                return false;
            }
            return true;
        }

        private boolean playerResumeTeletext() {
            return playerResumeTeletext(INDEX_FOR_MAIN);
        }

        private boolean playerPipResumeTeletext() {
            return playerResumeTeletext(INDEX_FOR_PIP);
        }

        private boolean playerResumeTeletext(int index) {
            try {
                JSONArray args = new JSONArray();
                args.put(index);
                DtvkitGlueClient.getInstance().request("Player.resumeTeletext", args);
            } catch (Exception e) {
                Log.e(TAG, "playerResumeTeletext = " + e.getMessage());
                return false;
            }
            return true;
        }

        private boolean playerIsTeletextDisplayed() {
            return playerIsTeletextDisplayed(INDEX_FOR_MAIN);
        }

        private boolean playerPipIsTeletextDisplayed() {
            return playerIsTeletextDisplayed(INDEX_FOR_PIP);
        }

        private boolean playerIsTeletextDisplayed(int index) {
            boolean on = false;
            try {
                JSONArray args = new JSONArray();
                args.put(index);
                on = DtvkitGlueClient.getInstance().request("Player.isTeletextDisplayed", args).getBoolean("data");
            } catch (Exception e) {
                Log.e(TAG, "playerResumeTeletext = " + e.getMessage());
            }
            return on;
        }

        private boolean playerIsTeletextStarted() {
            return playerIsTeletextStarted(INDEX_FOR_MAIN);
        }

        private boolean playerPipIsTeletextStarted() {
            return playerIsTeletextStarted(INDEX_FOR_PIP);
        }

        private boolean playerIsTeletextStarted(int index) {
            boolean on = false;
            try {
                JSONArray args = new JSONArray();
                args.put(index);
                on = DtvkitGlueClient.getInstance().request("Player.isTeletextStarted", args).getBoolean("data");
            } catch (Exception e) {
                Log.e(TAG, "playerIsTeletextStarted = " + e.getMessage());
            }
            Log.d(TAG, "playerIsTeletextStarted on = " + on);
            return on;
        }

        protected boolean playerSetTeletextOn(boolean on, int index) {
            return playerSetTeletextOnById(INDEX_FOR_MAIN, on, index);
        }

        private boolean playerPipSetTeletextOn(boolean on, int index) {
            return playerSetTeletextOnById(INDEX_FOR_PIP, on, index);
        }

        private boolean playerSetTeletextOnById(int id, boolean on, int index) {
            boolean result;
            if (on) {
                result = playerStartTeletextById(id, index);
            } else {
                result = playerStopTeletext(id);
            }
            return result;
        }

        private boolean playerIsTeletextOn() {
            return playerIsTeletextOn(INDEX_FOR_MAIN);
        }

        private boolean playerPipIsTeletextOn() {
            return playerIsTeletextOn(INDEX_FOR_PIP);
        }

        private boolean playerIsTeletextOn(int index) {
            return playerIsTeletextStarted(index);
        }

        private boolean playerNotifyTeletextEvent(int event) {
            return playerNotifyTeletextEvent(INDEX_FOR_MAIN, event);
        }

        private boolean playerPipNotifyTeletextEvent(int event) {
            return playerNotifyTeletextEvent(INDEX_FOR_PIP, event);
        }

        private boolean playerNotifyTeletextEvent(int index, int event) {
            try {
                JSONArray args = new JSONArray();
                args.put(index);
                args.put(event);
                DtvkitGlueClient.getInstance().request("Player.notifyTeletextEvent", args);
            } catch (Exception e) {
                Log.e(TAG, "playerNotifyTeletextEvent = " + e.getMessage());
                return false;
            }
            return true;
        }

        private void initDvrPlaybackTuner() {
            if (FeatureUtil.getFeatureSupportTunerFramework()) {
                Log.i(TAG, "initDvrPlaybackTuner");
                if (null == mDvrPlaybackTuner) {
                    Tuner tuner = new Tuner(mContext, null, PRIORITY_HINT_USE_CASE_TYPE_PLAYBACK);
                    mDvrPlaybackTuner = new TunerAdapter(tuner, TunerAdapter.TUNER_TYPE_DVR_PLAY);
                    mDvrPlaybackTuner.saveMainSurface(mSurface);//Test For Playback
                } else {
                    Log.i(TAG, "DvrPlaybackTuner has instance mDvrPlaybackTuner : " + mDvrPlaybackTuner);
                }
            }
        }

        private void releaseDvrPlaybackTuner() {
            if (FeatureUtil.getFeatureSupportTunerFramework()) {
                Log.i(TAG, "releaseDvrPlaybackTuner");
                if (null != mDvrPlaybackTuner) {
                    mDvrPlaybackTuner.release();
                    mDvrPlaybackTuner = null;
                } else {
                    Log.i(TAG, "DvrPlaybackTuner has release");
                }
            }
        }

        private void initDvrTimeshiftTuner () {
            if (FeatureUtil.getFeatureSupportTunerFramework()) {
                Log.i(TAG, "initDvrTimeshiftTuner");
                //timeshift record and timeshift play need different tuner object.
                if (null == mDvrTimeShiftRecordTuner) {
                    Tuner timeShiftRecordTuner = new Tuner(mContext, null, PRIORITY_HINT_USE_CASE_TYPE_RECORD);
                    mDvrTimeShiftRecordTuner = new TunerAdapter(timeShiftRecordTuner, TunerAdapter.TUNER_TYPE_DVR_TIMESHIFT_RECORD);
                } else {
                    Log.i(TAG, "DvrTimeShiftRecordTuner has instance DvrTimeShiftRecordTuner : " + mDvrTimeShiftRecordTuner);
                }
                initDvrPlaybackTuner();
            }
        }

        private void releaseDvrTimeshiftTuner() {
            if (FeatureUtil.getFeatureSupportTunerFramework()) {
                Log.i(TAG, "releaseDvrTimeshiftTuner");
                synchronized (this) {// onSignal and work thread will call this function so need synchronized
                    if (null != mDvrTimeShiftRecordTuner) {
                        mDvrTimeShiftRecordTuner.release();
                        mDvrTimeShiftRecordTuner = null;
                    } else {
                        Log.i(TAG, "DvrTimeShiftRecordTuner has release");
                    }
                    releaseDvrPlaybackTuner();
                }
            }
        }

        private void initFCCTuner() {
            if (FeatureUtil.getFeatureSupportTunerFramework() && FeatureUtil.getFeatureSupportFcc()) {
                Log.i(TAG, "initFCCTuner");
                if ((null != mTunerAdapterFCCPrev) || (null != mTunerAdapterFCCNext)) {
                    Log.e(TAG, "initFCCTuner error has init");
                } else {
                    Tuner tunerFCCPrev = new Tuner(mContext, null, PRIORITY_HINT_USE_CASE_TYPE_LIVE);
                    mTunerAdapterFCCPrev = new TunerAdapter(tunerFCCPrev, TunerAdapter.TUNER_TYPE_LIVE_1);
                    Tuner tunerFCCNext = new Tuner(mContext, null, PRIORITY_HINT_USE_CASE_TYPE_LIVE);
                    mTunerAdapterFCCNext = new TunerAdapter(tunerFCCNext, TunerAdapter.TUNER_TYPE_LIVE_2);
                }
            }
        }

        private void releaseFCCTuner() {
            if (FeatureUtil.getFeatureSupportTunerFramework()) {
                Log.i(TAG, "releaseFCCTuner");
                if (null != mTunerAdapterFCCPrev) {
                    mTunerAdapterFCCPrev.release();
                    mTunerAdapterFCCPrev = null;
                }
                if (null != mTunerAdapterFCCNext) {
                    mTunerAdapterFCCNext.release();
                    mTunerAdapterFCCNext = null;
                }
            }
        }

        private void setFCCTunerSurface(Surface surface) {
            if (FeatureUtil.getFeatureSupportTunerFramework() && FeatureUtil.getFeatureSupportFcc()) {
                Log.d(TAG, "setFCCTunerSurface surface : " + surface);
                if (null != mTunerAdapterFCCNext) {
                    mTunerAdapterFCCNext.saveMainSurface(surface);
                }
                if (null != mTunerAdapterFCCPrev) {
                    mTunerAdapterFCCPrev.saveMainSurface(surface);
                }
            }
        }

        private void initLiveTuner(DtvkitTvInput service, String sessionId, boolean isPip) {
            if (FeatureUtil.getFeatureSupportTunerFramework()) {
                Log.i(TAG, "initLiveTuner isPip: " + isPip);
                if (true == isPip) {
                    Tuner tuner = new Tuner(service.getApplicationContext(), sessionId, PRIORITY_HINT_USE_CASE_TYPE_LIVE);
                    mPipTunerAdapter = new TunerAdapter(tuner, TunerAdapter.TUNER_TYPE_LIVE_1);
                } else {
                    synchronized (mMainTunerResourceLock) {
                        if (null == mMainTuner) {
                            Tuner tuner = new Tuner(service.getApplicationContext(), sessionId, PRIORITY_HINT_USE_CASE_TYPE_LIVE);
                            mMainTuner = new TunerAdapter(tuner, TunerAdapter.TUNER_TYPE_LIVE_0);
                        } else {
                            if (null == mRecordingSession) {
                                Log.i(TAG, "old session is not release, so not need create");
                            } else {
                                Log.i(TAG, "resume from record session, not need greate new");
                            }
                        }
                    }
                    if (FeatureUtil.getFeatureSupportFcc()) {
                        initFCCTuner();
                    }
                }
            }
        }

        private void setLiveTunerSurface(Surface surface, boolean isPip) {
            if (FeatureUtil.getFeatureSupportTunerFramework()) {
                Log.d(TAG, "setLiveTunerSurface surface : " + surface + " isPip : " + isPip);
                if (true == isPip) {
                    if (null != mPipTunerAdapter) {
                        mPipTunerAdapter.savePipSurface(surface);
                    }
                    if (null != mMainTuner) {
                        mMainTuner.savePipSurface(surface);
                        mBackgroundTuner.savePipSurface(surface);//PIP may be need get surface dynamically
                    }
                } else {
                    if (null != mPipTunerAdapter) {
                        mPipTunerAdapter.saveMainSurface(surface);
                    }

                    if (null != mMainTuner) {
                        mMainTuner.saveMainSurface(surface);
                        mBackgroundTuner.saveMainSurface(surface);//set surface to background tuner for prepare other using
                    } else {
                        Log.d(TAG, "setLiveTunerSurface error main tuner is null need new one");
                        initLiveTuner(outService, null, false);
                        if (null != mMainTuner) {
                            mMainTuner.saveMainSurface(surface);
                        }
                        mBackgroundTuner.saveMainSurface(surface);//set surface to background tuner for prepare other using
                    }
                }
            }
        }

        private void releaseLiveTuner(boolean isPip) {
            if (FeatureUtil.getFeatureSupportTunerFramework()) {
                Log.i(TAG, "releaseLiveTuner isPip: " + isPip);
                if (true == isPip) {
                    if (null != mPipTunerAdapter) {
                        mPipTunerAdapter.release();
                        mPipTunerAdapter = null;
                    }
                } else {
                    Log.i(TAG, "RecordingSession : " + mRecordingSession);
                    if (null == mRecordingSession) {
                        if (null != mMainTuner) {
                            synchronized (mMainTunerResourceLock) {
                                if (!hasAnotherSession(this, true)) {
                                    mMainTuner.release();
                                    mMainTuner = null;
                                } else {
                                    Log.i(TAG, "other main session has create, so not need release");
                                }
                            }//for quickly return live tv, last session is released and new session is created together
                        }
                    } else {
                        Log.i(TAG, "there is record working, so not release frontend resource");
                    } //there is record session so need background record not release frontend release
                }
            }
        }

        private boolean sendInitHbbtvDelayMessage(Bundle data, int loadMessageType) {
            //Need init hbbtv here when connect tis session by tune channel uri null
            if (((null == mView) || (false == mHbbtvInited)) && (null != mHandlerThreadHandle)) {
                mHandlerThreadHandle.removeMessages(MSG_HBBTV_DELAY_INIT);
                Message hbbtvInitMsg = mHandlerThreadHandle.obtainMessage(MSG_HBBTV_DELAY_INIT);
                hbbtvInitMsg.arg1 = loadMessageType;
                hbbtvInitMsg.setData(data);
                mHandlerThreadHandle.sendMessageDelayed(hbbtvInitMsg, 1000);
                return true;
            }
            return false;
        }

        protected void sendOpAppLoadMessage(Bundle data, int delayTime) {
            if (null != mHandlerThreadHandle) {
                mHandlerThreadHandle.removeMessages(MSG_HBBTV_OPAPP_OPEN);
                Message msg = mHandlerThreadHandle.obtainMessage(MSG_HBBTV_OPAPP_OPEN);
                msg.setData(data);
                mHandlerThreadHandle.sendMessageDelayed(msg, delayTime);
            }
        }

        protected void sendPlayIpAppMessage(Bundle data, int delayTime) {
            if (null != mHandlerThreadHandle) {
                mHandlerThreadHandle.removeMessages(MSG_HBBTV_PLAY_IP);
                Message msg = mHandlerThreadHandle.obtainMessage(MSG_HBBTV_PLAY_IP);
                msg.setData(data);
                mHandlerThreadHandle.sendMessageDelayed(msg, delayTime);
            }
        }

        protected void clearPlayIpAppMessage() {
            if (null != mHandlerThreadHandle) {
                mHandlerThreadHandle.removeMessages(MSG_HBBTV_PLAY_IP);
            }
        }

        private String getOpApplunchParameter() {
            String launchParams = null;
            try {
                JSONObject obj = DtvkitGlueClient.getInstance().request("Fvp.FvpGetClmIpServicesCommonInfo", new JSONArray()).getJSONObject("data");
                if (null != obj) {
                    launchParams = obj.getString("op_app_launch_params");
                } else {
                    Log.e(TAG, "getIpChannel error no ip channel data ");
                }
            } catch (Exception e) {
                Log.e(TAG, "get ip channel Exception = " + e.getMessage());
            }
            Log.d(TAG, "getOpApplunchParameter launchParams : " + launchParams);
            return launchParams;
        }

        private boolean hbbtvNotTuneChannelLoad(Bundle data, int messageType) {
            Log.d(TAG, "hbbtvNotTuneChannelLoad mHbbtvInited : " + mHbbtvInited);
            if (!mHbbtvInited && DtvkitHelper.getDtvSystem() == DtvkitHelper.DTV_SYS_DVB) {
                runOnMainThread(()->{
                    synchronized (DtvkitTvInputSession.class) {
                        if (mHbbtvInited) return;
                        Log.d(TAG,"do tune init hbbtv");
                        initHbbtvResource();
                        mSessionHbbtvInited = true;
                        mHbbtvInited = true;
                    }
                    if (MSG_HBBTV_OPAPP_OPEN == messageType) {
                        sendOpAppLoadMessage(data, 1000);
                    } else if (MSG_HBBTV_LAUNCH_BI == messageType) {
                        sendBroadcastIndependentAppLoadMessage(data, 1000);
                    }
                });
                return true;
            } else {
                Log.d(TAG, "hbbtv not need init");
                if (MSG_HBBTV_LAUNCH_BI == messageType) {
                    sendBroadcastIndependentAppLoadMessage(data, 0);
                }
            }
            return false;
        }

        private void sendBroadcastIndependentAppLoadMessage(Bundle data, int delayTime) {
            if (null != mHandlerThreadHandle) {
                mHandlerThreadHandle.removeMessages(MSG_HBBTV_LAUNCH_BI);
                Message msg = mHandlerThreadHandle.obtainMessage(MSG_HBBTV_LAUNCH_BI);
                msg.setData(data);
                mHandlerThreadHandle.sendMessageDelayed(msg, delayTime);
            }
        }

        private void sendStopBroadcastIndependentAppMessage() {
            if (null != mHandlerThreadHandle) {
                mHandlerThreadHandle.removeMessages(MSG_HBBTV_STOP_BI);
                Message msg = mHandlerThreadHandle.obtainMessage(MSG_HBBTV_STOP_BI);
                mHandlerThreadHandle.sendMessage(msg);
            }
        }

        private void sendSetHbbtvVisibilityMessage(Bundle data) {
            if (null != mHandlerThreadHandle) {
                mHandlerThreadHandle.removeMessages(MSG_HBBTV_SET_VISIBILITY);
                Message msg = mHandlerThreadHandle.obtainMessage(MSG_HBBTV_SET_VISIBILITY);
                msg.setData(data);
                mHandlerThreadHandle.sendMessage(msg);
            }
        }

        private void hbbtvBroadcastStatusNotify(boolean applicationStatus) {
            CommandResponse commandResponse = new CommandResponse(9999, 0, BroadcastInfoResponse.RESPONSE_RESULT_OK, String.valueOf(applicationStatus), "hbbtv_status");
            Log.d(TAG, "hbbtvBroadcastStatusNotify applicationStatus : " + applicationStatus);
            notifyBroadcastInfoResponse(commandResponse);
        }

        private void handleBarkerStart() {
            try {
                JSONObject jsonObject = checkBarkerChannelIds(getChannelInternalDvbUri(mTunedChannel));
                if (jsonObject == null) return;

                JSONObject data = jsonObject.optJSONObject("data");
                if (data == null) return;

                int sId = data.optInt("service_id", -1);
                int tId = data.optInt("transport_id", -1);
                int onetId = data.optInt("onet_id", -1);

                if (sId == -1 || tId == -1 || onetId == -1) return;

                Channel barkerChannel = TvContractUtils.getChannelByNetworkTransportServiceId(
                        mContext.getContentResolver(), onetId, tId, sId);

                if (barkerChannel == null) return;

                mPreviousChannel = mTunedChannel;
                hasTunedToBarkerChannel = true;

                mMainHandle.sendEmptyMessage(MSG_SHOW_BLOCKED_TEXT);
                onTuneByHandlerThreadHandle(TvContract.buildChannelUri(barkerChannel.getId()), false);

            } catch (Exception e) {
                Log.w(TAG, "Failed to check or tune Barker channel", e);
            }
        }

        private void handleBarkerStop() {
            if (mPreviousChannel == null) return;

            hasTunedToBarkerChannel = false;
            onTuneByHandlerThreadHandle(TvContract.buildChannelUri(mPreviousChannel.getId()), false);
            mMainHandle.sendEmptyMessage(MSG_HIDE_BLOCKED_TEXT);
            mPreviousChannel = null;
        }

        private boolean isFullScreen() {
            boolean flag = false;
            if ((0 == mWinWidth) || (0 == mWinHeight)) {
                flag = false;
            } else if (2 == mWinWidth/mWinHeight) {
                flag = false;
            } else {
                flag = true;
            }
            Log.d(TAG, "isFullScreen mWinWidth : " + mWinWidth + " mWinHeight : " + mWinHeight + " flag : " + flag);
            return flag;
        }
    }

    private void resetRecordingPath() {
        resetRecordingPath(false);
    }

    private void resetRecordingPath(boolean handleError) {
        String path = mDataManager.getStringParameters(DataManager.KEY_PVR_RECORD_PATH);
        String newPath;

        //To support upgrade between dtvkit server and atf, need change pvr path
        newPath = SysSettingManager.getRecordPath(path);
        Log.d(TAG, "resetRecordingPath path : " + path + " |newPath : " + newPath);
        recordingAddDiskPath(newPath);
        JSONObject result = recordingSetDefaultDisk(newPath);
        handleSetDiskResult(result == null ? null : result.optJSONObject("data"), handleError);
    }

    private void handleSetDiskResult(JSONObject data, boolean handleError) {
        if (!handleError || data == null) return;
        boolean success = data.optBoolean("result", true);
        int reason = data.optInt("reason", -1);
        if (success) return;
        switch (reason) {
            case ConstantManager.ERROR_RECORD_USB_STORAGE_FULL:
                runOnMainThread(() -> {
                    showToast(R.string.dvr_msg_insufficient_space);
                });
                break;
            case ConstantManager.ERROR_RECORD_USB_READ_ONLY_FS:
                runOnMainThread(() -> {
                    showToast(R.string.dvr_msg_read_only);
                });
                break;
            default:
                break;
        }
    }

    private String getChannelInternalDvbUri(Channel channel) {
        if (channel == null) {
            return "dvb://0000.0000.0000";
        }
        try {
            return channel.getInternalProviderData().get("dvbUri").toString();
        } catch (Exception e) {
            Log.e(TAG, "getChannelInternalDvbUri1 Exception = " + e.getMessage());
            return "dvb://0000.0000.0000";
        }
    }

    private String getChannelInternalDvbUriForFcc(Uri channelUri) {
        String result = "";
        if (channelUri == null) {
            return result;
        }
        Channel channel = null;
        try {
            if (getMainTunerSession() != null) {
                channel = TvContractUtils.getChannel(mContentResolver, channelUri);
            }
            if (channel != null) {
                result = channel.getInternalProviderData().get("dvbUri").toString();
            }
        } catch (Exception e) {
            Log.e(TAG, "getChannelInternalDvbUri2 Exception = " + e.getMessage());
        }
        return result;
    }

    private void playerSetVideoCrop(int index, int voff0, int hoff0, int voff1, int hoff1) {
        synchronized (mLock) {
            try {
                JSONArray args = new JSONArray();
                args.put(index);
                args.put(voff0);
                args.put(hoff0);
                args.put(voff1);
                args.put(hoff1);
                DtvkitGlueClient.getInstance().request("Player.setVideoWindow", args);
            } catch (Exception e) {
                Log.e(TAG, "playerSetVideoWindow = " + e.getMessage());
            }
        }
    }

    private void playerSetVolume(int volume) {
        playerSetVolume(volume, INDEX_FOR_MAIN);
    }

    private void playerSetPipVolume(int volume) {
        playerSetVolume(volume, INDEX_FOR_PIP);
    }

    private void playerSetVolume(int volume, int index) {
        try {
            JSONArray args = new JSONArray();
            args.put(index);
            args.put(volume);
            DtvkitGlueClient.getInstance().request("Player.setVolume", args);
        } catch (Exception e) {
            Log.e(TAG, "playerSetVolume = " + e.getMessage());
        }
    }

    private void playerSetADMixLevel(int index, int level) {
        synchronized (mLock) {
            try {
                JSONArray args = new JSONArray();
                args.put(index);
                args.put(level);
                DtvkitGlueClient.getInstance().request("Player.setADMixLevel", args);
            } catch (Exception e) {
                Log.e(TAG, "playerSetADMixLevel = " + e.getMessage());
            }
        }
    }

    private void playerSetADVolume(int index, int volume) {
        synchronized (mLock) {
            try {
                JSONArray args = new JSONArray();
                args.put(index);
                args.put(volume);
                DtvkitGlueClient.getInstance().request("Player.setADVolume", args);
            } catch (Exception e) {
                Log.e(TAG, "playerSetADVolume = " + e.getMessage());
            }
        }
    }

    private void playerSetMute(boolean mute) {
        playerSetMute(mute, INDEX_FOR_MAIN);
    }

    private void playerSetPipMute(boolean mute) {
        playerSetMute(mute, INDEX_FOR_PIP);
    }

    private void playerSetMute(boolean mute, int index) {
        synchronized (mLock) {
            try {
                JSONArray args = new JSONArray();
                args.put(index);
                args.put(mute);
                DtvkitGlueClient.getInstance().request("Player.setMute", args);
            } catch (Exception e) {
                Log.e(TAG, "playerSetMute = " + e.getMessage());
            }
        }
    }

    private boolean playerGetMute() {
        return playerGetMute(INDEX_FOR_MAIN);
    }

    private boolean playerGetMute(int index) {
        boolean result = false;
        try {
            JSONArray args = new JSONArray();
            args.put(index);
            JSONObject obj = DtvkitGlueClient.getInstance().request("Player.getMute", args);
            if (obj != null && obj.getBoolean("accepted")) {
                result = obj.getBoolean("data");
            }
        } catch (Exception e) {
            Log.e(TAG, "playerGetMute = " + e.getMessage());
        }
        Log.d(TAG, "playerGetMute result = " + result);
        return result;
    }

    private void playerSetMainAudioVolume(int volume) {
        try {
            JSONArray args = new JSONArray();
            args.put(INDEX_FOR_MAIN);
            args.put(volume);
            DtvkitGlueClient.getInstance().request("Player.setVolume", args);
        } catch (Exception e) {
            Log.e(TAG, "playerSetVolume = " + e.getMessage());
        }
    }

    private void playerSetServiceMute(boolean mute) {
        playerSetServiceMute(mute, INDEX_FOR_MAIN);
    }

    private void playerSetServiceMute(boolean mute, int index) {
        synchronized (mLock) {
            try {
                JSONArray args = new JSONArray();
                args.put(index);
                args.put(0);
                args.put(mute);
                DtvkitGlueClient.getInstance().request("Player.setServiceMute", args);
            } catch (Exception e) {
                Log.e(TAG, "playerSetServiceMute = " + e.getMessage());
            }
        }
    }

    protected void playerSetSubtitlesOn(boolean on) {
        playerSetSubtitlesOn(on, INDEX_FOR_MAIN);
    }

    private void playerSetSubtitlesOn(boolean on, int index) {
        JSONArray args = new JSONArray();
        args.put(index);
        String invokeStr = "Player.setSubtitlesOn";
        if (DtvkitHelper.getDtvSystem() == DtvkitHelper.DTV_SYS_ATSC) {
            int subtitleIndex = -1;
            if (on) {
                int caption = CaptionTool.getInstance().getSavedDtvCcChannel();
                if (caption != -1) {
                    subtitleIndex = caption;
                } else {
                    subtitleIndex = 0;
                }
            }
            args.put(subtitleIndex);
            invokeStr = "Player.setSubtitleStream";
        } else {
            if (FeatureUtil.isReferencePlusTv() && DtvkitHelper.getDtvSystem() == DtvkitHelper.DTV_SYS_ISDB) {
                int subtitleIndex = CaptionTool.getInstance().getSavedDtvCcChannel();
                if (on || subtitleIndex >= 0) {
                    args.put(subtitleIndex);
                    invokeStr = "Player.setSubtitleStream";
                } else {
                    args.put(false);
                }
            } else {
                args.put(on);
            }
        }
        try {
            Log.i(TAG, invokeStr + " " + args);
            DtvkitGlueClient.getInstance().request(invokeStr, args);
        } catch (Exception e) {
            Log.e(TAG, invokeStr + e.getMessage());
        }
    }


    // atv player code start
    private boolean playerPlay_ATV(Channel channel, int channelOutMode) {
        JSONArray array = new JSONArray();
        InternalProviderData data = channel.getInternalProviderData();
        if (data == null) {
            return false;
        }
        try {
            array.put(data.getInt("unikey")); //unikey
            array.put(channel.getAntennaType()); //atv_sigtype
            array.put(data.getInt("frequency") + data.getInt("fine_tune")); //freq
            array.put(data.getInt("video_std")); //vstd
            array.put(data.getInt("audio_std")); //astd
            array.put(data.getInt("vfmt")); //vfmt
            array.put(channelOutMode);
            Log.i(TAG, "AtvPlayer playerPlay:" + channel);
            DtvkitGlueClient.getInstance().request("AtvPlayer.play", array);
        } catch (Exception e) {
            Log.w(TAG, "[debug]channel : " + channel);
            Log.w(TAG, "[debug]data : " + data);
            e.printStackTrace();
            return false;
        }
        return true;
    }
    // atv player code end


    private boolean dvrPlay(int index, String dvbUri, boolean ad_enable, boolean disable_audio) {
        // 100 is offset defined same with tv_hal.
        int audioAddr = 100 + (index == INDEX_FOR_MAIN ? HARDWARE_MAIN_DEVICE_ID : HARDWARE_PIP_DEVICE_ID);
        synchronized (mLock) {
            try {
                JSONArray args = new JSONArray();
                args.put(index);
                args.put(dvbUri);
                args.put(ad_enable);
                args.put(disable_audio);
                args.put(false);
                args.put(audioAddr);
                Log.d(TAG, "player.play: " + dvbUri);
                JSONObject resp = DtvkitGlueClient.getInstance().request("Player.play", args);
                return resp.optBoolean("data");
            } catch (Exception e) {
                Log.e(TAG, "dvrPlay = " + e.getMessage());
            }
        }
        return false;
    }

    private String playerPlay(int index, String dvbUri, boolean ad_enable, boolean disable_audio, int surface, String uri_cache1, String uri_cache2) {
        Trace.beginSection("DtvkitTvInput#playerPlay");
        try {
            // 100 is offset defined same with tv_hal.
            int audioAddr = 100 + (index == INDEX_FOR_MAIN ? HARDWARE_MAIN_DEVICE_ID : HARDWARE_PIP_DEVICE_ID);
            stopBackgroundTune();
            synchronized (mLock) {
                try {
                    JSONArray args = new JSONArray();
                    args.put(index);
                    args.put(dvbUri);
                    args.put(ad_enable);
                    args.put(disable_audio);
                    args.put(surface);
                    args.put(uri_cache1);
                    args.put(uri_cache2);
                    args.put(false);
                    args.put(audioAddr);
                    Log.d(TAG, "player.play: " + dvbUri);
                    JSONObject resp = DtvkitGlueClient.getInstance().request("Player.play", args);
                    boolean ok = resp.optBoolean("data");
                    if (ok)
                        return "ok";
                    else
                        return resp.optString("data", "");
                } catch (Exception e) {
                    Log.e(TAG, "playerPlay = " + e.getMessage());
                    return "unknown error";
                }
            }
        } finally {
            Trace.endSection();
        }
    }

    private void setSurfaceTunnelId(int index, int tunnelId) {
        try {
            JSONArray args = new JSONArray();
            args.put(index);
            args.put(tunnelId);
            JSONObject resp = DtvkitGlueClient.getInstance().request("Player.setSurface", args);
            boolean ok = resp.optBoolean("data");
            if (!resp.optBoolean("data")) {
                Log.d(TAG, "setSurfaceTunnelId resp: " + resp);
            }
        } catch (Exception e) {
            Log.e(TAG, "setSurfaceTunnelId = " + e.getMessage());
        }
    }

    private void atvPlayerStop() {
        try {
            Log.i(TAG, "AtvPlayer.stop");
            DtvkitGlueClient.getInstance().request("AtvPlayer.stop", new JSONArray());
        } catch (Exception ignored) {}
    }

    private void playerStop() {
        playerSetMute(true);
        playerStop(INDEX_FOR_MAIN, 2); // stop FCC on index 0
        playerStop(INDEX_FOR_MAIN, 1); // stop main on index 0
    }

    private void playerStopAndKeepFcc() {
        playerStop(INDEX_FOR_MAIN, 1); // stop main on index 0
    }

    private void playerPipStop() {
        playerStop(INDEX_FOR_PIP, 0);  // stop main&FCC on index 1
                                       // notice we didn't run FCC on index 1
    }

    /* About stopMode, 0: stop Main&FCC, 1: stop Main, 2: stop FCC */
    private void playerStop(int index, int stopMode) {
        synchronized (mLock) {
            try {
                JSONArray args = new JSONArray();
                args.put(index);
                args.put(stopMode);
                DtvkitGlueClient.getInstance().request("Player.stop", args);
                Log.d(TAG, "playerStop idx:" + index + " stopMode:" + stopMode);
            } catch (Exception e) {
                Log.e(TAG, "playerStop = " + e.getMessage());
            }
        }
    }

    private boolean playerPause() {
        return playerPause(INDEX_FOR_MAIN);
    }

    private boolean playerPipPause() {
        return playerPause(INDEX_FOR_PIP);
    }

    private boolean playerPause(int index) {
        try {
            JSONArray args = new JSONArray();
            args.put(index);
            DtvkitGlueClient.getInstance().request("Player.pause", args);
            return true;
        } catch (Exception e) {
            Log.e(TAG, "playerPause = " + e.getMessage());
            return false;
        }
    }

    private boolean playerResume() {
        return playerResume(INDEX_FOR_MAIN);
    }

    private boolean playerPipResume() {
        return playerResume(INDEX_FOR_PIP);
    }

    private boolean playerResume(int index) {
        try {
            JSONArray args = new JSONArray();
            args.put(index);
            DtvkitGlueClient.getInstance().request("Player.resume", args);
            return true;
        } catch (Exception e) {
            Log.e(TAG, "playerResume = " + e.getMessage());
            return false;
        }
    }

    private void playerFastForward() {
        playerFastForward(INDEX_FOR_MAIN);
    }

    private void playerPipFastForward() {
        playerFastForward(INDEX_FOR_PIP);
    }

    private void playerFastForward(int index) {
        try {
            JSONArray args = new JSONArray();
            args.put(index);
            DtvkitGlueClient.getInstance().request("Player.fastForward", args);
        } catch (Exception e) {
            Log.e(TAG, "playerFastForward = " + e.getMessage());
        }
    }

    private void playerFastRewind() {
        playerFastRewind(INDEX_FOR_MAIN);
    }

    private void playerPipFastRewind() {
        playerFastRewind(INDEX_FOR_PIP);
    }

    private void playerFastRewind(int index) {
        try {
            JSONArray args = new JSONArray();
            args.put(index);
            DtvkitGlueClient.getInstance().request("Player.fastRewind", args);
        } catch (Exception e) {
            Log.e(TAG, "playerFastRewind = " + e.getMessage());
        }
    }

    private boolean playerSetSpeed(float speed) {
        return playerSetSpeed(INDEX_FOR_MAIN, speed);
    }

    private boolean playerPipSetSpeed(float speed) {
        return playerSetSpeed(INDEX_FOR_PIP, speed);
    }

    private boolean playerSetSpeed(int index, float speed) {
        try {
            JSONArray args = new JSONArray();
            args.put(index);
            args.put((long) (speed * 100.0));
            DtvkitGlueClient.getInstance().request("Player.setPlaySpeed", args);
            return true;
        } catch (Exception e) {
            Log.e(TAG, "playerSetSpeed = " + e.getMessage());
            return false;
        }
    }

    private boolean playerStartTimeshiftRecording() {
        return playerStartTimeshiftRecording(INDEX_FOR_MAIN);
    }

    private boolean playerPipStartTimeshiftRecording() {
        return playerStartTimeshiftRecording(INDEX_FOR_PIP);
    }

    private boolean playerStartTimeshiftRecording(int index) {
        try {
            JSONArray args = new JSONArray();
            args.put(index);
            DtvkitGlueClient.getInstance().request("Player.startTimeshiftRecording", args);
            return true;
        } catch (Exception e) {
            Log.e(TAG, "playerStartTimeshiftRecording = " + e.getMessage());
            return false;
        }
    }

    private boolean playerStopTimeshiftRecording(boolean returnToLive) {
        return playerStopTimeshiftRecording(INDEX_FOR_MAIN, returnToLive);
    }

    private boolean playerPipStopTimeshiftRecording(boolean returnToLive) {
        return playerStopTimeshiftRecording(INDEX_FOR_PIP, returnToLive);
    }

    private boolean playerStopTimeshiftRecording(int index, boolean returnToLive) {
        try {
            JSONArray args = new JSONArray();
            args.put(index);
            args.put(returnToLive);
            DtvkitGlueClient.getInstance().request("Player.stopTimeshiftRecording", args);
            return true;
        } catch (Exception e) {
            Log.e(TAG, "playerStopTimeshiftRecording = " + e.getMessage());
            return false;
        }
    }

    private boolean playerPlayTimeshiftRecording(boolean startPlaybackPaused, boolean playFromCurrent) {
        return playerPlayTimeshiftRecording(INDEX_FOR_MAIN, startPlaybackPaused, playFromCurrent);
    }

    private boolean playerPipPlayTimeshiftRecording(boolean startPlaybackPaused, boolean playFromCurrent) {
        return playerPlayTimeshiftRecording(INDEX_FOR_PIP, startPlaybackPaused, playFromCurrent);
    }

    private boolean playerPlayTimeshiftRecording(int index, boolean startPlaybackPaused, boolean playFromCurrent) {
        int audioAddr = 100 + (index == INDEX_FOR_MAIN ? HARDWARE_MAIN_DEVICE_ID : HARDWARE_PIP_DEVICE_ID);
        try {
            JSONArray args = new JSONArray();
            args.put(index);
            args.put(startPlaybackPaused);
            args.put(playFromCurrent);
            args.put(audioAddr);
            DtvkitGlueClient.getInstance().request("Player.playTimeshiftRecording", args);
            return true;
        } catch (Exception e) {
            Log.e(TAG, "PlayerPlayTimeshiftRecording = " + e.getMessage());
            return false;
        }
    }

    private void playerSetRectangle(int x, int y, int width, int height) {
        playerSetRectangle(INDEX_FOR_MAIN, x, y, width, height);
    }

    private void playerSetRectangle(int index, int x, int y, int width, int height) {
        try {
            JSONArray args = new JSONArray();
            args.put(index);
            args.put(x);
            args.put(y);
            args.put(width);
            args.put(height);
            DtvkitGlueClient.getInstance().request("Player.setRectangle", args);
        } catch (Exception e) {
            Log.e(TAG, "playerSetRectangle = " + e.getMessage());
        }
    }

    /*
    * return: selected audio trackId
    * */
    private int playerGetTracks(List<TvTrackInfo> tracks, Channel tunedChannel, boolean detailsAvailable) {
        if (tracks == null) {
            tracks = new ArrayList<>();
        } else {
            tracks.clear();
        }
        tracks.addAll(getVideoTrackInfoList(tunedChannel, detailsAvailable));
        int audioSelectedId = getAudioTrackInfoList(tracks, detailsAvailable);
        tracks.addAll(getSubtitleTrackInfoList());
        return audioSelectedId;
    }

    private List<TvTrackInfo> getVideoTrackInfoList(Channel tunedChannel, boolean detailsAvailable) {
        List<TvTrackInfo> videoTrackList = new ArrayList<>();
        //video tracks
        try {
            int videoWidth = 0;
            int videoHeight = 0;
            float videoFrameRate = 0;
            String videoFrameFormat = "";
            if (detailsAvailable) {
                //get values that need to get from sys and need wait for at least 1s after play
                /*String decodeInfo = mSysSettingManager.getVideoDecodeInfo();
                int videoWidth = mSysSettingManager.parseWidthFromVdecStatus(decodeInfo);
                int videoHeight = mSysSettingManager.parseHeightFromVdecStatus(decodeInfo);
                float videoFrameRate = mSysSettingManager.parseFrameRateStrFromVdecStatus(decodeInfo);
                String videoFrameFormat = mSysSettingManager.parseFrameFormatStrFromDi0Path();*/
                //use dtvkit interface
                int[] videoStatus = playerGetDTVKitVideoSize();
                videoWidth = videoStatus[0];
                videoHeight = videoStatus[1];
                videoFrameRate = (float) videoStatus[2];
                if (videoStatus[3] == 1) {//1 means progressive
                    videoFrameFormat = "P";
                } else if (videoStatus[3] == 0) {
                    videoFrameFormat = "I";
                } else {
                    Log.w(TAG, "Invalid videoFrameFormat " + videoStatus[3]);
                    return videoTrackList;
                }
            }
            // add for hbbtv
            JSONArray args = new JSONArray();
            args.put(INDEX_FOR_MAIN);
            JSONArray videoStreams = DtvkitGlueClient.getInstance().request("Player.getListOfVideoStreams", args).getJSONArray("data");
            for (int i = 0; i < videoStreams.length(); i++) {
                JSONObject stream = videoStreams.getJSONObject(i);
                String id = String.valueOf(stream.optInt("index"));
                TvTrackInfo.Builder trackBuilder = new TvTrackInfo.Builder(TvTrackInfo.TYPE_VIDEO, id);
                Bundle bundle = new Bundle();
                float framerate = (float)stream.optInt("framerate");
                int cTag = stream.optInt("ComponentTag");
                int pid = stream.optInt("pid");
                String aspectRatio = stream.optString("aspectRatio");
                String encoding = stream.optString("encoding");
                boolean selected = stream.optBoolean("selected");
                boolean encrypted = stream.optBoolean("encrypted");
                //Log.d(TAG, " Video Component: encoding=" + encoding + " width = "+ width + " aspectRatio=" + aspectRatio + " ctag=" + cTag + " selected=" + selected);
                trackBuilder.setVideoFrameRate(framerate);
                trackBuilder.setEncoding(encoding);
                bundle.putString("video_id", id);
                bundle.putString("aspect_ratio",aspectRatio);
                bundle.putInt("component_tag",cTag);
                bundle.putBoolean("selected",selected);
                bundle.putBoolean("encrypted",encrypted);
                bundle.putInt(ConstantManager.KEY_TRACK_PID, pid);

                if (detailsAvailable) {
                    //set value
                    trackBuilder.setVideoWidth(videoWidth);
                    trackBuilder.setVideoHeight(videoHeight);
                    trackBuilder.setVideoFrameRate(videoFrameRate);
                    bundle.putInt(ConstantManager.KEY_TVINPUTINFO_VIDEO_WIDTH, videoWidth);
                    bundle.putInt(ConstantManager.KEY_TVINPUTINFO_VIDEO_HEIGHT, videoHeight);
                    bundle.putFloat(ConstantManager.KEY_TVINPUTINFO_VIDEO_FRAME_RATE, videoFrameRate);
                    bundle.putString(ConstantManager.KEY_TVINPUTINFO_VIDEO_FRAME_FORMAT, videoFrameFormat);
                }

                String videoCodec = tunedChannel != null ? tunedChannel.getVideoCodec() : "";
                TvTrackInfo videoInfo = getVideoStreamInfo();
                if (videoInfo != null) {
                    String realCodec = "";
                    if (videoInfo.getExtra() != null) {
                        realCodec = videoInfo.getExtra().getString("encoding");
                    }
                    // Workaround: stream changed, PMT not update cause wrong codec.
                    if (!TextUtils.isEmpty(realCodec) && !TextUtils.equals(realCodec, videoCodec)) {
                        Log.d(TAG, "fix video_codec from " + videoCodec + " to " + realCodec);
                        videoCodec = realCodec;
                    }
                }
                //set value
                bundle.putString(ConstantManager.KEY_TVINPUTINFO_VIDEO_CODEC, videoCodec != null ? videoCodec : "");
                trackBuilder.setExtra(bundle);
                trackBuilder.setVideoPixelAspectRatio(1.78F);//TBD:wait dtvkit develop interface to get Aspect Ratio
                //build track
                videoTrackList.add(trackBuilder.build());
                Log.d(TAG, "getVideoTrackInfoList track bundle = " + bundle.toString());
            }
        } catch (Exception e) {
            Log.e(TAG, "getVideoTrackInfoList Exception = " + e.getMessage());
        }
        return videoTrackList;
    }

    private Bundle getRealVideoCodec() {
        Bundle bundle = new Bundle();
        try {
            JSONArray args = new JSONArray();
            args.put(0);
            JSONObject stream = DtvkitGlueClient.getInstance()
                    .request("Player.getVideoStreamInfo", args).getJSONObject("data");
            bundle.putString(ConstantManager.KEY_TVINPUTINFO_VIDEO_CODEC, stream.getString("video_codec"));
            bundle.putInt(ConstantManager.KEY_TRACK_PID, stream.optInt("video_pid"));
        } catch (Exception e) {
            Log.e(TAG, "getVideoStreamInfo Exception = " + e.getMessage());
        }
        return bundle;
    }

    private TvTrackInfo getVideoStreamInfo() {
        TvTrackInfo.Builder track = new TvTrackInfo.Builder(TvTrackInfo.TYPE_VIDEO, "0");
        try {
            JSONArray args = new JSONArray();
            args.put(0);
            JSONObject stream = DtvkitGlueClient.getInstance()
                    .request("Player.getVideoStreamInfo", args).getJSONObject("data");
            Bundle extra = new Bundle();
            extra.putString("encoding", stream.optString(ConstantManager.KEY_TVINPUTINFO_VIDEO_CODEC));
            extra.putInt(ConstantManager.KEY_TRACK_PID, stream.optInt("video_pid"));
            track.setExtra(extra);
        } catch (Exception e) {
            Log.e(TAG, "getVideoStreamInfo Exception = " + e.getMessage());
        }
        return track.build();
    }

    //return: selected audio track id
    private int getAudioTrackInfoList(List<TvTrackInfo> tracks, boolean detailsAvailable) {
        int selectedTrackId = 0xFFFF;
        //audio tracks
        try {
            List<TvTrackInfo> audioTracks = new ArrayList<>();
            JSONArray args = new JSONArray();
            args.put(INDEX_FOR_MAIN);
            JSONArray audioStreams = DtvkitGlueClient.getInstance().request("Player.getListOfAudioStreams", args).getJSONArray("data");
            for (int i = 0; i < audioStreams.length(); i++) {
                JSONObject audioStream = audioStreams.getJSONObject(i);
                //Log.d(TAG, "getAudioTrackInfoList audioStream = " + audioStream.toString());
                TvTrackInfo.Builder track = new TvTrackInfo.Builder(TvTrackInfo.TYPE_AUDIO, Integer.toString(audioStream.getInt("index")));
                Bundle bundle = new Bundle();
                String audioLang = ISO639Data.parse(audioStream.optString("language"));
                if ((mCusFeatureAudioCfg & 0x04) == 0) {
                    //trunk need trans und to "undefined", qaa to "original", qad and nar to "narrative"
                    if (TextUtils.isEmpty(audioLang) || ConstantManager.CONSTANT_UND_FLAG.equals(audioLang)) {
                        audioLang = ConstantManager.CONSTANT_UND_VALUE;
                    } else if (ConstantManager.CONSTANT_QAA.equalsIgnoreCase(audioLang)) {
                        audioLang = ConstantManager.CONSTANT_ORIGINAL_AUDIO;
                    } else if (ConstantManager.CONSTANT_QAD.equalsIgnoreCase(audioLang)) {
                        audioLang = ConstantManager.CONSTANT_NAR_VALUE;
                    } else if (ConstantManager.CONSTANT_NAR.equalsIgnoreCase(audioLang)) {
                        audioLang = ConstantManager.CONSTANT_NAR_VALUE;
                    }
                }
                track.setLanguage(audioLang);
                track.setDescription(audioStream.optString("message"));

                boolean audioAd = audioStream.optBoolean("ad");
                boolean audioSS = audioStream.optBoolean("ss");
                boolean audioHi = audioStream.optBoolean("hi");
                bundle.putBoolean(ConstantManager.KEY_TVINPUTINFO_AUDIO_AD, audioAd);
                bundle.putBoolean(ConstantManager.KEY_TVINPUTINFO_AUDIO_SS, audioSS);
                bundle.putBoolean(ConstantManager.KEY_TVINPUTINFO_AUDIO_AD_SS, audioAd && audioSS);
                bundle.putBoolean(ConstantManager.KEY_TVINPUTINFO_AUDIO_HI, audioHi);
                track.setAudioDescription(audioAd);
                track.setSpokenSubtitle(audioSS);
                track.setHardOfHearing(audioHi);

                bundle.putInt("suffix", 0);
                for (int k = i; k > 0; k--) {
                    Bundle kBundle = audioTracks.get(k-1).getExtra();
                    if (audioLang.equals(audioTracks.get(k-1).getLanguage())
                            && (kBundle.getBoolean(ConstantManager.KEY_TVINPUTINFO_AUDIO_AD) == audioAd)
                            && (kBundle.getBoolean(ConstantManager.KEY_TVINPUTINFO_AUDIO_SS) == audioSS)
                            && (kBundle.getBoolean(ConstantManager.KEY_TVINPUTINFO_AUDIO_HI) == audioHi)) {
                        bundle.putInt("suffix", kBundle.getInt("suffix") + 1);
                        break;
                    }
                }
                String codes = audioStream.optString("codec");
                int pid = audioStream.getInt("pid");
                if (!TextUtils.isEmpty(codes)) {
                    bundle.putString(ConstantManager.KEY_AUDIO_CODES_DES, codes);
                    bundle.putString(ConstantManager.KEY_TVINPUTINFO_AUDIO_CODEC, codes);
                    String lowerCodes = codes.toLowerCase();
                    if (!FeatureUtil.isReferencePlusTv()) {
                        lowerCodes = "audio/" + lowerCodes;
                    }
                    track.setEncoding(lowerCodes);
                    //Log.d(TAG, "audio codes = " + codes + ", ;lowerCodes =" + lowerCodes);
                } else {
                     bundle.putString(ConstantManager.KEY_TVINPUTINFO_AUDIO_CODEC, "");
                     track.setEncoding("");
                }
                bundle.putInt(ConstantManager.KEY_TRACK_PID, pid);
                if (detailsAvailable) {
                    //can only be gotten after decode finished
                    int sampleRate = getAudioSamplingRateFromAudioPatch(pid);
                    int audioChannel = getAudioChannelFromAudioPatch(pid);
                    bundle.putInt(ConstantManager.KEY_TVINPUTINFO_AUDIO_SAMPLING_RATE, sampleRate);
                    bundle.putInt(ConstantManager.KEY_TVINPUTINFO_AUDIO_CHANNEL, audioChannel);
                    bundle.putInt(ConstantManager.AUDIO_PATCH_COMMAND_GET_AUDIO_CHANNEL_CONFIGURE,
                            getAudioChannelConfigureFromAudioPatch(pid));
                    track.setAudioChannelCount(audioChannel);
                    track.setAudioSampleRate(sampleRate);
                }
                bundle.putInt(ConstantManager.KEY_TVINPUTINFO_AUDIO_INDEX, audioStream.getInt("index"));

                String channel = audioStream.optString("channel");
                if (!TextUtils.isEmpty(channel)) {
                    switch (channel) {
                        case "AUDIO_5_1_CHANNEL":
                            track.setAudioChannelCount(6);
                            break;
                        case "AUDIO_STEREO":
                            track.setAudioChannelCount(2);
                            break;
                        case "AUDIO_MONO":
                            track.setAudioChannelCount(1);
                            break;
                        default:
                            break;
                    }
                }
                Log.d(TAG,"getAudioTrackInfoList  for hbbtv");
                int audioChannel = getAudioChannelFromAudioPatch(pid);
                bundle.putInt(ConstantManager.KEY_TVINPUTINFO_AUDIO_CHANNEL, audioChannel);
                bundle.putInt("component_tag",audioStream.optInt("ComponentTag"));
                bundle.putBoolean("encrypted",audioStream.optBoolean("encrypted"));
                bundle.putBoolean("selected",audioStream.optBoolean("selected"));
                track.setExtra(bundle);
                track.setAudioDescription(audioAd);
                audioTracks.add(track.build());

                if (audioStream.optBoolean("selected") && selectedTrackId == 0xFFFF) {
                    selectedTrackId = audioStream.getInt("index");
                    Log.i(TAG, "selectedAudioTrack index = " + selectedTrackId);
                }
                Log.d(TAG, "getAudioTrackInfoList track bundle = " + bundle);
            }
            int dvbSource = getCurrentDvbSource();
            if (ParameterManager.SIGNAL_DTMB == dvbSource) {
                ConstantManager.ascendTrackInfoOderByCodecAndPid(audioTracks);
            } else {
                ConstantManager.ascendTrackInfoOderByPid(audioTracks);
            }
            tracks.addAll(audioTracks);
        } catch (Exception e) {
            Log.e(TAG, "getAudioTrackInfoList Exception = " + e.getMessage());
        }
        return selectedTrackId;
    }

    private int getAudioSamplingRateFromAudioPatch(int audioPid) {
        int result = 0;
        AudioManager audioManager = (AudioManager) this.getSystemService(Context.AUDIO_SERVICE);
        String temp = audioManager.getParameters(ConstantManager.AUDIO_PATCH_COMMAND_GET_SAMPLING_RATE);
        //sampling rate result "sample_rate=4800"
        //Log.d(TAG, "getAudioSamplingRateFromAudioPatch result = " + temp);
        try {
            if (temp != null) {
                String[] splitInfo = temp.split("=");
                if (splitInfo != null && splitInfo.length == 2 && "sample_rate".equals(splitInfo[0])) {
                    result = Integer.parseInt(splitInfo[1]);
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "getAudioSamplingRateFromAudioPatch Exception = " + e.getMessage());
        }
        Log.d(TAG, "getAudioSamplingRateFromAudioPatch result = " + result);
        return result;
    }

    private int getAudioChannelFromAudioPatch(int audioPid) {
        int result = 0;
        AudioManager audioManager = (AudioManager) this.getSystemService(Context.AUDIO_SERVICE);
        String temp = audioManager.getParameters(ConstantManager.AUDIO_PATCH_COMMAND_GET_AUDIO_CHANNEL);
        //channel num result "channel_nums=2"
        //Log.d(TAG, "getAudioChannelFromAudioPatch result = " + temp);
        try {
            if (temp != null) {
                String[] splitInfo = temp.split("=");
                if (splitInfo != null && splitInfo.length == 2 && "channel_nums".equals(splitInfo[0])) {
                    result = Integer.parseInt(splitInfo[1]);
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "getAudioChannelFromAudioPatch Exception = " + e.getMessage());
        }
        Log.d(TAG, "getAudioChannelFromAudioPatch result = " + result);
        return result;
    }

    private int getAudioChannelConfigureFromAudioPatch(int audioPid) {
        int result = 0;
        //defines in audio patch
        //typedef enum {
        //    TIF_HAL_PLAYBACK_AUDIO_SOURCE_CHANNEL_CONFIGURATION_UNKNOWN = 0,
        //    TIF_HAL_PLAYBACK_AUDIO_SOURCE_CHANNEL_CONFIGURATION_C,/**< Center */
        //    TIF_HAL_PLAYBACK_AUDIO_SOURCE_CHANNEL_CONFIGURATION_MONO = TIF_HAL_PLAYBACK_AUDIO_SOURCE_CHANNEL_CONFIGURATION_C,
        //    TIF_HAL_PLAYBACK_AUDIO_SOURCE_CHANNEL_CONFIGURATION_L_R,/**< Left and right speakers */
        //    TIF_HAL_PLAYBACK_AUDIO_SOURCE_CHANNEL_CONFIGURATION_STEREO = TIF_HAL_PLAYBACK_AUDIO_SOURCE_CHANNEL_CONFIGURATION_L_R,
        //    TIF_HAL_PLAYBACK_AUDIO_SOURCE_CHANNEL_CONFIGURATION_L_C_R,/**< Left, center and right speakers */
        //    TIF_HAL_PLAYBACK_AUDIO_SOURCE_CHANNEL_CONFIGURATION_L_R_S,/**< Left, right and surround speakers */
        //    TIF_HAL_PLAYBACK_AUDIO_SOURCE_CHANNEL_CONFIGURATION_L_C_R_S,/**< Left,center right and surround speakers */
        //    TIF_HAL_PLAYBACK_AUDIO_SOURCE_CHANNEL_CONFIGURATION_L_R_SL_RS,/**< Left, right, surround left and surround right */
        //    TIF_HAL_PLAYBACK_AUDIO_SOURCE_CHANNEL_CONFIGURATION_L_C_R_SL_SR,/**< Left, center, right, surround left and surround right */
        //    TIF_HAL_PLAYBACK_AUDIO_SOURCE_CHANNEL_CONFIGURATION_L_C_R_SL_SR_LFE,/**< Left, center, right, surround left, surround right and lfe*/
        //    TIF_HAL_PLAYBACK_AUDIO_SOURCE_CHANNEL_CONFIGURATION_5_1 = TIF_HAL_PLAYBACK_AUDIO_SOURCE_CHANNEL_CONFIGURATION_L_C_R_SL_SR_LFE,
        //   TIF_HAL_PLAYBACK_AUDIO_SOURCE_CHANNEL_CONFIGURATION_L_C_R_SL_SR_RL_RR_LFE, /**< Left, center, right, surround left, surround right, rear left, rear right and lfe */
        //    TIF_HAL_PLAYBACK_AUDIO_SOURCE_CHANNEL_CONFIGURATION_7_1 = TIF_HAL_PLAYBACK_AUDIO_SOURCE_CHANNEL_CONFIGURATION_L_C_R_SL_SR_RL_RR_LFE
        //} TIF_HAL_Playback_AudioSourceChannelConfiguration_t;
        //channel_configuration result = "channel_configuration=1";
        AudioManager audioManager = (AudioManager) this.getSystemService(Context.AUDIO_SERVICE);
        String temp = audioManager.getParameters(ConstantManager.AUDIO_PATCH_COMMAND_GET_AUDIO_CHANNEL_CONFIGURE);
        //Log.d(TAG, "getAudioChannelConfigureFromAudioPatch need add command in audio patch");
        try {
            if (temp != null) {
                String[] splitInfo = temp.split("=");
                if (splitInfo != null && splitInfo.length == 2 && "channel_configuration".equals(splitInfo[0])) {
                    result = Integer.valueOf(splitInfo[1]);
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "getAudioChannelConfigureFromAudioPatch Exception = " + e.getMessage());
        }
        Log.d(TAG, "getAudioChannelConfigureFromAudioPatch result = " + result);
        return result;
    }

    private List<TvTrackInfo> getSubtitleTrackInfoList() {
        return getSubtitleTrackInfoList(INDEX_FOR_MAIN);
    }

    private List<TvTrackInfo> getPipSubtitleTrackInfoList() {
        return getSubtitleTrackInfoList(INDEX_FOR_PIP);
    }

    private List<TvTrackInfo> getSubtitleTrackInfoList(int index) {
        List<TvTrackInfo> tracks = new ArrayList<>();
        //subtile tracks
        try {
            List<TvTrackInfo> subTracks = new ArrayList<>();
            JSONArray args = new JSONArray();
            args.put(index);
            JSONArray subtitleStreams = DtvkitGlueClient.getInstance().request("Player.getListOfSubtitleStreams", args).getJSONArray("data");
            int undefinedIndex = 0;
            for (int i = 0; i < subtitleStreams.length(); i++) {
                Bundle bundle = new Bundle();
                JSONObject subtitleStream = subtitleStreams.getJSONObject(i);
                //Log.d(TAG, "getSubtitleTrackInfoList subtitleStream = " + subtitleStream.toString());
                String trackId = null;
                boolean isHoh = false;
                if (subtitleStream.getBoolean("teletext")) {
                    bundle.putBoolean(ConstantManager.KEY_TVINPUTINFO_SUBTITLE_IS_TELETEXT, true);
                    int teletextType = subtitleStream.getInt("teletext_type");
                    if (teletextType == ConstantManager.ADB_TELETEXT_TYPE_SUBTITLE) {
                        bundle.putBoolean(ConstantManager.KEY_TVINPUTINFO_SUBTITLE_IS_HARD_HEARING, false);
                        trackId = "id=" + subtitleStream.getInt("index") + "&" + "type=" + "4" + "&teletext=1&hearing=0&flag=TTX";
                    } else if (teletextType == ConstantManager.ADB_TELETEXT_TYPE_SUBTITLE_HARD_HEARING) {
                        isHoh = true;
                        bundle.putBoolean(ConstantManager.KEY_TVINPUTINFO_SUBTITLE_IS_HARD_HEARING, true);
                        trackId = "id=" + subtitleStream.getInt("index") + "&" + "type=" + "4" + "&teletext=1&hearing=1&flag=TTX-H.O.H";
                    } else {
                        continue;
                    }
                } else {
                    bundle.putBoolean(ConstantManager.KEY_TVINPUTINFO_SUBTITLE_IS_TELETEXT, false);
                    int subtitletype = subtitleStream.getInt("subtitle_type");
                    bundle.putBoolean(ConstantManager.KEY_TVINPUTINFO_SUBTITLE_IS_HARD_HEARING, false);
                    Boolean isHdSubtitle = false;
                    if (subtitletype >= ConstantManager.ADB_SUBTITLE_TYPE_DVB && subtitletype <= ConstantManager.ADB_SUBTITLE_TYPE_DVB_HD) {
                        if (subtitletype == ConstantManager.ADB_SUBTITLE_TYPE_DVB_HD) {
                            isHdSubtitle = true;
                        }
                        trackId = "id=" + subtitleStream.getInt("index") + "&" + "type=" + "4" + "&teletext=0&hearing=0&flag=none" + "&hd=" + (isHdSubtitle ? "1" : "0");//TYPE_DTV_CC
                    } else if (subtitletype >= ConstantManager.ADB_SUBTITLE_TYPE_DVB_HARD_HEARING && subtitletype <= ConstantManager.ADB_SUBTITLE_TYPE_DVB_HARD_HEARING_HD) {
                        isHoh = true;
                        bundle.putBoolean(ConstantManager.KEY_TVINPUTINFO_SUBTITLE_IS_HARD_HEARING, true);
                        if (subtitletype == ConstantManager.ADB_SUBTITLE_TYPE_DVB_HARD_HEARING_HD) {
                            isHdSubtitle = true;
                        }
                        trackId = "id=" + subtitleStream.getInt("index") + "&" + "type=" + "4" + "&teletext=0&hearing=1&flag=H.O.H" + "&hd=" + (isHdSubtitle ? "1" : "0");//TYPE_DTV_CC
                    } else {
                        trackId = "id=" + subtitleStream.getInt("index") + "&" + "type=" + "4" + "&teletext=0&hearing=0&flag=none" + "&hd=" + (isHdSubtitle ? "1" : "0");//TYPE_DTV_CC
                    }
                }
                TvTrackInfo.Builder track = new TvTrackInfo.Builder(TvTrackInfo.TYPE_SUBTITLE, trackId);
                String subLang = ISO639Data.parse(subtitleStream.getString("language"));
                // SWPL-232581 8669-1033: show unknown of empty language
                if (TextUtils.isEmpty(subLang)) {
                    subLang = "Unknown";
                } else if (ConstantManager.CONSTANT_UND_FLAG.equals(subLang)) {
                    subLang = ConstantManager.CONSTANT_UND_VALUE;
                } else if (ConstantManager.CONSTANT_QAA.equalsIgnoreCase(subLang)) {
                    subLang = ConstantManager.CONSTANT_ORIGINAL_LANGUAGE;
                }
                track.setLanguage(subLang);
                int pid = subtitleStream.getInt("pid");
                bundle.putInt(ConstantManager.KEY_TRACK_PID, pid);
                bundle.putInt(ConstantManager.KEY_TVINPUTINFO_SUBTITLE_INDEX, subtitleStream.getInt("index"));
                if (DtvkitHelper.getDtvSystem() == DtvkitHelper.DTV_SYS_ATSC) {
                    bundle.putString("lang_code", subtitleStream.optString("lang_code"));
                }
                bundle.putInt("component_tag",subtitleStream.optInt("ComponentTag"));
                bundle.putBoolean("encrypted",subtitleStream.optBoolean("encrypted"));
                bundle.putBoolean("selected",subtitleStream.optBoolean("selected"));
                bundle.putString("codec",subtitleStream.optString("codec"));
                bundle.putString("trackId",trackId);
                track.setExtra(bundle);
                track.setHardOfHearing(isHoh);
                subTracks.add(track.build());
            }
            if (DtvkitHelper.getDtvSystem() != DtvkitHelper.DTV_SYS_ATSC) {
                ConstantManager.ascendTrackInfoOderByPid(subTracks);
            }
            tracks.addAll(subTracks);
            List<TvTrackInfo> teleTracks = new ArrayList<>();
            JSONArray args1 = new JSONArray();
            args1.put(index);
            JSONArray teletextStreams = DtvkitGlueClient.getInstance().request("Player.getListOfTeletextStreams", args1).getJSONArray("data");
            if (teletextStreams.length() > 0) {
                TvTrackInfo.Builder track = new TvTrackInfo.Builder(TvTrackInfo.TYPE_SUBTITLE, "id=-1&type=6&teletext=1&flag=none");
                Bundle bundle = new Bundle();
                bundle.putInt(ConstantManager.KEY_TRACK_PID, -1);
                bundle.putBoolean(ConstantManager.KEY_TVINPUTINFO_SUBTITLE_IS_TELETEXT, true);
                track.setExtra(bundle);
                teleTracks.add(track.build());
            }
            undefinedIndex = 0;
            for (int i = 0; i < teletextStreams.length(); i++) {
                Bundle bundle = new Bundle();
                JSONObject teletextStream = teletextStreams.getJSONObject(i);
                //Log.d(TAG, "getSubtitleTrackInfoList teletextStream = " + teletextStream.toString());
                String trackId = null;
                int teletextType = teletextStream.getInt("teletext_type");
                if (teletextType == 1 || teletextType == 3 || teletextType == 4) {
                    bundle.putBoolean(ConstantManager.KEY_TVINPUTINFO_SUBTITLE_IS_TELETEXT, true);
                    bundle.putBoolean(ConstantManager.KEY_TVINPUTINFO_SUBTITLE_IS_HARD_HEARING, false);
                    trackId = "id=" + teletextStream.getInt("index") + "&" + "type=" + "6" + "&teletext=1&hearing=0&flag=none";//TYPE_DTV_TELETEXT_IMG
                } else {
                    continue;
                }
                TvTrackInfo.Builder track = new TvTrackInfo.Builder(TvTrackInfo.TYPE_SUBTITLE, trackId);
                String teleLang = ISO639Data.parse(teletextStream.getString("language"));
                if (TextUtils.isEmpty(teleLang) || ConstantManager.CONSTANT_UND_FLAG.equals(teleLang)) {
                    teleLang = ConstantManager.CONSTANT_UND_VALUE + ((undefinedIndex > 0) ? undefinedIndex : "");
                    undefinedIndex++;
                }
                track.setLanguage(teleLang);
                int pid = teletextStream.getInt("pid");
                bundle.putInt(ConstantManager.KEY_TRACK_PID, pid);
                bundle.putInt(ConstantManager.KEY_TVINPUTINFO_SUBTITLE_INDEX, teletextStream.getInt("index"));
                track.setExtra(bundle);
                teleTracks.add(track.build());
            }
            ConstantManager.ascendTrackInfoOderByPid(teleTracks);
            if (!FeatureUtil.isReferencePlusTv()) {
                tracks.addAll(teleTracks);
            }
        } catch (Exception e) {
            Log.e(TAG, "getSubtitleTrackInfoList Exception = " + e.getMessage());
        }
        return tracks;
    }

    private boolean playerSelectPrivateTrack(int index,int type ) {
        return playerSelectPrivateTrack(INDEX_FOR_MAIN, index,type);
    }
    private static final int COMPONENT_TYPE_AUDIO = 0;
    private static final int COMPONENT_TYPE_VIDEO = 1;
    private boolean playerSelectPrivateTrack(int idx, int index , int type) {
        int pid = 0;
        int id = 0;
         try{
              JSONArray args = new JSONArray();
              JSONArray streams  = DtvkitGlueClient.getInstance().request("Player.getListOfPrivateStreams", args).getJSONArray("data");
              for (int i = 0; i < streams.length(); i++) {
                  JSONObject stream = streams.getJSONObject(i);
                  id = stream.getInt("index");
                  pid = stream.getInt("pid");
                  int ctag = stream.getInt("ComponentTag");
                  boolean encrypted = stream.getBoolean("encrypted");
                  if (id ==  index) {
                      Log.i(TAG, " Component List : id=" + id + " pid=" + pid + " ComponentTag=" + ctag + ", encrypted=" + encrypted);
                      break;
                  }
              }
         }
        catch (Exception e){
             Log.e(TAG, "getPrivateStreams"   + e.getMessage());
        }
////////////////////////////////////////////////////////////////////////////////////////////////////////////
        try {
            if (TvTrackInfo.TYPE_VIDEO == type) {
                Log.i(TAG, "playerSelectPrivateTrack video stream index :" + id + "  type:" + type);
                JSONArray args = new JSONArray();
                args.put(INDEX_FOR_MAIN);
                args.put(id);
                args.put(COMPONENT_TYPE_VIDEO);
                args.put(pid);
                args.put("MPEG");// todo : need API hook codec parameter from videobroadcast.js hbbtv.objects.VideoBroadcast.prototype.selectComponent
                DtvkitGlueClient.getInstance().request("Player.setPrivateStream", args);
            }else{
                Log.i(TAG, "playerSelectPrivateTrack audio stream index : " + id + "  type: " + type);
                JSONArray args = new JSONArray();
                args.put(INDEX_FOR_MAIN);
                args.put(id);
                args.put(COMPONENT_TYPE_AUDIO);
                args.put(pid);
                args.put("MP2");// todo : need API hook codec parameter from videobroadcast.js hbbtv.objects.VideoBroadcast.prototype.selectComponent
                DtvkitGlueClient.getInstance().request("Player.setPrivateStream", args);
            }
        } catch (Exception e) {
            Log.e(TAG, "playerSelectPrivateTrack = " + e.getMessage());
            return false;
        }
        return true;
    }

    private boolean playerSelectAudioTrack(int index) {
        return playerSelectAudioTrack(INDEX_FOR_MAIN, index);
    }

    private boolean playerSelectAudioTrack(int id, int index) {
        boolean ret = false;
        try {
            JSONArray args = new JSONArray();
            args.put(id);
            args.put(index);
            JSONObject obj  = DtvkitGlueClient.getInstance().request("Player.setAudioStream", args);
            ret = obj.optBoolean("data", false);
            Log.i(TAG, "playerSelectAudioTrack  result :" +ret);
        } catch (Exception e) {
            Log.e(TAG, "playerSelectAudioTrack = " + e.getMessage());
            return ret;
        }
        return ret;
    }

    private boolean playerSelectVideoTrack(int index) {
        return playerSelectVideoTrack(INDEX_FOR_MAIN, index);
    }

    private boolean playerPipSelectVideoTrack(int index) {
        return playerSelectVideoTrack(INDEX_FOR_PIP, index);
    }

    private boolean playerSelectVideoTrack(int id, int index) {
        boolean ret = false;
        try {
            JSONArray args = new JSONArray();
            args.put(id);
            args.put(index);
            JSONObject obj  = DtvkitGlueClient.getInstance().request("Player.setVideoStream", args);
            ret = obj.optBoolean("data", false);
            Log.i(TAG, "playerSelectVideoTrack  result :" +ret);
        } catch (Exception e) {
            Log.e(TAG, "playerSelectVideoTrack = " + e.getMessage());
            return ret;
        }
        return ret;
    }

    private boolean playerSetAudioDescriptionOn(int index, boolean on) {
        try {
            JSONArray args = new JSONArray();
            args.put(index);
            args.put(on);
            DtvkitGlueClient.getInstance().request("Player.setAudioDescriptionOn", args);
        } catch (Exception e) {
            Log.e(TAG, "playerSetAudioDescriptionOn = " + e.getMessage());
            return false;
        }
        return true;
    }

    private boolean playerGetAudioDescriptionOn(int index) {
        boolean isAudioDescriptionOn = false;
        try {
            JSONArray args = new JSONArray();
            args.put(index);
            JSONObject jsonObject = DtvkitGlueClient.getInstance().request("Player.getAudioDescriptionOn", args);
            if (jsonObject != null) {
                isAudioDescriptionOn = jsonObject.getBoolean("data");
            }
        } catch (Exception e) {
            Log.i(TAG, "playerGetAudioDescriptionOn error");
            isAudioDescriptionOn = mDataManager.getIntParameters(DataManager.TV_KEY_AD_SWITCH) == 1;
        }
        return isAudioDescriptionOn;
    }

    public int playerGetAudioStreamType() {
        int type = 0;

        try {
            JSONArray array = new JSONArray();
            array.put(0);
            JSONObject obj = DtvkitGlueClient.getInstance().request("Player.getAudioStreamType", array);
            if (obj != null && obj.getBoolean("accepted")) {
                type = obj.getInt("data");
            }
            Log.d(TAG, "getAudioType type = " + type);
        } catch (Exception e) {
            Log.e(TAG, "getAudioType failed, " + e.getMessage());
        }

        return type;
    }

    private int playerGetAtvMtsMode() {
        int defaultMTSmode = 0;
        try {
            JSONObject obj = DtvkitGlueClient.getInstance().request("Atv.getAudioOutmode", new JSONArray());
            if (obj != null && obj.getBoolean("accepted")) {
                defaultMTSmode = obj.getInt("data");
            }
            Log.d(TAG, "playerGetAtvMtsMode mode = " + defaultMTSmode);
        } catch (Exception e) {
            Log.e(TAG, "playerGetAtvMtsMode failed, " + e.getMessage());
        }
        return defaultMTSmode;
    }

    private void playerSetAtvMtsMode(int mode) {
        try {
            JSONArray args = new JSONArray();
            args.put(mode);
            DtvkitGlueClient.getInstance().request("Atv.setAudioOutmode", args);
        } catch (Exception e) {
            Log.e(TAG, "playerSetAtvMtsMode failed, " + e.getMessage());
        }
    }

    private void setATVMtsMode(int value) {
        int setmode = -1;
        TvMTSSetting.MTSMode MtsMode = mTvMTSSetting.getAtvMTSMode();
        if (MtsMode == null) {
            Log.e(TAG, "setATVMtsMode get mts mode fail");
            return;
        }
        List<TvMTSSetting.Mode> supportMode = MtsMode.getOutList();
        for (TvMTSSetting.Mode mode : supportMode) {
            if (mode.getValue() == value) {
                setmode = mode.getValue();
                break;
            }
        }
        playerSetAtvMtsMode(setmode);
    }

    private void playerSetAudioStreamType(int index, int type) {
        try {
            JSONArray array = new JSONArray();
            array.put(index);
            array.put(type);
            DtvkitGlueClient.getInstance().request("Player.setAudioStreamType", array);
        } catch (Exception e) {
            Log.e(TAG, "setAudioType failed, " + e.getMessage());
        }
    }

    private boolean playerHasDollyAssociateAudioTrack() {
        boolean result = false;
        List<TvTrackInfo> allAudioTrackList = new ArrayList<>();
        getAudioTrackInfoList(allAudioTrackList, false);
        if (allAudioTrackList.size() < 2) {
            return false;
        }
        Iterator<TvTrackInfo> iterator = allAudioTrackList.iterator();
        while (iterator.hasNext()) {
            TvTrackInfo a = iterator.next();
            if (a != null) {
                Bundle trackBundle = a.getExtra();
                if (trackBundle != null) {
                    String audioCodec = trackBundle.getString(ConstantManager.KEY_TVINPUTINFO_AUDIO_CODEC, null);
                    boolean isAd = trackBundle.getBoolean(ConstantManager.KEY_TVINPUTINFO_AUDIO_AD, false);
                    if (isAd && (TextUtils.equals(audioCodec, "AC3") || TextUtils.equals(audioCodec, "E-AC3"))) {
                        result = true;
                        break;
                    }
                }
            } else {
                continue;
            }
        }
        return result;
    }

    private boolean playerAudioIndexIsAssociate(int index) {
        boolean result = false;
        List<TvTrackInfo> allAudioTrackList = new ArrayList<>();
        getAudioTrackInfoList(allAudioTrackList, false);
        if (allAudioTrackList.size() <= index) {
            return false;
        }
        TvTrackInfo track = allAudioTrackList.get(index);
        if (track != null) {
            Bundle trackBundle = track.getExtra();
            if (trackBundle != null && trackBundle.getBoolean(ConstantManager.KEY_TVINPUTINFO_AUDIO_AD, false)) {
                result = true;
            }
        }
        return result;
    }

    //status has four value: enter exit play
    //notifyCiProfileEvent has been abandoned
    private boolean playerNotifyCiProfileEvent(String action, String ciNumber, String profileName, String profileVersion) {
        boolean result;
        try {
            JSONArray args = new JSONArray();
            args.put(action);
            args.put(ciNumber);
            args.put(profileName);
            args.put(profileVersion);
            DtvkitGlueClient.getInstance().request("Dvb.notifyCiProfileEvent", args);
            result = true;
        } catch (Exception e) {
            Log.e(TAG, "playerNotifyCiProfileEvent = " + e.getMessage());
            result = false;
        }
        return result;
    }

    private boolean doOperatorSearch(int module) {
        boolean result = false;
        Log.d(TAG, "doOperatorSearch: " + module);
        try {
            JSONArray args = new JSONArray();
            args.put(module);
            JSONObject resp = DtvkitGlueClient.getInstance().request("CIPlus.startOperatorProfileSearch", args);
            if (resp != null) {
                result = resp.optBoolean("data");
            }
            if (!result) {
                Log.d(TAG, "doOperatorSearch not ok: " + resp.optString("data", ""));
            }
        } catch (Exception e) {
            Log.e(TAG, "doOperatorSearch Exception = " + e.getMessage());
        }
        return result;
    }

    private int[] playerGetDTVKitVideoSize() {
        return playerGetDTVKitVideoSize(INDEX_FOR_MAIN);
    }

    private int[] playerPipGetDTVKitVideoSize() {
        return playerGetDTVKitVideoSize(INDEX_FOR_PIP);
    }

    private int[] playerGetDTVKitVideoSize(int index) {
        int[] result = {0, 0, 0, 0};
        try {
            JSONArray args = new JSONArray();
            args.put(index);
            JSONObject videoStreams = DtvkitGlueClient.getInstance().request("Player.getDTVKitVideoResolution", args);
            if (videoStreams != null) {
                videoStreams = (JSONObject) videoStreams.get("data");
                if (!(videoStreams == null || videoStreams.length() == 0)) {
                    Log.d(TAG, "playerGetDTVKitVideoSize videoStreams = " + videoStreams.toString());
                    result[0] = (int) videoStreams.get("width");
                    result[1] = (int) videoStreams.get("height");
                    result[2] = (int) videoStreams.get("framerate");
                    result[3] = (int) videoStreams.get("progressive");//1 means progressive
                }
            } else {
                Log.d(TAG, "playerGetDTVKitVideoSize then get null");
            }
        } catch (Exception e) {
            Log.e(TAG, "playerGetDTVKitVideoSize = " + e.getMessage());
        }
        return result;
    }

    private String playerGetDTVKitVideoCodec() {
        return playerGetDTVKitVideoCodec(INDEX_FOR_MAIN);
    }

    private String playerPipGetDTVKitVideoCodec() {
        return playerGetDTVKitVideoCodec(INDEX_FOR_PIP);
    }

    private String playerGetDTVKitVideoCodec(int index) {
        String result = "";
        try {
            JSONArray args = new JSONArray();
            args.put(index);
            JSONObject videoStreams = DtvkitGlueClient.getInstance().request("Player.getDTVKitVideoCodec", args);
            if (videoStreams != null) {
                videoStreams = (JSONObject) videoStreams.get("data");
                if (!(videoStreams == null || videoStreams.length() == 0)) {
                    Log.d(TAG, "playerGetDTVKitVideoCodec videoStreams = " + videoStreams);
                    //int videoPid = (int)videoStreams.get("video_pid");
                    result = videoStreams.getString("video_codec");
                }
            } else {
                Log.d(TAG, "playerGetDTVKitVideoCodec then get null");
            }
        } catch (Exception e) {
            Log.e(TAG, "playerGetDTVKitVideoCodec = " + e.getMessage());
        }
        return result;
    }

    private int playerGetSelectedSubtitleTrack() {
        return playerGetSelectedSubtitleTrack(INDEX_FOR_MAIN);
    }

    private int playerPipGetSelectedSubtitleTrack() {
        return playerGetSelectedSubtitleTrack(INDEX_FOR_PIP);
    }

    private int playerGetSelectedSubtitleTrack(int id) {
        int index = 0xFFFF;
        try {
            JSONArray args = new JSONArray();
            args.put(id);
            args.put(index);
            JSONArray subtitleStreams = DtvkitGlueClient.getInstance()
                    .request("Player.getListOfSubtitleStreams", args).getJSONArray("data");
            for (int i = 0; i < subtitleStreams.length(); i++) {
                JSONObject subtitleStream = subtitleStreams.getJSONObject(i);
                if (subtitleStream.getBoolean("selected")) {
                    boolean isTele = subtitleStream.getBoolean("teletext");
                    if (isTele) {
                        int teleType = subtitleStream.getInt("teletext_type");
                        if (teleType != ConstantManager.ADB_TELETEXT_TYPE_SUBTITLE
                                && teleType != ConstantManager.ADB_TELETEXT_TYPE_SUBTITLE_HARD_HEARING) {
                            Log.i(TAG, "playerGetSelectedSubtitleTrack skip teletext");
                            continue;
                        }
                    }
                    index = subtitleStream.getInt("index");
                    Log.i(TAG, "playerGetSelectedSubtitleTrack index = " + index);
                    break;
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "playerGetSelectedSubtitleTrack = " + e.getMessage());
        }
        Log.i(TAG, "playerGetSelectedSubtitleTrack index = " + index);
        return index;
    }

    private String playerGetSelectedSubtitleTrackId() {
        return playerGetSelectedSubtitleTrackId(INDEX_FOR_MAIN);
    }

    private String playerPipGetSelectedSubtitleTrackId() {
        return playerGetSelectedSubtitleTrackId(INDEX_FOR_PIP);
    }

    private String playerGetSelectedSubtitleTrackId(int index) {
        String trackId = null;
        try {
            JSONArray args = new JSONArray();
            args.put(index);
            JSONArray subtitleStreams = DtvkitGlueClient.getInstance().request("Player.getListOfSubtitleStreams", args).getJSONArray("data");
            for (int i = 0; i < subtitleStreams.length(); i++) {
                JSONObject subtitleStream = subtitleStreams.getJSONObject(i);
                if (subtitleStream.getBoolean("selected")) {
                    boolean isTele = subtitleStream.getBoolean("teletext");
                    if (isTele) {
                        int teletextType = subtitleStream.getInt("teletext_type");
                        if (teletextType == ConstantManager.ADB_TELETEXT_TYPE_SUBTITLE) {
                            trackId = "id=" + subtitleStream.getInt("index") + "&" + "type=" + "4" + "&teletext=1&hearing=0&flag=TTX";//tele sub
                        } else if (teletextType == ConstantManager.ADB_TELETEXT_TYPE_SUBTITLE_HARD_HEARING) {
                            trackId = "id=" + subtitleStream.getInt("index") + "&" + "type=" + "4" + "&teletext=1&hearing=1&flag=TTX-H.O.H";//tele sub
                        } else {
                            continue;
                        }
                    } else {
                        int subtitletype = subtitleStream.getInt("subtitle_type");
                        Boolean isHdSubtitle = false;
                        if (subtitletype >= ConstantManager.ADB_SUBTITLE_TYPE_DVB && subtitletype <= ConstantManager.ADB_SUBTITLE_TYPE_DVB_HD) {
                            if (subtitletype == ConstantManager.ADB_SUBTITLE_TYPE_DVB_HD) {
                                isHdSubtitle = true;
                            }
                            trackId = "id=" + subtitleStream.getInt("index") + "&" + "type=" + "4" + "&teletext=0&hearing=0&flag=none" + "&hd=" + (isHdSubtitle ? "1" : "0");//TYPE_DTV_CC
                        } else if (subtitletype >= ConstantManager.ADB_SUBTITLE_TYPE_DVB_HARD_HEARING && subtitletype <= ConstantManager.ADB_SUBTITLE_TYPE_DVB_HARD_HEARING_HD) {
                            if (subtitletype == ConstantManager.ADB_SUBTITLE_TYPE_DVB_HARD_HEARING_HD) {
                                isHdSubtitle = true;
                            }
                            trackId = "id=" + subtitleStream.getInt("index") + "&" + "type=" + "4" + "&teletext=0&hearing=1&flag=H.O.H" + "&hd=" + (isHdSubtitle ? "1" : "0");//TYPE_DTV_CC
                        } else {
                            trackId = "id=" + subtitleStream.getInt("index") + "&" + "type=" + "4" + "&teletext=0&hearing=0&flag=none" + "&hd=" + (isHdSubtitle ? "1" : "0");//TYPE_DTV_CC
                        }
                    }
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "playerGetSelectedSubtitleTrackId = " + e.getMessage());
        }
        Log.i(TAG, "playerGetSelectedTeleTextTrack trackId = " + trackId);
        return trackId;
    }

    private int playerGetSelectedTeleTextTrack() {
        return playerGetSelectedTeleTextTrack(INDEX_FOR_MAIN);
    }

    private int playerPipGetSelectedTeleTextTrack() {
        return playerGetSelectedTeleTextTrack(INDEX_FOR_PIP);
    }

    private int playerGetSelectedTeleTextTrack(int id) {
        int index = 0xFFFF;
        try {
            JSONArray args = new JSONArray();
            args.put(id);
            args.put(index);
            JSONArray teletextStreams = DtvkitGlueClient.getInstance()
                    .request("Player.getListOfTeletextStreams", args).getJSONArray("data");
            for (int i = 0; i < teletextStreams.length(); i++) {
                JSONObject teletextStream = teletextStreams.getJSONObject(i);
                if (teletextStream.getBoolean("selected")) {
                    int teleType = teletextStream.getInt("teletext_type");
                    if (teleType == ConstantManager.ADB_TELETEXT_TYPE_SUBTITLE
                            || teleType == ConstantManager.ADB_TELETEXT_TYPE_SUBTITLE_HARD_HEARING) {
                        Log.i(TAG, "playerGetSelectedTeleTextTrack skip tele sub");
                        continue;
                    }
                    index = teletextStream.getInt("index");
                    Log.i(TAG, "playerGetSelectedTeleTextTrack index = " + index);
                    break;
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "playerGetSelectedTeleTextTrack Exception = " + e.getMessage());
        }
        return index;
    }

    private String playerGetSelectedTeleTextTrackId() {
        return playerGetSelectedTeleTextTrackId(INDEX_FOR_MAIN);
    }

    private String playerPipGetSelectedTeleTextTrackId() {
        return playerGetSelectedTeleTextTrackId(INDEX_FOR_PIP);
    }

    private String playerGetSelectedTeleTextTrackId(int index) {
        String trackId = null;
        try {
            JSONArray args = new JSONArray();
            args.put(index);
            JSONArray teletextStreams = DtvkitGlueClient.getInstance().request("Player.getListOfTeletextStreams", args).getJSONArray("data");
            for (int i = 0; i < teletextStreams.length(); i++) {
                JSONObject teletextStream = teletextStreams.getJSONObject(i);
                if (teletextStream.getBoolean("selected")) {
                    int teleType = teletextStream.getInt("teletext_type");
                    if (teleType == ConstantManager.ADB_TELETEXT_TYPE_SUBTITLE || teleType == ConstantManager.ADB_TELETEXT_TYPE_SUBTITLE_HARD_HEARING) {
                        Log.i(TAG, "playerGetSelectedTeleTextTrackId skip tele sub");
                        continue;
                    }
                    trackId = "id=" + teletextStream.getInt("index") + "&type=6" + "&teletext=1&hearing=0&flag=none";//TYPE_DTV_TELETEXT_IMG
                    Log.i(TAG, "playerGetSelectedTeleTextTrackId trackId = " + trackId);
                    break;
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "playerGetSelectedTeleTextTrackId Exception = " + e.getMessage());
        }
        Log.i(TAG, "playerGetSelectedTeleTextTrackId trackId = " + trackId);
        return trackId;
    }

    private boolean playerGetSubtitlesOn() {
        return playerGetSubtitlesOn(INDEX_FOR_MAIN);
    }

    private boolean playerPipGetSubtitlesOn() {
        return playerGetSubtitlesOn(INDEX_FOR_PIP);
    }

    private boolean playerGetSubtitlesOn(int index) {
        boolean on = false;
        try {
            JSONArray args = new JSONArray();
            args.put(index);
            on = DtvkitGlueClient.getInstance().request("Player.getSubtitlesOn", args).getBoolean("data");
        } catch (Exception e) {
            Log.e(TAG, "playerGetSubtitlesOn = " + e.getMessage());
        }
        Log.i(TAG, "playerGetSubtitlesOn on = " + on);
        return on;
    }

    private boolean getCurrentCountryIsNordig() {
        boolean is_nordig = false;

        try {
            JSONArray args = new JSONArray();
            is_nordig = DtvkitGlueClient.getInstance().request("Dvb.isNordigCountry", args).getBoolean("data");
            Log.i(TAG, "getCurrentCountryIsNordig:" + is_nordig);
        } catch (Exception e) {
            Log.e(TAG, "getCurrentCountryIsNordig " + e.getMessage());
        }
        return is_nordig;
    }

    private int getParentalControlAge() {
        int age = 0;

        try {
            JSONArray args = new JSONArray();
            age = DtvkitGlueClient.getInstance()
                    .request("Dvb.getParentalControlAge", args).getInt("data");
            Log.i(TAG, "getParentalControlAge:" + age);
        } catch (Exception e) {
            Log.e(TAG, "getParentalControlAge " + e.getMessage());
        }
        return age;
    }

    private void setParentalControlAge(int age) {

        try {
            JSONArray args = new JSONArray();
            args.put(age);
            DtvkitGlueClient.getInstance().request("Dvb.setParentalControlAge", args);
            Log.i(TAG, "setParentalControlAge:" + age);
        } catch (Exception e) {
            Log.e(TAG, "setParentalControlAge " + e.getMessage());
        }
    }

    private boolean getParentalControlOn() {
        boolean parental_control_enabled = false;
        try {
            JSONArray args = new JSONArray();
            parental_control_enabled = DtvkitGlueClient.getInstance()
                    .request("Dvb.getParentalControlOn", args).getBoolean("data");
            Log.i(TAG, "getParentalControlOn:" + parental_control_enabled);
        } catch (Exception e) {
            Log.e(TAG, "getParentalControlOn " + e.getMessage());
        }
        return parental_control_enabled;
    }

    private void setParentalControlOn(boolean parental_ctrl_enabled) {
        try {
            JSONArray args = new JSONArray();
            args.put(parental_ctrl_enabled);
            DtvkitGlueClient.getInstance().request("Dvb.setParentalControlOn", args);
            Log.i(TAG, "setParentalControlOn:" + parental_ctrl_enabled);
        } catch (Exception e) {
            Log.e(TAG, "setParentalControlOn " + e.getMessage());
        }
    }

    private int getParentalControlContentIndex() {
        int index = 0;
        try {
            JSONArray args = new JSONArray();
            index = DtvkitGlueClient.getInstance()
                    .request("Isdbt.getParentalControlContent", args).getInt("data");
            Log.i(TAG, "getParentalControlContentIndex:" + index);
        } catch (Exception e) {
            Log.e(TAG, "getParentalControlContentIndex " + e.getMessage());
        }
        return index;
    }

    private void setParentalControlContentIndex(int index) {
        try {
            JSONArray args = new JSONArray();
            args.put(index);
            DtvkitGlueClient.getInstance().request("Isdbt.setParentalControlContent", args);
            Log.i(TAG, "setParentalControlContentIndex:" + index);
        } catch (Exception e) {
            Log.e(TAG, "setParentalControlContentIndex " + e.getMessage());
        }
    }

    private boolean getATVParentalControlOn() {
        boolean parental_control_enabled = false;
        try {
            JSONArray args = new JSONArray();
            parental_control_enabled = DtvkitGlueClient.getInstance()
                    .request("AtvPlayer.getParentalControlOn", args).getBoolean("data");
            Log.i(TAG, "getATVParentalControlOn:" + parental_control_enabled);
        } catch (Exception e) {
            Log.e(TAG, "getATVParentalControlOn " + e.getMessage());
        }
        return parental_control_enabled;
    }

    private void setATVParentalControlOn(boolean parental_ctrl_enabled) {
        try {
            JSONArray args = new JSONArray();
            args.put(parental_ctrl_enabled);
            DtvkitGlueClient.getInstance().request("AtvPlayer.setParentalControlOn", args);
            Log.i(TAG, "setATVParentalControlOn:" + parental_ctrl_enabled);
        } catch (Exception e) {
            Log.e(TAG, "setATVsetParentalControlOn " + e.getMessage());
        }
    }

    private void requestUnblockContent(int index) {
        try {
            JSONArray args = new JSONArray();
            args.put(index);
            DtvkitGlueClient.getInstance().request("Player.unblock", args);
        } catch (Exception e) {
            Log.e(TAG, "requestUnblockContent " + e.getMessage());
        }
    }

    private void requestATVUnblockContent() {
        try {
            JSONArray args = new JSONArray();
            DtvkitGlueClient.getInstance().request("AtvPlayer.setChannelUnblock", args);
        } catch (Exception e) {
            Log.e(TAG, "requestUnblockContent " + e.getMessage());
        }
    }

    private int getCurrentMinAgeByBlockedRatings() {
        List<TvContentRating> ratingList = mTvInputManager.getBlockedRatings();
        int AGE_UNSET = 0xFF;
        int unrated_flag = 0x80;
        boolean hasUnrated = false;
        int min_age = AGE_UNSET;
        for (int i = 0; i < ratingList.size(); i++) {
            ContentRatingSystem.Rating rating = mContentRatingsManager.getRating(ratingList.get(i));
            if (rating == null) {
                if (TvContentRating.UNRATED.equals(ratingList.get(i))) {
                    hasUnrated = true;
                }
                continue;
            }
            if (rating.getAgeHint() < min_age) {
                mCurrentRatingSystem = ratingList.get(i).getRatingSystem();
                min_age = rating.getAgeHint();
            }
        }
        if (min_age == AGE_UNSET) {
            return hasUnrated ? unrated_flag : AGE_UNSET;
        }
        if (min_age == 0) {
            min_age = 4; // minimum age that DTVKit support
        }
        if (hasUnrated) {
            min_age |= unrated_flag;
        }
        Log.d(TAG, "min_age=" + min_age + ", RatingSystem=" + mCurrentRatingSystem);
        return min_age;
    }

    private int getBlockedRatingContentIndex() {
        List<TvContentRating> blockedRatings = mTvInputManager.getBlockedRatings();
        boolean isContentRatings = false;
        int dsvMask = 0;
        for (TvContentRating rating : blockedRatings) {
            String ratingStr = rating.flattenToString();
            if (ratingStr == null) continue;
            if (ratingStr.contains("Content Ratings")) {
                isContentRatings = true;
            }
            if (ratingStr.contains("_TV_D")) {
                dsvMask |= 1;   // D
            }
            if (ratingStr.contains("_TV_S")) {
                dsvMask |= 2;   // S
            }
            if (ratingStr.contains("_TV_V")) {
                dsvMask |= 4;   // V
            }
        }
        if (!isContentRatings) {
            return 0;
        }
        switch (dsvMask) {
            case 1: return 1; // D
            case 2: return 4; // S
            case 3: return 5; // D+S
            case 4: return 2; // V
            case 5: return 3; // D+V
            case 6: return 6; // S+V
            case 7: return 7; // D+S+V
            default: return 0;
        }
    }

    private int getCustomFeatureSubtitleCfg() {
        int ret = 0;
        try {
            JSONArray args = new JSONArray();
            JSONObject jsonObject = (JSONObject) (DtvkitGlueClient.getInstance()
                    .request("Dvb.getCustomFeatureCfg", args).get("data"));
            if (jsonObject != null) {
                ret = jsonObject.optInt("subtitle");
            }
        } catch (Exception e) {
        }
        return ret;
    }

    private int getCustomFeatureAudioCfg() {
        int ret = 0;
        try {
            JSONArray args = new JSONArray();
            JSONObject jsonObject = (JSONObject) (DtvkitGlueClient.getInstance()
                    .request("Dvb.getCustomFeatureCfg", args).get("data"));
            if (jsonObject != null) {
                ret = jsonObject.optInt("audio");
            }
        } catch (Exception e) {
        }
        return ret;
    }

    private int getCustomFeatureAutoTimeCfg() {
        int ret = 0;
        try {
            JSONArray args = new JSONArray();
            JSONObject jsonObject = (JSONObject) (DtvkitGlueClient.getInstance()
                    .request("Dvb.getCustomFeatureCfg", args).get("data"));
            if (jsonObject != null) {
                ret = jsonObject.optInt("time");
            }
        } catch (Exception e) {
        }
        return ret;
    }

    private void enableDtvAutoTimeSync(boolean enable) {
        try {
            JSONArray args = new JSONArray();
            args.put(enable);
            DtvkitGlueClient.getInstance().request("Dvb.SetDTVTimeAutoSyncEnable", args);
        } catch (Exception e) {
        }
    }

    private long getDtvUTCTime() {
        long ret = 0;
        try {
            JSONObject time = DtvkitGlueClient.getInstance()
                    .request("Dvb.GetDTVRealUTCTime", new JSONArray());
            if (time != null) {
                ret = time.optLong("data");
            }
        } catch (Exception e) {
        }
        return ret;
    }

    private boolean isSubtitleEnabled() {
        boolean ret = true;
        try {
            JSONArray args = new JSONArray();
            ret = DtvkitGlueClient.getInstance()
                    .request("Player.getSubtitleGlobalOnOff", args).getBoolean("data");
        } catch (Exception e) {
        }
        return ret;
    }

    private void enableSubtitle(boolean enable) {
        try {
            JSONArray args = new JSONArray();
            args.put(enable);
            DtvkitGlueClient.getInstance().request("Player.setSubtitleGlobalOnOff", args);
        } catch (Exception e) {
        }
    }

    private JSONObject playerGetStatus() {
        return playerGetStatus(INDEX_FOR_MAIN);
    }

    private JSONObject playerPipGetStatus() {
        return playerGetStatus(INDEX_FOR_PIP);
    }

    private JSONObject playerGetStatus(int index) {
        JSONObject response = null;
        try {
            JSONArray args = new JSONArray();
            args.put(index);
            response = DtvkitGlueClient.getInstance().request("Player.getStatus", args).getJSONObject("data");
        } catch (Exception e) {
            Log.e(TAG, "playerGetStatus = " + e.getMessage());
        }
        return response;
    }

    private int[] getSignalStatus() {
        int[] result = {0, 0};
        try {
            JSONArray args1 = new JSONArray();
            args1.put(0);
            JSONObject jsonObj = DtvkitGlueClient.getInstance().request("Dvb.getFrontend", args1);
            if (jsonObj != null) {
                Log.d(TAG, "getSignalStatus resultObj:" + jsonObj.toString());
            } else {
                Log.d(TAG, "getSignalStatus then get null");
            }
            JSONObject data = null;
            if (jsonObj != null) {
                data = (JSONObject) jsonObj.get("data");
            }
            if (data == null || data.length() == 0) {
                return result;
            } else {
                result[0] = (int) (data.get("strength"));
                result[1] = (int) (data.get("integrity"));
                return result;
            }
        } catch (Exception e) {
            Log.d(TAG, "getSignalStatus Exception " + e.getMessage() + ", trace=" + Arrays.toString(e.getStackTrace()));
            e.printStackTrace();
        }
        return result;
    }

    private  boolean checkTunerLocked() {
        boolean tunerLocked = false;
        try {
            JSONArray args1 = new JSONArray();
            args1.put(0);
            JSONObject jsonObj = DtvkitGlueClient.getInstance().request("Dvb.getFrontend", args1);
            if (jsonObj != null) {
                Log.d(TAG, "getFrontend resultObj:" + jsonObj.toString());
            } else {
                Log.d(TAG, "getFrontend get null");
            }
            JSONObject data = null;
            if (jsonObj != null) {
                data = (JSONObject) jsonObj.get("data");
            }
            if (null != data && 0 != data.length()) {
                String result = data.getString("tune_Status");
                if ("LOCKED".equals(result)) {
                    tunerLocked = true;
                } else if ("NO_LOCK".equals(result)) {
                    tunerLocked = false;
                } else {
                    tunerLocked = false;
                }
            }
        } catch (Exception e) {
            Log.d(TAG, "checkTunerLocked Exception " + e.getMessage() + ", trace=" + Arrays.toString(e.getStackTrace()));
            e.printStackTrace();
        }
        Log.e(TAG, "checkTunerLocked tunerLocked = " + tunerLocked);
        return tunerLocked;
    }

    private long playerGetElapsed() {
        return playerGetElapsedAndTruncated(playerGetStatus())[0];
    }

    private long[] playerGetElapsedAndTruncated() {
        return playerGetElapsedAndTruncated(playerGetStatus());
    }

    private long[] playerGetElapsedAndTruncated(JSONObject playerStatus) {
        long[] result = {0, 0, 0, 0};
        if (playerStatus != null) {
            try {
                JSONObject content = playerStatus.getJSONObject("content");
                if (content.has("elapsed")) {
                    result[0] = content.getLong("elapsed");
                }
                if (content.has("truncated")) {
                    result[1] = content.getLong("truncated");
                }
                if (content.has("length")) {
                    result[2] = content.getLong("length");
                }
                String playerState = playerStatus.optString("state", "");
                if (!TextUtils.isEmpty(playerState) && "off".equals(playerState)) {
                    result[3] = -1;
                }
            } catch (JSONException e) {
                Log.e(TAG, "playerGetElapsedAndTruncated = " + e.getMessage());
            }
        }
        return result;
    }

    private JSONObject playerGetTimeshiftRecorderStatus() {
        return playerGetTimeshiftRecorderStatus(INDEX_FOR_MAIN);
    }

    private JSONObject playerPipGetTimeshiftRecorderStatus() {
        return playerGetTimeshiftRecorderStatus(INDEX_FOR_PIP);
    }

    private JSONObject playerGetTimeshiftRecorderStatus(int index) {
        JSONObject response = null;
        try {
            JSONArray args = new JSONArray();
            args.put(index);
            response = DtvkitGlueClient.getInstance()
                    .request("Player.getTimeshiftRecorderStatus", args).getJSONObject("data");
        } catch (Exception e) {
            Log.e(TAG, "playerGetTimeshiftRecorderStatus = " + e.getMessage());
        }
        return response;
    }

    private JSONObject playerGetTimeshiftBufferSize() {
        JSONObject response = null;
        try {
            JSONArray args = new JSONArray();
            response = DtvkitGlueClient.getInstance().request("Player.getTimeshiftBufferSize", args);
        } catch (Exception e) {
            Log.e(TAG, "playerGetTimeshiftBufferSize = " + e.getMessage());
        }
        return response;
    }

    private int playerGetTimeshiftBufferSizeMins() {
        int timeshiftBufferSize = 0;
        JSONObject sizeObj = playerGetTimeshiftBufferSize();
        if (sizeObj != null) {
            try {
                if (sizeObj.has("mins"))
                    timeshiftBufferSize = sizeObj.getInt("mins");
            } catch (Exception e) {
                Log.e(TAG, "playerGetTimeshiftBufferSizeMins = " + e.getMessage());
            }
        }
        return timeshiftBufferSize;
    }

    private int playerGetTimeshiftBufferSizeMegabytes() {
        int timeshiftBufferSize = 0;
        JSONObject sizeObj = playerGetTimeshiftBufferSize();
        if (sizeObj != null) {
            try {
                if (sizeObj.has("mbs"))
                    timeshiftBufferSize = sizeObj.getInt("mbs");
            } catch (Exception e) {
                Log.e(TAG, "playerGetTimeshiftBufferSizeMegabytes = " + e.getMessage());
            }
        }
        return timeshiftBufferSize;
    }

    private boolean playerSetTimeshiftBufferSize(int timeshiftBufferSizeMins, int timeshiftBufferSizeMBs) {
        try {
            JSONArray args = new JSONArray();
            args.put(timeshiftBufferSizeMins);
            args.put(timeshiftBufferSizeMBs);
            DtvkitGlueClient.getInstance().request("Player.setTimeshiftBufferSize", args);
            return true;
        } catch (Exception e) {
            Log.e(TAG, "playerSetTimeshiftBufferSize = " + e.getMessage());
            return false;
        }
    }

    private JSONObject recordingSetDefaultDisk(String disk_path) {
        JSONObject result = null;
        try {
            Log.d(TAG, "setDefaultDisk: " + disk_path);
            JSONArray args = new JSONArray();
            args.put(disk_path);
            result = DtvkitGlueClient.getInstance().request("Recording.setDefaultDisk", args);
        } catch (Exception e) {
            Log.e(TAG, "recordingSetDefaultDisk = " + e.getMessage());
        }
        return result;
    }

    private boolean recordingAddDiskPath(String diskPath) {
        try {
            Log.d(TAG, "addDiskPath: " + diskPath);
            JSONArray args = new JSONArray();
            args.put(diskPath);
            DtvkitGlueClient.getInstance().request("Recording.addDiskPath", args);
            return true;
        } catch (Exception e) {
            Log.e(TAG, "recordingAddDiskPath = " + e.getMessage());
            return false;
        }
    }

    private String playerGetTimeshiftRecorderState(JSONObject playerTimeshiftRecorderStatus) {
        String state = "off";
        if (playerTimeshiftRecorderStatus != null) {
            try {
                if (playerTimeshiftRecorderStatus.has("timeshiftrecorderstate")) {
                    state = playerTimeshiftRecorderStatus.getString("timeshiftrecorderstate");
                }
            } catch (JSONException e) {
                Log.e(TAG, "playerGetTimeshiftRecorderState = " + e.getMessage());
            }
        }
        return state;
    }

    private void DvbRequestDtvDevice() {
        try {
            JSONArray args = new JSONArray();
            args.put("");
            DtvkitGlueClient.getInstance().request("Dvb.requestDtvDevice", args);
        } catch (Exception e) {
            Log.e(TAG, e.getMessage());
        }
    }

    private void DvbReleaseDtvDevice() {
        try {
            JSONArray args = new JSONArray();
            args.put("");
            DtvkitGlueClient.getInstance().request("Dvb.releaseDtvDevice", args);
        } catch (Exception e) {
            Log.e(TAG, e.getMessage());
        }
    }

    private boolean checkActiveRecording(JSONObject recordingStatus) {
        boolean active = false;

        if (recordingStatus != null) {
            try {
                active = recordingStatus.getBoolean("active");
            } catch (JSONException e) {
                Log.e(TAG, e.getMessage());
            }
        }
        return active;
    }

    private JSONObject recordingGetStatus() {
        JSONObject response = null;
        try {
            JSONArray args = new JSONArray();
            response = DtvkitGlueClient.getInstance()
                    .request("Recording.getStatus", args).getJSONObject("data");
        } catch (Exception e) {
            Log.e(TAG, e.getMessage());
        }
        return response;
    }

    private boolean recordingStartRecording(String dvbUri, int path, StringBuffer response) {
        try {
            JSONArray args = new JSONArray();
            args.put(dvbUri);
            args.put(path);
            response.insert(0, DtvkitGlueClient.getInstance()
                    .request("Recording.startRecording", args).getString("data"));
            return true;
        } catch (Exception e) {
            Log.e(TAG, e.getMessage());
            response.insert(0, e.getMessage());
            return false;
        }
    }

    private boolean recordingStopRecording(String dvbUri) {
        try {
            JSONArray args = new JSONArray();
            args.put(dvbUri);
            DtvkitGlueClient.getInstance().request("Recording.stopRecording", args);
        } catch (Exception e) {
            Log.e(TAG, e.getMessage());
            return false;
        }
        return true;
    }

    private boolean recordingCheckAvailability(String dvbUri) {
        try {
            JSONArray args = new JSONArray();
            args.put(dvbUri);
            DtvkitGlueClient.getInstance().request("Recording.checkAvailability", args);
        } catch (Exception e) {
            Log.e(TAG, e.getMessage());
            return false;
        }
        return true;
    }

    private JSONObject recordingTune(String dvbUri, StringBuffer response) {
        JSONObject tune = null;
        try {
            JSONArray args = new JSONArray();
            args.put(dvbUri);
            tune = DtvkitGlueClient.getInstance().request("Recording.tune", args).getJSONObject("data");
            Log.d(TAG, "recordingTune: " + tune.toString());
        } catch (Exception e) {
            Log.e(TAG, e.getMessage());
            response.insert(0, e.getMessage());
        }
        return tune;
    }

    private boolean recordingUnTune(int path) {
        try {
            JSONArray args = new JSONArray();
            args.put(path);
            DtvkitGlueClient.getInstance().request("Recording.unTune", args).get("data");
        } catch (Exception e) {
            Log.e(TAG, e.getMessage());
        }
        return true;
    }

    private int getRecordingTunePath(JSONObject tuneStat) {
        int path = -1;
        try {
            path = (tuneStat != null ? tuneStat.getInt("path") : 255);
        } catch (Exception ignored) {
        }
        return path;
    }

    private boolean getRecordingTuned(JSONObject tuneStat) {
        boolean tuned = false;
        try {
            tuned = (tuneStat != null ? tuneStat.getBoolean("tuned") : false);
        } catch (Exception e) {
        }
        return tuned;
    }

    private String getProgramInternalRecordingUri(JSONObject recordingStatus) {
        String uri = "dvb://0000.0000.0000.0000;0000";
        if (recordingStatus != null) {
            try {
                JSONArray activeRecordings = recordingStatus.getJSONArray("activerecordings");
                if (activeRecordings.length() == 1) {
                    uri = activeRecordings.getJSONObject(0).getString("uri");
                }
            } catch (JSONException e) {
                Log.e(TAG, e.getMessage());
            }
        }
        return uri;
    }

    private JSONArray recordingGetActiveRecordings() {
        return recordingGetActiveRecordings(recordingGetStatus());
    }

    private JSONArray recordingGetActiveRecordings(JSONObject recordingStatus) {
        JSONArray activeRecordings = null;
        if (recordingStatus != null) {
            try {
                activeRecordings = recordingStatus.getJSONArray("activerecordings");
            } catch (JSONException e) {
                Log.e(TAG, e.getMessage());
            }
        }
        return activeRecordings;
    }

    private boolean checkActiveRecordings(JSONArray activeRecordings, Predicate<JSONObject> check) {
        boolean checkedTrue = false;
        if (activeRecordings != null) {
            try {
                for (int i = 0; i < activeRecordings.length(); i++) {
                    if (check.test(activeRecordings.getJSONObject(i))) {
                        checkedTrue = true;
                        break;
                    }
                }
            } catch (JSONException e) {
                Log.e(TAG, e.getMessage());
            }
        }
        return checkedTrue;
    }

    private boolean recordingIsRecordingPathActive(JSONObject recordingStatus, int path) {
        boolean active = false;
        if (recordingStatus != null) {
            try {
                JSONArray activeRecordings;
                activeRecordings = recordingStatus.getJSONArray("activerecordings");
                for (int i = 0; i < activeRecordings.length(); i++) {
                    int activePath = activeRecordings.getJSONObject(i).getInt("path");
                    if (activePath == path) {
                        active = true;
                        break;
                    }
                }
            } catch (JSONException e) {
                Log.e(TAG, e.getMessage());
            }
        }
        return active;
    }

    private int recordingGetNumActiveRecordings() {
        int numRecordings = 0;
        JSONArray activeRecordings = recordingGetActiveRecordings();
        if (activeRecordings != null) {
            numRecordings = activeRecordings.length();
        }
        return numRecordings;
    }

    private int recordingGetNumRecorders() {
        int numberOfRecorders = 0;
        try {
            JSONArray args = new JSONArray();
            numberOfRecorders = DtvkitGlueClient.getInstance().request("Recording.getNumberOfRecorders", args).getInt("data");
            Log.i(TAG, "numberOfRecorders: " + numberOfRecorders);
        } catch (Exception e) {
            Log.e(TAG, e.getMessage());
        }
        return numberOfRecorders;
    }

    private boolean recordingRemoveRecording(String uri) {
        try {
            JSONArray args = new JSONArray();
            args.put(uri);
            DtvkitGlueClient.getInstance().request("Recording.removeRecording", args);
            return true;
        } catch (Exception e) {
            Log.e(TAG, e.getMessage());
            return false;
        }
    }

    private int getNumTuners() {
        int numTuners = 0;
        try {
            JSONArray args = new JSONArray();
            args = DtvkitGlueClient.getInstance().request("Dvb.getListOfFrontends", args).getJSONArray("data");
            if (args != null) {
                Log.d(TAG, "getNumTuners args = " + args);
                numTuners = args.length();
            }
            Log.i(TAG, "numTuners: " + numTuners);
        } catch (Exception e) {
            Log.e(TAG, "getNumTuners = " + e.getMessage());
        }
        return numTuners;
    }

    private int getCurrentDvbSource() {
        int source = ParameterManager.SIGNAL_COFDM;
        try {
            JSONObject sourceReq = DtvkitGlueClient.getInstance()
                    .request("Dvb.GetDvbSource", new JSONArray());
            if (sourceReq != null) {
                source = sourceReq.optInt("data");
            }
        } catch (Exception e) {
        }
        return source;
    }

    private boolean isInOpProfileEnv() {
        int env = 0;
        try {
            JSONObject envObject = DtvkitGlueClient.getInstance()
                    .request("Dvb.IsOperatorProfileEnv", new JSONArray());
            if (envObject != null) {
                env = envObject.optInt("data");
            }
        } catch (Exception e) {
        }
        return env == 1;
    }

    private JSONObject checkBarkerChannelIds(String dvbUri) {
        JSONArray jsonArray = new JSONArray();
        try {
            jsonArray.put(dvbUri);
            JSONObject jsonObject = DtvkitGlueClient.getInstance()
                    .request("Dvb.GetBarkerChannelIds", new JSONArray());
            if (jsonObject != null) {
                return jsonObject;
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private JSONArray recordingGetListOfScheduledRecordings() {
        JSONArray scheduledRecordings = null;
        try {
            JSONArray args = new JSONArray();
            scheduledRecordings = DtvkitGlueClient.getInstance()
                    .request("Recording.getListOfScheduledRecordings", args).getJSONArray("data");
        } catch (Exception e) {
            Log.e(TAG, e.getMessage());
        }
        return scheduledRecordings;
    }

    private String getScheduledRecordingUri(JSONObject scheduledRecording) {
        String uri = "dvb://0000.0000.0000;0000";
        if (scheduledRecording != null) {
            try {
                uri = scheduledRecording.getString("uri");
            } catch (JSONException e) {
                Log.e(TAG, e.getMessage());
            }
        }
        return uri;
    }

    private boolean isOperatorProfileSupported() {
        boolean support = false;
        try {
            JSONObject jsonObject = DtvkitGlueClient.getInstance()
                    .request("CIPlus.isOperatorProfileSupported", new JSONArray());
            if (jsonObject != null) {
                support = "support".equals(jsonObject.optString("data"));
            }
        } catch (Exception e) {
            Log.e(TAG, e.getMessage());
        }
        return support;
    }

    private boolean recordingRemoveScheduledRecording(String uri) {
        try {
            JSONArray args = new JSONArray();
            args.put(uri);
            DtvkitGlueClient.getInstance().request("Recording.removeScheduledRecording", args);
            return true;
        } catch (Exception e) {
            Log.e(TAG, e.getMessage());
            return false;
        }
    }

    private JSONObject recordingGetDataSize(String recordingUri) {
        JSONObject response = null;
        try {
            JSONArray args = new JSONArray();
            args.put(recordingUri);
            response = DtvkitGlueClient.getInstance().request("Recording.getRecordingDataSize", args).getJSONObject("data");
        } catch (Exception e) {
            Log.e(TAG, e.getMessage());
        }
        return response;
    }

    private int getLabelResId(int devId) {
        switch (devId) {
            case HARDWARE_MAIN_DEVICE_ID:
                return R.string.TV;
            case HARDWARE_AIR_DEVICE_ID:
                return R.string.antenna;
            case HARDWARE_CABLE_DEVICE_ID:
                return R.string.cable;
            case HARDWARE_SATELLITE_DEVICE_ID:
                return R.string.satellite;
            case HARDWARE_ATV_DEVICE_ID:
                return R.string.atv;
            case HARDWARE_PIP_DEVICE_ID:
                return R.string.pip;
        }
        return R.string.TV;
    }

    private TvInputInfo buildTvInputInfo(TvInputHardwareInfo hardwareInfo, int tunerCount,
                                         boolean isPip, Bundle extras) {
        TvInputInfo result = null;
        try {
            boolean canRecord = true;
            if (isPip) {
                canRecord = false;
            }
            result = new TvInputInfo.Builder(getApplicationContext(), new ComponentName(getApplicationContext(), DtvkitTvInput.class))
                    .setTvInputHardwareInfo(hardwareInfo)
                    .setIcon(Icon.createWithResource(getApplicationContext(), R.drawable.live_tv_icon))
                    .setLabel(getLabelResId(hardwareInfo.getDeviceId()))
                    .setCanRecord(canRecord)
                    .setTunerCount(tunerCount)//will update it in code
                    .setExtras(extras)
                    .build();
        } catch (Exception e) {
            Log.d(TAG, "buildTvInputInfo Exception = " + e.getMessage());
        }
        return result;
    }

    @Override
    public TvInputInfo onHardwareAdded(TvInputHardwareInfo hardwareInfo) {
        int hwId = hardwareInfo.getDeviceId();
        int sourceList = SystemControlManager.getInstance()
                .getPropertyInt("persist.vendor.tv.dtv.source_info", 0);
        Log.d(TAG, "onHardwareAdded ," + "DeviceId :" + hwId + ", sourceList=" + sourceList);
        TvInputInfo tvInputInfo = null;
        Bundle extras = new Bundle();
        extras.putInt("hwId", hwId);
        switch (hwId) {
            case HARDWARE_MAIN_DEVICE_ID:
                if (sourceList == 0) {
                    mDefaultTvInputHardwareInfo = hardwareInfo;
                    tvInputInfo = buildTvInputInfo(hardwareInfo, 1, false, extras);
                    mDefaultTvInputInfo = tvInputInfo;
                }
                break;
            case HARDWARE_AIR_DEVICE_ID:
                if ((sourceList & 0x01) > 0) {
                    mAirTvInputHardwareInfo = hardwareInfo;
                    tvInputInfo = buildTvInputInfo(hardwareInfo, 1, false, extras);
                    mAirInputInfo = tvInputInfo;
                }
                break;
            case HARDWARE_CABLE_DEVICE_ID:
                if ((sourceList & 0x02) > 0) {
                    mCableTvInputHardwareInfo = hardwareInfo;
                    tvInputInfo = buildTvInputInfo(hardwareInfo, 1, false, extras);
                    mCableInputInfo = tvInputInfo;
                }
                break;
            case HARDWARE_SATELLITE_DEVICE_ID:
                if ((sourceList & 0x04) > 0) {
                    mSatelliteTvInputHardwareInfo = hardwareInfo;
                    tvInputInfo = buildTvInputInfo(hardwareInfo, 1, false, extras);
                    mSatelliteInputInfo = tvInputInfo;
                }
                break;
            case HARDWARE_ATV_DEVICE_ID:
                if ((sourceList & 0x08) > 0) {
                    mAtvTvInputHardwareInfo = hardwareInfo;
                    tvInputInfo = buildTvInputInfo(hardwareInfo, 1, false, extras);
                    mAtvInputInfo = tvInputInfo;
                }
                break;
            case HARDWARE_PIP_DEVICE_ID:
                if (mDefaultTvInputHardwareInfo == null) {
                    Log.d(TAG, "onHardwareAdded pip hardware need to copy main hardware info,"
                            + "but main is not ready");
                    return null;
                }
                if (shouldExposedPipTvInput()) {
                    mPipTvInputHardwareInfo = hardwareInfo;
                    tvInputInfo = buildTvInputInfo(hardwareInfo, 1, true, extras);
                    mPipTvInputInfo = tvInputInfo;
                    // always hide PipTvInputInfo as only one source is needed,
                    // app should filter the tvinput.
                    Set<String> hiddenIds =
                            TvInputInfo.TvInputSettings.getHiddenTvInputIds(getApplicationContext(), 0);
                    if (!hiddenIds.contains(mPipTvInputInfo.getId())) {
                        hiddenIds.add(mPipTvInputInfo.getId());
                        TvInputInfo.TvInputSettings.putHiddenTvInputs(getApplicationContext(), hiddenIds, 0);
                    }
                }
                break;
            default:
                break;
        }
        return tvInputInfo;
    }

    @Override
    public String onHardwareRemoved(TvInputHardwareInfo hardwareInfo) {
        Log.d(TAG, "onHardwareRemoved ," + "DeviceId :" + hardwareInfo.getDeviceId());
        String id = null;
        switch (hardwareInfo.getDeviceId()) {
            case HARDWARE_MAIN_DEVICE_ID:
                if (mDefaultTvInputInfo != null) {
                    id = mDefaultTvInputInfo.getId();
                    mDefaultTvInputInfo = null;
                    mDefaultTvInputHardwareInfo = null;
                }
                break;
            case HARDWARE_AIR_DEVICE_ID:
                if (mAirInputInfo != null) {
                    id = mAirInputInfo.getId();
                    mAirInputInfo = null;
                    mAirTvInputHardwareInfo = null;
                }
                break;
            case HARDWARE_CABLE_DEVICE_ID:
                if (mAirInputInfo != null) {
                    id = mCableInputInfo.getId();
                    mCableInputInfo = null;
                    mCableTvInputHardwareInfo = null;
                }
                break;
            case HARDWARE_SATELLITE_DEVICE_ID:
                if (mSatelliteInputInfo != null) {
                    id = mSatelliteInputInfo.getId();
                    mSatelliteInputInfo = null;
                    mSatelliteTvInputHardwareInfo = null;
                }
                break;
            case HARDWARE_ATV_DEVICE_ID:
                if (mAtvInputInfo != null) {
                    id = mAtvInputInfo.getId();
                    mAtvInputInfo = null;
                    mAtvTvInputHardwareInfo = null;
                }
                break;
            case HARDWARE_PIP_DEVICE_ID:
                if (mPipTvInputInfo != null) {
                    id = mPipTvInputInfo.getId();
                    mPipTvInputInfo = null;
                    mPipTvInputHardwareInfo = null;
                }
                break;
            default:
                break;
        }
        return id;
    }

/*
    private boolean getFeatureSupportTimeshifting() {
        return !PropSettingManager.getBoolean(PropSettingManager.TIMESHIFT_DISABLE, false);
    }

    private boolean getFeatureCasReady() {
        return PropSettingManager.getBoolean("vendor.tv.dtv.cas.ready", false);
    }

    private boolean getFeatureCompliance() {
        return PropSettingManager.getBoolean("vendor.tv.dtv.compliance", true)
                || getFeatureCasReady();
    }

    private boolean getFeatureDmxLimit() {
        return !PropSettingManager.getBoolean("vendor.tv.dtv.dmx.nolimit", true);
    }

    private boolean getFeatureSupportRecordAVServiceOnly() {
        return PropSettingManager.getBoolean("vendor.tv.dtv.dvr.rec_av_only", true);
    }

    private boolean getFeatureSupportPip() {
        return getFeatureSupportFullPipFccArchitecture() && PropSettingManager.getBoolean(PropSettingManager.ENABLE_PIP_SUPPORT, false);
    }

    private boolean getFeatureSupportFcc() {
        return getFeatureSupportFullPipFccArchitecture() && PropSettingManager.getBoolean(PropSettingManager.ENABLE_FCC_SUPPORT, false);
    }

    private boolean getFeatureSupportFullPipFccArchitecture() {
        return PropSettingManager.getBoolean(PropSettingManager.ENABLE_FULL_PIP_FCC_ARCHITECTURE, false);
    }

    private boolean getFeatureSupportFillSurface() {
        return PropSettingManager.getBoolean(PropSettingManager.ENABLE_FILL_SURFACE, false);
    }

    private boolean getFeatureSupportNewTvApp() {
        return isSdkAfterAndroidQ() && PropSettingManager.getBoolean(PropSettingManager.MATCH_NEW_TV_APP_ENABLE, true);
    }

    private boolean getFeatureSupportCaptioningManager() {
        return !getFeatureSupportNewTvApp() && PropSettingManager.getBoolean(PropSettingManager.CAPTIONING_MANAGER_ENABLE, true);
    }

    private boolean getFeatureSupportManualTimeshift() {
        return getFeatureSupportNewTvApp() || PropSettingManager.getBoolean(PropSettingManager.MANUAL_TIMESHIFT_ENABLE, false);
    }

    private boolean isSdkAfterAndroidQ() {
        return VERSION.SDK_INT > VERSION_CODES.P + 1;
    }
*/

    /*
     * ff000000 represent alpha = 0Xff, R = 0, G = 0, B = O
     */
/*
    private int getFeatureSupportFillSurfaceColor() {
        int result = -1;
        String colorStr = PropSettingManager.getString(PropSettingManager.ENABLE_FILL_SURFACE_COLOR, "0");
        try {
            result = (int) Long.parseLong(colorStr, 16);
        } catch (Exception e) {
            Log.d(TAG, "getFeatureSupportFillSurfaceColor Exception = " + e.getMessage());
        }
        return result;
    }
*/
    private int getNumRecordersLimit() {
        if (numRecorders > 0)
            return FeatureUtil.getFeatureDmxLimit() ? 1 : numRecorders;
        return numRecorders;
    }
/*
    private boolean getFeatureTimeshiftingPriorityHigh() {
        return PropSettingManager.getBoolean("vendor.tv.dtv.tf.priority_high", false);
    }

    public static boolean getFeatureSupportHbbTV() {
        boolean isSupport = PropSettingManager.getBoolean("vendor.tv.dtv.hbbtv.enable", false);
        Log.d(TAG, "getFeatureSupportHbbTV: " + isSupport);
        return isSupport;
    }

    public static boolean getSupportTvInterActiveViewFramework() {
        boolean isSupport = PropSettingManager.getBoolean("vendor.tv.dtv.hbbtv.support.tiaf", false);
        Log.d(TAG, "getSupportTvInterActiveViewFramework: " + isSupport);
        return isSupport;
     }
*/
    private Boolean shouldExposedPipTvInput() {
        if (!FeatureUtil.getFeatureSupportPip()) {
            return false;
        }
        if (!FeatureUtil.isSdkAfterAndroidQ()) {
            return false;
        }
        String value = PropSettingManager.getString("ro.vendor.build.fingerprint", "/");
        Log.d(TAG, "platform:" + value);
        String brand = value.split("/")[0];
        if (TextUtils.equals(brand, "Amlogic")) {
            return true;
        }
        return false;
    }

    private void writeSysFs(String path, String value) {
        if (null != mSystemControlManager)
            mSystemControlManager.writeSysFs(path, value);
    }

    private void userDataStatus(boolean status) {
        // AFD is not obtained through subtitleserver.
        // int subFlg = getSubtitleFlag();
        // if (subFlg >= SUBTITLE_CTL_HK_DVB_SUB) {
        //     if (status) {
        //         DtvkitGlueClient.getInstance().openUserData(); //for video afd
        //     } else {
        //         DtvkitGlueClient.getInstance().closeUserData(); //for video afd
        //     }
        // }
    }

    private void checkAndUpdateLcn() {
        Log.d(TAG, "checkAndUpdateLcn");
        if (mParameterManager == null) {
            mParameterManager = new ParameterManager(this, DtvkitGlueClient.getInstance());
        }
        JSONArray array = mParameterManager.getConflictLcn();
        if (mParameterManager.needConfirmLcnInformation(array)) {
            Log.d(TAG, "checkAndUpdateLcn elect all default lcn");
            //select default for all conflict items
            mParameterManager.dealRestLcnConflictAsDefault(array, 0);
        }
    }

    private void showToast(int stringRes) {
        Toast.makeText(DtvkitTvInput.this, stringRes, Toast.LENGTH_SHORT).show();
    }

    private void showToast(String str) {
        Toast.makeText(DtvkitTvInput.this, str, Toast.LENGTH_SHORT).show();
    }

    private void showTKGSUserMsgDialog(final Context context, String msg) {
        if (context == null) {
            Log.d(TAG, "showTuneUpdateTipDialog null context");
            return;
        }
        final AlertDialog.Builder builder = new AlertDialog.Builder(context);
        final AlertDialog alert = builder.create();
        final View dialogView = View.inflate(context, R.layout.confirm_search, null);
        final TextView title = dialogView.findViewById(R.id.dialog_title);
        final Button confirm = dialogView.findViewById(R.id.confirm);
        final Button cancel = dialogView.findViewById(R.id.cancel);
        confirm.setVisibility(View.GONE);
        cancel.setVisibility(View.GONE);
        new Handler().postDelayed(new Runnable() {
            @Override
            public void run() {
                alert.dismiss();
            }
        }, 30000);

        alert.setOnKeyListener(new DialogInterface.OnKeyListener() {
            @Override
            public boolean onKey(DialogInterface dialogInterface, int i, KeyEvent keyEvent) {
                alert.dismiss();
                return false;
            }
        });

        title.setText(msg);
        alert.getWindow().setType(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY);
        alert.setView(dialogView);
        alert.show();
        WindowManager.LayoutParams params = alert.getWindow().getAttributes();
        params.width = (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP,
                500, context.getResources().getDisplayMetrics());
        params.height = WindowManager.LayoutParams.WRAP_CONTENT;
        alert.getWindow().setAttributes(params);
        alert.getWindow().setBackgroundDrawableResource(R.drawable.dialog_background);
    }

    private void setDnsProp() {
        Network defaultNetwork;
        LinkProperties defLinkProperties = null;

        Log.d(TAG, "setDnsProp network change action");
        if (mConnectivityManager != null) {
            defaultNetwork = mConnectivityManager.getActiveNetwork();
            if (defaultNetwork != null) {
                defLinkProperties = mConnectivityManager.getLinkProperties(defaultNetwork);
            }
        }

        if (null != defLinkProperties) {
            Log.e(TAG, "setDnsProp dns size = " + defLinkProperties.getDnsServers().size());
            if (mSystemControlManager != null) {
                for (int i = 0; i < defLinkProperties.getDnsServers().size(); i++) {
                    String dnsPropName = "vendor.tv.dtv.net.dns" + (i + 1);
                    Log.e(TAG, "setDnsProp, dnsPropName = " + dnsPropName + ", dns = "
                            + defLinkProperties.getDnsServers().get(i).getHostAddress());
                    PropSettingManager.setProp(dnsPropName, defLinkProperties.getDnsServers().get(i).getHostAddress());
                }
            }
        }
    }
    private boolean checkEnableCC() {
        boolean enableCC = false;
        int subFlg = getSubtitleFlag();
        if (subFlg >= SUBTITLE_CTL_HK_DVB_SUB) {
            if ((subFlg & SUBTITLE_CTL_HK_CC) == SUBTITLE_CTL_HK_CC) {
                enableCC = true;
            }
        }
        return enableCC || DtvkitHelper.supportAtv();
    }
    public boolean isSubtitleCTL() {
       return getSubtitleFlag() >= SUBTITLE_CTL_HK_DVB_SUB;
    }

    private void setCIPlusServiceReady() {
        if (!"true".equals(PropSettingManager.getProp("vendor.tv.dtv.ciservice.ready"))) {
            PropSettingManager.setProp("vendor.tv.dtv.ciservice.ready", "true");
            Log.d(TAG, "CIPlusService initialize: set vendor.tv.dtv.ciservice.ready = true");
        }
    }

    /**************Ginga Interface for global****************/
    private void createGingaManager() {
        int dvbSource = getCurrentDvbSource();
        if (ParameterManager.SIGNAL_ISDBT != dvbSource) {
            Log.d(TAG, "don't create GingaManager, because not ISDB source");
            return;
        }
        if (null != mGingaManager) {
            return;
        }
        if (FeatureUtil.getFeatureSupportGinga()) {
            Log.d(TAG, "SupportGingaMethod : " + mSupportGingaMethod);
            if (NOT_SUPPORT_GINGA == mSupportGingaMethod) {
                gingaSupportMethod();//may be not init mSupportGingaMethod, so init again
            }
            if (SUPPORT_TIAS_GIGNA == mSupportGingaMethod) {
                TIASGingaSetting.getInstance().bindService();
            } else if (SUPPORT_TIS_GIGNA == mSupportGingaMethod) {
                mGingaManager = GingaManager.getInstance();
            } else {
                Log.e(TAG, "support ginga but not install ginga app");
            }
        }
    }

    private int gingaSupportMethod() {
        if (!FeatureUtil.getFeatureSupportGinga()) {
            return NOT_SUPPORT_GINGA;
        }
        PackageManager packageManager = getPackageManager();
        try {
            packageManager.getPackageInfo("com.mirakulo.astrotv.service", PackageManager.GET_ATTRIBUTIONS);
            mSupportGingaMethod = SUPPORT_TIS_GIGNA;
        } catch (Exception e) {
            Log.d(TAG, "gingaSupportMethod Exception : " + e);
        }
        try {
            packageManager.getPackageInfo("com.mirakulo.tias", PackageManager.GET_ATTRIBUTIONS);
            mSupportGingaMethod = SUPPORT_TIAS_GIGNA;
        } catch (Exception e) {
            Log.d(TAG, "gingaSupportMethod Exception : " + e);
        }
        Log.d(TAG, "SupportGingaMethod : " + mSupportGingaMethod);
        return mSupportGingaMethod;
    }

    GingaWrapper mGingaWrapper;
    private void testGingaSectionFilter() {
        mGingaWrapper = GingaWrapper.getInstance();
        if (null != mGingaWrapper) {
            mGingaWrapper.createSectionFilter(0, 0, 0, new GingaWrapper.SectionFilterCallback() {
                @Override
                public int newData(byte[] buffer) {
                    Log.d(TAG, "createSectionFilter");
                    dumpByte(buffer);
                    return 0;
                }

                @Override
                public void timeout() {
                }
            });
        }
    }

    private void testGingaTsFilter() {
        mGingaWrapper = GingaWrapper.getInstance();
        if (null != mGingaWrapper) {
            mGingaWrapper.createTSFilter(0, (byte[] buffer)->{
                Log.d(TAG, "testGingaTsFilter");
                dumpByte(buffer);
                return 0;
            });
        }
    }

    private void dumpByte(byte[] buffer) {
        if (null != buffer) {
            int size = buffer.length;
            Log.d(TAG, "dumpByte size : " + size);
            StringBuilder sb = new StringBuilder();
            for (int i = 0 ; i < size; i++) {
                sb.append(String.format(" %02x", buffer[i]));
            }
            Log.d(TAG, "dump : " + sb.toString());
        }
    }
/*
    private static class BroadcastInfoManagerHelp{
        //static Constructor<?> sConstructor;
        //static Method sRequest;
        //static Method sRemove;
        //static Method sReleaseResource;

        Object mBroadcastInfoManager = null;

        static {
            try {
                Class<?> BroadcastInfoManager = Class.forName("com.org.droidlogic.broadcastinfo.BroadcastInfoManager");
                sConstructor = BroadcastInfoManager.getDeclaredConstructor(Context.class, Tuner.class, TvInputService.Session.class);
                sRequest = BroadcastInfoManager.getDeclaredMethod("request", BroadcastInfoRequest.class);
                sRemove = BroadcastInfoManager.getDeclaredMethod("remove", BroadcastInfoRequest.class);
                sReleaseResource = BroadcastInfoManager.getDeclaredMethod("releaseResource");
            } catch (Exception e) {
                e.printStackTrace();
            }
        }

        BroadcastInfoManagerHelp(Context context, Tuner tuner, TvInputService.Session tvSession) {
            try {
                Class<?> BroadcastInfoManagerClass = Class.forName("com.org.droidlogic.broadcastinfo.BroadcastInfoManager");
                Constructor<?> constructor = BroadcastInfoManagerClass.getDeclaredConstructor(Context.class, Tuner.class, TvInputService.Session.class);
                mBroadcastInfoManager = constructor.newInstance(context, tuner, tvSession);
            } catch (Exception e) {
                e.printStackTrace();
            }
        }

        void request(BroadcastInfoRequest request) {
            try {
                if (null != mBroadcastInfoManager) {
                    Class<?> BroadcastInfoManagerClass = Class.forName("com.org.droidlogic.broadcastinfo.BroadcastInfoManager");
                    Method requestMethod = BroadcastInfoManagerClass.getDeclaredMethod("request", BroadcastInfoRequest.class);
                    requestMethod.invoke(mBroadcastInfoManager, request);
                } else {
                    Log.e(TAG, "BroadcastInfoManagerHelp request method error, not instance");
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        }

        void remove(BroadcastInfoRequest request) {
            try {
                if (null != mBroadcastInfoManager) {
                    Class<?> BroadcastInfoManagerClass = Class.forName("com.org.droidlogic.broadcastinfo.BroadcastInfoManager");
                    Method remove = BroadcastInfoManagerClass.getDeclaredMethod("remove", BroadcastInfoRequest.class);
                    remove.invoke(mBroadcastInfoManager, request);
                } else {
                    Log.e(TAG, "BroadcastInfoManagerHelp remove method error, not instance");
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        }

        void releaseResource() {
            try {
                if (null != mBroadcastInfoManager) {
                    Class<?> BroadcastInfoManagerClass = Class.forName("com.org.droidlogic.broadcastinfo.BroadcastInfoManager");
                    Method releaseResource = BroadcastInfoManagerClass.getDeclaredMethod("releaseResource");
                    releaseResource.invoke(mBroadcastInfoManager);
                } else {
                    Log.e(TAG, "BroadcastInfoManagerHelp releaseResource method error, not instance");
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }
*/

    private TvInputInfo getTvInputInfo() {
        int sourceList = SystemControlManager.getInstance()
                .getPropertyInt("persist.vendor.tv.dtv.source_info", 0);
        if (sourceList == 0) {
            return mDefaultTvInputInfo;
        } else {
            int dvbSource = getCurrentDvbSource();
            switch (dvbSource) {
                case ParameterManager.SIGNAL_QPSK:
                    return mSatelliteInputInfo;
                case ParameterManager.SIGNAL_COFDM:
                case ParameterManager.SIGNAL_ISDBT:
                case ParameterManager.SIGNAL_DTMB:
                case ParameterManager.SIGNAL_ATSC_T:
                    return mAirInputInfo;
                case ParameterManager.SIGNAL_QAM:
                case ParameterManager.SIGNAL_ATSC_C:
                    return mCableInputInfo;
                case ParameterManager.SIGNAL_ANALOG:
                    return mAtvInputInfo;
            }
        }
        return mDefaultTvInputInfo;
    }

    private int getHardwareId(@NonNull TvInputInfo tvInputInfo) {
        Bundle extras = tvInputInfo.getExtras();
        if (extras != null) {
            return extras.getInt("hwId");
        }
        return -1;
    }

    private TvInputHardwareInfo getHardwareInfo(@NonNull TvInputInfo tvInputInfo) {
        int hwId = getHardwareId(tvInputInfo);
        switch (hwId) {
            case HARDWARE_MAIN_DEVICE_ID:
                return mDefaultTvInputHardwareInfo;
            case HARDWARE_AIR_DEVICE_ID:
                return mAirTvInputHardwareInfo;
            case HARDWARE_CABLE_DEVICE_ID:
                return mCableTvInputHardwareInfo;
            case HARDWARE_SATELLITE_DEVICE_ID:
                return mSatelliteTvInputHardwareInfo;
            case HARDWARE_ATV_DEVICE_ID:
                return mAtvTvInputHardwareInfo;
            case HARDWARE_PIP_DEVICE_ID:
                return mPipTvInputHardwareInfo;
        }
        return mDefaultTvInputHardwareInfo;
    }

    private boolean doBackgroundTune(long channelId) {
        PowerManager powerManager = (PowerManager) getApplicationContext().getSystemService(Context.POWER_SERVICE);
        if (powerManager != null && powerManager.isInteractive()) {
            Log.w(TAG, "doBackgroundTune but screen is on, skip background tune");
            return false;
        }

        playerStop();
        synchronized (mLock) {
            Channel targetChannel = TvContractUtils.getChannel(mContentResolver, TvContract.buildChannelUri(channelId));
            if (targetChannel == null) {
                return false;
            }

            try {
                String dvbUri = targetChannel.getInternalProviderData().get("dvbUri").toString();
                JSONArray args = new JSONArray();
                args.put(0);
                args.put(dvbUri);
                args.put(false);
                args.put(true);
                args.put(0);
                args.put("");
                args.put("");
                args.put(false);
                args.put(119);
                args.put(true); //this indicate background tune
                Log.d(TAG, "player.play: " + dvbUri);
                JSONObject resp = DtvkitGlueClient.getInstance().request("Player.play", args);
                boolean ok = resp.optBoolean("data");
                if (ok) {
                    isBackgroundTuning = true;
                    return true;
                } else {
                    isBackgroundTuning = false;
                    return false;
                }
            } catch (Exception e) {
                Log.e(TAG, "doBackgroundTune = " + e.getMessage());
            }
            return false;
        }
    }

    private void stopBackgroundTune() {
        synchronized (mLock) {
            if (!isBackgroundTuning) {
                Log.w(TAG, "stopBackgroundTune but not in background tuning");
                return;
            }

            try {
                JSONArray args = new JSONArray();
                args.put(0);
                args.put(0);
                JSONObject resp = DtvkitGlueClient.getInstance().request("Player.stop", args);
                Log.d(TAG, "playerStop: " + resp);
                return;
            } catch (Exception e) {
                Log.e(TAG, "playerStop = " + e.getMessage());
            }
            isBackgroundTuning = false;
            return;
        }
    }
}

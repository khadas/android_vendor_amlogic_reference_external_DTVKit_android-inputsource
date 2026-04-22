package org.dtvkit.inputsource.caption;

import android.content.Context;
import android.media.tv.TvTrackInfo;
import android.os.Bundle;
import android.text.TextUtils;

import androidx.annotation.NonNull;

import com.droidlogic.app.DataProviderManager;
import com.droidlogic.dtvkit.inputsource.util.FeatureUtil;

import org.droidlogic.dtvkit.DtvkitGlueClient;
import org.droidlogic.dtvkit.DtvkitHelper;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import android.util.Log;

public class CaptionTool {
    private static final String TAG = "CaptionTool";
    private static CaptionTool mInstance;
    private Context mContext = null;

    private final static int SIG_FMT_NULL = 0;
    private final static int SIG_FMT_N_M = 0x601;
    private final static int SIG_FMT_N_443 = 0x602;
    private final static int SIG_FMT_PAL_M = 0x604;
    private final static int SIG_FMT_PAL_60 = 0x605;
    private final static int SIG_STATUS_STABLE = 4;
    public static final String ATV_CC_TRACK_INDEX = "atv_cc_index";
    public static final String DTV_CC_TRACK_INDEX = "dtv_cc_index";
    private static final String KEY_CC_WITH_MUTE_SWITCH = "cc_with_mute_switch";
    private int mSubtitleEnable = 1;
    private SubtitleStatusCallback mSubtitleStatusCb;

    public static CaptionTool getInstance() {
        if (mInstance == null)
            mInstance = new CaptionTool();
        return mInstance;
    }

    public void startInit(@NonNull Context context, SubtitleStatusCallback cb) {
        mContext = context;
        try {
            JSONObject o =
                    DtvkitGlueClient.getInstance().request("Dtv.getSubtitleDefaultStatus",
                            new JSONArray());
            if (o != null) {
                mSubtitleEnable = o.optInt("data", 1);
                Log.d(TAG, "subtitled default status:" + mSubtitleEnable);
            } else {
                Log.d(TAG, "captionTool init data:" + o);
            }
        } catch (Exception ignore) {}
        mSubtitleStatusCb = cb;
    }

    public synchronized int getSavedAtvCcChannel() {
        if (mContext == null) {
            return 0;
        }
        return DataProviderManager.getIntValue(mContext, ATV_CC_TRACK_INDEX, 0);
    }

    public synchronized int getSavedDtvCcChannel() {
        if (mContext == null) {
            return 0;
        }
        return DataProviderManager.getIntValue(mContext, DTV_CC_TRACK_INDEX, 0);
    }

    public String startAtvCC(int index) {
        String trackId = null;
        boolean ret = startCcInMw(index + 1);
        if (ret) {
            trackId = createAtvTrackId(index);
        }
        return trackId;
    }

    public void stopAtvCC() {
        stopCcInMw();
    }

    public List<TvTrackInfo> getAtvCcTracks() {
        List<TvTrackInfo> info = new ArrayList<>();
        if (FeatureUtil.isReferencePlusTv()
            && (DtvkitHelper.getDtvSystem() != DtvkitHelper.DTV_SYS_ATSC
                && DtvkitHelper.getDtvSystem() != DtvkitHelper.DTV_SYS_ISDB)) {
            return info;
        }
        int fmt = getAtvVideoFmt();
        if (fmt == SIG_FMT_N_M || fmt == SIG_FMT_N_443
                || fmt == SIG_FMT_PAL_M
                || fmt == SIG_FMT_PAL_60) {
            Bundle bundle = new Bundle();
            bundle.putBoolean("isAnalogTrack", true);
            for (int i = 0;i < 8; i ++) {
                String langPrefix = (i < 4) ? "CC" : "TX";
                int idSuffix = (i >= 4) ? (i - 4) : i;
                String id = createAtvTrackId(i);
                info.add(new TvTrackInfo.Builder(TvTrackInfo.TYPE_SUBTITLE,
                        id == null ? "" : id)
                        .setExtra(bundle)
                        .setLanguage(langPrefix + (idSuffix + 1))
                        .build());
            }
        }
        return info;
    }

    public void selectAtvCCTrack(final String trackId) {
        int ccIndex = getCcChannelIdFromTrack(trackId);
        if (ccIndex == -1) {
            stopAtvCC();
            if (!FeatureUtil.isReferencePlusTv()) {
                saveCcIndex(mContext, ccIndex, true);
            }
        } else {
            startAtvCC(ccIndex);
            saveCcIndex(mContext, ccIndex, true);
        }
    }

    private int getAtvVideoFmt() {
        int fmt = SIG_FMT_NULL;
        try {
            JSONObject o =
                    DtvkitGlueClient.getInstance().request("AtvPlayer.getCurSignalInfo",
                            new JSONArray());
            JSONObject data = o.optJSONObject("data");
            if (data != null) {
                int status = data.optInt("status");
                if (status == SIG_STATUS_STABLE) {
                    fmt = data.optInt("fmt");
                }
            }
        } catch (Exception ignore) {}
        return fmt;
    }

    private boolean startCcInMw(int channel) {
        boolean ret = false;
        try {
            JSONArray args = new JSONArray();
            args.put(channel);
            JSONObject o =
                    DtvkitGlueClient.getInstance().request("AtvPlayer.startCC", args);
            ret = o.optBoolean("data");
        } catch (Exception ignore) {}
        return ret;
    }

    private void stopCcInMw() {
        try {
            DtvkitGlueClient.getInstance().request("AtvPlayer.stopCC", new JSONArray());
        } catch (Exception ignore) {}
    }

    public void saveCcIndex(@NonNull Context context, int channel, boolean isAtv) {
        DataProviderManager.putIntValue(
                context, isAtv ? ATV_CC_TRACK_INDEX : DTV_CC_TRACK_INDEX, channel);
    }

    private String createAtvTrackId(int idx) {
        if (idx == -1)
            return null;
        return String.format(Locale.getDefault(),"id=%d&type=5&teletext=0&flag=none", idx);
    }

    private int getCcChannelIdFromTrack(String trackId) {
        try {
            if (TextUtils.isEmpty(trackId)) {
                return -1;
            }
            String[] t = trackId.split("&");
            if (t.length > 0) {
                String id = t[0].replace("id=", "");
                return Integer.parseInt(id);
            }
        } catch (Exception ignore) {}
        return -1;
    }

    public void setSubtitleDefaultStatus(int enable) {
        Log.d(TAG, "set subtitle default status enable :" + enable);
        if (mSubtitleEnable != enable) {
            mSubtitleEnable = enable;
            try {
                JSONArray args = new JSONArray();
                args.put(enable);
                DtvkitGlueClient.getInstance().request("Dtv.setSubtitleDefaultStatus", args);
            } catch (Exception ignore) {}
            if (mSubtitleStatusCb != null)
                mSubtitleStatusCb.subtitleStatusChanged(enable);
        }
    }

    public int getSubtitleDefaultStatus() {
        return mSubtitleEnable;
    }

    public interface SubtitleStatusCallback {
        void subtitleStatusChanged(int enable);
    }

}

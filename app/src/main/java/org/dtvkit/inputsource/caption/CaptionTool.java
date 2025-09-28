package org.dtvkit.inputsource.caption;

import android.content.Context;
import android.media.tv.TvTrackInfo;
import android.text.TextUtils;

import androidx.annotation.NonNull;

import com.droidlogic.app.DataProviderManager;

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
    private int mAtvCcIndex = -1;
    private int mDtvCcIndex = -1;
    private final static int SIG_FMT_NULL = 0;
    private final static int SIG_FMT_N_M = 0x601;
    private final static int SIG_FMT_N_443 = 0x602;
    private final static int SIG_FMT_PAL_M = 0x604;
    private final static int SIG_FMT_PAL_60 = 0x605;
    private final static int SIG_STATUS_STABLE = 4;
    private static final String ATV_CC_TRACK_INDEX = "atv_cc_index";
    private static final String DTV_CC_TRACK_INDEX = "dtv_cc_index";
    private int mSubtitleEnable;
    private SubtitleStatusCallback mSubtitleStatusCb;

    public static CaptionTool getInstance() {
        if (mInstance == null)
            mInstance = new CaptionTool();
        return mInstance;
    }

    public void startInit(@NonNull Context context, SubtitleStatusCallback cb) {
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
        getSavedCcIndexAsync(context);
        mSubtitleStatusCb = cb;
    }

    public synchronized int getSavedAtvCcChannel() {
        return mAtvCcIndex;
    }

    public synchronized int getSavedDtvCcChannel() {
        return mDtvCcIndex;
    }

    public String startAtvCC(@NonNull Context context, int index) {
        String trackId = null;
        boolean ret = startCcInMw(index + 1);
        if (ret) {
            if (mAtvCcIndex != index) {
                saveCcIndexAsync(context, index, true);
                mAtvCcIndex = index;
            }
            trackId = createAtvTrackId(index);
        }
        return trackId;
    }

    public void stopAtvCC() {
        stopCcInMw();
    }

    public List<TvTrackInfo> getAtvCcTracks() {
        List<TvTrackInfo> info = new ArrayList<>();
        int fmt = getAtvVideoFmt();
        if (fmt == SIG_FMT_N_M || fmt == SIG_FMT_N_443
                || fmt == SIG_FMT_PAL_M
                || fmt == SIG_FMT_PAL_60) {
            for (int i = 0;i < 8; i ++) {
                String langPrefix = (i < 4) ? "CC" : "TX";
                int idSuffix = (i >= 4) ? (i - 4) : i;
                String id = createAtvTrackId(i);
                info.add(new TvTrackInfo.Builder(TvTrackInfo.TYPE_SUBTITLE,
                        id == null ? "" : id)
                        .setLanguage(langPrefix + (idSuffix + 1))
                        .build());
            }
        }
        return info;
    }

    public void selectAtvCCTrack(@NonNull Context context, final String trackId) {
        int ccIndex = getCcChannelIdFromTrack(trackId);
        if (ccIndex == -1) {
            stopAtvCC();
            saveCcIndexAsync(context, ccIndex, true);
            mAtvCcIndex = ccIndex;
        } else {
            startAtvCC(context, ccIndex);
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

    private void getSavedCcIndexAsync(@NonNull Context context) {
        new Thread(() -> {
            int defaultIndex = -1;
            if (DtvkitHelper.getDtvSystem() == DtvkitHelper.DTV_SYS_ATSC) {
                defaultIndex = 0;
            }
            int atvIndex = DataProviderManager.getIntValue(context, ATV_CC_TRACK_INDEX, defaultIndex);
            int dtvIndex = DataProviderManager.getIntValue(context, DTV_CC_TRACK_INDEX, defaultIndex);
            synchronized (this) {
                mAtvCcIndex = atvIndex;
                mDtvCcIndex = dtvIndex;
            }
        }).start();
    }

    public void saveCcIndex(@NonNull Context context, int channel, boolean isAtv) {
        if (isAtv) {
            mAtvCcIndex = channel;
        } else {
            mDtvCcIndex = channel;
        }
        saveCcIndexAsync(context, channel, isAtv);
    }

    private void saveCcIndexAsync(@NonNull Context context, int channel, boolean isAtv) {
        new Thread(() -> DataProviderManager.putIntValue(
                context, isAtv ? ATV_CC_TRACK_INDEX : DTV_CC_TRACK_INDEX, channel)).start();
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

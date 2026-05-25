package com.droidlogic.dtvkit.inputsource;

import android.content.SharedPreferences;
import android.media.tv.TvContentRating;
import android.media.tv.TvContract;
import android.net.Uri;
import android.preference.PreferenceManager;
import android.text.TextUtils;
import android.util.ArrayMap;
import android.util.Log;

import androidx.annotation.NonNull;

import com.droidlogic.app.SystemControlManager;
import com.droidlogic.dtvkit.companionlibrary.EpgSyncJobService;
import com.droidlogic.dtvkit.companionlibrary.model.Channel;
import com.droidlogic.dtvkit.companionlibrary.model.EventPeriod;
import com.droidlogic.dtvkit.companionlibrary.model.InternalProviderData;
import com.droidlogic.dtvkit.companionlibrary.model.Program;
import com.droidlogic.dtvkit.companionlibrary.utils.TvContractUtils;
import com.droidlogic.dtvkit.inputsource.parental.ContentRatingsParser;
import com.droidlogic.dtvkit.inputsource.parental.Rrt5DataBaseManager;
import com.droidlogic.dtvkit.inputsource.parental.RrtEvent;
import com.droidlogic.dtvkit.inputsource.util.FeatureUtil;
import com.droidlogic.fragment.ParameterManager;
import com.droidlogic.settings.PropSettingManager;

import org.droidlogic.dtvkit.DtvkitGlueClient;
import org.dtvkit.inputsource.parental.ContentRatingAtscManager;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

public class DtvkitEpgSync extends EpgSyncJobService {
    private static final String TAG = "EpgSyncJobService";
    private static final Object mLock = new Object();
    private static JSONArray mDTvServices = null;
    private static JSONArray mATvServices = null;

    public static final int SIGNAL_QPSK = 1; // digital satellite
    public static final int SIGNAL_COFDM = 2; // digital terrestrial
    public static final int SIGNAL_QAM = 4; // digital cable
    public static final int SIGNAL_ISDBT = 5;
    public static final int SIGNAL_DTMB  = 6;
    public static final int SIGNAL_ANALOG = 8;
    public static final int SIGNAL_ATSC_T = 16;
    public static final int SIGNAL_ATSC_C = 64;

    private String mCurrentCountryName;
    ArrayMap<Integer, String> mChIdMap = new ArrayMap<>();
    com.droidlogic.dtvkit.inputsource.DataManager mDataManager;
    private Rrt5DataBaseManager mRrt5DataBaseManager = null;
    /* called after channel search */
    public static JSONArray getServicesList() throws Exception {
        return getDvbServicesList("cur", "all");
    }

    private static JSONArray getDvbServicesList(String signal_type, String tv_type) throws Exception {
        JSONArray param;
        JSONArray services = new JSONArray();
        int index = 0;
        final int maxTransChannelsSize = 512;
        while (true) {
            param = new JSONArray();
            param.put(signal_type); // signal_type
            param.put(tv_type); // tv_radio type
            param.put(index);
            param.put(maxTransChannelsSize);
            JSONObject obj = DtvkitGlueClient.getInstance().request("Dvb.getListOfServicesByIndex", param);
            JSONArray tmpServices = obj.optJSONArray("data");
            if (tmpServices == null) {
                break;
            } else {
                for (int i = 0; i < tmpServices.length(); i++) {
                    services.put(tmpServices.get(i));
                }
                index += tmpServices.length();
                if (tmpServices.length() < maxTransChannelsSize) {
                    break;
                }
            }
        }
        return services;
    }

    public static JSONArray getAtvServicesList() throws Exception {
        JSONArray param;
        JSONArray services = new JSONArray();
        int index = 0;
        final int maxTransChannelsSize = 512;
        while (true) {
            param = new JSONArray();
            param.put(index);
            param.put(maxTransChannelsSize);
            JSONObject obj = DtvkitGlueClient.getInstance().request("Atv.getListOfServicesByIndex", param);
            JSONArray tmpServices = obj.optJSONArray("data");
            if (tmpServices == null) {
                break;
            } else {
                for (int i = 0; i < tmpServices.length(); i++) {
                    services.put(tmpServices.get(i));
                }
                index += tmpServices.length();
                if (tmpServices.length() < maxTransChannelsSize) {
                    break;
                }
            }
        }
        Log.i(TAG, "Get Atv channels : " + services.length());
        return services;
    }

    public static JSONArray getAtscServicesList(String signal_type, String tv_type) throws Exception {
        JSONArray param;
        JSONArray services = new JSONArray();
        int index = 0;
        final int maxTransChannelsSize = 512;
        while (true) {
            param = new JSONArray();
            param.put(signal_type); // signal_type
            param.put(tv_type); // tv_radio type
            param.put(index);
            param.put(maxTransChannelsSize);
            JSONObject obj = DtvkitGlueClient.getInstance().request("Dvb.getListOfServicesByIndex", param);
            JSONArray tmpServices = obj.optJSONArray("data");
            if (tmpServices == null) {
                break;
            } else {
                for (int i = 0; i < tmpServices.length(); i++) {
                    services.put(tmpServices.get(i));
                }
                index += tmpServices.length();
                if (tmpServices.length() < maxTransChannelsSize) {
                    break;
                }
            }
        }
        Log.i(TAG, "Get ATSC channels : " + services.length());
        return services;
    }

    public static void setServicesToSync(JSONArray services) {
        synchronized (mLock) {
            mDTvServices = services;
        }
    }

    public static void setATvServicesToSync(JSONArray services) {
        synchronized (mLock) {
            mATvServices = services;
        }
    }

    @Override
    public List<Channel> getChannels(boolean syncCurrent) {
        if (syncCurrent && TextUtils.isEmpty(getChannelTypeFilter())) {
            setChannelTypeFilter(TvContractUtils.dvbSourceToChannelTypeString(getCurrentDvbSource()));
        }
        int dvbSource = TvContractUtils.dvbSourceToInt(getChannelTypeFilter());
        if (dvbSource != SIGNAL_ANALOG) {
            int countryCode = ParameterManager.getCurrentCountryCode();
            mCurrentCountryName = ParameterManager.getIso3NameByCountryCode(countryCode);
            JSONArray refChTable = null;
            if (TvContractUtils.dvbSourceToInt(getChannelTypeFilter()) == SIGNAL_COFDM) {
                if (mDataManager == null) {
                    mDataManager = new com.droidlogic.dtvkit.inputsource.DataManager(this);
                }
                boolean isDvbt2 = mDataManager.getIntParameters(com.droidlogic.dtvkit.inputsource.DataManager.KEY_DVBT_TYPE) == 1;
                refChTable = ParameterManager.getRfChannelTable(countryCode, ParameterManager.DTV_TYPE_DVBT, isDvbt2);
            } else if (TvContractUtils.dvbSourceToInt(getChannelTypeFilter()) == SIGNAL_QAM) {
                refChTable = ParameterManager.getRfChannelTable(countryCode, ParameterManager.DTV_TYPE_DVBC, false);
            }
            // save CH_ID.
            mChIdMap.clear();
            if (refChTable != null) {
                for (int i = 0; i < refChTable.length(); i++) {
                    JSONObject item = (JSONObject) refChTable.opt(i);
                    if (item == null) {
                        continue;
                    }
                    int freq = item.optInt("freq", 0);
                    String chId = item.optString("name", "");
                    mChIdMap.put(freq, chId);
                }
            }
        }
        List<Channel> channels;
        if (dvbSource == SIGNAL_ATSC_T || dvbSource == SIGNAL_ATSC_C) {
            channels = new ArrayList<>(getAtscChannels(syncCurrent));
        } else if (dvbSource == SIGNAL_ANALOG) {
            channels = new ArrayList<>();
        } else {
            channels = new ArrayList<>(getDvbChannels(syncCurrent));
        }
        channels.addAll(getAtvChannels(dvbSource));

        return channels;
    }

    private void parseUserConfig(JSONObject service, InternalProviderData data)
            throws JSONException {
        String userConfig = service.optString("user_config");
        if (!TextUtils.isEmpty(userConfig)) {
            try {
                Log.i(TAG, "parseUserConfig userConfig : " + userConfig + " for " + service.optString("name"));
                JSONObject configObj = new JSONObject(userConfig);
                if (configObj.has(Channel.KEY_SET_SKIPPED)) {
                    data.put(Channel.KEY_SET_SKIPPED, configObj.optBoolean(Channel.KEY_SET_SKIPPED));
                    data.put(Channel.KEY_SET_HIDDEN, configObj.optBoolean(Channel.KEY_SET_SKIPPED) ? "1" : "0");
                }
                if (configObj.has(Channel.KEY_SET_FAV_GROUPS)) {
                    data.put(Channel.KEY_SET_FAV_GROUPS, configObj.optInt(Channel.KEY_SET_FAV_GROUPS));
                }
                if (configObj.has(Channel.KEY_SET_DELETE)) {
                    data.put(Channel.KEY_SET_DELETE, configObj.optBoolean(Channel.KEY_SET_DELETE));
                }
                if (configObj.has(Channel.KEY_SET_LOCKED)) {
                    data.put(Channel.KEY_SET_LOCKED, configObj.optBoolean(Channel.KEY_SET_LOCKED));
                }
            } catch (JSONException e) {
                Log.e(TAG, "parseUserConfig Exception = " + e.getMessage());
            }
        }
    }

    private List<Channel> getAtvChannels(int source) {
        List<Channel> channels = new ArrayList<>();
        Log.i(TAG, "Get atvChannels for db sync");
        try {
            JSONObject serviceNumberObj = DtvkitGlueClient.getInstance().request("Atv.getNumberOfServices", new JSONArray());
            int channelNumber = serviceNumberObj.optInt("data", 0);
            Log.i(TAG, "Total " + channelNumber + " atv channels to sync");
            if (channelNumber <= 0) {
                return channels;
            }
            JSONArray services = new JSONArray();
            synchronized (mLock) {
                if (mATvServices != null && channelNumber == mATvServices.length()) {
                    for (int i = 0; i < channelNumber; i++) {
                        services.put(mATvServices.get(i));
                    }
                }
                mATvServices = null;
            }
            if (services.length() == 0) {
                services = getAtvServicesList();
            }
            HashSet<String> lockedSet = getLockedChannels(true);
            MessageDigest messageDigest = getMd5Sum();
            for (int i = 0; i < services.length(); i++) {
                JSONObject service = services.getJSONObject(i);
                String ATVName = service.optString("Name");
                int ATVDisplayNumber = service.optInt("Lcn");
                int vstd = service.getInt("VStd");

                InternalProviderData data = new InternalProviderData("ATV");
                data.put("vfmt", service.getInt("VFmt"));
                data.put("frequency", service.getInt("Freq"));
                data.put("video_std", service.getInt("VStd"));
                data.put("audio_std", service.getInt("AStd"));
                data.put("is_auto_std", service.optInt("isAutoStd"));
                data.put("fine_tune", 0);
                data.put("audio_compensation", 0);
                data.put("is_favourite", 0);
                data.put("multi_name", ATVName);
                JSONObject feMap = new JSONObject();
                feMap.put("vtd", service.getInt("VStd"));
                feMap.put("atd", service.getInt("AStd"));
                feMap.put("vfmt", service.getInt("VFmt"));
                feMap.put("freq", service.getInt("Freq"));
                data.put("unikey", service.getInt("Unikey"));
                parseUserConfig(service, data);
                feMap.put("mode", 0);
                feMap.put("soundsys", -1);
                data.put("fe", feMap.toString());
                data.put("majorNum", service.getInt("Lcn"));
                data.put("minorNum", 0);
                data.put("srcId", -1);
                data.put("access", 0);
                data.put("hidden", false);
                data.put("hideGuide", 0);
                data.put("audio_pids", null);
                data.put("AUDIO_FORMATS", null);
                data.put("audio_exts", null);
                data.put("audio_langs", null);
                data.put("audio_track_index", 0);
                data.put("audio_out_mode", -1);
                data.put("audio_channel", 0);
                data.put("subt_types", 0);
                data.put("subt_pids", null);
                data.put("subt_stypes", null);
                data.put("subt_id1s", null);
                data.put("subt_id2s", null);
                data.put("subt_langs", null);
                data.put("subt_track_index", -1);
                data.put("content_ratings", "");
                if (ATVName.isEmpty()) {
                    ATVName = "Analog" + ATVDisplayNumber;
                } else {
                    ATVName = "Analog" + ATVName;
                }
                data.put(Channel.KEY_RAW_DISPLAYNAME, ATVName);
                String displayNumber = ATVDisplayNumber + "";
                int intType = service.getInt("SigType");
                if (source == SIGNAL_ISDBT) {
                    displayNumber = ATVDisplayNumber + "." + 0;
                    data.put("signal_type", intType == 0 ? TvContract.Channels.TYPE_ATSC_T :TvContract.Channels.TYPE_ATSC_C);
                    intType += 6;
                } else if (source == SIGNAL_ATSC_T || source == SIGNAL_ATSC_C) {
                    displayNumber = ATVDisplayNumber + "-" + 0;
                    data.put("signal_type", intType == 0 ? TvContract.Channels.TYPE_ATSC_T :TvContract.Channels.TYPE_ATSC_C);
                } else {
                    data.put("signal_type", TvContract.Channels.TYPE_PAL);
                    intType = 10;
                }
                data.put(Channel.KEY_RAW_DISPLAYNUMBER, displayNumber);
                if (messageDigest != null) {
                    putMd5ToInternalProviderData(messageDigest, data, service.toString());
                }
                int blocked = service.optBoolean("Block") ? 1: 0;
                if (!service.optBoolean("blocked") && lockedSet.contains(String.valueOf(service.getInt("Freq") / 1000))) {
                    blocked = 1;
                    JSONArray args = new JSONArray();
                    try
                    {
                        args.put(service.getInt("Unikey"));
                        args.put(true);
                        DtvkitGlueClient.getInstance().request("AtvPlayer.setChannelControlOn", args);
                    } catch (Exception e) {
                    }
                }

                Channel.Builder channel = new Channel.Builder()
                        .setDisplayName(ATVName)
                        .setType(TvContractUtils.videoStdToType(vstd))
                        .setDisplayNumber(displayNumber)
                        .setServiceType(TvContract.Channels.SERVICE_TYPE_AUDIO_VIDEO)
                        .setBrowsable(true)
                        .setSearchable(true)
                        .setOriginalNetworkId(0)
                        .setTransportStreamId(0)
                        .setServiceId(0)
                        .setInternalProviderData(data)
                        .setLocked(blocked)
                        .setChannelAntennaType(intType);
                channels.add(channel.build());
            }
        } catch (Exception e) {
            Log.e(TAG, "allowed getAtvChannels Exception = " + e.getMessage());
        }
        return channels;
    }

    private HashSet<String> getLockedChannels(boolean isATv) {
        SharedPreferences sp = PreferenceManager.getDefaultSharedPreferences(this);
        String sp_name;
        if (isATv) {
            sp_name = "cltv_atv_locked_channel";
        } else {
            sp_name = "cltv_dtv_locked_channel";
        }
        String lockedChannels = sp.getString(sp_name, "");
        String[] lockedChannelsList = lockedChannels.split(",");
        return new HashSet<>(Arrays.asList(lockedChannelsList));
    }

    public List<Channel> getDvbChannels(boolean syncCurrent) {
        HashSet<String> lockedSet = getLockedChannels(false);
        List<Channel> channels = new ArrayList<>();
        Log.i(TAG, "Get channels for epg sync, current: " + syncCurrent);

        try {
            JSONArray param = new JSONArray();
            param.put(false);
            param.put(syncCurrent ? "cur" : "all"); // signal_type
            param.put("all"); // tv/radio all
            JSONObject serviceNumberObj = DtvkitGlueClient.getInstance().request("Dvb.getNumberOfServices", param);
            int channelNumber = serviceNumberObj.optInt("data", 0);
            Log.i(TAG, "Total " + channelNumber + " Dtv channels to sync");
            if (channelNumber <= 0) {
                List<Channel> ipChannelList = getIpChannel();
                if ((null != ipChannelList) && (!ipChannelList.isEmpty())) {
                    channels.addAll(ipChannelList);
                }
                return channels;
            }
            JSONArray services = new JSONArray();
            synchronized (mLock) {
                if (mDTvServices != null && channelNumber == mDTvServices.length()) {
                    for (int i = 0; i < channelNumber; i++) {
                        services.put(mDTvServices.get(i));
                    }
                }
                mDTvServices = null;
            }
            if (services.length() == 0) {
                services = getDvbServicesList(syncCurrent ? "cur" : "all", "all");
            }
            int dvbSource = TvContractUtils.dvbSourceToInt(getChannelTypeFilter());
            Log.i(TAG, "Finally getChannels size=" + services.length());
            boolean ciTest = PropSettingManager.getBoolean(PropSettingManager.CI_PROFILE_ADD_TEST, false);
            MessageDigest messageDigest = getMd5Sum();
            for (int i = 0; i < services.length(); i++) {
                JSONObject service = services.getJSONObject(i);
                String uri = service.getString("uri");
                int freq = service.getInt("freq");
                InternalProviderData data = new InternalProviderData();
                data.put("dvbUri", uri);
                data.put("hidden", service.getBoolean("hidden"));
                data.put("network_id", service.getInt("network_id"));
                data.put("frequency", freq);
                if (!mChIdMap.isEmpty() && mChIdMap.containsKey(freq)) {
                    data.put("ch_id", mChIdMap.get(freq));
                }
                JSONObject satellite = new JSONObject();
                satellite.put("satellite_info_name", service.getString("sate_name"));
                data.put("satellite_info", satellite.toString());
                JSONObject transponder = new JSONObject();
                String transponderDisplay = service.getString("transponder");
                transponder.put("transponder_info_display_name", transponderDisplay);
                String[] splitTransponder = transponderDisplay.split("/");
                if (splitTransponder.length == 3) {
                    transponder.put("transponder_info_satellite_name", service.getString("sate_name"));
                    transponder.put("transponder_info_frequency", splitTransponder[0]);
                    transponder.put("transponder_info_polarity", splitTransponder[1]);
                    transponder.put("transponder_info_symbol", splitTransponder[2]);
                }
                data.put("transponder_info", transponder.toString());
                data.put("video_pid", service.getInt("video_pid"));
                data.put("video_codec", service.getString("video_codec"));
                data.put(Channel.KEY_IS_DATA_SERVICE, service.getBoolean("is_data"));
                data.put(Channel.KEY_CHANNEL_SIGNAL_TYPE, service.getString("sig_name"));
                data.put("scrambled", service.optBoolean("scrambled")?1:0);//to match with droidlogic_tv.jar
                data.put("is_hdtv", service.optBoolean("is_hdtv")?1:0);
                data.put("modulation", parseModulationInt(service.optString("mod")));
                data.put("fec", service.optString("fec"));
                data.put("guard_interval", service.optString("guard_interval"));
                data.put("code_rate", service.optString("code_rate"));
                parseUserConfig(service, data);
                if (ciTest && (i % 4 != 0)) {
                    int countFlag = i % 4;
                    data.put("ci_number", countFlag);
                    data.put("profile_name", "profile_name" + countFlag);
                    data.put("slot_id", "slot_id" + countFlag);
                    data.put("tune_quietly", 0);
                    if (countFlag == 1) {
                        if (i < 4) {
                            data.put("is_virtual_channel", true);
                        } else {
                            data.put("is_virtual_channel", false);
                        }
                        data.put("profile_selectable", "true");
                        data.put("service_type_label", "op test");
                    } else if (countFlag == 2) {
                        data.put("profile_ver", "v1");
                        if (i < 4) {
                            data.put("profile_selectable", "true");
                        } else {
                            data.put("profile_selectable", "false");
                        }
                    } else if (countFlag == 3) {
                        data.put("profile_ver", "v2");
                        if (i < 4) {
                            data.put("profile_selectable", "true");
                        } else {
                            data.put("profile_selectable", "false");
                        }
                    }
                } else {
                    tryToPutStringToInternalProviderData(data, "ci_number", service, "ci_number");
                    tryToPutStringToInternalProviderData(data, "profile_name", service, "profile_name");
                    tryToPutStringToInternalProviderData(data, "profile_selectable", service, "profile_selectable");
                    tryToPutStringToInternalProviderData(data, "slot_id", service, "slot_id");
                    tryToPutIntToInternalProviderData(data, "tune_quietly", service, "tune_quietly");
                    tryToPutStringToInternalProviderData(data, "profile_ver", service, "profile_ver");
                    tryToPutBooleanToInternalProviderData(data, "is_virtual_channel", service, "is_virtual_channel");
                    tryToPutStringToInternalProviderData(data, "service_type_label", service, "service_type_label");
                }
//                if (service.has("raw_name")) {
//                    data.put(Channel.KEY_RAW_DISPLAYNAME, service.getString("raw_name"));
//                }
                if (service.has("name")) {
                    data.put(Channel.KEY_RAW_DISPLAYNAME, service.getString("name"));
                }
                if (service.has("category_id")) {
                    data.put("category_id", service.optJSONArray("category_id"));
                }
                if (service.has("operator")) {
                    data.put("operator", service.getInt("operator"));
                }
                if (messageDigest != null) {
                    service.remove("new_service"); // it influences checksum
                    putMd5ToInternalProviderData(messageDigest, data, service.toString());
                }
                String signal_type = service.optString("sig_name", TvContract.Channels.TYPE_OTHER);
                String channelType = TvContractUtils.searchSignalTypeToChannelType(signal_type);
                String displayNumber;
                if (SIGNAL_ISDBT == dvbSource) {
                    displayNumber = formatISdbNumber(service.getInt("lcn"));
                } else {
                    displayNumber = String.valueOf(service.getInt("lcn"));
                }

                String majorChannelLcn = String.valueOf(service.optInt("major_channel_lcn", -1));

                if (majorChannelLcn == null || majorChannelLcn.equals("-1") || majorChannelLcn.isEmpty()) {
                    majorChannelLcn = displayNumber;
                    Log.i(TAG, "Using display number as major channel LCN: " + displayNumber);
                } else {
                    Log.i(TAG, "Using major channel LCN from DTVKit: " + majorChannelLcn);
                    Log.i(TAG, "Using displayNumber as RAW_DISPLAYNUMBER channel LCN: " + displayNumber);
                }

                data.put(Channel.KEY_RAW_DISPLAYNUMBER, majorChannelLcn);
                String shortName = service.optString("short_name");
                data.put("short_name", shortName);
                data.put(Channel.KEY_RAW_DISPLAYNUMBER, displayNumber);
                int networkId = Integer.parseInt(uri.substring(6, 10), 16);
                int tsId = Integer.parseInt(uri.substring(11, 15), 16);
                int serviceId = Integer.parseInt(uri.substring(16, 20), 16);
                int blocked = service.optBoolean("blocked")?1:0;
                if (!service.optBoolean("blocked")
                        && lockedSet.contains(networkId + "_" + tsId + "_" + serviceId)) {
                    blocked = 1;
                    JSONArray args = new JSONArray();
                    try
                    {
                        args.put(uri);
                        args.put(true);
                        DtvkitGlueClient.getInstance().request("Dvb.setServiceBlocked", args);
                    } catch (Exception e) {
                    }
                }
                Channel channel = new Channel.Builder()
                        .setDisplayName(service.getString("name"))
                        .setType(channelType)
                        .setBrowsable(!service.getBoolean("hidden"))
                        .setSearchable(data.getBoolean("profile_selectable"))
                        .setDisplayNumber(displayNumber)
                        .setServiceType(service.getBoolean("is_data") ? TvContract.Channels.SERVICE_TYPE_OTHER : (service.getBoolean("radio") ? TvContract.Channels.SERVICE_TYPE_AUDIO :
                                TvContract.Channels.SERVICE_TYPE_AUDIO_VIDEO))
                        .setOriginalNetworkId(networkId)
                        .setTransportStreamId(tsId)
                        .setServiceId(serviceId)
                        .setInternalProviderData(data)
                        .setLocked(blocked)
                        .build();
                channels.add(channel);
            }
            if (!channels.isEmpty()) {
                int numberToLog = Math.min(channels.size(), 30);
                Log.d(TAG, "-----> DEBUG Last " + numberToLog + " Channels <-----");
                for (int i = Math.max(channels.size() - 30, 0); i < channels.size(); i++) {
                    Log.d(TAG, "** " + channels.get(i).getDisplayNumber()
                            + " " + channels.get(i).getDisplayName()
                            + ", " + channels.get(i).getServiceType());
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "getChannels Exception = " + e.getMessage());
            throw new UnsupportedOperationException("getChannels Failed");
        }

        List<Channel> ipChannelList = getIpChannel();
        if ((null != ipChannelList) && (!ipChannelList.isEmpty())) {
            channels.addAll(ipChannelList);
        }
        return channels;
    }

    public List<Channel> getAtscChannels(boolean syncCurrent) {
        List<Channel> channels = new ArrayList<>();
        Log.i(TAG, "Get atsc channels for epg sync, current: " + syncCurrent);

        try {
            JSONArray services = new JSONArray();
            synchronized (mLock) {
                if (mDTvServices != null && mDTvServices.length() > 0) {
                    for (int i = 0; i < mDTvServices.length(); i++) {
                        services.put(mDTvServices.get(i));
                    }
                }
                mDTvServices = null;
            }
            if (services.length() == 0) {
                services = getAtscServicesList(syncCurrent ? "cur" : "all", "all");
            }
            Log.i(TAG, "Finally getChannels size=" + services.length());
            MessageDigest messageDigest = getMd5Sum();
            for (int i = 0; i < services.length(); i++) {
                JSONObject service = services.getJSONObject(i);
                String uri = service.getString("uri");
                int freq = service.getInt("freq");
                boolean hidden = service.getBoolean("hidden");
                String signal = service.getString("sig_name");
                String listType = service.optString("list_type", signal);
                int majorlcn = service.getInt("major_lcn");
                int minorlcn = service.getInt("minor_lcn");
                String displayNumber;
                if (minorlcn == 0xFFFF) {
                    displayNumber = String.valueOf(majorlcn);
                } else {
                    displayNumber = majorlcn + "-" + minorlcn;
                }
                // Log.d(TAG, "majorlcn is :" + majorlcn + ", minorlcn is :" + minorlcn + ", displayNumber is :" + displayNumber);
                InternalProviderData data = new InternalProviderData();
                data.put("dvbUri", uri);
                data.put("hidden", hidden);
                data.put("frequency", freq);
                data.put(Channel.KEY_IS_DATA_SERVICE, service.getBoolean("is_data"));
                data.put(Channel.KEY_CHANNEL_SIGNAL_TYPE, signal);
                data.put("scrambled", service.getBoolean("scrambled")?1:0);//to match with droidlogic_tv.jar
                parseUserConfig(service, data);
                //data.put("video_pid", service.getInt("video_pid"));
                data.put(Channel.KEY_VIDEO_CODEC, service.getString("video_codec"));
                data.put(Channel.KEY_RAW_DISPLAYNUMBER, displayNumber);
                data.put(Channel.KEY_RAW_DISPLAYNAME, service.getString("name"));

                String channelType = TvContract.Channels.TYPE_ATSC_T;
                if (listType != null) {
                    if (listType.contains("atsct") || listType.contains("vsb")) {
                        channelType = TvContract.Channels.TYPE_ATSC_T;
                    } else if (listType.contains("atscc") || listType.contains("qam")) {
                        channelType = TvContract.Channels.TYPE_ATSC_C;
                    }
                }
                data.put("signal_type", channelType);
                if (messageDigest != null) {
                    service.remove("new_service"); // it influences checksum
                    service.remove("quality");
                    service.remove("strength");
                    putMd5ToInternalProviderData(messageDigest, data, service.toString());
                }
                channels.add(new Channel.Builder()
                        .setDisplayName(service.getString("name"))
                        .setType(channelType)
                        .setBrowsable(!hidden)
                        .setSearchable(true)
                        .setDisplayNumber(displayNumber)
                        .setServiceType(
                                service.getBoolean("is_data") ?
                                        TvContract.Channels.SERVICE_TYPE_OTHER :
                                        (service.getBoolean("radio") ?
                                                TvContract.Channels.SERVICE_TYPE_AUDIO :
                                                TvContract.Channels.SERVICE_TYPE_AUDIO_VIDEO))
                        .setOriginalNetworkId(Integer.parseInt(uri.substring(7, 11), 16))
                        .setTransportStreamId(Integer.parseInt(uri.substring(12, 16), 16))
                        .setServiceId(Integer.parseInt(uri.substring(17, 21), 16))
                        .setInternalProviderData(data)
                        .setLocked(service.optBoolean("blocked")?1:0)
                        .setScrambled(service.optBoolean("scrambled")?1:0)
                        .build());
            }
            if (!channels.isEmpty()) {
                int numberToLog = Math.min(channels.size(), 30);
                Log.d(TAG, "-----> DEBUG Last " + numberToLog + " Channels <-----");
                for (int i = Math.max(channels.size() - 30, 0); i < channels.size(); i++) {
                    Log.d(TAG, "** " + channels.get(i).getDisplayNumber()
                            + " " + channels.get(i).getDisplayName()
                            + ", " + channels.get(i).getServiceType());
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "getChannels Exception = " + e.getMessage());
            throw new UnsupportedOperationException("getChannels Failed");
        }
        return channels;
    }

    private String formatISdbNumber(int displayNumber) {
        int rcID = (65280 & displayNumber) >> 8;
        int service = (displayNumber & 24) >> 3;
        int number = displayNumber & 7;
        if (service == 0) {
            return rcID + "." + (number + 1);
        }
        return rcID + "." + (service * 10 + number + 1);
    }

    private void putMd5ToInternalProviderData(MessageDigest messageDigest, InternalProviderData data, String content) {
        if (messageDigest == null || data == null || content == null) {
            return;
        }
        StringBuilder hex = new StringBuilder();
        byte[] byteArray = messageDigest.digest(content.getBytes(StandardCharsets.UTF_8));
        for (byte i : byteArray) {
            hex.append(String.format("%02x", i));
        }
        try {
            data.put("md5", hex.toString());
        } catch (InternalProviderData.ParseException e) {
            Log.e(TAG, "putMd5 error:" + e.getMessage());
        }
    }

    private MessageDigest getMd5Sum() {
        MessageDigest messageDigest = null;
        String error = "";
        try {
            messageDigest = MessageDigest.getInstance("MD5");
        } catch (NoSuchAlgorithmException e) {
            error = e.getMessage();
        }
        if (messageDigest == null) {
            Log.e(TAG, "getMD5 error:" + error);
        }
        return messageDigest;
    }

    /*param signalType should not null*/
    @Override
    public boolean checkSignalTypesMatch(String signalType) {
        String currentSignalType = TvContractUtils.dvbSourceToChannelTypeString(getCurrentDvbSource());
        if (signalType.contains("TYPE_")) {
            return currentSignalType.equals(signalType);
        } else {
            return currentSignalType.equals(TvContractUtils.searchSignalTypeToChannelType(signalType));
        }
    }

    private Program parseSingleEvent(JSONObject event, Channel channel, long startMs, long endMs) {
        long startTime, endTime;
        int parental_rating;
        int content_value;
        String content_level_1;
        String content_level_2;
        Program pro = null;
        JSONArray atsc_rating = null;
        try {
            InternalProviderData data = new InternalProviderData();
            data.put("dvbUri", getDtvkitChannelUri(channel));
            startTime = event.getLong("startutc") * 1000;
            endTime = event.getLong("endutc") * 1000;
            parental_rating = event.getInt("rating");
            if (event.has("astc_ratings")) {
                atsc_rating = event.getJSONArray("astc_ratings");
            }
            content_value = event.optInt("content_value");
            //for parse fvp event info
            int eventId = parseEventId(event.optString("uri"));
            data.put("ad", event.optBoolean("ad", false));
            data.put("subtitles", event.optBoolean("subtitles", false));

/*
            //parse fvp forward event info
            if (null != forwardEvents) {
                JSONObject forwardEvent = forwardEvents.optJSONObject(i);
                if (null != forwardEvent) {
                    if (eventId == parseEventId(forwardEvent.optString("uri"))) {
                        data.put("caption_language", forwardEvent.optBoolean("caption_language", false));
                        data.put("sign_language", forwardEvent.optBoolean("sign_language", false));
                        data.put("audio_description", forwardEvent.optBoolean("audio_description", false));
                    }
                }
            }
*/
            if (startTime >= endMs || endTime <= startMs) {
                Log.i(TAG, "Skip##  startMs:endMs=["+startMs+":"+endMs+"]  event:startT:endT=["+startTime+":"+endTime+"]");
            } else {
                content_level_1 = event.getString("content_level_1");
                content_level_2 = event.getString("content_level_2");
                String[] genres = getGenres(event.getString("genre"), content_value);
                if (!FeatureUtil.isReferencePlusTv()) {
                    if (channel.getType().startsWith("TYPE_ISDB")) {
                        if (!TextUtils.isEmpty(content_level_1) && !TextUtils.isEmpty(content_level_2)) {
                            data.put("genre", content_level_1 + " - " + content_level_2);
                        } else if (!TextUtils.isEmpty(content_level_1) || !TextUtils.isEmpty(content_level_2)) {
                            data.put("genre", !TextUtils.isEmpty(content_level_1) ? content_level_1 : content_level_2);
                        }
                    } else if (genres.length == 0) {
                        boolean useLevel1PriorityCountry =
                                "fin".equalsIgnoreCase(mCurrentCountryName)
                                        || "dnk".equalsIgnoreCase(mCurrentCountryName)
                                        || "swe".equalsIgnoreCase(mCurrentCountryName)
                                        || "nor".equalsIgnoreCase(mCurrentCountryName)
                                        || "irl".equalsIgnoreCase(mCurrentCountryName);

                        boolean isUKOrAU = "gbr".equalsIgnoreCase(mCurrentCountryName) || "aus".equalsIgnoreCase(mCurrentCountryName);
                        String genreStr;
                        if (useLevel1PriorityCountry) {
                            genreStr = !TextUtils.isEmpty(content_level_1) ? content_level_1 : content_level_2;
                        } else {
                            genreStr = !TextUtils.isEmpty(content_level_2) && (content_value <= 0xff || !isUKOrAU) ? content_level_2 : content_level_1;
                        }
                        if (!TextUtils.isEmpty(genreStr)) {
                            data.put("genre", genreStr);
                        }
                    }
                } else {
                    if (!TextUtils.isEmpty(content_level_1) && !TextUtils.isEmpty(content_level_2)) {
                        data.put("genre", content_level_1 + ":" + content_level_2);
                    } else if (!TextUtils.isEmpty(content_level_1)) {
                        data.put("genre", content_level_1);
                    }
                }

                if (!TextUtils.isEmpty(event.getString("guidance"))) {
                    data.put("guidance", event.getString("guidance"));
                }
                TvContentRating contentRatings[];
                if (channel.getType().equals(TvContract.Channels.TYPE_DTMB)) {
                    contentRatings = null;
                } else if (atsc_rating != null) {
                    contentRatings = parseAtscRatings(atsc_rating);
                } else {
                    contentRatings = (parental_rating == 0 ? null : parseParentalRatings(parental_rating, event.getString("name"), channel.getType().startsWith("TYPE_ISDB")));
                }
                if (contentRatings != null && contentRatings.length > 0) {
                    Log.d(TAG, "contentRatings is :" + Arrays.stream(contentRatings)
                            .map(TvContentRating::flattenToString)
                            .collect(Collectors.joining(", ")));
                }

                pro = new Program.Builder()
                        .setChannelId(channel.getId())
                        .setPackageName(channel.getPackageName())
                        .setSignalType(TvContractUtils.dvbSourceToInt(channel.getType()))
                        .setTitle(event.optString("name"))
                        .setStartTimeUtcMillis(startTime)
                        .setEndTimeUtcMillis(endTime)
                        .setDescription(event.optString("description"))
                        .setLongDescription(event.optString("description_extern"))
                        .setCanonicalGenres(genres)
                        .setInternalProviderData(data)
                        .setContentRatings(contentRatings)
                        .setEventId(eventId)
                        .build();
            }
        } catch (JSONException ignored) {
            return null;
        }
        return pro;
    }

    @Override
    public void getProgramsForChannel(List<Program> container, Uri channelUri, Channel channel, long startMs, long endMs) {
        try {
            int countryCode = ParameterManager.getCurrentCountryCode();
            mCurrentCountryName = ParameterManager.getIso3NameByCountryCode(countryCode);
            String dvbUri = getDtvkitChannelUri(channel);
            if (DEBUG) {
                Log.i(TAG, String.format("Get channel programs for epg sync. Uri %s, startMs %d, endMs %d",
                        dvbUri, startMs, endMs));
            }
            JSONArray args = new JSONArray();
            args.put(dvbUri); // uri
            args.put(startMs/1000);
            args.put(endMs/1000);
            JSONArray events = DtvkitGlueClient.getInstance()
                    .request("Dvb.getListOfEvents", args)
                    .getJSONArray("data");
            for (int i = 0; i < events.length(); i++) {
                JSONObject event = events.getJSONObject(i);
                Program pro = parseSingleEvent(event, channel, startMs, endMs);
                if (pro != null) {
                    container.add(pro);
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "getProgramsForChannel:" + e.getMessage());
        }
    }

    @Override
    public int getProgramsForChannelByBatch(List<Program> container, Uri channelUri, Channel channel) {
        /* Get 8-days programs */
        /* Split 2-3-3 to prevent binder alloc fail when too many programs */
        long start = PropSettingManager.getCurrentStreamTime(true);
        long end = start + TimeUnit.DAYS.toMillis(2);
        int before = container.size();
        for (int j = 0; j < 3; j++) {
            // Log.d(TAG, "test " + channelUri + " epg from " + (start/1000) + " to " + (end/1000));
            getProgramsForChannel(container, channelUri, channel, start, end);
            // plus 1s to next recycle
            start = end + 1000;
            end = start + TimeUnit.DAYS.toMillis(3);
        }
        int after = container.size();
        return after - before;
    }

    @Override
    public long getDTVRealTime() {
        long realTime = 0;
        try {
            JSONArray array = new JSONArray();
            realTime = DtvkitGlueClient.getInstance().request("Dvb.GetDTVRealTime", array).getLong("data");
        } catch (Exception e) {
          Log.e(TAG, "getDTVRealTime = " + e.getMessage());
        }
        Log.d(TAG, "getDTVRealTime, realTime is :" + realTime);
        return realTime;
    }

    @Override
    public List<Program> getAllProgramsForChannel(Uri channelUri, Channel channel) {
        List<Program> programs = new ArrayList<>();
        String dvbUri = getDtvkitChannelUri(channel);
        int countryCode = ParameterManager.getCurrentCountryCode();
        mCurrentCountryName = ParameterManager.getIso3NameByCountryCode(countryCode);
        try {
            JSONArray args = new JSONArray();
            args.put(dvbUri); // uri
            int dvbSource = TvContractUtils.dvbSourceToInt(getChannelTypeFilter());
            if (dvbSource == SIGNAL_ATSC_T || dvbSource == SIGNAL_ATSC_C) {
                args.put(0L); // startUtc default 0
                args.put(0xFFFFFFFFL); // endUtc default UINT32_MAX
                args.put(true); // includeExpired,  default false
            }
            JSONArray events = DtvkitGlueClient.getInstance()
                    .request("Dvb.getListOfEvents", args)
                    .getJSONArray("data");
            //JSONArray forwardEvents = getFvpForwardProgramInfo(events); //get fvp forward event and parse
            for (int i = 0; i < events.length(); i++) {
                JSONObject event = events.getJSONObject(i);
                Program pro = parseSingleEvent(event, channel, 0, Long.MAX_VALUE);
                if (pro != null) {
                    programs.add(pro);
                }
            }
        } catch (Exception e) {
            int size = getProgramsForChannelByBatch(programs, channelUri, channel);
            Log.i(TAG, "get " + channelUri +" epg number: "+ size);
        }
        if (DEBUG && programs.size() > 0) {
            Log.i(TAG, "%% channel[" + channel.getDisplayName()
                    + "], ## programs[" + programs.size() + "] ##, Uri:" + dvbUri);
        }
        return programs;
    }

    @Override
    public JSONArray getEpgUpdateUriList() {
        JSONArray ret = null;
        try {
            JSONObject r =DtvkitGlueClient.getInstance().request("Dvb.getEventUpdateList", new JSONArray());
            ret = r.getJSONArray("data");
        } catch (Exception ignore) {}
        return ret;
    }

    @Override
    public @NonNull String getTvInputId() {
        return getTvInputIdFromTunerSource(getCurrentDvbSource());
    }

    @Override
    public @NonNull String getTvInputId(int tunerSource) {
        return getTvInputIdFromTunerSource(tunerSource);
    }

    public static @NonNull String getCurrentTvInputId() {
        return getTvInputIdFromTunerSource(getCurrentDvbSource());
    }

    public static @NonNull String getTvInputIdFromTunerSource(int tunerSource) {
        int sourceList = SystemControlManager.getInstance()
                .getPropertyInt("persist.vendor.tv.dtv.source_info", 0);
        if (sourceList == 0) {
            return EpgSyncJobService.DTVKIT_INPUTID;
        } else {
            switch (tunerSource) {
                case SIGNAL_QPSK:
                    return EpgSyncJobService.SATELLITE_INPUT_ID;
                case SIGNAL_COFDM:
                case SIGNAL_ISDBT:
                case SIGNAL_DTMB:
                case SIGNAL_ATSC_T:
                    return EpgSyncJobService.AIR_INPUT_ID;
                case SIGNAL_QAM:
                case SIGNAL_ATSC_C:
                    return CABLE_INPUT_ID;
                case SIGNAL_ANALOG:
                    return EpgSyncJobService.ATV_INPUT_ID;
            }
        }
        return EpgSyncJobService.DTVKIT_INPUTID;
    }

    public List<Program> getNowNextProgramsForChannel(Uri channelUri, Channel channel) {
        List<Program> programs = new ArrayList<>();

        try {
            String dvbUri = getDtvkitChannelUri(channel);

            Log.i(TAG, "Get channel now next programs for epg sync. Uri " + dvbUri);

            JSONArray args = new JSONArray();
            args.put(dvbUri); // uri
            JSONObject events = DtvkitGlueClient.getInstance().request("Dvb.getNowNextEvents", args).getJSONObject("data");

            JSONObject now = events.optJSONObject("now");
            if (now != null) {
                InternalProviderData data = new InternalProviderData();
                data.put("dvbUri", dvbUri);
                int content_value = now.optInt("content_value");
                String content_level_1 = now.getString("content_level_1");
                String content_level_2 = now.getString("content_level_2");
                String[] genres = getGenres(now.getString("genre"), content_value);
                if (channel.getType().startsWith("TYPE_ISDB")) {
                    if (!TextUtils.isEmpty(content_level_1) && !TextUtils.isEmpty(content_level_2)) {
                        data.put("genre", content_level_1 + " - " + content_level_2);
                    } else if (!TextUtils.isEmpty(content_level_1) || !TextUtils.isEmpty(content_level_2)) {
                        data.put("genre", !TextUtils.isEmpty(content_level_1) ? content_level_1 : content_level_2);
                    }
                } else {
                    String genre_str;
                    if (genres.length == 0) {
                        genre_str = !TextUtils.isEmpty(content_level_2) && content_value <= 0xff ? content_level_2 : content_level_1;
                        if (!TextUtils.isEmpty(genre_str)) {
                            data.put("genre", genre_str);
                        }
                    }
                }

                if (!TextUtils.isEmpty(now.getString("guidance"))) {
                    data.put("guidance",now.getString("guidance"));
                }

                programs.add(new Program.Builder()
                        .setChannelId(channel.getId())
                        .setSignalType(TvContractUtils.dvbSourceToInt(channel.getType()))
                        .setTitle(now.getString("name"))
                        .setStartTimeUtcMillis(now.getLong("startutc") * 1000)
                        .setEndTimeUtcMillis(now.getLong("endutc") * 1000)
                        .setDescription(now.getString("description"))
                        .setCanonicalGenres(genres)
                        .setInternalProviderData(data)
                        .build());
            }

            JSONObject next = events.optJSONObject("next");
            if (next != null) {
                InternalProviderData data = new InternalProviderData();
                data.put("dvbUri", dvbUri);
                int content_value = next.optInt("content_value");
                String content_level_1 = next.getString("content_level_1");
                String content_level_2 = next.getString("content_level_2");
                String[] genres = getGenres(next.getString("genre"), content_value);
                if (channel.getType().startsWith("TYPE_ISDB")) {
                    if (!TextUtils.isEmpty(content_level_1) && !TextUtils.isEmpty(content_level_2)) {
                        data.put("genre", content_level_1 + " - " + content_level_2);
                    } else if (!TextUtils.isEmpty(content_level_1) || !TextUtils.isEmpty(content_level_2)) {
                        data.put("genre", !TextUtils.isEmpty(content_level_1) ? content_level_1 : content_level_2);
                    }
                } else {
                    String genre_str;
                    if (genres.length == 0) {
                        genre_str = !TextUtils.isEmpty(content_level_2) && content_value <= 0xff ? content_level_2 : content_level_1;
                        if (!TextUtils.isEmpty(genre_str)) {
                            data.put("genre", genre_str);
                        }
                    }
                }

                if (!TextUtils.isEmpty(next.getString("guidance"))) {
                    data.put("guidance",next.getString("guidance"));
                }

                programs.add(new Program.Builder()
                        .setChannelId(channel.getId())
                        .setSignalType(TvContractUtils.dvbSourceToInt(channel.getType()))
                        .setTitle(next.getString("name"))
                        .setStartTimeUtcMillis(next.getLong("startutc") * 1000)
                        .setEndTimeUtcMillis(next.getLong("endutc") * 1000)
                        .setDescription(next.getString("description"))
                        .setCanonicalGenres(genres)
                        .setInternalProviderData(data)
                        .build());
            }
        } catch (Exception e) {
            Log.e(TAG, e.getMessage());
        }

        return programs;
    }

    @Override
    public List<EventPeriod> getListOfUpdatedEventPeriods()
    {
        List<EventPeriod> eventPeriods = new ArrayList<>();

        Log.i(TAG, "getListOfUpdatedEventPeriods");

        try {
            JSONArray periods = DtvkitGlueClient.getInstance().request("Dvb.getListOfUpdatedEventPeriods", new JSONArray()).getJSONArray("data");

            Log.i(TAG, periods.toString());

            for (int i = 0; i < periods.length(); i++)
            {
                JSONObject period = periods.getJSONObject(i);

                eventPeriods.add(new EventPeriod(period.getString("uri"),period.getLong("startutc"),period.getLong("endutc")));
            }
        } catch (Exception e) {
            Log.e(TAG, e.getMessage());
        }

        return eventPeriods;
    }

    /* getGenres is hotSpot function */
    private String[] getGenres(String genre, int content_value) {
        if (content_value > 0xff) {
            //tv provider don't support level 2
            return new String[]{};
        } else {
            switch (genre)
            {
                case "movies":
                    return new String[]{TvContract.Programs.Genres.MOVIES};
                case "news":
                    return new String[]{TvContract.Programs.Genres.NEWS};
                case "entertainment":
                    return new String[]{TvContract.Programs.Genres.ENTERTAINMENT};
                case "sport":
                    return new String[]{TvContract.Programs.Genres.SPORTS};
                case "children's":
                    return new String[]{TvContract.Programs.Genres.FAMILY_KIDS};
                case "music":
                    if ("gbr".equals(mCurrentCountryName)) {
                        return new String[]{TvContract.Programs.Genres.ENTERTAINMENT};
                    } else {
                        return new String[]{TvContract.Programs.Genres.MUSIC};
                    }
                case "arts":
                    return new String[]{TvContract.Programs.Genres.ARTS};
                case "social":
                    if ("gbr".equals(mCurrentCountryName)) {
                        return new String[]{TvContract.Programs.Genres.NEWS};
                    } else {
                        return new String[]{TvContract.Programs.Genres.LIFE_STYLE};
                    }
                case "education":
                    return new String[]{TvContract.Programs.Genres.EDUCATION};
                case "leisure":
                    return new String[]{TvContract.Programs.Genres.LIFE_STYLE};
                default:
                    return new String[]{};
            }
        }
    }

    private TvContentRating[] parseAtscRatings(JSONArray rating) {
        ArrayList<TvContentRating> RatingList = new ArrayList<TvContentRating>();
        mRrt5DataBaseManager = new Rrt5DataBaseManager(this);
        if (rating != null && rating.length() > 0) {
            Log.d(TAG, "parseAtscRatings, rating is :" + rating);
        }
        JSONArray regionArray = rating;
        int ArraySize = regionArray.length();
        TvContentRating r = null;
        for (int i = 0; i < regionArray.length(); i++) {
            JSONObject g = regionArray.optJSONObject(i);
            if (g == null)
                continue;
            int region = g.optInt("rr_id", -1);
            String ratingSystem = g.optString("rating_system", null);
            int dimId = g.optInt("dimension_id", -1);
            int ratings = g.optInt("rating", -1);
            int major_cn = g.optInt("major_cn", -1);
            if (region >= 5) {
                if (dimId == -1 || ratings == -1)
                    continue;
                if (mRrt5DataBaseManager != null) {
                    if (mRrt5DataBaseManager.getDimsNameById(dimId) == null) {
                        JSONObject rrt5obj = mRrt5DataBaseManager.getRrt5Event();
                        RrtEvent rrtEvent = mRrt5DataBaseManager.parseRrt5signal(rrt5obj);
                    }
                    ratingSystem = (major_cn == -1)
                            ? mRrt5DataBaseManager.getDimsNameById(dimId)
                            : mRrt5DataBaseManager.getDimsName(major_cn, dimId);
                    r = ContentRatingAtscManager.createRating(region, ratingSystem, ratings, mRrt5DataBaseManager);
                    //Log.d(TAG, "region5, r is : " + r);
                }
                if (r != null)
                    RatingList.add(r);
            } else {
                if (dimId == -1 || ratings == -1)
                    continue;
                if (mRrt5DataBaseManager != null)
                    r = ContentRatingAtscManager.createRating(region, ratingSystem, ratings, mRrt5DataBaseManager);
                //Log.d(TAG, "none region5, r is : " + r);
                if (r != null)
                    RatingList.add(r);
                //Log.d(TAG, "none region5, RatingList is : " + RatingList);
            }
        }
        TvContentRating[] ratings_all = RatingList.toArray(new TvContentRating[0]);
        //Log.d(TAG, "parseAtscRatings, ratings_all is :" + Arrays.toString(ratings_all));
        return ratings_all;
     }

    private TvContentRating[] parseParentalRatings(int parentalRating, String title, boolean isISDBType) {
        TvContentRating[] ratings_array = new TvContentRating[1];
        String ratingDomain = ContentRatingsParser.DOMAIN_SYSTEM_RATINGS;
        if (isISDBType) {
            ArrayList<TvContentRating> ratingList = new ArrayList<>();
            int parentalRatingContentIndex = parentalRating / 16;
            int parentalRatingAge = parentalRating % 16;
            Map<String, String[]> ratingMap = new HashMap<>();
            ratingMap.put("ISDB", new String[]{"ISDB_L", "ISDB_10", "ISDB_12", "ISDB_14", "ISDB_16", "ISDB_18"});
            ratingMap.put("BR_TV", new String[]{"BR_TV_L", "BR_TV_10", "BR_TV_12", "BR_TV_14", "BR_TV_16", "BR_TV_18"});
            ratingMap.put("PH_TV", new String[]{"PH_TV_GA", "PH_TV_PG10", "PH_TV_PG12", "PH_TV_PG14", "PH_TV_PG16", "PH_TV_PG18"});
            ratingMap.put("AR_TV", new String[]{"AR_TV_ATP", "AR_TV_SAM_13", "AR_TV_SAM_16", "AR_TV_SAM_18", "AR_TV_SAM_18"});

            String iso3 = ParameterManager.getIso3NameByCountryCode(
                    ParameterManager.getCurrentCountryCode());

            String ratingSystemDefinition;

            if ("phl".equalsIgnoreCase(iso3)) {
                ratingSystemDefinition = "PH_TV";
            } else if (Arrays.asList("arg", "pry", "ury").contains(iso3.toLowerCase())) {
                ratingSystemDefinition = "AR_TV";
            } else if ("jpn".equalsIgnoreCase(iso3)) {
                ratingSystemDefinition = "ISDB";
            } else {
                ratingSystemDefinition = "BR_TV";
            }
            String[] ratingAgeArray = ratingMap.get(ratingSystemDefinition);
            if (parentalRatingAge > 0 && parentalRatingAge <= ratingAgeArray.length) {
                String ratingName = ratingAgeArray[parentalRatingAge - 1];
                TvContentRating ageRating = TvContentRating.createRating(
                        ratingDomain,
                        ratingSystemDefinition,
                        ratingName,
                        (String[]) null
                );
                ratingList.add(ageRating);
            }
            String[] CONTENT_SUFFIX = {"D", "S", "V"};
            int[][] INDEX_MAP = {
                    {},         // 0 -> none
                    {0},        // 1 -> D
                    {2},        // 2 -> V
                    {2, 0},     // 3 -> V+D
                    {1},        // 4 -> S
                    {1, 0},     // 5 -> S+D
                    {2, 1},     // 6 -> V+S
                    {2, 1, 0}   // 7 -> V+S+D
            };

            if (parentalRatingContentIndex >= 0 &&
                    parentalRatingContentIndex < INDEX_MAP.length) {
                int[] mapping = INDEX_MAP[parentalRatingContentIndex];
                for (int index : mapping) {
                    String contentRatingName =
                            ratingSystemDefinition + "_" + CONTENT_SUFFIX[index];
                    TvContentRating contentRating = TvContentRating.createRating(
                            ratingDomain,
                            "Content Ratings",
                            contentRatingName,
                            (String[]) null
                    );
                    ratingList.add(contentRating);
                }
            }

            if (!ratingList.isEmpty()) {
                ratings_array = ratingList.toArray(
                        new TvContentRating[ratingList.size()]);
            } else {
                ratings_array = null;
            }
        } else if ("sgp".equals(ParameterManager.getIso3NameByCountryCode(
                ParameterManager.getCurrentCountryCode()))) {
            final String[] DVB_ContentRating = {"SG_TV_G", "SG_TV_PG", "SG_TV_PG13", "SG_TV_NC16", "SG_TV_M18", "SG_TV_R21"};
            final int[] ratingKeys = {4, 7, 13, 16, 18, 21};

            Log.d(TAG, "parentalRating:" + parentalRating);
            int adjustedRating = parentalRating + 3;
            if (adjustedRating < ratingKeys[0]) {
                adjustedRating = ratingKeys[0];
            }

            if (adjustedRating > ratingKeys[ratingKeys.length - 1]) {
                adjustedRating = ratingKeys[ratingKeys.length - 1];
            }
            int ratingIndex = -1;
            for (int i = 0; i < ratingKeys.length; i++) {
                if (adjustedRating >= ratingKeys[i]) {
                    ratingIndex = i;
                } else {
                    break;
                }
            }
            if (ratingIndex >= 0 && ratingIndex < DVB_ContentRating.length) {
                TvContentRating r = TvContentRating.createRating(
                        ratingDomain,
                        "SG_TV",
                        DVB_ContentRating[ratingIndex],
                        (String[]) null
                );
                ratings_array[0] = r;

                Log.d(TAG, "Mapped rating -> "
                        + DVB_ContentRating[ratingIndex]
                        + " (key=" + ratingKeys[ratingIndex] + ")");
            } else {
                Log.e(TAG, "Invalid parentalRating value: " + parentalRating);
                ratings_array = null;
            }

        } else {
            String ratingSystemDefinition = "DVB";
            parentalRating += 3;
            if (parentalRating >= 4 && (parentalRating <= 19 || ("esp".equals(mCurrentCountryName) && parentalRating <= 34))) {
                TvContentRating r = TvContentRating.createRating(ratingDomain,
                    ratingSystemDefinition, "DVB_" + (parentalRating),  (String[]) null);
                if (r != null) {
                    ratings_array[0] = r;
                }
            } else {
                ratings_array = null;
            }
        }

        return ratings_array;
    }

    private void tryToPutStringToInternalProviderData(InternalProviderData data, String key1, JSONObject obj, String key2) {
        boolean result = false;
        if (data != null && obj != null && key1 != null && key2 != null) {
            try {
                data.put(key1, obj.getString(key2));
                result = true;
            } catch (Exception e) {
                //Log.e(TAG, "tryToPutStringToInternalProviderData key2 = " + key2 + "Exception = " + e.getMessage());
            }
        }
    }

    private void tryToPutIntToInternalProviderData(InternalProviderData data, String key1, JSONObject obj, String key2) {
        boolean result = false;
        if (data != null && obj != null && key1 != null && key2 != null) {
            try {
                data.put(key1, obj.getInt(key2));
                result = true;
            } catch (Exception e) {
                //Log.e(TAG, "tryToPutIntToInternalProviderData key2 = " + key2 + "Exception = " + e.getMessage());
            }
        }
    }

    private void tryToPutBooleanToInternalProviderData(InternalProviderData data, String key1, JSONObject obj, String key2) {
        boolean result = false;
        if (data != null && obj != null && key1 != null && key2 != null) {
            try {
                data.put(key1, obj.getBoolean(key2));
                result = true;
            } catch (Exception e) {
                //Log.e(TAG, "tryToPutBooleanToInternalProviderData key2 = " + key2 + "Exception = " + e.getMessage());
            }
        }
    }

    private String getDtvkitChannelUri(Channel channel) {
        String result = null;
        if (channel != null) {
            try {
                InternalProviderData data = channel.getInternalProviderData();
                if (data != null) {
                    result = (String)data.get(Channel.KEY_DTVKIT_URI);
                } else {
                    result = String.format("dvb://%04x.%04x.%04x", channel.getOriginalNetworkId(), channel.getTransportStreamId(), channel.getServiceId());
                }
            } catch (Exception e) {
                Log.e(TAG, "getDtvkitChannelUri Exception = " + e.getMessage());
            }
        }
        return result;
    }

    private static int getCurrentDvbSource() {
        int source = SIGNAL_COFDM;
        try {
            JSONObject sourceReq = DtvkitGlueClient.getInstance().request("Dvb.GetDvbSource", new JSONArray());
            if (sourceReq != null) {
                source = sourceReq.optInt("data");
            }
        } catch (Exception e) {
        }
        return source;
    }

    private int parseModulationInt(String modulation) {
        /*modulation int values refs to: droidlogic_tv.jar: TvChannelParams.java*/
        int mod = 6;//MODULATION_QAM_AUTO
        if (TextUtils.isEmpty(modulation)) {
            return mod;
        }
        switch (modulation) {
            case "qpsk":
                mod = 0;//MODULATION_QPSK
                break;
            case "16qam":
                mod = 1;//MODULATION_QAM_16
                break;
            case "8psk":
                mod = 9;//MODULATION_PSK_8
                break;
            case "16apsk":
                mod = 10;//MODULATION_APSK_16
                break;
            case "32apsk":
                mod = 11;//MODULATION_APSK_32
                break;
            case "dqpsk":
                mod = 12;//MODULATION_DQPSK
                break;
            case "32qam":
                mod = 2;//MODULATION_QAM_32
                break;
            case "64qam":
                mod = 3;//MODULATION_QAM_64
                break;
            case "128qam":
                mod = 4;//MODULATION_QAM_128
                break;
            case "256qam":
                mod = 5;//MODULATION_QAM_256
                break;
            default:
                mod = 6;//MODULATION_QAM_AUTO
                break;
        }
        return mod;
    }

    private List<Channel> getIpChannel() {
        if (!"gbr".equals(mCurrentCountryName) || !FeatureUtil.getFeatureSupportFvp()) {
            Log.e(TAG, "not support get Ip channel ");
            return null;
        }
        try {
            JSONObject obj = DtvkitGlueClient.getInstance().request("Fvp.FvpGetClmIpServicesInfo", new JSONArray()).getJSONObject("data");
            if (null == obj) {
                Log.e(TAG, "getIpChannel error no ip channel data ");
                return null;
            }
            int vnid = obj.getInt("ondemand_vnid");
            int virtualNetworkId = obj.getInt("virtual_network_id");
            JSONArray ipChannelArray = obj.getJSONArray("ip_service_details");
            if ((null == ipChannelArray) || (0 == ipChannelArray.length())) {
                Log.e(TAG, "getIpChannel no ip channel array ");
                return null;
            }
            MessageDigest messageDigest = getMd5Sum();
            List<Channel> ipChannelList = new ArrayList<>();
            Log.d(TAG, "IP Channel number : " + ipChannelArray.length());
            for (int i = 0; i < ipChannelArray.length(); i ++) {
                JSONObject ipChannelInfo = ipChannelArray.getJSONObject(i);
                if (null == ipChannelInfo) {
                    continue;
                }
                Log.d(TAG, "Index : " + i + " IP Channel info : " + ipChannelInfo);
                //prepare ip channel private data
                InternalProviderData data = new InternalProviderData();
                data.put("ondemand_vnid", vnid);
                data.put("virtual_network_id", virtualNetworkId);
                data.put("mds_service_name", ipChannelInfo.getString("mds_service_name"));
                data.put("service_type", ipChannelInfo.getString("service_type"));
                data.put("service_attributes", ipChannelInfo.getString("service_attributes"));
                data.put("channelType", ipChannelInfo.getInt("channelType"));
                data.put("idType", ipChannelInfo.getInt("idType"));
                data.put("ipBroadcastID", ipChannelInfo.getString("ipBroadcastID"));
                String serviceType = TvContract.Channels.SERVICE_TYPE_OTHER;
                if (ipChannelInfo.getInt("channelType") == 0) {
                    serviceType = TvContract.Channels.SERVICE_TYPE_AUDIO_VIDEO;
                } else if (ipChannelInfo.getInt("channelType") == 1) {
                    serviceType = TvContract.Channels.SERVICE_TYPE_AUDIO;
                }
                data.put("linkedAppUrl", ipChannelInfo.getString("linkedAppUrl"));
                data.put("howRelatedLinkedAppUrl", ipChannelInfo.getInt("howRelatedLinkedAppUrl"));
                data.put("howRelatedScheme", ipChannelInfo.getString("howRelatedScheme"));
                if (TextUtils.equals("Hidden and not selectable", ipChannelInfo.getString("service_attributes"))) {
                    // Log.d(TAG, "This ip channel not save");
                    // continue;
                    data.put("hidden", "true");
                    data.put("profile_selectable", "false");
                } else if (TextUtils.equals("Hidden but selectable", ipChannelInfo.getString("service_attributes"))) {
                    data.put("hidden", "true");
                    data.put("profile_selectable", "true");
                }
                else {
                    data.put("hidden", "false");
                    data.put("profile_selectable", "true");
                }

                if (messageDigest != null) {
                    putMd5ToInternalProviderData(messageDigest, data, ipChannelInfo.toString());
                }
                //Save Ip channel to List
                ipChannelList.add(new Channel.Builder()
                        .setDisplayName(ipChannelInfo.getString("mds_service_name"))
                        .setDisplayNumber(String.format(Locale.ENGLISH, "%d", ipChannelInfo.getInt("Lcn")))
                        .setOriginalNetworkId(ipChannelInfo.getInt("Onid"))
                        .setTransportStreamId(ipChannelInfo.getInt("Tsid"))
                        .setServiceId(ipChannelInfo.getInt("Sid"))
                        .setSearchable(TextUtils.equals(ipChannelInfo.getString("service_attributes"), "Visible and selectable"))
                        .setInternalProviderData(data)
                        .setServiceType(serviceType)
                        .setType(TvContract.Channels.TYPE_DVB_T)
                        .build());
            }
            Log.d(TAG, "ipChannelList size : " + ipChannelList.size());
            return ipChannelList;
        } catch (Exception e) {
            Log.d(TAG, "getIpChannel error : " + e.getMessage());
        }
        return null;
    }

    private JSONArray getFvpForwardProgramInfo(JSONArray events) {
        JSONArray forwardEvents = null;

        if (TextUtils.equals(EpgSyncJobService.getChannelTypeFilter(), "TYPE_DVB_T") && FeatureUtil.getFeatureSupportFvp()) {
            try {
                JSONArray args = new JSONArray();
                for (int i = 0; i < events.length(); i++) {
                    JSONObject event = events.getJSONObject(i);
                    String eventUri = event.getString("uri");
                    args.put(i, eventUri);
                }
                if (0 != args.length()) {
                    forwardEvents = DtvkitGlueClient.getInstance().request("Fvp.FvpGetForwardProgramInfo", args).getJSONArray("data");
                }
            } catch (Exception e) {
                Log.e(TAG, e.getMessage());
            }
        }

        if (null != forwardEvents) {
            Log.d(TAG, "getFvpForwardProgramInfo |events length = " + events.length() + "|forwardEvents = " + forwardEvents.length());
        } else {
            Log.d(TAG, "getFvpForwardProgramInfo not have fvp info");
        }
        return forwardEvents;
    }

    private int parseEventId(String eventUri) {
        int eventId = 0;
        if (null != eventUri) {
            String temp[];
            temp = eventUri.split(";");
            try{
                if ((null != temp[1])) {
                    eventId = Integer.parseInt(temp[1], 16);
                }
            } catch(Exception e) {
                Log.e(TAG, e.getMessage());
            }
        }
        //Log.d(TAG, "|eventUri = " + eventUri + "|eventId = " + eventId);
        return eventId;
    }
}

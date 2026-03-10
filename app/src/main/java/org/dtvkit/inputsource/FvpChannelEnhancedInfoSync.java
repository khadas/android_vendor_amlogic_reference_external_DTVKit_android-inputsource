package com.droidlogic.dtvkit.inputsource;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.ContentProviderOperation;
import android.content.OperationApplicationException;
import android.database.Cursor;
import android.media.tv.TvContract;
import android.media.tv.TvContract.Channels;
import android.net.Uri;
import android.util.ArrayMap;
import android.util.Log;
import android.text.TextUtils;
import android.os.SystemProperties;

import com.droidlogic.dtvkit.companionlibrary.model.Channel;
import com.droidlogic.dtvkit.inputsource.fvp.DtvkitFvp;
import com.droidlogic.dtvkit.companionlibrary.model.InternalProviderData;

import java.lang.Runnable;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.droidlogic.dtvkit.DtvkitGlueClient;

public class FvpChannelEnhancedInfoSync implements Runnable {
    private static final String TAG = "FvpChannelEnhancedInfoSync";
    private static final boolean DEBUG = SystemProperties.getBoolean("vendor.tv.dtv.tis.channel.debug", false);

    public static final String DTVKIT_INPUTID = "com.droidlogic.dtvkit.inputsource/.DtvkitTvInput/HW19";

    public static final int FVP_SYNC_CHANNEL_ENHANCE_INFO = 0;
    public static final int FVP_SYNC_IP_CHANNEL_INFO = 1;
    public static final int FVP_SYNC_ALL_INFO = 2;

    private static final int BATCH_OPERATION_COUNT = 50;
    private Context mContext = null;
    private String mInputId;
    private int mSyncType = FVP_SYNC_CHANNEL_ENHANCE_INFO;
    private static final String KEY_NID_SID = "nid_sid";
    private static final String KEY_NID_SID_LCN = "nid_sid_lcn";


    public FvpChannelEnhancedInfoSync(Context context, int syncType, String inputId) {
        mContext = context;
        mSyncType = syncType;
        mInputId = inputId;
    }

    @Override
    public void run() {
        ArrayMap<String, Long> broadcastChannelsMapWithNidSid = new ArrayMap<>();
        ArrayMap<String, Long> broadcastChannelsMapWithNidSidLcn = new ArrayMap<>();
        List<Channel> broadcastChannels = new ArrayList<>();
        List<Channel> ipChannels = new ArrayList<>();
        int broadcastEnhancedNeedUpdateNumber = 0;
        int IpEnhancedneedUpdateNumber = 0;

        if (FVP_SYNC_CHANNEL_ENHANCE_INFO == mSyncType) {
            broadcastEnhancedNeedUpdateNumber = parseChannelEnhancedDataToChannelList(DtvkitFvp.getInstance().getChannelEnhancedInfo(), broadcastChannels);
        } else if (FVP_SYNC_IP_CHANNEL_INFO == mSyncType) {
            //needUpdateChannelNumber = parseIpChannelEnhancedDataToChannelList(DtvkitFvp.getInstance().getIpChannelEnhancedInfo(), broadcastChannels);
            try {
                JSONObject obj = DtvkitGlueClient.getInstance().request("Fvp.FvpGetClmIpServicesInfo", new JSONArray()).getJSONObject("data");
                if (null != obj) {
                    IpEnhancedneedUpdateNumber += parseOppAndCLMIpChannelEnhancedDataToChannelList(obj, ipChannels);
                } else {
                    Log.e(TAG, "getIpChannel error no ip channel data ");
                }
            } catch (Exception e) {
                Log.e(TAG, "get ip channel Exception = " + e.getMessage());
            }
        } else if (FVP_SYNC_ALL_INFO == mSyncType) {
            broadcastEnhancedNeedUpdateNumber = parseChannelEnhancedDataToChannelList(DtvkitFvp.getInstance().getChannelEnhancedInfo(), broadcastChannels);
            //needUpdateChannelNumber += parseIpChannelEnhancedDataToChannelList(DtvkitFvp.getInstance().getIpChannelEnhancedInfo(), broadcastChannels);
            try {
                JSONObject obj = DtvkitGlueClient.getInstance().request("Fvp.FvpGetClmIpServicesInfo", new JSONArray()).getJSONObject("data");
                if (null != obj) {
                    IpEnhancedneedUpdateNumber += parseOppAndCLMIpChannelEnhancedDataToChannelList(obj, ipChannels);
                } else {
                    Log.e(TAG, "getIpChannel error no ip channel data ");
                }
            } catch (Exception e) {
                Log.e(TAG, "get ip channel Exception = " + e.getMessage());
            }
        }

        if (0 != broadcastEnhancedNeedUpdateNumber) {
            cacheProviderChannel(broadcastChannelsMapWithNidSid, KEY_NID_SID);
            updateOrInsertChannelProvider(broadcastChannels, broadcastChannelsMapWithNidSid, KEY_NID_SID);
        }

        if (0 != IpEnhancedneedUpdateNumber) {
            cacheProviderChannel(broadcastChannelsMapWithNidSidLcn, KEY_NID_SID_LCN);
            updateOrInsertChannelProvider(ipChannels, broadcastChannelsMapWithNidSidLcn, KEY_NID_SID_LCN);
        }
    }
/*
    private JSONArray getChannelEnhancedInfo () {
        JSONArray channelEnhancedArray = null;
        try {
            JSONObject obj = DtvkitGlueClient.getInstance().request("Fvp.FvpGetServiceInfo", new JSONArray());
            channelEnhancedArray = obj.getJSONArray("data");
            Log.d(TAG, "Fvp service list number =" + channelEnhancedArray.length());
        } catch (Exception e) {
            Log.e(TAG, "getChannels Exception = " + e.getMessage());
        }
        return channelEnhancedArray;
    }
*/
    private int parseChannelEnhancedDataToChannelList (JSONArray channelEnhancedArray,  List<Channel> channels) {
        int needUpdateChannelNumber = 0;
        if (null == channelEnhancedArray) {
            Log.e(TAG, "parseChannelEnhancedDataToChannelList can't get channel enhanced data");
            return needUpdateChannelNumber;
        }

        try {
            for (int i = 0; i < channelEnhancedArray.length(); i++) {
                JSONObject service = channelEnhancedArray.getJSONObject(i);
                if (DEBUG) Log.d(TAG, "Index : " + i + " enhance Channel info : " + service);
                int networkId = service.getInt("Onid");
                int streamId = service.getInt("Tsid");
                int serviceId = service.getInt("Sid");
                int onDemand = service.getInt("EnhancedOnDemand");
                String serviceUrl = service.getString("ServiceURL");
                String logoUrl = service.getString("MediaUri");
                channels.add(new Channel.Builder()
                        .setOriginalNetworkId(networkId)
                        .setTransportStreamId(streamId)
                        .setChannelOnDemand(onDemand)
                        .setServiceId(serviceId)
                        .setAppLinkIconUri(logoUrl)
                        .build());
                if (DEBUG) Log.d(TAG, "Channel nid =" + networkId + "|Tsid = " + streamId + "|Sid = " + serviceId + "|onDemand = " + onDemand
                    + "|serviceUrl = " + serviceUrl + "|logoUrl = " + logoUrl);
            }
/*
            //Test
            channels.add(new Channel.Builder()
                .setOriginalNetworkId(8468)
                .setTransportStreamId(61697)
                .setServiceId(770)
                .setAppLinkIntentUri("hbbtv test uri")
                .setAppLinkIconUri("logo logo test")
                .setChannelOnDemand(100)
                .build());
            channels.add(new Channel.Builder()
                .setOriginalNetworkId(8468)
                .setTransportStreamId(61697)
                .setServiceId(771)
                .setAppLinkIntentUri("8945 test")
                .setAppLinkIconUri("5060 test")
                .setChannelOnDemand(200)
                .build());
            channels.add(new Channel.Builder()
                .setOriginalNetworkId(8468)
                .setTransportStreamId(61697)
                .setServiceId(773)
                .setAppLinkIntentUri("9018 test")
                .setAppLinkIconUri("4168 test")
                .setChannelOnDemand(300)
                .build());
*/
        } catch (Exception e) {
            Log.e(TAG, "parseToChannelList Exception = " + e.getMessage());
        }
        needUpdateChannelNumber = channels.size();
        Log.d(TAG, "parseChannelEnhancedDataToChannelList needUpdateChannelNumber = " + needUpdateChannelNumber);
        return needUpdateChannelNumber;
    }

    private int parseIpChannelEnhancedDataToChannelList (JSONArray ipChannelEnhancedArray,  List<Channel> channels) {
        int needUpdateChannelNumber = 0;
        if (null == ipChannelEnhancedArray) {
            Log.e(TAG, "parseIpChannelEnhancedDataToChannelList can't get channel enhanced data");
            return needUpdateChannelNumber;
        }

        try {
            for (int i = 0; i < ipChannelEnhancedArray.length(); i++) {
                JSONObject service = ipChannelEnhancedArray.getJSONObject(i);
                int networkId = service.getInt("Onid");
                int streamId = service.getInt("Tsid");
                int serviceId = service.getInt("Sid");
                String serviceUrl = service.getString("MediaUri");
                channels.add(new Channel.Builder()
                        .setOriginalNetworkId(networkId)
                        .setTransportStreamId(streamId)
                        .setServiceId(serviceId)
                        .setAppLinkIntentUri(serviceUrl)
                        .build());
                if (DEBUG) Log.d(TAG, "IP Channel nid =" + networkId + "|Tsid = " + streamId + "|Sid = " + serviceId
                    + "|serviceUrl = " + serviceUrl);
            }
        } catch (Exception e) {
            Log.e(TAG, "parseToChannelList Exception = " + e.getMessage());
        }
        needUpdateChannelNumber = channels.size();
        Log.d(TAG, "parseIpChannelEnhancedDataToChannelList needUpdateChannelNumber = " + needUpdateChannelNumber);
        return needUpdateChannelNumber;
    }

    private int parseOppAndCLMIpChannelEnhancedDataToChannelList(JSONObject ipChannelData, List<Channel> channels) {
        int needUpdateChannelNumber = 0;
        if (null == ipChannelData) {
            Log.e(TAG, "parseOppAndCLMIpChannelEnhancedDataToChannelList can't get channel enhanced data");
            return needUpdateChannelNumber;
        }
        try {
            int vnid = ipChannelData.getInt("ondemand_vnid");
            int virtualNetworkId = ipChannelData.getInt("virtual_network_id");
            JSONArray ipChannelArray = ipChannelData.getJSONArray("ip_service_details");
            if ((null == ipChannelArray) || (0 == ipChannelArray.length())) {
                Log.e(TAG, "ipChannelArray length is 0 no ip channel array ");
                return needUpdateChannelNumber;
            }
            MessageDigest messageDigest = getMd5Sum();
            Log.d(TAG, "IP Channel number : " + ipChannelArray.length());
            for (int i = 0; i < ipChannelArray.length(); i ++) {
                JSONObject ipChannelInfo = ipChannelArray.getJSONObject(i);
                if (null == ipChannelInfo) {
                    continue;
                }
                if (DEBUG) Log.d(TAG, "Index : " + i + " IP Channel info : " + ipChannelInfo);
                //prepare ip channel private data
                InternalProviderData data = new InternalProviderData();
                data.put("ondemand_vnid", vnid);
                data.put("virtual_network_id", virtualNetworkId);
                data.put("mds_service_name", ipChannelInfo.getString("mds_service_name"));
                data.put("service_type", ipChannelInfo.getString("service_type"));
                data.put("service_attributes", ipChannelInfo.getString("service_attributes"));
                data.put("channelType", ipChannelInfo.getInt("channelType"));
                String serviceType = TvContract.Channels.SERVICE_TYPE_OTHER;
                if (ipChannelInfo.getInt("channelType") == 0) {
                    serviceType = TvContract.Channels.SERVICE_TYPE_AUDIO_VIDEO;
                } else if (ipChannelInfo.getInt("channelType") == 1) {
                    serviceType = TvContract.Channels.SERVICE_TYPE_AUDIO;
                }

                data.put("idType", ipChannelInfo.getInt("idType"));
                data.put("ipBroadcastID", ipChannelInfo.getString("ipBroadcastID"));
                String linkedAppUrl = ipChannelInfo.getString("linkedAppUrl");
                data.put("linkedAppUrl", linkedAppUrl);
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
                channels.add(new Channel.Builder()
                        .setInputId(mInputId)
                        .setDisplayName(ipChannelInfo.getString("mds_service_name"))
                        .setDisplayNumber(String.format(Locale.ENGLISH, "%d", ipChannelInfo.getInt("Lcn")))
                        .setOriginalNetworkId(ipChannelInfo.getInt("Onid"))
                        .setTransportStreamId(ipChannelInfo.getInt("Tsid"))
                        .setServiceId(ipChannelInfo.getInt("Sid"))
                        .setSearchable(TextUtils.equals(ipChannelInfo.getString("service_attributes"), "Visible and selectable"))
                        .setInternalProviderData(data)
                        .setAppLinkIntentUri(linkedAppUrl)
                        .setServiceType(serviceType)
                        .setType(TvContract.Channels.TYPE_DVB_T)
                        .build());
            }

        } catch (Exception e) {
            Log.e(TAG, "parseOppAndCLMIpChannelEnhancedDataToChannelList Exception = " + e.getMessage());
        }
        needUpdateChannelNumber = channels.size();
        Log.d(TAG, "parseIpChannelEnhancedDataToChannelList needUpdateChannelNumber = " + needUpdateChannelNumber);
        return needUpdateChannelNumber;
    }

    private void cacheProviderChannel (ArrayMap<String, Long> channelsMap, String uniqueStrType) {
        Uri channelsUri = TvContract.buildChannelsUriForInput(DTVKIT_INPUTID);
        String[] projection = {Channels._ID, Channels.COLUMN_TYPE, Channels.COLUMN_ORIGINAL_NETWORK_ID, Channels.COLUMN_TRANSPORT_STREAM_ID, Channels.COLUMN_SERVICE_ID, Channels.COLUMN_DISPLAY_NUMBER};
        String selection = TvContract.Channels.COLUMN_TYPE + " =? OR " + TvContract.Channels.COLUMN_TYPE + " =? ";
        String [] selectionArgs = {"TYPE_DVB_T", "TYPE_DVB_T2"};

        ContentResolver resolver = mContext.getContentResolver();
        Cursor cursor = null;
        try {
            cursor = resolver.query(channelsUri, projection, selection, selectionArgs, null);
            while (cursor != null && cursor.moveToNext()) {
                long rowId = cursor.getLong(0);
                String uniqueStr = null;
                if (uniqueStrType.equals(KEY_NID_SID)) {
                    uniqueStr = getUniqueStrForChannel(cursor.getInt(2), cursor.getInt(4));//only use nid + service id check unique channel
                }
                else if (uniqueStrType.equals(KEY_NID_SID_LCN)) {
                    uniqueStr = getUniqueStrForChannel(cursor.getInt(2), cursor.getInt(4), cursor.getString(5));
                }
                else { // default use nid_sid
                    uniqueStr = getUniqueStrForChannel(cursor.getInt(2), cursor.getInt(4));//only use nid + service id check unique channel
                }
                channelsMap.put(uniqueStr, rowId);
                if (DEBUG) Log.d(TAG, "uniqueStr =" + uniqueStr + "|rowId = " + rowId);
            }
        } catch (Exception e) {
            Log.e(TAG, "cacheProviderChannel Exception = " + e.getMessage());
        } finally {
            if (cursor != null) {
                cursor.close();
            }
            if (DEBUG) Log.d(TAG, "cacheProviderChannel size =" + channelsMap.size());
        }
    }

    private void updateOrInsertChannelProvider(List<Channel> channels, ArrayMap<String, Long> channelsMap, String uniqueStrType) {
        ArrayList<ContentProviderOperation> ops = new ArrayList<>();
        List<Channel> insertChannelList = new ArrayList<>();
        ContentValues values = new ContentValues();
        String channelUniqueStr = null;
        Log.d(TAG, "total channel size : " + channels.size());
        //need update channel
        for (Channel channel : channels) {
            if (uniqueStrType.equals(KEY_NID_SID)) {
                channelUniqueStr = getUniqueStrForChannel(channel.getOriginalNetworkId(), channel.getServiceId());
            }
            else if (uniqueStrType.equals(KEY_NID_SID_LCN)) {
                channelUniqueStr = getUniqueStrForChannel(channel.getOriginalNetworkId(), channel.getServiceId(), channel.getDisplayNumber());
            }
            else { // default use nid_sid
                 channelUniqueStr = getUniqueStrForChannel(channel.getOriginalNetworkId(), channel.getServiceId());
            }

            Long channelId = channelsMap.get(channelUniqueStr);
            if (DEBUG) {
                Log.d(TAG, "updateChannelProvider channelUniqueStr = " + channelUniqueStr + "|channelId = " + channelId
                    + "|link uri = " + channel.getAppLinkIntentUri() + "|link icon uri = " + channel.getAppLinkIconUri() + "|onDemand = " +channel.getOnDemand());
            }
            if (null != channelId) {
                values.put(Channels._ID, channelId);
                values.put(TvContract.Channels.COLUMN_APP_LINK_INTENT_URI, channel.getAppLinkIntentUri());
                values.put(TvContract.Channels.COLUMN_APP_LINK_ICON_URI, channel.getAppLinkIconUri());
                values.put(TvContract.Channels.COLUMN_INTERNAL_PROVIDER_FLAG1, channel.getOnDemand());
                InternalProviderData internalProviderData = channel.getInternalProviderData();
                if (null != internalProviderData) {
                    byte[] dataByte = internalProviderData.toString().getBytes();
                    if (dataByte != null && dataByte.length > 0) {
                        values.put(TvContract.Channels.COLUMN_INTERNAL_PROVIDER_DATA, dataByte);
                    }
                }
                ops.add(ContentProviderOperation.newUpdate(
                                    TvContract.buildChannelUri(channelId))
                                    .withValues(values)
                                    .build());
                channelsMap.remove(channelUniqueStr);
                values.clear();
            } else {
                insertChannelList.add(channel);
            }
        }
        //need insert new channel
        int notInsertChannelCount = 0;
        if (insertChannelList.size() > 0) {
            for (Channel channel : insertChannelList) {
                if (null == channel.getInputId()) {
                    notInsertChannelCount++;
                    continue;
                }
                if (DEBUG) {
                    Log.d(TAG, "insert channel = " +  channel.getOriginalNetworkId() + "-" + channel.getServiceId());
                }
                values.putAll(channel.toContentValues());
                ops.add(ContentProviderOperation.newInsert(
                                    TvContract.Channels.CONTENT_URI)
                                    .withValues(values)
                                    .build());
            }
        }

        Log.d(TAG, "insert channel size : " + (insertChannelList.size() - notInsertChannelCount));

        ContentResolver resolver = mContext.getContentResolver();
        for (int i = 0; i < ops.size(); i += BATCH_OPERATION_COUNT) {
            int toIndex =
                    (i + BATCH_OPERATION_COUNT) > ops.size()
                            ? ops.size()
                            : (i + BATCH_OPERATION_COUNT);
            ArrayList<ContentProviderOperation> batchOps =
                    new ArrayList<>(ops.subList(i, toIndex));
            if (DEBUG) {
                Log.d(TAG, "syncToDb from fromIndex " + i + " to " + toIndex);
            }
            try {
                resolver.applyBatch(TvContract.AUTHORITY, batchOps);
            } catch (Exception e) {
                Log.e(TAG, "syncToDb Failed = " + e.getMessage());
            }
        }
        ops.clear();
    }

    private void updateChannelProvider(List<Channel> channels, ArrayMap<String, Long> channelsMap) {
        ArrayList<ContentProviderOperation> ops = new ArrayList<>();
        ContentValues values = new ContentValues();
        String channelUniqueStr = null;
        for (Channel channel : channels) {
            channelUniqueStr = getUniqueStrForChannel(channel.getOriginalNetworkId(), channel.getServiceId());
            Long channelId = channelsMap.get(channelUniqueStr);
            if (DEBUG) {
                Log.d(TAG, "updateChannelProvider channelUniqueStr = " + channelUniqueStr + "|channelId = " + channelId
                    + "|link uri = " + channel.getAppLinkIntentUri() + "|link icon uri = " + channel.getAppLinkIconUri() + "|onDemand = " +channel.getOnDemand());
            }
            if (null != channelId) {
                values.put(Channels._ID, channelId);
                values.put(TvContract.Channels.COLUMN_APP_LINK_INTENT_URI, channel.getAppLinkIntentUri());
                values.put(TvContract.Channels.COLUMN_APP_LINK_ICON_URI, channel.getAppLinkIconUri());
                values.put(TvContract.Channels.COLUMN_INTERNAL_PROVIDER_FLAG1, channel.getOnDemand());
                ops.add(ContentProviderOperation.newUpdate(
                                    TvContract.buildChannelUri(channelId))
                                    .withValues(values)
                                    .build());
                channelsMap.remove(channelUniqueStr);
                values.clear();
            }
        }

        ContentResolver resolver = mContext.getContentResolver();
        for (int i = 0; i < ops.size(); i += BATCH_OPERATION_COUNT) {
            int toIndex =
                    (i + BATCH_OPERATION_COUNT) > ops.size()
                            ? ops.size()
                            : (i + BATCH_OPERATION_COUNT);
            ArrayList<ContentProviderOperation> batchOps =
                    new ArrayList<>(ops.subList(i, toIndex));
            if (DEBUG) {
                Log.d(TAG, "updateChannels from fromIndex " + i + " to " + toIndex);
            }
            try {
                resolver.applyBatch(TvContract.AUTHORITY, batchOps);
            } catch (Exception e) {
                Log.e(TAG, "updateChannels Failed = " + e.getMessage());
            }
        }
        ops.clear();
        //debugShowInfo();
    }

    private String getUniqueStrForChannel(int originalNetworkId, int serviceId) {
        String uniqueStr = String.valueOf(originalNetworkId)  + "-" + String.valueOf(serviceId);
        return uniqueStr;
    }

    private String getUniqueStrForChannel(int originalNetworkId, int serviceId, String lcn) {
        String uniqueStr = String.valueOf(originalNetworkId)  + "-" + String.valueOf(serviceId) + "-" + lcn;
        return uniqueStr;
    }

    private void debugShowInfo() {
        Uri channelsUri = TvContract.buildChannelsUriForInput(DTVKIT_INPUTID);
            String[] projection = {Channels._ID, Channels.COLUMN_TYPE, Channels.COLUMN_ORIGINAL_NETWORK_ID, Channels.COLUMN_SERVICE_ID, Channels.COLUMN_APP_LINK_INTENT_URI, Channels.COLUMN_APP_LINK_ICON_URI};
            String selection = TvContract.Channels.COLUMN_TYPE + " =? OR " + TvContract.Channels.COLUMN_TYPE + " =? ";
            String [] selectionArgs = {"TYPE_DVB_T", "TYPE_DVB_T2"};
        ContentResolver resolver = mContext.getContentResolver();
        Cursor cursor = null;
        try {
            cursor = resolver.query(channelsUri, projection, selection, selectionArgs, null);
            while (cursor != null && cursor.moveToNext()) {
                long rowId = cursor.getLong(0);
                int netWorkId = cursor.getInt(2);
                int serviceId = cursor.getInt(3);
                String SeviceURL = cursor.getString(4);
                String MediaUri = cursor.getString(5);
                String uniqueStr = getUniqueStrForChannel(netWorkId, serviceId);
                if (DEBUG) Log.d(TAG, "debug for query uniqueStr =" + uniqueStr + "|SeviceURL = " + SeviceURL + "|MediaUri = " + MediaUri);
            }
        } catch (Exception e) {
            Log.e(TAG, "cacheProviderChannel Exception = " + e.getMessage());
        } finally {
            if (cursor != null) {
                cursor.close();
            }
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
}


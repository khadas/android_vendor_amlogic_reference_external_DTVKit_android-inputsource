/*
 * Copyright 2016 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 * Modifications copyright (C) 2018 DTVKit
 */

package com.droidlogic.dtvkit.companionlibrary.utils;

import android.content.ContentProviderOperation;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.media.tv.TvContentRating;
import android.media.tv.TvContract;
import android.media.tv.TvContract.Channels;
import android.net.Uri;
import android.os.AsyncTask;
import android.os.Build.VERSION;
import android.os.Build.VERSION_CODES;
import android.os.PersistableBundle;
import android.os.SystemProperties;
import android.text.TextUtils;
import android.util.ArrayMap;
import android.util.Log;
import android.util.LongSparseArray;
import android.util.Pair;

import com.droidlogic.dtvkit.companionlibrary.EpgSyncJobService;
import com.droidlogic.dtvkit.companionlibrary.model.Channel;
import com.droidlogic.dtvkit.companionlibrary.model.InternalProviderData;
import com.droidlogic.dtvkit.companionlibrary.model.Program;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.MalformedURLException;
import java.net.URL;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Static helper methods for working with {@link android.media.tv.TvContract}.
 */
public class TvContractUtils {
    private static final String TAG = "TvContractUtils";
    private static final boolean DEBUG = Log.isLoggable(TAG, Log.DEBUG);
    private static final int BATCH_OPERATION_COUNT = 60;

    private static final int SIGNAL_QPSK  = 1; // digital satellite
    private static final int SIGNAL_COFDM = 2; // digital terrestrial
    private static final int SIGNAL_QAM   = 4; // digital cable
    private static final int SIGNAL_ISDBT = 5;
    private static final int SIGNAL_DTMB = 6;
    private static final int SIGNAL_ANALOG = 8;
    private static final int SIGNAL_ATSC_T = 16;
    private static final int SIGNAL_ATSC_C = 64;
    private static final int ATV_VIDEO_STD_PAL  = 1;
    private static final int ATV_VIDEO_STD_NTSC = 2;
    private static final int ATV_VIDEO_STD_SECAM = 3;
    private static final Map<String, Object> CHANNEL_SETTINGS_DEFAULT;
    private static final Map<String, String> ATV_EXTRA_SETTINGS_DEFAULT;

    static {
        // tmp for ATsc/ISdb source
        CHANNEL_SETTINGS_DEFAULT = new HashMap<>();
        CHANNEL_SETTINGS_DEFAULT.put(Channel.KEY_SET_DISPLAYNUMBER, "0");
        CHANNEL_SETTINGS_DEFAULT.put(Channel.KEY_SET_DISPLAYNAME, "");
        // for source with atv
        ATV_EXTRA_SETTINGS_DEFAULT = new HashMap<>();
        ATV_EXTRA_SETTINGS_DEFAULT.put(Channel.KEY_AUDIO_OUT_MODE, "-1");
    }

    /**
     * Updates the list of available channels.
     *
     * @param context The application's context.
     * @param inputId The ID of the TV input service that provides this TV channel.
     * @param channels The updated list of channels.
     */
    public static boolean updateChannels(EpgSyncJobService context, String inputId,
            final List<Channel> channels, PersistableBundle extras) {
        // hold a map from Unique String to row ID for existing channels.
        ArrayList<Pair<String, Long>> channelMap = new ArrayList<>();
        // hold a map from Unique String to old InternalProviderData for existing channels.
        ArrayMap<String, ArrayMap<String, Object>> channelUseSettingValueMap = new ArrayMap<>();
        // Operations to execute
        ArrayList<ContentProviderOperation> ops = new ArrayList<>();
        LongSparseArray<String> checkData = new LongSparseArray<>();
        // different source
        ArrayList<String> sources = new ArrayList<>();
        // 0.find sources
        String syncSignalType = extras.getString(EpgSyncJobService.BUNDLE_KEY_SYNC_SEARCHED_SIGNAL_TYPE, "full");
        String searchMode = extras.getString(EpgSyncJobService.BUNDLE_KEY_SYNC_SEARCHED_MODE, null);
        int hybridTvMode = extras.getInt(EpgSyncJobService.BUNDLE_KEY_SYNC_HYBRID_MODE, 0);
        boolean syncCurrent = !TextUtils.equals("full", syncSignalType);
        boolean updateDb = true;
        if (syncCurrent) {
            Log.i(TAG, "searchMode:" + searchMode);
            Log.i(TAG, "hybridTvMode:" + hybridTvMode);
            Log.i(TAG, "syncCurrent true, inputId:" + inputId);
            if (TextUtils.isEmpty(inputId)) {
                return false;
            }
            if (hybridTvMode == 2) {
                sources.add(syncSignalType);
                sources.add("ATV");
            } else if (hybridTvMode == 1) {
                sources.add("ATV");
            } else {
                sources.add(syncSignalType);
            }
        } else {
            sources.add("DVB-T");
            sources.add("DVB-C");
            sources.add("DVB-S");
            sources.add("ISDB-T");
            sources.add("ATSC-T");
            sources.add("ATSC-C");
            sources.add("DTMB");
            sources.add("ATV");
        }

        for (String source : sources) {
            if (!syncCurrent) {
                inputId = context.getTvInputId(dvbSourceToInt(source));
            }
            // 1.first get existed channels in tv.db
            cacheRelatedChannel(channelMap, checkData, channelUseSettingValueMap, context, inputId,
                    source, extras);
            // 2.find new channel and channels that need to be updated
            handleUpdateOrInsert(ops, channelMap, checkData, channelUseSettingValueMap, context, inputId,
                    channels.stream()
                            .filter(channel -> source.equals(toSignalType(channel.getType())))
                            .collect(Collectors.toList()), source, extras);
            // 3.delete channels that no need
            handleChannelDelete(ops, channelMap, context);
            // 4.delete old programs
            if (TextUtils.equals(EpgSyncJobService.BUNDLE_VALUE_SYNC_SEARCHED_MODE_AUTO, searchMode)) {
                handleProgramDelete(context, source);
            }
            channelMap.clear();
            channelUseSettingValueMap.clear();
            checkData.clear();
        }
        //5.deal insert or update channels to tv.db
        syncToDb(ops, context);

        if (ops.isEmpty()) {
            updateDb = false;
        }

        //notify immediately as livetv may be in background and android r sends such contentprovider notification after 10s in ContentService
        if (!ops.isEmpty()) {
            context.getContentResolver().notifyChange(Channels.CONTENT_URI, null, 1 << 15/*ContentResolver.NOTIFY_NO_DELAY*/);
        }
        ops.clear();
        return updateDb;
    }

    //1.first get existed channels in tv.db
    private static void cacheRelatedChannel(
            ArrayList<Pair<String, Long>> channelMap, LongSparseArray<String> checkData,
            ArrayMap<String, ArrayMap<String, Object>> channelUseSettingValueMap, Context context,
            String inputId, String signalType, PersistableBundle extras) {
        Uri channelsUri = TvContract.buildChannelsUriForInput(inputId);
        String[] projection = {
                Channels._ID, Channels.COLUMN_TYPE, Channels.COLUMN_ORIGINAL_NETWORK_ID,
                Channels.COLUMN_TRANSPORT_STREAM_ID, Channels.COLUMN_SERVICE_ID,
                Channels.COLUMN_DISPLAY_NAME, Channels.COLUMN_DISPLAY_NUMBER,
                Channels.COLUMN_APP_LINK_ICON_URI, Channels.COLUMN_APP_LINK_INTENT_URI,
                Channels.COLUMN_INTERNAL_PROVIDER_DATA,
                Channels.COLUMN_SCRAMBLED};
        String searchMode = extras.getString(EpgSyncJobService.BUNDLE_KEY_SYNC_SEARCHED_MODE, null);
        ContentResolver resolver = context.getContentResolver();

        String sector = " OR " + TvContract.Channels.COLUMN_TYPE + " =? ";
        StringBuilder selection = new StringBuilder(Channels.COLUMN_TYPE + " =? ");
        String[] selectionArgs = TvContractUtils.searchSignalTypeToSelectionArgs(signalType);
        if (selectionArgs != null) {
            int length = selectionArgs.length - 1;
            while (length > 0) {
                selection.append(sector);
                length--;
            }
        }
        try (Cursor cursor = resolver.query(channelsUri, projection, selection.toString(), selectionArgs, null)) {
            InternalProviderData internalProviderData = null;
            String displayName = null;
            String displayNumber = null;
            String linkIconUri = null;
            String linkIntentUri = null;
            while (cursor != null && cursor.moveToNext()) {
                long rowId = cursor.getLong(0);
                String channelType = cursor.getString(1);
                int originalNetworkId = cursor.getInt(2);
                int transportStreamId = cursor.getInt(3);
                int serviceId = cursor.getInt(4);
                displayName = cursor.getString(5);
                displayNumber = cursor.getString(6);
                linkIconUri = cursor.getString(7);
                linkIntentUri = cursor.getString(8);
                int type = cursor.getType(9);//InternalProviderData type
                int frequency = 0;
                if (type == Cursor.FIELD_TYPE_BLOB) {
                    byte[] internalProviderByteData = cursor.getBlob(9);
                    if (internalProviderByteData != null) {
                        internalProviderData = new InternalProviderData(internalProviderByteData, signalType);
                    }
                } else {
                    if (DEBUG) Log.i(TAG, "COLUMN_INTERNAL_PROVIDER_DATA other type");
                }
                if (internalProviderData != null) {
                    checkData.put(rowId, (String) internalProviderData.get("md5"));
                    try {
                        frequency = Integer.parseInt((String)internalProviderData.get(Channel.KEY_FREQUENCY));
                    } catch (Exception e) {
                        Log.d(TAG, "cacheRelatedChannel no frequency info Exception = " + e.getMessage());
                    }

                    //frequency = Integer.parseInt((String) internalProviderData.get(Channel.KEY_FREQUENCY));
                    String rawDisplayNumber = (String) internalProviderData.get(Channel.KEY_RAW_DISPLAYNUMBER);
                    String rawDisplayName = (String) internalProviderData.get(Channel.KEY_RAW_DISPLAYNAME);
                    if (!TextUtils.equals(rawDisplayNumber, displayNumber)) {
                        internalProviderData.put(Channel.KEY_SET_DISPLAYNUMBER, displayNumber);
                    }
                    if (!TextUtils.equals(rawDisplayName, displayName)) {
                        internalProviderData.put(Channel.KEY_SET_DISPLAYNAME, displayName);
                    }
                    if (!TextUtils.isEmpty(linkIconUri)) {
                        internalProviderData.put(Channels.COLUMN_APP_LINK_ICON_URI, linkIconUri);
                    }
                    if (!TextUtils.isEmpty(linkIntentUri)) {
                        internalProviderData.put(Channels.COLUMN_APP_LINK_INTENT_URI, linkIntentUri);
                    }
                }
                int scrambled = cursor.getInt(10);
                String uniqueStr = getUniqueStrForChannel(internalProviderData, channelType,
                        originalNetworkId, transportStreamId, serviceId, scrambled);
                channelMap.add(new Pair<>(uniqueStr, rowId));

                // cache private data
                boolean cachePrivateData = false;
                if (EpgSyncJobService.BUNDLE_VALUE_SYNC_SEARCHED_MODE_UPDATE.equals(searchMode)) {
                    cachePrivateData = true;
                } else if (EpgSyncJobService.BUNDLE_VALUE_SYNC_SEARCHED_MODE_MANUAL.equals(searchMode)) {
                    if (TvContract.Channels.TYPE_DVB_S.equals(EpgSyncJobService.getChannelTypeFilter())) {
                        String frequencies = extras.getString(EpgSyncJobService.BUNDLE_KEY_SYNC_SEARCHED_FREQUENCY);
                        if (!TextUtils.isEmpty(frequencies)) {
                            String[] freq_str = frequencies.split(" ");
                            boolean found = false;
                            for (String s : freq_str) {
                                if ((frequency != 0 && TextUtils.isDigitsOnly(s) && Integer.parseInt(s) == frequency)) {
                                    found = true;
                                    break;
                                }
                            }
                            if (!found) {
                                cachePrivateData = true;
                            }
                        } else /* TKGS update */{
                            cachePrivateData = true;
                        }
                    } else {
                        int searchFrequency = extras.getInt(EpgSyncJobService.BUNDLE_KEY_SYNC_SEARCHED_FREQUENCY, 0);
                        if (frequency != 0 && Math.abs(searchFrequency - frequency) > 500000 /* diff below 500KHz */) {
                            cachePrivateData = true;
                        }
                    }
                } else if (!EpgSyncJobService.BUNDLE_VALUE_SYNC_SEARCHED_MODE_AUTO.equals(searchMode)) {
                    cachePrivateData = true;
                }
                if (cachePrivateData) {
                    saveRawUseSettingValuesToMap(uniqueStr, signalType,
                            channelUseSettingValueMap, internalProviderData);
                } else if (TextUtils.equals(signalType, "ATV")) {
                    setAtvAudioOutModePrefs(context, uniqueStr, -1);
                }
            }
            Log.i(TAG, "cacheRelated internalData size=" + channelUseSettingValueMap.size());
        } catch (Exception e) {
            Log.e(TAG, "updateChannels query Failed = " + e.getMessage());
        }
    }

    //2.find new channel and channels that need to be updated
    private static void handleUpdateOrInsert(
            ArrayList<ContentProviderOperation> ops, ArrayList<Pair<String, Long>> channelMap,
            LongSparseArray<String> checkData,
            ArrayMap<String, ArrayMap<String, Object>> channelUseSettingValueMap, Context context,
            String inputId, List<Channel> channels, String signalType, PersistableBundle extras) {
        int numberToUpdate = 0;
        int numberToStable = 0;
        int numberToInsert = 0;
        String searchMode = extras.getString(EpgSyncJobService.BUNDLE_KEY_SYNC_SEARCHED_MODE, null);
        // If a channel exists, update it. If not, insert a new one.
        int oldDbCount = channelMap.size();
        int newChannelSeq = 0;
        for (Channel channel : channels) {
            ContentValues values = new ContentValues();
            values.put(Channels.COLUMN_INPUT_ID, inputId);
            values.putAll(channel.toContentValues());
            // If some required fields are not populated, the app may crash, so defaults are used
            if (channel.getPackageName() == null) {
                // If channel does not include package name, it will be added
                values.put(Channels.COLUMN_PACKAGE_NAME, context.getPackageName());
            }
            if (channel.getInputId() == null) {
                // If channel does not include input id, it will be added
                values.put(Channels.COLUMN_INPUT_ID, inputId);
            }
            if (channel.getType() == null) {
                // If channel does not include type it will be added
                values.put(Channels.COLUMN_TYPE, Channels.TYPE_OTHER);
            }

            String channelType = channel.getType();
            int originalNetworkId = channel.getOriginalNetworkId();
            int transportStreamId = channel.getTransportStreamId();
            int serviceId = channel.getServiceId();
            String displayNumber = channel.getDisplayNumber();
            int scrambled = channel.getScrambled();
            InternalProviderData internalProviderData;
            internalProviderData = channel.getInternalProviderData();
            String uniqueStr = getUniqueStrForChannel(internalProviderData, channelType,
                    originalNetworkId, transportStreamId, serviceId, scrambled);
            Long rowId = null;
            if (EpgSyncJobService.BUNDLE_VALUE_SYNC_SEARCHED_MODE_AUTO.equals(searchMode)) {
                // need to remove all old channels
            } else {
                if (signalType.contains("ISDB") || signalType.contains("ATSC")) {
                    // just update, no need to consider order list
                    Iterator<Pair<String, Long>> iterator = channelMap.iterator();
                    while (iterator.hasNext()) {
                        Pair<String, Long> pair = iterator.next();
                        if (uniqueStr.equals(pair.first)) {
                            rowId = pair.second;
                            iterator.remove();
                        }
                    }
                } else if (newChannelSeq < oldDbCount) {
                    // only get first of channelMap is OK, because it is ordered list
                    String oldUniqueStr = channelMap.get(0).first;
                    if (DEBUG) {
                        Log.i(TAG, "uniqueStr=" + uniqueStr + ", oldUniqueStr=" + oldUniqueStr
                            + ", " + TextUtils.equals(uniqueStr, oldUniqueStr));
                    }
                    if (TextUtils.equals(uniqueStr, oldUniqueStr)) {
                        rowId = channelMap.get(0).second;
                        channelMap.remove(0);
                        newChannelSeq++;
                    } else {
                        // when find first different channel, remove all remaining channels
                        Log.i(TAG, "_ID=" + channelMap.get(0).second + ","
                                + oldUniqueStr + "in db is first different from " + uniqueStr
                                + ", keep number=" + newChannelSeq);
                        newChannelSeq = Integer.MAX_VALUE;
                    }
                }
            }
            ArrayMap<String, Object> singleUserSettings = channelUseSettingValueMap.get(uniqueStr);
            if (singleUserSettings != null && !singleUserSettings.isEmpty()) {
                if (DEBUG) {
                    Log.d(TAG, String.format("Mapping %s to %d", uniqueStr, rowId));
                }
                restoreRawUseSettingValuesToInternalProviderData(uniqueStr, signalType, channelUseSettingValueMap, internalProviderData);
            }

            byte[] dataByte = internalProviderData.toString().getBytes();
            if (dataByte != null && dataByte.length > 0) {
                values.put(TvContract.Channels.COLUMN_INTERNAL_PROVIDER_DATA, dataByte);
            } else {
                values.putNull(TvContract.Channels.COLUMN_INTERNAL_PROVIDER_DATA);
            }
            if (rowId == null) {
                numberToInsert++;
                ops.add(ContentProviderOperation.newInsert(
                                    TvContract.Channels.CONTENT_URI)
                                    .withValues(values)
                                    .build());
                if (DEBUG) {
                    Log.d(TAG, "Adding channel " + channel.getDisplayName());
                }
            } else {
                if (null == searchMode) {
                    if (DEBUG) Log.d(TAG, "not update fvp data if not channel search update");
                    values.remove(TvContract.Channels.COLUMN_APP_LINK_ICON_URI);
                    values.remove(TvContract.Channels.COLUMN_APP_LINK_INTENT_URI);
                }
                try {
                    if (!EpgSyncJobService.BUNDLE_VALUE_SYNC_SEARCHED_MODE_MANUAL.equals(searchMode)) {
                        String oldHex = checkData.get(rowId);
                        String newHex = (String) channel.getInternalProviderData().get("md5");
                        if (oldHex != null && TextUtils.equals(oldHex, newHex)) {
                            numberToStable++;
                            continue;
                        }
                    }
                    // when dtvkit support rename, we can remove it
                    if (!signalType.contains("DVB")) {
                        if (singleUserSettings != null) {
                            if (singleUserSettings.containsKey(Channel.KEY_SET_DISPLAYNAME)) {
                                values.remove(Channels.COLUMN_DISPLAY_NAME);
                                Log.w(TAG, "updateChannels not update display name: "
                                        + singleUserSettings.get(Channel.KEY_SET_DISPLAYNAME));
                            }
                            if (singleUserSettings.containsKey(Channel.KEY_SET_DISPLAYNUMBER)) {
                                values.remove(Channels.COLUMN_DISPLAY_NUMBER);
                                Log.w(TAG, "updateChannels not update display number: "
                                        + singleUserSettings.get(Channel.KEY_SET_DISPLAYNUMBER));
                            }
                        }
                    }
                } catch (Exception ignored) {
                    // Log.w(TAG, "updateChannels not support md5 " + e.getMessage());
                }
                numberToUpdate++;
                values.put(Channels._ID, rowId);
                ops.add(ContentProviderOperation.newUpdate(
                                    TvContract.buildChannelUri(rowId))
                                    .withValues(values)
                                    .build());
                if (DEBUG) {
                    Log.d(TAG, "Updating channel " + channel.getDisplayName() + " _ID=" + rowId);
                }
            }
        }
        if (numberToInsert != 0 || numberToUpdate != 0 || numberToStable != 0 || !channelMap.isEmpty()) {
            Log.i(TAG, "signalType: " + signalType
                    + ", numberToInsert:" + numberToInsert
                    + ", numberToStable:" + numberToStable
                    + ", numberToUpdate:" + numberToUpdate
                    + ", numberToDelete:" + channelMap.size());
        }
    }

    //3.delete channels that don't exist in DtvKit db anymore
    private static void handleChannelDelete(ArrayList<ContentProviderOperation> ops, ArrayList<Pair<String, Long>> channelMap, Context context) {
        for (Pair<String, Long> entry : channelMap) {
            Long rowId = entry.second;
            if (DEBUG) {
                Log.d(TAG, " handleChannelDelete add _ID=" + rowId);
            }
            setAtvAudioOutModePrefs(context, entry.first, -1);
            ops.add(ContentProviderOperation.newDelete(
                            TvContract.buildChannelUri(rowId))
                    .build());
        }
    }

    // 4.delete old programs
    private static void handleProgramDelete(Context context, String dvbSource) {
        ArrayList<Long> ids = new ArrayList<>();
        ContentResolver resolver = context.getContentResolver();
        try (Cursor cursor = resolver.query(TvContract.RecordedPrograms.CONTENT_URI,
                new String[]{TvContract.Programs._ID, TvContract.Programs.COLUMN_INTERNAL_PROVIDER_FLAG4},
                null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                do {
                    long rowId = cursor.getLong(0);
                    if (!cursor.isNull(1)) {
                        int source = cursor.getInt(1);
                        if (TvContractUtils.dvbSourceToInt(dvbSource) == source) {
                            ids.add(rowId);
                        }
                    }
                } while (cursor.moveToNext());
            }
        } catch (Exception e) {
            Log.e(TAG, "handleProgramDelete Failed = " + e.getMessage());
        }
        handleDelete(ids, context);
    }

    //5.deal insert or update channels to tv.db
    public static void syncToDb(ArrayList<ContentProviderOperation> ops, Context context) {
        ContentResolver resolver = context.getContentResolver();
        Log.d(TAG, "syncToDb Start size: " + ops.size());
        for (int i = 0; i < ops.size(); i += BATCH_OPERATION_COUNT) {
            int toIndex =
                    Math.min((i + BATCH_OPERATION_COUNT), ops.size());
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
        Log.d(TAG, "syncToDb End");
//        if (logos != null && !logos.isEmpty()) {
//            new InsertLogosTask(context).executeOnExecutor(AsyncTask.THREAD_POOL_EXECUTOR, logos);
//        }
    }

    private static void handleDelete(ArrayList<Long> ids, Context context) {
        ArrayList<ContentProviderOperation> deleteOps = new ArrayList<>();
        ContentResolver resolver = context.getContentResolver();
        for (Long rowId : ids) {
            if (DEBUG) {
                Log.d(TAG, " handleDelete add _ID=" + rowId);
            }
            deleteOps.add(ContentProviderOperation.newDelete(
                            TvContract.buildProgramUri(rowId))
                    .build());
        }
        for (int i = 0; i < deleteOps.size(); i += BATCH_OPERATION_COUNT) {
            int toIndex =
                    Math.min((i + BATCH_OPERATION_COUNT), deleteOps.size());
            ArrayList<ContentProviderOperation> batchOps =
                    new ArrayList<>(deleteOps.subList(i, toIndex));
            if (DEBUG) {
                Log.d(TAG, "handleDelete from fromIndex " + i + " to " + toIndex);
            }
            try {
                resolver.applyBatch(TvContract.AUTHORITY, batchOps);
            } catch (Exception e) {
                Log.e(TAG, "handleDelete Failed = " + e.getMessage());
            }
        }
        deleteOps.clear();
    }

    //cache use settings
    private static void saveRawUseSettingValuesToMap(String uniqueKey, String signalType,
            ArrayMap<String, ArrayMap<String, Object>> map, InternalProviderData internalProviderData) {
        if (signalType.startsWith("DVB")) {
            return;
        }
        if (uniqueKey == null || map == null || internalProviderData == null) {
            Log.d(TAG, "saveRawUseSettingValuesToMap USER_SETTING_FLAG and USER_SETTING_FLAG_DEFAULT are not same length or null container");
            return;
        }
        Object tempStr = null;
        ArrayMap<String, Object> child = new ArrayMap<>();
        for (Map.Entry <String, Object> entry: CHANNEL_SETTINGS_DEFAULT.entrySet()) {
            try {
                tempStr = internalProviderData.get(entry.getKey());
            } catch (InternalProviderData.ParseException ignored) {
            }
            if (tempStr != null) {
                child.put(entry.getKey(), tempStr);
            }
            if (DEBUG) {
                Log.d(TAG, "saveRawUseSettingValuesToMap uniqueKey:" + uniqueKey + "," + child);
            }
        }
        map.put(uniqueKey, child);
    }

    //restore use settings
    private static void restoreRawUseSettingValuesToInternalProviderData(String uniqueKey, String signalType,
        ArrayMap<String, ArrayMap<String, Object>> map, InternalProviderData internalProviderData) {
        if (uniqueKey == null || map == null || internalProviderData == null) {
            Log.w(TAG, "null data");
            return;
        }
        if (signalType.startsWith("DVB")) {
            return;
        }
        Object tempStr = null;
        ArrayMap<String, Object> child = map.get(uniqueKey);
        if (child == null) {
            return;
        }

        for (Map.Entry <String, Object> entry: CHANNEL_SETTINGS_DEFAULT.entrySet()) {
            try {
                tempStr = child.get(entry.getKey());
                if (tempStr != null) {
                    internalProviderData.put(entry.getKey(), tempStr);
                }
            } catch (InternalProviderData.ParseException ignored) {
            }
        }
        if (tempStr != null) {
            Log.d(TAG, "restoreRawUseSettingValuesToInternalProviderData "
                    + uniqueKey + "->" + child);
        }
    }

    public static String getUniqueStrForChannel(InternalProviderData internalProviderData,
        String channelType, int originalNetworkId, int transportStreamId,
        int serviceId, int scrambled) {
        boolean isATv = Channels.TYPE_PAL.equals(channelType)
                || Channels.TYPE_NTSC.equals(channelType)
                || Channels.TYPE_SECAM.equals(channelType);
        StringBuilder result = new StringBuilder(channelType
                + "-" + originalNetworkId
                + "-" + transportStreamId
                + "-" + serviceId
                + "_" + scrambled);
        int tuneFreq = 0;
        String ciNumber = null;
        try {
            tuneFreq = Integer.parseInt((String)internalProviderData.get(Channel.KEY_FREQUENCY));
            ciNumber = (String) internalProviderData.get(Channel.KEY_CHANNEL_CI_NUMBER);
            result.append("-").append(ciNumber);
            if (isATv) {
                String signal = (String) internalProviderData.get("signal_type");
                tuneFreq += internalProviderData.getInt("fine_tune");
                result.append("-").append(signal);
            }
        } catch (Exception ignored) {}
        result = result.append("-").append((tuneFreq / 1000));
        if (DEBUG) {
            Log.d(TAG,  "getUniqueStrForChannel::" + result);
        }
        return result.toString();
    }

    /**
     * Builds a map of available channels.
     *
     * @param resolver Application's ContentResolver.
     * @param inputId The ID of the TV input service that provides this TV channel.
     * @return LongSparseArray mapping each channel's {@link TvContract.Channels#_ID} to the
     * Channel object.
     */
    public static LinkedList<Channel> buildChannelMap(ContentResolver resolver, String inputId,
            int frequency, String selection, String[] selectionArgs, long firstChannelId) {
        Uri uri = TvContract.buildChannelsUriForInput(inputId);
        LinkedList<Channel> channelList = new LinkedList<>();
        Channel firstChannel = null;
        try (Cursor cursor = resolver.query(uri, Channel.PROJECTION, selection, selectionArgs, null)) {
            if (cursor == null || cursor.getCount() == 0) {
                if (DEBUG) {
                    Log.d(TAG, "Cursor is null or found no results");
                }
                return null;
            }

            while (cursor.moveToNext()) {
                Channel nextChannel = Channel.fromCursor(cursor);
                if (firstChannelId == nextChannel.getId()) {
                    firstChannel = nextChannel;
                    continue;
                }
                if (frequency != -1 && nextChannel.getFrequency() == frequency) {
                    channelList.addFirst(nextChannel);
                } else {
                    channelList.add(nextChannel);
                }
            }
            if (firstChannel != null) {
                channelList.addFirst(firstChannel);
            }
        } catch (Exception e) {
            Log.d(TAG, "Content provider query: " + Arrays.toString(e.getStackTrace()));
            return null;
        }
        return channelList;
    }

    /**
     * Returns the {@link Channel} with specified channel URI.
     * @param resolver {@link ContentResolver} used to query database.
     * @param dvbUri URI of channel to play.
     * @return An channel object with specified dvbUri.
     */
    public static Channel getChannelWithDvbUri(ContentResolver resolver, String inputId, String dvbUri) {
        Channel channel = null;
        Uri uri = TvContract.buildChannelsUriForInput(inputId);
        if (TextUtils.isEmpty(dvbUri)) {
            return null;
        }
        try (Cursor cursor = resolver.query(
                uri, Channel.PROJECTION, null, null, null)) {
            if (cursor == null || cursor.getCount() == 0) {
                return null;
            }
            while (cursor.moveToNext()) {
                Channel nextChannel = Channel.fromCursor(cursor);
                InternalProviderData data = nextChannel.getInternalProviderData();
                if (data == null) {
                    continue;
                }
                String dvb = (String) data.get("dvbUri");
                if (dvbUri.equals(dvb)) {
                    channel = nextChannel;
                    break;
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "getChannelWithDvbUri ", e);
        }
        return channel;
    }

    /**
     * Returns the current list of channels your app provides.
     *
     * @param resolver Application's ContentResolver.
     * @return List of channels.
     */
    public static Channel getChannelById(ContentResolver resolver, long index) {
        // TvProvider returns programs in chronological order by default.
        try (Cursor cursor = resolver.query(Channels.CONTENT_URI, Channel.PROJECTION,
                Channels._ID + " =? ", new String[] { String.valueOf(index)}, null)) {
            if (cursor == null || cursor.getCount() == 0) {
                Log.w(TAG, "Unable to get channel id=" + index);
                return null;
            }
            if (cursor.moveToNext()) {
                return Channel.fromCursor(cursor);
            }
        } catch (Exception e) {
            Log.e(TAG, "Unable to get channel id=" + index + e.getMessage());
        }
        return null;
    }


    /**
     * Returns the current list of channels your app provides.
     *
     * @param resolver Application's ContentResolver.
     * @return List of channels.
     */
    public static List<Channel> getChannels(ContentResolver resolver, String inputId) {
        Uri uri = TvContract.buildChannelsUriForInput(inputId);
        List<Channel> channels = new ArrayList<>();
        // TvProvider returns programs in chronological order by default.
        try (Cursor cursor = resolver.query(uri, Channel.PROJECTION, null, null, null)) {
            if (cursor == null || cursor.getCount() == 0) {
                return channels;
            }
            while (cursor.moveToNext()) {
                channels.add(Channel.fromCursor(cursor));
            }
        } catch (Exception e) {
            Log.w(TAG, "Unable to get channels", e);
        }
        return channels;
    }

    /**
     * Returns the {@link Channel} with specified channel URI.
     * @param resolver {@link ContentResolver} used to query database.
     * @param channelUri URI of channel.
     * @return An channel object with specified channel URI.
     */
    public static Channel getChannel(ContentResolver resolver, Uri channelUri) {
        if (channelUri == null) {
            return null;
        }
        try (Cursor cursor = resolver.query(channelUri, Channel.PROJECTION, null, null, null)) {
            if (cursor == null || cursor.getCount() == 0) {
                Log.w(TAG, "No channel matches " + channelUri);
                return null;
            }
            cursor.moveToNext();
            return Channel.fromCursor(cursor);
        } catch (Exception e) {
            Log.w(TAG, "Unable to get the channel with URI " + channelUri, e);
            return null;
        }
    }

    /**
     * Returns the {@link Channel} with specified id.
     * @param resolver {@link ContentResolver} used to query database.
     * @param originalNetworkId of channel.
     * @param transportStreamId of channel.
     * @param serviceId of channel.
     * @return An channel object with specified id.
     */
    public static Channel getChannelByNetworkTransportServiceId(ContentResolver resolver,
        int originalNetworkId, int transportStreamId, int serviceId) {
        Channel result = null;
        try (Cursor cursor = resolver.query(Channels.CONTENT_URI, Channel.PROJECTION, null, null, null)) {
            if (cursor == null || cursor.getCount() == 0) {
                Log.w(TAG, "getChannelByNetworkTransportServiceId No channels");
                return null;
            }
            Channel channel;
            int networkId;
            int streamId;
            int service;
            while (cursor.moveToNext()) {
                channel = Channel.fromCursor(cursor);
                networkId = channel.getOriginalNetworkId();
                streamId = channel.getTransportStreamId();
                service = channel.getServiceId();
                if (networkId == originalNetworkId && streamId == transportStreamId && serviceId == service) {
                    result = channel;
                    break;
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "getChannelByNetworkTransportServiceId Exception " + e.getMessage());
        }
        return result;
    }

    public static Channel getAtscChannelByDisplayNumber(String inputId,
                                                        ContentResolver  resolver,
                                                        int major,
                                                        int minor) {
            Channel result = null;
            String displayNumber = major + "-" + minor;
            String selection = "(type = ? or type = ?) and display_number = ?";
            String[] selectionArgs =
                    new String[] {Channels.TYPE_ATSC_T, Channels.TYPE_ATSC_C, displayNumber};
            try (Cursor cursor = resolver.query(TvContract.buildChannelsUriForInput(inputId),
                    Channel.PROJECTION, selection, selectionArgs, null)) {
                if (cursor == null || cursor.getCount() == 0) {
                    Log.w(TAG, "getAtscChannelByDisplayNumber " + displayNumber + " No channels");
                    return null;
                }
                cursor.moveToNext();
                result = Channel.fromCursor(cursor);
            } catch (Exception e) {
                Log.w(TAG, "getAtscChannelByDisplayNumber Exception " + e.getMessage());
            }
            return result;
    }

    /**
     * Returns the current list of programs on a given channel.
     *
     * @param resolver Application's ContentResolver.
     * @param channelUri Channel's Uri.
     * @return List of programs.
     */
    public static List<Program> getPrograms(ContentResolver resolver, Uri channelUri) {
        if (channelUri == null) {
            return null;
        }
        Uri uri = TvContract.buildProgramsUriForChannel(channelUri);
        List<Program> programs = new ArrayList<>();
        // TvProvider returns programs in chronological order by default.
        try (Cursor cursor = resolver.query(uri, Program.PROJECTION, null, null, null)) {
            if (cursor == null || cursor.getCount() == 0) {
                return programs;
            }
            while (cursor.moveToNext()) {
                programs.add(Program.fromCursor(cursor));
            }
        } catch (Exception e) {
            Log.w(TAG, "Unable to get programs for " + channelUri, e);
        }
        return programs;
    }

    /**
     * Returns the program that is scheduled to be playing now on a given channel.
     *
     * @param resolver Application's ContentResolver.
     * @param channelUri Channel's Uri.
     * @return The program that is scheduled for now in the EPG.
     */
    public static Program getCurrentProgram(ContentResolver resolver, Uri channelUri) {
        List<Program> programs = getPrograms(resolver, channelUri);
        if (programs == null) {
            return null;
        }
        long nowMs = System.currentTimeMillis();
        for (Program program : programs) {
            if (program.getStartTimeUtcMillis() <= nowMs && program.getEndTimeUtcMillis() > nowMs) {
                return program;
            }
        }
        return null;
    }

    public static Program getCurrentProgramExt(ContentResolver resolver, Uri channelUri, long nowMs) {
        List<Program> programs = getPrograms(resolver, channelUri);
        if (programs == null) {
            return null;
        }
        for (Program program : programs) {
            if (program.getStartTimeUtcMillis() <= nowMs && program.getEndTimeUtcMillis() > nowMs) {
                return program;
            }
        }
        return null;
    }

    /**
     * Returns the program that is scheduled to be playing after a given program on a given channel.
     *
     * @param resolver Application's ContentResolver.
     * @param channelUri Channel's Uri.
     * @param currentProgram Program which plays before the desired program.If null, returns current
     *                       program
     * @return The program that is scheduled after given program in the EPG.
     */
    public static Program getNextProgram(ContentResolver resolver, Uri channelUri,
                                         Program currentProgram) {
        if (currentProgram == null) {
            return getCurrentProgram(resolver, channelUri);
        }
        List<Program> programs = getPrograms(resolver, channelUri);
        if (programs == null) {
            return null;
        }
        int currentProgramIndex = programs.indexOf(currentProgram);
        if (currentProgramIndex + 1 < programs.size()) {
            return programs.get(currentProgramIndex + 1);
        }
        return null;
    }

    private static void insertUrl(ContentResolver resolver, Uri contentUri, URL sourceUrl) {
        if (DEBUG) {
            Log.d(TAG, "Inserting " + sourceUrl + " to " + contentUri);
        }
        try (InputStream is = sourceUrl.openStream(); OutputStream os = resolver.openOutputStream(contentUri)) {
            copy(is, os);
        } catch (IOException ioe) {
            Log.e(TAG, "Failed to write " + sourceUrl + "  to " + contentUri, ioe);
        }
    }

    private static void copy(InputStream is, OutputStream os) throws IOException {
        byte[] buffer = new byte[1024];
        int len;
        while ((len = is.read(buffer)) != -1) {
            os.write(buffer, 0, len);
        }
    }

    /**
     * Parses a string of comma-separated ratings into an array of {@link TvContentRating}.
     *
     * @param commaSeparatedRatings String containing various ratings, separated by commas.
     * @return An array of TvContentRatings.
     */
    public static TvContentRating[] stringToContentRatings(String commaSeparatedRatings) {
        if (TextUtils.isEmpty(commaSeparatedRatings)) {
            return null;
        }
        String[] ratings = commaSeparatedRatings.split("\\s*,\\s*");
        TvContentRating[] contentRatings = new TvContentRating[ratings.length];
        for (int i = 0; i < contentRatings.length; ++i) {
            contentRatings[i] = TvContentRating.unflattenFromString(ratings[i]);
        }
        return contentRatings;
    }

    /**
     * Flattens an array of {@link TvContentRating} into a String to be inserted into a database.
     *
     * @param contentRatings An array of TvContentRatings.
     * @return A comma-separated String of ratings.
     */
    public static String contentRatingsToString(TvContentRating[] contentRatings) {
        if (contentRatings == null || contentRatings.length == 0) {
            return null;
        }
        final String DELIMITER = ",";
        StringBuilder ratings = new StringBuilder(contentRatings[0].flattenToString());
        for (int i = 1; i < contentRatings.length; ++i) {
            ratings.append(DELIMITER);
            ratings.append(contentRatings[i].flattenToString());
        }
        return ratings.toString();
    }

    private TvContractUtils() {
    }

    private static class InsertLogosTask extends AsyncTask<Map<Uri, String>, Void, Void> {
        private final ContentResolver mContentResolver;

        InsertLogosTask(Context context) {
            mContentResolver = context.getContentResolver();
        }

        @Override
        public Void doInBackground(Map<Uri, String>... logosList) {
            for (Map<Uri, String> logos : logosList) {
                for (Uri uri : logos.keySet()) {
                    try {
                        insertUrl(mContentResolver, uri, new URL(logos.get(uri)));
                    } catch (MalformedURLException e) {
                        Log.e(TAG, "Can't load " + logos.get(uri), e);
                    }
                }
            }
            return null;
        }
    }

    public static String getStringFromChannelInternalProviderData(Channel channel, String key, String defaultVal) {
        String result = defaultVal;
        try {
            if (channel != null) {
                InternalProviderData providerData = channel.getInternalProviderData();
                if (providerData != null) {
                    result = (String) providerData.get(key);
                }
            }
        } catch(Exception e) {
            Log.i(TAG, "getStringFromChannelInternalProviderData Exception " + e.getMessage());
        }
        return result;
    }

    public static boolean getBooleanFromChannelInternalProviderData(Channel channel, String key, boolean defaultVal) {
        boolean result = defaultVal;
        try {
            if (channel != null) {
                InternalProviderData providerData = channel.getInternalProviderData();
                if (providerData != null) {
                    result = Boolean.parseBoolean((String) providerData.get(key));
                }
            }
        } catch(InternalProviderData.ParseException e) {
            e.printStackTrace();
        }
        return result;
    }

    public static String toSignalType(String type) {
        switch (type) {
            case Channels.TYPE_DVB_T:
            case Channels.TYPE_DVB_T2:
                return "DVB-T";
            case Channels.TYPE_DVB_C:
            case Channels.TYPE_DVB_C2:
                return "DVB-C";
            case Channels.TYPE_DVB_S:
            case Channels.TYPE_DVB_S2:
                return "DVB-S";
            case Channels.TYPE_ISDB_T:
                return "ISDB-T";
            case Channels.TYPE_ISDB_C:
                return "ISDB-C";
            case Channels.TYPE_NTSC:
            case Channels.TYPE_PAL:
            case Channels.TYPE_SECAM:
                return "ATV";
            case Channels.TYPE_ATSC_T:
                return "ATSC-T";
            case Channels.TYPE_ATSC_C:
                return "ATSC-C";
            case Channels.TYPE_DTMB:
                return "DTMB";
            default:
                return type;
        }
    }

    /* in tis, use unified format with TvContract.Channels.TYPE_ */
    public static String searchSignalTypeToChannelType(String searchSignalType) {
        String result = TvContract.Channels.TYPE_OTHER;

        if (TextUtils.isEmpty(searchSignalType)) {
            return null;
        }
        switch (searchSignalType) {
            case "DVB-T":
            case "DVB_T":
                result = TvContract.Channels.TYPE_DVB_T;
                break;
            case "DVB-T2":
            case "DVB_T2":
                result = TvContract.Channels.TYPE_DVB_T2;
                break;
            case "DVB-C":
            case "DVB_C":
                result = TvContract.Channels.TYPE_DVB_C;
                break;
            case "DVB-C2":
            case "DVB_C2":
                result = TvContract.Channels.TYPE_DVB_C2;
                break;
            case "DVB-S":
            case "DVB_S":
                result = TvContract.Channels.TYPE_DVB_S;
                break;
            case "DVB-S2":
            case "DVB_S2":
                result = TvContract.Channels.TYPE_DVB_S2;
                break;
            case "ISDB-T":
            case "ISDB_T":
                result = TvContract.Channels.TYPE_ISDB_T;
                break;
            case "ISDB-C":
            case "ISDB_C":
                result = TvContract.Channels.TYPE_ISDB_C;
                break;
            case "ATSC-T":
            case "ATSC_T":
                result = TvContract.Channels.TYPE_ATSC_T;
                break;
            case "ATSC-C":
            case "ATSC_C":
                result = TvContract.Channels.TYPE_ATSC_C;
                break;
            case "ATV":
                result = TvContract.Channels.TYPE_PAL;
                break;
            case "DTMB":
                result = TvContract.Channels.TYPE_DTMB;
                break;
            default:
                break;
        }
        return result;
    }

    public static String[] searchSignalTypeToSelectionArgs(String searchSignalType) {
        if (TextUtils.isEmpty(searchSignalType)) {
            return null;
        }
        switch (searchSignalType) {
            case "DVB-T":
            case "DVB_T":
                return new String[]{Channels.TYPE_DVB_T, Channels.TYPE_DVB_T2};
            case "DVB-C":
            case "DVB_C":
                return new String[]{Channels.TYPE_DVB_C, Channels.TYPE_DVB_C2};
            case "DVB-S":
            case "DVB_S":
                return new String[]{Channels.TYPE_DVB_S, Channels.TYPE_DVB_S2};
            case "ISDB-T":
            case "ISDB_T":
                return new String[]{Channels.TYPE_ISDB_T};
            case "ISDB-C":
            case "ISDB_C":
                return new String[]{Channels.TYPE_ISDB_C};
            case "ATV":
                return new String[]{Channels.TYPE_NTSC, Channels.TYPE_PAL, Channels.TYPE_SECAM};
            case "ATSC-T":
                return new String[] {Channels.TYPE_ATSC_T};
            case "ATSC-C":
                return new String[] {Channels.TYPE_ATSC_C};
            case "DTMB":
                return new String[] {Channels.TYPE_DTMB};
            default:
                break;
        }
        return null;
    }

    public static String dvbSourceToChannelTypeString(int source) {
        String result = TvContract.Channels.TYPE_DVB_T;
        switch (source) {
            case SIGNAL_COFDM:
                result = TvContract.Channels.TYPE_DVB_T;
                break;
            case SIGNAL_QAM:
                result = TvContract.Channels.TYPE_DVB_C;
                break;
            case SIGNAL_QPSK:
                result = TvContract.Channels.TYPE_DVB_S;
                break;
            case SIGNAL_ISDBT:
                result = TvContract.Channels.TYPE_ISDB_T;
                break;
            case SIGNAL_ATSC_T:
                result = TvContract.Channels.TYPE_ATSC_T;
                break;
            case SIGNAL_ATSC_C:
                result = TvContract.Channels.TYPE_ATSC_C;
                break;
            case SIGNAL_ANALOG:
                result = TvContract.Channels.TYPE_PAL;
                break;
            case SIGNAL_DTMB:
                result = TvContract.Channels.TYPE_DTMB;
                break;
            default:
                break;
        }
        return result;
    }

    public static int dvbSourceToInt(String sourceName) {
        int source = 0;
        String handle = sourceName.replaceAll("-", "_");
        if (handle.contains("DVB_C")) {
            source = SIGNAL_QAM;
        } else if (handle.contains("DVB_T")) {
            source = SIGNAL_COFDM;
        } else if (handle.contains("DVB_S")) {
            source = SIGNAL_QPSK;
        } else if (handle.contains("ISDB_T")) {
            source = SIGNAL_ISDBT;
        } else if (handle.contains("ATSC_T")) {
            source = SIGNAL_ATSC_T;
        } else if (handle.contains("ATSC_C")) {
            source = SIGNAL_ATSC_C;
        } else if (handle.contains("ATV") || handle.contains("PAL")) {
            source = SIGNAL_ANALOG;
        } else if (handle.contains("DTMB")) {
            source = SIGNAL_DTMB;
        }
        return source;
    }

    public static String videoStdToType(int vStd) {
        String type;
        switch (vStd) {
            case ATV_VIDEO_STD_NTSC:
                type = TvContract.Channels.TYPE_NTSC;
                break;
            case ATV_VIDEO_STD_SECAM:
                type = TvContract.Channels.TYPE_SECAM;
                break;
            default:
                type = TvContract.Channels.TYPE_PAL;
        }
        return type;
    }

    public static boolean isATvMatchSource(int dvbSource, String tvType, int flag) {
        int intType = 6;
        if (dvbSource == SIGNAL_ISDBT) {
            if (TvContract.Channels.TYPE_ATSC_C.equals(tvType)) {
                intType = 7;
            } else {
                intType = 6;
            }
        } else if (dvbSource == SIGNAL_ATSC_T) {
            intType = 0;
        } else if (dvbSource == SIGNAL_ATSC_C) {
            intType = 1;
        } else {
            intType = 10;
        }
        return flag == intType;
    }

    /* tv_dtvkit_system in database.db is DVB-T format, NOT TYPE_DVB_T */
    public static String dvbSourceToDbString(int source) {
        String result = "DVB-T";

        switch (source) {
            case SIGNAL_COFDM:
                result = "DVB-T";
                break;
            case SIGNAL_QAM:
                result = "DVB-C";
                break;
            case SIGNAL_QPSK:
                result = "DVB-S";
                break;
            case SIGNAL_ISDBT:
                result = "ISDB-T";
                break;
            case SIGNAL_ATSC_T:
                result = "ATSC-T";
                break;
            case SIGNAL_ATSC_C:
                result = "ATSC-C";
                break;
            case SIGNAL_ANALOG:
                result = "ATV";
                break;
            case SIGNAL_DTMB:
                result = "DTMB";
                break;
            default:
                break;
        }
        return result;
    }

    private static final String ATV_MTS_SETTINGS_PREFS_NAME = "atv_mts_settings_pref";
    public static int getAtvAudioOutModePrefs(Context context, String key){
        SharedPreferences sp = context.getSharedPreferences(ATV_MTS_SETTINGS_PREFS_NAME, Context.MODE_PRIVATE);
        return sp.getInt(key, -1);
    }

    public static void setAtvAudioOutModePrefs(Context context, String key, int value){
        SharedPreferences sp = context.getSharedPreferences(ATV_MTS_SETTINGS_PREFS_NAME, Context.MODE_PRIVATE);
        SharedPreferences.Editor editor = sp.edit();
        if (value == -1) {
            editor.remove(key);
        } else {
            editor.putInt(key, value);
        }
        editor.apply();
    }

    public static String[] getSubRatings(String ratingSystemPrefix, int parentalRatingContentIndex) {
        String[] CONTENT_SUFFIX = {"D", "S", "V"};
        int[][] INDEX_MAP = {
                {},         // 0 -> null
                {0},        // 1 -> Drugs
                {2},        // 2 -> Violence
                {2, 0},     // 3 -> Violence & Drugs
                {1},        // 4 -> Sex
                {1, 0},     // 5 -> Sex & Drugs
                {2, 1},     // 6 -> Violence & Sex
                {2, 1, 0}   // 7 -> Violence & Sex & Drugs
        };
        if (parentalRatingContentIndex < 0 || parentalRatingContentIndex >= INDEX_MAP.length) {
            return new String[0];
        }
        int[] mapping = INDEX_MAP[parentalRatingContentIndex];
        String[] result = new String[mapping.length];
        for (int i = 0; i < mapping.length; i++) {
            result[i] = ratingSystemPrefix + "_" + CONTENT_SUFFIX[mapping[i]];
        }
        return result;
    }
}

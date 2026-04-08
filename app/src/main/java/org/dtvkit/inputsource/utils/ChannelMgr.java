/*
 * Copyright (C) 2015 The Android Open Source Project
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
 */

package org.dtvkit.inputsource.utils;

import android.content.ComponentName;
import android.content.ContentProviderOperation;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.media.tv.TvContract;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Log;

import com.droidlogic.dtvkit.companionlibrary.EpgSyncJobService;
import com.droidlogic.dtvkit.companionlibrary.model.Channel;
import com.droidlogic.dtvkit.companionlibrary.model.InternalProviderData;
import com.droidlogic.dtvkit.companionlibrary.model.Program;
import com.droidlogic.dtvkit.companionlibrary.utils.TvContractUtils;
import com.droidlogic.dtvkit.inputsource.DataManager;
import com.droidlogic.dtvkit.inputsource.DtvkitEpgSync;
import com.droidlogic.fragment.ParameterManager;

import org.droidlogic.dtvkit.DtvkitGlueClient;
import org.droidlogic.dtvkit.DtvkitHelper;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class ChannelMgr {
    private final String TAG = "ChannelMgr";
    private final Context mContext;
    private final DataManager mDataManager;
    public ChannelMgr(Context context) {
        mContext = context;
        mDataManager = new DataManager(context);
    }

    public synchronized boolean channelMgr(String cmd, String arguments) {
        Log.d(TAG, "channelMgr:" + cmd + "," + arguments);
        try {
            if ("editChannel".equals(cmd)) {
                JSONArray args = new JSONArray(arguments);
                DtvkitGlueClient.getInstance().request("ChanMgr." + cmd, args);
                editChannelInDB(args);
            } else if ("swapChannel".equals(cmd)) {
                JSONArray args = new JSONArray(arguments);
                if (args.length() != 4) {
                    Log.e(TAG, "invalid length:" + args.length());
                    return false;
                }
                DtvkitGlueClient.getInstance().request("ChanMgr." + cmd, args);
                swapChannelInDB(args.optLong(2), args.optLong(3));
            } else if ("moveChannel".equals(cmd)
                    || "resortChannels".equals(cmd)) {
                JSONArray args = new JSONArray(arguments);
                int source = 0;
                try {
                    source = args.getInt(0);
                    if ("moveChannel".equals(cmd)) {
                        args.remove(0);
                    }
                } catch (JSONException e) {
                    Log.w(TAG, "error:" + e.getMessage());
                }
                JSONObject object =
                        DtvkitGlueClient.getInstance().request("ChanMgr." + cmd, args);
                if ("moveChannel".equals(cmd)
                        && object.optBoolean("accepted")
                        && object.optInt("data") != 0) {
                    if (DtvkitHelper.getDtvSystem() != DtvkitHelper.DTV_SYS_DVB) {
                        moveChannels(args.getString(0), args.getString(args.length() - 1));
                    }
                } else {
                    Intent it = new Intent();
                    it.putExtra("inputId", EpgSyncJobService.DTVKIT_INPUTID);
                    it.putExtra(EpgSyncJobService.BUNDLE_KEY_SYNC_FROM, cmd);
                    Bundle parameters = new Bundle();
                    if (0 == source) {
                        parameters.putInt(EpgSyncJobService.BUNDLE_KEY_SYNC_HYBRID_MODE, 2);
                    } else if (ParameterManager.SIGNAL_ANALOG == source) {
                        parameters.putInt(EpgSyncJobService.BUNDLE_KEY_SYNC_HYBRID_MODE, 1);
                    } else {
                        parameters.putInt(EpgSyncJobService.BUNDLE_KEY_SYNC_HYBRID_MODE, 0);
                    }
                    it.putExtra(EpgSyncJobService.BUNDLE_KEY_SYNC_PARAMETERS, parameters);
                    ComponentName component = new ComponentName(mContext, DtvkitEpgSync.class);
                    it.setComponent(component);
                    mContext.startService(it);
                }
            } else if ("removeChannels".equals(cmd)) {
                JSONArray args = new JSONArray(arguments);
                DtvkitGlueClient.getInstance().request("ChanMgr." + cmd, args);
                mContext.getContentResolver().delete(
                        TvContract.buildChannelsUriForInput(EpgSyncJobService.DTVKIT_INPUTID),
                        null, null);
            } else {
                Log.e(TAG, "un-support cmd:" + cmd + ", " + arguments);
                return false;
            }
        } catch (Exception e) {
            Log.e(TAG, "error:" + e.getMessage());
            return false;
        }
        return true;
    }

    private boolean swapChannelInDB(long a1, long b1) {
        Channel first = TvContractUtils.getChannelById(mContext.getContentResolver(), a1);
        Channel second = TvContractUtils.getChannelById(mContext.getContentResolver(), b1);
        if (first == null || second == null) {
            return false;
        }
        String firstNumber = first.getDisplayNumber();
        String secondNumber = second.getDisplayNumber();
        ContentValues cv1 = first.toContentValues();
        cv1.remove(TvContract.Channels._ID);
        cv1.put(TvContract.Channels.COLUMN_DISPLAY_NUMBER, secondNumber);
        ContentValues cv2 = second.toContentValues();
        cv2.remove(TvContract.Channels._ID);
        cv2.put(TvContract.Channels.COLUMN_DISPLAY_NUMBER, firstNumber);
        ArrayList<ContentProviderOperation> updateOps = new ArrayList<>();
        Uri firstUri = ContentUris.withAppendedId(TvContract.Channels.CONTENT_URI, a1);
        Uri secondUri = ContentUris.withAppendedId(TvContract.Channels.CONTENT_URI, b1);
        updateOps.add(ContentProviderOperation.newUpdate(firstUri)
                .withValues(cv2)
                .build());
        updateOps.add(ContentProviderOperation.newUpdate(secondUri)
                .withValues(cv1)
                .build());
        // update programs
        List<Program> oldAPrograms = TvContractUtils.getPrograms(mContext.getContentResolver(), firstUri);
        ContentValues valuesA = new ContentValues();
        valuesA.put(TvContract.Programs.COLUMN_CHANNEL_ID, b1);
        for (Program program : oldAPrograms) {
            updateOps.add(ContentProviderOperation.newUpdate(
                            TvContract.buildProgramUri(program.getId()))
                    .withValues(valuesA)
                    .build());
        }
        List<Program> oldBPrograms = TvContractUtils.getPrograms(mContext.getContentResolver(), secondUri);
        ContentValues valuesB = new ContentValues();
        valuesB.put(TvContract.Programs.COLUMN_CHANNEL_ID, a1);
        for (Program program : oldBPrograms) {
            updateOps.add(ContentProviderOperation.newUpdate(
                            TvContract.buildProgramUri(program.getId()))
                    .withValues(valuesB)
                    .build());
        }
        TvContractUtils.syncToDb(updateOps, mContext);
        return true;
    }

    private void editChannelInDB(JSONArray array) {
        ArrayList<ContentProviderOperation> updateOps = new ArrayList<>();
        for (int i = 0; i < array.length(); i++) {
            try {
                JSONObject obj = new JSONObject(array.get(i).toString());
                int _id = obj.getInt("idx");
                Channel one = TvContractUtils.getChannelById(mContext.getContentResolver(), _id);
                if (one != null) {
                    InternalProviderData data = one.getInternalProviderData();
                    boolean dataChanged = false;
                    ContentValues cv = one.toContentValues();
                    if (obj.has("locked")) {
                        cv.put(TvContract.Channels.COLUMN_LOCKED, obj.optBoolean("locked") ? "1" : "0");
                        data.put(Channel.KEY_SET_LOCKED, obj.optBoolean("locked"));
                        dataChanged = true;
                    }
                    if (obj.has("skipped")) {
                        data.put(Channel.KEY_SET_SKIPPED, obj.optBoolean("skipped"));
                        data.put(Channel.KEY_SET_HIDDEN, obj.optBoolean("skipped") ? "1" : "0");
                        dataChanged = true;
                    }
                    if (obj.has("name")) {
                        cv.put(TvContract.Channels.COLUMN_DISPLAY_NAME, obj.optString("name"));
                        data.put(Channel.KEY_SET_DISPLAYNAME, obj.optString("name"));
                        dataChanged = true;
                    }
                    if (obj.has("fav_groups")) {
                        data.put(Channel.KEY_SET_FAV_GROUPS, obj.optInt("fav_groups"));
                        dataChanged = true;
                    }
                    if (dataChanged) {
                        byte[] dataByte = data.toString().getBytes();
                        cv.put(TvContract.Channels.COLUMN_INTERNAL_PROVIDER_DATA, dataByte);
                    }
                    if (obj.has("deleted")) {
                        if (obj.optBoolean("deleted")) {
                            updateOps.add(ContentProviderOperation.newDelete(
                                            ContentUris.withAppendedId(TvContract.Channels.CONTENT_URI, _id))
                                    .build());
                        }
                    } else {
                        updateOps.add(ContentProviderOperation.newUpdate(
                                        ContentUris.withAppendedId(TvContract.Channels.CONTENT_URI, _id))
                                .withValues(cv).build());
                    }
                }
            } catch (JSONException e) {
                Log.e(TAG, "error:" + e.getMessage());
            }
        }
        TvContractUtils.syncToDb(updateOps, mContext);
    }

    // get channel for current source
    private List<Channel> getChannels() {
        int dvbSource = 0;
        try {
            JSONObject jsonObject = DtvkitGlueClient.getInstance()
                    .request("Dvb.GetDvbSource", new JSONArray());
            if (jsonObject != null && jsonObject.optBoolean("accepted")) {
                dvbSource = jsonObject.optInt("data");
            }
        } catch (Exception ignored) {}
        List<Channel> channels = new ArrayList<>();
        Cursor cursor = null;
        String inputId = DtvkitEpgSync.getCurrentTvInputId();
        Uri uri = TvContract.buildChannelsUriForInput(inputId);
        String signalSelection = createQuerySelection(dvbSource);
        try {
            if (uri != null) {
                cursor = mContext
                        .getContentResolver()
                        .query(uri, Channel.PROJECTION, signalSelection, null, null);
            }
            if (cursor == null || cursor.getCount() == 0) {
                return channels;
            }
            int ATvFlag = 10;
            boolean ignoreDTv = false;
            if (dvbSource == ParameterManager.SIGNAL_ISDBT) {
                String dtvType = mDataManager.getStringParameters(DataManager.KEY_TV_DTV_TYPE);
                if (TextUtils.equals(TvContract.Channels.TYPE_ATSC_C, dtvType)) {
                    ATvFlag = 7;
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
                if (!nextChannel.isBrowsable()) {
                    continue;
                }
                if (Channel.isATV(nextChannel)) {
                    if (nextChannel.getAntennaType() == ATvFlag) {
                        channels.add(nextChannel);
                    }
                } else {
                    channels.add(nextChannel);
                }
            }
        } catch (Exception e) {
            Log.e(TAG, " " + e.getMessage());
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }
        channels.sort(ChannelSortUtil.DISPLAY_NUMBER_COMPARATOR);
        return channels;
    }

    private String createQuerySelection(int dvbSource) {
        String result = null;

        switch (dvbSource) {
            case ParameterManager.SIGNAL_ISDBT:
                result = "type=\"TYPE_ISDB_T\" or type=\"TYPE_PAL\" or type=\"TYPE_NTSC\" or type=\"TYPE_SECAM\"";
                break;
            case ParameterManager.SIGNAL_ATSC_C:
                result = "type=\"TYPE_ATSC_C\" or type=\"TYPE_PAL\" or type=\"TYPE_NTSC\" or type=\"TYPE_SECAM\"";
                break;
            case ParameterManager.SIGNAL_ATSC_T:
                result = "type=\"TYPE_ATSC_T\" or type=\"TYPE_PAL\" or type=\"TYPE_NTSC\" or type=\"TYPE_SECAM\"";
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

    // this used for ATsc/ISdb if dtvkit not support, logic same as Dvb
    /*
     * aaa (from) ----> bbb
     * bbb              ccc
     * ccc              aaa
     * ddd (to)   ----> ddd
     *
     * OR
     *
     * aaa (to) ---->   ddd
     * bbb              aaa
     * ccc              bbb
     * ddd (from) ----> ccc
     */
    // @Parameter: in array, last item to destination position.
    // for trunk, only first(from) and last(to) item is used.
    private void moveChannels(String playPath1, String playPath2) {
        List<Channel> channelList = getChannels();
        Channel fromChannel = null;
        Channel toChannel = null;
        try {
            for (Channel channel: channelList) {
                if (playPath1.startsWith("atv://")) {
                    if (playPath1.substring(6).equals(
                            String.valueOf(channel.getInternalProviderData().getInt("unikey")))) {
                        fromChannel = channel;
                    }
                } else {
                    String[] path1 = playPath1.split("//", 2);
                    String[] path2 = ((String) channel.getInternalProviderData().get("dvbUri")).split("//", 2);
                    if (path1[1].equals(path2[1])) {
                        fromChannel = channel;
                    }
                }
                if (playPath2.startsWith("atv://")) {
                    if (playPath2.substring(6).equals(
                            String.valueOf(channel.getInternalProviderData().getInt("unikey")))) {
                        toChannel = channel;
                    }
                } else {
                    String[] path1 = playPath2.split("//", 2);
                    String[] path2 = ((String) channel.getInternalProviderData().get("dvbUri")).split("//", 2);
                    if (path1[1].equals(path2[1])) {
                        toChannel = channel;
                    }
                }
            }
        } catch (InternalProviderData.ParseException e) {
            Log.e(TAG, "moveChannels parse error:" + e.getMessage());
        }
        if (fromChannel == null || toChannel == null) {
            Log.e(TAG, "moveChannels channel invalid");
            return;
        }
        ArrayList<ContentProviderOperation> updateOps = new ArrayList<>();
        int position1OfList = channelList.indexOf(fromChannel);
        int position2OfList = channelList.indexOf(toChannel);
        Log.i(TAG, "moveChannels pos from " + position1OfList
                + "(" + fromChannel.getDisplayNumber() + "," + fromChannel.getDisplayName()
                + " to " + position2OfList
                + "(" + toChannel.getDisplayNumber() + "," + toChannel.getDisplayName());
        if (position1OfList < position2OfList) {
            if (position1OfList + 1 == position2OfList) {
                // do nothing
                return;
            } else {
                String displayNumber;
                for (int i = position1OfList + 1; i < position2OfList; i++) {
                    displayNumber = channelList.get(i-1).getDisplayNumber();
                    Log.i(TAG, "pos=" + i + " => " + displayNumber);
                    ContentValues cv1 = new ContentValues();
                    cv1.put(TvContract.Channels.COLUMN_DISPLAY_NUMBER, displayNumber);
                    Uri updateUri = ContentUris.withAppendedId(TvContract.Channels.CONTENT_URI,
                            channelList.get(i).getId());
                    updateOps.add(ContentProviderOperation.newUpdate(updateUri)
                            .withValues(cv1)
                            .build());
                }
                displayNumber = channelList.get(position2OfList-1).getDisplayNumber();
                Log.i(TAG, "pos=" + (position1OfList) + " => " + displayNumber);
                ContentValues cv1 = new ContentValues();
                cv1.put(TvContract.Channels.COLUMN_DISPLAY_NUMBER, displayNumber);
                Uri updateUri = ContentUris.withAppendedId(TvContract.Channels.CONTENT_URI,
                        channelList.get(position1OfList).getId());
                updateOps.add(ContentProviderOperation.newUpdate(updateUri)
                        .withValues(cv1)
                        .build());
            }
        } else {
            String displayNumber = channelList.get(position2OfList).getDisplayNumber();
            Log.i(TAG, "pos=" + (position1OfList) + " => " + displayNumber);
            ContentValues cv = new ContentValues();
            cv.put(TvContract.Channels.COLUMN_DISPLAY_NUMBER, displayNumber);
            Uri updateUri = ContentUris.withAppendedId(TvContract.Channels.CONTENT_URI,
                    channelList.get(position1OfList).getId());
            updateOps.add(ContentProviderOperation.newUpdate(updateUri)
                    .withValues(cv)
                    .build());
            for (int i = position2OfList; i < position1OfList; i++) {
                displayNumber = channelList.get(i+1).getDisplayNumber();
                Log.i(TAG, "pos=" + i + " => " + displayNumber);
                ContentValues cv1 = new ContentValues();
                cv1.put(TvContract.Channels.COLUMN_DISPLAY_NUMBER, displayNumber);
                updateUri = ContentUris.withAppendedId(TvContract.Channels.CONTENT_URI,
                        channelList.get(i).getId());
                updateOps.add(ContentProviderOperation.newUpdate(updateUri)
                        .withValues(cv1)
                        .build());
            }
        }
        if (!updateOps.isEmpty()) {
            TvContractUtils.syncToDb(updateOps, mContext);
        }
    }

    public static class ChannelSortUtil {

        private static final Pattern DISPLAY_PATTERN =
                Pattern.compile("(\\d+)(?:[.-](\\d+))?");

        public static Comparator<Channel> DISPLAY_NUMBER_COMPARATOR =
                (c1, c2) -> compareDisplayNumber(
                        c1.getDisplayNumber(),
                        c2.getDisplayNumber()
                );

        private static int compareDisplayNumber(String d1, String d2) {
            int[] n1 = parse(d1);
            int[] n2 = parse(d2);
            int mainCompare = Integer.compare(n1[0], n2[0]);
            if (mainCompare != 0) {
                return mainCompare;
            }
            return Integer.compare(n1[1], n2[1]);
        }

        private static int[] parse(String displayNumber) {
            if (displayNumber == null) {
                return new int[]{Integer.MAX_VALUE, Integer.MAX_VALUE};
            }
            Matcher m = DISPLAY_PATTERN.matcher(displayNumber.trim());
            if (m.matches()) {
                int main = Integer.parseInt(m.group(1));
                int sub = m.group(2) != null ? Integer.parseInt(m.group(2)) : 0;
                return new int[]{main, sub};
            }
            return new int[]{Integer.MAX_VALUE, Integer.MAX_VALUE};
        }
    }
}

package com.droidlogic.dtvkit.inputsource.parental;

import com.droidlogic.dtvkit.inputsource.parental.RrtEvent;
import org.droidlogic.dtvkit.DtvkitGlueClient;
import android.media.tv.TvContentRating;
import android.content.ContentProviderOperation;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.text.TextUtils;
import android.util.Log;
import androidx.annotation.NonNull;
import java.util.ArrayList;
import java.util.List;
import java.util.HashMap;
import java.util.Map;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

public class Rrt5DataBaseManager {
    public static final String TAG = "Rrt5DataBaseManager";
    public static final boolean DEBUG = true;
    private static final int DOWNLOADABLE_REGION_ID = 5;

    //rrt5 provider key define
    public static final String COLUMN_MAJOR_NUMBER = "major_number";
    public static final String COLUMN_ORIGINAL_NETWORK_ID = "original_network_id";
    public static final String COLUMN_REGION_ID = "region_id";
    public static final String COLUMN_VERSION_NUM = "version_num";
    public static final String COLUMN_DIMENSION_NUM = "dimension_num";
    public static final String COLUMN_REGION5_NAME = "region5_name";
    public static final String COLUMN_DIMENSION_NAME = "dimension_name";
    public static final String COLUMN_VALUES_DEFINED = "values_defined";
    public static final String COLUMN_LEVEL_RATING_TEXT = "level_rating_text";
    public static final String COLUMN_RATING_DESC = "rating_desc";
    public final String[] PROJECTION = {
            COLUMN_REGION_ID,
            COLUMN_VERSION_NUM,
            COLUMN_DIMENSION_NUM,
            COLUMN_REGION5_NAME,
            COLUMN_DIMENSION_NAME,
            COLUMN_VALUES_DEFINED,
            COLUMN_LEVEL_RATING_TEXT,
            COLUMN_RATING_DESC
    };

    private final Context mContext;
    private final ContentResolver mContentResolver;
    private boolean mUpgrading = false;
    protected final Object mProcessLock = new Object();

    //receive rrtEvent
    private final List<RrtEvent> mRrtEvent = new ArrayList<>();
    private final Map<Integer, Map<Integer, String>> majorCnToDimsMap = new HashMap<>();
    private final Map<String, Integer> dimsNameToIdMap = new HashMap<>();
    private final Map<Integer, Map<String, Integer>> abbrevValueToIdMap = new HashMap<>();
    private final Map<String, Integer> rrNameToIdMap = new HashMap<>();

    private String mAuthority = "com.droidlogic.database";
    private String mTableName = "tv_rrt";
    private String mDomain = "com.android.tv";
    private final Uri mUri;

    //handle messages
    public final static int RESET_UPDATE = 0;

    //for some customers need save separate rrt5 info with different channe
    //enable this to match the requirements
    private final boolean CONFIG_STORE_RRT5_WITH_MAJOR_NUMBER = false;

    Handler handler = new Handler(Looper.getMainLooper()) {
        public void handleMessage(Message msg) {
            if (msg.what == RESET_UPDATE) {
                resetUpdateRrtWhenTimeout();
            }
        }
    };

    public Rrt5DataBaseManager(Context context) {
        mContext = context;
        mUri = Uri.parse("content://" + mAuthority + "/" + mTableName);
        Log.d(TAG, "mUri = " + mUri);
        mContentResolver = mContext.getContentResolver();
    }

    public Rrt5DataBaseManager(Context context, String domain, String authority, String table) {
        if (!TextUtils.isEmpty(authority))
            mAuthority = authority;
        if (!TextUtils.isEmpty(table))
            mTableName = table;
        if (!TextUtils.isEmpty(domain))
            mDomain = domain;
        mContext = context;
        mUri = Uri.parse("content://" + mAuthority + "/" + mTableName);
        mContentResolver = mContext.getContentResolver();
    }

    public String getRrt5Domain() {
        return mDomain;
    }

    public JSONObject getRrt5Event() {
        JSONArray args1 = new JSONArray();
        args1.put(0);
        JSONObject resultObj = null;
        try {
            resultObj = DtvkitGlueClient.getInstance().request("Atsc.getParentalControlDRRT", args1);
        } catch (Exception e) {
            Log.e(TAG, "Error during request: " + e.getMessage(), e);
        }
        if (resultObj != null) {
            Log.d(TAG, "rrt5 event resultObj:" + resultObj);
        } else {
            Log.d(TAG, "rrt5 event is null");
        }
        return resultObj;
    }

    public RrtEvent parseRrt5signal(JSONObject obj) {
        Log.i(TAG, "Received JSON: " + obj.toString());
        if (obj == null) {
            Log.i(TAG, "rrt5 obj is null");
            return null;
        }
        clearAllMaps();
        RrtEvent rrtEvent = new RrtEvent();
        /*List<String> dimsNames = new ArrayList<>();
        List<String> abbrevValues = new ArrayList<>();
        List<Integer> rvIds = new ArrayList<>();
        List<String> rrNames = new ArrayList<>();*/

        try {
            JSONObject dataObj = obj.optJSONObject("data");
            if (dataObj == null) {
                Log.e(TAG, "No 'data' key found in JSON");
                return null;
            }
            rrtEvent.rrtEnable = dataObj.optBoolean("rrt_enable", false);
            rrtEvent.rrtCount = dataObj.optInt("rrt_count", 0);
            JSONArray rrtArray = dataObj.optJSONArray("rrt");

            if (rrtArray != null) {
                rrtEvent.rrt = new ArrayList<>();
                for (int i = 0; i < rrtArray.length(); i++) {
                    JSONObject rrtObj = rrtArray.getJSONObject(i);
                    int rrId = rrtObj.getInt("rr_id");
                    if (rrId >= DOWNLOADABLE_REGION_ID) {
                        RrtEvent.Rrt rrt = new RrtEvent.Rrt();
                        rrt.rrId = rrtObj.getInt("rr_id");
                        rrt.rrName = rrtObj.getString("rr_name");
                        rrt.majorCn = rrtObj.getInt("major_cn");
                        rrt.dimsNum = rrtObj.getInt("dims_num");
                        //rrNames.add(rrt.rrName);
                        rrNameToIdMap.put(rrt.rrName, rrt.rrId);
                        JSONArray dimensionsArray = rrtObj.getJSONArray("dimensions");
                        rrt.dimensions = new ArrayList<>();
                        for (int j = 0; j < dimensionsArray.length(); j++) {
                            JSONObject dimensionObj = dimensionsArray.getJSONObject(j);
                            RrtEvent.Rrt.Dimension dimension = new RrtEvent.Rrt.Dimension();
                            dimension.dimsId = dimensionObj.getInt("dims_id");
                            dimension.dimsName = dimensionObj.getString("dims_name");
                            dimension.gradScale = dimensionObj.getInt("grad_scale");
                            dimension.valuesNum = dimensionObj.getInt("values_num");
                            dimsNameToIdMap.put(dimension.dimsName, dimension.dimsId);
                            majorCnToDimsMap
                                    .computeIfAbsent(rrt.majorCn, k -> new HashMap<>())
                                    .put(dimension.dimsId, dimension.dimsName);
                            //dimsNames.add(dimension.dimsName);
                            JSONArray ratingValuesArray = dimensionObj.getJSONArray("rating_value");
                            dimension.ratingValues = new ArrayList<>();
                            for (int k = 0; k < ratingValuesArray.length(); k++) {
                                JSONObject ratingValueObj = ratingValuesArray.getJSONObject(k);
                                RrtEvent.Rrt.Dimension.RatingValue ratingValue = new RrtEvent.Rrt.Dimension.RatingValue();
                                ratingValue.abbrevValue = ratingValueObj.getString("abbrev_value");
                                ratingValue.ratingLock = ratingValueObj.getBoolean("rating_lock");
                                ratingValue.ratingValue = ratingValueObj.getString("rating_value");
                                ratingValue.rvId = ratingValueObj.getInt("rv_id");
                                abbrevValueToIdMap
                                        .computeIfAbsent(dimension.dimsId, dimsKey  -> new HashMap<>())
                                        .put(ratingValue.abbrevValue, ratingValue.rvId);
                                //abbrevValues.add(ratingValue.abbrevValue);
                                //rvIds.add(ratingValue.rvId);
                                dimension.ratingValues.add(ratingValue);
                                //ratingValue.printRatingValueInfo();
                                //dimension.printDimensionInfo();
                            }
                            rrt.dimensions.add(dimension);
                            //rrt.printRrtInfo();
                        }
                        rrtEvent.rrt.add(rrt);
                        //rrtEvent.printRrtEventInfo();
                    }
                }
            }
            //getRrName(rrNames);
            Log.i(TAG, "RrtEvent populated: " + rrtEvent);
            return rrtEvent;
        }catch (JSONException e) {
            Log.e(TAG, "Failed to parse rrt5obj: " + e.getMessage(), e);
            return null;
        }
    }

    public int getDimsIdByName(String dimsName) {
        Integer dimsId = dimsNameToIdMap.get(dimsName);
        return (dimsId != null) ? dimsId : -1;
    }

    public int getRvIdByAbbrevValue(String abbrevValue) {
        if (abbrevValue == null) return -1;

        for (Map<String, Integer> innerMap : abbrevValueToIdMap.values()) {
            Integer rvId = innerMap.get(abbrevValue);
            if (rvId != null) {
                return rvId;
            }
        }
        return -1;
    }

    public int getRvIdByAbbrevValue(int dimsId, String abbrevValue) {
        if (abbrevValue == null) return -1;

        Map<String, Integer> innerMap = abbrevValueToIdMap.get(dimsId);
        if (innerMap != null) {
            for (Map.Entry<String, Integer> entry : innerMap.entrySet()) {
                if (entry.getKey().equals(abbrevValue)) {
                    return entry.getValue();
                }
            }
        }

        for (Map<String, Integer> map : abbrevValueToIdMap.values()) {
            for (Map.Entry<String, Integer> entry : map.entrySet()) {
                if (entry.getKey().equals(abbrevValue)) {
                    return entry.getValue();
                }
            }
        }
        return -1;
    }

    public int getRrIdByName(String rrNames) {
        Integer rrId = rrNameToIdMap.get(rrNames);
        return (rrId != null) ? rrId : -1;
    }

    /*public List<String> getRrName(List<String> rrName) {
        return rrName;
    }*/

    public String getAbbrevValueByRvId(Integer rvId) {
        if (rvId == null) return null;
        for (Map<String, Integer> innerMap : abbrevValueToIdMap.values()) {
            for (Map.Entry<String, Integer> entry : innerMap.entrySet()) {
                if (entry.getValue().equals(rvId)) {
                    return entry.getKey();
                }
            }
        }
        return null;
    }

    public String getDimsNameById(int dimsId) {
        for (Map.Entry<String, Integer> entry : dimsNameToIdMap.entrySet()) {
            if (entry.getValue().equals(dimsId)) {
                return entry.getKey();
            }
        }
        return null;
    }

    public String getDimsName(int majorCn, int dimsId) {
        Map<Integer, String> dimsMap = majorCnToDimsMap.get(majorCn);
        if (dimsMap == null) return null;
        return dimsMap.get(dimsId);
    }

    public int getmajorCnbyDimsId(int dimsId) {
        return majorCnToDimsMap.entrySet().stream()
                .filter(e -> e.getValue().containsKey(dimsId))
                .map(Map.Entry::getKey)
                .findFirst()
                .orElse(-1);
    }

    public void releaseResource() {
        preventUpdateTimeout(false);
        resetUpdateRrtWhenTimeout();
    }

    public String getMainRating(String system, int value) {
        //Log.i(TAG, "getMainRating, system is: " + system);
        String mainRating = null;
        String[] projection = {COLUMN_LEVEL_RATING_TEXT};
        String selection = COLUMN_DIMENSION_NAME + " = ? ";
        String[] selectionArgs = new String[]{system};
        Cursor cursor = null;
        try {
            cursor = mContentResolver.query(mUri, projection, selection, selectionArgs, null);
            if (cursor != null && cursor.moveToFirst()) {
                do {
                    mainRating = cursor.getString(cursor.getColumnIndex(COLUMN_LEVEL_RATING_TEXT));
                    int rvId = getRvIdByAbbrevValue(mainRating);
                    if (rvId == value)
                        return mainRating;
                } while (cursor.moveToNext());
            }
        } catch (Exception e) {
            e.printStackTrace();
        } finally {
            if (cursor != null)
                cursor.close();
        }
        return mainRating;
    }

    public int[] getRatingInfo(TvContentRating rating) {
        int rrId = 0;
        int dimsId = 0;
        int rvId = 0;
        int major_cn = -1;
        int[] resultArray = new int[4];

        String ratingSystem = rating.getRatingSystem();
        String mainRating = rating.getMainRating();
        String[] projection = {COLUMN_REGION_ID};
        String selection = COLUMN_REGION_ID + " LIKE ? ";
        String[] selectionArgs = new String[]{"%"};
        Cursor cursor = null;

        try {
            cursor = mContentResolver.query(mUri, projection, selection, selectionArgs, null);
            if (cursor != null && cursor.moveToFirst()) {
                do {
                    rrId = cursor.getInt(cursor.getColumnIndex(COLUMN_REGION_ID));
                } while (cursor.moveToNext());
            }
            dimsId = getDimsIdByName(ratingSystem);
            rvId = getRvIdByAbbrevValue(dimsId, mainRating);
            major_cn = getmajorCnbyDimsId(dimsId);
            resultArray[0] = rrId;
            resultArray[1] = dimsId;
            resultArray[2] = rvId;
            resultArray[3] = major_cn;
        } catch (Exception e) {
            e.printStackTrace();
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }
        return resultArray;
    }

    private Rrt5RatingInfo getRrt5RatingInfo(int majorNumber) {
        //Log.i(TAG, "getRrt5RatingInfo, majorNumber is : " + majorNumber);
        Rrt5RatingInfo rrt = null;
        int selectNumbe = majorNumber;

        if (!CONFIG_STORE_RRT5_WITH_MAJOR_NUMBER)
            selectNumbe = 0;

        try (Cursor cursor = mContentResolver.query(
                mUri,
                PROJECTION,
                COLUMN_MAJOR_NUMBER + "=?1",
                new String[]{"" + selectNumbe}, null)) {
            if (cursor != null && cursor.getCount() > 0) {
                rrt = Rrt5RatingInfo.buildFromCursor(selectNumbe, cursor);
            }
        } catch (Exception ignore) {}
        return rrt;
    }

    public String[] getRrt5Rating(int majorNumber, int dimension, int value) {
        final String[] result = new String[]{null, null, null};
        Rrt5RatingInfo rrt = getRrt5RatingInfo(majorNumber);
        if (rrt != null && rrt.dimensions.size() > dimension && rrt.ratings.size() > value) {
            result[0] = rrt.regionName;
            result[1] = rrt.dimensions.get(dimension);
            result[2] = rrt.getRating(dimension, value - 1);//value minimum is 1
        }
        return result;
    }

    private static int getIntFromCur(@NonNull Cursor cursor, String key) {
        int value = -1;
        int index = cursor.getColumnIndex(key);
        if (index > -1) {
            value = cursor.getInt(index);
        }
        return value;
    }

    private static String getStringFromCur(@NonNull Cursor cursor, String key) {
        String value = null;
        int index = cursor.getColumnIndex(key);
        if (index > -1) {
            value = cursor.getString(index);
        }
        return value;
    }

    public void SynchronizedUpdateRrt(int majorNumber, RrtEvent rrtEvent) {
        synchronized (mProcessLock) {
            updateRrt5Event(majorNumber, rrtEvent);
            preventUpdateTimeout(true);
        }
    }

    public boolean isUpdateFinished() {
        return !mUpgrading;
    }

    private void updateRrt5Event(int majorNumber, RrtEvent rrtEvent) {
        if (!mUpgrading) {
            startUpdateRrt();
        }
        mRrtEvent.add(rrtEvent);
        //Log.d(TAG, "mRrtEvent = " + mRrtEvent);
        finishUpdateRrt(majorNumber);
    }

    private void startUpdateRrt() {
        if (DEBUG) Log.d(TAG, "startUpdateRrt");
        mUpgrading = true;
        mRrtEvent.clear();
    }

    private void preventUpdateTimeout (boolean value) {
        if (value) {
            handler.removeMessages(RESET_UPDATE);
            handler.sendEmptyMessageDelayed(RESET_UPDATE, 5 * 1000);
        } else {
            handler.removeMessages(RESET_UPDATE);
        }
    }

    private void resetUpdateRrtWhenTimeout() {
        if (DEBUG) Log.d(TAG, "resetUpdateRrtWhenTimeout");
        mUpgrading = false;
        mRrtEvent.clear();
    }

    private void finishUpdateRrt(int majorNumber) {
        if (DEBUG) Log.d(TAG, "finishUpdateRrt");
        mUpgrading = false;
        int selectNumbe = majorNumber;

        if (!CONFIG_STORE_RRT5_WITH_MAJOR_NUMBER)
            selectNumbe = 0;

        Rrt5RatingInfo rrtDb = getRrt5RatingInfo(selectNumbe);
        Log.d(TAG, "Database rrt5 rating: (" + selectNumbe + ": " + rrtDb + ")");
        Rrt5RatingInfo rrtEvents = Rrt5RatingInfo.buildFromEvents(selectNumbe, mRrtEvent);
        Log.d(TAG, "New rrt5 rating: (" + selectNumbe + ": " + rrtEvents + ")");
        if (rrtDb != null && rrtEvents.equals(rrtDb)) {
            Log.d(TAG, "Same rrt table received for " + selectNumbe + ", skip");
            return;
        }

        if (rrtEvents.regionId < DOWNLOADABLE_REGION_ID) {
            return;
        }

        Log.d(TAG, "Add rrt rating: " + rrtEvents);
        mContentResolver.delete(mUri, COLUMN_MAJOR_NUMBER + "=?1", new String[]{"" + selectNumbe});
        ArrayList<ContentProviderOperation> ops = new ArrayList<>();
        for (RrtEvent event : mRrtEvent) {
            event.printRrtEventInfo();
            for (RrtEvent.Rrt rrt : event.rrt) {
                rrt.printRrtInfo();
                for (RrtEvent.Rrt.Dimension dimension : rrt.dimensions) {
                    for (RrtEvent.Rrt.Dimension.RatingValue ratingValue : dimension.ratingValues) {
                        if (ratingValue.abbrevValue != null && !ratingValue.abbrevValue.isEmpty()) {
                            ContentValues values = new ContentValues();
                            values.put(COLUMN_MAJOR_NUMBER, selectNumbe);
                            values.put(COLUMN_ORIGINAL_NETWORK_ID, 0);
                            values.put(COLUMN_VERSION_NUM, 0);
                            values.put(COLUMN_REGION_ID, rrt.rrId);
                            values.put(COLUMN_REGION5_NAME, rrt.rrName);
                            values.put(COLUMN_DIMENSION_NUM, rrt.dimsNum);
                            values.put(COLUMN_DIMENSION_NAME, dimension.dimsName);
                            values.put(COLUMN_VALUES_DEFINED, (dimension.valuesNum - 1));
                            values.put(COLUMN_LEVEL_RATING_TEXT, ratingValue.abbrevValue);
                            values.put(COLUMN_RATING_DESC, ratingValue.ratingValue);
                            ops.add(ContentProviderOperation.newInsert(mUri)
                               .withValues(values)
                               .build());
                        }
                    }
                }
            }
        }
        Log.d(TAG, "ops size = " + ops.size());
        for (int i = 0; i < ops.size(); i++) {
            Log.d(TAG, "ops[" + i + "] = " + ops.get(i));
        }

        try {
            mContentResolver.applyBatch(mAuthority, ops);
        } catch (Exception e) {
            e.printStackTrace();
        }
        ops.clear();
    }

    public void clearAllMaps() {
        majorCnToDimsMap.clear();
        dimsNameToIdMap.clear();
        abbrevValueToIdMap.clear();
        rrNameToIdMap.clear();
    }

    private static class Rrt5RatingInfo {
        private final int channelMajorNumber;
        private int version;
        private int regionId;
        private String regionName;
        private final List<String> dimensions;
        private final List<Rating> ratings;

        private static class Rating {
            int dimensionIndex;
            String rating;
            String desc;
            int valueIndex;

            @NonNull
            @Override
            public String toString() {
                return "(" +
                        dimensionIndex + ":" +
                        valueIndex + "," +
                        rating + "[" +
                        desc + "])";
            }
        }

        private Rrt5RatingInfo(int majorNumber) {
            channelMajorNumber = majorNumber;
            version = -1;
            regionId = -1;
            regionName = null;
            dimensions = new ArrayList<>();
            ratings = new ArrayList<>();
        }

        public static Rrt5RatingInfo buildFromCursor(int majorNumber, @NonNull Cursor cursor) {
            Rrt5RatingInfo rrt = new Rrt5RatingInfo(majorNumber);
            int dimensionIndex = -1;
            int valueIndex = -1;
            while (cursor.moveToNext()) {
                Rating r = new Rating();
                if (rrt.version == -1)
                    rrt.version = getIntFromCur(cursor, COLUMN_VERSION_NUM);
                if (rrt.regionId == -1)
                    rrt.regionId = getIntFromCur(cursor, COLUMN_REGION_ID);
                if (rrt.regionName == null)
                    rrt.regionName = getStringFromCur(cursor, COLUMN_REGION5_NAME);
                String dimension = getStringFromCur(cursor, COLUMN_DIMENSION_NAME);
                if (!rrt.dimensions.contains(dimension)) {
                    rrt.dimensions.add(dimension);
                }
                if (dimensionIndex < rrt.dimensions.indexOf(dimension)) {
                    dimensionIndex = rrt.dimensions.indexOf(dimension);
                    valueIndex = 0;
                }
                r.rating = getStringFromCur(cursor, COLUMN_LEVEL_RATING_TEXT);
                r.desc = getStringFromCur(cursor, COLUMN_RATING_DESC);
                r.dimensionIndex = dimensionIndex;
                r.valueIndex = valueIndex;
                valueIndex ++;

                rrt.ratings.add(r);
            }
            return rrt;
        }

        public static Rrt5RatingInfo buildFromEvents(int majorNumber, @NonNull List<RrtEvent> events) {
            Rrt5RatingInfo rrt = new Rrt5RatingInfo(majorNumber);
            int dimensionIndex = -1;
            //int valueIndex = -1;
            for (RrtEvent event : events) {
                if (rrt.version == -1)
                    rrt.version = 0;
                for (RrtEvent.Rrt rrtItem : event.rrt) {
                    if (rrt.regionId == -1)
                        rrt.regionId = rrtItem.rrId;
                    if (rrt.regionName == null)
                        rrt.regionName = rrtItem.rrName;
                    for (RrtEvent.Rrt.Dimension dimensionItem : rrtItem.dimensions) {
                        String dimensionName = dimensionItem.dimsName;
                        if (!rrt.dimensions.contains(dimensionName))
                            rrt.dimensions.add(dimensionName);
                        if (dimensionIndex < rrt.dimensions.indexOf(dimensionName)) {
                            dimensionIndex = rrt.dimensions.indexOf(dimensionName);
                            //valueIndex = 0;
                        }
                        for (RrtEvent.Rrt.Dimension.RatingValue ratingValue : dimensionItem.ratingValues) {
                            if (ratingValue.abbrevValue != null && !ratingValue.abbrevValue.isEmpty()) {
                                Rating r = new Rating();
                                r.rating = ratingValue.abbrevValue;
                                r.desc = ratingValue.ratingValue;
                                r.valueIndex = ratingValue.rvId;
                                rrt.ratings.add(r);
                            }
                        }
                    }
                }
            }
            return rrt;
        }

        public boolean equals(@NonNull Rrt5RatingInfo rrt) {
            return (channelMajorNumber == rrt.channelMajorNumber &&
                    version == rrt.version &&
                    regionId == rrt.regionId &&
                    regionName.equals(rrt.regionName) &&
                    dimensions.equals(rrt.dimensions) &&
                    ratings.equals(rrt.ratings));
        }

        public String getRating(int dimension, int value) {
            for (Rating r : ratings) {
                if (r.dimensionIndex == dimension && r.valueIndex == value) {
                    return r.rating;
                }
            }
            return null;
        }

        @NonNull
        @Override
        public String toString() {
            return "Rrt5RatingInfo(major_number:" + channelMajorNumber +
                    ",version:" + version +
                    ",regionId:" + regionId +
                    ",region:" + regionName +
                    ",dimensions:" + dimensions +
                    ",ratings:" + ratings +
                    ")";
        }
    }
}



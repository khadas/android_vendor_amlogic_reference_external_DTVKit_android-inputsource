/*
 * Copyright (c) 2020 Amlogic, Inc. All rights reserved.
 *
 * This source code is subject to the terms and conditions defined in the
 * file 'LICENSE' which is part of this source code package.
 *
 * Description:
 */

package org.dtvkit.companionlibrary;

import android.support.annotation.NonNull;
import android.support.annotation.Nullable;
import android.text.TextUtils;
import android.util.Log;

import org.json.JSONArray;

import java.util.LinkedHashMap;
import java.util.Map;


public class ProgramUpdateUriList {
    private final static String TAG = ProgramUpdateUriList.class.getSimpleName();
    private static final LinkedHashMap<String, Boolean> mUriList = new LinkedHashMap<>();

    public static synchronized void updateList(@Nullable JSONArray list) {
        if (list != null && list.length() != 0) {
            Log.i(TAG, "update " + list.length() + " uris");
            for (int i = 0; i < list.length(); i ++) {
                String uri = list.optString(i);
                if (!TextUtils.isEmpty(uri)) {
                    mUriList.put(uri, false);
                }
            }
        } else {
            Log.d(TAG, "Update list with " + (list != null ? "null list" : "empty list"));
        }
    }

    public static synchronized void addUris(@Nullable java.util.List<String> list) {
        if (list != null && !list.isEmpty()) {
            Log.i(TAG, "add " + list.size() + " uris manually");
            for (String uri : list) {
                if (!TextUtils.isEmpty(uri)) {
                    mUriList.put(uri, false);
                }
            }
        }
    }

    public static synchronized String getNextSyncUri() {
        String ret = null;
        int i = 0;
        for (Map.Entry<String, Boolean> entry : mUriList.entrySet()) {
            if (!entry.getValue()) {
                ret = entry.getKey();
                //Log.d(TAG, "start sync (" + i + ":" + ret + ")");
                break;
            }
            i ++;
        }
        if (ret == null) {
            Log.i(TAG, "Finish all the uris");
            mUriList.clear();
        }
        return ret;
    }

    public static synchronized void markHandled(@NonNull String uri) {
        mUriList.put(uri, true);
    }

    public static synchronized boolean hasUriInQueue() {
        return mUriList.size() > 0;
    }
}

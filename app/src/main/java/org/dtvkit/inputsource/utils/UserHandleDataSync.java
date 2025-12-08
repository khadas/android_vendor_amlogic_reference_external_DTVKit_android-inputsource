/*
 * Copyright (c) 2020 Amlogic, Inc. All rights reserved.
 *
 * This source code is subject to the terms and conditions defined in the
 * file 'LICENSE' which is part of this source code package.
 *
 * Description:
 */

package org.dtvkit.inputsource.utils;

import static android.content.Context.MODE_PRIVATE;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.SharedPreferences;
import android.os.IBinder;
import android.os.ParcelFileDescriptor;
import android.os.UserHandle;
import android.util.Log;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;

import com.droidlogic.app.SystemControlManager;
import com.droidlogic.dtvkit.ISingleUserDataService;

public class UserHandleDataSync {
    private static final String TAG = "UserHandleDataSync";
    private static final String PREFS_NAME = "shared_data";
    private static final String SHARED_DATA_KEY = "copy_done";

    public static void moveDtvDataForCurrentUser(Context context) {
        if (UserHandle.myUserId() == 0) {
            Log.d(TAG, "Skip copy dtv data for user handle is 0");
            setDataPathProperty(context);
            return;
        } else {
            Log.d(TAG, "going copy dtv data for user handle is :" + UserHandle.myUserId());
            setDataSharedFlag(context, false);
        }
        Intent intent = new Intent();
        intent.setClassName("com.droidlogic.dtvkit.inputsource",
                "com.droidlogic.dtvkit.inputsource.service.SingleUserService");
        ServiceConnection conn = new ServiceConnection() {
            @Override
            public void onServiceConnected(ComponentName name, IBinder service) {
                Log.d(TAG, "onServiceConnected :" + name);
                ISingleUserDataService fileProxyService = ISingleUserDataService.Stub.asInterface(service);

                new Thread(() -> {
                    try {
                        String[] names = {
                                "Data_satellite.json",
                                "LnbDatabase.json",
                                "LocationDatabase.json",
                                "TVDatabase.json",
                                "dtvkit.sqlite3",
                                "dtvkit-atsc.sqlite3",
                                "dtvkit-isdb.sqlite3"
                        };
                        for (String filename : names) {
                            ParcelFileDescriptor pfd = fileProxyService.openFile(filename);
                            if (pfd != null) {
                                File targetFile = new File(
                                        context.createDeviceProtectedStorageContext().getDataDir(),
                                        filename);

                                try (FileInputStream fis = new FileInputStream(pfd.getFileDescriptor());
                                     OutputStream os = Files.newOutputStream(targetFile.toPath())) {

                                    byte[] buffer = new byte[8192];
                                    int len;
                                    while ((len = fis.read(buffer)) != -1) {
                                        os.write(buffer, 0, len);
                                    }
                                    Log.i(TAG, "Write " + targetFile.getPath() + " done.");
                                } catch (IOException e) {
                                    Log.i(TAG, "Write " + targetFile.getPath() + " failed.", e);
                                } finally {
                                    try {
                                        pfd.close();
                                    } catch (IOException ignore) {}
                                }
                            }
                        }
                        setDataSharedFlag(context, true);
                        setDataPathProperty(context);
                    } catch (Exception e) {
                        Log.e(TAG, "moveDtvDataForCurrentUser failed:", e);
                    }
                }).start();
            }

            @Override
            public void onServiceDisconnected(ComponentName name) {
                Log.d(TAG, "onServiceDisconnected :" + name);
            }
        };
        context.bindService(intent, conn, Context.BIND_AUTO_CREATE);
    }

    public static boolean checkDataMovedForCurrentUser(Context context) {
        if (UserHandle.myUserId() == 0)
            return true;
        return getDataSharedFlag(context);
    }

    private static boolean getDataSharedFlag(Context context){
        SharedPreferences sp = context.getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        return sp.getBoolean(SHARED_DATA_KEY, false);
    }

    private static void setDataSharedFlag(Context context, boolean flag) {
        SharedPreferences sp = context.getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        SharedPreferences.Editor editor = sp.edit();
        editor.putBoolean(SHARED_DATA_KEY, flag);
        editor.apply();
    }

    private static void setDataPathProperty(Context context) {
        SystemControlManager.getInstance().setProperty("vendor.tv.dtv.atf_data_path",
                context.createDeviceProtectedStorageContext().getDataDir().getPath() + "/");
    }
}

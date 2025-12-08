/*
 * Copyright (c) 2020 Amlogic, Inc. All rights reserved.
 *
 * This source code is subject to the terms and conditions defined in the
 * file 'LICENSE' which is part of this source code package.
 *
 * Description:
 */

package com.droidlogic.dtvkit.inputsource.service;

import android.app.Service;
import android.content.Intent;
import android.os.IBinder;
import android.os.ParcelFileDescriptor;

import com.droidlogic.dtvkit.ISingleUserDataService;

import java.io.File;
import java.io.FileNotFoundException;

public class SingleUserService extends Service {

    private class SingleDataServiceBinder extends ISingleUserDataService.Stub {
        @Override
        public ParcelFileDescriptor openFile(String name) {
            File file = new File(getApplicationContext()
                    .createDeviceProtectedStorageContext().getDataDir(), name);
            try {
                return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
            } catch (FileNotFoundException e) {
                return null;
            }
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return new SingleDataServiceBinder();
    }
}

/*
 * Copyright (C) 2022 Amlogic, Inc.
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

package com.droidlogic.dtvkit.inputsource;

import android.util.Log;
import com.amlogic.tiasextension.TiasInteractionImpl;


public class TiasInteractionProvider  {
    private static final String TAG = TiasInteractionProvider.class.getSimpleName();
    private static TiasInteractionImpl mInstance;


    public static TiasInteractionImpl getTiasInteractionInstance() {
        if (mInstance == null) {
            synchronized (TiasInteractionProvider.class) {
                if (mInstance == null) {
                    mInstance = new TiasInteractionImpl();
                }
            }
        }
        Log.d(TAG,"TiasInteractionProvider mInstance = " + mInstance);
        return mInstance;
    }

    public static void resetTiasInteractionInstance() {
        mInstance = null;
    }
}

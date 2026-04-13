/*
 * Copyright (C) 2026 The Android Open Source Project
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
package org.dtvkit.inputsource.searchguide;

import android.content.Context;

import com.droidlogic.app.DataProviderManager;
import com.droidlogic.app.tv.DroidLogicTvUtils;

public interface BrSearchEntity {
    default void onSearchStarted(Context context) {
        DataProviderManager.putIntValue(context, DroidLogicTvUtils.TV_SEARCHING_STATE, 1);
    }

    default void onSearchStopped(Context context) {
        DataProviderManager.putIntValue(context, DroidLogicTvUtils.TV_SEARCHING_STATE, 0);
    }
}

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

public interface HbbTvUISetting  {
    default boolean getHbbTvFeature() {return false;};
    default void setHbbTvFeature(boolean status) {};
    default boolean getHbbTvServiceStatusForCurChannel() { return false; };
    default void setHbbTvServiceStatusForCurChannel(boolean status) {};
    default boolean getHbbTvDistinctiveIdentifierStatus() {return false;};
    default void setHbbTvDistinctiveIdentifierStatus(boolean status) {};
    default boolean getHbbtvCookiesStatus() {return false;};
    default void setHbbTvCookiesStatus(boolean status) {};
    default boolean getHbbTvTrackingStatus() {return false;};
    default void setHbbTvTrackingStatus(boolean status) {};
    default void clearHbbTvCookies() {};
    default void clearHbbTvWebviewCache() {};
    default boolean isHbbTvEnabled() {return false;}
    default void setHbbTvEnabled(boolean enabled) {};
    default boolean isAvailabilityOfDistinctiveIdentifierEnabled() {return false;};
    default void setAvailabilityOfDistinctiveIdentifierEnabled(boolean enabled) {};
    default boolean isCookiesTrackEnabled() {return false;};
    default void setCookiesTrackEnabled(boolean enabled) {};
    default boolean isDNTEnabled() {return false;};
    default void setDNTEnabled(boolean enabled) {};
    default void resetDistinctiveIdentifier() {};
    default int getHbbTvCookiesPosition() {return 0;};
    default void setHbbTvCookiesPosition(int position) {};
    default boolean isHbbTvPersistentStorageEnabled() {return false;};
    default void setHbbTvPersistentStorageEnabled(boolean enabled) {};
    default boolean isHbbTvBlockingTrackingWebsitesEnabled() {return false;};
    default void setHbbTvBlockingTrackingWebsitesEnabled(boolean enabled) {};
}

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

import com.amlogic.wrapper.HbbTvUISettingWrapper;
import com.amlogic.wrapper.JarWrapperFactory;

public class TISHbbTvUISetting implements HbbTvUISetting {
    private HbbTvUISettingWrapper mHbbTvUISetting;

    public TISHbbTvUISetting () {
        mHbbTvUISetting = JarWrapperFactory.getInstance().getWrapper(HbbTvUISettingWrapper.class);
    }
    @Override
    public boolean getHbbTvFeature() {
        if (mHbbTvUISetting != null) {
            return mHbbTvUISetting.getHbbTvFeature();
        }
        return false;
    }

    @Override
    public void setHbbTvFeature(boolean status) {
        if (mHbbTvUISetting != null) {
            mHbbTvUISetting.setHbbTvFeature(status);
        }
    }

    @Override
    public boolean getHbbTvServiceStatusForCurChannel() {
        if (mHbbTvUISetting != null) {
            return mHbbTvUISetting.getHbbTvServiceStatusForCurChannel();
        }
        return false;
    }

    @Override
    public void setHbbTvServiceStatusForCurChannel(boolean status) {
        if (mHbbTvUISetting != null) {
            mHbbTvUISetting.setHbbTvServiceStatusForCurChannel(status);
        }
    }

    @Override
    public boolean getHbbTvDistinctiveIdentifierStatus() {
        if (mHbbTvUISetting != null) {
            return mHbbTvUISetting.getHbbTvDistinctiveIdentifierStatus();
        }
        return false;
    }

    @Override
    public void setHbbTvDistinctiveIdentifierStatus(boolean status) {
        if (mHbbTvUISetting != null) {
            mHbbTvUISetting.setHbbTvDistinctiveIdentifierStatus(status);
        }
    }

    @Override
    public boolean getHbbtvCookiesStatus() {
        if (mHbbTvUISetting != null) {
            return mHbbTvUISetting.getHbbtvCookiesStatus();
        }
        return false;
    }

    @Override
    public void setHbbTvCookiesStatus(boolean status) {
        if (mHbbTvUISetting != null) {
            mHbbTvUISetting.setHbbTvCookiesStatus(status);
        }
    }

    @Override
    public boolean getHbbTvTrackingStatus() {
        if (mHbbTvUISetting != null) {
            return mHbbTvUISetting.getHbbTvTrackingStatus();
        }
        return false;
    }

    @Override
    public void setHbbTvTrackingStatus(boolean status) {
        if (mHbbTvUISetting != null) {
            mHbbTvUISetting.setHbbTvTrackingStatus(status);
        }
    }

    @Override
    public void clearHbbTvCookies() {
        if (mHbbTvUISetting != null) {
            mHbbTvUISetting.clearHbbTvCookies();
        }
    }

    @Override
    public void clearHbbTvWebviewCache() {
        if (mHbbTvUISetting != null) {
            mHbbTvUISetting.clearHbbTvWebviewCache();
        }
    }

    @Override
    public boolean isHbbTvEnabled() {
        return mHbbTvUISetting.isHbbTvEnabled();
    }

    @Override
    public void setHbbTvEnabled(boolean enabled) {
        mHbbTvUISetting.setHbbTvEnabled(enabled);
    }

    @Override
    public boolean isAvailabilityOfDistinctiveIdentifierEnabled() {
        return mHbbTvUISetting.isAvailabilityOfDistinctiveIdentifierEnabled();
    }

    @Override
    public void setAvailabilityOfDistinctiveIdentifierEnabled(boolean enabled) {
        mHbbTvUISetting.setAvailabilityOfDistinctiveIdentifierEnabled(enabled);
    }

    @Override
    public boolean isCookiesTrackEnabled() {
        return mHbbTvUISetting.isCookiesTrackEnabled();
    }

    @Override
    public void setCookiesTrackEnabled(boolean enabled) {
        mHbbTvUISetting.setCookiesTrackEnabled(enabled);
    }

    @Override
    public boolean isDNTEnabled() {
        return mHbbTvUISetting.isDNTEnabled();
    }

    @Override
    public void setDNTEnabled(boolean enabled) {
        mHbbTvUISetting.setDNTEnabled(enabled);
    }

    @Override
    public void resetDistinctiveIdentifier() {
        mHbbTvUISetting.resetDistinctiveIdentifier();
    }

    @Override
    public int getHbbTvCookiesPosition() {
        return mHbbTvUISetting.getHbbTvCookiesPosition();
    }

    @Override
    public void setHbbTvCookiesPosition(int position) {
        mHbbTvUISetting.setHbbTvCookiesPosition(position);
    }

    @Override
    public boolean isHbbTvPersistentStorageEnabled() {
        return mHbbTvUISetting.isHbbTvPersistentStorageEnabled();
    }

    @Override
    public void setHbbTvPersistentStorageEnabled(boolean enabled) {
        mHbbTvUISetting.setHbbTvPersistentStorageEnabled(enabled);
    }

    @Override
    public boolean isHbbTvBlockingTrackingWebsitesEnabled() {
        return mHbbTvUISetting.isHbbTvBlockingTrackingWebsitesEnabled();
    }

    @Override
    public void setHbbTvBlockingTrackingWebsitesEnabled(boolean enabled) {
        mHbbTvUISetting.setHbbTvBlockingTrackingWebsitesEnabled(enabled);
    }
}
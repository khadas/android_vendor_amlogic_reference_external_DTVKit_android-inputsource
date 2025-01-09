package org.droidlogic.dtvkit.ginga;

import android.os.Bundle;
import java.util.List;

/**
 * Ginga setting interface for adapt to ATF and non-ATF architectures
 */
public interface GingaSettingInteractive {
    default boolean getGingaAutoStartFlag() { return false; };
    default void setGingaAutoStartFlag(boolean ignoreAutoStart) {};
    default List<Bundle> getGingaAppListInfo() { return null; };
    default void startGingaAppByHandle(int handle) {};
    default void stopGingaAppByHandle(int handle) {};
    default void stopAllGingaApplications() {};
    default List<Bundle> getGingaWebServicesRegistryList() { return null; };
    default void removeGingaWebServicesRegistryEntry(int handle) {};
    default void updateGingaWebServicesRegistryEntryStatus(int handle, int status) {};
    default void gingaNotifySignalLost() {};
    default void gingaNotifyChannelUpdate() {};
    default void setGingaVisible(boolean flag) {};
}


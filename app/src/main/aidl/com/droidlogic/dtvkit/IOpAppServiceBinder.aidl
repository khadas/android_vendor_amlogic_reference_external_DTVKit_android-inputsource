// IOpAppServiceBinder.aidl
package com.droidlogic.dtvkit;

import android.os.Bundle;
import android.os.ResultReceiver;

interface IOpAppServiceBinder {
    void setConfig(in Bundle config, in ResultReceiver receiver);

    void getInstalledOpApps(in ResultReceiver receiver);

    void discover(in ResultReceiver receiver);

    void install(in Bundle opApp, in ResultReceiver receiver);

    void uninstall(in Bundle opApp, in ResultReceiver receiver);
}

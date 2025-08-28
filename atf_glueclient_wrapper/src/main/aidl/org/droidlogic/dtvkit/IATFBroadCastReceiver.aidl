package org.droidlogic.dtvkit;

import android.content.Intent;

interface IATFBroadCastReceiver {
    oneway void onReceive(in Intent intent);
}

package org.droidlogic.dtvkit.ginga;

import android.os.Bundle;
/**
 * internal Ginga module interaction
 */
public interface GingaModuleInteractive {
    int GET_TRANSFER_STREAMS = 1;
    int UPDATE_KEY_SETS = 2;
    int GET_ACTIVE_SERVICE = 3;
    int GET_ACTIVE_COMPONENTS = 4;
    int SELECT_TS = 5;
    int CANCEL_TS = 6;
    int WATERMARK_SHOW = 7;
    int WATERMARK_HIDE = 8;
    default Bundle commandDispatch(int action, Bundle data) { return null; };
}

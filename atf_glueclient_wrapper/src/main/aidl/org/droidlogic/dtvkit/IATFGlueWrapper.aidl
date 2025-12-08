//IATFGlueWrapper.aidl
package org.droidlogic.dtvkit;

import android.content.Intent;
import android.os.Bundle;

import org.droidlogic.dtvkit.IATFBroadCastReceiver;
import org.droidlogic.dtvkit.IATFGlueOverlayTarget;
import org.droidlogic.dtvkit.IATFGluePidFilterListener;
import org.droidlogic.dtvkit.IATFGlueSectionFilterListener;
import org.droidlogic.dtvkit.IATFGluePesFilterListener;
import org.droidlogic.dtvkit.IATFGlueSignalHandler;
import org.droidlogic.dtvkit.IATFGlueSubtitleListener;

interface IATFGlueWrapper {
    String request(String resource, String args);
    void setBroadCastReceiver(IATFBroadCastReceiver receiver);
    void startSync(in Intent intent);
    void registerSignalHandler(int id, IATFGlueSignalHandler handler);
    void unregisterSignalHandler(int id, IATFGlueSignalHandler handler);
    void setPidFilterListener(IATFGluePidFilterListener listener);
    void enablePidListener(boolean enable);
    void setSectionFilterListener(IATFGlueSectionFilterListener listener);
    void setPesFilterListener(IATFGluePesFilterListener listener);
    int createPESFilter(int pid);
    boolean destroyPESFilter(int pid);
    void setOverlayTarget(IATFGlueOverlayTarget target);
    void removeOverlayTarget(IATFGlueOverlayTarget target);
    void setSubtitleListener(IATFGlueSubtitleListener listener);
    void removeSubtitleListener(IATFGlueSubtitleListener listener);
    void attachSubtitleCtl(int flag);
    void destroySubtitleCtl();
    boolean channelMgr(String cmd, String args);
    String systemControl(String cmd, in String[] args);
    String gingaAction(String action, in Bundle data);
    Bundle hbbtvAction(String action, in Bundle data);
    void setSubtitleDefaultStatus(int enable);
    int  getSubtitleDefaultStatus();
}

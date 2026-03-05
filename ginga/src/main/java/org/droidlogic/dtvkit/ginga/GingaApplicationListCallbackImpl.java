package org.droidlogic.dtvkit.ginga;

import android.app.Application;
import android.os.IBinder;
import android.os.RemoteException;
import android.os.Bundle;
import android.util.Log;
import android.view.Surface;

import android.media.tv.TvInputService.Session;

import com.mirakulo.astrotv.ApplicationData;
import com.mirakulo.astrotv.IGingaApplicationListCallback;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
/**
 * amlogic implement IGingaApplicationListCallback interface
 */
public class GingaApplicationListCallbackImpl extends IGingaApplicationListCallback.Stub implements IGingaApplicationListCallback {
    private final static String TAG = "GingaApplicationListCallbackImpl";
    //ginga
    public static final String EVENT_GINGA_APP_LIST_CHANGED = "event_ginga_app_list_changed";
    public static final String EVENT_GINGA_APP_STATE_CHANGED = "event_ginga_app_state_changed";
    private final GingaModuleInteractive mInternalMediator;
    private final Map<Integer, ApplicationData> mGingaApplicationList = new HashMap<>();
    private boolean mIsPopulated = false;
    private Session mSession = null;

    public GingaApplicationListCallbackImpl(GingaModuleInteractive internalMediator) {
        mInternalMediator = internalMediator;
    }

    @Override
    public int gingaApplicationListNotifyEvent(int event, int handle, ApplicationData applicationData) throws RemoteException {
        if (applicationData != null) {
            Log.d(TAG, "gingaApplicationListNotifyEvent event=" + event + " handle=" + applicationData.handle + " name=" + applicationData.name + " state=" + applicationData.state);
        } else {
            Log.d(TAG, "gingaApplicationListNotifyEvent event=" + event);
        }
        switch (event) {
            case GINGA_APPLICATION_LIST_EVENT_BEGIN_POPULATE: {
                mGingaApplicationList.clear();
                mIsPopulated = false;
                sendChgEvent();
                break;
            }
            case GINGA_APPLICATION_LIST_EVENT_END_POPULATE: {
                mIsPopulated = true;
                sendChgEvent();
                break;
            }
            case GINGA_APPLICATION_LIST_EVENT_CLEAR: {
                mGingaApplicationList.clear();
                mIsPopulated = false;
                sendChgEvent();
                break;
            }
            case GINGA_APPLICATION_LIST_EVENT_ADDED: {
                if (applicationData != null) {
                    mGingaApplicationList.put(handle, applicationData);
                }
                break;
            }
            case GINGA_APPLICATION_LIST_EVENT_REMOVED: {
                mGingaApplicationList.remove(handle);
                break;
            }
            case GINGA_APPLICATION_LIST_EVENT_FILES_CHANGED: {
                break;
            }
            case GINGA_APPLICATION_LIST_EVENT_CONTROLCODE_CHANGED: {
                break;
            }
            case GINGA_APPLICATION_LIST_EVENT_STATE_CHANGED: {
                if (applicationData != null) {
                    if (mGingaApplicationList.containsKey(handle)) {
                        mGingaApplicationList.replace(handle, applicationData);
                    } else {
                        mGingaApplicationList.put(handle, applicationData);
                    }
                    sendChgEvent();
                    sendApplicationStateChangeEvent(handle, applicationData);
                }
                break;
            }
        }
        return 0;
    }

    public List<Bundle> getGingaAppListInfo() {
        List<Bundle> list = new ArrayList<>();
        //if (mIsPopulated) {
            if (mGingaApplicationList.size() > 0) {
                for (ApplicationData app: mGingaApplicationList.values()) {
                    Bundle bundle = new Bundle();
                    bundle.putInt("handle", app.handle);
                    bundle.putInt("type", app.type);
                    bundle.putString("name", app.name);
                    bundle.putInt("state", app.state);
                    bundle.putBoolean("serviceBound", app.serviceBound);
                    list.add(bundle);
                }
            }
        //}
        return list;
    }

    public void setSession(Session session) {
        mSession = session;
    }

    private void sendChgEvent() {
        if (mSession != null) {
            Bundle b = new Bundle();
            b.putInt("size", mGingaApplicationList.size());
            mSession.notifySessionEvent(EVENT_GINGA_APP_LIST_CHANGED, b);
        }
    }

    private void sendApplicationStateChangeEvent(int handle, ApplicationData applicationData) {
        if (mSession != null) {
            Bundle data = new Bundle();
            data.putInt("app_handle", handle);
            if (null != applicationData) {
                data.putInt("app_state", applicationData.state);
                //if no authorization, when ginga app show need show watermark
                if ((ApplicationData.STATE_READY == applicationData.state) ||
                    (ApplicationData.STATE_STARTING == applicationData.state)) {
                    mInternalMediator.commandDispatch(GingaModuleInteractive.WATERMARK_SHOW, null);
                }
            }
            mSession.notifySessionEvent(EVENT_GINGA_APP_STATE_CHANGED, data);
        }
    }

    public boolean isValidHandle(int handle) {
        //if (mIsPopulated) {
            if (mGingaApplicationList.size() > 0) {
                if (mGingaApplicationList.containsKey(handle)) {
                    return true;
                }
            }
       // }
        return false;
    }
    //private void handleGingaApplicationListEvent();
}


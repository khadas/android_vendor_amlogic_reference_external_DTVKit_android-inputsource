//IDtvKitCallbackListener.aidl
package com.droidlogic.dtvkit;

interface IDtvKitCallbackListener{
    oneway void onRespond(String msg, String signal, String data);
}

package org.droidlogic.dtvkit;

interface IATFGlueSignalHandler {
    oneway void onRespond(int id, String signal, String data);
}

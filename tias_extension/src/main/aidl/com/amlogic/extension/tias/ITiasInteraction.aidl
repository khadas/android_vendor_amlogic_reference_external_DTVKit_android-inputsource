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

package com.amlogic.extension.tias;

import android.os.IBinder;
import android.os.Bundle;
import com.amlogic.extension.tias.ITiasCallback;

/**
 * TIAS interface for tis-tias communication
 */
interface ITiasInteraction {

    /** Name to use when retrieving this interfacce from an list */
    const String NAME = "TIS_TIAS";

    /**
     * Register the callback listener to receive messages from tis
     */
    void registerCallback(in ITiasCallback callback);

    /**
     * Unregister the callback listener
     */
    void unregisterCallback();

    /**
     * tis receive message from tias
     * @param messageType Message type from tias
     * @param messageData Message data from tias, can change to json data
     */
    void onSendMessageToTis(in String messageType, in String messageData, in Bundle data);

    /**
     * Generic method to execute commands on tis
     * @param command Command string to execute
     * @param params Optional parameters
     * @return String result from tis
     */
    String tisExecuteCommand(in String command, in String params, in Bundle data);
}

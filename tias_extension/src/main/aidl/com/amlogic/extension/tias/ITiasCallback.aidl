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

/**
 * Callback interface for tis to communicate back from tias
 */
interface ITiasCallback {
    /**
     * Generic method to execute commands on tias
     * @param command Command string to execute
     * @param params Optional parameters
     * @return String result from tias
     */
    String tiasExecuteCommand(in String command, in String params, in Bundle data);

    /**
     * tias receive message from tis
     * @param messageType Message type from tis
     * @param messageData Message data from tis, can change to json data
     */
    void onSendMessageToTias(in String messageType, in String messageData);
}

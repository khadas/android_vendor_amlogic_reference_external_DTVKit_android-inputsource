/*
 *  Copyright (c) 2025 Amlogic, Inc. All rights reserved.
 *
 *  This source code is subject to the terms and conditions defined in the
 *  file 'LICENSE' which is part of this source code package.
 *
 *  Description:
 */

package org.dtvkit.inputsource;

import android.util.Log;
import org.json.JSONObject;
import org.json.JSONArray;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.nio.charset.StandardCharsets;
import java.lang.reflect.Method;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.regex.Matcher;

/**
 * HbbtvUseragent - Provides JSON file read/write functionality for HbbTV UserAgent
 *
 * This class focuses on reading and writing UserAgent JSON files.
 */
public class HbbtvUseragent {
    private static final String TAG = "HbbtvUseragent";

    // UserAgent JSON file path
    private static final String USER_AGENT_FILE_PATH = "/data/user_de/0/com.droidlogic.dtvkit.inputsource/user_agent.json";

    // Singleton instance
    private static HbbtvUseragent sInstance;

    private String mUserAgent;
    private String mChromiumUA;
    private String mUserAgentHbbTV;
    private String mUserAgentFVP;
    private String mSuffix;
    private String mModelname;

    // Regular expression patterns
    private static final Pattern PATTERN_EXTRACT_MODEL = Pattern.compile(";([^;]+)(Build/)");
    private static final Pattern PATTERN_BUILD = Pattern.compile("(;)[^;]*(\\sBuild/)");
    private static final Pattern PATTERN_VERSION = Pattern.compile("Version/.*?(Chrome/)");
    private static final Pattern PATTERN_REMOVE_MOBILE = Pattern.compile("Mobile\\s+");

    /**
     * Private constructor
     */
    private HbbtvUseragent() {
    }

    /**
     * Get singleton instance
     * @return HbbtvUseragent instance
     */
    public static synchronized HbbtvUseragent getInstance() {
        if (sInstance == null) {
            sInstance = new HbbtvUseragent();
        }
        return sInstance;
    }

    /**
     * Read UserAgent configuration from JSON file
     * @return JSONObject containing UserAgent configuration, returns null if file doesn't exist or read fails
     */
    public JSONObject readUserAgentConfig() {
        try {
            if (!Files.exists(Paths.get(USER_AGENT_FILE_PATH))) {
                Log.w(TAG, "UserAgent file does not exist: " + USER_AGENT_FILE_PATH);
                return null;
            }

            String content = new String(
                Files.readAllBytes(Paths.get(USER_AGENT_FILE_PATH)),
                StandardCharsets.UTF_8
            );

            JSONObject json = new JSONObject(content);
            Log.i(TAG, "Successfully read UserAgent config from file");
            return json;

        } catch (Exception e) {
            Log.e(TAG, "Failed to read UserAgent config from file: " + e.getMessage(), e);
            return null;
        }
    }

    /**
     * Write UserAgent configuration to JSON file
     * @param config JSONObject containing UserAgent configuration
     * @return true if write successful, false otherwise
     */
    public boolean writeUserAgentConfig(JSONObject config) {
        if (config == null) {
            Log.e(TAG, "Cannot write null config to file");
            return false;
        }

        try {
            // Use toString(4) to generate pretty-printed JSON with 4-space indentation
            String content = config.toString(4);

            Files.write(
                Paths.get(USER_AGENT_FILE_PATH),
                content.getBytes(StandardCharsets.UTF_8)
            );

            Log.i(TAG, "Successfully wrote UserAgent config to file: " + USER_AGENT_FILE_PATH);
            return true;

        } catch (Exception e) {
            Log.e(TAG, "Failed to write UserAgent config to file: " + e.getMessage(), e);
            return false;
        }
    }

    public void setUserAgentToJson(String modelName, String suffix) {
        Log.i(TAG, "setUserAgentToJson in");
        boolean isZeasnPlatform = getBoolean("vendor.tv.dtv.hbbtv.support.zeasn", false);

        try {
            // Read or create configuration
            JSONObject config = readUserAgentConfig();
            if (config == null) {
                Log.w(TAG, "No config found, creating new config");
                config = new JSONObject();
            }

            // Extract values from config with defaults
            mUserAgentHbbTV = config.optString("hbbtv", "none");
            mUserAgentFVP = config.optString("fvp", "none");
            mChromiumUA = config.optString("chromium-useragent",
                "Mozilla/5.0 (Linux; Android 14; daisy Build/AP2A.240905.003.F1; WV) AppleWebKit/537.36 (KHTML,like Gecko) Version/4.0 Chrome/122.0.6261.27 Mobile Safari/537.36");
            // If suffix is "none", set to null; otherwise use suffix or empty string
            mSuffix = (suffix != null && "none".equals(suffix)) ? null : suffix;

            // Determine model name
            mModelname = determineModelName(modelName, isZeasnPlatform);

            // Process chromium UA based on platform and hbbtv status
            mChromiumUA = processChromiumUA(mChromiumUA, mModelname, mUserAgentHbbTV, isZeasnPlatform);

            // Generate final user agent based on different scenarios
            mUserAgent = generateFinalUserAgent(mChromiumUA, mUserAgentHbbTV, mUserAgentFVP,
                modelName, suffix, isZeasnPlatform, config);

            Log.i(TAG, "setUserAgentToJson mUserAgent = " + mUserAgent);

            // Write updated configuration back to JSON file
            writeUpdatedConfigToFile(mChromiumUA, mUserAgentHbbTV, mUserAgentFVP, mSuffix);

        } catch (Exception e) {
            Log.e(TAG, "setUserAgentToJson error: " + e.getMessage());
            e.printStackTrace();
            createDefaultConfig();
        }

        Log.i(TAG, "setUserAgentToJson out");
    }

    /**
     * Determine the model name to use
     */
    private String determineModelName(String modelName, boolean isZeasnPlatform) {
        if (modelName != null && !"none".equals(modelName) && !isZeasnPlatform) {
            return modelName;
        }
        return getString("ro.product.model", "daisy");
    }

    /**
     * Process chromium UA based on platform and hbbtv status
     */
    private String processChromiumUA(String chromiumUA, String modelName,
                                     String hbbtvUA, boolean isZeasnPlatform) {
        if (isZeasnPlatform && "none".equals(hbbtvUA)) {
            return chromiumUA + " Model/" + modelName;
        } else if ("none".equals(hbbtvUA)) {
            return chromiumUA.replaceAll("(.*?;.*?;\\s*)[^;]*(;.*)", "$1" + modelName + "$2");
        }
        return chromiumUA;
    }

    /**
     * Generate final user agent based on different scenarios
     */
    private String generateFinalUserAgent(String chromiumUA, String hbbtvUA, String fvpUA,
                                         String modelName, String suffix,
                                         boolean isZeasnPlatform, JSONObject config) {
        // Scenario 1: amazon platform
        if (mSuffix != null ) {
            if (hbbtvUA == null || "none".equals(hbbtvUA)) {
                hbbtvUA = getHbbtvUserAgent(hbbtvUA, fvpUA, modelName, mSuffix);
            }
            return chromiumUA + " " + hbbtvUA + " " + mSuffix;
        }
        // Scenario 2: Zeasn platform
        else if (isZeasnPlatform) {
            mSuffix = config.optString("suffix", "");
            if (hbbtvUA == null || "none".equals(hbbtvUA)) {
                getUserAgentForZeasn(hbbtvUA, fvpUA, modelName, mSuffix);
            }
            return chromiumUA + " " + mUserAgentHbbTV;
        }
        // Scenario 3: Default case
        else {
            getHbbtvUserAgent(hbbtvUA, fvpUA, modelName, null);
            return chromiumUA + " " + mUserAgentHbbTV + " " + mUserAgentFVP;
        }
    }

    /**
     * Write updated configuration to JSON file
     */
    private void writeUpdatedConfigToFile(String chromiumUA, String hbbtvUA,
                                         String fvpUA, String suffix) {
        try {
            JSONObject jsonConfig = new JSONObject();
            jsonConfig.put("chromium-useragent", chromiumUA);
            jsonConfig.put("hbbtv", hbbtvUA);
            jsonConfig.put("fvp", fvpUA);
            // Use "stuffix" as field name, and store "none" if suffix is null
            jsonConfig.put("suffix", suffix != null ? suffix : "none");

            boolean writeSuccess = writeUserAgentConfig(jsonConfig);
            if (writeSuccess) {
                Log.i(TAG, "Successfully wrote UserAgent config to JSON file");
                Log.i(TAG, "JSON config: " + jsonConfig.toString());
            } else {
                Log.e(TAG, "Failed to write UserAgent config to JSON file");
            }
        } catch (Exception e) {
            Log.e(TAG, "Failed to create JSON config: " + e.getMessage(), e);
        }
    }

    private String trimChromiumUA(String originalUserAgent) {
        Log.d(TAG, "CleanUserAgent originalUserAgent= " + originalUserAgent);
        if (originalUserAgent == null || originalUserAgent.isBlank()) {
            return originalUserAgent;
        }
        try {
            Matcher deviceMatcher = PATTERN_BUILD.matcher(originalUserAgent);
            String processed = deviceMatcher.replaceAll("$1$2");

            Matcher versionMatcher = PATTERN_VERSION.matcher(processed);
            processed = versionMatcher.replaceAll("$1");

            Matcher mobileMatcher = PATTERN_REMOVE_MOBILE.matcher(processed);
            return mobileMatcher.replaceAll("");
        } catch (Exception e) {
            Log.e(TAG, "CleanUserAgent failed: " + e.getMessage(), e);
            return originalUserAgent;
        }
    }

    private boolean getBoolean(String key, boolean def) {
        boolean result = def;
        try {
            Class clz = Class.forName("android.os.SystemProperties");
            Method method = clz.getMethod("getBoolean", String.class, boolean.class);
            result = (boolean)method.invoke(clz, key, def);
        } catch (Exception e) {
            e.printStackTrace();
            Log.d(TAG, "getBoolean Exception = " + e.getMessage());
        }
        return result;
    }

    private  String extractYear(String dateStr) {
        if (dateStr == null || dateStr.isEmpty()) {
            return null;
        }
        String[] parts = dateStr.split("\\s+");
        if (parts.length > 0) {
            String lastPart = parts[parts.length - 1];
            if (lastPart.matches("\\d{4}")) {
                return lastPart;
            }
        }
        return null;
     }

    private String getString(String key, String def) {
        String result = def;
        try {
            Class clz = Class.forName("android.os.SystemProperties");
            Method method = clz.getMethod("get", String.class, String.class);
            result = (String) method.invoke(clz, key, def);
        } catch (Exception e) {
            e.printStackTrace();
            Log.d(TAG, "getString Exception = " + e.getMessage());
        }
        return result;
    }

    private String getHbbtvUserAgent(String userAgentHbbTV, String userAgentFVP, String Modelname,String Suffix) {
        String userAgent = null;
        String space = " ";
        String separate = "; ";
        String START = " (";
        String END = ";) ";

        String VendorName = getString("ro.product.brand", "AML");
        Log.d(TAG, "getHbbtvUserAgent Modelname = " + Modelname + " Suffix = " + Suffix);

        if ("none".equals(userAgentHbbTV)) {
            String hbbtv_version = "HbbTV/1.7.1";
            String hbbtv_capabilities = "+DRM";
            String SoftwareVersion = null;
            String HardwareVersion = null;
            String hbbtv_familyName = null;

            if (Suffix == null) {
                Modelname = getString("ro.product.model", "T3");
                Log.d(TAG, "getHbbtvUserAgent Modelname = " + Modelname + " Suffix = " + Suffix);
                hbbtv_familyName = "com.amlogic";
                SoftwareVersion = "1.0";
                HardwareVersion = "1.0";
            } else {
                hbbtv_familyName = "com.amazon." + getString("ro.soc.model", "AMLT950D5");
                SoftwareVersion = getString("ro.build.version.incremental", "1.0");
                HardwareVersion = "unknown";
            }

            String language = Locale.getDefault().getISO3Language();
            userAgentHbbTV = hbbtv_version + START + hbbtv_capabilities + separate + VendorName + separate + Modelname
                + separate + SoftwareVersion + separate + HardwareVersion + separate + hbbtv_familyName + END
                + language;
        }

        mUserAgentHbbTV = userAgentHbbTV;

        // FVP UA
        String fvp_string = null;
        if (Suffix == null) {
            String fvp_version = "FVC/9.0";
            String fvp_familyName = "com.amlogic." + getString("ro.soc.model", "AMLT950D5");
            fvp_string = fvp_version + START + VendorName + separate + fvp_familyName + ";)";
            mUserAgentFVP = fvp_string;
            userAgent = userAgentHbbTV + space + fvp_string;
            return userAgent;
        } else if ("amazon".equals(Suffix)) {
            String fvp_version = "FVC/9.0";
            String fvp_familyName = "com.amazon." + getString("ro.soc.model", "AMLT950D5");
            fvp_string = fvp_version + START + VendorName + separate + fvp_familyName + ";)";
            mUserAgentFVP = fvp_string;
            userAgent = userAgentHbbTV;
            return userAgent;
        } else {
            userAgent = userAgentHbbTV;
            return userAgent;
        }
    }

    private String getUserAgentForZeasn(String userAgentHbbTV, String userAgentFVP, String Modelname,String Suffix) {
        String userAgent = null;
        String space = " ";
        String separate = "; ";
        String START = " (";
        String END = ";) ";

        if ("none".equals(userAgentHbbTV)) {
            try {
                    //String hbbtv_version         = userAgentHbbTV.optString("version", "HbbTV/1.7.1");
                    String hbbtv_version         = "HbbTV/1.7.1";
                    String hbbtv_capabilities    = "+DRM";
                    String VendorName                  = getString("ro.product.tv.brandName", "AML");
                    String zeasn_devicetype      = getString("ro.product.tv.deviceType", Modelname);
                    String SoftwareVersion             = getString("ro.vendor.product.version", "1.0");
                    String HardwareVersion             = "";
                    String SerialNumber                = getString("ro.boot.serialno", "aml_serialno");
                    String hbbtv_familyName      = getString("ro.soc.model", "aml_soc_model");
                    String years = extractYear(getString("ro.build.date", "year"));
                    hbbtv_familyName = "_TV_"  + hbbtv_familyName + "_" + years;
                    //String suffix                = userAgentHbbTV.optString("suffix", "SmartTV WhaleTV/10.0 WhaleBrowser/4.0");
                    //String LaTivuVersion         = userAgentRoot.optString("LaTivuVersion", "default");
                    userAgentHbbTV = hbbtv_version + START + hbbtv_capabilities + separate + VendorName + separate +
                    zeasn_devicetype+ separate + SoftwareVersion + separate + HardwareVersion + separate + hbbtv_familyName
                    + END;
                } catch (Exception e) {
                    Log.e(TAG, e.getMessage());
                }
            }
        if ("none".equals(userAgentFVP)) {
            try {
                    String Brand = getString("ro.product.tv.brandName", "AML");
                    String ChipPlatform = getString("ro.soc.model", "aml_soc_model");
                    userAgentFVP = "FVC/9.0" + START + Brand + separate + "com.whaletv." + ChipPlatform + ";)";
                } catch (Exception e) {
                    Log.e(TAG, e.getMessage());
                }
        }
            mUserAgentHbbTV = userAgentHbbTV;
            mUserAgentFVP = userAgentFVP;
            String language              = Locale.getDefault().getISO3Language();
            userAgent = userAgentHbbTV + userAgentFVP + Suffix+  space + language;
            Log.i(TAG, "getUserAgentForZeasn: " + userAgent);

        return userAgent;
    }

    /**
     * Read specific UserAgent field value
     * @param fieldName field name, such as "chromium-useragent", "hbbtv", "fvp", "suffix"
     * @param defaultValue default value (returned when field doesn't exist or read fails)
     * @return field value or default value
     */
    public String readUserAgentField(String fieldName, String defaultValue) {
        JSONObject config = readUserAgentConfig();
        if (config == null) {
            return defaultValue;
        }

        try {
            String value = config.optString(fieldName, defaultValue);
            Log.d(TAG, "Read field '" + fieldName + "': " + value);
            return value;
        } catch (Exception e) {
            Log.e(TAG, "Failed to read field '" + fieldName + "': " + e.getMessage(), e);
            return defaultValue;
        }
    }

    /**
     * Update specific UserAgent field value
     * @param fieldName field name
     * @param fieldValue field value
     * @return true if update successful, false otherwise
     */
    public boolean updateUserAgentField(String fieldName, String fieldValue) {
        JSONObject config = readUserAgentConfig();
        if (config == null) {
            // If file doesn't exist, create new configuration object
            config = new JSONObject();
        }

        try {
            config.put(fieldName, fieldValue != null ? fieldValue : "");
            return writeUserAgentConfig(config);
        } catch (Exception e) {
            Log.e(TAG, "Failed to update field '" + fieldName + "': " + e.getMessage(), e);
            return false;
        }
    }

    /**
     * Batch update multiple UserAgent fields
     * @param updates key-value pairs for field updates
     * @return true if update successful, false otherwise
     */
    public boolean updateUserAgentFields(JSONObject updates) {
        if (updates == null || updates.length() == 0) {
            Log.w(TAG, "No updates provided");
            return false;
        }

        JSONObject config = readUserAgentConfig();
        if (config == null) {
            config = new JSONObject();
        }

        try {
            // Merge updates into existing configuration
            JSONArray keys = updates.names();
            if (keys != null) {
                for (int i = 0; i < keys.length(); i++) {
                    String key = keys.getString(i);
                    String value = updates.optString(key, "");
                    config.put(key, value);
                }
            }

            return writeUserAgentConfig(config);
        } catch (Exception e) {
            Log.e(TAG, "Failed to update multiple fields: " + e.getMessage(), e);
            return false;
        }
    }

    /**
     * Check if UserAgent configuration file exists
     * @return true if file exists, false otherwise
     */
    public boolean configFileExists() {
        return Files.exists(Paths.get(USER_AGENT_FILE_PATH));
    }

    /**
     * Get full path of UserAgent configuration file
     * @return file path
     */
    public String getConfigFilePath() {
        return USER_AGENT_FILE_PATH;
    }

    /**
     * Create default UserAgent configuration file
     * @return true if creation successful, false otherwise
     */
    public boolean createDefaultConfig() {
        try {
            JSONObject defaultConfig = new JSONObject();
            defaultConfig.put("chromium-useragent", "Mozilla/5.0 (Linux; Android 14; daisy Build/AP2A.240905.003.F1; WV) AppleWebKit/537.36 (KHTML,like Gecko) Version/4.0 chrome/122.0.6261.27 Mobile Safari/537.36");
            defaultConfig.put("hbbtv", "HBBTV/1.7.1 (+DRM; Amlogic; daisy; 1.0; 1.0; com.amlogic;) amlogic-alpha eng");
            defaultConfig.put("fvp", "FVC/9.0 (Amlogic;com.amlogic;)");
            defaultConfig.put("stuffix", "none");

            return writeUserAgentConfig(defaultConfig);
        } catch (Exception e) {
            Log.e(TAG, "Failed to create default config: " + e.getMessage(), e);
            return false;
        }
    }

    /**
     * Delete UserAgent configuration file
     * @return true if deletion successful, false otherwise
     */
    public boolean deleteConfigFile() {
        try {
            boolean deleted = Files.deleteIfExists(Paths.get(USER_AGENT_FILE_PATH));
            if (deleted) {
                Log.i(TAG, "Deleted UserAgent config file: " + USER_AGENT_FILE_PATH);
            }
            return deleted;
        } catch (Exception e) {
            Log.e(TAG, "Failed to delete config file: " + e.getMessage(), e);
            return false;
        }
    }

    public String getChromiumUserAgent() {
        return mChromiumUA;
    }

    public String getHbbtvUserAgent() {
        return mUserAgentHbbTV;
    }

    public String getFvpUserAgent() {
        return mUserAgentFVP;
    }

    public String getSuffix() {
        return mSuffix;
    }

    public String getUseragent() {
        return mUserAgent;
    }

}
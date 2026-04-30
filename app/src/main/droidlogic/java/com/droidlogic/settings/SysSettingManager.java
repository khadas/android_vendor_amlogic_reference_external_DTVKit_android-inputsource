package com.droidlogic.settings;

import android.os.storage.StorageVolume;
import android.util.Log;
import android.text.TextUtils;
import android.content.Context;
import android.os.storage.StorageManager;
import android.os.Environment;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.HashMap;
import java.util.List;
import java.util.ArrayList;
import java.io.File;

import com.droidlogic.dtvkit.inputsource.util.FeatureUtil;

public class SysSettingManager {

    private static final String TAG = "SysSettingManager";
    private static final boolean DEBUG = true;
    public static final String PVR_DEFAULT_PATH = "/data/vendor/dtvkit";
    public static final String PVR_DEFAULT_FOLDER = "PVR_DIR";

    private final Context mContext;

    public SysSettingManager(Context context) {
        mContext = context;
    }

    public Map<String, String> getUsbStorages() {
        Map<String, String> devices = new HashMap<>();
        StorageManager sm = mContext.getSystemService(StorageManager.class);

        List<StorageVolume> volumes = sm.getStorageVolumes();
        for (StorageVolume volume : volumes) {
            File f = volume.getDirectory();
            if (f != null && volume.isRemovable()) {
                String description = volume.getDescription(mContext);
                Log.d(TAG, "volume=" + f.getAbsolutePath() + ", " + description);
                devices.put(TextUtils.isEmpty(description) ? volume.getUuid() : description, f.getAbsolutePath());
            }
        }
        return devices;
    }

    public List<String> getStorageDevicePathList() {
        Map<String, String> devices = getUsbStorages();
        return new ArrayList<>(devices.values());
    }

    public String getStorageFsType(String rawPath) {
        StorageManager sm = mContext.getSystemService(StorageManager.class);
        try {
            Method getVolumesMethod = StorageManager.class.getMethod("getVolumes");
            List<?> vols = (List<?>) getVolumesMethod.invoke(sm);
            for (Object v : vols) {
                Object pathObj = invokeMethod(v, "getPath");
                String path = pathObj != null ? pathObj.toString() : null;
                if (path != null && rawPath.startsWith(path)) {
                    String fsType = (String) getFieldValue(v, "fsType");
                    if (DEBUG) {
                        Log.i(TAG, rawPath + " Fs Type=" + fsType);
                    }
                    return fsType;
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "getStorageFsType Exception = " + e.getMessage());
        }
        return "";
    }

    public String getStorageVolumeId(String rawPath) {
        StorageManager sm = mContext.getSystemService(StorageManager.class);
        try {
            Method getVolumesMethod = StorageManager.class.getMethod("getVolumes");
            List<?> vols = (List<?>) getVolumesMethod.invoke(sm);
            for (Object v : vols) {
                Object pathObj = invokeMethod(v, "getPath");
                String path = pathObj != null ? pathObj.toString() : null;
                if (path != null && rawPath.startsWith(path)) {
                    String id = (String) invokeMethod(v, "getId");
                    if (DEBUG) {
                        Log.i(TAG, rawPath + " Volume Id=" + id);
                    }
                    return id;
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "getStorageVolumeId Exception = " + e.getMessage());
        }
        return "";
    }

    public String getStorageDeviceId(String rawPath) {
        StorageManager sm = mContext.getSystemService(StorageManager.class);
        try {
            Method getVolumesMethod = StorageManager.class.getMethod("getVolumes");
            List<?> vols = (List<?>) getVolumesMethod.invoke(sm);
            for (Object v : vols) {
                Object pathObj = invokeMethod(v, "getPath");
                String path = pathObj != null ? pathObj.toString() : null;
                if (path != null && rawPath.startsWith(path)) {
                    Object disk = invokeMethod(v, "getDisk");
                    if (disk != null) {
                        String diskId = (String) invokeMethod(disk, "getId");
                        if (DEBUG) {
                            Log.i(TAG, rawPath + " Disk Id=" + diskId);
                        }
                        return diskId;
                    }
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "getStorageDeviceId Exception = " + e.getMessage());
        }
        return "";
    }

    public static String getRecordPath(String mountPath) {
        if (FeatureUtil.getFeatureSupportTunerFramework()) {
            return toMountedPath(mountPath);
        } else {
            return toMediaPath(mountPath);
        }
    }

    public String getRecordPathByVolumeId(String volumeId) {
        String recordPath = PVR_DEFAULT_PATH;
        StorageManager sm = mContext.getSystemService(StorageManager.class);
        try {
            Method getVolumesMethod = StorageManager.class.getMethod("getVolumes");
            List<?> vols = (List<?>) getVolumesMethod.invoke(sm);
            for (Object vol : vols) {
                String id = (String) invokeMethod(vol, "getId");
                if (id != null && id.equals(volumeId)) {
                    File path = (File) invokeMethod(vol, "getPath");
                    if (path != null) {
                        recordPath = path.getAbsolutePath() + "/" + PVR_DEFAULT_FOLDER;
                    }
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "getRecordPathByVolumeId Exception = " + e.getMessage());
        }
        if (FeatureUtil.getFeatureSupportTunerFramework()) {
            return toMountedPath(recordPath);
        } else {
            return toMediaPath(recordPath);
        }
    }

    public boolean isDeviceExist(String devicePath) {
        Map<String, String> devices = getUsbStorages();
        for (String path : devices.values()) {
            if (devicePath.contains(path)) {
                return true;
            }
        }
        if (DEBUG) {
            Log.w(TAG, "isDeviceExist " + devicePath + " false");
        }
        return false;
    }

    public boolean formatStorageById(String id) {
        StorageManager storageManager = mContext.getSystemService(StorageManager.class);
        try {
            Method partitionPublic = StorageManager.class.getMethod("partitionPublic", String.class);
            partitionPublic.invoke(storageManager, id);
            return true;
        } catch (Exception e) {
            Log.e(TAG, "formatStorageById Exception = " + e.getMessage());
        }
        return false;
    }

    public static String toMountedPath(String mediaPath) {
        if (isMediaPath(mediaPath)) {
            return mediaPath.replace("/mnt/media_rw/", "/storage/");
        }
        return mediaPath;
    }

    public static String toMediaPath(String mountPath) {
        if (isStoragePath(mountPath)) {
            return mountPath.replace("/storage/", "/mnt/media_rw/");
        }
        return mountPath;
    }

    public static boolean isMountedPathAvailable(String path) {
        boolean result = false;
        if (TextUtils.isEmpty(path)) {
            return false;
        }
        String volumeState = Environment.getExternalStorageState(new File(path));
        if (TextUtils.equals(volumeState, Environment.MEDIA_MOUNTED)) {
            result = true;
        }
        return result;
    }

    public static boolean isMediaPath(String mediaPath) {
        return mediaPath != null
                && mediaPath.startsWith("/mnt/media_rw/");
    }

    public static boolean isStoragePath(String mediaPath) {
        return mediaPath != null
                && mediaPath.startsWith("/storage")
                && !mediaPath.startsWith("/storage/emulated");
    }

    private Object invokeMethod(Object obj, String methodName) {
        if (obj == null) {
            return null;
        }
        try {
            Method method = obj.getClass().getMethod(methodName);
            return method.invoke(obj);
        } catch (Exception e) {
            Log.e(TAG, "invokeMethod " + methodName + " Exception = " + e.getMessage());
            return null;
        }
    }

    private Object getFieldValue(Object obj, String fieldName) {
        if (obj == null) {
            return null;
        }
        try {
            java.lang.reflect.Field field = obj.getClass().getField(fieldName);
            return field.get(obj);
        } catch (Exception e) {
            Log.e(TAG, "getFieldValue " + fieldName + " Exception = " + e.getMessage());
            return null;
        }
    }

    public static boolean isStorageFatFormat(String fsType) {
        boolean result = false;
        if (fsType != null) {
            result = fsType.toUpperCase().contains("FAT");
        }
        if (DEBUG) {
            Log.i(TAG, "isStorageFatFormat " + fsType + " " + result);
        }
        return result;
    }
}

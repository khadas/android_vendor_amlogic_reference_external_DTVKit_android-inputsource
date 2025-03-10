package dtvkitclient

import (
    "fmt"
    "android/soong/android"
    "android/soong/cc"
    "strconv"
    "reflect"
)

func init() {
    android.RegisterModuleType("dtvkitclient_go_defaults", dtvkitclient_DefaultsFactory)
}

func getPlatformVersion(ctx android.LoadHookContext) int {
    // Try to use ctx.DeviceConfig().PlatformVndkVersion()
    if method := reflect.ValueOf(ctx.DeviceConfig()).MethodByName("PlatformVndkVersion"); method.IsValid() {
        version := method.Call(nil)[0].Interface().(string)
        versionInt, err := strconv.Atoi(version)
        if err == nil {
            return versionInt
        }
    }

    // Fallback to ctx.Config().PlatformSdkVersion().String()
    if method := reflect.ValueOf(ctx.Config()).MethodByName("PlatformSdkVersion"); method.IsValid() {
        versionMethod := method.Call(nil)[0]
        if strMethod := versionMethod.MethodByName("String"); strMethod.IsValid() {
            version := strMethod.Call(nil)[0].Interface().(string)
            versionInt, err := strconv.Atoi(version)
            if err == nil {
                return versionInt
            }
        }
    }

    // Default or unknown version
    return 0
}

func dtvkitclient_DefaultsFactory() (android.Module) {
    module := cc.DefaultsFactory()
    android.AddLoadHook(module, func(ctx android.LoadHookContext) {
        type props struct {
            Srcs []string
            Shared_libs []string
            Static_libs []string
            Include_dirs []string
        }
        p := &props{}

        PlatformSDKVersion:= getPlatformVersion(ctx);
        if PlatformSDKVersion > 34 {
            fmt.Println("dtvkitclient use aidl")
            p.Srcs = append(p.Srcs, "aidl/DTVKitAidlClient.cpp")
            p.Static_libs = append(p.Shared_libs, "android.hardware.common.fmq-V1-ndk")
            p.Shared_libs = append(p.Shared_libs, "vendor.amlogic.hardware.dtvkitserver-V1-ndk")
            p.Shared_libs = append(p.Shared_libs, "libbinder_ndk")
        } else {
            fmt.Println("dtvkitclient use hidl")
            p.Srcs = append(p.Srcs, "DTVKitHidlClient.cpp")
            p.Shared_libs = append(p.Shared_libs, "vendor.amlogic.hardware.dtvkitserver@1.0")
            p.Shared_libs = append(p.Shared_libs, "android.hidl.memory@1.0")
            p.Shared_libs = append(p.Shared_libs, "libhidlbase")
            p.Shared_libs = append(p.Shared_libs, "libhidlmemory")
            var includePath []string
            includePath = append(includePath,"system/libhidl/transport/include/hidl", "system/libhidl/libhidlmemory/include")
            p.Include_dirs = includePath
        }
        ctx.AppendProperties(p)
    })

    return module
}


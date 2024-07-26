package dtvkitclient

import (
    "fmt"
    "android/soong/android"
    "android/soong/cc"
    "strconv"
)

func init() {
    android.RegisterModuleType("dtvkitclient_go_defaults", dtvkitclient_DefaultsFactory)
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

        PlatformVndkVersion := ctx.DeviceConfig().PlatformVndkVersion()
        IntPlatformVndkVersion,err := strconv.Atoi(PlatformVndkVersion)
        if err != nil {
            fmt.Printf("%v fail to convert\n", err)
        } else {
            fmt.Printf("sdkVersion:%d\n", IntPlatformVndkVersion)
        }

        if IntPlatformVndkVersion > 34 {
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


/* SPDX-License-Identifier: GPL-2.0-or-later */
#pragma once
#include <android/bitmap.h>
#include <jni.h>
#include <cstdint>
#include <cstring>
#include <mutex>
#include <vector>

/* A single-owner compositor publishes its last complete BGRA picture. Android's
 * UI thread copies into a reusable mutable RGBA bitmap. No live PNG or disk IO.
 * The generation and dimensions travel together; resolution changes cannot
 * overflow the destination bitmap. */
namespace AndroidFrame {
inline std::mutex mutex;
inline std::vector<std::uint32_t> bgra;
inline std::vector<jint> argb;
inline unsigned width=0,height=0,serial=0;
inline jlong Stamp() {
    return (static_cast<jlong>(serial)<<32) | (static_cast<jlong>(width)<<16) | height;
}
inline void Reset() {
    std::lock_guard<std::mutex> lock(mutex);
    bgra.clear(); width=height=0; ++serial;
}
inline bool Publish(const unsigned char *pixels,int w,int h) {
    if(!pixels || w<=0 || h<=0 || w>65535 || h>65535 ||
       static_cast<std::uint64_t>(w)*h>16777216) return false;
    const size_t count=static_cast<size_t>(w)*h;
    std::lock_guard<std::mutex> lock(mutex);
    if(width==static_cast<unsigned>(w) && height==static_cast<unsigned>(h) &&
       bgra.size()==count && !std::memcmp(bgra.data(),pixels,count*4)) return true;
    bgra.resize(count); std::memcpy(bgra.data(),pixels,count*4);
    width=w;height=h;++serial;
    return true;
}
inline jlong Info() {
    std::lock_guard<std::mutex> lock(mutex);
    return width&&height?Stamp():0;
}
inline jlong CopyPixels(JNIEnv *env,jintArray array,jint w,jint h,jlong last) {
    if(!array || w<=0 || h<=0)return 0;
    std::lock_guard<std::mutex> lock(mutex);
    if(!width || !height || width!=static_cast<unsigned>(w) ||
       height!=static_cast<unsigned>(h) || last==Stamp() ||
       env->GetArrayLength(array)!=static_cast<jsize>(bgra.size()))return 0;
    // Android Bitmap.setPixels accepts non-premultiplied ARGB integers.
    // Unlike native pixel locking this also reliably updates HWUI's texture
    // generation when the same mutable Bitmap is displayed repeatedly.
    argb.resize(bgra.size());
    for(size_t i=0;i<bgra.size();++i)
        argb[i]=static_cast<jint>(bgra[i]|0xff000000u);
    env->SetIntArrayRegion(array,0,static_cast<jsize>(argb.size()),argb.data());
    return env->ExceptionCheck()?0:Stamp();
}
inline jlong Copy(JNIEnv *env,jobject bitmap,jlong last) {
    if(!bitmap)return 0;
    AndroidBitmapInfo info{};
    if(AndroidBitmap_getInfo(env,bitmap,&info)!=ANDROID_BITMAP_RESULT_SUCCESS ||
       info.format!=ANDROID_BITMAP_FORMAT_RGBA_8888)return 0;
    std::lock_guard<std::mutex> lock(mutex);
    if(!width || !height || width!=info.width || height!=info.height ||
       info.stride<width*4 || last==Stamp())return 0;
    void *memory=nullptr;
    if(AndroidBitmap_lockPixels(env,bitmap,&memory)!=ANDROID_BITMAP_RESULT_SUCCESS || !memory)return 0;
    for(unsigned y=0;y<height;++y) {
        auto *dst=reinterpret_cast<std::uint32_t*>(static_cast<unsigned char*>(memory)+size_t(y)*info.stride);
        const auto *src=bgra.data()+size_t(y)*width;
        for(unsigned x=0;x<width;++x) {
            std::uint32_t p=src[x];
            dst[x]=0xff000000u|(p&0x0000ff00u)|((p&0xffu)<<16)|((p>>16)&0xffu);
        }
    }
    AndroidBitmap_unlockPixels(env,bitmap);
    return Stamp();
}
}

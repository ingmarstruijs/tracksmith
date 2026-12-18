#include <jni.h>
#include <string.h>

#define MA_NO_DECODING
#define MA_NO_ENCODING
#define MA_NO_GENERATION
#define MA_NO_RESOURCE_MANAGER
#define MA_ENABLE_ONLY_SPECIFIC_BACKENDS
#if defined(__ANDROID__)
#define MA_ENABLE_AAUDIO
#else
#define MA_ENABLE_WASAPI
#endif
#define MINIAUDIO_IMPLEMENTATION
#include "miniaudio.h"

static JavaVM *g_vm;
static jclass g_class;
static jmethodID g_on_audio;
static float *g_out;
static float *g_in;
static int g_cap;
static ma_device g_device;
static int g_open;
static int g_duplex;
static JNIEnv *g_audio_env;

JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM *vm, void *reserved) {
    (void) reserved;
    g_vm = vm;
    return JNI_VERSION_1_6;
}

static JNIEnv *audio_env(void) {
    if (g_audio_env != NULL) {
        return g_audio_env;
    }
    JNIEnv *env = NULL;
    if ((*g_vm)->GetEnv(g_vm, (void **) &env, JNI_VERSION_1_6) == JNI_EDETACHED) {
#if defined(__ANDROID__)
        (*g_vm)->AttachCurrentThread(g_vm, &env, NULL);
#else
        (*g_vm)->AttachCurrentThread(g_vm, (void **) &env, NULL);
#endif
    }
    g_audio_env = env;
    return env;
}

static void data_callback(ma_device *device, void *output, const void *input, ma_uint32 frame_count) {
    (void) device;
    float *out = (float *) output;
    const float *in = (const float *) input;
    ma_uint32 done = 0;
    JNIEnv *env = audio_env();
    if (env == NULL || g_on_audio == NULL) {
        memset(output, 0, frame_count * sizeof(float));
        return;
    }
    while (done < frame_count) {
        ma_uint32 count = frame_count - done;
        if (count > (ma_uint32) g_cap) {
            count = (ma_uint32) g_cap;
        }
        if (in != NULL && g_in != NULL) {
            memcpy(g_in, in + done, count * sizeof(float));
        } else if (g_in != NULL) {
            memset(g_in, 0, count * sizeof(float));
        }
        (*env)->CallStaticVoidMethod(env, g_class, g_on_audio, (jint) count);
        if ((*env)->ExceptionCheck(env)) {
            (*env)->ExceptionClear(env);
            memset(out + done, 0, count * sizeof(float));
        } else if (g_out != NULL) {
            memcpy(out + done, g_out, count * sizeof(float));
        }
        done += count;
    }
}

static int open_device(ma_device_type type) {
    ma_device_config config = ma_device_config_init(type);
    config.sampleRate = 48000;
    config.periodSizeInFrames = 256;
    config.playback.format = ma_format_f32;
    config.playback.channels = 1;
    config.capture.format = ma_format_f32;
    config.capture.channels = 1;
    config.dataCallback = data_callback;
    if (ma_device_init(NULL, &config, &g_device) != MA_SUCCESS) {
        return 0;
    }
    if (ma_device_start(&g_device) != MA_SUCCESS) {
        ma_device_uninit(&g_device);
        return 0;
    }
    g_open = 1;
    return 1;
}

JNIEXPORT jint JNICALL Java_app_tracksmith_audio_NativeBridge_nativeStart(
        JNIEnv *env, jclass cls, jobject output, jobject input, jint capacity) {
    (void) cls;
    if (g_open) {
        return 1;
    }
    g_out = (*env)->GetDirectBufferAddress(env, output);
    g_in = (*env)->GetDirectBufferAddress(env, input);
    g_cap = capacity;
    if (g_out == NULL || g_in == NULL || g_cap <= 0) {
        return 0;
    }
    jclass local = (*env)->FindClass(env, "app/tracksmith/audio/NativeBridge");
    if (local == NULL) {
        return 0;
    }
    g_class = (jclass) (*env)->NewGlobalRef(env, local);
    g_on_audio = (*env)->GetStaticMethodID(env, g_class, "onAudio", "(I)V");
    if (g_on_audio == NULL) {
        return 0;
    }
    if (open_device(ma_device_type_duplex)) {
        g_duplex = 1;
        return 2;
    }
    g_duplex = 0;
    if (open_device(ma_device_type_playback)) {
        return 1;
    }
    return 0;
}

JNIEXPORT jstring JNICALL Java_app_tracksmith_audio_NativeBridge_nativeCaptureName(JNIEnv *env, jclass cls) {
    (void) cls;
    if (!g_open || !g_duplex || g_device.capture.name[0] == '\0') {
        return NULL;
    }
    return (*env)->NewStringUTF(env, g_device.capture.name);
}

JNIEXPORT void JNICALL Java_app_tracksmith_audio_NativeBridge_nativeStop(JNIEnv *env, jclass cls) {
    (void) env;
    (void) cls;
    if (!g_open) {
        return;
    }
    ma_device_uninit(&g_device);
    g_open = 0;
    g_duplex = 0;
    g_audio_env = NULL;
}

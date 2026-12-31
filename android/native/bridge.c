#include <jni.h>
#include <android/asset_manager_jni.h>
#include <stdint.h>
#include <string.h>
#include <unistd.h>
#include "tinyasr.h"

#define METHOD(name) Java_app_hereisswapnil_thumbnapp_TinyAsr_##name
static void wipe(void *p, size_t n) { volatile unsigned char *b = p; while (n--) *b++ = 0; }

// Android extension in runtime.patch. Called once before a session receives audio.
extern void kip_session_configure(tinyasr_session *s, int paragraphs, int accelerated);

JNIEXPORT jlong JNICALL METHOD(load)(JNIEnv *env, jobject self, jobject assets, jboolean verifiedPara) {
    AAssetManager *mgr = AAssetManager_fromJava(env, assets);
    if (!mgr || tinyasr_version() != 10) return 0;
    AAsset *asr = AAssetManager_open(mgr, "en-ru-uk.tzf", AASSET_MODE_BUFFER);
    AAsset *vad = AAssetManager_open(mgr, "silero_vad.onnx", AASSET_MODE_BUFFER);
    tinyasr_models *models = NULL;
    if (asr && vad) {
        const void *a = AAsset_getBuffer(asr), *v = AAsset_getBuffer(vad);
        char err[512];
        if (a && v) models = tinyasr_load(a, AAsset_getLength(asr), v, AAsset_getLength(vad), err, sizeof err);
    }
    if (asr) AAsset_close(asr);
    if (vad) AAsset_close(vad);
    if (models && verifiedPara) {
        // Binding copies the weights. Failure leaves ordinary recognition available.
        AAsset *para = AAssetManager_open(mgr, "tinypar.tpar", AASSET_MODE_BUFFER);
        if (para) {
            const void *p = AAsset_getBuffer(para);
            if (p) tinyasr_set_para(models, p, AAsset_getLength(para), NULL, 0);
            AAsset_close(para);
        }
    }
    // TinyASR parallelizes large matrix operations without changing the beam
    // or output. Leave scheduling to Android and limit the pool to one helper.
    if (models && sysconf(_SC_NPROCESSORS_ONLN) >= 4) tinyasr_set_threads(models, 2);
    return (jlong)(intptr_t)models;
}

JNIEXPORT jlong JNICALL METHOD(open)(JNIEnv *env, jobject self, jlong model, jint beam, jbyteArray context,
                                     jfloat bias, jboolean paragraphs, jboolean accelerated) {
    tinyasr_session *s = tinyasr_session_new((tinyasr_models *)(intptr_t)model, "en", NULL, beam, 0, NULL, 0);
    if (s) kip_session_configure(s, paragraphs, accelerated);
    if (s && context) {
        char words[4097];
        jsize n = (*env)->GetArrayLength(env, context);
        if (n >= sizeof words) { tinyasr_session_free(s); return 0; }
        (*env)->GetByteArrayRegion(env, context, 0, n, (jbyte *)words);
        if ((*env)->ExceptionCheck(env)) { tinyasr_session_free(s); return 0; }
        words[n] = 0;
        tinyasr_session_set_context(s, words, NULL, NULL, bias);
        wipe(words, n);
    }
    return (jlong)(intptr_t)s;
}

// Copy standard UTF-8 before the next library call invalidates the returned JSON.
JNIEXPORT jbyteArray JNICALL METHOD(feed)(JNIEnv *env, jobject self, jlong handle, jshortArray audio) {
    tinyasr_session *s = (tinyasr_session *)(intptr_t)handle;
    const char *json;
    if (audio) {
        jsize n = (*env)->GetArrayLength(env, audio);
        if (n < 1 || n > 320) return NULL;
        jshort raw[320];
        float pcm[320];
        (*env)->GetShortArrayRegion(env, audio, 0, n, raw);
        if ((*env)->ExceptionCheck(env)) return NULL;
        for (int i = 0; i < n; i++) pcm[i] = raw[i] / 32768.0f;
        json = tinyasr_session_push(s, pcm, n);
        wipe(raw, n * sizeof *raw);
        wipe(pcm, n * sizeof *pcm);
    } else json = tinyasr_session_finish(s);
    if (!json) return NULL;
    jsize size = (jsize)strlen(json);
    jbyteArray bytes = (*env)->NewByteArray(env, size);
    if (bytes) (*env)->SetByteArrayRegion(env, bytes, 0, size, (const jbyte *)json);
    return bytes;
}

JNIEXPORT void JNICALL METHOD(close)(JNIEnv *env, jobject self, jlong handle) {
    tinyasr_session_free((tinyasr_session *)(intptr_t)handle);
}

JNIEXPORT void JNICALL METHOD(unload)(JNIEnv *env, jobject self, jlong handle) {
    tinyasr_free((tinyasr_models *)(intptr_t)handle);
}

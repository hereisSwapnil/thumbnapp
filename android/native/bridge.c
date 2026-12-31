#include <jni.h>
#include <android/asset_manager_jni.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>
#include "tinyasr.h"
#include "tinylid.h"

#define METHOD(name) Java_app_hereisswapnil_thumbnapp_TinyAsr_##name
static void wipe(void *p, size_t n) { volatile unsigned char *b = p; while (n--) *b++ = 0; }

// Android extension in runtime.patch. Called once before a session receives audio.
extern void kip_session_configure(tinyasr_session *s, int paragraphs, int accelerated);

JNIEXPORT jlong JNICALL METHOD(load)(JNIEnv *env, jobject self, jobject assets, jstring pack, jboolean verifiedPara) {
    AAssetManager *mgr = AAssetManager_fromJava(env, assets);
    if (!mgr || tinyasr_version() != 10) return 0;
    const char *packName = (*env)->GetStringUTFChars(env, pack, NULL);
    if (!packName) return 0;
    AAsset *asr = AAssetManager_open(mgr, packName, AASSET_MODE_BUFFER);
    (*env)->ReleaseStringUTFChars(env, pack, packName);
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

JNIEXPORT jlong JNICALL METHOD(loadLid)(JNIEnv *env, jobject self, jobject assets) {
    AAssetManager *mgr = AAssetManager_fromJava(env, assets);
    if (!mgr) return 0;
    AAsset *lid = AAssetManager_open(mgr, "tinylid.bin", AASSET_MODE_BUFFER);
    AAsset *vad = AAssetManager_open(mgr, "silero_vad.onnx", AASSET_MODE_BUFFER);
    TinylidModel *model = NULL;
    if (lid && vad) {
        const uint8_t *l = (const uint8_t *)AAsset_getBuffer(lid);
        const uint8_t *v = (const uint8_t *)AAsset_getBuffer(vad);
        if (l && v) {
            model = tinylid_load(l, AAsset_getLength(lid));
            if (model && tinylid_set_vad(model, v, AAsset_getLength(vad)) != 0) {
                tinylid_free(model);
                model = NULL;
            }
        }
    }
    if (lid) AAsset_close(lid);
    if (vad) AAsset_close(vad);
    if (model && sysconf(_SC_NPROCESSORS_ONLN) >= 4) tinylid_set_threads(model, 2);
    return (jlong)(intptr_t)model;
}

JNIEXPORT jlong JNICALL METHOD(open)(JNIEnv *env, jobject self, jlong model, jstring language, jint beam,
                                     jbyteArray context, jfloat bias, jboolean paragraphs, jboolean accelerated) {
    const char *lang = (*env)->GetStringUTFChars(env, language, NULL);
    if (!lang) return 0;
    tinyasr_session *s = tinyasr_session_new((tinyasr_models *)(intptr_t)model, lang, NULL, beam, 0, NULL, 0);
    (*env)->ReleaseStringUTFChars(env, language, lang);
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

JNIEXPORT jbyteArray JNICALL METHOD(detect)(JNIEnv *env, jobject self, jlong handle, jshortArray audio) {
    TinylidModel *model = (TinylidModel *)(intptr_t)handle;
    if (!model || !audio) return NULL;
    jsize n = (*env)->GetArrayLength(env, audio);
    if (n < 1 || n > 480000) return NULL;
    jshort *raw = (*env)->GetShortArrayElements(env, audio, NULL);
    if (!raw) return NULL;
    float *pcm = (float *)malloc((size_t)n * sizeof *pcm);
    if (!pcm) { (*env)->ReleaseShortArrayElements(env, audio, raw, JNI_ABORT); return NULL; }
    for (jsize i = 0; i < n; i++) pcm[i] = raw[i] / 32768.0f;
    (*env)->ReleaseShortArrayElements(env, audio, raw, JNI_ABORT);
    char lang[32] = {0};
    float probability = 0.0f;
    int32_t result = tinylid_detect(model, pcm, (size_t)n, "en,hi", lang, sizeof lang, &probability);
    wipe(pcm, (size_t)n * sizeof *pcm);
    free(pcm);
    if (result != 1 || lang[0] == '\0') return NULL;
    char out[64];
    int written = snprintf(out, sizeof out, "%s|%.9g", lang, probability);
    if (written <= 0 || written >= (int)sizeof out) return NULL;
    jbyteArray bytes = (*env)->NewByteArray(env, written);
    if (bytes) (*env)->SetByteArrayRegion(env, bytes, 0, written, (const jbyte *)out);
    return bytes;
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

JNIEXPORT void JNICALL METHOD(unloadLid)(JNIEnv *env, jobject self, jlong handle) {
    tinylid_free((TinylidModel *)(intptr_t)handle);
}

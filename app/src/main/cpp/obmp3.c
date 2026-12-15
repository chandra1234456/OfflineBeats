// JNI bridge to LAME for OfflineBeats' Audio Enhancer: 16-bit PCM in, MP3 (CBR) out.
#include <jni.h>
#include <stdlib.h>
#include "lame/lame.h"

#define JNI(name) Java_com_chandra_offlinebeats_enhancer_Mp3Encoder_##name

JNIEXPORT jlong JNICALL JNI(nativeInit)(JNIEnv *env, jclass cls, jint inRate, jint channels, jint outRate, jint kbps, jint quality) {
    lame_global_flags *g = lame_init();
    if (!g) return 0;
    lame_set_in_samplerate(g, inRate);
    lame_set_num_channels(g, channels);
    lame_set_out_samplerate(g, outRate);
    lame_set_brate(g, kbps);
    lame_set_VBR(g, vbr_off);                       // constant bitrate
    lame_set_mode(g, channels == 1 ? MONO : JOINT_STEREO);
    lame_set_quality(g, quality);                   // 2 = high quality, 0 = best/slowest
    lame_set_write_id3tag_automatic(g, 0);          // we write our own ID3v2 tag
    lame_set_bWriteVbrTag(g, 0);                    // no Xing header for CBR
    if (lame_init_params(g) < 0) { lame_close(g); return 0; }
    return (jlong)(intptr_t) g;
}

/** Encodes [samples] frames of interleaved (stereo) or mono 16-bit PCM. Returns bytes written or < 0. */
JNIEXPORT jint JNICALL JNI(nativeEncode)(JNIEnv *env, jclass cls, jlong h, jshortArray pcm, jint samples, jbyteArray out) {
    lame_global_flags *g = (lame_global_flags *)(intptr_t) h;
    jshort *in = (*env)->GetShortArrayElements(env, pcm, NULL);
    jbyte *buf = (*env)->GetByteArrayElements(env, out, NULL);
    jsize cap = (*env)->GetArrayLength(env, out);
    int n = lame_get_num_channels(g) == 1
        ? lame_encode_buffer(g, in, in, samples, (unsigned char *) buf, cap)
        : lame_encode_buffer_interleaved(g, in, samples, (unsigned char *) buf, cap);
    (*env)->ReleaseShortArrayElements(env, pcm, in, JNI_ABORT);
    (*env)->ReleaseByteArrayElements(env, out, buf, 0);
    return n;
}

JNIEXPORT jint JNICALL JNI(nativeFlush)(JNIEnv *env, jclass cls, jlong h, jbyteArray out) {
    lame_global_flags *g = (lame_global_flags *)(intptr_t) h;
    jbyte *buf = (*env)->GetByteArrayElements(env, out, NULL);
    int n = lame_encode_flush(g, (unsigned char *) buf, (*env)->GetArrayLength(env, out));
    (*env)->ReleaseByteArrayElements(env, out, buf, 0);
    return n;
}

JNIEXPORT void JNICALL JNI(nativeClose)(JNIEnv *env, jclass cls, jlong h) {
    if (h) lame_close((lame_global_flags *)(intptr_t) h);
}

JNIEXPORT jstring JNICALL JNI(nativeVersion)(JNIEnv *env, jclass cls) {
    return (*env)->NewStringUTF(env, get_lame_version());
}

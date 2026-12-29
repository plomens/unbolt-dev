/*
 * JNI bridge for the MIT qmgcore encoder/decoder (see qmgcore.c).
 * Copyright 2026, Unbolt Inc.
 *
 * The delta table the QMG format needs is not bundled: qmgcore reads it out of the
 * libQmageDecoder.so already present on the phone (exported Qmage_ori_deltaRGB_new).
 * The same library is used by qmg_sys_verify() to decode what we just wrote, which is
 * how the tab proves an export is playable instead of assuming it.
 */
#include <jni.h>
#include "qmgcore.h"

JNIEXPORT jint JNICALL
Java_com_unbolt_dev_BootAnimEngine_nativeInit(JNIEnv *e, jobject t, jstring lib, jint w, jint h, jint tol)
{
    const char *p = (*e)->GetStringUTFChars(e, lib, NULL);
    int rc = qmg_init(p, w, h, tol, -1);
    (*e)->ReleaseStringUTFChars(e, lib, p);
    return rc;
}

JNIEXPORT jint JNICALL
Java_com_unbolt_dev_BootAnimEngine_nativeAddFrame(JNIEnv *e, jobject t, jshortArray px)
{
    jshort *p = (*e)->GetShortArrayElements(e, px, NULL);
    if (!p) return -1;
    int n = qmg_add_frame((const uint16_t *) p);
    (*e)->ReleaseShortArrayElements(e, px, p, JNI_ABORT);
    return n;
}

JNIEXPORT jint JNICALL
Java_com_unbolt_dev_BootAnimEngine_nativeAddFrameBudget(JNIEnv *e, jobject t, jshortArray px,
                                                        jint budget, jint maxTol)
{
    jshort *p = (*e)->GetShortArrayElements(e, px, NULL);
    if (!p) return -1;
    int n = qmg_add_frame_budget((const uint16_t *) p, budget, maxTol);
    (*e)->ReleaseShortArrayElements(e, px, p, JNI_ABORT);
    return n;
}

JNIEXPORT jlong JNICALL
Java_com_unbolt_dev_BootAnimEngine_nativeFinish(JNIEnv *e, jobject t, jstring out)
{
    const char *p = (*e)->GetStringUTFChars(e, out, NULL);
    long n = qmg_finish(p);
    (*e)->ReleaseStringUTFChars(e, out, p);
    return (jlong) n;
}

JNIEXPORT void JNICALL
Java_com_unbolt_dev_BootAnimEngine_nativeFree(JNIEnv *e, jobject t)
{
    qmg_free();
}

JNIEXPORT void JNICALL
Java_com_unbolt_dev_BootAnimEngine_nativeConvert(JNIEnv *e, jobject t, jintArray argb, jshortArray out,
                                                 jint w, jint h, jboolean dither, jint gain)
{
    jint *a = (*e)->GetIntArrayElements(e, argb, NULL);
    jshort *o = (*e)->GetShortArrayElements(e, out, NULL);
    if (a && o) qmg_convert((const int32_t *) a, (uint16_t *) o, w, h, dither ? 1 : 0, gain);
    if (o) (*e)->ReleaseShortArrayElements(e, out, o, 0);
    if (a) (*e)->ReleaseIntArrayElements(e, argb, a, JNI_ABORT);
}

JNIEXPORT jintArray JNICALL
Java_com_unbolt_dev_BootAnimEngine_nativeVerify(JNIEnv *e, jobject t, jstring sysLib, jstring qmg, jstring ownLib)
{
    const char *s = (*e)->GetStringUTFChars(e, sysLib, NULL);
    const char *q = (*e)->GetStringUTFChars(e, qmg, NULL);
    const char *o = (*e)->GetStringUTFChars(e, ownLib, NULL);
    int res[3] = {0, 0, 0};
    qmg_sys_verify(s, q, o, res);
    (*e)->ReleaseStringUTFChars(e, sysLib, s);
    (*e)->ReleaseStringUTFChars(e, qmg, q);
    (*e)->ReleaseStringUTFChars(e, ownLib, o);
    jintArray r = (*e)->NewIntArray(e, 3);
    (*e)->SetIntArrayRegion(e, r, 0, 3, res);
    return r;
}

/* Frame-level decode: lets the tab show the first frame of the file it just wrote,
 * read back through the phone's own libQmageDecoder.so. Header checks alone cannot
 * tell a mis-sized or mis-timed animation from a good one. */
JNIEXPORT jint JNICALL
Java_com_unbolt_dev_BootAnimEngine_nativeDecOpen(JNIEnv *e, jobject t, jint slot, jstring path, jstring lib)
{
    const char *p = (*e)->GetStringUTFChars(e, path, NULL);
    const char *l = (*e)->GetStringUTFChars(e, lib, NULL);
    int rc = qmg_dec_open(slot, p, l);
    (*e)->ReleaseStringUTFChars(e, path, p);
    (*e)->ReleaseStringUTFChars(e, lib, l);
    return rc;
}

JNIEXPORT jintArray JNICALL
Java_com_unbolt_dev_BootAnimEngine_nativeDecInfo(JNIEnv *e, jobject t, jint slot)
{
    int v[3] = {0, 0, 0};
    qmg_dec_info(slot, &v[0], &v[1], &v[2]);
    jintArray r = (*e)->NewIntArray(e, 3);
    (*e)->SetIntArrayRegion(e, r, 0, 3, v);
    return r;
}

JNIEXPORT jint JNICALL
Java_com_unbolt_dev_BootAnimEngine_nativeDecNext(JNIEnv *e, jobject t, jint slot, jshortArray out)
{
    jshort *o = (*e)->GetShortArrayElements(e, out, NULL);
    if (!o) return -1;
    int rc = qmg_dec_next(slot, (uint16_t *) o);
    (*e)->ReleaseShortArrayElements(e, out, o, 0);
    return rc;
}

JNIEXPORT void JNICALL
Java_com_unbolt_dev_BootAnimEngine_nativeDecClose(JNIEnv *e, jobject t, jint slot)
{
    qmg_dec_close(slot);
}

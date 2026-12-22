#include <jni.h>
#include <stdlib.h>
#include <string.h>

#include "flac_engine.h"

static void throw_io_exception(JNIEnv *env, const char *msg) {
    jclass ex_cls = (*env)->FindClass(env, "java/io/IOException");
    if (ex_cls) {
        (*env)->ThrowNew(env, ex_cls, msg ? msg : "FLAC native error");
    }
}

static jobject build_inspect_object(JNIEnv *env, const FlacInspectResult *res) {
    jclass meta_cls = (*env)->FindClass(env, "com/splitter/flaccue/flac/FlacMetadataNative");
    if (!meta_cls) return NULL;
    jmethodID ctor = (*env)->GetMethodID(
        env, meta_cls, "<init>",
        "(IIIJ[Ljava/lang/String;[BLjava/lang/String;Ljava/lang/String;IZLjava/lang/String;[Lcom/splitter/flaccue/flac/NativeCueTrack;)V"
    );
    if (!ctor) return NULL;

    jclass str_cls = (*env)->FindClass(env, "java/lang/String");
    jobjectArray comments = (*env)->NewObjectArray(env, res->comment_count, str_cls, NULL);
    for (int i = 0; i < res->comment_count; i++) {
        jstring s = (*env)->NewStringUTF(env, res->comments[i].entry ? res->comments[i].entry : "");
        (*env)->SetObjectArrayElement(env, comments, i, s);
        (*env)->DeleteLocalRef(env, s);
    }

    jbyteArray pic_bytes = NULL;
    if (res->picture_data && res->picture_size > 0) {
        pic_bytes = (*env)->NewByteArray(env, (jsize)res->picture_size);
        if (pic_bytes) {
            (*env)->SetByteArrayRegion(env, pic_bytes, 0, (jsize)res->picture_size, (const jbyte *)res->picture_data);
        }
    }
    jstring pic_mime = res->picture_mime ? (*env)->NewStringUTF(env, res->picture_mime) : NULL;
    jstring pic_desc = res->picture_desc ? (*env)->NewStringUTF(env, res->picture_desc) : NULL;
    jstring catalog = (*env)->NewStringUTF(env, res->catalog);

    jclass track_cls = (*env)->FindClass(env, "com/splitter/flaccue/flac/NativeCueTrack");
    jmethodID track_ctor = (*env)->GetMethodID(env, track_cls, "<init>", "(IJZLjava/lang/String;[I[J)V");
    jobjectArray tracks_arr = (*env)->NewObjectArray(env, res->cue_track_count, track_cls, NULL);
    for (int i = 0; i < res->cue_track_count; i++) {
        const FlacCueTrackInfo *t = &res->cue_tracks[i];
        jstring isrc = (*env)->NewStringUTF(env, t->isrc);
        jintArray idx_nums = (*env)->NewIntArray(env, t->index_count);
        jlongArray idx_offsets = (*env)->NewLongArray(env, t->index_count);
        if (t->index_count > 0 && t->indexes) {
            jint *nums = (jint *)malloc((size_t)t->index_count * sizeof(jint));
            jlong *offs = (jlong *)malloc((size_t)t->index_count * sizeof(jlong));
            if (nums && offs) {
                for (int j = 0; j < t->index_count; j++) {
                    nums[j] = t->indexes[j].number;
                    offs[j] = (jlong)t->indexes[j].offset_samples;
                }
                (*env)->SetIntArrayRegion(env, idx_nums, 0, t->index_count, nums);
                (*env)->SetLongArrayRegion(env, idx_offsets, 0, t->index_count, offs);
            }
            free(nums);
            free(offs);
        }
        jobject t_obj = (*env)->NewObject(
            env, track_cls, track_ctor,
            (jint)t->number, (jlong)t->offset_samples,
            t->is_audio ? JNI_TRUE : JNI_FALSE,
            isrc, idx_nums, idx_offsets
        );
        (*env)->SetObjectArrayElement(env, tracks_arr, i, t_obj);
        (*env)->DeleteLocalRef(env, isrc);
        (*env)->DeleteLocalRef(env, idx_nums);
        (*env)->DeleteLocalRef(env, idx_offsets);
        (*env)->DeleteLocalRef(env, t_obj);
    }

    jobject result = (*env)->NewObject(
        env, meta_cls, ctor,
        (jint)res->sample_rate, (jint)res->channels, (jint)res->bits_per_sample, (jlong)res->total_samples,
        comments, pic_bytes, pic_mime, pic_desc, (jint)res->picture_type,
        res->has_cuesheet ? JNI_TRUE : JNI_FALSE, catalog, tracks_arr
    );

    (*env)->DeleteLocalRef(env, comments);
    if (pic_bytes) (*env)->DeleteLocalRef(env, pic_bytes);
    if (pic_mime) (*env)->DeleteLocalRef(env, pic_mime);
    if (pic_desc) (*env)->DeleteLocalRef(env, pic_desc);
    (*env)->DeleteLocalRef(env, catalog);
    (*env)->DeleteLocalRef(env, tracks_arr);
    return result;
}

typedef struct {
    JNIEnv *env;
    jobject callback;
    jmethodID on_progress_mid;
    jmethodID is_cancelled_mid;
} JniProgressCtx;

static int jni_progress_cb(
    void *user_data,
    int job_index,
    uint64_t track_current,
    uint64_t track_total,
    uint64_t global_current,
    uint64_t global_total
) {
    JniProgressCtx *ctx = (JniProgressCtx *)user_data;
    if (!ctx || !ctx->callback || !ctx->on_progress_mid) return 0;
    (*ctx->env)->CallVoidMethod(
        ctx->env, ctx->callback, ctx->on_progress_mid,
        (jint)job_index, (jlong)track_current, (jlong)track_total,
        (jlong)global_current, (jlong)global_total
    );
    return 0;
}

static int jni_cancel_cb(void *user_data) {
    JniProgressCtx *ctx = (JniProgressCtx *)user_data;
    if (!ctx || !ctx->callback || !ctx->is_cancelled_mid) return 0;
    jboolean cancelled = (*ctx->env)->CallBooleanMethod(ctx->env, ctx->callback, ctx->is_cancelled_mid);
    return cancelled ? 1 : 0;
}

static void release_string_array(JNIEnv *env, jobjectArray arr, const char **cstrs, jstring *jstrs, int count) {
    if (!cstrs) return;
    for (int i = 0; i < count; i++) {
        if (jstrs[i] && cstrs[i]) {
            (*env)->ReleaseStringUTFChars(env, jstrs[i], cstrs[i]);
        }
        if (jstrs[i]) {
            (*env)->DeleteLocalRef(env, jstrs[i]);
        }
    }
    (void)arr;
}

static int execute_split_jni(
    JNIEnv *env,
    jboolean use_fd,
    jstring input_path_j,
    jint input_fd,
    jobjectArray temp_paths_j,
    jobjectArray final_paths_j,
    jlongArray start_samples_j,
    jlongArray end_samples_j,
    jint compression_level,
    jobjectArray comment_keys_2d,
    jobjectArray comment_vals_2d,
    jbyteArray picture_data_j,
    jstring picture_mime_j,
    jstring picture_desc_j,
    jint picture_type,
    jobject callback_j
) {
    jsize count = (*env)->GetArrayLength(env, temp_paths_j);
    if (count <= 0) {
        throw_io_exception(env, "No split tracks requested");
        return -1;
    }

    FlacSplitJob *jobs = (FlacSplitJob *)calloc((size_t)count, sizeof(FlacSplitJob));
    jlong *starts = (*env)->GetLongArrayElements(env, start_samples_j, NULL);
    jlong *ends = (*env)->GetLongArrayElements(env, end_samples_j, NULL);
    jbyte *pic_ptr = picture_data_j ? (*env)->GetByteArrayElements(env, picture_data_j, NULL) : NULL;
    jsize pic_len = picture_data_j ? (*env)->GetArrayLength(env, picture_data_j) : 0;
    const char *pic_mime = picture_mime_j ? (*env)->GetStringUTFChars(env, picture_mime_j, NULL) : "image/jpeg";
    const char *pic_desc = picture_desc_j ? (*env)->GetStringUTFChars(env, picture_desc_j, NULL) : "";

    const char **temp_cstrs = (const char **)calloc((size_t)count, sizeof(char *));
    const char **final_cstrs = (const char **)calloc((size_t)count, sizeof(char *));
    jstring *temp_jstrs = (jstring *)calloc((size_t)count, sizeof(jstring));
    jstring *final_jstrs = (jstring *)calloc((size_t)count, sizeof(jstring));

    const char ***all_keys = (const char ***)calloc((size_t)count, sizeof(char **));
    const char ***all_vals = (const char ***)calloc((size_t)count, sizeof(char **));
    jstring **all_key_j = (jstring **)calloc((size_t)count, sizeof(jstring *));
    jstring **all_val_j = (jstring **)calloc((size_t)count, sizeof(jstring *));
    int *comment_counts = (int *)calloc((size_t)count, sizeof(int));

    for (jsize i = 0; i < count; i++) {
        temp_jstrs[i] = (jstring)(*env)->GetObjectArrayElement(env, temp_paths_j, i);
        temp_cstrs[i] = (*env)->GetStringUTFChars(env, temp_jstrs[i], NULL);
        jobs[i].temp_output_path = temp_cstrs[i];

        if (final_paths_j) {
            final_jstrs[i] = (jstring)(*env)->GetObjectArrayElement(env, final_paths_j, i);
            if (final_jstrs[i]) {
                final_cstrs[i] = (*env)->GetStringUTFChars(env, final_jstrs[i], NULL);
                jobs[i].final_output_path = final_cstrs[i];
            }
        }

        jobs[i].start_sample = (uint64_t)starts[i];
        jobs[i].end_sample = (uint64_t)ends[i];
        jobs[i].compression_level = (int)compression_level;
        jobs[i].picture_data = (const uint8_t *)pic_ptr;
        jobs[i].picture_size = (size_t)pic_len;
        jobs[i].picture_mime = pic_mime;
        jobs[i].picture_desc = pic_desc;
        jobs[i].picture_type = (uint32_t)picture_type;

        if (comment_keys_2d && comment_vals_2d) {
            jobjectArray keys_arr = (jobjectArray)(*env)->GetObjectArrayElement(env, comment_keys_2d, i);
            jobjectArray vals_arr = (jobjectArray)(*env)->GetObjectArrayElement(env, comment_vals_2d, i);
            if (keys_arr && vals_arr) {
                jsize c_len = (*env)->GetArrayLength(env, keys_arr);
                comment_counts[i] = (int)c_len;
                all_keys[i] = (const char **)calloc((size_t)c_len, sizeof(char *));
                all_vals[i] = (const char **)calloc((size_t)c_len, sizeof(char *));
                all_key_j[i] = (jstring *)calloc((size_t)c_len, sizeof(jstring));
                all_val_j[i] = (jstring *)calloc((size_t)c_len, sizeof(jstring));
                for (jsize j = 0; j < c_len; j++) {
                    all_key_j[i][j] = (jstring)(*env)->GetObjectArrayElement(env, keys_arr, j);
                    all_val_j[i][j] = (jstring)(*env)->GetObjectArrayElement(env, vals_arr, j);
                    all_keys[i][j] = (*env)->GetStringUTFChars(env, all_key_j[i][j], NULL);
                    all_vals[i][j] = (*env)->GetStringUTFChars(env, all_val_j[i][j], NULL);
                }
                jobs[i].comment_keys = all_keys[i];
                jobs[i].comment_values = all_vals[i];
                jobs[i].comment_count = (int)c_len;
            }
            if (keys_arr) (*env)->DeleteLocalRef(env, keys_arr);
            if (vals_arr) (*env)->DeleteLocalRef(env, vals_arr);
        }
    }

    JniProgressCtx pctx;
    memset(&pctx, 0, sizeof(pctx));
    pctx.env = env;
    pctx.callback = callback_j;
    if (callback_j) {
        jclass cb_cls = (*env)->GetObjectClass(env, callback_j);
        pctx.on_progress_mid = (*env)->GetMethodID(env, cb_cls, "onProgress", "(IJJJJ)V");
        pctx.is_cancelled_mid = (*env)->GetMethodID(env, cb_cls, "isCancelled", "()Z");
    }

    char err_buf[512];
    memset(err_buf, 0, sizeof(err_buf));
    int rc;
    if (use_fd) {
        rc = flac_split_fd(
            (int)input_fd, jobs, (int)count,
            callback_j ? jni_progress_cb : NULL,
            callback_j ? jni_cancel_cb : NULL,
            &pctx, err_buf, sizeof(err_buf)
        );
    } else {
        const char *in_path = (*env)->GetStringUTFChars(env, input_path_j, NULL);
        rc = flac_split_path(
            in_path, jobs, (int)count,
            callback_j ? jni_progress_cb : NULL,
            callback_j ? jni_cancel_cb : NULL,
            &pctx, err_buf, sizeof(err_buf)
        );
        (*env)->ReleaseStringUTFChars(env, input_path_j, in_path);
    }

    /* Cleanup all JNI references */
    for (jsize i = 0; i < count; i++) {
        if (all_keys[i]) {
            release_string_array(env, NULL, all_keys[i], all_key_j[i], comment_counts[i]);
            free(all_keys[i]);
            free(all_key_j[i]);
        }
        if (all_vals[i]) {
            release_string_array(env, NULL, all_vals[i], all_val_j[i], comment_counts[i]);
            free(all_vals[i]);
            free(all_val_j[i]);
        }
    }
    release_string_array(env, temp_paths_j, temp_cstrs, temp_jstrs, (int)count);
    release_string_array(env, final_paths_j, final_cstrs, final_jstrs, (int)count);
    free(all_keys); free(all_vals); free(all_key_j); free(all_val_j); free(comment_counts);
    free(temp_cstrs); free(final_cstrs); free(temp_jstrs); free(final_jstrs);

    (*env)->ReleaseLongArrayElements(env, start_samples_j, starts, JNI_ABORT);
    (*env)->ReleaseLongArrayElements(env, end_samples_j, ends, JNI_ABORT);
    if (pic_ptr) (*env)->ReleaseByteArrayElements(env, picture_data_j, pic_ptr, JNI_ABORT);
    if (picture_mime_j) (*env)->ReleaseStringUTFChars(env, picture_mime_j, pic_mime);
    if (picture_desc_j) (*env)->ReleaseStringUTFChars(env, picture_desc_j, pic_desc);
    free(jobs);

    if (rc < 0) {
        throw_io_exception(env, err_buf[0] ? err_buf : "FLAC split failed");
    }
    return rc;
}

JNIEXPORT jobject JNICALL
Java_com_splitter_flaccue_flac_FlacNative_nativeInspectPath(JNIEnv *env, jobject thiz, jstring path_j) {
    (void)thiz;
    const char *path = (*env)->GetStringUTFChars(env, path_j, NULL);
    FlacInspectResult res;
    int rc = flac_inspect_path(path, &res);
    (*env)->ReleaseStringUTFChars(env, path_j, path);
    if (rc != 0) {
        throw_io_exception(env, res.error_msg);
        flac_inspect_free(&res);
        return NULL;
    }
    jobject obj = build_inspect_object(env, &res);
    flac_inspect_free(&res);
    return obj;
}

JNIEXPORT jobject JNICALL
Java_com_splitter_flaccue_flac_FlacNative_nativeInspectFd(JNIEnv *env, jobject thiz, jint fd) {
    (void)thiz;
    FlacInspectResult res;
    int rc = flac_inspect_fd((int)fd, &res);
    if (rc != 0) {
        throw_io_exception(env, res.error_msg);
        flac_inspect_free(&res);
        return NULL;
    }
    jobject obj = build_inspect_object(env, &res);
    flac_inspect_free(&res);
    return obj;
}

JNIEXPORT jint JNICALL
Java_com_splitter_flaccue_flac_FlacNative_nativeSplitPath(
    JNIEnv *env, jobject thiz,
    jstring input_path_j,
    jobjectArray temp_paths_j,
    jobjectArray final_paths_j,
    jlongArray start_samples_j,
    jlongArray end_samples_j,
    jint compression_level,
    jobjectArray comment_keys_2d,
    jobjectArray comment_vals_2d,
    jbyteArray picture_data_j,
    jstring picture_mime_j,
    jstring picture_desc_j,
    jint picture_type,
    jobject callback_j
) {
    (void)thiz;
    return execute_split_jni(
        env, JNI_FALSE, input_path_j, -1,
        temp_paths_j, final_paths_j, start_samples_j, end_samples_j,
        compression_level, comment_keys_2d, comment_vals_2d,
        picture_data_j, picture_mime_j, picture_desc_j, picture_type, callback_j
    );
}

JNIEXPORT jint JNICALL
Java_com_splitter_flaccue_flac_FlacNative_nativeSplitFd(
    JNIEnv *env, jobject thiz,
    jint input_fd,
    jobjectArray temp_paths_j,
    jobjectArray final_paths_j,
    jlongArray start_samples_j,
    jlongArray end_samples_j,
    jint compression_level,
    jobjectArray comment_keys_2d,
    jobjectArray comment_vals_2d,
    jbyteArray picture_data_j,
    jstring picture_mime_j,
    jstring picture_desc_j,
    jint picture_type,
    jobject callback_j
) {
    (void)thiz;
    return execute_split_jni(
        env, JNI_TRUE, NULL, input_fd,
        temp_paths_j, final_paths_j, start_samples_j, end_samples_j,
        compression_level, comment_keys_2d, comment_vals_2d,
        picture_data_j, picture_mime_j, picture_desc_j, picture_type, callback_j
    );
}

JNIEXPORT void JNICALL
Java_com_splitter_flaccue_flac_FlacNative_nativeGenerateTestFile(
    JNIEnv *env, jobject thiz,
    jstring path_j,
    jint sample_rate,
    jint channels,
    jint bits_per_sample,
    jlong total_samples,
    jint seed,
    jint compression_level,
    jobjectArray comment_keys_j,
    jobjectArray comment_vals_j
) {
    (void)thiz;
    const char *path = (*env)->GetStringUTFChars(env, path_j, NULL);
    int c_len = 0;
    const char **keys = NULL;
    const char **vals = NULL;
    jstring *key_j = NULL;
    jstring *val_j = NULL;

    if (comment_keys_j && comment_vals_j) {
        c_len = (int)(*env)->GetArrayLength(env, comment_keys_j);
        keys = (const char **)calloc((size_t)c_len, sizeof(char *));
        vals = (const char **)calloc((size_t)c_len, sizeof(char *));
        key_j = (jstring *)calloc((size_t)c_len, sizeof(jstring));
        val_j = (jstring *)calloc((size_t)c_len, sizeof(jstring));
        for (int i = 0; i < c_len; i++) {
            key_j[i] = (jstring)(*env)->GetObjectArrayElement(env, comment_keys_j, i);
            val_j[i] = (jstring)(*env)->GetObjectArrayElement(env, comment_vals_j, i);
            keys[i] = (*env)->GetStringUTFChars(env, key_j[i], NULL);
            vals[i] = (*env)->GetStringUTFChars(env, val_j[i], NULL);
        }
    }

    char err[256];
    memset(err, 0, sizeof(err));
    int rc = flac_generate_test_file(
        path, (int)sample_rate, (int)channels, (int)bits_per_sample,
        (uint64_t)total_samples, (uint32_t)seed, (int)compression_level,
        keys, vals, c_len, err, sizeof(err)
    );

    if (keys) {
        release_string_array(env, NULL, keys, key_j, c_len);
        release_string_array(env, NULL, vals, val_j, c_len);
        free(keys); free(vals); free(key_j); free(val_j);
    }
    (*env)->ReleaseStringUTFChars(env, path_j, path);

    if (rc != 0) {
        throw_io_exception(env, err);
    }
}

JNIEXPORT jlong JNICALL
Java_com_splitter_flaccue_flac_FlacNative_nativeDecodeToPcm(
    JNIEnv *env, jobject thiz,
    jstring input_path_j,
    jstring output_pcm_path_j
) {
    (void)thiz;
    const char *in_path = (*env)->GetStringUTFChars(env, input_path_j, NULL);
    const char *out_path = (*env)->GetStringUTFChars(env, output_pcm_path_j, NULL);
    uint64_t samples = 0;
    int sr = 0, ch = 0, bps = 0;
    char err[256];
    memset(err, 0, sizeof(err));
    int rc = flac_decode_to_pcm_file(in_path, out_path, &samples, &sr, &ch, &bps, err, sizeof(err));
    (*env)->ReleaseStringUTFChars(env, input_path_j, in_path);
    (*env)->ReleaseStringUTFChars(env, output_pcm_path_j, out_path);
    if (rc != 0) {
        throw_io_exception(env, err);
        return -1;
    }
    return (jlong)samples;
}

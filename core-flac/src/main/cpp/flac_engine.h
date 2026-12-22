#ifndef FLACCUE_ENGINE_H
#define FLACCUE_ENGINE_H

#include <stdint.h>
#include <stddef.h>

#ifdef __cplusplus
extern "C" {
#endif

typedef struct {
    int number;
    uint64_t offset_samples;
} FlacCueIndexInfo;

typedef struct {
    int number;
    int is_audio;
    uint64_t offset_samples;
    char isrc[16];
    FlacCueIndexInfo *indexes;
    int index_count;
} FlacCueTrackInfo;

typedef struct {
    char *entry; /* "KEY=VALUE" */
} FlacCommentEntry;

typedef struct {
    int sample_rate;
    int channels;
    int bits_per_sample;
    uint64_t total_samples;
    uint8_t md5sum[16];

    FlacCommentEntry *comments;
    int comment_count;

    uint8_t *picture_data;
    size_t picture_size;
    char *picture_mime;
    char *picture_desc;
    uint32_t picture_type;

    int has_cuesheet;
    char catalog[132];
    FlacCueTrackInfo *cue_tracks;
    int cue_track_count;

    char error_msg[512];
} FlacInspectResult;

typedef struct {
    const char *temp_output_path;
    const char *final_output_path; /* may be NULL/empty if caller handles rename (SAF) */
    uint64_t start_sample;
    uint64_t end_sample;
    int compression_level;

    const char **comment_keys;
    const char **comment_values;
    int comment_count;

    const uint8_t *picture_data;
    size_t picture_size;
    const char *picture_mime;
    const char *picture_desc;
    uint32_t picture_type;
} FlacSplitJob;

typedef int (*FlacProgressFn)(
    void *user_data,
    int job_index,
    uint64_t track_current,
    uint64_t track_total,
    uint64_t global_current,
    uint64_t global_total
);

/** Return non-zero to cancel splitting. */
typedef int (*FlacCancelFn)(void *user_data);

/** Inspect FLAC metadata (STREAMINFO, VORBIS_COMMENT, PICTURE, CUESHEET). Returns 0 on success. */
int flac_inspect_path(const char *path, FlacInspectResult *out);
int flac_inspect_fd(int fd, FlacInspectResult *out);
void flac_inspect_free(FlacInspectResult *res);

/** Split FLAC stream into one or more lossless FLAC tracks in a single streaming pass.
 *  Returns 0 on success, 1 if cancelled, negative on error. */
int flac_split_path(
    const char *input_path,
    const FlacSplitJob *jobs,
    int job_count,
    FlacProgressFn on_progress,
    FlacCancelFn is_cancelled,
    void *user_data,
    char *error_buf,
    size_t error_buf_size
);

int flac_split_fd(
    int input_fd,
    const FlacSplitJob *jobs,
    int job_count,
    FlacProgressFn on_progress,
    FlacCancelFn is_cancelled,
    void *user_data,
    char *error_buf,
    size_t error_buf_size
);

/** Deterministic FLAC generator & decoder helpers for verification tests. */
int flac_generate_test_file(
    const char *output_path,
    int sample_rate,
    int channels,
    int bits_per_sample,
    uint64_t total_samples,
    uint32_t seed,
    int compression_level,
    const char **comment_keys,
    const char **comment_values,
    int comment_count,
    char *error_buf,
    size_t error_buf_size
);

int flac_decode_to_pcm_file(
    const char *input_path,
    const char *output_pcm_path,
    uint64_t *out_samples,
    int *out_sample_rate,
    int *out_channels,
    int *out_bps,
    char *error_buf,
    size_t error_buf_size
);

#ifdef __cplusplus
}
#endif

#endif /* FLACCUE_ENGINE_H */

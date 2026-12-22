#define _POSIX_C_SOURCE 200809L
#define _FILE_OFFSET_BITS 64

#include "flac_engine.h"

#include <errno.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>

#include "FLAC/metadata.h"
#include "FLAC/stream_decoder.h"
#include "FLAC/stream_encoder.h"

static void set_error(char *buf, size_t size, const char *msg) {
    if (!buf || size == 0) return;
    snprintf(buf, size, "%s", msg ? msg : "Unknown error");
}

static char *dup_str(const char *s) {
    if (!s) return NULL;
    size_t n = strlen(s);
    char *copy = (char *)malloc(n + 1);
    if (!copy) return NULL;
    memcpy(copy, s, n + 1);
    return copy;
}

/* ===========================
 *  INSPECT (metadata reader)
 * =========================== */

typedef struct {
    FlacInspectResult *res;
    int got_streaminfo;
    int has_error;
} InspectCtx;

static void inspect_metadata_cb(
    const FLAC__StreamDecoder *decoder,
    const FLAC__StreamMetadata *metadata,
    void *client_data
) {
    (void)decoder;
    InspectCtx *ctx = (InspectCtx *)client_data;
    FlacInspectResult *r = ctx->res;

    switch (metadata->type) {
        case FLAC__METADATA_TYPE_STREAMINFO:
            r->sample_rate = (int)metadata->data.stream_info.sample_rate;
            r->channels = (int)metadata->data.stream_info.channels;
            r->bits_per_sample = (int)metadata->data.stream_info.bits_per_sample;
            r->total_samples = (uint64_t)metadata->data.stream_info.total_samples;
            memcpy(r->md5sum, metadata->data.stream_info.md5sum, 16);
            ctx->got_streaminfo = 1;
            break;

        case FLAC__METADATA_TYPE_VORBIS_COMMENT: {
            const FLAC__StreamMetadata_VorbisComment *vc = &metadata->data.vorbis_comment;
            if (vc->num_comments > 0) {
                FlacCommentEntry *arr = (FlacCommentEntry *)calloc(vc->num_comments, sizeof(FlacCommentEntry));
                if (arr) {
                    int kept = 0;
                    for (FLAC__uint32 i = 0; i < vc->num_comments; i++) {
                        const FLAC__StreamMetadata_VorbisComment_Entry *e = &vc->comments[i];
                        if (e->entry && e->length > 0) {
                            char *s = (char *)malloc(e->length + 1);
                            if (s) {
                                memcpy(s, e->entry, e->length);
                                s[e->length] = '\0';
                                arr[kept++].entry = s;
                            }
                        }
                    }
                    free(r->comments);
                    r->comments = arr;
                    r->comment_count = kept;
                }
            }
            break;
        }

        case FLAC__METADATA_TYPE_PICTURE: {
            const FLAC__StreamMetadata_Picture *pic = &metadata->data.picture;
            /* Prefer front cover (type 3); otherwise keep first picture seen */
            int should_take = (r->picture_data == NULL) || (pic->type == FLAC__STREAM_METADATA_PICTURE_TYPE_FRONT_COVER && r->picture_type != FLAC__STREAM_METADATA_PICTURE_TYPE_FRONT_COVER);
            if (should_take && pic->data && pic->data_length > 0) {
                uint8_t *copy = (uint8_t *)malloc(pic->data_length);
                if (copy) {
                    memcpy(copy, pic->data, pic->data_length);
                    free(r->picture_data);
                    free(r->picture_mime);
                    free(r->picture_desc);
                    r->picture_data = copy;
                    r->picture_size = (size_t)pic->data_length;
                    r->picture_mime = dup_str(pic->mime_type ? pic->mime_type : "image/jpeg");
                    r->picture_desc = dup_str(pic->description ? (const char *)pic->description : "");
                    r->picture_type = (uint32_t)pic->type;
                }
            }
            break;
        }

        case FLAC__METADATA_TYPE_CUESHEET: {
            const FLAC__StreamMetadata_CueSheet *cs = &metadata->data.cue_sheet;
            r->has_cuesheet = 1;
            snprintf(r->catalog, sizeof(r->catalog), "%s", cs->media_catalog_number);
            if (cs->num_tracks > 0) {
                FlacCueTrackInfo *tracks = (FlacCueTrackInfo *)calloc(cs->num_tracks, sizeof(FlacCueTrackInfo));
                if (tracks) {
                    for (FLAC__uint32 i = 0; i < cs->num_tracks; i++) {
                        const FLAC__StreamMetadata_CueSheet_Track *t = &cs->tracks[i];
                        tracks[i].number = (int)t->number;
                        tracks[i].is_audio = (t->type == 0) ? 1 : 0;
                        tracks[i].offset_samples = (uint64_t)t->offset;
                        snprintf(tracks[i].isrc, sizeof(tracks[i].isrc), "%s", t->isrc);
                        if (t->num_indices > 0 && t->indices) {
                            tracks[i].indexes = (FlacCueIndexInfo *)calloc(t->num_indices, sizeof(FlacCueIndexInfo));
                            if (tracks[i].indexes) {
                                tracks[i].index_count = (int)t->num_indices;
                                for (FLAC__byte j = 0; j < t->num_indices; j++) {
                                    tracks[i].indexes[j].number = (int)t->indices[j].number;
                                    tracks[i].indexes[j].offset_samples = (uint64_t)t->indices[j].offset;
                                }
                            }
                        }
                    }
                    r->cue_tracks = tracks;
                    r->cue_track_count = (int)cs->num_tracks;
                }
            }
            break;
        }

        default:
            break;
    }
}

static FLAC__StreamDecoderWriteStatus inspect_write_cb(
    const FLAC__StreamDecoder *decoder,
    const FLAC__Frame *frame,
    const FLAC__int32 *const buffer[],
    void *client_data
) {
    (void)decoder; (void)frame; (void)buffer; (void)client_data;
    return FLAC__STREAM_DECODER_WRITE_STATUS_CONTINUE;
}

static void inspect_error_cb(
    const FLAC__StreamDecoder *decoder,
    FLAC__StreamDecoderErrorStatus status,
    void *client_data
) {
    (void)decoder;
    InspectCtx *ctx = (InspectCtx *)client_data;
    ctx->has_error = 1;
    set_error(ctx->res->error_msg, sizeof(ctx->res->error_msg), FLAC__StreamDecoderErrorStatusString[status]);
}

static int inspect_from_file(FILE *fp, FlacInspectResult *out) {
    InspectCtx ctx;
    memset(&ctx, 0, sizeof(ctx));
    ctx.res = out;

    FLAC__StreamDecoder *decoder = FLAC__stream_decoder_new();
    if (!decoder) {
        set_error(out->error_msg, sizeof(out->error_msg), "Failed to allocate FLAC decoder");
        fclose(fp);
        return -1;
    }

    FLAC__stream_decoder_set_metadata_respond_all(decoder);

    FLAC__StreamDecoderInitStatus init_status = FLAC__stream_decoder_init_FILE(
        decoder, fp, inspect_write_cb, inspect_metadata_cb, inspect_error_cb, &ctx
    );
    if (init_status != FLAC__STREAM_DECODER_INIT_STATUS_OK) {
        set_error(out->error_msg, sizeof(out->error_msg), FLAC__StreamDecoderInitStatusString[init_status]);
        FLAC__stream_decoder_delete(decoder);
        return -2;
    }

    FLAC__bool ok = FLAC__stream_decoder_process_until_end_of_metadata(decoder);
    FLAC__stream_decoder_finish(decoder);
    FLAC__stream_decoder_delete(decoder);

    if (!ok || ctx.has_error || !ctx.got_streaminfo) {
        if (out->error_msg[0] == '\0') {
            set_error(out->error_msg, sizeof(out->error_msg), "Invalid or corrupt FLAC file (missing STREAMINFO)");
        }
        return -3;
    }

    if (out->sample_rate <= 0 || out->channels <= 0 || out->bits_per_sample <= 0) {
        set_error(out->error_msg, sizeof(out->error_msg), "Invalid FLAC STREAMINFO parameters");
        return -4;
    }

    return 0;
}

int flac_inspect_path(const char *path, FlacInspectResult *out) {
    if (!path || !out) return -1;
    memset(out, 0, sizeof(*out));
    FILE *fp = fopen(path, "rb");
    if (!fp) {
        snprintf(out->error_msg, sizeof(out->error_msg), "Cannot open file: %s", strerror(errno));
        return -1;
    }
    return inspect_from_file(fp, out);
}

int flac_inspect_fd(int fd, FlacInspectResult *out) {
    if (fd < 0 || !out) return -1;
    memset(out, 0, sizeof(*out));
    int dup_fd = dup(fd);
    if (dup_fd < 0) {
        snprintf(out->error_msg, sizeof(out->error_msg), "dup() failed: %s", strerror(errno));
        return -1;
    }
    lseek(dup_fd, 0, SEEK_SET);
    FILE *fp = fdopen(dup_fd, "rb");
    if (!fp) {
        close(dup_fd);
        snprintf(out->error_msg, sizeof(out->error_msg), "fdopen() failed: %s", strerror(errno));
        return -1;
    }
    return inspect_from_file(fp, out);
}

void flac_inspect_free(FlacInspectResult *res) {
    if (!res) return;
    if (res->comments) {
        for (int i = 0; i < res->comment_count; i++) {
            free(res->comments[i].entry);
        }
        free(res->comments);
    }
    free(res->picture_data);
    free(res->picture_mime);
    free(res->picture_desc);
    if (res->cue_tracks) {
        for (int i = 0; i < res->cue_track_count; i++) {
            free(res->cue_tracks[i].indexes);
        }
        free(res->cue_tracks);
    }
    memset(res, 0, sizeof(*res));
}

/* ===========================
 *  SPLITTER (streaming pass)
 * =========================== */

typedef struct {
    const FlacSplitJob *job;
    int job_index;
    FLAC__StreamEncoder *encoder;
    FLAC__StreamMetadata *metadata[3];
    unsigned metadata_count;
    int started;
    int finished;
    uint64_t written_samples;
} ActiveEncoder;

typedef struct {
    ActiveEncoder *encoders;
    int encoder_count;
    int sample_rate;
    int channels;
    int bits_per_sample;
    uint64_t total_source_samples;
    uint64_t current_sample;
    uint64_t global_total_samples;
    uint64_t global_written_samples;
    int error_code;
    char *error_buf;
    size_t error_buf_size;
    FlacProgressFn on_progress;
    FlacCancelFn is_cancelled;
    void *user_data;
    int last_reported_pct;
} SplitCtx;

static void cleanup_encoder(ActiveEncoder *ae, int remove_temp) {
    if (ae->encoder) {
        FLAC__stream_encoder_finish(ae->encoder);
        FLAC__stream_encoder_delete(ae->encoder);
        ae->encoder = NULL;
    }
    for (unsigned i = 0; i < ae->metadata_count; i++) {
        if (ae->metadata[i]) {
            FLAC__metadata_object_delete(ae->metadata[i]);
            ae->metadata[i] = NULL;
        }
    }
    ae->metadata_count = 0;
    if (remove_temp && ae->job && ae->job->temp_output_path) {
        unlink(ae->job->temp_output_path);
    }
}

static int start_encoder(SplitCtx *ctx, ActiveEncoder *ae) {
    const FlacSplitJob *job = ae->job;
    FLAC__StreamEncoder *enc = FLAC__stream_encoder_new();
    if (!enc) {
        set_error(ctx->error_buf, ctx->error_buf_size, "Failed to allocate FLAC encoder");
        return -1;
    }

    int level = job->compression_level;
    if (level < 0) level = 0;
    if (level > 8) level = 8;

    FLAC__stream_encoder_set_channels(enc, (unsigned)ctx->channels);
    FLAC__stream_encoder_set_bits_per_sample(enc, (unsigned)ctx->bits_per_sample);
    FLAC__stream_encoder_set_sample_rate(enc, (unsigned)ctx->sample_rate);
    FLAC__stream_encoder_set_compression_level(enc, (unsigned)level);
    FLAC__stream_encoder_set_total_samples_estimate(enc, job->end_sample - job->start_sample);

    unsigned meta_idx = 0;

    /* 1. Vorbis Comments */
    if (job->comment_count > 0 && job->comment_keys && job->comment_values) {
        FLAC__StreamMetadata *vc = FLAC__metadata_object_new(FLAC__METADATA_TYPE_VORBIS_COMMENT);
        if (vc) {
            FLAC__StreamMetadata_VorbisComment_Entry entry;
            for (int i = 0; i < job->comment_count; i++) {
                if (job->comment_keys[i] && job->comment_values[i]) {
                    if (FLAC__metadata_object_vorbiscomment_entry_from_name_value_pair(
                            &entry, job->comment_keys[i], job->comment_values[i])) {
                        FLAC__metadata_object_vorbiscomment_append_comment(vc, entry, false);
                    }
                }
            }
            ae->metadata[meta_idx++] = vc;
        }
    }

    /* 2. Cover art PICTURE */
    if (job->picture_data && job->picture_size > 0) {
        FLAC__StreamMetadata *pic = FLAC__metadata_object_new(FLAC__METADATA_TYPE_PICTURE);
        if (pic) {
            pic->data.picture.type = (FLAC__StreamMetadata_Picture_Type)job->picture_type;
            FLAC__bool ok = FLAC__metadata_object_picture_set_mime_type(
                pic, (char *)(job->picture_mime ? job->picture_mime : "image/jpeg"), true
            );
            if (ok && job->picture_desc && job->picture_desc[0] != '\0') {
                ok = FLAC__metadata_object_picture_set_description(
                    pic, (FLAC__byte *)job->picture_desc, true
                );
            }
            if (ok) {
                ok = FLAC__metadata_object_picture_set_data(
                    pic, (FLAC__byte *)job->picture_data, (FLAC__uint32)job->picture_size, true
                );
            }
            if (ok) {
                ae->metadata[meta_idx++] = pic;
            } else {
                FLAC__metadata_object_delete(pic);
            }
        }
    }

    /* 3. Padding for future tag edits */
    FLAC__StreamMetadata *pad = FLAC__metadata_object_new(FLAC__METADATA_TYPE_PADDING);
    if (pad) {
        pad->length = 4096;
        ae->metadata[meta_idx++] = pad;
    }

    ae->metadata_count = meta_idx;
    if (meta_idx > 0) {
        FLAC__stream_encoder_set_metadata(enc, ae->metadata, meta_idx);
    }

    FLAC__StreamEncoderInitStatus status = FLAC__stream_encoder_init_file(
        enc, job->temp_output_path, NULL, NULL
    );
    if (status != FLAC__STREAM_ENCODER_INIT_STATUS_OK) {
        char msg[256];
        snprintf(msg, sizeof(msg), "Encoder init failed: %s", FLAC__StreamEncoderInitStatusString[status]);
        set_error(ctx->error_buf, ctx->error_buf_size, msg);
        FLAC__stream_encoder_delete(enc);
        ae->encoder = NULL;
        for (unsigned i = 0; i < ae->metadata_count; i++) {
            FLAC__metadata_object_delete(ae->metadata[i]);
            ae->metadata[i] = NULL;
        }
        ae->metadata_count = 0;
        return -1;
    }

    ae->encoder = enc;
    ae->started = 1;
    ae->written_samples = 0;
    return 0;
}

static int finish_encoder(SplitCtx *ctx, ActiveEncoder *ae) {
    if (!ae->encoder) return -1;
    FLAC__bool ok = FLAC__stream_encoder_finish(ae->encoder);
    FLAC__stream_encoder_delete(ae->encoder);
    ae->encoder = NULL;

    for (unsigned i = 0; i < ae->metadata_count; i++) {
        FLAC__metadata_object_delete(ae->metadata[i]);
        ae->metadata[i] = NULL;
    }
    ae->metadata_count = 0;

    if (!ok) {
        unlink(ae->job->temp_output_path);
        set_error(ctx->error_buf, ctx->error_buf_size, "Failed to finalize output FLAC file (disk full or I/O error)");
        return -1;
    }

    if (ae->job->final_output_path && ae->job->final_output_path[0] != '\0') {
        unlink(ae->job->final_output_path);
        if (rename(ae->job->temp_output_path, ae->job->final_output_path) != 0) {
            char msg[256];
            snprintf(msg, sizeof(msg), "Atomic rename failed: %s", strerror(errno));
            set_error(ctx->error_buf, ctx->error_buf_size, msg);
            unlink(ae->job->temp_output_path);
            return -1;
        }
    }

    ae->finished = 1;
    return 0;
}

static void split_metadata_cb(
    const FLAC__StreamDecoder *decoder,
    const FLAC__StreamMetadata *metadata,
    void *client_data
) {
    (void)decoder;
    SplitCtx *ctx = (SplitCtx *)client_data;
    if (metadata->type == FLAC__METADATA_TYPE_STREAMINFO) {
        ctx->sample_rate = (int)metadata->data.stream_info.sample_rate;
        ctx->channels = (int)metadata->data.stream_info.channels;
        ctx->bits_per_sample = (int)metadata->data.stream_info.bits_per_sample;
        ctx->total_source_samples = (uint64_t)metadata->data.stream_info.total_samples;
    }
}

static FLAC__StreamDecoderWriteStatus split_write_cb(
    const FLAC__StreamDecoder *decoder,
    const FLAC__Frame *frame,
    const FLAC__int32 *const buffer[],
    void *client_data
) {
    (void)decoder;
    SplitCtx *ctx = (SplitCtx *)client_data;

    if (ctx->is_cancelled && ctx->is_cancelled(ctx->user_data)) {
        ctx->error_code = 1; /* cancelled */
        return FLAC__STREAM_DECODER_WRITE_STATUS_ABORT;
    }

    if (ctx->channels <= 0 || ctx->sample_rate <= 0) {
        ctx->error_code = -2;
        set_error(ctx->error_buf, ctx->error_buf_size, "Corrupt FLAC: missing valid STREAMINFO");
        return FLAC__STREAM_DECODER_WRITE_STATUS_ABORT;
    }

    uint64_t frame_start = ctx->current_sample;
    uint64_t block_size = (uint64_t)frame->header.blocksize;
    uint64_t frame_end = frame_start + block_size;
    ctx->current_sample = frame_end;

    /* Feed overlapping jobs */
    int any_active = 0;
    for (int i = 0; i < ctx->encoder_count; i++) {
        ActiveEncoder *ae = &ctx->encoders[i];
        if (ae->finished) continue;

        uint64_t j_start = ae->job->start_sample;
        uint64_t j_end = ae->job->end_sample;

        if (frame_end <= j_start) {
            any_active = 1;
            continue;
        }
        if (frame_start >= j_end) {
            if (ae->started && !ae->finished) {
                if (finish_encoder(ctx, ae) != 0) {
                    ctx->error_code = -4;
                    return FLAC__STREAM_DECODER_WRITE_STATUS_ABORT;
                }
            }
            continue;
        }

        any_active = 1;
        if (!ae->started) {
            if (start_encoder(ctx, ae) != 0) {
                ctx->error_code = -3;
                return FLAC__STREAM_DECODER_WRITE_STATUS_ABORT;
            }
        }

        uint64_t slice_start = (frame_start > j_start) ? 0 : (j_start - frame_start);
        uint64_t slice_end = (frame_end < j_end) ? block_size : (j_end - frame_start);
        unsigned count = (unsigned)(slice_end - slice_start);

        if (count > 0) {
            const FLAC__int32 *sub_buf[FLAC__MAX_CHANNELS];
            for (int c = 0; c < ctx->channels; c++) {
                sub_buf[c] = buffer[c] + slice_start;
            }
            if (!FLAC__stream_encoder_process(ae->encoder, sub_buf, count)) {
                FLAC__StreamEncoderState st = FLAC__stream_encoder_get_state(ae->encoder);
                char msg[256];
                snprintf(msg, sizeof(msg), "FLAC encode failed: %s", FLAC__StreamEncoderStateString[st]);
                set_error(ctx->error_buf, ctx->error_buf_size, msg);
                ctx->error_code = -5;
                return FLAC__STREAM_DECODER_WRITE_STATUS_ABORT;
            }
            ae->written_samples += count;
            ctx->global_written_samples += count;
        }

        if (frame_end >= j_end) {
            if (finish_encoder(ctx, ae) != 0) {
                ctx->error_code = -4;
                return FLAC__STREAM_DECODER_WRITE_STATUS_ABORT;
            }
        }

        if (ctx->on_progress && ctx->global_total_samples > 0) {
            int pct = (int)((ctx->global_written_samples * 100ULL) / ctx->global_total_samples);
            if (pct != ctx->last_reported_pct || ae->finished) {
                ctx->last_reported_pct = pct;
                uint64_t track_total = j_end - j_start;
                ctx->on_progress(
                    ctx->user_data,
                    ae->job_index,
                    ae->written_samples,
                    track_total,
                    ctx->global_written_samples,
                    ctx->global_total_samples
                );
            }
        }
    }

    if (!any_active) {
        return FLAC__STREAM_DECODER_WRITE_STATUS_ABORT;
    }
    return FLAC__STREAM_DECODER_WRITE_STATUS_CONTINUE;
}

static void split_error_cb(
    const FLAC__StreamDecoder *decoder,
    FLAC__StreamDecoderErrorStatus status,
    void *client_data
) {
    (void)decoder;
    SplitCtx *ctx = (SplitCtx *)client_data;
    if (ctx->error_code == 0) {
        ctx->error_code = -10;
        char msg[256];
        snprintf(msg, sizeof(msg), "Corrupt FLAC frame: %s", FLAC__StreamDecoderErrorStatusString[status]);
        set_error(ctx->error_buf, ctx->error_buf_size, msg);
    }
}

static int run_split_from_file(
    FILE *fp,
    const FlacSplitJob *jobs,
    int job_count,
    FlacProgressFn on_progress,
    FlacCancelFn is_cancelled,
    void *user_data,
    char *error_buf,
    size_t error_buf_size
) {
    if (job_count <= 0 || !jobs) {
        fclose(fp);
        set_error(error_buf, error_buf_size, "No split jobs provided");
        return -1;
    }

    ActiveEncoder *encoders = (ActiveEncoder *)calloc((size_t)job_count, sizeof(ActiveEncoder));
    if (!encoders) {
        fclose(fp);
        set_error(error_buf, error_buf_size, "Out of memory");
        return -1;
    }

    uint64_t global_total = 0;
    for (int i = 0; i < job_count; i++) {
        if (jobs[i].end_sample <= jobs[i].start_sample || !jobs[i].temp_output_path) {
            free(encoders);
            fclose(fp);
            set_error(error_buf, error_buf_size, "Invalid split job range or temp path");
            return -1;
        }
        encoders[i].job = &jobs[i];
        encoders[i].job_index = i;
        global_total += (jobs[i].end_sample - jobs[i].start_sample);
    }

    SplitCtx ctx;
    memset(&ctx, 0, sizeof(ctx));
    ctx.encoders = encoders;
    ctx.encoder_count = job_count;
    ctx.global_total_samples = global_total;
    ctx.on_progress = on_progress;
    ctx.is_cancelled = is_cancelled;
    ctx.user_data = user_data;
    ctx.error_buf = error_buf;
    ctx.error_buf_size = error_buf_size;
    ctx.last_reported_pct = -1;

    FLAC__StreamDecoder *decoder = FLAC__stream_decoder_new();
    if (!decoder) {
        free(encoders);
        fclose(fp);
        set_error(error_buf, error_buf_size, "Failed to allocate FLAC decoder");
        return -1;
    }

    FLAC__stream_decoder_set_md5_checking(decoder, false);
    FLAC__StreamDecoderInitStatus init_status = FLAC__stream_decoder_init_FILE(
        decoder, fp, split_write_cb, split_metadata_cb, split_error_cb, &ctx
    );
    if (init_status != FLAC__STREAM_DECODER_INIT_STATUS_OK) {
        set_error(error_buf, error_buf_size, FLAC__StreamDecoderInitStatusString[init_status]);
        FLAC__stream_decoder_delete(decoder);
        free(encoders);
        return -2;
    }

    FLAC__stream_decoder_process_until_end_of_stream(decoder);
    FLAC__stream_decoder_finish(decoder);
    FLAC__stream_decoder_delete(decoder);

    /* Finalize any started encoders that reached EOF naturally */
    if (ctx.error_code == 0) {
        for (int i = 0; i < job_count; i++) {
            if (encoders[i].started && !encoders[i].finished) {
                if (finish_encoder(&ctx, &encoders[i]) != 0) {
                    ctx.error_code = -4;
                    break;
                }
            } else if (!encoders[i].finished) {
                ctx.error_code = -6;
                set_error(error_buf, error_buf_size, "Source FLAC ended before requested track range");
                break;
            }
        }
    }

    if (ctx.error_code != 0) {
        for (int i = 0; i < job_count; i++) {
            if (!encoders[i].finished) {
                cleanup_encoder(&encoders[i], 1);
            }
        }
    }

    free(encoders);
    return ctx.error_code;
}

int flac_split_path(
    const char *input_path,
    const FlacSplitJob *jobs,
    int job_count,
    FlacProgressFn on_progress,
    FlacCancelFn is_cancelled,
    void *user_data,
    char *error_buf,
    size_t error_buf_size
) {
    if (!input_path) {
        set_error(error_buf, error_buf_size, "Input path is NULL");
        return -1;
    }
    FILE *fp = fopen(input_path, "rb");
    if (!fp) {
        char msg[256];
        snprintf(msg, sizeof(msg), "Cannot open source FLAC: %s", strerror(errno));
        set_error(error_buf, error_buf_size, msg);
        return -1;
    }
    return run_split_from_file(fp, jobs, job_count, on_progress, is_cancelled, user_data, error_buf, error_buf_size);
}

int flac_split_fd(
    int input_fd,
    const FlacSplitJob *jobs,
    int job_count,
    FlacProgressFn on_progress,
    FlacCancelFn is_cancelled,
    void *user_data,
    char *error_buf,
    size_t error_buf_size
) {
    if (input_fd < 0) {
        set_error(error_buf, error_buf_size, "Invalid source file descriptor");
        return -1;
    }
    int dup_fd = dup(input_fd);
    if (dup_fd < 0) {
        char msg[256];
        snprintf(msg, sizeof(msg), "dup() failed: %s", strerror(errno));
        set_error(error_buf, error_buf_size, msg);
        return -1;
    }
    lseek(dup_fd, 0, SEEK_SET);
    FILE *fp = fdopen(dup_fd, "rb");
    if (!fp) {
        close(dup_fd);
        char msg[256];
        snprintf(msg, sizeof(msg), "fdopen() failed: %s", strerror(errno));
        set_error(error_buf, error_buf_size, msg);
        return -1;
    }
    return run_split_from_file(fp, jobs, job_count, on_progress, is_cancelled, user_data, error_buf, error_buf_size);
}

/* ===========================
 *  TEST HELPERS (generator & PCM dump)
 * =========================== */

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
) {
    if (!output_path || sample_rate <= 0 || channels <= 0 || channels > 8 ||
        (bits_per_sample != 16 && bits_per_sample != 24)) {
        set_error(error_buf, error_buf_size, "Invalid test FLAC parameters");
        return -1;
    }

    FLAC__StreamEncoder *enc = FLAC__stream_encoder_new();
    if (!enc) {
        set_error(error_buf, error_buf_size, "Failed to allocate test encoder");
        return -1;
    }

    FLAC__stream_encoder_set_channels(enc, (unsigned)channels);
    FLAC__stream_encoder_set_bits_per_sample(enc, (unsigned)bits_per_sample);
    FLAC__stream_encoder_set_sample_rate(enc, (unsigned)sample_rate);
    FLAC__stream_encoder_set_compression_level(enc, (unsigned)(compression_level < 0 ? 0 : (compression_level > 8 ? 8 : compression_level)));
    FLAC__stream_encoder_set_total_samples_estimate(enc, total_samples);

    FLAC__StreamMetadata *vc = NULL;
    if (comment_count > 0 && comment_keys && comment_values) {
        vc = FLAC__metadata_object_new(FLAC__METADATA_TYPE_VORBIS_COMMENT);
        if (vc) {
            FLAC__StreamMetadata_VorbisComment_Entry entry;
            for (int i = 0; i < comment_count; i++) {
                if (comment_keys[i] && comment_values[i] &&
                    FLAC__metadata_object_vorbiscomment_entry_from_name_value_pair(
                        &entry, comment_keys[i], comment_values[i])) {
                    FLAC__metadata_object_vorbiscomment_append_comment(vc, entry, false);
                }
            }
            FLAC__stream_encoder_set_metadata(enc, &vc, 1);
        }
    }

    FLAC__StreamEncoderInitStatus status = FLAC__stream_encoder_init_file(enc, output_path, NULL, NULL);
    if (status != FLAC__STREAM_ENCODER_INIT_STATUS_OK) {
        set_error(error_buf, error_buf_size, FLAC__StreamEncoderInitStatusString[status]);
        if (vc) FLAC__metadata_object_delete(vc);
        FLAC__stream_encoder_delete(enc);
        return -2;
    }

    const unsigned chunk = 4096;
    FLAC__int32 *interleaved = (FLAC__int32 *)malloc((size_t)chunk * (size_t)channels * sizeof(FLAC__int32));
    if (!interleaved) {
        FLAC__stream_encoder_finish(enc);
        FLAC__stream_encoder_delete(enc);
        if (vc) FLAC__metadata_object_delete(vc);
        set_error(error_buf, error_buf_size, "Out of memory");
        return -3;
    }

    uint32_t rng = seed ? seed : 0x12345678u;
    int32_t mask = (bits_per_sample == 16) ? 0xFFFF : 0xFFFFFF;
    int32_t sign_bit = (bits_per_sample == 16) ? 0x8000 : 0x800000;
    uint64_t remaining = total_samples;
    FLAC__bool ok = true;

    while (remaining > 0 && ok) {
        unsigned n = (remaining > chunk) ? chunk : (unsigned)remaining;
        for (unsigned i = 0; i < n; i++) {
            for (int c = 0; c < channels; c++) {
                rng = rng * 1664525u + 1013904223u;
                int32_t val = (int32_t)((rng >> 8) & (uint32_t)mask);
                if (val & sign_bit) val -= (mask + 1);
                interleaved[(size_t)i * (size_t)channels + (size_t)c] = val;
            }
        }
        ok = FLAC__stream_encoder_process_interleaved(enc, interleaved, n);
        remaining -= n;
    }

    free(interleaved);
    FLAC__bool finished = FLAC__stream_encoder_finish(enc);
    FLAC__stream_encoder_delete(enc);
    if (vc) FLAC__metadata_object_delete(vc);

    if (!ok || !finished) {
        unlink(output_path);
        set_error(error_buf, error_buf_size, "Test FLAC generation failed");
        return -4;
    }
    return 0;
}

typedef struct {
    FILE *out_fp;
    uint64_t samples;
    int sample_rate;
    int channels;
    int bps;
    int has_error;
    char *err_buf;
    size_t err_size;
} DecodePcmCtx;

static void decode_pcm_meta_cb(const FLAC__StreamDecoder *d, const FLAC__StreamMetadata *m, void *data) {
    (void)d;
    DecodePcmCtx *ctx = (DecodePcmCtx *)data;
    if (m->type == FLAC__METADATA_TYPE_STREAMINFO) {
        ctx->sample_rate = (int)m->data.stream_info.sample_rate;
        ctx->channels = (int)m->data.stream_info.channels;
        ctx->bps = (int)m->data.stream_info.bits_per_sample;
    }
}

static FLAC__StreamDecoderWriteStatus decode_pcm_write_cb(
    const FLAC__StreamDecoder *d,
    const FLAC__Frame *frame,
    const FLAC__int32 *const buffer[],
    void *data
) {
    (void)d;
    DecodePcmCtx *ctx = (DecodePcmCtx *)data;
    unsigned n = frame->header.blocksize;
    int ch = (int)frame->header.channels;
    for (unsigned i = 0; i < n; i++) {
        for (int c = 0; c < ch; c++) {
            int32_t sample = buffer[c][i];
            if (fwrite(&sample, sizeof(int32_t), 1, ctx->out_fp) != 1) {
                ctx->has_error = 1;
                set_error(ctx->err_buf, ctx->err_size, "Failed writing decoded PCM");
                return FLAC__STREAM_DECODER_WRITE_STATUS_ABORT;
            }
        }
    }
    ctx->samples += n;
    return FLAC__STREAM_DECODER_WRITE_STATUS_CONTINUE;
}

static void decode_pcm_error_cb(const FLAC__StreamDecoder *d, FLAC__StreamDecoderErrorStatus st, void *data) {
    (void)d;
    DecodePcmCtx *ctx = (DecodePcmCtx *)data;
    ctx->has_error = 1;
    set_error(ctx->err_buf, ctx->err_size, FLAC__StreamDecoderErrorStatusString[st]);
}

int flac_decode_to_pcm_file(
    const char *input_path,
    const char *output_pcm_path,
    uint64_t *out_samples,
    int *out_sample_rate,
    int *out_channels,
    int *out_bps,
    char *error_buf,
    size_t error_buf_size
) {
    FILE *out_fp = fopen(output_pcm_path, "wb");
    if (!out_fp) {
        set_error(error_buf, error_buf_size, "Cannot open PCM output file");
        return -1;
    }

    DecodePcmCtx ctx;
    memset(&ctx, 0, sizeof(ctx));
    ctx.out_fp = out_fp;
    ctx.err_buf = error_buf;
    ctx.err_size = error_buf_size;

    FLAC__StreamDecoder *dec = FLAC__stream_decoder_new();
    if (!dec) {
        fclose(out_fp);
        set_error(error_buf, error_buf_size, "Cannot allocate decoder");
        return -1;
    }

    FLAC__StreamDecoderInitStatus st = FLAC__stream_decoder_init_file(
        dec, input_path, decode_pcm_write_cb, decode_pcm_meta_cb, decode_pcm_error_cb, &ctx
    );
    if (st != FLAC__STREAM_DECODER_INIT_STATUS_OK) {
        set_error(error_buf, error_buf_size, FLAC__StreamDecoderInitStatusString[st]);
        FLAC__stream_decoder_delete(dec);
        fclose(out_fp);
        return -2;
    }

    FLAC__bool ok = FLAC__stream_decoder_process_until_end_of_stream(dec);
    FLAC__stream_decoder_finish(dec);
    FLAC__stream_decoder_delete(dec);
    fclose(out_fp);

    if (!ok || ctx.has_error) return -3;
    if (out_samples) *out_samples = ctx.samples;
    if (out_sample_rate) *out_sample_rate = ctx.sample_rate;
    if (out_channels) *out_channels = ctx.channels;
    if (out_bps) *out_bps = ctx.bps;
    return 0;
}

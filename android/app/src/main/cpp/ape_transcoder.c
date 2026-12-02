#ifndef APE_HOST_TEST
#include <jni.h>
#include <android/log.h>
#define LOG_TAG "MingJianApe"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)
#else
#define LOGI(...) fprintf(stderr, __VA_ARGS__)
#define LOGE(...) fprintf(stderr, __VA_ARGS__)
#endif
#include <libavcodec/avcodec.h>
#include <libavformat/avformat.h>
#include <libavutil/channel_layout.h>
#include <libavutil/error.h>
#include <libavutil/opt.h>
#include <libavutil/samplefmt.h>
#include <libswresample/swresample.h>
#include <stdio.h>
#include <string.h>

static char error_text[AV_ERROR_MAX_STRING_SIZE];

static const char *ff_error(int code) {
    error_text[0] = '\0';
    av_strerror(code, error_text, sizeof(error_text));
    return error_text;
}

static int write_encoded_packets(AVFormatContext *output, AVCodecContext *encoder,
                                 AVPacket *packet) {
    int result;
    while ((result = avcodec_receive_packet(encoder, packet)) == 0) {
        packet->stream_index = 0;
        result = av_interleaved_write_frame(output, packet);
        av_packet_unref(packet);
        if (result < 0) return result;
    }
    return result == AVERROR(EAGAIN) || result == AVERROR_EOF ? 0 : result;
}

static int encode_frame(AVFormatContext *output, AVCodecContext *encoder,
                        AVFrame *frame, AVPacket *packet) {
    int result = avcodec_send_frame(encoder, frame);
    if (result < 0) return result;
    return write_encoded_packets(output, encoder, packet);
}

typedef void (*transcode_progress_fn)(int percent, void *context);

static int transcode_paths(const char *input, const char *output,
                           transcode_progress_fn progress, void *progress_context) {
    int result = 0;
    AVFormatContext *in_format = NULL;
    AVFormatContext *out_format = NULL;
    AVCodecContext *decoder = NULL;
    AVCodecContext *encoder = NULL;
    AVFrame *decoded = NULL;
    AVFrame *converted = NULL;
    AVPacket *packet = NULL;
    SwrContext *resampler = NULL;
    uint8_t **resampled_data = NULL;
    int resampled_capacity = 0;
    int64_t next_pts = 0;
    int audio_stream = -1;
    int decode_had_error = 0;
    int decode_error_count = 0;
    int consecutive_decode_errors = 0;

    av_log_set_level(AV_LOG_ERROR);

    if ((result = avformat_open_input(&in_format, input, NULL, NULL)) < 0) {
        LOGE("open input failed: %s", ff_error(result));
        result = 1;
        goto cleanup;
    }
    if ((result = avformat_find_stream_info(in_format, NULL)) < 0) {
        LOGE("find stream info failed: %s", ff_error(result));
        result = 2;
        goto cleanup;
    }
    for (unsigned i = 0; i < in_format->nb_streams; i++) {
        if (in_format->streams[i]->codecpar->codec_type == AVMEDIA_TYPE_AUDIO) {
            audio_stream = (int) i;
            break;
        }
    }
    if (audio_stream < 0) {
        LOGE("APE has no audio stream");
        result = 3;
        goto cleanup;
    }

    const AVCodec *decoder_codec = avcodec_find_decoder(AV_CODEC_ID_APE);
    if (decoder_codec == NULL) {
        LOGE("APE decoder is absent from this build");
        result = 4;
        goto cleanup;
    }
    decoder = avcodec_alloc_context3(decoder_codec);
    if (decoder == NULL) {
        result = 5;
        goto cleanup;
    }
    if ((result = avcodec_parameters_to_context(
            decoder, in_format->streams[audio_stream]->codecpar)) < 0) {
        LOGE("decoder parameters failed: %s", ff_error(result));
        result = 5;
        goto cleanup;
    }
    decoder->pkt_timebase = in_format->streams[audio_stream]->time_base;
    int64_t total_samples = 0;
    AVStream *input_stream = in_format->streams[audio_stream];
    if (input_stream->duration > 0 && decoder->sample_rate > 0) {
        total_samples = av_rescale_q(
                input_stream->duration,
                input_stream->time_base,
                (AVRational) {1, decoder->sample_rate});
    }
    if (total_samples <= 0 && in_format->duration > 0 && decoder->sample_rate > 0) {
        total_samples = av_rescale(in_format->duration, decoder->sample_rate, AV_TIME_BASE);
    }
    int64_t decoded_samples = 0;
    int last_progress = -1;
    if ((result = avcodec_open2(decoder, decoder_codec, NULL)) < 0) {
        LOGE("open APE decoder failed: %s", ff_error(result));
        result = 5;
        goto cleanup;
    }

    const AVCodec *encoder_codec = avcodec_find_encoder(AV_CODEC_ID_FLAC);
    if (encoder_codec == NULL) {
        LOGE("FLAC encoder is absent from this build");
        result = 6;
        goto cleanup;
    }
    encoder = avcodec_alloc_context3(encoder_codec);
    if (encoder == NULL) {
        result = 6;
        goto cleanup;
    }
    int bits = decoder->bits_per_raw_sample;
    if (bits <= 0) {
        bits = decoder->sample_fmt == AV_SAMPLE_FMT_S32 ||
               decoder->sample_fmt == AV_SAMPLE_FMT_S32P ? 24 : 16;
    }
    encoder->sample_fmt = bits > 16 ? AV_SAMPLE_FMT_S32 : AV_SAMPLE_FMT_S16;
    encoder->bits_per_raw_sample = bits;
    encoder->sample_rate = decoder->sample_rate;
    if ((result = av_channel_layout_copy(&encoder->ch_layout, &decoder->ch_layout)) < 0 ||
        encoder->ch_layout.nb_channels <= 0) {
        int channels = decoder->ch_layout.nb_channels;
        av_channel_layout_uninit(&encoder->ch_layout);
        av_channel_layout_default(&encoder->ch_layout, channels > 0 ? channels : 2);
    }
    encoder->time_base = (AVRational) {1, encoder->sample_rate};
    if ((result = avcodec_open2(encoder, encoder_codec, NULL)) < 0) {
        LOGE("open FLAC encoder failed: %s", ff_error(result));
        result = 6;
        goto cleanup;
    }

    if ((result = avformat_alloc_output_context2(&out_format, NULL, "flac", output)) < 0 ||
        out_format == NULL) {
        LOGE("alloc FLAC output failed");
        result = 7;
        goto cleanup;
    }
    AVStream *out_stream = avformat_new_stream(out_format, NULL);
    if (out_stream == NULL ||
        (result = avcodec_parameters_from_context(out_stream->codecpar, encoder)) < 0) {
        LOGE("create FLAC stream failed");
        result = 7;
        goto cleanup;
    }
    out_stream->time_base = encoder->time_base;
    if (!(out_format->oformat->flags & AVFMT_NOFILE)) {
        if ((result = avio_open(&out_format->pb, output, AVIO_FLAG_WRITE)) < 0) {
            LOGE("open output failed: %s", ff_error(result));
            result = 7;
            goto cleanup;
        }
    }
    if ((result = avformat_write_header(out_format, NULL)) < 0) {
        LOGE("write FLAC header failed: %s", ff_error(result));
        result = 7;
        goto cleanup;
    }

    AVChannelLayout input_layout = decoder->ch_layout;
    if ((result = swr_alloc_set_opts2(
            &resampler,
            &encoder->ch_layout,
            encoder->sample_fmt,
            encoder->sample_rate,
            &input_layout,
            decoder->sample_fmt,
            decoder->sample_rate,
            0,
            NULL)) < 0 || resampler == NULL) {
        LOGE("create resampler failed");
        result = 8;
        goto cleanup;
    }
    if ((result = swr_init(resampler)) < 0) {
        LOGE("init resampler failed: %s", ff_error(result));
        result = 8;
        goto cleanup;
    }

    decoded = av_frame_alloc();
    converted = av_frame_alloc();
    packet = av_packet_alloc();
    if (decoded == NULL || converted == NULL || packet == NULL) {
        result = 9;
        goto cleanup;
    }
    converted->format = encoder->sample_fmt;
    converted->sample_rate = encoder->sample_rate;
    av_channel_layout_copy(&converted->ch_layout, &encoder->ch_layout);

    while ((result = av_read_frame(in_format, packet)) >= 0) {
        if (packet->stream_index != audio_stream) {
            av_packet_unref(packet);
            continue;
        }
        result = avcodec_send_packet(decoder, packet);
        av_packet_unref(packet);
        if (result < 0) {
            LOGE("send APE packet failed: %s", ff_error(result));
            decode_had_error = 1;
            decode_error_count += 1;
            consecutive_decode_errors += 1;
            avcodec_flush_buffers(decoder);
            if (consecutive_decode_errors > 64) break;
            continue;
        }
        while ((result = avcodec_receive_frame(decoder, decoded)) == 0) {
            decoded_samples += decoded->nb_samples;
            if (progress != NULL && total_samples > 0) {
                int percent = (int) (decoded_samples * 100 / total_samples);
                if (percent > 99) percent = 99;
                if (percent < 0) percent = 0;
                if (percent != last_progress) {
                    last_progress = percent;
                    progress(percent, progress_context);
                }
            }
            if (decoded->ch_layout.nb_channels <= 0) {
                av_channel_layout_default(&decoded->ch_layout, decoder->ch_layout.nb_channels);
            }
            int capacity = swr_get_out_samples(resampler, decoded->nb_samples);
            if (capacity > resampled_capacity) {
                av_freep(&resampled_data);
                if (av_samples_alloc_array_and_samples(
                        &resampled_data,
                        NULL,
                        encoder->ch_layout.nb_channels,
                        capacity,
                        encoder->sample_fmt,
                        0) < 0) {
                    result = 9;
                    goto cleanup;
                }
                resampled_capacity = capacity;
            }
            int samples = swr_convert(
                    resampler,
                    resampled_data,
                    capacity,
                    (const uint8_t **) decoded->extended_data,
                    decoded->nb_samples);
            if (samples < 0) {
                LOGE("resample failed: %s", ff_error(samples));
                result = 9;
                goto cleanup;
            }
            if (samples == 0) {
                av_frame_unref(decoded);
                continue;
            }
            int frame_size = encoder->frame_size > 0 ? encoder->frame_size : samples;
            int offset = 0;
            while (offset < samples) {
                int chunk = samples - offset;
                if (chunk > frame_size) chunk = frame_size;
                av_frame_unref(converted);
                converted->format = encoder->sample_fmt;
                converted->sample_rate = encoder->sample_rate;
                av_channel_layout_copy(&converted->ch_layout, &encoder->ch_layout);
                converted->nb_samples = chunk;
                converted->pts = next_pts;
                if ((result = av_frame_get_buffer(converted, 0)) < 0) {
                    result = 9;
                    goto cleanup;
                }
                if ((result = av_samples_copy(
                        converted->extended_data,
                        resampled_data,
                        0,
                        offset,
                        chunk,
                        encoder->ch_layout.nb_channels,
                        encoder->sample_fmt)) < 0) {
                    result = 9;
                    goto cleanup;
                }
                next_pts += chunk;
                if ((result = encode_frame(out_format, encoder, converted, packet)) < 0) {
                    LOGE("encode FLAC failed: %s", ff_error(result));
                    result = 9;
                    goto cleanup;
                }
                offset += chunk;
            }
            av_frame_unref(decoded);
        }
        if (result != AVERROR_EOF && result != AVERROR(EAGAIN)) {
            LOGE("decode APE failed: %s", ff_error(result));
            decode_had_error = 1;
            decode_error_count += 1;
            consecutive_decode_errors += 1;
            avcodec_flush_buffers(decoder);
            if (consecutive_decode_errors > 64) break;
            continue;
        }
        consecutive_decode_errors = 0;
    }
    if (result != AVERROR_EOF && !decode_had_error) {
        LOGE("read APE failed: %s", ff_error(result));
        result = 9;
        goto cleanup;
    }
    if (next_pts <= 0) {
        LOGE("APE decoded no samples");
        result = 9;
        goto cleanup;
    }
    if (decode_had_error) {
        LOGE("APE recovered past %d damaged packet(s); finalizing decoded audio",
             decode_error_count);
    }

    result = avcodec_send_packet(decoder, NULL);
    if (result < 0 && result != AVERROR_EOF && !decode_had_error) {
        LOGE("flush APE decoder failed: %s", ff_error(result));
        result = 9;
        goto cleanup;
    }
    while ((result = avcodec_receive_frame(decoder, decoded)) == 0) {
        av_frame_unref(decoded);
    }
    if ((result = encode_frame(out_format, encoder, NULL, packet)) < 0) {
        LOGE("flush FLAC failed: %s", ff_error(result));
        result = 9;
        goto cleanup;
    }
    if (progress != NULL && last_progress < 100) {
        progress(100, progress_context);
    }
    if ((result = av_write_trailer(out_format)) < 0) {
        LOGE("write FLAC trailer failed: %s", ff_error(result));
        result = 9;
        goto cleanup;
    }
    result = 0;

cleanup:
    if (resampled_data != NULL) {
        av_freep(&resampled_data[0]);
        av_freep(&resampled_data);
    }
    swr_free(&resampler);
    av_frame_free(&decoded);
    av_frame_free(&converted);
    av_packet_free(&packet);
    avcodec_free_context(&decoder);
    avcodec_free_context(&encoder);
    if (out_format != NULL) {
        if (out_format->pb != NULL) avio_closep(&out_format->pb);
        avformat_free_context(out_format);
    }
    avformat_close_input(&in_format);
    return result;
}

#ifndef APE_HOST_TEST
typedef struct {
    JNIEnv *env;
    jobject callback;
    jclass function1_class;
    jmethodID invoke;
    jclass integer_class;
    jmethodID value_of;
} JniProgress;

static void jni_progress_callback(int percent, void *context) {
    JniProgress *progress = (JniProgress *) context;
    if (progress == NULL || progress->callback == NULL ||
        progress->function1_class == NULL || progress->invoke == NULL ||
        progress->integer_class == NULL || progress->value_of == NULL) {
        return;
    }
    jobject boxed = (*progress->env)->CallStaticObjectMethod(
            progress->env, progress->integer_class, progress->value_of, percent);
    if (boxed == NULL) {
        (*progress->env)->ExceptionClear(progress->env);
        return;
    }
    (*progress->env)->CallObjectMethod(
            progress->env, progress->callback, progress->invoke, boxed);
    if ((*progress->env)->ExceptionCheck(progress->env)) {
        (*progress->env)->ExceptionClear(progress->env);
    }
    (*progress->env)->DeleteLocalRef(progress->env, boxed);
}

JNIEXPORT jint JNICALL
Java_com_dsh_musicplayer_ApeTranscoder_nativeTranscode(
        JNIEnv *env, jobject thiz, jstring input_path, jstring output_path,
        jobject callback) {
    (void) thiz;
    const char *input = (*env)->GetStringUTFChars(env, input_path, NULL);
    const char *output = (*env)->GetStringUTFChars(env, output_path, NULL);
    if (input == NULL || output == NULL) {
        if (input != NULL) (*env)->ReleaseStringUTFChars(env, input_path, input);
        if (output != NULL) (*env)->ReleaseStringUTFChars(env, output_path, output);
        return 10;
    }
    JniProgress progress = {env, callback, NULL, NULL, NULL, NULL};
    if (callback != NULL) {
        progress.function1_class = (*env)->FindClass(env, "kotlin/jvm/functions/Function1");
        progress.integer_class = (*env)->FindClass(env, "java/lang/Integer");
        if (progress.function1_class != NULL) {
            progress.invoke = (*env)->GetMethodID(
                    env, progress.function1_class, "invoke",
                    "(Ljava/lang/Object;)Ljava/lang/Object;");
        }
        if (progress.integer_class != NULL) {
            progress.value_of = (*env)->GetStaticMethodID(
                    env, progress.integer_class, "valueOf",
                    "(I)Ljava/lang/Integer;");
        }
    }
    int result = transcode_paths(
            input, output, callback == NULL ? NULL : jni_progress_callback, &progress);
    (*env)->ReleaseStringUTFChars(env, input_path, input);
    (*env)->ReleaseStringUTFChars(env, output_path, output);
    return result;
}
#endif

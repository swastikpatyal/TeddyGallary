package com.mygallery.app;

import android.content.Context;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.net.Uri;
import java.nio.ByteBuffer;

/** Cuts, mutes, turns and re-times a video by copying its frames, so no quality is lost. */
class VideoTools {
    static void export(Context c, Uri in, String outPath, long startUs, long endUs,
            boolean mute, int rotation, float speed) throws Exception {
        MediaExtractor source = new MediaExtractor();
        MediaMuxer muxer = null;
        try {
            source.setDataSource(c, in, null);
            muxer = new MediaMuxer(outPath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            int count = source.getTrackCount(), bufferSize = 8 * 1024 * 1024, open = 0;
            int[] target = new int[count];
            boolean[] isVideo = new boolean[count], finished = new boolean[count];
            for (int i = 0; i < count; i++) {
                target[i] = -1;
                MediaFormat f = source.getTrackFormat(i);
                String mime = f.getString(MediaFormat.KEY_MIME);
                isVideo[i] = mime.startsWith("video/");
                if (!isVideo[i] && (mute || !mime.startsWith("audio/"))) continue;
                target[i] = muxer.addTrack(f);
                source.selectTrack(i);
                open++;
                if (f.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE))
                    bufferSize = Math.max(bufferSize, f.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE));
            }
            muxer.setOrientationHint(rotation % 360);
            muxer.start();
            source.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC);

            ByteBuffer buffer = ByteBuffer.allocate(bufferSize);
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            long base = -1;
            int written = 0;
            while (open > 0) {
                int track = source.getSampleTrackIndex();
                if (track < 0) break;
                long time = source.getSampleTime();
                if (base < 0) base = time;
                if (time > endUs && !finished[track]) {
                    finished[track] = true;
                    open--;
                }
                if (!finished[track]) {
                    int size = source.readSampleData(buffer, 0);
                    if (size < 0) break;
                    int flags = (source.getSampleFlags() & MediaExtractor.SAMPLE_FLAG_SYNC) != 0
                            ? MediaCodec.BUFFER_FLAG_SYNC_FRAME : 0;
                    info.set(0, size, (long) (Math.max(0, time - base) / speed), flags);
                    muxer.writeSampleData(target[track], buffer, info);
                    if (isVideo[track]) written++;
                }
                source.advance();
            }
            if (written == 0) throw new IllegalStateException("nothing to save");
            muxer.stop();
        } finally {
            source.release();
            if (muxer != null) muxer.release();
        }
    }
}

package com.google.android.exoplayer2.text;

/** Uses the bundled player parsers on a background thread. */
public final class TranscriptDecoder {
    private TranscriptDecoder() {}

    public static Subtitle parse(byte[] bytes, boolean webvtt) throws SubtitleDecoderException {
        SimpleSubtitleDecoder decoder = webvtt ? new com.google.android.exoplayer2.text.webvtt.WebvttDecoder()
                : new com.google.android.exoplayer2.text.ttml.TtmlDecoder();
        try {
            return decoder.decode(bytes,bytes.length,true);
        } finally {
            decoder.release();
        }
    }
}

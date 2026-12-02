package com.dsh.musicplayer;

import static org.junit.Assert.assertTrue;

import android.content.Context;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.IOException;
import java.io.InputStream;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class BundledModelAssetTest {
    @Test
    public void requiredModelFilesAreReadableFromApkAssets() throws IOException {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertReadable(context, "asr", "encoder-epoch-99-avg-1.int8.onnx", 1024 * 1024);
        assertReadable(context, "asr", "decoder-epoch-99-avg-1.onnx", 1024 * 1024);
        assertReadable(context, "asr", "joiner-epoch-99-avg-1.int8.onnx", 1024 * 1024);
        assertReadable(context, "asr", "tokens.txt", 1024);
    }

    @Test
    public void englishPunctuationFilesAreReadableFromApkAssets() throws IOException {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertReadable(context, "punct-en", "model.int8.onnx", 1024 * 1024);
        assertReadable(context, "punct-en", "bpe.vocab", 1024);
    }

    private static void assertReadable(Context context, String directory, String name, long minimumBytes)
            throws IOException {
        try (InputStream input = context.getAssets().open(directory + "/" + name)) {
            byte[] buffer = new byte[64 * 1024];
            long total = 0;
            int count;
            while ((count = input.read(buffer)) >= 0) {
                total += count;
            }
            assertTrue(name + " is too small: " + total, total > minimumBytes);
        }
    }
}

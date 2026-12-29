package com.worksap.nlp.sudachi;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Instead of Sudachi's own class of this name (Apache License 2.0, Works Applications), which releases the
 * memory through a method handle: that can't be in an app for Android 7, though nothing of it runs there.
 * Android has no such way to release it, so there it did nothing either: the garbage collector does.
 */
public class MMap {
    private MMap() {
    }

    public static ByteBuffer map(String filename) throws IOException {
        return map(Paths.get(filename));
    }

    public static ByteBuffer map(Path path) throws IOException {
        try (FileChannel file = FileChannel.open(path)) {
            if (file.size() > Integer.MAX_VALUE) throw new IOException("impossible to map more than 2GB");
            return file.map(FileChannel.MapMode.READ_ONLY, 0, file.size()).order(ByteOrder.LITTLE_ENDIAN);
        }
    }

    public static void unmap(ByteBuffer buffer) throws IOException {
    }
}

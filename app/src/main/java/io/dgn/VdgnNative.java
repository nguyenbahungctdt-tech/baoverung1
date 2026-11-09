package io.dgn;

import androidx.annotation.Keep;
import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.MappedByteBuffer;
import java.nio.channels.FileChannel;

@Keep
public final class VdgnNative {
    @Keep
    public static final int[] DEFAULT_LIMITS = new int[]{
        1073741824, 900000, 268435456, 1073741824, 65536, 1000000, 262144, 4194304, 1073741824, 4096, 1048576, 900000, 256
    };

    static {
        try {
            System.loadLibrary("c++_shared");
        } catch (Throwable ignored) {}
        try {
            System.loadLibrary("vdgn");
        } catch (Throwable t) {
            android.util.Log.e("VdgnNative", "Failed to load libvdgn.so: " + t.getMessage());
        }
    }

    public static MappedByteBuffer mapFile(File file) throws IOException {
        RandomAccessFile raf = new RandomAccessFile(file, "r");
        try {
            FileChannel channel = raf.getChannel();
            try {
                MappedByteBuffer map = channel.map(FileChannel.MapMode.READ_ONLY, 0L, channel.size());
                return map;
            } finally {
                channel.close();
            }
        } finally {
            raf.close();
        }
    }

    @Keep
    public static native String coreVersion();

    @Keep
    public static native String detectFormat(ByteBuffer byteBuffer);

    @Keep
    public static native String inspectV8Container(ByteBuffer byteBuffer, int includeEntries);

    @Keep
    public static native void readV8Streaming(
        ByteBuffer byteBuffer,
        int[] limits,
        boolean includeRawBytes,
        boolean includeLinkages,
        V8ElementVisitor visitor
    );
}

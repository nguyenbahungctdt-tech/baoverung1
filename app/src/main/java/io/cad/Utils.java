package io.cad;

import androidx.annotation.Keep;
import android.util.Log;

@Keep
public class Utils {
    public static final int COORD_FILTER_OFF = 0;
    public static final int COORD_FILTER_ORIGIN_AND_OUTLIERS = 2;
    public static final int COORD_FILTER_ORIGIN_ONLY = 1;

    public static final int HATCH_KEEP_ALL = 0;
    public static final int HATCH_SKIP_SUSPECT = 1;
    public static final int HATCH_SKIP_ALL = 2;

    static {
        try {
            System.loadLibrary("c++_shared");
        } catch (Throwable ignored) {}
        try {
            System.loadLibrary("vcad");
            Log.d("io.cad.Utils", "Successfully loaded libvcad.so");
        } catch (Throwable t) {
            Log.e("io.cad.Utils", "Failed to load libvcad.so: " + t.getMessage());
        }
    }

    @Keep
    public static native String convertAnyToBinaryDxfR2004(String src, String dest, int coordFilter, int hatchMode, boolean skipPaperSpace);

    @Keep
    public static native String convertAnyToDwgR2000(String src, String dest, int flag);

    @Keep
    public static native String convertDwgToDxfAscii(String src, String dest, int flag);

    @Keep
    public static native String convertDwgToDxfBinary(String src, String dest, int flag);

    @Keep
    public static native String convertDxfToDwg(String src, String dest, int flag);

    @Keep
    public static native String detectCadFormat(String path);

    @Keep
    public static native String getModelSpaceExtent(String path, boolean flag1, boolean flag2);

    @Keep
    public static native String getModelSpaceExtentRobust(String path, boolean flag, double tolerance);

    @Keep
    public static native String normalizeDxfToBinary(String src, String dest, int flag);
}

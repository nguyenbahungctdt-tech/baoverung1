#include <jni.h>
#include <string>
#include <vector>
#include <android/log.h>
#include <strings.h>
#include <cstring>
#include <zlib.h>
#include <dlfcn.h>
#include <link.h>
#include <elf.h>

#define LOG_TAG "NativeGdalParser"
#define LOGD(...) __android_log_print(ANDROID_LOG_DEBUG, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

// Declare GDAL/OGR C-API functions directly to avoid header dependencies
typedef void* GDALDatasetH;
typedef void* GDALDriverH;
typedef void* OGRLayerH;
typedef void* OGRFeatureH;
typedef void* OGRFieldDefnH;
typedef void* OGRGeometryH;

#define CPL_STDCALL

typedef enum {
    CE_None = 0,
    CE_Debug = 1,
    CE_Warning = 2,
    CE_Failure = 3,
    CE_Fatal = 4
} CPLErr;

typedef void (*CPLErrorHandler)(CPLErr, int, const char *);

extern "C" {
    void CPLSetConfigOption(const char*, const char*);
    CPLErrorHandler CPLSetErrorHandler(CPLErrorHandler);
    void GDALAllRegister();
    GDALDatasetH GDALOpenEx(const char*, unsigned int, const char* const*, const char* const*, const char* const*);
    int GDALDatasetGetLayerCount(GDALDatasetH);
    OGRLayerH GDALDatasetGetLayer(GDALDatasetH, int);
    OGRFeatureH OGR_L_GetNextFeature(OGRLayerH);
    long long OGR_F_GetFID(OGRFeatureH);
    int OGR_F_GetFieldCount(OGRFeatureH);
    const char* OGR_F_GetStyleString(OGRFeatureH);
    OGRFieldDefnH OGR_F_GetFieldDefnRef(OGRFeatureH, int);
    const char* OGR_Fld_GetNameRef(OGRFieldDefnH);
    int OGR_Fld_GetWidth(OGRFieldDefnH);
    const char* OGR_F_GetFieldAsString(OGRFeatureH, int);
    OGRGeometryH OGR_F_GetGeometryRef(OGRFeatureH);
    OGRGeometryH OGR_G_GetLinearGeometry(OGRGeometryH, double, const char* const*);
    int OGR_G_GetGeometryType(OGRGeometryH);
    double OGR_G_GetX(OGRGeometryH, int);
    double OGR_G_GetY(OGRGeometryH, int);
    int OGR_G_GetPointCount(OGRGeometryH);
    int OGR_G_GetGeometryCount(OGRGeometryH);
    OGRGeometryH OGR_G_GetGeometryRef(OGRGeometryH, int);
    void OGR_G_DestroyGeometry(OGRGeometryH);
    void OGR_F_Destroy(OGRFeatureH);
    void GDALClose(GDALDatasetH);
    const char* OGR_L_GetName(OGRLayerH);
    int GDALGetRasterCount(GDALDatasetH);
    int GDALGetRasterXSize(GDALDatasetH);
    int GDALGetRasterYSize(GDALDatasetH);
    int GDALGetGeoTransform(GDALDatasetH, double*);
    GDALDriverH GDALGetDriverByName(const char*);
    GDALDatasetH GDALCreate(GDALDriverH, const char*, int, int, int, int, char**);
    OGRLayerH GDALDatasetCopyLayer(GDALDatasetH, OGRLayerH, const char*, char**);
}

struct GeomPart {
    int shapeType; // 0: Point, 1: Line, 2: Polygon
    std::vector<double> lats;
    std::vector<double> lons;
};

static const char* getTcvn3Utf8(unsigned char c) {
    switch (c) {
        // Lowercase base & accented
        case 0xA1: return "\xC4\x83"; // ă
        case 0xA2: return "\xC3\xA2"; // â
        case 0xA3: return "\xC3\xAA"; // ê
        case 0xA4: return "\xC3\xB4"; // ô
        case 0xA5: return "\xC6\xA1"; // ơ
        case 0xA6: return "\xC6\xB0"; // ư
        case 0xA7: return "\xC4\x91"; // đ
        case 0xE6: return "\xC3\xA2"; // â
        case 0xF7: return "\xC3\xB4"; // ô
        case 0xFD: return "\xC6\xA1"; // ơ

        // Uppercase base
        case 0xA8: return "\xC4\x82"; // Ă
        case 0xA9: return "\xC3\x82"; // Â
        case 0xAA: return "\xC3\x8A"; // Ê
        case 0xAB: return "\xC3\x94"; // Ô
        case 0xAC: return "\xC6\xA0"; // Ơ
        case 0xAD: return "\xC6\xAF"; // Ư
        case 0xAE: return "\xC4\x90"; // Đ
        case 0xCA: return "\xC4\x90"; // Đ

        // Capital A accents
        case 0x80: return "\xC3\x80"; // À
        case 0x81: return "\xE1\xBA\xA2"; // Ả
        case 0x82: return "\xC3\x83"; // Ã
        case 0x83: return "\xC3\x81"; // Á
        case 0x84: return "\xE1\xBA\xA4"; // Ạ
        case 0x85: return "\xE1\xBA\xA6"; // Ằ
        case 0x86: return "\xE1\xBA\xA8"; // Ẳ
        case 0x87: return "\xE1\xBA\xAA"; // Ẵ
        case 0x88: return "\xE1\xBA\xAC"; // Ắ
        case 0x89: return "\xE1\xBA\xAE"; // Ặ
        case 0x8A: return "\xE1\xBA\xB0"; // Ầ
        case 0x8B: return "\xE1\xBA\xB2"; // Ẩ
        case 0x8C: return "\xE1\xBA\xB4"; // Ẫ
        case 0x8D: return "\xE1\xBA\xB6"; // Ấ
        case 0x8E: return "\xE1\xBA\xB8"; // Ậ

        // Lowercase a accents
        case 0xB8: return "\xC3\xA0"; // à
        case 0xB5: return "\xE1\xBA\xA3"; // ả
        case 0xB6: return "\xC3\xA3"; // ã
        case 0xB7: return "\xC3\xA1"; // á
        case 0xB9: return "\xE1\xBA\xA5"; // ạ
        case 0xBB: return "\xE1\xBA\xA7"; // ằ
        case 0xBC: return "\xE1\xBA\xA9"; // ẳ
        case 0xBD: return "\xE1\xBA\xAB"; // ẵ
        case 0xBE: return "\xE1\xBA\xAD"; // ắ
        case 0xC1: return "\xE1\xBA\xAF"; // ặ
        case 0xC4: return "\xE1\xBA\xB1"; // ầ
        case 0xC5: return "\xE1\xBA\xB3"; // ẩ
        case 0xC6: return "\xE1\xBA\xB5"; // ẫ
        case 0xC7: return "\xE1\xBA\xB7"; // ấ
        case 0xC8: return "\xE1\xBA\xB9"; // ậ

        // Lowercase e accents
        case 0xE1: return "\xC3\xA8"; // è
        case 0xE2: return "\xE1\xBA\xBB"; // ẻ
        case 0xE3: return "\xE1\xBA\xBD"; // ẽ
        case 0xE4: return "\xC3\xA9"; // é
        case 0xE5: return "\xE1\xBA\xBF"; // ẹ
        case 0xE7: return "\xE1\xBB\x81"; // ề
        case 0xE8: return "\xE1\xBB\x83"; // ể
        case 0xE9: return "\xE1\xBB\x85"; // ễ
        case 0xEA: return "\xE1\xBB\x87"; // ế
        case 0xEB: return "\xE1\xBB\x89"; // ệ

        // Lowercase i accents
        case 0xCC: return "\xC3\xAC"; // ì
        case 0xCE: return "\xE1\xBB\x8B"; // ỉ
        case 0xEF: return "\xE1\xBB\x8D"; // ĩ
        case 0xD2: return "\xC3\xAD"; // í
        case 0xF1: return "\xE1\xBB\x8F"; // ị

        // Capital O/U/Y accents (TCVN3 .VnTimeH)
        case 0x90: return "\xE1\xBA\xBC"; // Ẻ
        case 0x91: return "\xE1\xBA\xBE"; // Ẽ
        case 0x92: return "\xC3\x89"; // É
        case 0x93: return "\xE1\xBA\xB8"; // Ẹ
        case 0x94: return "\xE1\xBB\x80"; // Ề
        case 0x95: return "\xE1\xBB\x82"; // Ể
        case 0x96: return "\xE1\xBB\x84"; // Ễ
        case 0x97: return "\xE1\xBB\x86"; // Ế
        case 0x98: return "\xE1\xBB\x88"; // Ệ
        case 0x99: return "\xC3\x8C"; // Ì
        case 0x9A: return "\xE1\xBB\x8A"; // Ỉ
        case 0x9B: return "\xE1\xBB\x8C"; // Ĩ
        case 0x9C: return "\xC3\x8D"; // Í
        case 0x9D: return "\xE1\xBB\x8E"; // Ị
        case 0x9E: return "\xC3\x92"; // Ò
        case 0x9F: return "\xE1\xBB\x90"; // Ỏ
        case 0xA0: return "\xC3\x95"; // Õ
        case 0xDE: return "\xC3\x93"; // Ó
        case 0xDF: return "\xE1\xBB\x8E"; // Ọ
        case 0xE0: return "\xE1\xBB\x92"; // Ồ
        case 0x8F: return "\xC3\x88"; // È

        // Lowercase o accents
        case 0xF2: return "\xC3\xB2"; // ò
        case 0xF3: return "\xE1\xBB\x91"; // ỏ
        case 0xF4: return "\xC3\xB5"; // õ
        case 0xF5: return "\xC3\xB3"; // ó
        case 0xF6: return "\xE1\xBB\x93"; // ọ
        case 0xF8: return "\xE1\xBB\x95"; // ồ
        case 0xF9: return "\xE1\xBB\x97"; // ổ
        case 0xFA: return "\xE1\xBB\x99"; // ỗ
        case 0xFB: return "\xE1\xBB\x9B"; // ố
        case 0xFC: return "\xE1\xBB\x9D"; // ộ
        case 0xFE: return "\xE1\xBB\x9F"; // ờ
        case 0xFF: return "\xE1\xBB\xA1"; // ở

        // Lowercase u & y accents
        case 0xD3: return "\xC3\xB9"; // ù
        case 0xD4: return "\xE1\xBB\xA7"; // ủ
        case 0xD5: return "\xC5\xA9"; // ũ
        case 0xD6: return "\xC3\xBA"; // ú
        case 0xD8: return "\xE1\xBB\xA5"; // ụ
        case 0xD9: return "\xE1\xBB\xAB"; // ừ
        case 0xDA: return "\xE1\xBB\xAD"; // ử
        case 0xDB: return "\xE1\xBB\xAF"; // ữ
        case 0xDC: return "\xE1\xBB\xA9"; // ứ
        case 0x118: return "\xE1\xBB\xB7"; // ỷ
        case 0x119: return "\xE1\xBB\xB9"; // ỹ
        case 0x11A: return "\xC3\xBD"; // ý
        case 0x11B: return "\xE1\xBB\xB5"; // ỵ
        case 0xD7: return "\xC3\xAD"; // í
        default: return nullptr;
    }
}

static jstring createSafeJString(JNIEnv* env, const char* str, int maxLen = 256) {
    if (!str) return env->NewStringUTF("");

    const unsigned char* bytes = (const unsigned char*)str;
    std::string safeStr;

    int count = 0;
    while (bytes[count] != '\0' && count < maxLen) {
        count++;
    }

    int i = 0;
    while (i < count) {
        unsigned char c = bytes[i];
        if (c < 0x80) { // Valid ASCII
            safeStr.push_back(c);
            i++;
        } else if ((c & 0xE0) == 0xC0 && i + 1 < count && (bytes[i+1] & 0xC0) == 0x80) { // 2-byte UTF-8
            safeStr.push_back(c);
            safeStr.push_back(bytes[i+1]);
            i += 2;
        } else if ((c & 0xF0) == 0xE0 && i + 2 < count && (bytes[i+1] & 0xC0) == 0x80 && (bytes[i+2] & 0xC0) == 0x80) { // 3-byte UTF-8
            safeStr.push_back(c);
            safeStr.push_back(bytes[i+1]);
            safeStr.push_back(bytes[i+2]);
            i += 3;
        } else { // Single-byte non-ASCII (TCVN3 / VNI / Windows-1258 / CP1252)
            const char* tcvnUtf8 = getTcvn3Utf8(c);
            if (tcvnUtf8) {
                safeStr.append(tcvnUtf8);
            } else {
                safeStr.push_back(0xC0 | (c >> 6));
                safeStr.push_back(0x80 | (c & 0x3F));
            }
            i++;
        }
    }
    return env->NewStringUTF(safeStr.c_str());
}

static void extractGeomParts(OGRGeometryH hGeom, std::vector<GeomPart>& parts) {
    if (!hGeom) return;

    OGRGeometryH hLinear = nullptr;
    if (OGR_G_GetLinearGeometry) {
        hLinear = OGR_G_GetLinearGeometry(hGeom, 1.0, nullptr);
    }
    OGRGeometryH hTarget = hLinear ? hLinear : hGeom;

    int type = OGR_G_GetGeometryType(hTarget);
    // Flatten 2.5D, 3D, Z, M, ISO geometry flags
    int baseType = (type & 0x7FFFFFFF) % 1000;

    if (baseType == 1) { // Point
        GeomPart p;
        p.shapeType = 0;
        p.lons.push_back(OGR_G_GetX(hTarget, 0));
        p.lats.push_back(OGR_G_GetY(hTarget, 0));
        parts.push_back(p);
    } else if (baseType == 2 || baseType == 8) { // LineString or CircularString
        GeomPart p;
        p.shapeType = 1;
        int nPts = OGR_G_GetPointCount(hTarget);
        for (int i = 0; i < nPts; i++) {
            p.lons.push_back(OGR_G_GetX(hTarget, i));
            p.lats.push_back(OGR_G_GetY(hTarget, i));
        }
        if (!p.lats.empty()) parts.push_back(p);
    } else if (baseType == 3 || baseType == 10 || baseType == 13 || baseType == 16 || baseType == 17) { // Polygon, CurvePolygon, PolyhedralSurface, TIN, Triangle
        int ringCount = OGR_G_GetGeometryCount(hTarget);
        if (ringCount > 0) {
            for (int r = 0; r < ringCount; r++) {
                OGRGeometryH hRing = OGR_G_GetGeometryRef(hTarget, r);
                if (hRing) {
                    int ringPts = OGR_G_GetPointCount(hRing);
                    if (ringPts > 0) {
                        GeomPart p;
                        p.shapeType = 2;
                        for (int i = 0; i < ringPts; i++) {
                            p.lons.push_back(OGR_G_GetX(hRing, i));
                            p.lats.push_back(OGR_G_GetY(hRing, i));
                        }
                        if (!p.lats.empty()) parts.push_back(p);
                    } else {
                        extractGeomParts(hRing, parts);
                    }
                }
            }
        } else {
            GeomPart p;
            p.shapeType = 2;
            int nPts = OGR_G_GetPointCount(hTarget);
            for (int i = 0; i < nPts; i++) {
                p.lons.push_back(OGR_G_GetX(hTarget, i));
                p.lats.push_back(OGR_G_GetY(hTarget, i));
            }
            if (!p.lats.empty()) parts.push_back(p);
        }
    } else if (baseType == 4 || baseType == 5 || baseType == 6 || baseType == 7 || baseType == 9 || baseType == 11 || baseType == 12) { // Multi*, GeometryCollection, CompoundCurve, MultiCurve, MultiSurface
        int geomCount = OGR_G_GetGeometryCount(hTarget);
        for (int g = 0; g < geomCount; g++) {
            OGRGeometryH hSub = OGR_G_GetGeometryRef(hTarget, g);
            if (hSub) extractGeomParts(hSub, parts);
        }
    }

    if (hLinear) {
        OGR_G_DestroyGeometry(hLinear);
    }
}

static void SilentCPLErrorHandler(CPLErr eErrClass, int nError, const char *pszErrorMsg) {
    if (eErrClass == CE_Failure || eErrClass == CE_Fatal) {
        LOGE("GDAL CPL Error (%d, class %d): %s", nError, eErrClass, pszErrorMsg ? pszErrorMsg : "unknown");
    } else {
        LOGD("GDAL CPL Notice (%d): %s", nError, pszErrorMsg ? pszErrorMsg : "");
    }
}

extern "C"
JNIEXPORT void JNICALL
Java_com_baoverung_app_gis_NativeGdalParser_setGdalDataPathNative(JNIEnv *env, jobject thiz, jstring path) {
    if (!path) return;
    const char *pszPath = env->GetStringUTFChars(path, nullptr);
    if (pszPath) {
        LOGD("Setting GDAL_DATA, PROJ_LIB, and PROJ_DATA path in C++ Native: %s", pszPath);
        CPLSetErrorHandler(SilentCPLErrorHandler);
        CPLSetConfigOption("GDAL_DATA", pszPath);
        CPLSetConfigOption("PROJ_LIB", pszPath);
        CPLSetConfigOption("PROJ_DATA", pszPath);
        env->ReleaseStringUTFChars(path, pszPath);
    }
}

extern "C"
JNIEXPORT jstring JNICALL
Java_com_baoverung_app_gis_NativeGdalParser_decodeNative(JNIEnv *env, jobject thiz, jbyteArray bytesArray) {
    if (!bytesArray) return env->NewStringUTF("");
    jsize len = env->GetArrayLength(bytesArray);
    if (len <= 0) return env->NewStringUTF("");

    jbyte* bytes = env->GetByteArrayElements(bytesArray, nullptr);
    std::string safeStr;
    safeStr.reserve(len * 2);

    for (jsize i = 0; i < len; i++) {
        unsigned char c = (unsigned char)bytes[i];
        if (c < 0x80) {
            safeStr.push_back(c);
        } else {
            const char* tcvnUtf8 = getTcvn3Utf8(c);
            if (tcvnUtf8) {
                safeStr.append(tcvnUtf8);
            } else {
                safeStr.push_back(0xC0 | (c >> 6));
                safeStr.push_back(0x80 | (c & 0x3F));
            }
        }
    }

    env->ReleaseByteArrayElements(bytesArray, bytes, JNI_ABORT);
    return env->NewStringUTF(safeStr.c_str());
}

extern "C"
JNIEXPORT jobject JNICALL
Java_com_baoverung_app_gis_NativeGdalParser_readGisLayerNative(JNIEnv *env, jobject thiz, jstring path, jlong layerId) {
    if (!path) return nullptr;
    const char *pszPath = env->GetStringUTFChars(path, nullptr);
    if (!pszPath) return nullptr;

    LOGD("Opening GIS file with GDAL Native: %s", pszPath);

    jclass arrayListClass = env->FindClass("java/util/ArrayList");
    jmethodID arrayListInit = env->GetMethodID(arrayListClass, "<init>", "()V");
    jmethodID arrayListAdd = env->GetMethodID(arrayListClass, "add", "(Ljava/lang/Object;)Z");
    jobject featureList = env->NewObject(arrayListClass, arrayListInit);

    jclass parserClass = env->FindClass("com/baoverung/app/gis/NativeGdalParser");
    jmethodID createFeatMethod = nullptr;
    if (parserClass) {
        createFeatMethod = env->GetStaticMethodID(parserClass, "createFeature",
            "(Ljava/lang/String;JI[D[D[Ljava/lang/String;[Ljava/lang/String;DDDD)Lcom/baoverung/app/data/model/GisFeature;");
    }

    if (!parserClass || !createFeatMethod) {
        LOGE("Failed to find NativeGdalParser class or createFeature method");
        if (env->ExceptionCheck()) env->ExceptionClear();
        env->ReleaseStringUTFChars(path, pszPath);
        return featureList;
    }

    // Set CPL configuration options for encodings and filename UTF-8 support
    CPLSetErrorHandler(SilentCPLErrorHandler);
    CPLSetConfigOption("GDAL_FILENAME_IS_UTF8", "YES");
    CPLSetConfigOption("SHAPE_ENCODING", "");
    CPLSetConfigOption("OGR_TAB_ENCODING", "");
    CPLSetConfigOption("DXF_ENCODING", nullptr); // để driver tự dùng $DWGCODEPAGE (ANSI_1258...) thay vì ép UTF-8
    CPLSetConfigOption("DXF_INLINE_BLOCKS", "TRUE");
    CPLSetConfigOption("DXF_MERGE_BLOCK_GEOMETRIES", "FALSE");
    CPLSetConfigOption("DXF_TRANSLATE_ESCAPE_SEQUENCES", "TRUE");
    CPLSetConfigOption("DXF_INCLUDE_RAW_CODE_VALUES", "FALSE");
    CPLSetConfigOption("DGN_ENCODING", "UTF-8");
    CPLSetConfigOption("DGN_ALL_ELEMENTS", "YES");
    CPLSetConfigOption("DGN_MULTI_LAYER", "YES");
    CPLSetConfigOption("OGR_DGN_ALL_ELEMENTS", "YES");

    GDALAllRegister();

    // Auto-prefix /vsizip/ for KMZ archives if needed
    std::string targetPath = pszPath;
    if (targetPath.length() >= 4 &&
        (targetPath.compare(targetPath.length() - 4, 4, ".kmz") == 0 ||
         targetPath.compare(targetPath.length() - 4, 4, ".KMZ") == 0)) {
        if (targetPath.find("/vsizip/") != 0) {
            targetPath = "/vsizip/" + targetPath;
        }
    }

    GDALDatasetH hDS = GDALOpenEx(targetPath.c_str(), 0x04 /* GDAL_OF_VECTOR */ | 0x00 /* GDAL_OF_READONLY */, nullptr, nullptr, nullptr);

    if (!hDS) {
        LOGE("Failed to open GIS dataset with GDAL: %s", targetPath.c_str());
        env->ReleaseStringUTFChars(path, pszPath);
        return featureList;
    }

    int layerCount = GDALDatasetGetLayerCount(hDS);
    LOGD("Opened dataset with %d layer(s)", layerCount);

    jclass stringClass = env->FindClass("java/lang/String");

    int totalFeatures = 0;
    for (int l = 0; l < layerCount; l++) {
        OGRLayerH hLayer = GDALDatasetGetLayer(hDS, l);
        if (!hLayer) continue;
        {
            // Layer "blocks" của DXF chứa định nghĩa block ở tọa độ cục bộ -> bỏ qua (block đã được bung inline trong "entities")
            const char* lname = OGR_L_GetName(hLayer);
            if (lname && strcasecmp(lname, "blocks") == 0) {
                LOGD("Skip DXF blocks layer");
                continue;
            }
        }

        OGRFeatureH hFeat;
        int featureIdx = 0;

        while ((hFeat = OGR_L_GetNextFeature(hLayer)) != nullptr) {
            // Push JNI Local Frame to prevent Local Reference Table Overflow (max 512)
            if (env->PushLocalFrame(128) < 0) {
                OGR_F_Destroy(hFeat);
                continue;
            }

            long long fid = OGR_F_GetFID(hFeat);

            // Attributes - Sanitize strings to avoid JNI NewStringUTF UTF-8 crash on non-ASCII bytes
            std::string lowerPath = targetPath;
            for (char &c : lowerPath) c = tolower(c);
            bool isCadFormat = (lowerPath.find(".dxf") != std::string::npos ||
                                lowerPath.find(".dwg") != std::string::npos ||
                                lowerPath.find(".dgn") != std::string::npos);

            int fieldCount = OGR_F_GetFieldCount(hFeat);
            const char* styleStr = (isCadFormat && OGR_F_GetStyleString) ? OGR_F_GetStyleString(hFeat) : nullptr;
            bool hasStyle = (styleStr != nullptr && styleStr[0] != '\0');
            int totalFields = fieldCount + (hasStyle ? 1 : 0);

            jobjectArray keyArray = env->NewObjectArray(totalFields, stringClass, nullptr);
            jobjectArray valArray = env->NewObjectArray(totalFields, stringClass, nullptr);

            for (int i = 0; i < fieldCount; i++) {
                OGRFieldDefnH hDefn = OGR_F_GetFieldDefnRef(hFeat, i);
                const char* k = hDefn ? OGR_Fld_GetNameRef(hDefn) : "";
                int fieldWidth = hDefn ? OGR_Fld_GetWidth(hDefn) : 256;
                if (fieldWidth <= 0 || fieldWidth > 4096) fieldWidth = 256;

                const char* v = OGR_F_GetFieldAsString(hFeat, i);
                jstring jk = createSafeJString(env, k, 128);
                jstring jv = createSafeJString(env, v, fieldWidth);
                env->SetObjectArrayElement(keyArray, i, jk);
                env->SetObjectArrayElement(valArray, i, jv);
                env->DeleteLocalRef(jk);
                env->DeleteLocalRef(jv);
            }

            if (hasStyle) {
                jstring jk = createSafeJString(env, "StyleString", 64);
                jstring jv = createSafeJString(env, styleStr, 512);
                env->SetObjectArrayElement(keyArray, fieldCount, jk);
                env->SetObjectArrayElement(valArray, fieldCount, jv);
                env->DeleteLocalRef(jk);
                env->DeleteLocalRef(jv);
            }

            // Geometry parts
            std::vector<GeomPart> parts;
            OGRGeometryH hGeom = OGR_F_GetGeometryRef(hFeat);
            if (hGeom) {
                extractGeomParts(hGeom, parts);
            }

            for (size_t pIdx = 0; pIdx < parts.size(); pIdx++) {
                const auto& part = parts[pIdx];
                if (part.lats.empty() || part.lons.empty()) continue;

                char idBuf[128];
                if (parts.size() > 1) {
                    snprintf(idBuf, sizeof(idBuf), "feat_%ld_%d_%lld_p%zu", (long)layerId, featureIdx, fid, pIdx);
                } else {
                    snprintf(idBuf, sizeof(idBuf), "feat_%ld_%d_%lld", (long)layerId, featureIdx, fid);
                }

                double minLat = 90.0, maxLat = -90.0, minLon = 180.0, maxLon = -180.0;
                jdoubleArray latsArray = env->NewDoubleArray(part.lats.size());
                jdoubleArray lonsArray = env->NewDoubleArray(part.lons.size());

                env->SetDoubleArrayRegion(latsArray, 0, part.lats.size(), part.lats.data());
                env->SetDoubleArrayRegion(lonsArray, 0, part.lons.size(), part.lons.data());

                for (size_t i = 0; i < part.lats.size(); i++) {
                    if (part.lats[i] < minLat) minLat = part.lats[i];
                    if (part.lats[i] > maxLat) maxLat = part.lats[i];
                    if (part.lons[i] < minLon) minLon = part.lons[i];
                    if (part.lons[i] > maxLon) maxLon = part.lons[i];
                }

                jstring jId = env->NewStringUTF(idBuf);
                jobject featObj = env->CallStaticObjectMethod(parserClass, createFeatMethod,
                    jId, layerId, part.shapeType, latsArray, lonsArray, keyArray, valArray, minLat, maxLat, minLon, maxLon);

                if (env->ExceptionCheck()) {
                    env->ExceptionClear();
                } else if (featObj) {
                    env->CallBooleanMethod(featureList, arrayListAdd, featObj);
                    env->DeleteLocalRef(featObj);
                }

                env->DeleteLocalRef(jId);
                env->DeleteLocalRef(latsArray);
                env->DeleteLocalRef(lonsArray);
            }

            env->DeleteLocalRef(keyArray);
            env->DeleteLocalRef(valArray);

            OGR_F_Destroy(hFeat);

            // Pop JNI Local Frame to free all local references allocated in this feature iteration
            env->PopLocalFrame(nullptr);
            featureIdx++;
            totalFeatures++;
        }
    }

    GDALClose(hDS);
    LOGD("GDAL Native read completed. Loaded %d features", totalFeatures);

    env->ReleaseStringUTFChars(path, pszPath);
    return featureList;
}

extern "C"
JNIEXPORT jdoubleArray JNICALL
Java_com_baoverung_app_gis_NativeGdalParser_getRasterMetadataNative(JNIEnv *env, jobject thiz, jstring path) {
    const char *pszPath = env->GetStringUTFChars(path, nullptr);
    GDALAllRegister();

    GDALDatasetH hDS = GDALOpenEx(pszPath, 0x02 /* GDAL_OF_RASTER */ | 0x00 /* GDAL_OF_READONLY */, nullptr, nullptr, nullptr);
    if (!hDS) {
        env->ReleaseStringUTFChars(path, pszPath);
        return nullptr;
    }

    int bandCount = GDALGetRasterCount(hDS);
    int width = GDALGetRasterXSize(hDS);
    int height = GDALGetRasterYSize(hDS);

    double adfGeoTransform[6] = {0, 1, 0, 0, 0, -1};
    int hasTransform = (GDALGetGeoTransform(hDS, adfGeoTransform) == 0 /* CE_None */);

    double topLeftX = adfGeoTransform[0];
    double topLeftY = adfGeoTransform[3];
    double bottomRightX = topLeftX + adfGeoTransform[1] * width + adfGeoTransform[2] * height;
    double bottomRightY = topLeftY + adfGeoTransform[4] * width + adfGeoTransform[5] * height;

    GDALClose(hDS);
    env->ReleaseStringUTFChars(path, pszPath);

    jdoubleArray resultArray = env->NewDoubleArray(7);
    if (resultArray) {
        double values[7] = {
            (double)bandCount,
            (double)width,
            (double)height,
            topLeftY < bottomRightY ? topLeftY : bottomRightY, // minLat
            topLeftY > bottomRightY ? topLeftY : bottomRightY, // maxLat
            topLeftX < bottomRightX ? topLeftX : bottomRightX, // minLon
            topLeftX > bottomRightX ? topLeftX : bottomRightX  // maxLon
        };
        env->SetDoubleArrayRegion(resultArray, 0, 7, values);
    }
    return resultArray;
}

// =========================================================================================
// BVR Native CAD & DGN V8 Engine (com.baoverung.app.gis.BvrCadDgnNative)
// =========================================================================================

struct BvrSymLookupCtx {
    const char* libName;
    const char* symName;
    void* foundAddr;
};

static int bvrPhdrCallback(struct dl_phdr_info *info, size_t size, void *data) {
    BvrSymLookupCtx* ctx = static_cast<BvrSymLookupCtx*>(data);
    if (!info || !info->dlpi_name || !strstr(info->dlpi_name, ctx->libName)) {
        return 0;
    }

    const ElfW(Dyn)* dyn = nullptr;
    for (int i = 0; i < info->dlpi_phnum; i++) {
        if (info->dlpi_phdr[i].p_type == PT_DYNAMIC) {
            dyn = reinterpret_cast<const ElfW(Dyn)*>(info->dlpi_addr + info->dlpi_phdr[i].p_vaddr);
            break;
        }
    }
    if (!dyn) return 0;

    const ElfW(Sym)* symtab = nullptr;
    const char* strtab = nullptr;
    uint32_t symCount = 0;

    for (; dyn->d_tag != DT_NULL; ++dyn) {
        uintptr_t ptr = (dyn->d_un.d_ptr < info->dlpi_addr)
            ? (info->dlpi_addr + dyn->d_un.d_ptr)
            : dyn->d_un.d_ptr;
        if (dyn->d_tag == DT_SYMTAB) {
            symtab = reinterpret_cast<const ElfW(Sym)*>(ptr);
        } else if (dyn->d_tag == DT_STRTAB) {
            strtab = reinterpret_cast<const char*>(ptr);
        } else if (dyn->d_tag == DT_HASH) {
            const uint32_t* hashTable = reinterpret_cast<const uint32_t*>(ptr);
            symCount = hashTable[1]; // nchain == number of dynsym entries
        }
    }

    if (symtab && strtab && symCount > 0 && symCount < 65536) {
        for (uint32_t i = 0; i < symCount; i++) {
            if (symtab[i].st_value != 0 && symtab[i].st_name != 0) {
                const char* sName = strtab + symtab[i].st_name;
                if (strcmp(sName, ctx->symName) == 0) {
                    ctx->foundAddr = reinterpret_cast<void*>(info->dlpi_addr + symtab[i].st_value);
                    return 1;
                }
            }
        }
    }
    return 0;
}

static void* resolveBvrNativeSymbol(const char* libSoName, const char* symName) {
    void* handle = dlopen(libSoName, RTLD_NOW | RTLD_LOCAL);
    BvrSymLookupCtx ctx{libSoName, symName, nullptr};
    dl_iterate_phdr(bvrPhdrCallback, &ctx);
    if (ctx.foundAddr) return ctx.foundAddr;
    if (handle) return dlsym(handle, symName);
    return nullptr;
}

static std::string convertCadFileViaGdal(const char* srcPath, const char* dstPath) {
    if (!srcPath || !dstPath) return "ERR_NULL_PATH";
    GDALAllRegister();
    CPLSetErrorHandler(SilentCPLErrorHandler);

    GDALDatasetH hSrc = GDALOpenEx(srcPath, 0x04 /* GDAL_OF_VECTOR */, nullptr, nullptr, nullptr);
    if (!hSrc) {
        return "ERR_OPEN_SRC";
    }

    GDALDriverH hDxfDrv = GDALGetDriverByName("DXF");
    if (!hDxfDrv) {
        GDALClose(hSrc);
        return "ERR_NO_DXF_DRIVER";
    }

    GDALDatasetH hDst = GDALCreate(hDxfDrv, dstPath, 0, 0, 0, 0, nullptr);
    if (!hDst) {
        GDALClose(hSrc);
        return "ERR_CREATE_DST";
    }

    int layerCount = GDALDatasetGetLayerCount(hSrc);
    int copied = 0;
    for (int i = 0; i < layerCount; i++) {
        OGRLayerH hLayer = GDALDatasetGetLayer(hSrc, i);
        if (hLayer) {
            const char* name = OGR_L_GetName(hLayer);
            if (GDALDatasetCopyLayer(hDst, hLayer, name ? name : "entities", nullptr) != nullptr) {
                copied++;
            }
        }
    }

    GDALClose(hDst);
    GDALClose(hSrc);
    return copied > 0 ? "OK" : "EMPTY";
}

extern "C"
JNIEXPORT jstring JNICALL
Java_com_baoverung_app_gis_BvrCadDgnNative_coreVersion(JNIEnv *env, jclass clazz) {
    typedef jstring (*FnType)(JNIEnv*, jclass);
    static FnType fn = reinterpret_cast<FnType>(
        resolveBvrNativeSymbol("libbvr_dgn.so", "BvrDgnV8NativeEntryPtr_coreVersion")
    );
    if (fn) return fn(env, clazz);
    return env->NewStringUTF("BVR-GIS-Core-2.0");
}

extern "C"
JNIEXPORT jstring JNICALL
Java_com_baoverung_app_gis_BvrCadDgnNative_detectFormat(JNIEnv *env, jclass clazz, jobject byteBuffer) {
    typedef jstring (*FnType)(JNIEnv*, jclass, jobject);
    static FnType fn = reinterpret_cast<FnType>(
        resolveBvrNativeSymbol("libbvr_dgn.so", "BvrDgnV8NativeEntryPtr_detectFormat")
    );
    if (fn) return fn(env, clazz, byteBuffer);

    if (!byteBuffer) return env->NewStringUTF("UNKNOWN");
    const unsigned char* data = (const unsigned char*)env->GetDirectBufferAddress(byteBuffer);
    jlong cap = env->GetDirectBufferCapacity(byteBuffer);
    if (!data || cap < 8) return env->NewStringUTF("UNKNOWN");

    if (data[0] == 0xD0 && data[1] == 0xCF && data[2] == 0x11 && data[3] == 0xE0) {
        return env->NewStringUTF("DGN_V8");
    }
    if ((data[0] == 0x08 || data[0] == 0xC8) && data[1] == 0x09 && data[2] == 0xFE && data[3] == 0x02) {
        return env->NewStringUTF("DGN_V7");
    }
    return env->NewStringUTF("UNKNOWN");
}

extern "C"
JNIEXPORT void JNICALL
Java_com_baoverung_app_gis_BvrCadDgnNative_readV8Streaming(
    JNIEnv *env,
    jclass clazz,
    jobject byteBuffer,
    jintArray limits,
    jboolean includeRawBytes,
    jboolean includeLinkages,
    jobject visitor
) {
    typedef void (*FnType)(JNIEnv*, jclass, jobject, jintArray, jboolean, jboolean, jobject);
    static FnType fn = reinterpret_cast<FnType>(
        resolveBvrNativeSymbol("libbvr_dgn.so", "BvrDgnV8NativeEntryPtr_readV8Streaming")
    );
    if (fn) {
        fn(env, clazz, byteBuffer, limits, includeRawBytes, includeLinkages, visitor);
        return;
    }
}

extern "C"
JNIEXPORT jstring JNICALL
Java_com_baoverung_app_gis_BvrCadDgnNative_convertDwgToDxfAscii(
    JNIEnv *env, jclass clazz, jstring src, jstring dest, jint flag
) {
    typedef jstring (*FnType)(JNIEnv*, jclass, jstring, jstring, jint);
    static FnType fn = reinterpret_cast<FnType>(
        resolveBvrNativeSymbol("libbvr_cad.so", "BvrCadNativeEntry_convertDwgToDxfAscii")
    );
    if (fn) {
        return fn(env, clazz, src, dest, flag);
    }

    const char* s = src ? env->GetStringUTFChars(src, nullptr) : nullptr;
    const char* d = dest ? env->GetStringUTFChars(dest, nullptr) : nullptr;
    std::string res = convertCadFileViaGdal(s, d);
    if (s) env->ReleaseStringUTFChars(src, s);
    if (d) env->ReleaseStringUTFChars(dest, d);
    return env->NewStringUTF(res.c_str());
}

extern "C"
JNIEXPORT jstring JNICALL
Java_com_baoverung_app_gis_BvrCadDgnNative_convertAnyToBinaryDxfR2004(
    JNIEnv *env, jclass clazz, jstring src, jstring dest, jint coordFilter, jint hatchMode, jboolean skipPaperSpace
) {
    typedef jstring (*FnType)(JNIEnv*, jclass, jstring, jstring, jint, jint, jboolean);
    static FnType fn = reinterpret_cast<FnType>(
        resolveBvrNativeSymbol("libbvr_cad.so", "BvrCadNativeEntry_convertAnyToBinaryDxfR2004")
    );
    if (fn) {
        return fn(env, clazz, src, dest, coordFilter, hatchMode, skipPaperSpace);
    }

    const char* s = src ? env->GetStringUTFChars(src, nullptr) : nullptr;
    const char* d = dest ? env->GetStringUTFChars(dest, nullptr) : nullptr;
    std::string res = convertCadFileViaGdal(s, d);
    if (s) env->ReleaseStringUTFChars(src, s);
    if (d) env->ReleaseStringUTFChars(dest, d);
    return env->NewStringUTF(res.c_str());
}

extern "C"
JNIEXPORT jstring JNICALL
Java_com_baoverung_app_gis_BvrCadDgnNative_convertDwgToDxfBinary(
    JNIEnv *env, jclass clazz, jstring src, jstring dest, jint flag
) {
    typedef jstring (*FnType)(JNIEnv*, jclass, jstring, jstring, jint);
    static FnType fn = reinterpret_cast<FnType>(
        resolveBvrNativeSymbol("libbvr_cad.so", "BvrCadNativeEntry_convertDwgToDxfBinary")
    );
    if (fn) {
        return fn(env, clazz, src, dest, flag);
    }

    const char* s = src ? env->GetStringUTFChars(src, nullptr) : nullptr;
    const char* d = dest ? env->GetStringUTFChars(dest, nullptr) : nullptr;
    std::string res = convertCadFileViaGdal(s, d);
    if (s) env->ReleaseStringUTFChars(src, s);
    if (d) env->ReleaseStringUTFChars(dest, d);
    return env->NewStringUTF(res.c_str());
}


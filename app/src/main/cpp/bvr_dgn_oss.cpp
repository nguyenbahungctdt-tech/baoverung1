#include <jni.h>
#include <android/log.h>
#include <zlib.h>
#include <cstdint>
#include <cstring>
#include <cmath>
#include <string>
#include <vector>
#include <sstream>
#include <iomanip>
#include <algorithm>

#define LOG_TAG "BvrDgnOss"
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, LOG_TAG, __VA_ARGS__)
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)

namespace {

inline uint16_t readU16LE(const uint8_t* p) {
    return static_cast<uint16_t>(p[0]) | (static_cast<uint16_t>(p[1]) << 8);
}

inline uint32_t readU32LE(const uint8_t* p) {
    return static_cast<uint32_t>(p[0]) |
           (static_cast<uint32_t>(p[1]) << 8) |
           (static_cast<uint32_t>(p[2]) << 16) |
           (static_cast<uint32_t>(p[3]) << 24);
}

inline int32_t readI32LE(const uint8_t* p) {
    return static_cast<int32_t>(readU32LE(p));
}

inline uint64_t readU64LE(const uint8_t* p) {
    return static_cast<uint64_t>(readU32LE(p)) |
           (static_cast<uint64_t>(readU32LE(p + 4)) << 32);
}

inline double readF64LE(const uint8_t* p) {
    uint64_t v = readU64LE(p);
    double d = 0.0;
    std::memcpy(&d, &v, sizeof(double));
    return d;
}

std::string jsonEscape(const std::string& s) {
    std::string out;
    out.reserve(s.size() + 8);
    for (unsigned char c : s) {
        switch (c) {
            case '"': out += "\\\""; break;
            case '\\': out += "\\\\"; break;
            case '\n': out += "\\n"; break;
            case '\r': out += "\\r"; break;
            case '\t': out += "\\t"; break;
            default:
                if (c >= 0x20 && c < 0x7f) out.push_back(static_cast<char>(c));
                break;
        }
    }
    return out;
}

// Minimal self-authored OLE2 / CFBF reader (MIT/Apache-2.0 clean-room)
struct CfbfEntry {
    std::string name;
    uint8_t type = 0; // 2 = stream
    uint32_t startSector = 0xFFFFFFFFu;
    uint64_t size = 0;
};

bool decompressZlibBuffer(const uint8_t* src, size_t srcLen, std::vector<uint8_t>& out) {
    if (!src || srcLen < 2) return false;
    z_stream strm{};
    strm.next_in = const_cast<Bytef*>(src);
    strm.avail_in = static_cast<uInt>(srcLen);
    if (inflateInit(&strm) != Z_OK) {
        // Retry raw deflate if no zlib header
        std::memset(&strm, 0, sizeof(strm));
        strm.next_in = const_cast<Bytef*>(src);
        strm.avail_in = static_cast<uInt>(srcLen);
        if (inflateInit2(&strm, -MAX_WBITS) != Z_OK) return false;
    }
    out.clear();
    uint8_t buf[32768];
    int ret = Z_OK;
    do {
        strm.next_out = buf;
        strm.avail_out = sizeof(buf);
        ret = inflate(&strm, Z_NO_FLUSH);
        size_t have = sizeof(buf) - strm.avail_out;
        if (have > 0) out.insert(out.end(), buf, buf + have);
        if (out.size() > 128u * 1024u * 1024u) break;
    } while (ret == Z_OK);
    inflateEnd(&strm);
    return !out.empty();
}

std::vector<uint8_t> readCfbfChain(
    const uint8_t* data, size_t dataLen,
    uint32_t sectorSize, uint32_t startSector,
    const std::vector<uint32_t>& fat, uint64_t maxBytes
) {
    std::vector<uint8_t> result;
    uint32_t cur = startSector;
    size_t guard = 0;
    while (cur < 0xFFFFFFFAu && guard < 1000000) {
        size_t offset = static_cast<size_t>(cur + 1) * sectorSize;
        if (offset + sectorSize > dataLen) break;
        size_t toCopy = sectorSize;
        if (maxBytes > 0 && result.size() + toCopy > maxBytes) {
            toCopy = static_cast<size_t>(maxBytes - result.size());
        }
        result.insert(result.end(), data + offset, data + offset + toCopy);
        if (maxBytes > 0 && result.size() >= maxBytes) break;
        if (cur >= fat.size()) break;
        cur = fat[cur];
        ++guard;
    }
    return result;
}

bool parseCfbfStreams(
    const uint8_t* data, size_t len,
    std::vector<std::pair<std::string, std::vector<uint8_t>>>& outStreams
) {
    static const uint8_t kMagic[8] = {0xD0, 0xCF, 0x11, 0xE0, 0xA1, 0xB1, 0x1A, 0xE1};
    if (len < 512 || std::memcmp(data, kMagic, 8) != 0) return false;

    uint16_t sectorShift = readU16LE(data + 30);
    if (sectorShift < 7 || sectorShift > 16) return false;
    uint32_t sectorSize = 1u << sectorShift;
    uint16_t miniShift = readU16LE(data + 32);
    uint32_t miniSectorSize = (miniShift >= 4 && miniShift <= 10) ? (1u << miniShift) : 64u;
    uint32_t firstDirSector = readU32LE(data + 48);
    uint32_t miniCutoff = readU32LE(data + 56);
    uint32_t firstMiniFatSector = readU32LE(data + 60);
    uint32_t numMiniFatSectors = readU32LE(data + 64);
    uint32_t firstDifatSector = readU32LE(data + 68);
    uint32_t numDifatSectors = readU32LE(data + 72);

    std::vector<uint32_t> fatSectors;
    for (int i = 0; i < 109; ++i) {
        uint32_t s = readU32LE(data + 76 + i * 4);
        if (s < 0xFFFFFFFAu) fatSectors.push_back(s);
    }
    uint32_t difat = firstDifatSector;
    for (uint32_t d = 0; d < numDifatSectors && difat < 0xFFFFFFFAu; ++d) {
        size_t off = static_cast<size_t>(difat + 1) * sectorSize;
        if (off + sectorSize > len) break;
        uint32_t count = (sectorSize / 4) - 1;
        for (uint32_t i = 0; i < count; ++i) {
            uint32_t s = readU32LE(data + off + i * 4);
            if (s < 0xFFFFFFFAu) fatSectors.push_back(s);
        }
        difat = readU32LE(data + off + count * 4);
    }

    std::vector<uint32_t> fat;
    fat.reserve(fatSectors.size() * (sectorSize / 4));
    for (uint32_t fs : fatSectors) {
        size_t off = static_cast<size_t>(fs + 1) * sectorSize;
        if (off + sectorSize > len) break;
        for (uint32_t i = 0; i < sectorSize / 4; ++i) {
            fat.push_back(readU32LE(data + off + i * 4));
        }
    }

    std::vector<uint8_t> dirData = readCfbfChain(data, len, sectorSize, firstDirSector, fat, 0);
    if (dirData.size() < 128) return false;

    std::vector<CfbfEntry> entries;
    for (size_t off = 0; off + 128 <= dirData.size(); off += 128) {
        const uint8_t* e = dirData.data() + off;
        uint16_t nameLen = readU16LE(e + 64);
        uint8_t type = e[66];
        if (type == 0) continue;
        std::string name;
        uint16_t chars = std::min<uint16_t>(nameLen / 2, 32);
        for (uint16_t i = 0; i < chars; ++i) {
            uint16_t ch = readU16LE(e + i * 2);
            if (ch == 0) break;
            if (ch < 128) name.push_back(static_cast<char>(ch));
        }
        CfbfEntry entry;
        entry.name = name;
        entry.type = type;
        entry.startSector = readU32LE(e + 116);
        entry.size = readU64LE(e + 120);
        if (sectorSize == 512) entry.size &= 0xFFFFFFFFull;
        entries.push_back(entry);
    }

    std::vector<uint8_t> miniStream;
    std::vector<uint32_t> miniFat;
    if (!entries.empty() && entries[0].type == 5 && entries[0].startSector < 0xFFFFFFFAu) {
        miniStream = readCfbfChain(data, len, sectorSize, entries[0].startSector, fat, entries[0].size);
        if (numMiniFatSectors > 0 && firstMiniFatSector < 0xFFFFFFFAu) {
            std::vector<uint8_t> mfBytes = readCfbfChain(data, len, sectorSize, firstMiniFatSector, fat, 0);
            for (size_t i = 0; i + 4 <= mfBytes.size(); i += 4) {
                miniFat.push_back(readU32LE(mfBytes.data() + i));
            }
        }
    }

    for (const auto& entry : entries) {
        if (entry.type != 2 || entry.size == 0) continue;
        std::vector<uint8_t> streamBytes;
        if (entry.size < miniCutoff && !miniStream.empty()) {
            uint32_t cur = entry.startSector;
            size_t guard = 0;
            while (cur < 0xFFFFFFFAu && guard < 500000) {
                size_t mOff = static_cast<size_t>(cur) * miniSectorSize;
                if (mOff + miniSectorSize > miniStream.size()) break;
                size_t toCopy = std::min<size_t>(miniSectorSize, static_cast<size_t>(entry.size - streamBytes.size()));
                streamBytes.insert(streamBytes.end(), miniStream.data() + mOff, miniStream.data() + mOff + toCopy);
                if (streamBytes.size() >= entry.size || cur >= miniFat.size()) break;
                cur = miniFat[cur];
                ++guard;
            }
        } else {
            streamBytes = readCfbfChain(data, len, sectorSize, entry.startSector, fat, entry.size);
        }
        if (!streamBytes.empty()) {
            outStreams.emplace_back(entry.name, std::move(streamBytes));
        }
    }
    return !outStreams.empty();
}

} // namespace

extern "C" {

JNIEXPORT jstring JNICALL
Java_com_baoverung_app_gis_BvrCadDgnNative_coreVersion(JNIEnv* env, jclass) {
    return env->NewStringUTF("bvr-dgn-oss 1.0.0 (MIT/Apache-2.0)");
}

JNIEXPORT jstring JNICALL
Java_com_baoverung_app_gis_BvrCadDgnNative_detectFormat(JNIEnv* env, jclass, jobject byteBuffer) {
    if (!byteBuffer) return env->NewStringUTF("UNKNOWN");
    auto* ptr = static_cast<const uint8_t*>(env->GetDirectBufferAddress(byteBuffer));
    jlong cap = env->GetDirectBufferCapacity(byteBuffer);
    if (!ptr || cap < 8) return env->NewStringUTF("UNKNOWN");

    static const uint8_t kOleMagic[8] = {0xD0, 0xCF, 0x11, 0xE0, 0xA1, 0xB1, 0x1A, 0xE1};
    if (std::memcmp(ptr, kOleMagic, 8) == 0) {
        return env->NewStringUTF("DGN_V8");
    }
    if (ptr[0] == 0x08 && ptr[1] == 0x09 && ptr[2] == 0xFE && ptr[3] == 0x02) {
        return env->NewStringUTF("DGN_V7");
    }
    return env->NewStringUTF("UNKNOWN");
}

JNIEXPORT void JNICALL
Java_com_baoverung_app_gis_BvrCadDgnNative_readV8Streaming(
    JNIEnv* env, jclass,
    jobject byteBuffer,
    jintArray,
    jboolean,
    jboolean,
    jobject visitor
) {
    if (!byteBuffer || !visitor) return;
    auto* ptr = static_cast<const uint8_t*>(env->GetDirectBufferAddress(byteBuffer));
    jlong cap = env->GetDirectBufferCapacity(byteBuffer);
    if (!ptr || cap < 512) return;

    jclass vClass = env->GetObjectClass(visitor);
    if (!vClass) return;
    jmethodID onModelStart = env->GetMethodID(vClass, "onModelStart", "(Ljava/lang/String;)Z");
    jmethodID onElement = env->GetMethodID(vClass, "onElement", "(Ljava/lang/String;)Z");
    jmethodID onModelEnd = env->GetMethodID(vClass, "onModelEnd", "()V");
    if (!onModelStart || !onElement || !onModelEnd) return;

    std::vector<std::pair<std::string, std::vector<uint8_t>>> streams;
    if (!parseCfbfStreams(ptr, static_cast<size_t>(cap), streams)) {
        LOGW("Not a valid OLE2/CFBF DGN V8 container");
        return;
    }

    jstring modelJson = env->NewStringUTF("{\"name\":\"Default\",\"uor_per_master\":1000.0}");
    env->CallBooleanMethod(visitor, onModelStart, modelJson);
    env->DeleteLocalRef(modelJson);

    int elemIndex = 0;
    for (const auto& [sName, sBytes] : streams) {
        if (sName.find("Dgn") == std::string::npos && sName.find("dgn") == std::string::npos) {
            continue;
        }
        // Check for zlib streams inside Dgn^Mf / Dgn^G containers
        std::vector<uint8_t> decompressed;
        const std::vector<uint8_t>* bufPtr = &sBytes;
        for (size_t zOff = 0; zOff + 4 <= std::min<size_t>(sBytes.size(), 64); ++zOff) {
            if (sBytes[zOff] == 0x78 && (sBytes[zOff + 1] == 0x9C || sBytes[zOff + 1] == 0xDA || sBytes[zOff + 1] == 0x01)) {
                if (decompressZlibBuffer(sBytes.data() + zOff, sBytes.size() - zOff, decompressed)) {
                    bufPtr = &decompressed;
                    break;
                }
            }
        }

        // Scan DGN V8 ElmHdr chunks when present (clean-room geometric record scan)
        const uint8_t* b = bufPtr->data();
        size_t bLen = bufPtr->size();
        size_t pos = 0;
        while (pos + 36 <= bLen) {
            uint8_t elemType = b[pos];
            uint8_t subFlags = b[pos + 1];
            uint32_t recSizeWords = readU16LE(b + pos + 2);
            size_t recBytes = static_cast<size_t>(recSizeWords) * 2;
            if (recBytes < 36 || pos + recBytes > bLen || (subFlags & 0x80) == 0) {
                pos += 2;
                continue;
            }
            // Extract basic 2D/3D point arrays for Line(3), LineString(4), Shape(6)
            if (elemType == 3 || elemType == 4 || elemType == 6) {
                uint32_t level = readU32LE(b + pos + 8) & 0xFFFFu;
                std::vector<std::pair<double, double>> pts;
                if (elemType == 3 && recBytes >= 36 + 32) {
                    double x1 = readF64LE(b + pos + 36);
                    double y1 = readF64LE(b + pos + 44);
                    double x2 = readF64LE(b + pos + 52);
                    double y2 = readF64LE(b + pos + 60);
                    if (std::isfinite(x1) && std::isfinite(y1) && std::isfinite(x2) && std::isfinite(y2)) {
                        pts.emplace_back(x1, y1);
                        pts.emplace_back(x2, y2);
                    }
                } else if ((elemType == 4 || elemType == 6) && recBytes >= 40) {
                    uint16_t numVerts = readU16LE(b + pos + 36);
                    if (numVerts >= 2 && numVerts <= 4096 && 38 + static_cast<size_t>(numVerts) * 16 <= recBytes) {
                        for (uint16_t v = 0; v < numVerts; ++v) {
                            double vx = readF64LE(b + pos + 38 + v * 16);
                            double vy = readF64LE(b + pos + 46 + v * 16);
                            if (std::isfinite(vx) && std::isfinite(vy)) {
                                pts.emplace_back(vx, vy);
                            }
                        }
                    }
                }
                if (pts.size() >= 2) {
                    std::ostringstream js;
                    js << std::setprecision(10)
                       << "{\"index\":" << (elemIndex++)
                       << ",\"raw_element_type\":" << static_cast<int>(elemType)
                       << ",\"common\":{\"level\":" << level << "}"
                       << ",\"data\":{\"points\":[";
                    for (size_t i = 0; i < pts.size(); ++i) {
                        if (i > 0) js << ",";
                        js << "[" << pts[i].first << "," << pts[i].second << "]";
                    }
                    js << "]}}";
                    jstring jElem = env->NewStringUTF(js.str().c_str());
                    env->CallBooleanMethod(visitor, onElement, jElem);
                    env->DeleteLocalRef(jElem);
                }
            }
            pos += recBytes;
        }
    }

    env->CallVoidMethod(visitor, onModelEnd);
}

} // extern "C"

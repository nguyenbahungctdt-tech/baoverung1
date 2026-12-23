#include <jni.h>
#include <string>
#include <vector>
#include <algorithm>
#include <cctype>
#include <cstdint>
#include <cstring>
#include <cstdio>
#include <cstdlib>
#include <fstream>
#include <android/log.h>
#include <strings.h>
#include <zlib.h>
#include <dlfcn.h>
#include <link.h>
#include <elf.h>
#include <fcntl.h>
#include <dirent.h>
#include <sys/mman.h>
#include <sys/stat.h>
#include <unistd.h>

#define LOG_TAG "BvrGisNative"
#define LOGD(...) __android_log_print(ANDROID_LOG_DEBUG, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace {

class MappedFile {
public:
    MappedFile() = default;
    ~MappedFile() { closeFile(); }
    MappedFile(const MappedFile&) = delete;
    MappedFile& operator=(const MappedFile&) = delete;

    bool openReadOnly(const char* path) {
        closeFile();
        if (!path) return false;
        fd_ = ::open(path, O_RDONLY);
        if (fd_ < 0) return false;
        struct stat st{};
        if (::fstat(fd_, &st) != 0 || st.st_size <= 0) {
            closeFile();
            return false;
        }
        size_ = static_cast<size_t>(st.st_size);
        void* p = ::mmap(nullptr, size_, PROT_READ, MAP_PRIVATE, fd_, 0);
        if (p == MAP_FAILED) {
            closeFile();
            return false;
        }
        data_ = static_cast<const uint8_t*>(p);
        return true;
    }

    void closeFile() {
        if (data_ && size_ > 0) {
            ::munmap(const_cast<uint8_t*>(data_), size_);
        }
        if (fd_ >= 0) {
            ::close(fd_);
        }
        data_ = nullptr;
        size_ = 0;
        fd_ = -1;
    }

    const uint8_t* data() const { return data_; }
    size_t size() const { return size_; }

private:
    int fd_ = -1;
    const uint8_t* data_ = nullptr;
    size_t size_ = 0;
};

inline uint16_t readU16LE(const uint8_t* p) {
    return static_cast<uint16_t>(p[0]) | (static_cast<uint16_t>(p[1]) << 8);
}
inline uint16_t readU16BE(const uint8_t* p) {
    return (static_cast<uint16_t>(p[0]) << 8) | static_cast<uint16_t>(p[1]);
}
inline uint32_t readU32LE(const uint8_t* p) {
    return static_cast<uint32_t>(p[0]) | (static_cast<uint32_t>(p[1]) << 8) |
           (static_cast<uint32_t>(p[2]) << 16) | (static_cast<uint32_t>(p[3]) << 24);
}
inline uint32_t readU32BE(const uint8_t* p) {
    return (static_cast<uint32_t>(p[0]) << 24) | (static_cast<uint32_t>(p[1]) << 16) |
           (static_cast<uint32_t>(p[2]) << 8) | static_cast<uint32_t>(p[3]);
}
inline int32_t readI32LE(const uint8_t* p) {
    uint32_t v = readU32LE(p);
    int32_t out;
    std::memcpy(&out, &v, sizeof(out));
    return out;
}
inline int32_t readI32BE(const uint8_t* p) {
    uint32_t v = readU32BE(p);
    int32_t out;
    std::memcpy(&out, &v, sizeof(out));
    return out;
}
inline uint64_t readU64LE(const uint8_t* p) {
    uint64_t lo = readU32LE(p);
    uint64_t hi = readU32LE(p + 4);
    return lo | (hi << 32);
}
inline uint64_t readU64BE(const uint8_t* p) {
    uint64_t hi = readU32BE(p);
    uint64_t lo = readU32BE(p + 4);
    return (hi << 32) | lo;
}
inline double readF64LE(const uint8_t* p) {
    double d = 0.0;
    uint8_t buf[8];
    std::memcpy(buf, p, 8);
    std::memcpy(&d, buf, 8);
    return d;
}
inline double readF64BE(const uint8_t* p) {
    double d = 0.0;
    uint8_t buf[8];
    for (int i = 0; i < 8; i++) buf[i] = p[7 - i];
    std::memcpy(&d, buf, 8);
    return d;
}

static bool endsWithIgnoreCase(const std::string& s, const char* suffix) {
    size_t slen = std::strlen(suffix);
    if (s.size() < slen) return false;
    return ::strcasecmp(s.c_str() + (s.size() - slen), suffix) == 0;
}

} // namespace

struct GeomPart {
    int shapeType; // 0: Point, 1: Line, 2: Polygon
    std::vector<double> lats;
    std::vector<double> lons;
    std::vector<std::vector<double>> holeLats;
    std::vector<std::vector<double>> holeLons;
};

static const char* getTcvn3Utf8(unsigned char c) {
    switch (c) {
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

        case 0xA8: return "\xC4\x82"; // Ă
        case 0xA9: return "\xC3\x82"; // Â
        case 0xAA: return "\xC3\x8A"; // Ê
        case 0xAB: return "\xC3\x94"; // Ô
        case 0xAC: return "\xC6\xA0"; // Ơ
        case 0xAD: return "\xC6\xAF"; // Ư
        case 0xAE: return "\xC4\x90"; // Đ
        case 0xCA: return "\xC4\x90"; // Đ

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

        case 0xCC: return "\xC3\xAC"; // ì
        case 0xCE: return "\xE1\xBB\x8B"; // ỉ
        case 0xEF: return "\xE1\xBB\x8D"; // ĩ
        case 0xD2: return "\xC3\xAD"; // í
        case 0xF1: return "\xE1\xBB\x8F"; // ị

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

        case 0xD3: return "\xC3\xB9"; // ù
        case 0xD4: return "\xE1\xBB\xA7"; // ủ
        case 0xD5: return "\xC5\xA9"; // ũ
        case 0xD6: return "\xC3\xBA"; // ú
        case 0xD8: return "\xE1\xBB\xA5"; // ụ
        case 0xD9: return "\xE1\xBB\xAB"; // ừ
        case 0xDA: return "\xE1\xBB\xAD"; // ử
        case 0xDB: return "\xE1\xBB\xAF"; // ữ
        case 0xDC: return "\xE1\xBB\xA9"; // ứ
        case 0xD7: return "\xC3\xAD"; // í
        default: return nullptr;
    }
}

static bool isValidUtf8Bytes(const uint8_t* bytes, size_t start, size_t end) {
    size_t i = start;
    bool hasNonAscii = false;
    while (i < end) {
        uint8_t c = bytes[i];
        if (c < 0x80) {
            i++;
        } else if ((c & 0xE0) == 0xC0) {
            if (i + 1 >= end || (bytes[i + 1] & 0xC0) != 0x80 || c < 0xC2) return false;
            hasNonAscii = true;
            i += 2;
        } else if ((c & 0xF0) == 0xE0) {
            if (i + 2 >= end || (bytes[i + 1] & 0xC0) != 0x80 || (bytes[i + 2] & 0xC0) != 0x80) return false;
            hasNonAscii = true;
            i += 3;
        } else if ((c & 0xF8) == 0xF0) {
            if (i + 3 >= end || (bytes[i + 1] & 0xC0) != 0x80 || (bytes[i + 2] & 0xC0) != 0x80 || (bytes[i + 3] & 0xC0) != 0x80) return false;
            hasNonAscii = true;
            i += 4;
        } else {
            return false;
        }
    }
    return hasNonAscii;
}

static std::string decodeBytesTrimmed(const uint8_t* bytes, size_t len) {
    size_t start = 0;
    size_t end = len;
    while (start < end && (bytes[start] == ' ' || bytes[start] == '\0' || bytes[start] == '\t' || bytes[start] == '\r' || bytes[start] == '\n')) {
        start++;
    }
    while (end > start && (bytes[end - 1] == ' ' || bytes[end - 1] == '\0' || bytes[end - 1] == '\t' || bytes[end - 1] == '\r' || bytes[end - 1] == '\n')) {
        end--;
    }
    if (start >= end) return "";

    if (isValidUtf8Bytes(bytes, start, end)) {
        return std::string(reinterpret_cast<const char*>(bytes + start), end - start);
    }

    // Preserve raw 8-bit bytes as ISO-8859-1 (Modified UTF-8) so Kotlin MapInfoEncodingConverter.decodeBytes
    // decodes TCVN3 / VNI / Windows-1258 with 100% accuracy.
    std::string rawIso;
    rawIso.reserve((end - start) * 2);
    for (size_t i = start; i < end; i++) {
        uint8_t c = bytes[i];
        if (c < 0x80) {
            rawIso.push_back(static_cast<char>(c));
        } else {
            rawIso.push_back(static_cast<char>(0xC0 | (c >> 6)));
            rawIso.push_back(static_cast<char>(0x80 | (c & 0x3F)));
        }
    }
    return rawIso;
}

extern "C"
JNIEXPORT void JNICALL
Java_com_baoverung_app_gis_NativeGdalParser_setGdalDataPathNative(JNIEnv *env, jobject thiz, jstring path) {
    // No-op: pure internal C++17 engine does not depend on external GDAL_DATA/PROJ_LIB files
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
        unsigned char c = static_cast<unsigned char>(bytes[i]);
        if (c < 0x80) {
            safeStr.push_back(static_cast<char>(c));
        } else {
            const char* tcvnUtf8 = getTcvn3Utf8(c);
            if (tcvnUtf8) {
                safeStr.append(tcvnUtf8);
            } else {
                safeStr.push_back(static_cast<char>(0xC0 | (c >> 6)));
                safeStr.push_back(static_cast<char>(0x80 | (c & 0x3F)));
            }
        }
    }

    env->ReleaseByteArrayElements(bytesArray, bytes, JNI_ABORT);
    return env->NewStringUTF(safeStr.c_str());
}

struct DbfFieldDesc {
    std::string name;
    uint8_t length = 0;
};

static bool parseDbfSchema(const MappedFile& dbf, std::vector<DbfFieldDesc>& fields, uint16_t& headerLen, uint16_t& recordLen, uint32_t& numRecords) {
    if (dbf.size() < 32) return false;
    const uint8_t* d = dbf.data();
    numRecords = readU32LE(d + 4);
    headerLen = readU16LE(d + 8);
    recordLen = readU16LE(d + 10);
    if (headerLen < 32 || recordLen == 0 || headerLen > dbf.size()) return false;

    size_t pos = 32;
    while (pos + 32 <= headerLen && d[pos] != 0x0D) {
        DbfFieldDesc fd;
        fd.name = decodeBytesTrimmed(d + pos, 11);
        fd.length = d[pos + 16];
        fields.push_back(std::move(fd));
        pos += 32;
    }
    return true;
}

static std::string findSiblingCaseInsensitive(const std::string& filePath, const char* targetExtWithDot) {
    size_t slash = filePath.find_last_of('/');
    std::string dir = (slash != std::string::npos) ? filePath.substr(0, slash) : ".";
    std::string fileName = (slash != std::string::npos) ? filePath.substr(slash + 1) : filePath;
    size_t dot = fileName.find_last_of('.');
    std::string base = (dot != std::string::npos) ? fileName.substr(0, dot) : fileName;
    std::string expected = base + targetExtWithDot;

    DIR* dp = ::opendir(dir.c_str());
    if (!dp) return "";
    struct dirent* ent;
    std::string found;
    while ((ent = ::readdir(dp)) != nullptr) {
        if (::strcasecmp(ent->d_name, expected.c_str()) == 0) {
            found = dir + "/" + ent->d_name;
            break;
        }
    }
    ::closedir(dp);
    return found;
}

struct MapCoordStream {
    const uint8_t* data;
    size_t size;
    uint32_t cur;

    bool readBytes(size_t n, std::vector<uint8_t>& out) {
        out.clear();
        if (n == 0) return true;
        out.reserve(n);
        int hops = 0;
        while (out.size() < n && cur < size && hops < 4096) {
            uint32_t cblk = (cur / 512) * 512;
            if (cblk + 8 > size) break;
            uint16_t nb = readU16LE(data + cblk + 2);
            uint32_t end = cblk + 8 + nb;
            if (end > cblk + 512) end = cblk + 512;
            if (end > size) end = static_cast<uint32_t>(size);
            if (cur >= end) {
                uint32_t nxt = readU32LE(data + cblk + 4);
                if (nxt < 512 || nxt == cblk || nxt + 8 > size) break;
                cur = nxt + 8;
                hops++;
                continue;
            }
            size_t avail = end - cur;
            size_t take = std::min(avail, n - out.size());
            out.insert(out.end(), data + cur, data + cur + take);
            cur += static_cast<uint32_t>(take);
            if (cur >= end) {
                uint32_t nxt = readU32LE(data + cblk + 4);
                if (nxt >= 512 && nxt != cblk && nxt + 8 <= size) {
                    cur = nxt + 8;
                    hops++;
                } else {
                    cur = static_cast<uint32_t>(size);
                    break;
                }
            }
        }
        return out.size() == n;
    }
};

static void simplifyRingInPlace(std::vector<double>& lons, std::vector<double>& lats, bool isPolygon) {
    const size_t n = std::min(lons.size(), lats.size());
    const size_t minAllowed = isPolygon ? 4 : 2;
    if (n <= 128) return;

    const bool isProjected = (std::abs(lons[0]) > 1000.0 || std::abs(lats[0]) > 1000.0);
    const double radialEps = isProjected ? 0.65 : 6.0e-6;
    const double collinearEps = isProjected ? 0.35 : 3.2e-6;
    const double radialEpsSq = radialEps * radialEps;
    const double collinearEpsSq = collinearEps * collinearEps;

    std::vector<double> outLons;
    std::vector<double> outLats;
    outLons.reserve(n / 2 + 16);
    outLats.reserve(n / 2 + 16);

    outLons.push_back(lons[0]);
    outLats.push_back(lats[0]);

    for (size_t i = 1; i + 1 < n; i++) {
        const double ax = outLons.back();
        const double ay = outLats.back();
        const double px = lons[i];
        const double py = lats[i];

        const double dxAP = px - ax;
        const double dyAP = py - ay;
        const double distAPSq = dxAP * dxAP + dyAP * dyAP;
        if (distAPSq < radialEpsSq) {
            continue;
        }

        const double bx = lons[i + 1];
        const double by = lats[i + 1];
        const double dxAB = bx - ax;
        const double dyAB = by - ay;
        const double lenABSq = dxAB * dxAB + dyAB * dyAB;
        if (lenABSq > radialEpsSq) {
            const double dot = dxAP * dxAB + dyAP * dyAB;
            if (dot > 0.0 && dot < lenABSq) {
                const double cross = dxAP * dyAB - dyAP * dxAB;
                const double perpDistSq = (cross * cross) / lenABSq;
                if (perpDistSq < collinearEpsSq) {
                    continue;
                }
            }
        }

        outLons.push_back(px);
        outLats.push_back(py);
    }

    outLons.push_back(lons[n - 1]);
    outLats.push_back(lats[n - 1]);

    // If a single ultra-dense ring still has > 1200 vertices, run iterative Douglas-Peucker
    if (outLons.size() > 1200) {
        const size_t m = outLons.size();
        const double dpEps = isProjected ? 1.2 : 1.1e-5;
        const double dpEpsSq = dpEps * dpEps;
        std::vector<uint8_t> keep(m, 0);
        keep[0] = 1;
        keep[m - 1] = 1;
        // Keep mid-point anchor for closed polygon so start==end doesn't collapse to 0 length
        const size_t midAnchor = m / 2;
        keep[midAnchor] = 1;

        std::vector<std::pair<size_t, size_t>> stack;
        stack.reserve(128);
        stack.push_back({0, midAnchor});
        stack.push_back({midAnchor, m - 1});

        while (!stack.empty()) {
            auto [s, e] = stack.back();
            stack.pop_back();
            if (e <= s + 1) continue;

            const double sx = outLons[s], sy = outLats[s];
            const double ex = outLons[e], ey = outLats[e];
            const double dx = ex - sx, dy = ey - sy;
            const double lenSq = dx * dx + dy * dy;

            double maxDistSq = -1.0;
            size_t maxIdx = s;
            for (size_t k = s + 1; k < e; k++) {
                const double px = outLons[k] - sx;
                const double py = outLats[k] - sy;
                double dSq = 0.0;
                if (lenSq <= 1e-24) {
                    dSq = px * px + py * py;
                } else {
                    double t = (px * dx + py * dy) / lenSq;
                    if (t < 0.0) t = 0.0;
                    else if (t > 1.0) t = 1.0;
                    const double projX = px - t * dx;
                    const double projY = py - t * dy;
                    dSq = projX * projX + projY * projY;
                }
                if (dSq > maxDistSq) {
                    maxDistSq = dSq;
                    maxIdx = k;
                }
            }

            if (maxDistSq > dpEpsSq && maxIdx > s && maxIdx < e) {
                keep[maxIdx] = 1;
                stack.push_back({s, maxIdx});
                stack.push_back({maxIdx, e});
            }
        }

        std::vector<double> dpLons;
        std::vector<double> dpLats;
        dpLons.reserve(1200);
        dpLats.reserve(1200);
        for (size_t k = 0; k < m; k++) {
            if (keep[k]) {
                dpLons.push_back(outLons[k]);
                dpLats.push_back(outLats[k]);
            }
        }
        if (dpLons.size() >= minAllowed) {
            outLons = std::move(dpLons);
            outLats = std::move(dpLats);
        }
    }

    if (outLons.size() >= minAllowed) {
        lons = std::move(outLons);
        lats = std::move(outLats);
    }
}

static jobject readMapInfoTabMmap(JNIEnv* env, jobject thiz, const std::string& tabPath, jlong layerId) {
    std::string mapPath = findSiblingCaseInsensitive(tabPath, ".map");
    std::string idPath = findSiblingCaseInsensitive(tabPath, ".id");
    std::string datPath = findSiblingCaseInsensitive(tabPath, ".dat");
    if (mapPath.empty() || idPath.empty()) return nullptr;

    MappedFile mapFile, idFile;
    if (!mapFile.openReadOnly(mapPath.c_str()) || mapFile.size() < 512) return nullptr;
    if (!idFile.openReadOnly(idPath.c_str()) || idFile.size() < 4) return nullptr;

    const uint8_t* mData = mapFile.data();
    size_t mSize = mapFile.size();
    const bool isHeavyMapFile = (mSize > 8 * 1024 * 1024);

    double scaleX = readF64LE(mData + 368);
    double scaleY = readF64LE(mData + 376);
    double dispX = readF64LE(mData + 384);
    double dispY = readF64LE(mData + 392);
    if (!(scaleX > 0.0) || !(scaleY > 0.0) || std::isnan(scaleX) || std::isnan(scaleY)) {
        return nullptr;
    }

    auto toWorldX = [scaleX, dispX](int32_t ix) -> double {
        return (static_cast<double>(ix) - dispX) / scaleX;
    };
    auto toWorldY = [scaleY, dispY](int32_t iy) -> double {
        return (static_cast<double>(iy) - dispY) / scaleY;
    };

    MappedFile datFile;
    bool hasDbf = !datPath.empty() && datFile.openReadOnly(datPath.c_str());
    std::vector<DbfFieldDesc> dbfFields;
    uint16_t dbfHeaderLen = 0, dbfRecordLen = 0;
    uint32_t dbfNumRecords = 0;
    if (hasDbf) {
        hasDbf = parseDbfSchema(datFile, dbfFields, dbfHeaderLen, dbfRecordLen, dbfNumRecords);
    }

    jclass arrayListClass = env->FindClass("java/util/ArrayList");
    jmethodID arrayListInit = env->GetMethodID(arrayListClass, "<init>", "()V");
    jmethodID arrayListAdd = env->GetMethodID(arrayListClass, "add", "(Ljava/lang/Object;)Z");
    jobject featureList = env->NewObject(arrayListClass, arrayListInit);

    jclass parserClass = env->GetObjectClass(thiz);
    jmethodID createFeatMethod = env->GetStaticMethodID(parserClass, "createFeature",
        "(Ljava/lang/String;JI[D[D[Ljava/lang/String;[Ljava/lang/String;DDDD)Lcom/baoverung/app/data/model/GisFeature;");
    jmethodID createFeatWithHolesMethod = env->GetStaticMethodID(parserClass, "createFeatureWithHoles",
        "(Ljava/lang/String;JI[D[D[I[D[D[Ljava/lang/String;[Ljava/lang/String;DDDD)Lcom/baoverung/app/data/model/GisFeature;");
    jclass stringClass = env->FindClass("java/lang/String");
    if (!createFeatMethod) return featureList;

    const uint8_t* idData = idFile.data();
    size_t numIds = idFile.size() / 4;
    std::vector<uint8_t> secBuf;
    std::vector<uint8_t> vertBuf;
    int loadedCount = 0;

    for (size_t idx = 0; idx < numIds; idx++) {
        uint32_t physOff = readU32LE(idData + idx * 4);
        if (physOff < 512 || physOff + 9 > mSize) continue;

        uint32_t blockStart = (physOff / 512) * 512;
        if (blockStart + 20 > mSize) continue;
        int32_t blkCenterX = readI32LE(mData + blockStart + 4);
        int32_t blkCenterY = readI32LE(mData + blockStart + 8);

        const uint8_t* obj = mData + physOff;
        uint8_t objType = obj[0];
        int32_t rowId = readI32LE(obj + 1);
        if (objType == 0) continue;

        std::vector<GeomPart> parts;
        if (objType == 0x01 && physOff + 9 <= mSize) { // SYMBOL_C
            GeomPart gp; gp.shapeType = 0;
            int16_t dx = static_cast<int16_t>(readU16LE(obj + 5));
            int16_t dy = static_cast<int16_t>(readU16LE(obj + 7));
            gp.lons.push_back(toWorldX(blkCenterX + dx));
            gp.lats.push_back(toWorldY(blkCenterY + dy));
            parts.push_back(std::move(gp));
        } else if (objType == 0x02 && physOff + 13 <= mSize) { // SYMBOL
            GeomPart gp; gp.shapeType = 0;
            gp.lons.push_back(toWorldX(readI32LE(obj + 5)));
            gp.lats.push_back(toWorldY(readI32LE(obj + 9)));
            parts.push_back(std::move(gp));
        } else if (objType == 0x04 && physOff + 13 <= mSize) { // LINE_C
            GeomPart gp; gp.shapeType = 1;
            int16_t dx1 = static_cast<int16_t>(readU16LE(obj + 5));
            int16_t dy1 = static_cast<int16_t>(readU16LE(obj + 7));
            int16_t dx2 = static_cast<int16_t>(readU16LE(obj + 9));
            int16_t dy2 = static_cast<int16_t>(readU16LE(obj + 11));
            gp.lons.push_back(toWorldX(blkCenterX + dx1));
            gp.lats.push_back(toWorldY(blkCenterY + dy1));
            gp.lons.push_back(toWorldX(blkCenterX + dx2));
            gp.lats.push_back(toWorldY(blkCenterY + dy2));
            parts.push_back(std::move(gp));
        } else if (objType == 0x05 && physOff + 21 <= mSize) { // LINE
            GeomPart gp; gp.shapeType = 1;
            gp.lons.push_back(toWorldX(readI32LE(obj + 5)));
            gp.lats.push_back(toWorldY(readI32LE(obj + 9)));
            gp.lons.push_back(toWorldX(readI32LE(obj + 13)));
            gp.lats.push_back(toWorldY(readI32LE(obj + 17)));
            parts.push_back(std::move(gp));
        } else if (objType == 0x0A && physOff + 13 <= mSize) { // RECT_C
            int16_t dx1 = static_cast<int16_t>(readU16LE(obj + 5));
            int16_t dy1 = static_cast<int16_t>(readU16LE(obj + 7));
            int16_t dx2 = static_cast<int16_t>(readU16LE(obj + 9));
            int16_t dy2 = static_cast<int16_t>(readU16LE(obj + 11));
            double x1 = toWorldX(blkCenterX + dx1), y1 = toWorldY(blkCenterY + dy1);
            double x2 = toWorldX(blkCenterX + dx2), y2 = toWorldY(blkCenterY + dy2);
            GeomPart gp; gp.shapeType = 2;
            gp.lons = {x1, x2, x2, x1, x1};
            gp.lats = {y1, y1, y2, y2, y1};
            parts.push_back(std::move(gp));
        } else if (objType == 0x0B && physOff + 21 <= mSize) { // RECT
            double x1 = toWorldX(readI32LE(obj + 5)), y1 = toWorldY(readI32LE(obj + 9));
            double x2 = toWorldX(readI32LE(obj + 13)), y2 = toWorldY(readI32LE(obj + 17));
            GeomPart gp; gp.shapeType = 2;
            gp.lons = {x1, x2, x2, x1, x1};
            gp.lats = {y1, y1, y2, y2, y1};
            parts.push_back(std::move(gp));
        } else if ((objType == 0x07 || objType == 0x08) && physOff + 13 <= mSize) { // PLINE_C / PLINE
            uint32_t coordPtr = readU32LE(obj + 5);
            uint32_t coordSize = readU32LE(obj + 9);
            bool comp = (objType == 0x07);
            int32_t orgX = (comp && physOff + 25 <= mSize) ? readI32LE(obj + 17) : blkCenterX;
            int32_t orgY = (comp && physOff + 25 <= mSize) ? readI32LE(obj + 21) : blkCenterY;
            size_t rawBytes = comp ? (coordSize / 2) : coordSize;
            MapCoordStream cs{mData, mSize, coordPtr};
            if (rawBytes >= 4 && cs.readBytes(rawBytes, vertBuf)) {
                size_t stride = comp ? 4 : 8;
                size_t nPts = vertBuf.size() / stride;
                if (nPts > 0) {
                    GeomPart gp; gp.shapeType = 1;
                    gp.lons.reserve(nPts); gp.lats.reserve(nPts);
                    for (size_t i = 0; i < nPts; i++) {
                        if (comp) {
                            int16_t dx = static_cast<int16_t>(readU16LE(vertBuf.data() + i * 4));
                            int16_t dy = static_cast<int16_t>(readU16LE(vertBuf.data() + i * 4 + 2));
                            gp.lons.push_back(toWorldX(orgX + dx));
                            gp.lats.push_back(toWorldY(orgY + dy));
                        } else {
                            gp.lons.push_back(toWorldX(readI32LE(vertBuf.data() + i * 8)));
                            gp.lats.push_back(toWorldY(readI32LE(vertBuf.data() + i * 8 + 4)));
                        }
                    }
                    if (isHeavyMapFile) simplifyRingInPlace(gp.lons, gp.lats, false);
                    parts.push_back(std::move(gp));
                }
            }
        } else if ((objType == 0x0D || objType == 0x0E || objType == 0x19 || objType == 0x1A ||
                    objType == 0x1C || objType == 0x1D || objType == 0x25 || objType == 0x26) && physOff + 15 <= mSize) {
            // REGION_C (0x0D/0x1C), REGION (0x0E/0x1D), MULTI_PLINE_C (0x19/0x25), MULTI_PLINE (0x1A/0x26)
            uint32_t coordPtr = readU32LE(obj + 5);
            uint16_t numSections = readU16LE(obj + 13);
            bool comp = (objType == 0x0D || objType == 0x19 || objType == 0x1C || objType == 0x25);
            int32_t orgX = (comp && physOff + 27 <= mSize) ? readI32LE(obj + 19) : blkCenterX;
            int32_t orgY = (comp && physOff + 27 <= mSize) ? readI32LE(obj + 23) : blkCenterY;
            int geomKind = (objType == 0x19 || objType == 0x1A || objType == 0x25 || objType == 0x26) ? 1 : 2;
            size_t secHdrSize = comp ? 16 : 24;
            size_t ptStride = comp ? 4 : 8;

            MapCoordStream cs{mData, mSize, coordPtr};
            if (numSections > 0 && numSections <= 4096 && cs.readBytes(static_cast<size_t>(numSections) * secHdrSize, secBuf)) {
                struct SecInfo {
                    uint32_t dataOff;
                    uint16_t secIdx;
                    uint16_t nVerts;
                    uint16_t nHoles;
                };
                std::vector<SecInfo> secs(numSections);
                for (uint16_t s = 0; s < numSections; s++) {
                    const uint8_t* sh = secBuf.data() + s * secHdrSize;
                    secs[s].nVerts = readU16LE(sh);
                    secs[s].nHoles = readU16LE(sh + 2);
                    secs[s].dataOff = readU32LE(sh + secHdrSize - 4);
                    secs[s].secIdx = s;
                }
                std::sort(secs.begin(), secs.end(), [](const SecInfo& a, const SecInfo& b) {
                    if (a.dataOff != b.dataOff) return a.dataOff < b.dataOff;
                    return a.secIdx < b.secIdx;
                });

                std::vector<std::vector<double>> ringLons(numSections);
                std::vector<std::vector<double>> ringLats(numSections);
                std::vector<uint16_t> ringHoles(numSections, 0);
                for (const auto& sec : secs) {
                    if (sec.nVerts == 0) break;
                    if (!cs.readBytes(static_cast<size_t>(sec.nVerts) * ptStride, vertBuf)) break;

                    auto& lons = ringLons[sec.secIdx];
                    auto& lats = ringLats[sec.secIdx];
                    ringHoles[sec.secIdx] = sec.nHoles;
                    lons.reserve(sec.nVerts); lats.reserve(sec.nVerts);
                    for (uint16_t i = 0; i < sec.nVerts; i++) {
                        const uint8_t* vp = vertBuf.data() + i * ptStride;
                        if (comp) {
                            int16_t dx = static_cast<int16_t>(readU16LE(vp));
                            int16_t dy = static_cast<int16_t>(readU16LE(vp + 2));
                            lons.push_back(toWorldX(orgX + dx));
                            lats.push_back(toWorldY(orgY + dy));
                        } else {
                            lons.push_back(toWorldX(readI32LE(vp)));
                            lats.push_back(toWorldY(readI32LE(vp + 4)));
                        }
                    }
                    if (isHeavyMapFile) simplifyRingInPlace(lons, lats, geomKind == 2);
                }

                for (uint16_t s = 0; s < numSections; s++) {
                    if (ringLats[s].empty()) continue;
                    GeomPart gp; gp.shapeType = geomKind;
                    gp.lons = std::move(ringLons[s]);
                    gp.lats = std::move(ringLats[s]);
                    uint16_t nh = (geomKind == 2) ? ringHoles[s] : 0;
                    for (uint16_t h = 1; h <= nh && (s + h) < numSections; h++) {
                        if (!ringLats[s + h].empty()) {
                            gp.holeLons.push_back(std::move(ringLons[s + h]));
                            gp.holeLats.push_back(std::move(ringLats[s + h]));
                        }
                    }
                    s += nh;
                    parts.push_back(std::move(gp));
                }
            }
        } else if ((objType == 0x1F || objType == 0x20) && physOff + 13 <= mSize) {
            uint32_t coordPtr = readU32LE(obj + 5);
            uint32_t coordSize = readU32LE(obj + 9);
            bool comp = (objType == 0x1F);
            int32_t orgX = (comp && physOff + 25 <= mSize) ? readI32LE(obj + 17) : blkCenterX;
            int32_t orgY = (comp && physOff + 25 <= mSize) ? readI32LE(obj + 21) : blkCenterY;
            size_t rawBytes = comp ? (coordSize / 2) : coordSize;
            MapCoordStream cs{mData, mSize, coordPtr};
            if (rawBytes >= 4 && cs.readBytes(rawBytes, vertBuf)) {
                size_t stride = comp ? 4 : 8;
                size_t nPts = vertBuf.size() / stride;
                for (size_t i = 0; i < nPts; i++) {
                    GeomPart gp; gp.shapeType = 0;
                    if (comp) {
                        int16_t dx = static_cast<int16_t>(readU16LE(vertBuf.data() + i * 4));
                        int16_t dy = static_cast<int16_t>(readU16LE(vertBuf.data() + i * 4 + 2));
                        gp.lons.push_back(toWorldX(orgX + dx));
                        gp.lats.push_back(toWorldY(orgY + dy));
                    } else {
                        gp.lons.push_back(toWorldX(readI32LE(vertBuf.data() + i * 8)));
                        gp.lats.push_back(toWorldY(readI32LE(vertBuf.data() + i * 8 + 4)));
                    }
                    parts.push_back(std::move(gp));
                }
            }
        }

        if (parts.empty()) continue;
        if (env->PushLocalFrame(64) < 0) break;

        uint32_t dbfIdx = (rowId > 0) ? static_cast<uint32_t>(rowId - 1) : static_cast<uint32_t>(idx);
        jsize fieldCount = hasDbf ? static_cast<jsize>(dbfFields.size()) : 0;
        jobjectArray keyArray = env->NewObjectArray(fieldCount, stringClass, nullptr);
        jobjectArray valArray = env->NewObjectArray(fieldCount, stringClass, nullptr);

        if (hasDbf && dbfIdx < dbfNumRecords) {
            size_t recOff = static_cast<size_t>(dbfHeaderLen) + static_cast<size_t>(dbfIdx) * dbfRecordLen;
            if (recOff + dbfRecordLen <= datFile.size()) {
                const uint8_t* dRec = datFile.data() + recOff;
                size_t fPos = 1;
                for (jsize f = 0; f < fieldCount; f++) {
                    jstring jKey = env->NewStringUTF(dbfFields[f].name.c_str());
                    std::string valStr;
                    if (fPos + dbfFields[f].length <= dbfRecordLen) {
                        valStr = decodeBytesTrimmed(dRec + fPos, dbfFields[f].length);
                    }
                    jstring jVal = env->NewStringUTF(valStr.c_str());
                    env->SetObjectArrayElement(keyArray, f, jKey);
                    env->SetObjectArrayElement(valArray, f, jVal);
                    env->DeleteLocalRef(jKey);
                    env->DeleteLocalRef(jVal);
                    fPos += dbfFields[f].length;
                }
            }
        }

        for (size_t pIdx = 0; pIdx < parts.size(); pIdx++) {
            const auto& part = parts[pIdx];
            char idBuf[128];
            if (parts.size() > 1) {
                snprintf(idBuf, sizeof(idBuf), "mi_%ld_%zu_p%zu", static_cast<long>(layerId), idx, pIdx);
            } else {
                snprintf(idBuf, sizeof(idBuf), "mi_%ld_%zu", static_cast<long>(layerId), idx);
            }

            double minLat = 1e30, maxLat = -1e30, minLon = 1e30, maxLon = -1e30;
            for (size_t i = 0; i < part.lats.size(); i++) {
                if (part.lats[i] < minLat) minLat = part.lats[i];
                if (part.lats[i] > maxLat) maxLat = part.lats[i];
                if (part.lons[i] < minLon) minLon = part.lons[i];
                if (part.lons[i] > maxLon) maxLon = part.lons[i];
            }

            jdoubleArray latsArray = env->NewDoubleArray(static_cast<jsize>(part.lats.size()));
            jdoubleArray lonsArray = env->NewDoubleArray(static_cast<jsize>(part.lons.size()));
            env->SetDoubleArrayRegion(latsArray, 0, static_cast<jsize>(part.lats.size()), part.lats.data());
            env->SetDoubleArrayRegion(lonsArray, 0, static_cast<jsize>(part.lons.size()), part.lons.data());

            jstring jId = env->NewStringUTF(idBuf);
            jobject featObj = nullptr;
            if (!part.holeLats.empty() && createFeatWithHolesMethod) {
                std::vector<jint> holeCounts;
                std::vector<double> flatHoleLats;
                std::vector<double> flatHoleLons;
                holeCounts.reserve(part.holeLats.size());
                for (size_t hi = 0; hi < part.holeLats.size(); hi++) {
                    holeCounts.push_back(static_cast<jint>(part.holeLats[hi].size()));
                    flatHoleLats.insert(flatHoleLats.end(), part.holeLats[hi].begin(), part.holeLats[hi].end());
                    flatHoleLons.insert(flatHoleLons.end(), part.holeLons[hi].begin(), part.holeLons[hi].end());
                }
                jintArray holeCountsArr = env->NewIntArray(static_cast<jsize>(holeCounts.size()));
                jdoubleArray holeLatsArr = env->NewDoubleArray(static_cast<jsize>(flatHoleLats.size()));
                jdoubleArray holeLonsArr = env->NewDoubleArray(static_cast<jsize>(flatHoleLons.size()));
                env->SetIntArrayRegion(holeCountsArr, 0, static_cast<jsize>(holeCounts.size()), holeCounts.data());
                env->SetDoubleArrayRegion(holeLatsArr, 0, static_cast<jsize>(flatHoleLats.size()), flatHoleLats.data());
                env->SetDoubleArrayRegion(holeLonsArr, 0, static_cast<jsize>(flatHoleLons.size()), flatHoleLons.data());
                featObj = env->CallStaticObjectMethod(parserClass, createFeatWithHolesMethod,
                    jId, layerId, part.shapeType, latsArray, lonsArray,
                    holeCountsArr, holeLatsArr, holeLonsArr,
                    keyArray, valArray, minLat, maxLat, minLon, maxLon);
                env->DeleteLocalRef(holeCountsArr);
                env->DeleteLocalRef(holeLatsArr);
                env->DeleteLocalRef(holeLonsArr);
            } else {
                featObj = env->CallStaticObjectMethod(parserClass, createFeatMethod,
                    jId, layerId, part.shapeType, latsArray, lonsArray, keyArray, valArray, minLat, maxLat, minLon, maxLon);
            }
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

        env->PopLocalFrame(nullptr);
        loadedCount++;
    }

    LOGD("Pure C++17 mmap MapInfo TAB read completed: %d objects", loadedCount);
    return featureList;
}

extern "C"
JNIEXPORT jobject JNICALL
Java_com_baoverung_app_gis_NativeGdalParser_readGisLayerNative(JNIEnv *env, jobject thiz, jstring path, jlong layerId) {
    if (!path) return nullptr;
    const char *pszPath = env->GetStringUTFChars(path, nullptr);
    if (!pszPath) return nullptr;
    std::string filePath(pszPath);
    env->ReleaseStringUTFChars(path, pszPath);

    if (endsWithIgnoreCase(filePath, ".tab")) {
        return readMapInfoTabMmap(env, thiz, filePath, layerId);
    }

    // Pure C++17 mmap high-speed Shapefile (.shp + .dbf) engine for large datasets;
    // other formats (MIF, KML, GeoJSON, DGN, DXF, DWG, CSV) are handled by dedicated native/Kotlin parsers.
    if (!endsWithIgnoreCase(filePath, ".shp")) {
        return nullptr;
    }

    MappedFile shp;
    if (!shp.openReadOnly(filePath.c_str()) || shp.size() < 100) {
        return nullptr;
    }
    const uint8_t* sData = shp.data();
    if (readI32BE(sData) != 9994) {
        return nullptr;
    }

    std::string dbfPath = filePath.substr(0, filePath.size() - 4) + ".dbf";
    MappedFile dbf;
    bool hasDbf = dbf.openReadOnly(dbfPath.c_str());
    if (!hasDbf) {
        std::string dbfUpper = filePath.substr(0, filePath.size() - 4) + ".DBF";
        hasDbf = dbf.openReadOnly(dbfUpper.c_str());
    }

    std::vector<DbfFieldDesc> dbfFields;
    uint16_t dbfHeaderLen = 0, dbfRecordLen = 0;
    uint32_t dbfNumRecords = 0;
    if (hasDbf) {
        hasDbf = parseDbfSchema(dbf, dbfFields, dbfHeaderLen, dbfRecordLen, dbfNumRecords);
    }

    jclass arrayListClass = env->FindClass("java/util/ArrayList");
    jmethodID arrayListInit = env->GetMethodID(arrayListClass, "<init>", "()V");
    jmethodID arrayListAdd = env->GetMethodID(arrayListClass, "add", "(Ljava/lang/Object;)Z");
    jobject featureList = env->NewObject(arrayListClass, arrayListInit);

    jclass parserClass = env->GetObjectClass(thiz);
    jmethodID createFeatMethod = env->GetStaticMethodID(parserClass, "createFeature",
        "(Ljava/lang/String;JI[D[D[Ljava/lang/String;[Ljava/lang/String;DDDD)Lcom/baoverung/app/data/model/GisFeature;");
    jmethodID createFeatWithHolesMethod = env->GetStaticMethodID(parserClass, "createFeatureWithHoles",
        "(Ljava/lang/String;JI[D[D[I[D[D[Ljava/lang/String;[Ljava/lang/String;DDDD)Lcom/baoverung/app/data/model/GisFeature;");
    jclass stringClass = env->FindClass("java/lang/String");

    if (!createFeatMethod) {
        LOGE("Cannot find NativeGdalParser.createFeature method!");
        return featureList;
    }

    size_t offset = 100;
    int featureIdx = 0;
    const bool isHeavyShpFile = (shp.size() > 8 * 1024 * 1024);
    while (offset + 8 <= shp.size()) {
        int32_t recNum = readI32BE(sData + offset);
        int32_t contentWords = readI32BE(sData + offset + 4);
        offset += 8;
        size_t contentBytes = static_cast<size_t>(std::max(0, contentWords)) * 2;
        if (contentBytes < 4 || offset + contentBytes > shp.size()) break;

        const uint8_t* rec = sData + offset;
        offset += contentBytes;

        int32_t shpType = readI32LE(rec);
        if (shpType == 0) {
            featureIdx++;
            continue;
        }

        std::vector<GeomPart> parts;
        if ((shpType == 1 || shpType == 11 || shpType == 21) && contentBytes >= 20) {
            GeomPart gp;
            gp.shapeType = 0;
            gp.lons.push_back(readF64LE(rec + 4));
            gp.lats.push_back(readF64LE(rec + 12));
            parts.push_back(std::move(gp));
        } else if ((shpType == 8 || shpType == 18 || shpType == 28) && contentBytes >= 40) {
            int32_t nPts = readI32LE(rec + 36);
            size_t ptOff = 40;
            for (int32_t i = 0; i < nPts && ptOff + 16 <= contentBytes; i++, ptOff += 16) {
                GeomPart gp;
                gp.shapeType = 0;
                gp.lons.push_back(readF64LE(rec + ptOff));
                gp.lats.push_back(readF64LE(rec + ptOff + 8));
                parts.push_back(std::move(gp));
            }
        } else if ((shpType == 3 || shpType == 13 || shpType == 23 ||
                    shpType == 5 || shpType == 15 || shpType == 25) && contentBytes >= 44) {
            int geomKind = (shpType == 3 || shpType == 13 || shpType == 23) ? 1 : 2;
            int32_t numParts = readI32LE(rec + 36);
            int32_t numPoints = readI32LE(rec + 40);
            size_t partsOff = 44;
            size_t ptsOff = partsOff + static_cast<size_t>(std::max(0, numParts)) * 4;
            if (numParts > 0 && numPoints > 0 && ptsOff + static_cast<size_t>(numPoints) * 16 <= contentBytes) {
                std::vector<int32_t> partStarts(numParts);
                for (int32_t p = 0; p < numParts; p++) {
                    partStarts[p] = readI32LE(rec + partsOff + p * 4);
                }
                double firstRingSignedArea = 0.0;
                for (int32_t p = 0; p < numParts; p++) {
                    int32_t startIdx = partStarts[p];
                    int32_t endIdx = (p + 1 < numParts) ? partStarts[p + 1] : numPoints;
                    if (startIdx < 0) startIdx = 0;
                    if (endIdx > numPoints) endIdx = numPoints;
                    if (endIdx <= startIdx) continue;

                    std::vector<double> rLons;
                    std::vector<double> rLats;
                    rLons.reserve(endIdx - startIdx);
                    rLats.reserve(endIdx - startIdx);
                    for (int32_t i = startIdx; i < endIdx; i++) {
                        size_t o = ptsOff + static_cast<size_t>(i) * 16;
                        rLons.push_back(readF64LE(rec + o));
                        rLats.push_back(readF64LE(rec + o + 8));
                    }
                    if (rLats.empty()) continue;

                    double signedArea = 0.0;
                    if (geomKind == 2 && numParts > 1 && rLons.size() >= 3) {
                        for (size_t i = 0; i + 1 < rLons.size(); i++) {
                            signedArea += rLons[i] * rLats[i + 1] - rLons[i + 1] * rLats[i];
                        }
                        if (p == 0) firstRingSignedArea = signedArea;
                    }

                    if (isHeavyShpFile) {
                        simplifyRingInPlace(rLons, rLats, geomKind == 2);
                    }

                    if (geomKind == 2 && p > 0 && !parts.empty() && (signedArea * firstRingSignedArea < 0.0)) {
                        parts.back().holeLons.push_back(std::move(rLons));
                        parts.back().holeLats.push_back(std::move(rLats));
                    } else {
                        GeomPart gp;
                        gp.shapeType = geomKind;
                        gp.lons = std::move(rLons);
                        gp.lats = std::move(rLats);
                        parts.push_back(std::move(gp));
                    }
                }
            }
        }

        if (parts.empty()) {
            featureIdx++;
            continue;
        }

        if (env->PushLocalFrame(64) < 0) break;

        jsize fieldCount = hasDbf ? static_cast<jsize>(dbfFields.size()) : 0;
        jobjectArray keyArray = env->NewObjectArray(fieldCount, stringClass, nullptr);
        jobjectArray valArray = env->NewObjectArray(fieldCount, stringClass, nullptr);

        if (hasDbf && static_cast<uint32_t>(featureIdx) < dbfNumRecords) {
            size_t recOff = static_cast<size_t>(dbfHeaderLen) + static_cast<size_t>(featureIdx) * dbfRecordLen;
            if (recOff + dbfRecordLen <= dbf.size()) {
                const uint8_t* dRec = dbf.data() + recOff;
                size_t fPos = 1; // skip deletion flag
                for (jsize f = 0; f < fieldCount; f++) {
                    jstring jKey = env->NewStringUTF(dbfFields[f].name.c_str());
                    std::string valStr;
                    if (fPos + dbfFields[f].length <= dbfRecordLen) {
                        valStr = decodeBytesTrimmed(dRec + fPos, dbfFields[f].length);
                    }
                    jstring jVal = env->NewStringUTF(valStr.c_str());
                    env->SetObjectArrayElement(keyArray, f, jKey);
                    env->SetObjectArrayElement(valArray, f, jVal);
                    env->DeleteLocalRef(jKey);
                    env->DeleteLocalRef(jVal);
                    fPos += dbfFields[f].length;
                }
            }
        }

        for (size_t pIdx = 0; pIdx < parts.size(); pIdx++) {
            const auto& part = parts[pIdx];
            char idBuf[128];
            if (parts.size() > 1) {
                snprintf(idBuf, sizeof(idBuf), "feat_%ld_%d_%d_p%zu", static_cast<long>(layerId), featureIdx, recNum, pIdx);
            } else {
                snprintf(idBuf, sizeof(idBuf), "feat_%ld_%d_%d", static_cast<long>(layerId), featureIdx, recNum);
            }

            double minLat = 1e30, maxLat = -1e30, minLon = 1e30, maxLon = -1e30;
            for (size_t i = 0; i < part.lats.size(); i++) {
                if (part.lats[i] < minLat) minLat = part.lats[i];
                if (part.lats[i] > maxLat) maxLat = part.lats[i];
                if (part.lons[i] < minLon) minLon = part.lons[i];
                if (part.lons[i] > maxLon) maxLon = part.lons[i];
            }

            jdoubleArray latsArray = env->NewDoubleArray(static_cast<jsize>(part.lats.size()));
            jdoubleArray lonsArray = env->NewDoubleArray(static_cast<jsize>(part.lons.size()));
            env->SetDoubleArrayRegion(latsArray, 0, static_cast<jsize>(part.lats.size()), part.lats.data());
            env->SetDoubleArrayRegion(lonsArray, 0, static_cast<jsize>(part.lons.size()), part.lons.data());

            jstring jId = env->NewStringUTF(idBuf);
            jobject featObj = nullptr;
            if (!part.holeLats.empty() && createFeatWithHolesMethod) {
                std::vector<jint> holeCounts;
                std::vector<double> flatHoleLats;
                std::vector<double> flatHoleLons;
                holeCounts.reserve(part.holeLats.size());
                for (size_t hi = 0; hi < part.holeLats.size(); hi++) {
                    holeCounts.push_back(static_cast<jint>(part.holeLats[hi].size()));
                    flatHoleLats.insert(flatHoleLats.end(), part.holeLats[hi].begin(), part.holeLats[hi].end());
                    flatHoleLons.insert(flatHoleLons.end(), part.holeLons[hi].begin(), part.holeLons[hi].end());
                }
                jintArray holeCountsArr = env->NewIntArray(static_cast<jsize>(holeCounts.size()));
                jdoubleArray holeLatsArr = env->NewDoubleArray(static_cast<jsize>(flatHoleLats.size()));
                jdoubleArray holeLonsArr = env->NewDoubleArray(static_cast<jsize>(flatHoleLons.size()));
                env->SetIntArrayRegion(holeCountsArr, 0, static_cast<jsize>(holeCounts.size()), holeCounts.data());
                env->SetDoubleArrayRegion(holeLatsArr, 0, static_cast<jsize>(flatHoleLats.size()), flatHoleLats.data());
                env->SetDoubleArrayRegion(holeLonsArr, 0, static_cast<jsize>(flatHoleLons.size()), flatHoleLons.data());
                featObj = env->CallStaticObjectMethod(parserClass, createFeatWithHolesMethod,
                    jId, layerId, part.shapeType, latsArray, lonsArray,
                    holeCountsArr, holeLatsArr, holeLonsArr,
                    keyArray, valArray, minLat, maxLat, minLon, maxLon);
                env->DeleteLocalRef(holeCountsArr);
                env->DeleteLocalRef(holeLatsArr);
                env->DeleteLocalRef(holeLonsArr);
            } else {
                featObj = env->CallStaticObjectMethod(parserClass, createFeatMethod,
                    jId, layerId, part.shapeType, latsArray, lonsArray, keyArray, valArray, minLat, maxLat, minLon, maxLon);
            }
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

        env->PopLocalFrame(nullptr);
        featureIdx++;
    }

    LOGD("Pure C++17 mmap SHP read completed: %d records", featureIdx);
    return featureList;
}

static bool parseWorldFileValues(const std::string& imgPath, double out[6]) {
    std::vector<std::string> candidates;
    size_t dot = imgPath.find_last_of('.');
    if (dot != std::string::npos) {
        std::string base = imgPath.substr(0, dot);
        std::string ext = imgPath.substr(dot + 1);
        if (ext.size() >= 3) {
            candidates.push_back(base + "." + ext.substr(0, 1) + ext.substr(ext.size() - 1, 1) + "w");
        }
        candidates.push_back(base + ".tfw");
        candidates.push_back(base + ".jgw");
        candidates.push_back(base + ".pgw");
        candidates.push_back(base + ".wld");
    }
    for (const auto& wf : candidates) {
        std::ifstream in(wf);
        if (!in.is_open()) continue;
        double vals[6]{};
        int count = 0;
        while (count < 6 && (in >> vals[count])) count++;
        if (count == 6) {
            // World file: pixelX, rotY, rotX, pixelY, originX, originY -> GeoTransform
            out[0] = vals[4];
            out[1] = vals[0];
            out[2] = vals[2];
            out[3] = vals[5];
            out[4] = vals[1];
            out[5] = vals[3];
            return true;
        }
    }
    return false;
}

extern "C"
JNIEXPORT jdoubleArray JNICALL
Java_com_baoverung_app_gis_NativeGdalParser_getRasterMetadataNative(JNIEnv *env, jobject thiz, jstring path) {
    if (!path) return nullptr;
    const char *pszPath = env->GetStringUTFChars(path, nullptr);
    if (!pszPath) return nullptr;
    std::string imgPath(pszPath);
    env->ReleaseStringUTFChars(path, pszPath);

    if (!endsWithIgnoreCase(imgPath, ".tif") && !endsWithIgnoreCase(imgPath, ".tiff")) {
        return nullptr;
    }

    MappedFile tiff;
    if (!tiff.openReadOnly(imgPath.c_str()) || tiff.size() < 16) {
        return nullptr;
    }
    const uint8_t* d = tiff.data();
    bool isLE = (d[0] == 'I' && d[1] == 'I');
    bool isBE = (d[0] == 'M' && d[1] == 'M');
    if (!isLE && !isBE) return nullptr;

    auto r16 = [isLE](const uint8_t* p) { return isLE ? readU16LE(p) : readU16BE(p); };
    auto r32 = [isLE](const uint8_t* p) { return isLE ? readU32LE(p) : readU32BE(p); };
    auto r64u = [isLE](const uint8_t* p) { return isLE ? readU64LE(p) : readU64BE(p); };
    auto r64d = [isLE](const uint8_t* p) { return isLE ? readF64LE(p) : readF64BE(p); };

    uint16_t magic = r16(d + 2);
    uint64_t ifdOffset = 0;
    bool isBigTiff = false;
    if (magic == 42) {
        ifdOffset = r32(d + 4);
    } else if (magic == 43) {
        isBigTiff = true;
        ifdOffset = r64u(d + 8);
    } else {
        return nullptr;
    }

    uint64_t width = 0, height = 0, bandCount = 3;
    double scale[3] = {0.0, 0.0, 0.0};
    bool hasScale = false;
    double tie[6] = {0.0};
    bool hasTie = false;
    double xform[16] = {0.0};
    bool hasXform = false;

    auto readValueOffset = [&](uint16_t type, uint64_t count, const uint8_t* valField, size_t valFieldSize) -> uint64_t {
        uint64_t typeSize = (type == 1 || type == 2 || type == 6 || type == 7) ? 1 :
                            (type == 3 || type == 8) ? 2 :
                            (type == 4 || type == 9 || type == 11) ? 4 : 8;
        if (count * typeSize <= valFieldSize) {
            if (type == 3) return r16(valField);
            if (type == 4) return r32(valField);
            if (type == 16) return r64u(valField);
            return 0;
        }
        return isBigTiff ? r64u(valField) : r32(valField);
    };

    if (!isBigTiff) {
        if (ifdOffset + 2 > tiff.size()) return nullptr;
        uint16_t numEntries = r16(d + ifdOffset);
        size_t pos = static_cast<size_t>(ifdOffset) + 2;
        for (uint16_t i = 0; i < numEntries && pos + 12 <= tiff.size(); i++, pos += 12) {
            uint16_t tag = r16(d + pos);
            uint16_t type = r16(d + pos + 2);
            uint32_t count = r32(d + pos + 4);
            const uint8_t* valPtr = d + pos + 8;

            if (tag == 256) width = readValueOffset(type, count, valPtr, 4);
            else if (tag == 257) height = readValueOffset(type, count, valPtr, 4);
            else if (tag == 277) bandCount = readValueOffset(type, count, valPtr, 4);
            else if (tag == 33550 && type == 12 && count >= 2) {
                uint64_t off = r32(valPtr);
                if (off + count * 8 <= tiff.size()) {
                    for (uint32_t k = 0; k < 3 && k < count; k++) scale[k] = r64d(d + off + k * 8);
                    hasScale = true;
                }
            } else if (tag == 33922 && type == 12 && count >= 6) {
                uint64_t off = r32(valPtr);
                if (off + 6 * 8 <= tiff.size()) {
                    for (int k = 0; k < 6; k++) tie[k] = r64d(d + off + k * 8);
                    hasTie = true;
                }
            } else if (tag == 34264 && type == 12 && count >= 16) {
                uint64_t off = r32(valPtr);
                if (off + 16 * 8 <= tiff.size()) {
                    for (int k = 0; k < 16; k++) xform[k] = r64d(d + off + k * 8);
                    hasXform = true;
                }
            }
        }
    } else {
        if (ifdOffset + 8 > tiff.size()) return nullptr;
        uint64_t numEntries = r64u(d + ifdOffset);
        size_t pos = static_cast<size_t>(ifdOffset) + 8;
        for (uint64_t i = 0; i < numEntries && pos + 20 <= tiff.size(); i++, pos += 20) {
            uint16_t tag = r16(d + pos);
            uint16_t type = r16(d + pos + 2);
            uint64_t count = r64u(d + pos + 4);
            const uint8_t* valPtr = d + pos + 12;

            if (tag == 256) width = readValueOffset(type, count, valPtr, 8);
            else if (tag == 257) height = readValueOffset(type, count, valPtr, 8);
            else if (tag == 277) bandCount = readValueOffset(type, count, valPtr, 8);
            else if (tag == 33550 && type == 12 && count >= 2) {
                uint64_t off = r64u(valPtr);
                if (off + count * 8 <= tiff.size()) {
                    for (uint64_t k = 0; k < 3 && k < count; k++) scale[k] = r64d(d + off + k * 8);
                    hasScale = true;
                }
            } else if (tag == 33922 && type == 12 && count >= 6) {
                uint64_t off = r64u(valPtr);
                if (off + 6 * 8 <= tiff.size()) {
                    for (int k = 0; k < 6; k++) tie[k] = r64d(d + off + k * 8);
                    hasTie = true;
                }
            } else if (tag == 34264 && type == 12 && count >= 16) {
                uint64_t off = r64u(valPtr);
                if (off + 16 * 8 <= tiff.size()) {
                    for (int k = 0; k < 16; k++) xform[k] = r64d(d + off + k * 8);
                    hasXform = true;
                }
            }
        }
    }

    if (width == 0 || height == 0) return nullptr;

    double gt[6] = {0.0, 1.0, 0.0, 0.0, 0.0, -1.0};
    bool hasGeo = false;
    if (hasScale && hasTie) {
        gt[0] = tie[3] - tie[0] * scale[0];
        gt[1] = scale[0];
        gt[2] = 0.0;
        gt[3] = tie[4] + tie[1] * scale[1];
        gt[4] = 0.0;
        gt[5] = -scale[1];
        hasGeo = true;
    } else if (hasXform) {
        gt[0] = xform[3];
        gt[1] = xform[0];
        gt[2] = xform[1];
        gt[3] = xform[7];
        gt[4] = xform[4];
        gt[5] = xform[5];
        hasGeo = true;
    } else if (parseWorldFileValues(imgPath, gt)) {
        hasGeo = true;
    }

    if (!hasGeo) return nullptr;

    double topLeftX = gt[0];
    double topLeftY = gt[3];
    double bottomRightX = topLeftX + gt[1] * static_cast<double>(width) + gt[2] * static_cast<double>(height);
    double bottomRightY = topLeftY + gt[4] * static_cast<double>(width) + gt[5] * static_cast<double>(height);

    // Only return directly if bounds look like WGS84 lat/lon; projected GeoTIFF falls back to RasterParser VN-2000 WorldFile/CRS conversion
    double minLat = std::min(topLeftY, bottomRightY);
    double maxLat = std::max(topLeftY, bottomRightY);
    double minLon = std::min(topLeftX, bottomRightX);
    double maxLon = std::max(topLeftX, bottomRightX);
    if (minLat < -90.0 || maxLat > 90.0 || minLon < -180.0 || maxLon > 180.0) {
        return nullptr;
    }

    jdoubleArray resultArray = env->NewDoubleArray(7);
    if (resultArray) {
        double values[7] = {
            static_cast<double>(bandCount),
            static_cast<double>(width),
            static_cast<double>(height),
            minLat,
            maxLat,
            minLon,
            maxLon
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
            symCount = hashTable[1];
        } else if (dyn->d_tag == DT_GNU_HASH && symCount == 0) {
            const uint32_t* gnuHash = reinterpret_cast<const uint32_t*>(ptr);
            uint32_t nbuckets = gnuHash[0];
            uint32_t symoffset = gnuHash[1];
            uint32_t bloomSize = gnuHash[2];
            const ElfW(Addr)* bloom = reinterpret_cast<const ElfW(Addr)*>(gnuHash + 4);
            const uint32_t* buckets = reinterpret_cast<const uint32_t*>(bloom + bloomSize);
            const uint32_t* chains = buckets + nbuckets;
            uint32_t maxIdx = 0;
            for (uint32_t b = 0; b < nbuckets; b++) {
                if (buckets[b] > maxIdx) maxIdx = buckets[b];
            }
            if (maxIdx >= symoffset) {
                uint32_t idx = maxIdx;
                while ((chains[idx - symoffset] & 1) == 0) {
                    idx++;
                }
                symCount = idx + 1;
            }
        }
    }

    if (!symtab || !strtab || symCount == 0) return 0;

    for (uint32_t i = 0; i < symCount; i++) {
        const char* name = strtab + symtab[i].st_name;
        if (name && strcmp(name, ctx->symName) == 0 && symtab[i].st_value != 0) {
            ctx->foundAddr = reinterpret_cast<void*>(info->dlpi_addr + symtab[i].st_value);
            return 1;
        }
    }
    return 0;
}

static void* resolveBvrNativeSymbol(const char* libName, const char* symName) {
    void* handle = dlopen(libName, RTLD_LAZY | RTLD_NOLOAD);
    if (!handle) {
        handle = dlopen(libName, RTLD_LAZY);
    }
    if (handle) {
        void* sym = dlsym(handle, symName);
        if (sym) return sym;
    }

    BvrSymLookupCtx ctx{libName, symName, nullptr};
    dl_iterate_phdr(bvrPhdrCallback, &ctx);
    return ctx.foundAddr;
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
    const unsigned char* data = static_cast<const unsigned char*>(env->GetDirectBufferAddress(byteBuffer));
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
    return env->NewStringUTF("UNAVAILABLE");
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
    return env->NewStringUTF("UNAVAILABLE");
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
    return env->NewStringUTF("UNAVAILABLE");
}

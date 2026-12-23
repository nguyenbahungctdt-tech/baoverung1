#include <jni.h>
#include <android/log.h>
#include <cstdint>
#include <cstdio>
#include <cstring>
#include <cmath>
#include <fstream>
#include <iomanip>
#include <map>
#include <sstream>
#include <string>
#include <vector>

#define LOG_TAG "BvrCadOss"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, LOG_TAG, __VA_ARGS__)

namespace {

std::string jstringToStd(JNIEnv* env, jstring s) {
    if (!s) return "";
    const char* chars = env->GetStringUTFChars(s, nullptr);
    std::string out(chars ? chars : "");
    if (chars) env->ReleaseStringUTFChars(s, chars);
    return out;
}

inline uint16_t u16le(const uint8_t* p) {
    return static_cast<uint16_t>(p[0]) | (static_cast<uint16_t>(p[1]) << 8);
}

inline uint32_t u32le(const uint8_t* p) {
    return static_cast<uint32_t>(p[0]) |
           (static_cast<uint32_t>(p[1]) << 8) |
           (static_cast<uint32_t>(p[2]) << 16) |
           (static_cast<uint32_t>(p[3]) << 24);
}

inline int16_t i16le(const uint8_t* p) {
    return static_cast<int16_t>(u16le(p));
}

inline int32_t i32le(const uint8_t* p) {
    return static_cast<int32_t>(u32le(p));
}

inline double f64le(const uint8_t* p) {
    uint64_t v = static_cast<uint64_t>(u32le(p)) | (static_cast<uint64_t>(u32le(p + 4)) << 32);
    double d = 0.0;
    std::memcpy(&d, &v, sizeof(double));
    return d;
}

// Convert Autodesk Binary DXF ("AutoCAD Binary DXF\r\n\x1A\0") to standard ASCII DXF
bool convertBinaryDxfToAscii(const std::vector<uint8_t>& buf, const std::string& destPath) {
    static const char kBinHeader[22] = {
        'A','u','t','o','C','A','D',' ','B','i','n','a','r','y',' ','D','X','F','\r','\n',0x1A,0x00
    };
    if (buf.size() < 24 || std::memcmp(buf.data(), kBinHeader, 22) != 0) {
        return false;
    }

    std::ofstream out(destPath, std::ios::binary | std::ios::trunc);
    if (!out.is_open()) return false;

    size_t pos = 22;
    bool singleByteCode = (pos + 1 < buf.size() && buf[pos] == 0 && buf[pos + 1] != 0);
    while (pos < buf.size()) {
        int code = 0;
        if (singleByteCode) {
            uint8_t c = buf[pos++];
            if (c == 255) {
                if (pos + 2 > buf.size()) break;
                code = i16le(buf.data() + pos);
                pos += 2;
            } else {
                code = c;
            }
        } else {
            if (pos + 2 > buf.size()) break;
            code = i16le(buf.data() + pos);
            pos += 2;
        }

        out << code << "\n";

        if (code == 0 || (code >= 1 && code <= 9) || code == 100 || code == 102 ||
            code == 105 || (code >= 300 && code <= 369) || (code >= 390 && code <= 399) ||
            (code >= 410 && code <= 419) || (code >= 430 && code <= 439) ||
            (code >= 470 && code <= 479) || (code >= 999 && code <= 1009)) {
            std::string val;
            while (pos < buf.size() && buf[pos] != 0) {
                val.push_back(static_cast<char>(buf[pos++]));
            }
            if (pos < buf.size()) pos++; // skip NUL
            out << val << "\n";
        } else if ((code >= 10 && code <= 59) || (code >= 110 && code <= 149) ||
                   (code >= 210 && code <= 239) || (code >= 1010 && code <= 1059)) {
            if (pos + 8 > buf.size()) break;
            double d = f64le(buf.data() + pos);
            pos += 8;
            std::ostringstream ss;
            ss.precision(12);
            ss << d;
            out << ss.str() << "\n";
        } else if ((code >= 60 && code <= 79) || (code >= 170 && code <= 179) ||
                   (code >= 270 && code <= 289) || (code >= 370 && code <= 389) ||
                   (code >= 400 && code <= 409) || (code >= 1060 && code <= 1070)) {
            if (pos + 2 > buf.size()) break;
            out << i16le(buf.data() + pos) << "\n";
            pos += 2;
        } else if ((code >= 90 && code <= 99) || (code >= 420 && code <= 429) ||
                   (code >= 440 && code <= 459) || code == 1071) {
            if (pos + 4 > buf.size()) break;
            out << i32le(buf.data() + pos) << "\n";
            pos += 4;
        } else if (code >= 290 && code <= 299) {
            if (pos + 1 > buf.size()) break;
            out << static_cast<int>(buf[pos++]) << "\n";
        } else if ((code >= 310 && code <= 319) || code == 1004) {
            if (pos + 1 > buf.size()) break;
            uint8_t n = buf[pos++];
            if (pos + n > buf.size()) break;
            for (uint8_t i = 0; i < n; ++i) {
                char hex[3];
                std::snprintf(hex, sizeof(hex), "%02X", buf[pos + i]);
                out << hex;
            }
            out << "\n";
            pos += n;
        } else {
            // Fallback NUL-terminated string
            std::string val;
            while (pos < buf.size() && buf[pos] != 0) {
                val.push_back(static_cast<char>(buf[pos++]));
            }
            if (pos < buf.size()) pos++;
            out << val << "\n";
        }
    }
    out.flush();
    return true;
}

// ============================================================================
// Clean-room DWG R2000 (AC1015) Bitstream Reader -> ASCII DXF Converter
// ============================================================================

struct DwgBitReader {
    const uint8_t* data = nullptr;
    size_t byteSize = 0;
    size_t bitPos = 0;

    DwgBitReader(const uint8_t* d, size_t sz, size_t byteOffset = 0)
        : data(d), byteSize(sz), bitPos(byteOffset * 8) {}

    bool ok(size_t bitsNeeded = 1) const {
        return bitPos + bitsNeeded <= byteSize * 8;
    }

    uint8_t B() {
        if (!ok(1)) return 0;
        uint8_t b = (data[bitPos >> 3] >> (7 - (bitPos & 7))) & 1u;
        bitPos++;
        return b;
    }

    uint32_t bits(int n) {
        uint32_t v = 0;
        for (int i = 0; i < n; ++i) {
            v = (v << 1) | B();
        }
        return v;
    }

    uint8_t BB() { return static_cast<uint8_t>(bits(2)); }

    uint8_t RC() {
        if (!ok(8)) return 0;
        if ((bitPos & 7) == 0) {
            uint8_t v = data[bitPos >> 3];
            bitPos += 8;
            return v;
        }
        return static_cast<uint8_t>(bits(8));
    }

    uint16_t RS() {
        uint16_t lo = RC();
        uint16_t hi = RC();
        return lo | (hi << 8);
    }

    uint32_t RL() {
        uint32_t b0 = RC();
        uint32_t b1 = RC();
        uint32_t b2 = RC();
        uint32_t b3 = RC();
        return b0 | (b1 << 8) | (b2 << 16) | (b3 << 24);
    }

    double RD() {
        uint8_t b[8];
        for (int i = 0; i < 8; ++i) b[i] = RC();
        return f64le(b);
    }

    int16_t BS() {
        uint8_t t = BB();
        if (t == 0) return static_cast<int16_t>(RS());
        if (t == 1) return static_cast<int16_t>(RC());
        if (t == 2) return 0;
        return 256;
    }

    int32_t BL() {
        uint8_t t = BB();
        if (t == 0) return static_cast<int32_t>(RL());
        if (t == 1) return static_cast<int32_t>(RC());
        return 0;
    }

    double BD() {
        uint8_t t = BB();
        if (t == 0) return RD();
        if (t == 1) return 1.0;
        return 0.0;
    }

    double DD(double defVal) {
        uint8_t t = BB();
        if (t == 0) return defVal;
        uint8_t raw[8];
        std::memcpy(raw, &defVal, 8);
        if (t == 1) {
            for (int i = 0; i < 4; ++i) raw[i] = RC();
        } else if (t == 2) {
            raw[4] = RC(); raw[5] = RC();
            raw[0] = RC(); raw[1] = RC(); raw[2] = RC(); raw[3] = RC();
        } else {
            for (int i = 0; i < 8; ++i) raw[i] = RC();
        }
        return f64le(raw);
    }

    double BT() { return B() ? 0.0 : BD(); }

    void BE(double& x, double& y, double& z) {
        if (B()) {
            x = 0.0; y = 0.0; z = 1.0;
        } else {
            x = BD(); y = BD(); z = BD();
        }
    }

    std::string TV() {
        int16_t n = BS();
        if (n <= 0 || !ok(static_cast<size_t>(n) * 8)) return "";
        std::string s;
        s.reserve(static_cast<size_t>(n));
        for (int16_t i = 0; i < n; ++i) {
            char c = static_cast<char>(RC());
            if (c != '\0') s.push_back(c);
        }
        return s;
    }

    struct Handle {
        uint8_t code = 0;
        uint64_t val = 0;
    };

    Handle H() {
        Handle h;
        h.code = static_cast<uint8_t>(bits(4));
        uint8_t cnt = static_cast<uint8_t>(bits(4));
        for (uint8_t i = 0; i < cnt && i < 8; ++i) {
            h.val = (h.val << 8) | RC();
        }
        return h;
    }
};

uint64_t readDwgMcUnsigned(const uint8_t* buf, size_t sz, size_t& pos) {
    uint64_t val = 0;
    int shift = 0;
    while (pos < sz) {
        uint8_t b = buf[pos++];
        val |= static_cast<uint64_t>(b & 0x7Fu) << shift;
        shift += 7;
        if ((b & 0x80u) == 0) break;
    }
    return val;
}

int64_t readDwgMc(const uint8_t* buf, size_t sz, size_t& pos) {
    uint64_t val = 0;
    int shift = 0;
    bool neg = false;
    while (pos < sz) {
        uint8_t b = buf[pos++];
        if (b & 0x80u) {
            val |= static_cast<uint64_t>(b & 0x7Fu) << shift;
            shift += 7;
        } else {
            if (b & 0x40u) neg = true;
            val |= static_cast<uint64_t>(b & 0x3Fu) << shift;
            break;
        }
    }
    int64_t sval = static_cast<int64_t>(val);
    return neg ? -sval : sval;
}

uint32_t readDwgMs(const uint8_t* buf, size_t sz, size_t& pos) {
    uint32_t val = 0;
    int shift = 0;
    while (pos + 1 < sz) {
        uint16_t w = u16le(buf + pos);
        pos += 2;
        val |= static_cast<uint32_t>(w & 0x7FFFu) << shift;
        shift += 15;
        if ((w & 0x8000u) == 0) break;
    }
    return val;
}

void skipDwgEed(DwgBitReader& br) {
    while (br.ok(2)) {
        int16_t sz = br.BS();
        if (sz <= 0) break;
        br.H();
        for (int16_t i = 0; i < sz && br.ok(8); ++i) br.RC();
    }
}

struct DwgCommonEntity {
    uint32_t bitsize = 0;
    DwgBitReader::Handle handle;
    uint8_t entMode = 0;
    int32_t numReactors = 0;
    uint8_t nolinks = 0;
    int16_t color = 256;
    int16_t invisible = 0;
    uint64_t ownerHandle = 0;
    uint64_t layerHandle = 0;
};

static uint64_t resolveDwgHandle(uint64_t selfHandle, const DwgBitReader::Handle& h) {
    switch (h.code) {
        case 6:  return selfHandle + 1ULL;
        case 8:  return (selfHandle > 0ULL) ? (selfHandle - 1ULL) : 0ULL;
        case 10: return selfHandle + h.val;
        case 12: return (selfHandle >= h.val) ? (selfHandle - h.val) : 0ULL;
        default: return h.val;
    }
}

bool parseDwgCommonEntity(DwgBitReader& br, size_t objStartBit, DwgCommonEntity& out) {
    out.bitsize = br.RL();
    out.handle = br.H();
    skipDwgEed(br);
    if (br.B()) {
        uint32_t gsz = br.RL();
        if (gsz > 16u * 1024u * 1024u || !br.ok(static_cast<size_t>(gsz) * 8)) return false;
        br.bitPos += static_cast<size_t>(gsz) * 8;
    }
    out.entMode = br.BB();
    out.numReactors = br.BL();
    out.nolinks = br.B();
    out.color = br.BS();
    (void)br.BD(); // ltypeScale
    (void)br.BB(); // ltypeFlags
    (void)br.BB(); // plotFlags
    out.invisible = br.BS();
    (void)br.RC(); // lineweight

    // Read ownerHandle & layerHandle from handle stream at objStartBit + bitsize
    size_t hBit = objStartBit + out.bitsize;
    if (hBit < br.byteSize * 8) {
        DwgBitReader hbr(br.data, br.byteSize, 0);
        hbr.bitPos = hBit;
        if (out.entMode == 0) {
            DwgBitReader::Handle own = hbr.H();
            out.ownerHandle = resolveDwgHandle(out.handle.val, own);
        }
        for (int32_t i = 0; i < out.numReactors && i < 1024; ++i) (void)hbr.H();
        (void)hbr.H(); // xdic
        if (out.nolinks == 0) {
            (void)hbr.H(); // prev
            (void)hbr.H(); // next
        }
        DwgBitReader::Handle lh = hbr.H();
        out.layerHandle = resolveDwgHandle(out.handle.val, lh);
    }
    return true;
}

static std::string sanitizeDxfLayer(const std::string& name) {
    if (name.empty()) return "0";
    std::string out;
    out.reserve(name.size());
    for (char c : name) {
        if (c == '\r' || c == '\n') continue;
        out.push_back(c);
    }
    return out.empty() ? "0" : out;
}

static void writeDxfLwPolyline(
    std::ostream& ent,
    const std::string& layer,
    int16_t color,
    bool closed,
    const std::vector<std::pair<double, double>>& pts
) {
    if (pts.size() < 2) return;
    ent << "0\nLWPOLYLINE\n8\n" << layer << "\n";
    if (color > 0 && color < 256) ent << "62\n" << color << "\n";
    ent << "100\nAcDbEntity\n100\nAcDbPolyline\n";
    ent << "90\n" << pts.size() << "\n70\n" << (closed ? 1 : 0) << "\n";
    for (const auto& pt : pts) {
        ent << "10\n" << pt.first << "\n20\n" << pt.second << "\n";
    }
}

bool convertAc1015ToAsciiDxf(const std::vector<uint8_t>& buf, const std::string& destPath) {
    if (buf.size() < 0x30 || std::memcmp(buf.data(), "AC1015", 6) != 0) return false;

    uint32_t secCount = u32le(buf.data() + 0x15);
    if (secCount > 32 || 0x19 + secCount * 9 > buf.size()) return false;

    uint32_t classOff = 0, classSz = 0;
    uint32_t mapOff = 0, mapSz = 0;
    for (uint32_t i = 0; i < secCount; ++i) {
        size_t p = 0x19 + i * 9;
        uint8_t rec = buf[p];
        uint32_t seeker = u32le(buf.data() + p + 1);
        uint32_t sz = u32le(buf.data() + p + 5);
        if (rec == 1) { classOff = seeker; classSz = sz; }
        else if (rec == 2) { mapOff = seeker; mapSz = sz; }
    }
    if (mapOff == 0 || mapOff + mapSz > buf.size()) return false;

    // 1. Parse Classes (Section 1)
    std::map<int16_t, std::string> classNames;
    if (classOff > 0 && classOff + 20 < buf.size()) {
        DwgBitReader cbr(buf.data(), buf.size(), classOff + 16);
        uint32_t clen = cbr.RL();
        size_t endBit = std::min(buf.size() * 8, static_cast<size_t>(classOff + 20 + clen) * 8);
        while (cbr.bitPos + 16 < endBit) {
            int16_t cnum = cbr.BS();
            (void)cbr.BS(); // version
            (void)cbr.TV(); // appName
            (void)cbr.TV(); // cppClass
            std::string dxfName = cbr.TV();
            (void)cbr.B();  // wasZombie
            (void)cbr.BS(); // itemClassId
            if (!dxfName.empty()) classNames[cnum] = dxfName;
        }
    }

    // 2. Parse Object Map (Section 2)
    struct ObjRef { uint64_t handle; uint32_t offset; };
    std::vector<ObjRef> objects;
    {
        size_t pos = mapOff;
        size_t end = mapOff + mapSz;
        int64_t handle = 0;
        int64_t offset = 0;
        while (pos + 2 <= end) {
            uint16_t secSize = (static_cast<uint16_t>(buf[pos]) << 8) | buf[pos + 1];
            pos += 2;
            if (secSize <= 2 || pos + secSize > end) break;
            size_t chunkEnd = pos + secSize - 2;
            handle = 0;
            offset = 0;
            while (pos < chunkEnd) {
                uint64_t dh = readDwgMcUnsigned(buf.data(), chunkEnd, pos);
                int64_t doff = readDwgMc(buf.data(), chunkEnd, pos);
                handle += static_cast<int64_t>(dh);
                offset += doff;
                if (offset > 0 && static_cast<size_t>(offset) < buf.size()) {
                    objects.push_back({static_cast<uint64_t>(handle), static_cast<uint32_t>(offset)});
                }
            }
            pos = chunkEnd + 2; // skip 2-byte CRC
        }
    }
    if (objects.empty()) return false;

    // 3. Pass 1: Collect LAYER (51) and BLOCK_HEADER (49) names
    struct LayerInfo { std::string name; int16_t color = 7; };
    std::map<uint64_t, LayerInfo> layers;
    std::map<uint64_t, std::string> blocks;
    for (const auto& obj : objects) {
        size_t pos = obj.offset;
        uint32_t sz = readDwgMs(buf.data(), buf.size(), pos);
        if (sz == 0 || pos + sz > buf.size()) continue;
        DwgBitReader br(buf.data(), pos + sz, pos);
        int16_t type = br.BS();
        if (type == 51) {
            (void)br.RL();
            auto oh = br.H();
            skipDwgEed(br);
            (void)br.BL();
            std::string name = sanitizeDxfLayer(br.TV());
            layers[oh.val] = {name, 7};
        } else if (type == 49) {
            (void)br.RL();
            auto oh = br.H();
            skipDwgEed(br);
            (void)br.BL();
            std::string name = sanitizeDxfLayer(br.TV());
            blocks[oh.val] = name;
        }
    }

    // 4. Pass 2: Stream entities directly to DXF output file (avoids large RAM buffer on heavy .dwg files)
    std::ofstream out(destPath, std::ios::binary | std::ios::trunc);
    if (!out.is_open()) return false;
    out << std::setprecision(12);
    out << "0\nSECTION\n2\nHEADER\n9\n$ACADVER\n1\nAC1015\n0\nENDSEC\n";
    out << "0\nSECTION\n2\nTABLES\n0\nTABLE\n2\nLAYER\n70\n" << layers.size() << "\n";
    for (const auto& kv : layers) {
        out << "0\nLAYER\n2\n" << kv.second.name << "\n70\n0\n62\n" << kv.second.color << "\n6\nCONTINUOUS\n";
    }
    out << "0\nENDTAB\n0\nENDSEC\n";
    out << "0\nSECTION\n2\nENTITIES\n";
    std::ostream& ent = out;
    size_t emittedCount = 0;

    for (const auto& obj : objects) {
        size_t pos = obj.offset;
        uint32_t sz = readDwgMs(buf.data(), buf.size(), pos);
        if (sz == 0 || pos + sz > buf.size()) continue;
        size_t objStartBit = pos * 8;
        DwgBitReader br(buf.data(), pos + sz, pos);
        int16_t type = br.BS();

        std::string classDxf;
        auto cit = classNames.find(type);
        if (cit != classNames.end()) classDxf = cit->second;

        bool isSupported = (type == 1 || type == 15 || type == 16 || type == 10 || type == 11 ||
                            type == 6 || type == 17 || type == 18 || type == 19 || type == 27 ||
                            type == 44 || type == 77 || type == 78 || classDxf == "LWPOLYLINE");
        if (!isSupported) continue;

        DwgCommonEntity ce;
        if (!parseDwgCommonEntity(br, objStartBit, ce)) continue;
        // Skip PaperSpace entities (entMode == 1)
        if (ce.entMode == 1) continue;

        std::string layerName = "0";
        auto lit = layers.find(ce.layerHandle);
        if (lit != layers.end()) layerName = lit->second.name;

        if (type == 78) {
            // HATCH -> emit each boundary path as closed LWPOLYLINE
            (void)br.BD(); // zCoord
            double ex, ey, ez;
            br.BE(ex, ey, ez); // extrusion? Actually 3BD in HATCH:
            // Note: in R2000 HATCH, extrusion is 3BD (already read 3 BDs if BE was 0; let's re-align? Wait: BE vs 3BD!)
            // Actually in R2000 HATCH, extrusion is 3BD:
            // Let's handle cleanly: rewind and read 3BD!
            DwgBitReader hbr(buf.data(), pos + sz, pos);
            (void)hbr.BS();
            DwgCommonEntity dummy;
            parseDwgCommonEntity(hbr, objStartBit, dummy);
            (void)hbr.BD(); // zCoord
            (void)hbr.BD(); (void)hbr.BD(); (void)hbr.BD(); // 3BD extrusion
            (void)hbr.TV(); // pattern name
            (void)hbr.B();  // solidFill
            (void)hbr.B();  // associative
            int32_t numPaths = hbr.BL();
            for (int32_t pi = 0; pi < numPaths && pi < 4096 && hbr.ok(32); ++pi) {
                int32_t pflag = hbr.BL();
                std::vector<std::pair<double, double>> pts;
                if ((pflag & 2) == 0) {
                    int32_t numEdges = hbr.BL();
                    for (int32_t ei = 0; ei < numEdges && ei < 65536 && hbr.ok(8); ++ei) {
                        uint8_t etype = hbr.RC();
                        if (etype == 1) { // Line
                            double x1 = hbr.RD(), y1 = hbr.RD();
                            double x2 = hbr.RD(), y2 = hbr.RD();
                            if (pts.empty()) pts.push_back({x1, y1});
                            pts.push_back({x2, y2});
                        } else if (etype == 2) { // Circular Arc
                            double cx = hbr.RD(), cy = hbr.RD();
                            double rad = hbr.BD();
                            double sa = hbr.BD(), ea = hbr.BD();
                            uint8_t ccw = hbr.B();
                            int steps = 12;
                            double sweep = ccw ? (ea - sa) : (sa - ea);
                            if (sweep <= 0) sweep += 2.0 * 3.14159265358979323846;
                            for (int s = 0; s <= steps; ++s) {
                                double a = ccw ? (sa + sweep * s / steps) : (sa - sweep * s / steps);
                                pts.push_back({cx + rad * std::cos(a), cy + rad * std::sin(a)});
                            }
                        } else if (etype == 3) { // Elliptic Arc
                            double cx = hbr.RD(), cy = hbr.RD();
                            (void)hbr.RD(); (void)hbr.RD(); // major axis
                            (void)hbr.BD(); (void)hbr.BD(); (void)hbr.BD();
                            (void)hbr.B();
                            pts.push_back({cx, cy});
                        } else if (etype == 4) { // Spline
                            (void)hbr.BL(); (void)hbr.B(); (void)hbr.B();
                            int32_t nk = hbr.BL(), nc = hbr.BL();
                            for (int32_t k = 0; k < nk && k < 65536; ++k) (void)hbr.BD();
                            for (int32_t c = 0; c < nc && c < 65536; ++c) {
                                double px = hbr.RD(), py = hbr.RD();
                                pts.push_back({px, py});
                            }
                        } else {
                            break;
                        }
                    }
                } else {
                    uint8_t hasBulge = hbr.B();
                    uint8_t closed = hbr.B();
                    int32_t nv = hbr.BL();
                    (void)closed;
                    for (int32_t vi = 0; vi < nv && vi < 65536 && hbr.ok(128); ++vi) {
                        double px = hbr.RD(), py = hbr.RD();
                        if (hasBulge) (void)hbr.BD();
                        pts.push_back({px, py});
                    }
                }
                (void)hbr.BL(); // numBoundaryObjHandles
                if (pts.size() >= 3) {
                    writeDxfLwPolyline(ent, layerName, ce.color, true, pts);
                    emittedCount++;
                }
            }
        } else if (type == 77 || classDxf == "LWPOLYLINE") {
            int16_t flag = br.BS();
            if (flag & 4) (void)br.BD(); // constWidth
            double elev = (flag & 8) ? br.BD() : 0.0;
            (void)elev;
            if (flag & 2) (void)br.BD(); // thickness
            if (flag & 1) { (void)br.BD(); (void)br.BD(); (void)br.BD(); } // normal
            int32_t np = br.BL();
            int32_t nb = (flag & 16) ? br.BL() : 0;
            int32_t nw = (flag & 32) ? br.BL() : 0;
            if (np > 0 && np <= 1000000) {
                std::vector<std::pair<double, double>> pts;
                pts.reserve(static_cast<size_t>(np));
                double px = br.RD(), py = br.RD();
                pts.push_back({px, py});
                for (int32_t i = 1; i < np && br.ok(4); ++i) {
                    px = br.DD(px);
                    py = br.DD(py);
                    pts.push_back({px, py});
                }
                for (int32_t i = 0; i < nb && i < 1000000; ++i) (void)br.BD();
                for (int32_t i = 0; i < nw && i < 1000000; ++i) { (void)br.BD(); (void)br.BD(); }
                writeDxfLwPolyline(ent, layerName, ce.color, (flag & 512) != 0, pts);
                emittedCount++;
            }
        } else if (type == 19) { // LINE
            uint8_t zZero = br.B();
            double x1 = br.RD();
            double x2 = br.DD(x1);
            double y1 = br.RD();
            double y2 = br.DD(y1);
            double z1 = zZero ? 0.0 : br.RD();
            double z2 = zZero ? 0.0 : br.DD(z1);
            ent << "0\nLINE\n8\n" << layerName << "\n";
            if (ce.color > 0 && ce.color < 256) ent << "62\n" << ce.color << "\n";
            ent << "10\n" << x1 << "\n20\n" << y1 << "\n30\n" << z1
                << "\n11\n" << x2 << "\n21\n" << y2 << "\n31\n" << z2 << "\n";
            emittedCount++;
        } else if (type == 18) { // CIRCLE
            double cx = br.BD(), cy = br.BD(), cz = br.BD();
            double r = br.BD();
            ent << "0\nCIRCLE\n8\n" << layerName << "\n";
            if (ce.color > 0 && ce.color < 256) ent << "62\n" << ce.color << "\n";
            ent << "10\n" << cx << "\n20\n" << cy << "\n30\n" << cz << "\n40\n" << r << "\n";
            emittedCount++;
        } else if (type == 17) { // ARC
            double cx = br.BD(), cy = br.BD(), cz = br.BD();
            double r = br.BD();
            (void)br.BT();
            double ex, ey, ez; br.BE(ex, ey, ez);
            double sa = br.BD() * 180.0 / 3.14159265358979323846;
            double ea = br.BD() * 180.0 / 3.14159265358979323846;
            ent << "0\nARC\n8\n" << layerName << "\n";
            if (ce.color > 0 && ce.color < 256) ent << "62\n" << ce.color << "\n";
            ent << "10\n" << cx << "\n20\n" << cy << "\n30\n" << cz
                << "\n40\n" << r << "\n50\n" << sa << "\n51\n" << ea << "\n";
            emittedCount++;
        } else if (type == 27) { // POINT
            double px = br.BD(), py = br.BD(), pz = br.BD();
            ent << "0\nPOINT\n8\n" << layerName << "\n";
            ent << "10\n" << px << "\n20\n" << py << "\n30\n" << pz << "\n";
            emittedCount++;
        } else if (type == 1) { // TEXT
            uint8_t dflags = br.RC();
            double elev = (dflags & 1) ? 0.0 : br.RD();
            double ix = br.RD(), iy = br.RD();
            if ((dflags & 2) == 0) { (void)br.DD(ix); (void)br.DD(iy); }
            if ((dflags & 4) == 0) { (void)br.BD(); (void)br.BD(); (void)br.BD(); }
            if ((dflags & 8) == 0) (void)br.BD();
            if ((dflags & 16) == 0) (void)br.BD();
            double rot = (dflags & 32) ? 0.0 : br.BD();
            double ht = br.RD();
            if ((dflags & 64) == 0) (void)br.BD();
            std::string txt = br.TV();
            if (!txt.empty()) {
                ent << "0\nTEXT\n8\n" << layerName << "\n";
                ent << "10\n" << ix << "\n20\n" << iy << "\n30\n" << elev
                    << "\n40\n" << ht << "\n50\n" << (rot * 180.0 / 3.14159265358979323846)
                    << "\n1\n" << sanitizeDxfLayer(txt) << "\n";
                emittedCount++;
            }
        } else if (type == 44) { // MTEXT
            double ix = br.BD(), iy = br.BD(), iz = br.BD();
            (void)br.BD(); (void)br.BD(); (void)br.BD(); // extrusion
            (void)br.BD(); (void)br.BD(); (void)br.BD(); // xAxisDir
            double rw = br.BD();
            double th = br.BD();
            (void)br.BS(); (void)br.BS(); (void)br.BD(); (void)br.BD();
            std::string txt = br.TV();
            if (!txt.empty()) {
                ent << "0\nMTEXT\n8\n" << layerName << "\n";
                ent << "10\n" << ix << "\n20\n" << iy << "\n30\n" << iz
                    << "\n40\n" << th << "\n41\n" << rw << "\n1\n" << sanitizeDxfLayer(txt) << "\n";
                emittedCount++;
            }
        } else if (type == 15) { // POLYLINE_2D
            int16_t flags = br.BS();
            (void)br.BS(); (void)br.BD(); (void)br.BD(); (void)br.BD(); (void)br.BT();
            ent << "0\nPOLYLINE\n8\n" << layerName << "\n66\n1\n70\n" << (flags & 1) << "\n";
            emittedCount++;
        } else if (type == 16) { // POLYLINE_3D
            (void)br.RC();
            uint8_t flags = br.RC();
            ent << "0\nPOLYLINE\n8\n" << layerName << "\n66\n1\n70\n" << (8 | (flags & 1)) << "\n";
            emittedCount++;
        } else if (type == 10) { // VERTEX_2D
            (void)br.RC();
            double vx = br.BD(), vy = br.BD(), vz = br.BD();
            ent << "0\nVERTEX\n8\n" << layerName << "\n10\n" << vx << "\n20\n" << vy << "\n30\n" << vz << "\n";
        } else if (type == 11) { // VERTEX_3D
            (void)br.RC();
            double vx = br.BD(), vy = br.BD(), vz = br.BD();
            ent << "0\nVERTEX\n8\n" << layerName << "\n10\n" << vx << "\n20\n" << vy << "\n30\n" << vz << "\n";
        } else if (type == 6) { // SEQEND
            ent << "0\nSEQEND\n8\n" << layerName << "\n";
        }
    }

    if (emittedCount == 0) {
        out.close();
        std::remove(destPath.c_str());
        LOGW("AC1015 decoded 0 entities");
        return false;
    }

    out << "0\nENDSEC\n0\nEOF\n";
    out.flush();
    out.close();

    LOGI("Converted DWG AC1015 -> ASCII DXF (%zu entities, %zu layers): %s",
         emittedCount, layers.size(), destPath.c_str());
    return true;
}

// ---------------------------------------------------------------------------------------------
// Clean-room DWG R2007 (AC1021) decoder -> ASCII DXF
// ---------------------------------------------------------------------------------------------

static std::vector<uint8_t> rsDeinterleave2007(const uint8_t* src, size_t srcLen, size_t factor, size_t blockSize) {
    std::vector<uint8_t> out(factor * blockSize, 0);
    for (size_t j = 0; j < factor; ++j) {
        for (size_t i = 0; i < blockSize; ++i) {
            size_t idx = i * factor + j;
            if (idx < srcLen) {
                out[j * blockSize + i] = src[idx];
            }
        }
    }
    return out;
}

static void copyR2007LiteralChunk(uint8_t* dst, const uint8_t* src, uint32_t length) {
    while (length >= 32) {
        std::memcpy(dst + 0,  src + 24, 8);
        std::memcpy(dst + 8,  src + 16, 8);
        std::memcpy(dst + 16, src + 8,  8);
        std::memcpy(dst + 24, src + 0,  8);
        src += 32;
        dst += 32;
        length -= 32;
    }
    auto c1 = [](uint8_t* d, const uint8_t* s) { d[0] = s[0]; };
    auto c2 = [](uint8_t* d, const uint8_t* s) { d[0] = s[1]; d[1] = s[0]; };
    auto c3 = [](uint8_t* d, const uint8_t* s) { d[0] = s[2]; d[1] = s[1]; d[2] = s[0]; };
    auto c4 = [](uint8_t* d, const uint8_t* s) { std::memcpy(d, s, 4); };
    auto c8 = [](uint8_t* d, const uint8_t* s) { std::memcpy(d, s, 8); };
    auto c16 = [](uint8_t* d, const uint8_t* s) { std::memcpy(d, s + 8, 8); std::memcpy(d + 8, s, 8); };

    switch (length) {
        case 0: break;
        case 1: c1(dst, src); break;
        case 2: c2(dst, src); break;
        case 3: c3(dst, src); break;
        case 4: c4(dst, src); break;
        case 5: c1(dst, src + 4); c4(dst + 1, src); break;
        case 6: c1(dst, src + 5); c4(dst + 1, src + 1); c1(dst + 5, src); break;
        case 7: c2(dst, src + 5); c4(dst + 2, src + 1); c1(dst + 6, src); break;
        case 8: c8(dst, src); break;
        case 9: c1(dst, src + 8); c8(dst + 1, src); break;
        case 10: c1(dst, src + 9); c8(dst + 1, src + 1); c1(dst + 9, src); break;
        case 11: c2(dst, src + 9); c8(dst + 2, src + 1); c1(dst + 10, src); break;
        case 12: c4(dst, src + 8); c8(dst + 4, src); break;
        case 13: c1(dst, src + 12); c4(dst + 1, src + 8); c8(dst + 5, src); break;
        case 14: c1(dst, src + 13); c4(dst + 1, src + 9); c8(dst + 5, src + 1); c1(dst + 13, src); break;
        case 15: c2(dst, src + 13); c4(dst + 2, src + 9); c8(dst + 6, src + 1); c1(dst + 14, src); break;
        case 16: c16(dst, src); break;
        case 17: c8(dst, src + 9); c1(dst + 8, src + 8); c8(dst + 9, src); break;
        case 18: c1(dst, src + 17); c16(dst + 1, src + 1); c1(dst + 17, src); break;
        case 19: c3(dst, src + 16); c16(dst + 3, src); break;
        case 20: c4(dst, src + 16); c16(dst + 4, src); break;
        case 21: c1(dst, src + 20); c4(dst + 1, src + 16); c16(dst + 5, src); break;
        case 22: c2(dst, src + 20); c4(dst + 2, src + 16); c16(dst + 6, src); break;
        case 23: c3(dst, src + 20); c4(dst + 3, src + 16); c16(dst + 7, src); break;
        case 24: c8(dst, src + 16); c16(dst + 8, src); break;
        case 25: c8(dst, src + 17); c1(dst + 8, src + 16); c16(dst + 9, src); break;
        case 26: c1(dst, src + 25); c8(dst + 1, src + 17); c1(dst + 9, src + 16); c16(dst + 10, src); break;
        case 27: c2(dst, src + 25); c8(dst + 2, src + 17); c1(dst + 10, src + 16); c16(dst + 11, src); break;
        case 28: c4(dst, src + 24); c8(dst + 4, src + 16); c16(dst + 12, src); break;
        case 29: c1(dst, src + 28); c4(dst + 1, src + 24); c8(dst + 5, src + 16); c16(dst + 13, src); break;
        case 30: c2(dst, src + 28); c4(dst + 2, src + 24); c8(dst + 6, src + 16); c16(dst + 14, src); break;
        case 31: c1(dst, src + 30); c4(dst + 1, src + 26); c8(dst + 5, src + 18); c16(dst + 13, src + 2); c2(dst + 29, src); break;
    }
}

static bool decompressR2007(const uint8_t* src, size_t srcLen, size_t dstSize, std::vector<uint8_t>& dst) {
    dst.assign(dstSize, 0);
    if (srcLen == 0 || dstSize == 0) return false;
    size_t sp = 0;
    size_t dp = 0;
    uint32_t prevLlen = 0;

    uint8_t op = src[sp++];
    if ((op & 0xF0u) == 0x20u) {
        if (sp + 3 > srcLen) return false;
        sp += 2;
        uint32_t l = src[sp++] & 0x07u;
        if (sp + l > srcLen || dp + l > dstSize) return false;
        copyR2007LiteralChunk(dst.data() + dp, src + sp, l);
        sp += l;
        dp += l;
        prevLlen = l;
    } else {
        sp = 0;
        prevLlen = 0;
    }

    while (dp < dstSize && sp < srcLen) {
        op = src[sp++];
        if ((op & 0xF0u) == 0x00u && prevLlen == 0) {
            uint32_t l = (op & 0x0Fu) + 8u;
            if (l == 0x17u) {
                if (sp >= srcLen) return false;
                uint32_t n = src[sp++];
                l += n;
                if (n == 0xFFu) {
                    while (true) {
                        if (sp + 2 > srcLen) return false;
                        uint32_t n2 = static_cast<uint32_t>(src[sp]) | (static_cast<uint32_t>(src[sp + 1]) << 8);
                        sp += 2;
                        l += n2;
                        if (n2 != 0xFFFFu) break;
                    }
                }
            }
            if (sp + l > srcLen || dp + l > dstSize) return false;
            copyR2007LiteralChunk(dst.data() + dp, src + sp, l);
            sp += l;
            dp += l;
            prevLlen = l;
        } else {
            uint32_t clen = 0;
            uint32_t coff = 0;
            uint32_t llen = 0;
            if (((op & 0xF0u) == 0x00u && prevLlen != 0) || ((op & 0xF0u) == 0xF0u && prevLlen == 0)) {
                if (sp + 2 > srcLen) return false;
                uint8_t b1 = src[sp++];
                uint8_t b2 = src[sp++];
                clen = (op & 0x0Fu) + 19u + ((b2 & 0x80u) >> 3);
                coff = (static_cast<uint32_t>(b1) | (static_cast<uint32_t>(b2 & 0x78u) << 5)) + 1u;
                llen = b2 & 0x07u;
            } else if ((op & 0xF0u) == 0x10u) {
                if (sp + 2 > srcLen) return false;
                uint8_t b1 = src[sp++];
                uint8_t b2 = src[sp++];
                clen = (op & 0x0Fu) + 3u;
                coff = (static_cast<uint32_t>(b1) | (static_cast<uint32_t>(b2 & 0xF8u) << 5)) + 1u;
                llen = b2 & 0x07u;
            } else if ((op & 0xF8u) == 0x20u) {
                if (sp + 3 > srcLen) return false;
                uint8_t b1 = src[sp++];
                uint8_t b2 = src[sp++];
                uint8_t b3 = src[sp++];
                clen = (op & 0x07u) | (b3 & 0xF8u);
                coff = static_cast<uint32_t>(b1) | (static_cast<uint32_t>(b2) << 8);
                llen = b3 & 0x07u;
            } else if ((op & 0xF8u) == 0x28u) {
                if (sp + 4 > srcLen) return false;
                uint8_t b1 = src[sp++];
                uint8_t b2 = src[sp++];
                uint8_t b3 = src[sp++];
                uint8_t b4 = src[sp++];
                clen = ((op & 0x07u) | (static_cast<uint32_t>(b3) << 3) | (static_cast<uint32_t>(b4 & 0xF8u) << 8)) + 0x100u;
                coff = (static_cast<uint32_t>(b1) | (static_cast<uint32_t>(b2) << 8)) + 1u;
                llen = b4 & 0x07u;
            } else {
                if (sp + 1 > srcLen) return false;
                uint8_t b1 = src[sp++];
                clen = op >> 4;
                coff = ((op & 0x0Fu) | (static_cast<uint32_t>(b1 & 0xF8u) << 1)) + 1u;
                llen = b1 & 0x07u;
            }
            if (coff == 0 || coff > dp || dp + clen + llen > dstSize || sp + llen > srcLen) return false;
            for (uint32_t i = 0; i < clen; ++i) {
                dst[dp + i] = dst[dp - coff + i];
            }
            dp += clen;
            if (llen > 0) {
                copyR2007LiteralChunk(dst.data() + dp, src + sp, llen);
                sp += llen;
                dp += llen;
            }
            prevLlen = llen;
        }
    }
    return dp == dstSize;
}

static inline uint64_t u64le(const uint8_t* p) {
    return static_cast<uint64_t>(u32le(p)) | (static_cast<uint64_t>(u32le(p + 4)) << 32);
}

static std::string utf16LeToUtf8(const uint8_t* p, size_t charCount) {
    std::string out;
    out.reserve(charCount);
    for (size_t i = 0; i < charCount; ++i) {
        uint16_t ch = u16le(p + i * 2);
        if (ch == 0) break;
        if (ch < 0x80u) {
            out.push_back(static_cast<char>(ch));
        } else if (ch < 0x800u) {
            out.push_back(static_cast<char>(0xC0u | (ch >> 6)));
            out.push_back(static_cast<char>(0x80u | (ch & 0x3Fu)));
        } else {
            out.push_back(static_cast<char>(0xE0u | (ch >> 12)));
            out.push_back(static_cast<char>(0x80u | ((ch >> 6) & 0x3Fu)));
            out.push_back(static_cast<char>(0x80u | (ch & 0x3Fu)));
        }
    }
    return out;
}

static std::string readR2007Tu(DwgBitReader& sbr) {
    int16_t len = sbr.BS();
    if (len <= 0 || !sbr.ok(static_cast<size_t>(len) * 16)) return "";
    std::vector<uint8_t> tmp(static_cast<size_t>(len) * 2);
    for (int16_t i = 0; i < len * 2; ++i) tmp[i] = sbr.RC();
    return utf16LeToUtf8(tmp.data(), static_cast<size_t>(len));
}

static bool initR2007StringStream(const uint8_t* data, size_t byteSize, size_t objStartBit, uint32_t objBitsize, DwgBitReader& outStrBr) {
    size_t endBit = objStartBit + objBitsize;
    if (endBit == 0 || endBit > byteSize * 8) return false;
    DwgBitReader flagBr(data, byteSize, 0);
    flagBr.bitPos = endBit - 1;
    if (flagBr.B() == 0) return false;
    if (endBit < 17) return false;
    flagBr.bitPos = endBit - 17;
    uint8_t b0 = flagBr.RC();
    uint8_t b1 = flagBr.RC();
    size_t strBits = static_cast<size_t>(b0) | (static_cast<size_t>(b1 & 0x7Fu) << 8);
    if ((b1 & 0x80u) != 0 && endBit >= 33) {
        flagBr.bitPos = endBit - 33;
        uint8_t b2 = flagBr.RC();
        uint8_t b3 = flagBr.RC();
        strBits |= (static_cast<size_t>(b2) | (static_cast<size_t>(b3 & 0x7Fu) << 8)) << 15;
    }
    size_t headerBits = ((b1 & 0x80u) != 0) ? 33u : 17u;
    if (endBit < headerBits + strBits) return false;
    outStrBr = DwgBitReader(data, byteSize, 0);
    outStrBr.bitPos = endBit - headerBits - strBits;
    return true;
}

static bool parseAc1021CommonEntity(DwgBitReader& br, size_t objStartBit, DwgCommonEntity& out) {
    out.bitsize = br.RL();
    out.handle = br.H();
    skipDwgEed(br);
    if (br.B()) {
        uint32_t gsz = br.RL();
        if (gsz > 16u * 1024u * 1024u || !br.ok(static_cast<size_t>(gsz) * 8)) return false;
        br.bitPos += static_cast<size_t>(gsz) * 8;
    }
    out.entMode = br.BB();
    out.numReactors = br.BL();
    uint8_t xdicMissing = br.B();
    int16_t col = br.BS();
    out.color = col & 0xFF;
    if ((col & 0x8000) != 0) (void)br.BL();
    if ((col & 0x2000) != 0) (void)br.BL();
    (void)br.BD(); // ltypeScale
    (void)br.BB(); // ltypeFlags
    (void)br.BB(); // plotstyleFlags
    (void)br.BB(); // materialFlags
    (void)br.RC(); // shadowFlags
    out.invisible = br.BS();
    (void)br.RC(); // lineweight

    size_t hBit = objStartBit + out.bitsize;
    if (hBit < br.byteSize * 8) {
        DwgBitReader hbr(br.data, br.byteSize, 0);
        hbr.bitPos = hBit;
        if (out.entMode == 0) {
            DwgBitReader::Handle own = hbr.H();
            out.ownerHandle = resolveDwgHandle(out.handle.val, own);
        }
        for (int32_t i = 0; i < out.numReactors && i < 1024; ++i) (void)hbr.H();
        if (xdicMissing == 0) (void)hbr.H();
        if ((col & 0x4000) != 0) (void)hbr.H();
        DwgBitReader::Handle lh = hbr.H();
        out.layerHandle = resolveDwgHandle(out.handle.val, lh);
    }
    return true;
}

bool convertAc1021ToAsciiDxf(const std::vector<uint8_t>& buf, const std::string& destPath) {
    if (buf.size() < 0x480 || std::memcmp(buf.data(), "AC1021", 6) != 0) return false;

    // 1. Deinterleave & decompress 272-byte R2007 File Header at 0x80
    std::vector<uint8_t> hdrRs = rsDeinterleave2007(buf.data() + 0x80, buf.size() - 0x80, 3, 239);
    int64_t comprLen = static_cast<int64_t>(u64le(hdrRs.data() + 0x18));
    if (comprLen <= 0 || 0x20 + static_cast<size_t>(comprLen) > hdrRs.size()) return false;
    std::vector<uint8_t> fh;
    if (!decompressR2007(hdrRs.data() + 0x20, static_cast<size_t>(comprLen), 0x110, fh)) {
        LOGW("AC1021: failed to decompress file header");
        return false;
    }

    uint64_t pagesMapCorrFactor = u64le(fh.data() + 0x18);
    uint64_t pagesMapOffset     = u64le(fh.data() + 0x38);
    uint64_t pagesMapSizeComp   = u64le(fh.data() + 0x50);
    uint64_t pagesMapSizeUncomp = u64le(fh.data() + 0x58);
    uint64_t sectionsMapSizeComp   = u64le(fh.data() + 0xB0);
    uint64_t sectionsMapId         = u64le(fh.data() + 0xC0);
    uint64_t sectionsMapSizeUncomp = u64le(fh.data() + 0xC8);
    uint64_t sectionsMapCorrFactor = u64le(fh.data() + 0xD8);

    // 2. Decompress Pages Map
    size_t pmFileOff = 0x480 + static_cast<size_t>(pagesMapOffset);
    if (pmFileOff >= buf.size() || pagesMapSizeUncomp == 0 || pagesMapSizeUncomp > 4u * 1024u * 1024u) return false;
    size_t pmFactor = static_cast<size_t>((pagesMapSizeComp * pagesMapCorrFactor + 238) / 239);
    if (pmFactor == 0) pmFactor = 1;
    std::vector<uint8_t> pmRs = rsDeinterleave2007(buf.data() + pmFileOff, buf.size() - pmFileOff, pmFactor, 239);
    std::vector<uint8_t> pmData;
    if (pagesMapSizeComp == pagesMapSizeUncomp) {
        pmData.assign(pmRs.begin(), pmRs.begin() + static_cast<size_t>(pagesMapSizeUncomp));
    } else if (!decompressR2007(pmRs.data(), static_cast<size_t>(pagesMapSizeComp), static_cast<size_t>(pagesMapSizeUncomp), pmData)) {
        LOGW("AC1021: failed to decompress pages map");
        return false;
    }

    std::map<int64_t, std::pair<uint64_t, uint64_t>> pages;
    uint64_t curPageOff = 0x480;
    for (size_t i = 0; i + 16 <= pmData.size(); i += 16) {
        int64_t pSize = static_cast<int64_t>(u64le(pmData.data() + i));
        int64_t pId   = static_cast<int64_t>(u64le(pmData.data() + i + 8));
        if (pSize > 0) {
            pages[pId] = {curPageOff, static_cast<uint64_t>(pSize)};
            curPageOff += static_cast<uint64_t>(pSize);
        }
    }

    // 3. Decompress Sections Map
    auto smIt = pages.find(static_cast<int64_t>(sectionsMapId));
    if (smIt == pages.end() || smIt->second.first >= buf.size()) return false;
    size_t smFileOff = static_cast<size_t>(smIt->second.first);
    size_t smFactor = static_cast<size_t>((sectionsMapSizeComp * sectionsMapCorrFactor + 238) / 239);
    if (smFactor == 0) smFactor = 1;
    std::vector<uint8_t> smRs = rsDeinterleave2007(buf.data() + smFileOff, buf.size() - smFileOff, smFactor, 239);
    std::vector<uint8_t> smData;
    if (sectionsMapSizeComp == sectionsMapSizeUncomp) {
        smData.assign(smRs.begin(), smRs.begin() + static_cast<size_t>(sectionsMapSizeUncomp));
    } else if (!decompressR2007(smRs.data(), static_cast<size_t>(sectionsMapSizeComp), static_cast<size_t>(sectionsMapSizeUncomp), smData)) {
        LOGW("AC1021: failed to decompress sections map");
        return false;
    }

    struct SecPageInfo { uint64_t secOff, pageId, uncompSz, compSz; };
    struct SecInfo { uint64_t dataSize; std::vector<SecPageInfo> secPages; };
    std::map<std::string, SecInfo> sections;
    for (size_t pos = 0; pos + 64 <= smData.size();) {
        uint64_t dataSize = u64le(smData.data() + pos);
        uint64_t nameLen  = u64le(smData.data() + pos + 32);
        uint64_t numPages = u64le(smData.data() + pos + 56);
        pos += 64;
        if (pos + nameLen > smData.size()) break;
        std::string name = utf16LeToUtf8(smData.data() + pos, static_cast<size_t>(nameLen / 2));
        pos += static_cast<size_t>(nameLen);
        SecInfo si;
        si.dataSize = dataSize;
        for (uint64_t p = 0; p < numPages && pos + 56 <= smData.size(); ++p) {
            SecPageInfo spi;
            spi.secOff   = u64le(smData.data() + pos);
            spi.pageId   = u64le(smData.data() + pos + 16);
            spi.uncompSz = u64le(smData.data() + pos + 24);
            spi.compSz   = u64le(smData.data() + pos + 32);
            si.secPages.push_back(spi);
            pos += 56;
        }
        if (!name.empty()) sections[name] = std::move(si);
    }

    auto readSection = [&](const char* secName, std::vector<uint8_t>& out) -> bool {
        auto it = sections.find(secName);
        if (it == sections.end()) return false;
        const SecInfo& si = it->second;
        if (si.dataSize == 0 || si.dataSize > 192ULL * 1024ULL * 1024ULL) return false;
        out.assign(static_cast<size_t>(si.dataSize), 0);
        for (const auto& spi : si.secPages) {
            auto pit = pages.find(static_cast<int64_t>(spi.pageId));
            if (pit == pages.end()) continue;
            size_t diskOff = static_cast<size_t>(pit->second.first);
            size_t diskSz  = static_cast<size_t>(pit->second.second);
            if (diskOff >= buf.size()) continue;
            size_t factor = diskSz / 255u;
            if (factor == 0) factor = (static_cast<size_t>(spi.compSz) + 250u) / 251u;
            std::vector<uint8_t> rs = rsDeinterleave2007(buf.data() + diskOff, buf.size() - diskOff, factor, 251);
            std::vector<uint8_t> pageBuf;
            const uint8_t* srcPtr = rs.data();
            if (spi.compSz < spi.uncompSz) {
                if (!decompressR2007(rs.data(), static_cast<size_t>(spi.compSz), static_cast<size_t>(spi.uncompSz), pageBuf)) {
                    continue;
                }
                srcPtr = pageBuf.data();
            }
            size_t dstOff = static_cast<size_t>(spi.secOff);
            if (dstOff < out.size()) {
                size_t copyLen = std::min<size_t>(static_cast<size_t>(spi.uncompSz), out.size() - dstOff);
                std::memcpy(out.data() + dstOff, srcPtr, copyLen);
            }
        }
        return true;
    };

    std::vector<uint8_t> handlesBuf, objsBuf;
    if (!readSection("AcDb:Handles", handlesBuf) || !readSection("AcDb:AcDbObjects", objsBuf)) {
        LOGW("AC1021: missing AcDb:Handles or AcDb:AcDbObjects");
        return false;
    }

    // 4. Parse AcDb:Handles
    struct ObjRef { uint64_t handle; uint32_t offset; };
    std::vector<ObjRef> objects;
    {
        size_t pos = 0;
        while (pos + 2 <= handlesBuf.size()) {
            uint16_t secSize = (static_cast<uint16_t>(handlesBuf[pos]) << 8) | handlesBuf[pos + 1];
            pos += 2;
            if (secSize <= 2 || pos + secSize > handlesBuf.size()) break;
            size_t chunkEnd = pos + secSize - 2;
            int64_t handle = 0;
            int64_t offset = 0;
            while (pos < chunkEnd) {
                uint64_t dh = readDwgMcUnsigned(handlesBuf.data(), chunkEnd, pos);
                int64_t doff = readDwgMc(handlesBuf.data(), chunkEnd, pos);
                handle += static_cast<int64_t>(dh);
                offset += doff;
                if (offset >= 0 && static_cast<size_t>(offset) < objsBuf.size()) {
                    objects.push_back({static_cast<uint64_t>(handle), static_cast<uint32_t>(offset)});
                }
            }
            pos = chunkEnd + 2;
        }
    }
    if (objects.empty()) return false;

    // 5. Pass 1: Collect LAYER (51) names from string stream
    std::map<uint64_t, std::string> layers;
    for (const auto& obj : objects) {
        size_t pos = obj.offset;
        uint32_t sz = readDwgMs(objsBuf.data(), objsBuf.size(), pos);
        if (sz == 0 || pos + sz > objsBuf.size()) continue;
        size_t objStartBit = pos * 8;
        DwgBitReader br(objsBuf.data(), pos + sz, pos);
        int16_t type = br.BS();
        if (type == 51) {
            uint32_t bitsize = br.RL();
            auto oh = br.H();
            DwgBitReader sbr(objsBuf.data(), pos + sz, pos);
            if (initR2007StringStream(objsBuf.data(), pos + sz, objStartBit, bitsize, sbr)) {
                std::string lname = sanitizeDxfLayer(readR2007Tu(sbr));
                if (!lname.empty()) layers[oh.val] = lname;
            }
        }
    }

    // 6. Pass 2: Stream decoded entities directly to ASCII DXF output file
    std::ofstream out(destPath, std::ios::binary | std::ios::trunc);
    if (!out.is_open()) return false;
    out << std::setprecision(12);
    out << "0\nSECTION\n2\nHEADER\n9\n$ACADVER\n1\nAC1021\n9\n$DWGCODEPAGE\n3\nUTF-8\n0\nENDSEC\n";
    out << "0\nSECTION\n2\nENTITIES\n";
    std::ostream& ent = out;
    size_t emittedCount = 0;

    struct Poly2dGroup {
        std::string layer = "0";
        int16_t color = 256;
        bool closed = false;
        bool hasParent = false;
        std::vector<std::pair<double, double>> pts;
    };
    std::map<uint64_t, Poly2dGroup> poly2dGroups;

    for (const auto& obj : objects) {
        size_t pos = obj.offset;
        uint32_t sz = readDwgMs(objsBuf.data(), objsBuf.size(), pos);
        if (sz == 0 || pos + sz > objsBuf.size()) continue;
        size_t objStartBit = pos * 8;
        DwgBitReader br(objsBuf.data(), pos + sz, pos);
        int16_t type = br.BS();

        bool isSupported = (type == 1 || type == 10 || type == 15 || type == 17 ||
                            type == 18 || type == 19 || type == 27 || type == 44 || type == 77);
        if (!isSupported) continue;

        DwgCommonEntity ce;
        if (!parseAc1021CommonEntity(br, objStartBit, ce)) continue;
        // Skip PaperSpace and uninserted Block definition entities (keep ModelSpace entMode == 2,
        // and allow VERTEX_2D whose ownerHandle is checked against ModelSpace POLYLINE_2D parents).
        if (type != 10 && ce.entMode != 2) continue;

        std::string layerName = "0";
        auto lit = layers.find(ce.layerHandle);
        if (lit != layers.end()) layerName = lit->second;

        if (type == 77) { // LWPOLYLINE
            int16_t flag = br.BS();
            if (flag & 4) (void)br.BD();
            if (flag & 8) (void)br.BD();
            if (flag & 2) (void)br.BD();
            if (flag & 1) { (void)br.BD(); (void)br.BD(); (void)br.BD(); }
            int32_t np = br.BL();
            if (np < 2 || np > 200000) continue;
            int32_t nb = (flag & 16) ? br.BL() : 0;
            int32_t nv = (flag & 1024) ? br.BL() : 0;
            int32_t nw = (flag & 32) ? br.BL() : 0;
            (void)nb; (void)nv; (void)nw;
            if (!br.ok(128)) continue;
            double x = br.RD(), y = br.RD();
            std::vector<std::pair<double, double>> pts;
            pts.reserve(static_cast<size_t>(np));
            pts.push_back({x, y});
            for (int32_t i = 1; i < np && br.ok(4); ++i) {
                x = br.DD(x);
                y = br.DD(y);
                pts.push_back({x, y});
            }
            writeDxfLwPolyline(ent, layerName, ce.color, (flag & 512) != 0, pts);
            emittedCount++;
        } else if (type == 19) { // LINE
            uint8_t zIsZero = br.B();
            double x1 = br.RD();
            double x2 = br.DD(x1);
            double y1 = br.RD();
            double y2 = br.DD(y1);
            if (!zIsZero) {
                (void)br.RD();
                (void)br.DD(0.0);
            }
            ent << "0\nLINE\n8\n" << layerName << "\n";
            if (ce.color > 0 && ce.color < 256) ent << "62\n" << ce.color << "\n";
            ent << "100\nAcDbEntity\n100\nAcDbLine\n";
            ent << "10\n" << x1 << "\n20\n" << y1 << "\n";
            ent << "11\n" << x2 << "\n21\n" << y2 << "\n";
            emittedCount++;
        } else if (type == 27) { // POINT
            double x = br.BD(), y = br.BD(), z = br.BD();
            ent << "0\nPOINT\n8\n" << layerName << "\n";
            if (ce.color > 0 && ce.color < 256) ent << "62\n" << ce.color << "\n";
            ent << "100\nAcDbEntity\n100\nAcDbPoint\n";
            ent << "10\n" << x << "\n20\n" << y << "\n30\n" << z << "\n";
            emittedCount++;
        } else if (type == 18) { // CIRCLE
            double cx = br.BD(), cy = br.BD();
            (void)br.BD();
            double r = br.BD();
            ent << "0\nCIRCLE\n8\n" << layerName << "\n";
            if (ce.color > 0 && ce.color < 256) ent << "62\n" << ce.color << "\n";
            ent << "100\nAcDbEntity\n100\nAcDbCircle\n";
            ent << "10\n" << cx << "\n20\n" << cy << "\n40\n" << r << "\n";
            emittedCount++;
        } else if (type == 17) { // ARC
            double cx = br.BD(), cy = br.BD();
            (void)br.BD();
            double r = br.BD();
            (void)br.BT();
            double ex, ey, ez;
            br.BE(ex, ey, ez);
            double a1 = br.BD() * 180.0 / 3.14159265358979323846;
            double a2 = br.BD() * 180.0 / 3.14159265358979323846;
            ent << "0\nARC\n8\n" << layerName << "\n";
            if (ce.color > 0 && ce.color < 256) ent << "62\n" << ce.color << "\n";
            ent << "100\nAcDbEntity\n100\nAcDbCircle\n";
            ent << "10\n" << cx << "\n20\n" << cy << "\n40\n" << r << "\n";
            ent << "100\nAcDbArc\n50\n" << a1 << "\n51\n" << a2 << "\n";
            emittedCount++;
        } else if (type == 1) { // TEXT
            uint8_t dflags = br.RC();
            double elev = (dflags & 1) ? 0.0 : br.RD();
            (void)elev;
            double ix = br.RD(), iy = br.RD();
            if ((dflags & 2) == 0) { (void)br.DD(ix); (void)br.DD(iy); }
            double ex, ey, ez;
            br.BE(ex, ey, ez);
            (void)br.BT();
            if ((dflags & 4) == 0) (void)br.RD();
            double rot = (dflags & 8) ? 0.0 : br.RD();
            double h = br.RD();
            if ((dflags & 16) == 0) (void)br.RD();
            DwgBitReader sbr(objsBuf.data(), pos + sz, pos);
            std::string txt;
            if (initR2007StringStream(objsBuf.data(), pos + sz, objStartBit, ce.bitsize, sbr)) {
                txt = readR2007Tu(sbr);
            }
            if (!txt.empty()) {
                ent << "0\nTEXT\n8\n" << layerName << "\n";
                if (ce.color > 0 && ce.color < 256) ent << "62\n" << ce.color << "\n";
                ent << "100\nAcDbEntity\n100\nAcDbText\n";
                ent << "10\n" << ix << "\n20\n" << iy << "\n40\n" << h << "\n1\n" << txt << "\n";
                ent << "50\n" << (rot * 180.0 / 3.14159265358979323846) << "\n";
                emittedCount++;
            }
        } else if (type == 44) { // MTEXT
            double ix = br.BD(), iy = br.BD();
            (void)br.BD();
            (void)br.BD(); (void)br.BD(); (void)br.BD();
            double dx = br.BD(), dy = br.BD();
            (void)br.BD();
            (void)br.BD();
            double h = br.BD();
            DwgBitReader sbr(objsBuf.data(), pos + sz, pos);
            std::string txt;
            if (initR2007StringStream(objsBuf.data(), pos + sz, objStartBit, ce.bitsize, sbr)) {
                txt = readR2007Tu(sbr);
            }
            if (!txt.empty()) {
                double ang = std::atan2(dy, dx) * 180.0 / 3.14159265358979323846;
                ent << "0\nTEXT\n8\n" << layerName << "\n";
                if (ce.color > 0 && ce.color < 256) ent << "62\n" << ce.color << "\n";
                ent << "100\nAcDbEntity\n100\nAcDbText\n";
                ent << "10\n" << ix << "\n20\n" << iy << "\n40\n" << h << "\n1\n" << txt << "\n";
                ent << "50\n" << ang << "\n";
                emittedCount++;
            }
        } else if (type == 15) { // POLYLINE_2D
            int16_t flags = br.BS();
            auto& grp = poly2dGroups[ce.handle.val];
            grp.layer = layerName;
            grp.color = ce.color;
            grp.closed = (flags & 1) != 0;
            grp.hasParent = true;
        } else if (type == 10) { // VERTEX_2D
            (void)br.RC(); // flags
            double vx = br.BD(), vy = br.BD();
            (void)br.BD(); // z
            if (ce.ownerHandle != 0) {
                auto& grp = poly2dGroups[ce.ownerHandle];
                if (grp.layer == "0" && layerName != "0") grp.layer = layerName;
                if (grp.color == 256 && ce.color > 0 && ce.color < 256) grp.color = ce.color;
                grp.pts.push_back({vx, vy});
            }
        }
    }

    for (const auto& kv : poly2dGroups) {
        const auto& grp = kv.second;
        if (grp.hasParent && grp.pts.size() >= 2) {
            writeDxfLwPolyline(ent, grp.layer, grp.color, grp.closed, grp.pts);
            emittedCount++;
        }
    }

    if (emittedCount == 0) {
        out.close();
        std::remove(destPath.c_str());
        LOGW("AC1021 decoded 0 entities");
        return false;
    }

    out << "0\nENDSEC\n0\nEOF\n";
    out.flush();
    out.close();
    LOGI("Converted AC1021 DWG locally -> ASCII DXF (%zu entities): %s", emittedCount, destPath.c_str());
    return true;
}

std::string processCadFile(const std::string& srcPath, const std::string& destPath) {
    std::ifstream in(srcPath, std::ios::binary);
    if (!in.is_open()) return "ERROR:OPEN_FAILED";

    in.seekg(0, std::ios::end);
    std::streamoff size = in.tellg();
    in.seekg(0, std::ios::beg);
    if (size <= 0 || size > 256LL * 1024LL * 1024LL) return "ERROR:INVALID_SIZE";

    std::vector<uint8_t> buf(static_cast<size_t>(size));
    if (!in.read(reinterpret_cast<char*>(buf.data()), size)) return "ERROR:READ_FAILED";

    if (convertBinaryDxfToAscii(buf, destPath)) {
        LOGI("Converted Binary DXF -> ASCII DXF: %s", destPath.c_str());
        return "OK:BINARY_DXF_TO_ASCII";
    }

    // If ASCII DXF, copy directly
    if (buf.size() >= 6 && std::string(reinterpret_cast<const char*>(buf.data()), std::min<size_t>(buf.size(), 256)).find("SECTION") != std::string::npos) {
        std::ofstream out(destPath, std::ios::binary | std::ios::trunc);
        if (!out.is_open()) return "ERROR:WRITE_FAILED";
        out.write(reinterpret_cast<const char*>(buf.data()), static_cast<std::streamsize>(buf.size()));
        return "OK:ASCII_DXF_COPIED";
    }

    // Clean-room DWG R2000 (AC1015) decoder -> ASCII DXF
    if (buf.size() >= 6 && std::memcmp(buf.data(), "AC1015", 6) == 0) {
        if (convertAc1015ToAsciiDxf(buf, destPath)) {
            return "OK:DWG_AC1015_TO_ASCII_DXF";
        }
        return "ERROR:DWG_AC1015_DECODE_FAILED";
    }

    // Clean-room DWG R2007 (AC1021) decoder -> ASCII DXF
    if (buf.size() >= 6 && std::memcmp(buf.data(), "AC1021", 6) == 0) {
        if (convertAc1021ToAsciiDxf(buf, destPath)) {
            return "OK:DWG_AC1021_TO_ASCII_DXF";
        }
        return "ERROR:DWG_AC1021_DECODE_FAILED";
    }

    // Newer Binary DWG (AC1018, AC1024+): clean-room MIT/Apache-2.0 notice
    if (buf.size() >= 6 && buf[0] == 'A' && buf[1] == 'C' && buf[2] == '1' && buf[3] == '0') {
        std::string ver(reinterpret_cast<const char*>(buf.data()), 6);
        LOGW("Binary DWG (%s) requires DXF export or cloud conversion (GPL-free OSS module)", ver.c_str());
        return "UNSUPPORTED_BINARY_DWG:" + ver;
    }

    return "ERROR:UNKNOWN_CAD_FORMAT";
}

} // namespace

extern "C" {

JNIEXPORT jstring JNICALL
Java_com_baoverung_app_gis_BvrCadDgnNative_convertDwgToDxfAscii(
    JNIEnv* env, jclass, jstring src, jstring dest, jint
) {
    return env->NewStringUTF(processCadFile(jstringToStd(env, src), jstringToStd(env, dest)).c_str());
}

JNIEXPORT jstring JNICALL
Java_com_baoverung_app_gis_BvrCadDgnNative_convertAnyToBinaryDxfR2004(
    JNIEnv* env, jclass, jstring src, jstring dest, jint, jint, jboolean
) {
    return env->NewStringUTF(processCadFile(jstringToStd(env, src), jstringToStd(env, dest)).c_str());
}

JNIEXPORT jstring JNICALL
Java_com_baoverung_app_gis_BvrCadDgnNative_convertDwgToDxfBinary(
    JNIEnv* env, jclass, jstring src, jstring dest, jint
) {
    return env->NewStringUTF(processCadFile(jstringToStd(env, src), jstringToStd(env, dest)).c_str());
}

} // extern "C"

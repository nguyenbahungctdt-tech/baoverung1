import CFB from 'cfb';
import { inflate } from 'pako';
import type { Geometry, Position } from 'geojson';
import type { GisFeatureCollection, Vn2000LayerMeta } from '../../types/gis';
import { normalizeFeatureCollection } from '../../store/useGisStore';
import {
  convertFeatureCollectionToWgs84,
  isPlausibleVn2000,
  type Vn2000ResolveOptions,
} from '../crs/vn2000Service';
import { cleanCadText, decodeVietnameseBytes } from './vietnameseEncoding';

export interface ParsedDgnResult {
  name: string;
  data: GisFeatureCollection;
  vn2000Meta?: Vn2000LayerMeta;
}

interface RawDgnItem {
  kind: 'point' | 'line' | 'polygon';
  pts: Position[];
  level: number;
  levelName: string;
  elemType: string;
  text?: string;
}

// ---------------------------------------------------------------------------
// Shared Geometry Helpers
// ---------------------------------------------------------------------------

function dedupPoints(pts: Position[]): Position[] {
  if (pts.length <= 1) return pts;
  const out: Position[] = [pts[0]];
  for (let i = 1; i < pts.length; i++) {
    const prev = out[out.length - 1];
    const cur = pts[i];
    if (Math.abs(cur[0] - prev[0]) > 1e-6 || Math.abs(cur[1] - prev[1]) > 1e-6) {
      out.push(cur);
    }
  }
  return out;
}

function closeRing(pts: Position[]): Position[] {
  if (pts.length < 3) return pts;
  const f = pts[0];
  const l = pts[pts.length - 1];
  if (Math.abs(f[0] - l[0]) < 1e-5 && Math.abs(f[1] - l[1]) < 1e-5) {
    const copy = pts.slice();
    copy[copy.length - 1] = [f[0], f[1]];
    return copy;
  }
  return [...pts, [f[0], f[1]]];
}

function sampleEllipsePts(
  cx: number,
  cy: number,
  rx: number,
  ry: number,
  rotRad = 0,
  startRad = 0,
  sweepRad = Math.PI * 2,
  steps = 28
): Position[] {
  const pts: Position[] = [];
  const cosR = Math.cos(rotRad);
  const sinR = Math.sin(rotRad);
  for (let i = 0; i <= steps; i++) {
    const a = startRad + (sweepRad * i) / steps;
    const lx = rx * Math.cos(a);
    const ly = ry * Math.sin(a);
    pts.push([cx + lx * cosR - ly * sinR, cy + lx * sinR + ly * cosR]);
  }
  return pts;
}

function pointInPolygonRing(pt: Position, ring: Position[]): boolean {
  let inside = false;
  const x = pt[0];
  const y = pt[1];
  for (let i = 0, j = ring.length - 1; i < ring.length; j = i++) {
    const xi = ring[i][0];
    const yi = ring[i][1];
    const xj = ring[j][0];
    const yj = ring[j][1];
    const intersect = yi > y !== yj > y && x < ((xj - xi) * (y - yi)) / (yj - yi + 1e-30) + xi;
    if (intersect) inside = !inside;
  }
  return inside;
}

/**
 * Tự động gán nhãn chữ (Số thửa / Loại đất / Tiểu khu - Khoảnh - Lô) từ TEXT nằm trong POLYGON
 */
function enrichPolygonsWithSpatialText(items: RawDgnItem[]): void {
  const texts = items.filter((it) => it.kind === 'point' && it.text && it.pts.length > 0);
  const polys = items.filter((it) => it.kind === 'polygon' && it.pts.length >= 3);
  if (texts.length === 0 || polys.length === 0 || polys.length * texts.length > 15_000_000) {
    return;
  }

  const polyBboxes = polys.map((p) => {
    let minX = Infinity;
    let minY = Infinity;
    let maxX = -Infinity;
    let maxY = -Infinity;
    for (const c of p.pts) {
      if (c[0] < minX) minX = c[0];
      if (c[0] > maxX) maxX = c[0];
      if (c[1] < minY) minY = c[1];
      if (c[1] > maxY) maxY = c[1];
    }
    return { poly: p, ring: closeRing(p.pts), minX, minY, maxX, maxY, labels: [] as string[] };
  });

  for (const t of texts) {
    const pt = t.pts[0];
    const label = t.text!.trim();
    if (!label) continue;
    for (const pb of polyBboxes) {
      if (pt[0] < pb.minX || pt[0] > pb.maxX || pt[1] < pb.minY || pt[1] > pb.maxY) continue;
      if (pointInPolygonRing(pt, pb.ring)) {
        if (pb.labels.length < 4 && !pb.labels.includes(label)) {
          pb.labels.push(label);
        }
        break;
      }
    }
  }

  for (const pb of polyBboxes) {
    if (pb.labels.length > 0 && !pb.poly.text) {
      pb.poly.text = pb.labels.join(' | ');
    }
  }
}

// ---------------------------------------------------------------------------
// DGN V8 Parser (OLE2 Compound File Binary Format + Zlib Streams)
// ---------------------------------------------------------------------------

function concatUint8Arrays(chunks: Uint8Array[]): Uint8Array {
  if (chunks.length === 1) return chunks[0];
  let total = 0;
  for (const c of chunks) total += c.length;
  const out = new Uint8Array(total);
  let off = 0;
  for (const c of chunks) {
    out.set(c, off);
    off += c.length;
  }
  return out;
}

function decompressDgnV8Stream(raw: Uint8Array): Uint8Array | null {
  if (!raw || raw.length < 4) return null;
  const view = new DataView(raw.buffer, raw.byteOffset, raw.byteLength);

  // Strategy 1: Standard Bentley V8 chunked zlib blocks [uncompSize: i32LE, compSize: i32LE, 0x78 ...]
  const chunks: Uint8Array[] = [];
  let pos = 0;
  let foundChunked = false;
  while (pos + 8 <= raw.length) {
    const uncomp = view.getInt32(pos, true);
    const comp = view.getInt32(pos + 4, true);
    if (
      uncomp > 0 &&
      uncomp <= 33_554_432 &&
      comp > 2 &&
      pos + 8 + comp <= raw.length &&
      raw[pos + 8] === 0x78
    ) {
      try {
        chunks.push(inflate(raw.subarray(pos + 8, pos + 8 + comp)));
        pos += 8 + comp;
        foundChunked = true;
        continue;
      } catch {
        break;
      }
    }
    break;
  }
  if (foundChunked && chunks.length > 0) {
    return concatUint8Arrays(chunks);
  }

  // Strategy 2: Single zlib stream at small header offset (0, 4, 8, 12, 16)
  for (const off of [0, 4, 8, 12, 16]) {
    if (off + 2 < raw.length && raw[off] === 0x78) {
      try {
        return inflate(raw.subarray(off));
      } catch {
        // try next offset
      }
    }
  }

  return raw;
}

function extractV8LevelNames(bytes: Uint8Array): Map<number, string> {
  const levels = new Map<number, string>();
  const view = new DataView(bytes.buffer, bytes.byteOffset, bytes.byteLength);
  const decoderUtf16 = new TextDecoder('utf-16le', { fatal: false });
  let off = 0;

  while (off + 16 <= bytes.length) {
    const w = view.getInt32(off + 8, true);
    const sz = w * 2 + 4;
    if (w <= 0 || sz < 16 || sz > 2_097_152 || off + sz > bytes.length) break;

    const typ = bytes[off + 4] & 0x7f;
    if (typ === 95 && sz >= 0x6a) {
      const levelCode = view.getInt32(off + 0x48, true);
      let strEnd = off + 0x64;
      while (strEnd + 1 < off + sz) {
        if (bytes[strEnd] === 0 && bytes[strEnd + 1] === 0) break;
        strEnd += 2;
      }
      if (strEnd > off + 0x64) {
        const name = decoderUtf16
          .decode(bytes.subarray(off + 0x64, strEnd))
          .replace(/\u0000/g, '')
          .trim();
        if (name) levels.set(levelCode, name);
      }
    }
    off += sz;
  }
  return levels;
}

function extractV8TextFromElement(
  bytes: Uint8Array,
  view: DataView,
  off: number,
  sz: number,
  originX: number,
  originY: number,
  uor: number
): { pt: Position; text: string } | null {
  // Look for Bentley V8 Unicode BOM marker 0xFF 0xFE inside the element payload (around 0xA0..sz-4)
  const searchStart = off + Math.min(0x80, sz);
  const searchEnd = off + sz - 2;
  let bomIdx = -1;

  for (let p = searchStart; p < searchEnd; p++) {
    if (bytes[p] === 0xff && bytes[p + 1] === 0xfe) {
      bomIdx = p;
      break;
    }
  }

  let text = '';
  let coordEnd = bomIdx !== -1 ? bomIdx : off + sz;

  if (bomIdx !== -1) {
    // Check if single-byte codepage marker 0xFF 0xFE 0x01 0x00
    if (bomIdx + 4 <= off + sz && bytes[bomIdx + 2] === 0x01 && bytes[bomIdx + 3] === 0x00) {
      // Find trailing metadata or null byte
      let end = bomIdx + 4;
      while (end < off + sz && bytes[end] !== 0x00 && bytes[end] !== 0x07 && bytes[end] !== 0x0b) {
        end++;
      }
      text = decodeVietnameseBytes(bytes.subarray(bomIdx + 4, end));
    } else {
      const utf16Dec = new TextDecoder('utf-16le', { fatal: false });
      // Read valid UTF-16LE printable characters after 0xFF 0xFE until control linkage marker
      let end = bomIdx + 2;
      while (end + 1 < off + sz) {
        const code = view.getUint16(end, true);
        // Bentley linkage trailer typically starts with 0x100b / 0x1007 / 0x0000 or control < 0x20
        if (code < 0x0020 || (code >= 0x1000 && code <= 0x101f) || code >= 0xd800) {
          break;
        }
        end += 2;
      }
      if (end > bomIdx + 2) {
        text = cleanCadText(utf16Dec.decode(bytes.subarray(bomIdx + 2, end)));
      }
    }
  } else if (sz >= 0xb0 && off + 0xae < off + sz) {
    const ln = view.getUint16(off + 0x72, true);
    if (ln >= 1 && off + 0xae + ln <= off + sz) {
      text = decodeVietnameseBytes(bytes.subarray(off + 0xae, off + 0xae + ln));
      coordEnd = off + 0xae;
    }
  }

  if (!text) return null;

  // Text origin in 2D V8 is 2 doubles right before [00 00 FF FE] (at +0x9C, +0xA4 -> bomIdx - 18)
  // In 3D V8 it is 3 doubles right before [00 00 FF FE]
  const candidateOffsets = [off + 0x9c, coordEnd - 18, coordEnd - 26, off + 0x94];
  for (const cOff of candidateOffsets) {
    if (cOff >= off + 0x60 && cOff + 16 <= off + sz) {
      const rx = view.getFloat64(cOff, true);
      const ry = view.getFloat64(cOff + 8, true);
      if (Number.isFinite(rx) && Number.isFinite(ry)) {
        const mx = (rx - originX) / uor;
        const my = (ry - originY) / uor;
        if (isPlausibleVn2000(mx, my) || (Math.abs(mx) < 1e8 && Math.abs(my) < 1e8 && Math.abs(mx) > 1)) {
          return { pt: [mx, my], text };
        }
      }
    }
  }

  return null;
}

function parseDgnV8(buffer: ArrayBuffer): RawDgnItem[] {
  const cfb = CFB.read(new Uint8Array(buffer), { type: 'array' });

  // Group streams by Model directory (e.g. Root Entry/Dgn-Md/#000000/)
  interface ModelStreams {
    mh?: Uint8Array;
    graphics: Uint8Array[];
  }
  const models = new Map<string, ModelStreams>();
  const levelMap = new Map<number, string>();

  for (let i = 0; i < cfb.FullPaths.length; i++) {
    const fullPath = cfb.FullPaths[i];
    const entry = cfb.FileIndex[i];
    if (!entry || entry.type !== 2 || !entry.content) continue;
    const rawContent =
      entry.content instanceof Uint8Array ? entry.content : Uint8Array.from(entry.content);

    if (fullPath.includes('Dgn^Nm/') && !fullPath.includes('Dgn^NmA')) {
      const dec = decompressDgnV8Stream(rawContent);
      if (dec) {
        for (const [k, v] of extractV8LevelNames(dec)) levelMap.set(k, v);
      }
      continue;
    }

    const mdMatch = fullPath.match(/^(.*\/Dgn-Md\/[^/]+\/)/);
    if (!mdMatch) continue;
    const modelPrefix = mdMatch[1];
    const model = models.get(modelPrefix) || { graphics: [] };

    if (fullPath.endsWith('Dgn~Mh')) {
      const dec = decompressDgnV8Stream(rawContent);
      if (dec) model.mh = dec;
    } else if (fullPath.includes('/Dgn^G/')) {
      const dec = decompressDgnV8Stream(rawContent);
      if (dec) model.graphics.push(dec);
    }
    models.set(modelPrefix, model);
  }

  const items: RawDgnItem[] = [];

  for (const [, model] of models) {
    if (model.graphics.length === 0) continue;

    let uor = 1000.0;
    let originX = 0.0;
    let originY = 0.0;

    if (model.mh && model.mh.length >= 0x10f0) {
      const mhView = new DataView(model.mh.buffer, model.mh.byteOffset, model.mh.byteLength);
      // 0x10e4 = uorPerStorage (1000 in DC1.dgn, 10 in bg_xa_daksong.dgn!)
      const uorStorage = mhView.getFloat64(0x10e4, true);
      const uorMaster = mhView.getFloat64(0x1064, true);
      if (Number.isFinite(uorStorage) && uorStorage > 0 && uorStorage <= 1e9) {
        uor = uorStorage;
      } else if (Number.isFinite(uorMaster) && uorMaster > 0 && uorMaster <= 1e9) {
        uor = uorMaster;
      }

      const ox = mhView.getFloat64(0x1074, true);
      const oy = mhView.getFloat64(0x107c, true);
      if (Number.isFinite(ox)) originX = ox;
      if (Number.isFinite(oy)) originY = oy;
    }

    // Active complex element accumulator (Complex Chain = 12, Complex Shape = 14)
    let activeComplex: {
      isPolygon: boolean;
      level: number;
      levelName: string;
      pts: Position[];
    } | null = null;

    const flushComplex = () => {
      if (!activeComplex) return;
      const cleaned = dedupPoints(activeComplex.pts);
      if (activeComplex.isPolygon && cleaned.length >= 3) {
        items.push({
          kind: 'polygon',
          pts: closeRing(cleaned),
          level: activeComplex.level,
          levelName: activeComplex.levelName,
          elemType: 'COMPLEX_SHAPE',
        });
      } else if (cleaned.length >= 2) {
        items.push({
          kind: 'line',
          pts: cleaned,
          level: activeComplex.level,
          levelName: activeComplex.levelName,
          elemType: 'COMPLEX_CHAIN',
        });
      }
      activeComplex = null;
    };

    for (const gBytes of model.graphics) {
      const view = new DataView(gBytes.buffer, gBytes.byteOffset, gBytes.byteLength);
      let off = 0;

      while (off + 16 <= gBytes.length) {
        const w = view.getInt32(off + 8, true);
        const sz = w * 2 + 4;
        if (w <= 0 || sz < 16 || sz > 8_388_608 || off + sz > gBytes.length) break;

        const rawTypeByte = gBytes[off + 4];
        const typ = rawTypeByte & 0x7f;
        const isComponent = (rawTypeByte & 0x80) !== 0;
        const isDeleted = (gBytes[off + 5] & 0x80) !== 0;

        if (isDeleted) {
          off += sz;
          continue;
        }

        const level = sz >= 0x3c ? view.getInt32(off + 0x38, true) : 0;
        const levelName = levelMap.get(level) || `Level ${level}`;

        if (!isComponent && activeComplex && typ !== 12 && typ !== 14) {
          flushComplex();
        }

        if (typ === 12 || typ === 14) {
          flushComplex();
          activeComplex = {
            isPolygon: typ === 14,
            level,
            levelName,
            pts: [],
          };
          off += sz;
          continue;
        }

        const is3D = (gBytes[off + 7] & 0x01) !== 0;
        const stride = is3D ? 24 : 16;

        if (typ === 3) {
          // 2-Point Line: Elm_hdr.is3d (gBytes[off + 7] & 0x01) gives exact vertex stride (16B 2D vs 24B 3D)
          if (off + 0x6c + stride * 2 <= off + sz) {
            const x1 = (view.getFloat64(off + 0x6c, true) - originX) / uor;
            const y1 = (view.getFloat64(off + 0x6c + 8, true) - originY) / uor;
            const x2 = (view.getFloat64(off + 0x6c + stride, true) - originX) / uor;
            const y2 = (view.getFloat64(off + 0x6c + stride + 8, true) - originY) / uor;
            if (Number.isFinite(x1) && Number.isFinite(y1) && Number.isFinite(x2) && Number.isFinite(y2)) {
              const seg: Position[] = [[x1, y1], [x2, y2]];
              if (isComponent && activeComplex) {
                activeComplex.pts.push(...seg);
              } else {
                items.push({
                  kind: 'line',
                  pts: seg,
                  level,
                  levelName,
                  elemType: 'LINE',
                });
              }
            }
          }
        } else if (typ === 4 || typ === 6 || typ === 11 || typ === 21) {
          // LineString (4), Shape (6), Curve (11)
          if (sz >= 0x74 + stride * 2) {
            let nPts = view.getInt32(off + 0x6c, true);
            let sOff = off + 0x74;

            if (nPts >= 2 && nPts <= 200_000 && 0x74 + nPts * stride <= sz) {
              // Exact match at standard +0x6c count / +0x74 vertex array
            } else if (sz >= 0x78 + stride * 2) {
              const altPts = view.getInt32(off + 0x70, true);
              if (altPts >= 2 && altPts <= 200_000 && 0x78 + altPts * stride <= sz) {
                nPts = altPts;
                sOff = off + 0x78;
              } else {
                nPts = 0;
              }
            } else {
              nPts = 0;
            }

            if (nPts >= 2 && sOff + nPts * stride <= off + sz) {
              const pts: Position[] = [];
              for (let k = 0; k < nPts; k++) {
                const vx = (view.getFloat64(sOff + k * stride, true) - originX) / uor;
                const vy = (view.getFloat64(sOff + k * stride + 8, true) - originY) / uor;
                if (Number.isFinite(vx) && Number.isFinite(vy)) {
                  pts.push([vx, vy]);
                }
              }
              const cleaned = dedupPoints(pts);
              if (isComponent && activeComplex) {
                activeComplex.pts.push(...cleaned);
              } else if (typ === 6 && cleaned.length >= 3) {
                items.push({
                  kind: 'polygon',
                  pts: closeRing(cleaned),
                  level,
                  levelName,
                  elemType: 'SHAPE',
                });
              } else if (cleaned.length >= 2) {
                items.push({
                  kind: 'line',
                  pts: cleaned,
                  level,
                  levelName,
                  elemType: 'LINE_STRING',
                });
              }
            }
          }
        } else if ((typ === 15 || typ === 16) && sz >= 0x98) {
          // Ellipse (15) / Arc (16)
          // 2D Ellipse: rx at +0x6c, ry at +0x74, rot at +0x7c, cx at +0x84, cy at +0x8c (or +0x70/+0x78/+0x88/+0x90)
          const candidates = [
            { rxOff: 0x6c, ryOff: 0x74, cxOff: 0x84, cyOff: 0x8c },
            { rxOff: 0x70, ryOff: 0x78, cxOff: 0x88, cyOff: 0x90 },
          ];
          for (const c of candidates) {
            if (off + c.cyOff + 8 > off + sz) continue;
            const rx = Math.abs(view.getFloat64(off + c.rxOff, true)) / uor;
            const ry = Math.abs(view.getFloat64(off + c.ryOff, true)) / uor;
            const cx = (view.getFloat64(off + c.cxOff, true) - originX) / uor;
            const cy = (view.getFloat64(off + c.cyOff, true) - originY) / uor;
            if (
              Number.isFinite(rx) &&
              Number.isFinite(ry) &&
              rx >= 0.01 &&
              rx <= 100_000 &&
              ry >= 0.01 &&
              ry <= 100_000 &&
              isPlausibleVn2000(cx, cy)
            ) {
              const sweep = typ === 15 ? Math.PI * 2 : Math.PI;
              const pts = sampleEllipsePts(cx, cy, rx, ry, 0, 0, sweep, typ === 15 ? 24 : 16);
              if (isComponent && activeComplex) {
                activeComplex.pts.push(...pts);
              } else {
                items.push({
                  kind: typ === 15 ? 'polygon' : 'line',
                  pts: typ === 15 ? closeRing(pts) : pts,
                  level,
                  levelName,
                  elemType: typ === 15 ? 'ELLIPSE' : 'ARC',
                });
              }
              break;
            }
          }
        } else if (typ === 17) {
          const parsedTxt = extractV8TextFromElement(gBytes, view, off, sz, originX, originY, uor);
          if (parsedTxt) {
            items.push({
              kind: 'point',
              pts: [parsedTxt.pt],
              level,
              levelName,
              elemType: 'TEXT',
              text: parsedTxt.text,
            });
          }
        }

        off += sz;
      }

      flushComplex();
    }
  }

  return items;
}

// ---------------------------------------------------------------------------
// DGN V7 Fallback Parser (ISFF Binary Format: Middle-Endian Int32 & VAX D-Float)
// ---------------------------------------------------------------------------

function readDgnV7Int32(view: DataView, off: number): number {
  const high = view.getUint16(off, true);
  const low = view.getUint16(off + 2, true);
  return ((high << 16) | low) | 0;
}

function readVaxDFloat(bytes: Uint8Array, off: number): number {
  if (off + 8 > bytes.length) return 0;
  const b0 = bytes[off];
  const b1 = bytes[off + 1];
  const sign = (b1 & 0x80) !== 0 ? -1 : 1;
  const exp = ((b1 & 0x7f) << 1) | ((b0 & 0x80) >>> 7);
  if (exp === 0) return 0;

  let mantissa = (b0 & 0x7f) / 128.0 + 1.0;
  // Remaining bytes in VAX word-swapped order: [b3, b2, b5, b4, b7, b6]
  const order = [off + 3, off + 2, off + 5, off + 4, off + 7, off + 6];
  let scale = 1.0 / (128.0 * 256.0);
  for (const idx of order) {
    mantissa += bytes[idx] * scale;
    scale /= 256.0;
  }
  return sign * mantissa * Math.pow(2, exp - 129);
}

function parseDgnV7(buffer: ArrayBuffer): RawDgnItem[] {
  const bytes = new Uint8Array(buffer);
  const view = new DataView(buffer);
  const items: RawDgnItem[] = [];

  let is3D = (bytes[0] & 0x80) !== 0 || bytes[0] === 0xc8;
  let uorPerMaster = 1000.0;
  let originX = 0.0;
  let originY = 0.0;

  const readCoord = (off: number): Position => {
    const rx = readDgnV7Int32(view, off) / uorPerMaster;
    const ry = readDgnV7Int32(view, off + 4) / uorPerMaster;
    const sx = rx - originX;
    const sy = ry - originY;
    if (isPlausibleVn2000(sx, sy)) return [sx, sy];
    if (isPlausibleVn2000(rx, ry)) return [rx, ry];
    return [sx, sy];
  };

  let activeComplex: { isPoly: boolean; level: number; pts: Position[] } | null = null;
  const flushComplex = () => {
    if (!activeComplex) return;
    const cleaned = dedupPoints(activeComplex.pts);
    if (activeComplex.isPoly && cleaned.length >= 3) {
      items.push({
        kind: 'polygon',
        pts: closeRing(cleaned),
        level: activeComplex.level,
        levelName: `Level ${activeComplex.level}`,
        elemType: 'COMPLEX_SHAPE',
      });
    } else if (cleaned.length >= 2) {
      items.push({
        kind: 'line',
        pts: cleaned,
        level: activeComplex.level,
        levelName: `Level ${activeComplex.level}`,
        elemType: 'COMPLEX_CHAIN',
      });
    }
    activeComplex = null;
  };

  let cur = 0;
  while (cur + 4 <= bytes.length) {
    const w0 = view.getUint16(cur, true);
    if (w0 === 0xffff) break;
    const wordsToFollow = view.getUint16(cur + 2, true);
    const elemSize = (wordsToFollow + 2) * 2;
    if (elemSize < 4 || cur + elemSize > bytes.length) break;

    const isDeleted = (w0 & 0x8000) !== 0;
    const typ = (bytes[cur + 1] & 0x7f);
    const isComponent = (bytes[cur] & 0x80) !== 0;
    const level = bytes[cur] & 0x3f;

    if (!isDeleted) {
      if (typ === 9 && elemSize >= 1264) {
        is3D = (bytes[cur + 1214] & 0x01) !== 0 || is3D;
        const subPerMaster = readDgnV7Int32(view, cur + 1112);
        const uorPerSub = readDgnV7Int32(view, cur + 1116);
        const calcUor = subPerMaster * uorPerSub;
        if (calcUor > 0 && calcUor <= 1e8) uorPerMaster = calcUor;
        const ox = readVaxDFloat(bytes, cur + 1240) / uorPerMaster;
        const oy = readVaxDFloat(bytes, cur + 1248) / uorPerMaster;
        if (Number.isFinite(ox) && Number.isFinite(oy)) {
          originX = ox;
          originY = oy;
        }
      } else {
        if (!isComponent && activeComplex && typ !== 12 && typ !== 14) {
          flushComplex();
        }
        const ptStride = is3D ? 12 : 8;

        if (typ === 12 || typ === 14) {
          flushComplex();
          activeComplex = { isPoly: typ === 14, level, pts: [] };
        } else if (typ === 3 && elemSize >= 36 + ptStride * 2) {
          const pts: Position[] = [readCoord(cur + 36), readCoord(cur + 36 + ptStride)];
          if (isComponent && activeComplex) activeComplex.pts.push(...pts);
          else
            items.push({
              kind: 'line',
              pts,
              level,
              levelName: `Level ${level}`,
              elemType: 'LINE',
            });
        } else if ((typ === 4 || typ === 6 || typ === 11) && elemSize >= 38 + ptStride * 2) {
          const nPts = view.getUint16(cur + 36, true);
          if (nPts >= 2 && 38 + nPts * ptStride <= elemSize) {
            const pts: Position[] = [];
            for (let k = 0; k < nPts; k++) {
              pts.push(readCoord(cur + 38 + k * ptStride));
            }
            const cleaned = dedupPoints(pts);
            if (isComponent && activeComplex) activeComplex.pts.push(...cleaned);
            else if (typ === 6 && cleaned.length >= 3) {
              items.push({
                kind: 'polygon',
                pts: closeRing(cleaned),
                level,
                levelName: `Level ${level}`,
                elemType: 'SHAPE',
              });
            } else if (cleaned.length >= 2) {
              items.push({
                kind: 'line',
                pts: cleaned,
                level,
                levelName: `Level ${level}`,
                elemType: 'LINE_STRING',
              });
            }
          }
        } else if (typ === 17) {
          const coordOff = is3D ? cur + 60 : cur + 52;
          const lenOff = is3D ? cur + 72 : cur + 60;
          const strOff = lenOff + 2;
          if (strOff < cur + elemSize) {
            const nChars = bytes[lenOff];
            if (nChars > 0 && strOff + nChars <= cur + elemSize) {
              const txt = decodeVietnameseBytes(bytes.subarray(strOff, strOff + nChars));
              if (txt) {
                items.push({
                  kind: 'point',
                  pts: [readCoord(coordOff)],
                  level,
                  levelName: `Level ${level}`,
                  elemType: 'TEXT',
                  text: txt,
                });
              }
            }
          }
        }
      }
    }

    cur += elemSize;
  }

  flushComplex();
  return items;
}

// ---------------------------------------------------------------------------
// Public Entry Point
// ---------------------------------------------------------------------------

export async function parseDgnFile(
  file: File,
  crsOptions?: Vn2000ResolveOptions
): Promise<ParsedDgnResult> {
  const baseName = file.name.replace(/\.dgn$/i, '');
  const buffer = await file.arrayBuffer();
  const bytes = new Uint8Array(buffer);

  if (bytes.length < 32) {
    throw new Error(`File MicroStation DGN "${file.name}" rỗng hoặc bị hỏng.`);
  }

  const isOle2V8 =
    bytes[0] === 0xd0 &&
    bytes[1] === 0xcf &&
    bytes[2] === 0x11 &&
    bytes[3] === 0xe0 &&
    bytes[4] === 0xa1 &&
    bytes[5] === 0xb1 &&
    bytes[6] === 0x1a &&
    bytes[7] === 0xe1;

  const rawItems = isOle2V8 ? parseDgnV8(buffer) : parseDgnV7(buffer);

  if (rawItems.length === 0) {
    throw new Error(
      `Không tìm thấy đối tượng hình học hợp lệ trong file MicroStation DGN "${file.name}".`
    );
  }

  // Filter out isolated CAD legend/origin artifacts if majority of items lie in valid VN-2000 space
  const vn2000Items = rawItems.filter(
    (it) => it.pts.length > 0 && isPlausibleVn2000(it.pts[0][0], it.pts[0][1])
  );
  const filteredItems =
    vn2000Items.length >= rawItems.length * 0.5 ? vn2000Items : rawItems;

  // Enrich cadastral/forestry polygons with interior text labels
  enrichPolygonsWithSpatialText(filteredItems);

  const features: any[] = filteredItems.map((it, idx) => {
    let geometry: Geometry;
    if (it.kind === 'point') {
      geometry = { type: 'Point', coordinates: it.pts[0] };
    } else if (it.kind === 'polygon') {
      geometry = { type: 'Polygon', coordinates: [closeRing(it.pts)] };
    } else {
      geometry = { type: 'LineString', coordinates: it.pts };
    }

    const props: Record<string, any> = {
      Level: it.level,
      TenLop: it.levelName,
      LoaiPhanTu: it.elemType,
    };
    if (it.text) {
      props.Nhan = it.text;
    }

    return {
      type: 'Feature',
      id: `dgn_${idx + 1}`,
      geometry,
      properties: props,
    };
  });

  const rawFc = normalizeFeatureCollection({
    type: 'FeatureCollection',
    features,
  });

  const converted = convertFeatureCollectionToWgs84(rawFc, crsOptions);

  return {
    name: baseName,
    data: normalizeFeatureCollection(converted.data),
    vn2000Meta: converted.vn2000Meta,
  };
}

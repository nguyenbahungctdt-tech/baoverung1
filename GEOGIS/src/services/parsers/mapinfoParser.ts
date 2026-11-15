import type { Geometry, Position } from 'geojson';
import type { GisFeatureCollection, Vn2000LayerMeta } from '../../types/gis';
import { normalizeFeatureCollection } from '../../store/useGisStore';
import {
  convertFeatureCollectionToWgs84,
  DEFAULT_VN2000_SHIFT,
  parseMapInfoCoordSys,
  type ParsedCrsInfo,
  type Vn2000ResolveOptions,
} from '../crs/vn2000Service';
import {
  decodeVietnameseBytes,
  parseDbfOrDatBinary,
  type TabFieldSpec,
} from './vietnameseEncoding';

export interface MapInfoTabBundle {
  baseName: string;
  tabBuffer: ArrayBuffer;
  mapBuffer?: ArrayBuffer;
  datBuffer?: ArrayBuffer;
  idBuffer?: ArrayBuffer;
}

export interface MapInfoMifBundle {
  baseName: string;
  mifBuffer: ArrayBuffer;
  midBuffer?: ArrayBuffer;
}

export interface ParsedMapInfoResult {
  name: string;
  format: 'tab' | 'mif';
  data: GisFeatureCollection;
  vn2000Meta?: Vn2000LayerMeta;
}

interface ParsedTabHeader {
  charset: string;
  coordSysLine: string | null;
  fields: TabFieldSpec[];
}

function parseTabDefinition(tabBuffer: ArrayBuffer): ParsedTabHeader {
  const text = decodeVietnameseBytes(new Uint8Array(tabBuffer), 'utf8');
  const lines = text.split(/\r?\n/);

  let charset = 'WindowsLatin1';
  let coordSysLine: string | null = null;
  const fields: TabFieldSpec[] = [];
  let inFields = false;

  for (let i = 0; i < lines.length; i++) {
    const line = lines[i].trim();
    if (!line || line.startsWith("'")) continue;

    const csMatch = line.match(/^!charset\s+([^\s;]+)/i) || line.match(/Charset\s+"([^"]+)"/i);
    if (csMatch) {
      charset = csMatch[1];
    }

    if (/^CoordSys\b/i.test(line)) {
      let full = line;
      while (i + 1 < lines.length && /^\s*(Bounds|Projection|Earth|NonEarth)/i.test(lines[i + 1])) {
        full += ' ' + lines[++i].trim();
      }
      coordSysLine = full;
    }

    if (/^Fields\s+\d+/i.test(line)) {
      inFields = true;
      continue;
    }

    if (inFields) {
      if (/^(begin_metadata|ReadOnly|Index|CoordSys)/i.test(line)) {
        inFields = false;
        continue;
      }
      // Example: TT Integer ;  or  xa Char (20) ;  or  dtich Decimal (9, 2) ;
      const fm = line.match(/^([A-Za-z0-9_]+)\s+([A-Za-z]+)/);
      if (fm) {
        fields.push({
          name: fm[1],
          tabType: fm[2].toLowerCase(),
        });
      }
    }
  }

  return { charset, coordSysLine, fields };
}

interface MapBinaryHeader {
  version: number;
  blockSize: number;
  scaleX: number;
  scaleY: number;
  displX: number;
  displY: number;
  quadrant: number;
  embeddedCrs: ParsedCrsInfo | null;
}

/**
 * Đọc Header Block chuẩn MITAB tại offset 0x100 (magic = 42424242 = 0x028757B2)
 */
function parseMapBinaryHeader(mapBytes: Uint8Array, view: DataView): MapBinaryHeader {
  if (mapBytes.length < 512) {
    throw new Error('File MapInfo .MAP không hợp lệ (kích thước nhỏ hơn 512 byte).');
  }

  const hdrOff = view.getInt32(0x100, true) === 42424242 ? 0x100 : 0x000;
  const magic = view.getInt32(hdrOff, true);
  if (magic !== 42424242) {
    throw new Error('Không nhận diện được chữ ký nhị phân MapInfo .MAP (magic != 42424242).');
  }

  const version = view.getUint16(hdrOff + 4, true);
  const blockSize = view.getUint16(hdrOff + 6, true) || 512;
  const quadrant = mapBytes[hdrOff + 0x5f] || 1;

  const rawScaleX = view.getFloat64(hdrOff + 0x70, true);
  const rawScaleY = view.getFloat64(hdrOff + 0x78, true);
  const displX = view.getFloat64(hdrOff + 0x80, true);
  const displY = view.getFloat64(hdrOff + 0x88, true);

  const scaleX = Math.abs(rawScaleX) > 1e-12 ? rawScaleX : 1.0;
  const scaleY = Math.abs(rawScaleY) > 1e-12 ? rawScaleY : 1.0;

  // Embedded binary CoordSys inside .MAP header:
  // hdrOff + 0x6c = projId (1 = LonLat, 8 = Transverse Mercator), hdrOff + 0x6d = ellipsoid/datum, hdrOff + 0x6e = units (7 = meters)
  // hdrOff + 0x90..0xb8 = 6 doubles: [centralMeridian, originLat, k0, falseEasting, falseNorthing, ...]
  const projId = mapBytes[hdrOff + 0x6c];
  let embeddedCrs: ParsedCrsInfo | null = null;

  if (projId === 1) {
    embeddedCrs = { type: 'wgs84', hasEmbeddedCrs: true };
  } else if (projId === 8 && hdrOff + 0xb0 <= mapBytes.length) {
    const cm = view.getFloat64(hdrOff + 0x90, true);
    const k0 = view.getFloat64(hdrOff + 0xa0, true);
    if (Number.isFinite(cm) && cm >= 99 && cm <= 120) {
      embeddedCrs = {
        type: 'vn2000',
        centralMeridian: cm,
        zoneDegrees: Number.isFinite(k0) && k0 > 0.999 && k0 < 0.99975 ? 6 : 3,
        shift: DEFAULT_VN2000_SHIFT,
        hasEmbeddedCrs: true,
      };
    }
  }

  return {
    version,
    blockSize,
    scaleX,
    scaleY,
    displX,
    displY,
    quadrant,
    embeddedCrs,
  };
}

/**
 * Đọc chuỗi dữ liệu tọa độ từ danh sách liên kết CoordBlock (blockType === 3, header 8 byte, nextPtr ở offset +4)
 */
function readCoordBlockChain(
  mapBytes: Uint8Array,
  view: DataView,
  startPtr: number,
  totalBytes: number,
  blockSize = 512
): DataView | null {
  if (startPtr <= 0 || startPtr >= mapBytes.length || totalBytes <= 0 || totalBytes > 32_000_000) {
    return null;
  }

  const out = new Uint8Array(totalBytes);
  let written = 0;
  let curPtr = startPtr;
  let safety = 0;

  while (written < totalBytes && curPtr > 0 && curPtr < mapBytes.length && safety++ < 100_000) {
    const blkStart = Math.floor(curPtr / blockSize) * blockSize;
    if (blkStart + 8 > mapBytes.length) break;

    const nextBlkPtr = view.getInt32(blkStart + 4, true);
    const dataOffsetInBlk = Math.max(8, curPtr - blkStart);
    const blkEnd = Math.min(blkStart + blockSize, mapBytes.length);
    const avail = blkEnd - (blkStart + dataOffsetInBlk);
    if (avail <= 0) break;

    const toCopy = Math.min(avail, totalBytes - written);
    out.set(
      mapBytes.subarray(blkStart + dataOffsetInBlk, blkStart + dataOffsetInBlk + toCopy),
      written
    );
    written += toCopy;

    if (written >= totalBytes) break;
    if (nextBlkPtr <= 0) break;
    curPtr = nextBlkPtr + 8;
  }

  if (written < totalBytes) return null;
  return new DataView(out.buffer, out.byteOffset, out.byteLength);
}

/**
 * Đọc một bản ghi đối tượng trong ObjectBlock (blockType === 2, header 20 byte; nếu tràn qua ranh giới 512B thì nhảy qua header 20B của block kế)
 */
function readObjectHeaderBytes(
  mapBytes: Uint8Array,
  view: DataView,
  ptr: number,
  maxLen = 80,
  blockSize = 512
): DataView | null {
  if (ptr <= 0 || ptr >= mapBytes.length) return null;
  const blkStart = Math.floor(ptr / blockSize) * blockSize;
  const availInFirst = Math.min(mapBytes.length, blkStart + blockSize) - ptr;
  if (availInFirst <= 0) return null;

  if (availInFirst >= maxLen) {
    return new DataView(mapBytes.buffer, mapBytes.byteOffset + ptr, maxLen);
  }

  // Spans into next ObjectBlock (header of ObjectBlock is 20 bytes, next block at blkStart + 4? No, ObjectBlocks are self-contained per object in MITAB!)
  const sliceLen = Math.max(0, Math.min(maxLen, mapBytes.length - ptr));
  return new DataView(mapBytes.buffer, mapBytes.byteOffset + ptr, sliceLen);
}

function closePolygonRing(pts: Position[]): Position[] {
  if (pts.length < 3) return pts;
  const first = pts[0];
  const last = pts[pts.length - 1];
  if (first[0] === last[0] && first[1] === last[1]) return pts;
  return [...pts, [first[0], first[1]]];
}

function signedRingArea(ring: Position[]): number {
  let area = 0;
  for (let i = 0, j = ring.length - 1; i < ring.length; j = i++) {
    area += (ring[j][0] + ring[i][0]) * (ring[j][1] - ring[i][1]);
  }
  return area / 2;
}

function pointInRing(pt: Position, ring: Position[]): boolean {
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

function buildPolygonGeometryFromSections(
  rings: Position[][],
  holeCounts: number[]
): Geometry | null {
  const validRings = rings.map(closePolygonRing).filter((r) => r.length >= 4);
  if (validRings.length === 0) return null;
  if (validRings.length === 1) {
    return { type: 'Polygon', coordinates: [validRings[0]] };
  }

  // Check if MITAB explicit holeCounts group outer rings + immediate hole rings
  const hasExplicitHoleCounts = holeCounts.some((c) => c > 0);
  if (hasExplicitHoleCounts && holeCounts.length === validRings.length) {
    const polys: Position[][][] = [];
    let i = 0;
    while (i < validRings.length) {
      const nHoles = holeCounts[i] || 0;
      const polyRings: Position[][] = [validRings[i]];
      for (let h = 1; h <= nHoles && i + h < validRings.length; h++) {
        polyRings.push(validRings[i + h]);
      }
      polys.push(polyRings);
      i += 1 + nHoles;
    }
    return polys.length === 1
      ? { type: 'Polygon', coordinates: polys[0] }
      : { type: 'MultiPolygon', coordinates: polys };
  }

  // General topological containment fallback (for MIF or V300 Regions without explicit holeCounts)
  const indexed = validRings.map((ring, idx) => ({
    idx,
    ring,
    absArea: Math.abs(signedRingArea(ring)),
  }));
  indexed.sort((a, b) => b.absArea - a.absArea);

  const parents = new Array<number>(indexed.length).fill(-1);
  for (let i = 0; i < indexed.length; i++) {
    const probe = indexed[i].ring[0];
    for (let j = i - 1; j >= 0; j--) {
      if (pointInRing(probe, indexed[j].ring)) {
        parents[i] = j;
        break;
      }
    }
  }

  const depths = new Array<number>(indexed.length).fill(0);
  for (let i = 0; i < indexed.length; i++) {
    let d = 0;
    let p = parents[i];
    while (p !== -1) {
      d++;
      p = parents[p];
    }
    depths[i] = d;
  }

  const polyMap = new Map<number, Position[][]>();
  for (let i = 0; i < indexed.length; i++) {
    if (depths[i] % 2 === 0) {
      polyMap.set(i, [indexed[i].ring]);
    } else if (parents[i] !== -1 && polyMap.has(parents[i])) {
      polyMap.get(parents[i])!.push(indexed[i].ring);
    } else {
      polyMap.set(i, [indexed[i].ring]);
    }
  }

  const polys = Array.from(polyMap.values());
  return polys.length === 1
    ? { type: 'Polygon', coordinates: polys[0] }
    : { type: 'MultiPolygon', coordinates: polys };
}

function decodeMapObjectGeometry(
  mapBytes: Uint8Array,
  view: DataView,
  ptr: number,
  hdr: MapBinaryHeader
): Geometry | null {
  const obj = readObjectHeaderBytes(mapBytes, view, ptr, 80, hdr.blockSize);
  if (!obj || obj.byteLength < 10) return null;

  const typeCode = obj.getUint8(0);
  const toXY = (rawX: number, rawY: number): Position => [
    (rawX - hdr.displX) / hdr.scaleX,
    (rawY - hdr.displY) / hdr.scaleY,
  ];

  switch (typeCode) {
    // NONE
    case 0x00:
      return null;

    // POINT (0x01), FONTSYMBOL (0x02), CUSTOMSYMBOL (0x29)
    case 0x01:
    case 0x02:
    case 0x29: {
      if (obj.byteLength < 13) return null;
      const rx = obj.getInt32(5, true);
      const ry = obj.getInt32(9, true);
      return { type: 'Point', coordinates: toXY(rx, ry) };
    }

    // LINE_C (0x03 - compressed 2-point line)
    case 0x03: {
      if (obj.byteLength < 21) return null;
      const dx1 = obj.getInt16(5, true);
      const dy1 = obj.getInt16(7, true);
      const dx2 = obj.getInt16(9, true);
      const dy2 = obj.getInt16(11, true);
      const cx = obj.getInt32(13, true);
      const cy = obj.getInt32(17, true);
      return {
        type: 'LineString',
        coordinates: [toXY(cx + dx1, cy + dy1), toXY(cx + dx2, cy + dy2)],
      };
    }

    // LINE (0x04 - uncompressed 2-point line)
    case 0x04: {
      if (obj.byteLength < 21) return null;
      const x1 = obj.getInt32(5, true);
      const y1 = obj.getInt32(9, true);
      const x2 = obj.getInt32(13, true);
      const y2 = obj.getInt32(17, true);
      return {
        type: 'LineString',
        coordinates: [toXY(x1, y1), toXY(x2, y2)],
      };
    }

    // PLINE_C (0x07 - single compressed polyline) & PLINE (0x08 - single uncompressed polyline)
    case 0x07:
    case 0x08: {
      if (obj.byteLength < 21) return null;
      const coordPtr = obj.getInt32(5, true);
      const coordBytes = obj.getInt32(9, true);
      const isCompressed = typeCode === 0x07;
      // In V300 PLINE_C/PLINE: +13..+20 is labelX/cx, labelY/cy (or MBR starts at +21)
      // Wait: for compressed 0x07, comprOrgX/Y is center of MBR at +21..+36: cx = (xmin+xmax)/2 or stored at +13,+17
      const cx = obj.getInt32(13, true);
      const cy = obj.getInt32(17, true);
      const cb = readCoordBlockChain(mapBytes, view, coordPtr, coordBytes, hdr.blockSize);
      if (!cb) return null;

      const stride = isCompressed ? 4 : 8;
      const nPts = Math.floor(coordBytes / stride);
      if (nPts < 2) return null;
      const pts: Position[] = [];
      for (let i = 0; i < nPts; i++) {
        if (isCompressed) {
          const dx = cb.getInt16(i * 4, true);
          const dy = cb.getInt16(i * 4 + 2, true);
          pts.push(toXY(cx + dx, cy + dy));
        } else {
          const rx = cb.getInt32(i * 8, true);
          const ry = cb.getInt32(i * 8 + 4, true);
          pts.push(toXY(rx, ry));
        }
      }
      return { type: 'LineString', coordinates: pts };
    }

    // REGION_C (0x0d), REGION (0x0e), MULTIPLINE_C (0x0f), MULTIPLINE (0x10),
    // V450 PLINE/MULTIPLINE/REGION (0x25..0x2b), V800 (0x2c..0x2f)
    case 0x0d:
    case 0x0e:
    case 0x0f:
    case 0x10:
    case 0x25:
    case 0x26:
    case 0x27:
    case 0x28:
    case 0x2a:
    case 0x2b:
    case 0x2c:
    case 0x2d:
    case 0x2e:
    case 0x2f: {
      if (obj.byteLength < 23) return null;
      const coordPtr = obj.getInt32(5, true);
      const coordBytes = obj.getInt32(9, true);

      const isRegion =
        typeCode === 0x0d ||
        typeCode === 0x0e ||
        typeCode === 0x2a ||
        typeCode === 0x2b ||
        typeCode === 0x2e ||
        typeCode === 0x2f;

      const isCompressed =
        typeCode === 0x0d ||
        typeCode === 0x0f ||
        typeCode === 0x25 ||
        typeCode === 0x27 ||
        typeCode === 0x2a ||
        typeCode === 0x2c ||
        typeCode === 0x2e;

      const isV800 = typeCode >= 0x2c && typeCode <= 0x2f;
      const isSingleSectionV450 = typeCode === 0x25 || typeCode === 0x26;

      let numSections = 1;
      let cx = 0;
      let cy = 0;

      if (isSingleSectionV450) {
        // V450 single PLINE: +13 is labelX/cx, +17 is labelY/cy (or comprOrg)
        cx = obj.getInt32(13, true);
        cy = obj.getInt32(17, true);
      } else {
        numSections = obj.getUint16(13, true);
        // For compressed regions/multiplines, MITAB comprOrgX/Y is center of object MBR (+23..+38) or +15/+19
        if (isCompressed && obj.byteLength >= 39) {
          const mbrXMin = obj.getInt32(23, true);
          const mbrYMin = obj.getInt32(27, true);
          const mbrXMax = obj.getInt32(31, true);
          const mbrYMax = obj.getInt32(35, true);
          cx = Math.trunc((mbrXMin + mbrXMax) / 2);
          cy = Math.trunc((mbrYMin + mbrYMax) / 2);
        }
      }

      if (numSections <= 0 || numSections > 50_000) return null;
      const cb = readCoordBlockChain(mapBytes, view, coordPtr, coordBytes, hdr.blockSize);
      if (!cb) return null;

      if (isSingleSectionV450) {
        const stride = isCompressed ? 4 : 8;
        const nPts = Math.floor(coordBytes / stride);
        if (nPts < 2) return null;
        const pts: Position[] = [];
        for (let i = 0; i < nPts; i++) {
          if (isCompressed) {
            pts.push(toXY(cx + cb.getInt16(i * 4, true), cy + cb.getInt16(i * 4 + 2, true)));
          } else {
            pts.push(toXY(cb.getInt32(i * 8, true), cb.getInt32(i * 8 + 4, true)));
          }
        }
        return { type: 'LineString', coordinates: pts };
      }

      // Section headers: 24 bytes each (or 28 bytes in V450 big / V800 when numVertices is int32)
      const isV450Int32Sec =
        isV800 || (typeCode >= 0x27 && typeCode <= 0x2b);
      const secHdrSize = isV450Int32Sec ? 28 : 24;
      if (numSections * secHdrSize > cb.byteLength) return null;

      const sections: Position[][] = [];
      const holeCounts: number[] = [];
      const ptStride = isCompressed ? 4 : 8;

      for (let s = 0; s < numSections; s++) {
        const shOff = s * secHdrSize;
        let numVerts = 0;
        let numHoles = 0;
        let secMbrXMin = 0;
        let secMbrYMin = 0;
        let secMbrXMax = 0;
        let secMbrYMax = 0;
        let dataOffset = 0;

        if (isV450Int32Sec) {
          numVerts = cb.getInt32(shOff, true);
          numHoles = cb.getInt32(shOff + 4, true);
          secMbrXMin = cb.getInt32(shOff + 8, true);
          secMbrYMin = cb.getInt32(shOff + 12, true);
          secMbrXMax = cb.getInt32(shOff + 16, true);
          secMbrYMax = cb.getInt32(shOff + 20, true);
          dataOffset = cb.getInt32(shOff + 24, true);
        } else {
          numVerts = cb.getUint16(shOff, true);
          numHoles = cb.getUint16(shOff + 2, true);
          secMbrXMin = cb.getInt32(shOff + 4, true);
          secMbrYMin = cb.getInt32(shOff + 8, true);
          secMbrXMax = cb.getInt32(shOff + 12, true);
          secMbrYMax = cb.getInt32(shOff + 16, true);
          dataOffset = cb.getInt32(shOff + 20, true);
        }

        // If compressed, check if cx/cy relative to section MBR or object MBR
        const secCx = cx !== 0 ? cx : Math.trunc((secMbrXMin + secMbrXMax) / 2);
        const secCy = cy !== 0 ? cy : Math.trunc((secMbrYMin + secMbrYMax) / 2);

        if (numVerts <= 0 || dataOffset < 0 || dataOffset + numVerts * ptStride > cb.byteLength) {
          continue;
        }

        const pts: Position[] = [];
        for (let v = 0; v < numVerts; v++) {
          const pOff = dataOffset + v * ptStride;
          if (isCompressed) {
            const dx = cb.getInt16(pOff, true);
            const dy = cb.getInt16(pOff + 2, true);
            pts.push(toXY(secCx + dx, secCy + dy));
          } else {
            const rx = cb.getInt32(pOff, true);
            const ry = cb.getInt32(pOff + 4, true);
            pts.push(toXY(rx, ry));
          }
        }

        if (pts.length >= 2) {
          sections.push(pts);
          holeCounts.push(numHoles);
        }
      }

      if (sections.length === 0) return null;
      if (isRegion) {
        return buildPolygonGeometryFromSections(sections, holeCounts);
      }
      return sections.length === 1
        ? { type: 'LineString', coordinates: sections[0] }
        : { type: 'MultiLineString', coordinates: sections };
    }

    // RECT (0x13, 0x14), ROUNDRECT (0x16, 0x17)
    case 0x13:
    case 0x14:
    case 0x16:
    case 0x17: {
      const mbrOff = typeCode === 0x16 || typeCode === 0x17 ? 13 : 5;
      if (obj.byteLength < mbrOff + 16) return null;
      const x1 = obj.getInt32(mbrOff, true);
      const y1 = obj.getInt32(mbrOff + 4, true);
      const x2 = obj.getInt32(mbrOff + 8, true);
      const y2 = obj.getInt32(mbrOff + 12, true);
      const p1 = toXY(x1, y1);
      const p2 = toXY(x2, y1);
      const p3 = toXY(x2, y2);
      const p4 = toXY(x1, y2);
      return { type: 'Polygon', coordinates: [[p1, p2, p3, p4, p1]] };
    }

    // ELLIPSE (0x19, 0x1a)
    case 0x19:
    case 0x1a: {
      if (obj.byteLength < 21) return null;
      const x1 = obj.getInt32(5, true);
      const y1 = obj.getInt32(9, true);
      const x2 = obj.getInt32(13, true);
      const y2 = obj.getInt32(17, true);
      const [ax, ay] = toXY(x1, y1);
      const [bx, by] = toXY(x2, y2);
      const cx = (ax + bx) / 2;
      const cy = (ay + by) / 2;
      const rx = Math.abs(bx - ax) / 2;
      const ry = Math.abs(by - ay) / 2;
      const ring: Position[] = [];
      for (let i = 0; i <= 32; i++) {
        const ang = (i / 32) * Math.PI * 2;
        ring.push([cx + rx * Math.cos(ang), cy + ry * Math.sin(ang)]);
      }
      return { type: 'Polygon', coordinates: [ring] };
    }

    // TEXT (0x10? No, 0x11 / 0x12 is TEXT in MITAB)
    case 0x11:
    case 0x12: {
      if (obj.byteLength < 29) return null;
      const x1 = obj.getInt32(13, true);
      const y1 = obj.getInt32(17, true);
      return { type: 'Point', coordinates: toXY(x1, y1) };
    }

    default:
      return null;
  }
}

export function parseMapInfoTabGroup(
  bundle: MapInfoTabBundle,
  crsOptions?: Vn2000ResolveOptions
): ParsedMapInfoResult {
  if (!bundle.mapBuffer || !bundle.idBuffer) {
    throw new Error(
      `File MapInfo "${bundle.baseName}.TAB" cần đi kèm đủ bộ file nhị phân (.MAP, .ID và .DAT). Vui lòng bôi đen chọn hoặc kéo-thả cùng lúc cả 4 file (${bundle.baseName}.TAB, .MAP, .DAT, .ID) hoặc nén chung vào file .ZIP.`
    );
  }

  const tabDef = parseTabDefinition(bundle.tabBuffer);
  const mapBytes = new Uint8Array(bundle.mapBuffer);
  const mapView = new DataView(bundle.mapBuffer);
  const mapHdr = parseMapBinaryHeader(mapBytes, mapView);

  const idView = new DataView(bundle.idBuffer);
  const numIdEntries = Math.floor(bundle.idBuffer.byteLength / 4);

  const datRows = bundle.datBuffer
    ? parseDbfOrDatBinary(bundle.datBuffer, {
        charsetHint: tabDef.charset,
        tabFields: tabDef.fields,
      })
    : [];

  const features: any[] = [];
  for (let i = 0; i < numIdEntries; i++) {
    const ptr = idView.getInt32(i * 4, true);
    if (ptr <= 0 || ptr >= mapBytes.length) continue;

    const geometry = decodeMapObjectGeometry(mapBytes, mapView, ptr, mapHdr);
    if (!geometry) continue;

    const props = datRows[i] ? { ...datRows[i] } : { RowID: i + 1 };
    features.push({
      type: 'Feature',
      id: `tab_${i + 1}`,
      geometry,
      properties: props,
    });
  }

  if (features.length === 0) {
    throw new Error(
      `Không đọc được đối tượng hình học nào từ bộ file MapInfo "${bundle.baseName}".`
    );
  }

  const tabCrs = parseMapInfoCoordSys(tabDef.coordSysLine);
  const embeddedCrs = tabCrs ?? mapHdr.embeddedCrs;

  const rawFc = normalizeFeatureCollection({
    type: 'FeatureCollection',
    features,
  });

  const converted = convertFeatureCollectionToWgs84(rawFc, {
    ...crsOptions,
    embeddedCrs: embeddedCrs ?? crsOptions?.embeddedCrs,
  });

  return {
    name: bundle.baseName,
    format: 'tab',
    data: normalizeFeatureCollection(converted.data),
    vn2000Meta: converted.vn2000Meta,
  };
}

// ---------------------------------------------------------------------------
// MapInfo Interchange Format (.MIF + .MID) Parser
// ---------------------------------------------------------------------------

function splitMidCsvLine(line: string, delimiter: string): string[] {
  const out: string[] = [];
  let cur = '';
  let inQuotes = false;
  for (let i = 0; i < line.length; i++) {
    const ch = line[i];
    if (ch === '"') {
      if (inQuotes && line[i + 1] === '"') {
        cur += '"';
        i++;
      } else {
        inQuotes = !inQuotes;
      }
    } else if (ch === delimiter && !inQuotes) {
      out.push(cur);
      cur = '';
    } else {
      cur += ch;
    }
  }
  out.push(cur);
  return out;
}

export function parseMapInfoMifGroup(
  bundle: MapInfoMifBundle,
  crsOptions?: Vn2000ResolveOptions
): ParsedMapInfoResult {
  const mifText = decodeVietnameseBytes(new Uint8Array(bundle.mifBuffer));
  const midLines = bundle.midBuffer
    ? decodeVietnameseBytes(new Uint8Array(bundle.midBuffer))
        .split(/\r?\n/)
        .filter((l) => l.length > 0)
    : [];

  const lines = mifText.split(/\r?\n/);
  let delimiter = '\t';
  let coordSysLine: string | null = null;
  const columns: { name: string; type: string }[] = [];

  let idx = 0;
  let inData = false;

  while (idx < lines.length) {
    const raw = lines[idx].trim();
    idx++;
    if (!raw) continue;
    const upper = raw.toUpperCase();

    if (upper.startsWith('DELIMITER')) {
      const dm = raw.match(/"(.)"/);
      if (dm) delimiter = dm[1];
      else delimiter = ',';
    } else if (upper.startsWith('COORDSYS')) {
      coordSysLine = raw;
    } else if (upper.startsWith('COLUMNS')) {
      const nCols = parseInt(raw.split(/\s+/)[1] || '0', 10);
      for (let c = 0; c < nCols && idx < lines.length; c++) {
        const cLine = lines[idx++].trim();
        if (!cLine) {
          c--;
          continue;
        }
        const parts = cLine.split(/\s+/);
        columns.push({ name: parts[0], type: (parts[1] || 'char').toLowerCase() });
      }
    } else if (upper === 'DATA') {
      inData = true;
      break;
    }
  }

  // If midBuffer used comma delimiter by default when DELIMITER wasn't specified in MIF
  if (!mifText.toUpperCase().includes('DELIMITER') && midLines.length > 0 && midLines[0].includes(',') && !midLines[0].includes('\t')) {
    delimiter = ',';
  }

  const features: any[] = [];
  let recIdx = 0;

  const nextNonEmpty = (): string | null => {
    while (idx < lines.length) {
      const l = lines[idx++].trim();
      if (!l) continue;
      const u = l.toUpperCase();
      if (
        u.startsWith('PEN') ||
        u.startsWith('BRUSH') ||
        u.startsWith('SYMBOL') ||
        u.startsWith('FONT') ||
        u.startsWith('CENTER') ||
        u.startsWith('SMOOTH') ||
        u.startsWith('JUSTIFY') ||
        u.startsWith('SPACING') ||
        u.startsWith('LABEL') ||
        u.startsWith('ANGLE')
      ) {
        continue;
      }
      return l;
    }
    return null;
  };

  while (inData && idx < lines.length) {
    const l = nextNonEmpty();
    if (!l) break;
    const tokens = l.split(/\s+/);
    const kw = tokens[0].toUpperCase();
    let geom: Geometry | null = null;

    if (kw === 'NONE') {
      recIdx++;
      continue;
    } else if (kw === 'POINT' && tokens.length >= 3) {
      geom = { type: 'Point', coordinates: [parseFloat(tokens[1]), parseFloat(tokens[2])] };
    } else if (kw === 'LINE' && tokens.length >= 5) {
      geom = {
        type: 'LineString',
        coordinates: [
          [parseFloat(tokens[1]), parseFloat(tokens[2])],
          [parseFloat(tokens[3]), parseFloat(tokens[4])],
        ],
      };
    } else if (kw === 'PLINE') {
      let nSections = 1;
      let explicitCount: number | null = null;
      if (tokens[1]?.toUpperCase() === 'MULTIPLE') {
        nSections = parseInt(tokens[2] || '1', 10);
      } else if (tokens[1]) {
        explicitCount = parseInt(tokens[1], 10);
      }
      const secs: Position[][] = [];
      for (let s = 0; s < nSections; s++) {
        const cnt =
          s === 0 && explicitCount !== null
            ? explicitCount
            : parseInt(nextNonEmpty() || '0', 10);
        const pts: Position[] = [];
        for (let p = 0; p < cnt && idx < lines.length; p++) {
          const pl = lines[idx++].trim();
          if (!pl) {
            p--;
            continue;
          }
          const xy = pl.split(/\s+/);
          pts.push([parseFloat(xy[0]), parseFloat(xy[1])]);
        }
        if (pts.length >= 2) secs.push(pts);
      }
      if (secs.length === 1) geom = { type: 'LineString', coordinates: secs[0] };
      else if (secs.length > 1) geom = { type: 'MultiLineString', coordinates: secs };
    } else if (kw === 'REGION') {
      const nPolys = parseInt(tokens[1] || '1', 10);
      const rings: Position[][] = [];
      for (let r = 0; r < nPolys; r++) {
        const cnt = parseInt(nextNonEmpty() || '0', 10);
        const pts: Position[] = [];
        for (let p = 0; p < cnt && idx < lines.length; p++) {
          const pl = lines[idx++].trim();
          if (!pl) {
            p--;
            continue;
          }
          const xy = pl.split(/\s+/);
          pts.push([parseFloat(xy[0]), parseFloat(xy[1])]);
        }
        if (pts.length >= 3) rings.push(pts);
      }
      geom = buildPolygonGeometryFromSections(rings, []);
    } else if ((kw === 'RECT' || kw === 'ROUNDRECT') && tokens.length >= 5) {
      const x1 = parseFloat(tokens[1]);
      const y1 = parseFloat(tokens[2]);
      const x2 = parseFloat(tokens[3]);
      const y2 = parseFloat(tokens[4]);
      geom = {
        type: 'Polygon',
        coordinates: [[[x1, y1], [x2, y1], [x2, y2], [x1, y2], [x1, y1]]],
      };
    } else if (kw === 'TEXT') {
      // TEXT "string" x1 y1 x2 y2  (or string on next line)
      const coordsLine = tokens.length >= 5 ? l : nextNonEmpty() || '';
      const nums = coordsLine.match(/[-+]?\d+(?:\.\d+)?/g);
      if (nums && nums.length >= 2) {
        geom = { type: 'Point', coordinates: [parseFloat(nums[0]), parseFloat(nums[1])] };
      }
    } else {
      continue;
    }

    if (geom) {
      const props: Record<string, any> = {};
      if (recIdx < midLines.length && columns.length > 0) {
        const vals = splitMidCsvLine(midLines[recIdx], delimiter);
        columns.forEach((col, cIdx) => {
          const rawVal = (vals[cIdx] ?? '').trim();
          if (
            col.type.startsWith('int') ||
            col.type.startsWith('smallint') ||
            col.type.startsWith('decimal') ||
            col.type.startsWith('float')
          ) {
            const n = Number(rawVal);
            props[col.name] = rawVal !== '' && Number.isFinite(n) ? n : rawVal;
          } else {
            props[col.name] = rawVal;
          }
        });
      } else {
        props.RowID = recIdx + 1;
      }

      features.push({
        type: 'Feature',
        id: `mif_${recIdx + 1}`,
        geometry: geom,
        properties: props,
      });
    }
    recIdx++;
  }

  if (features.length === 0) {
    throw new Error(`Không tìm thấy đối tượng hình học nào trong file MapInfo MIF "${bundle.baseName}".`);
  }

  const embeddedCrs = parseMapInfoCoordSys(coordSysLine);
  const rawFc = normalizeFeatureCollection({ type: 'FeatureCollection', features });
  const converted = convertFeatureCollectionToWgs84(rawFc, {
    ...crsOptions,
    embeddedCrs: embeddedCrs ?? crsOptions?.embeddedCrs,
  });

  return {
    name: bundle.baseName,
    format: 'mif',
    data: normalizeFeatureCollection(converted.data),
    vn2000Meta: converted.vn2000Meta,
  };
}

import type { Geometry, Position } from 'geojson';

/**
 * Parses a WKT (Well-Known Text) string into a GeoJSON Geometry
 */
export function parseWkt(wktRaw: string): Geometry | null {
  if (!wktRaw || typeof wktRaw !== 'string') return null;
  // Strip optional SRID=xxxx; prefix (EWKT)
  const wkt = wktRaw.replace(/^SRID=\d+;\s*/i, '').trim();
  const match = wkt.match(/^([A-Z]+)\s*(?:Z|M|ZM)?\s*\((.+)\)$/is);
  if (!match) return null;

  const typeUpper = match[1].toUpperCase();
  const body = match[2].trim();

  const parseCoordPair = (pairStr: string): Position => {
    const nums = pairStr
      .trim()
      .split(/\s+/)
      .map((n) => parseFloat(n));
    return [nums[0], nums[1]];
  };

  const parseCoordList = (listStr: string): Position[] => {
    return listStr
      .replace(/^\(|\)$/g, '')
      .split(',')
      .map(parseCoordPair)
      .filter((c) => Number.isFinite(c[0]) && Number.isFinite(c[1]));
  };

  const splitTopLevelParens = (str: string): string[] => {
    const results: string[] = [];
    let depth = 0;
    let start = -1;
    for (let i = 0; i < str.length; i++) {
      if (str[i] === '(') {
        if (depth === 0) start = i + 1;
        depth++;
      } else if (str[i] === ')') {
        depth--;
        if (depth === 0 && start !== -1) {
          results.push(str.slice(start, i));
          start = -1;
        }
      }
    }
    return results;
  };

  try {
    switch (typeUpper) {
      case 'POINT':
        return {
          type: 'Point',
          coordinates: parseCoordPair(body),
        };
      case 'LINESTRING':
        return {
          type: 'LineString',
          coordinates: parseCoordList(body),
        };
      case 'POLYGON': {
        const rings = splitTopLevelParens(body).map(parseCoordList);
        return {
          type: 'Polygon',
          coordinates: rings.length > 0 ? rings : [parseCoordList(body)],
        };
      }
      case 'MULTIPOINT': {
        const sub = splitTopLevelParens(body);
        const coords = sub.length > 0 ? sub.map(parseCoordPair) : parseCoordList(body);
        return {
          type: 'MultiPoint',
          coordinates: coords,
        };
      }
      case 'MULTILINESTRING': {
        const lines = splitTopLevelParens(body).map(parseCoordList);
        return {
          type: 'MultiLineString',
          coordinates: lines,
        };
      }
      case 'MULTIPOLYGON': {
        const polys = splitTopLevelParens(body).map((polyStr) =>
          splitTopLevelParens(polyStr).map(parseCoordList)
        );
        return {
          type: 'MultiPolygon',
          coordinates: polys,
        };
      }
      default:
        return null;
    }
  } catch {
    return null;
  }
}

/**
 * Converts a GeoJSON Geometry into a WKT string
 */
export function geometryToWkt(geom: Geometry | null | undefined): string {
  if (!geom) return '';
  const fmtPos = (p: Position) => `${p[0]} ${p[1]}`;
  const fmtRing = (ring: Position[]) => `(${ring.map(fmtPos).join(', ')})`;

  switch (geom.type) {
    case 'Point':
      return `POINT (${fmtPos(geom.coordinates)})`;
    case 'LineString':
      return `LINESTRING ${fmtRing(geom.coordinates)}`;
    case 'Polygon':
      return `POLYGON (${geom.coordinates.map(fmtRing).join(', ')})`;
    case 'MultiPoint':
      return `MULTIPOINT (${geom.coordinates.map((p) => `(${fmtPos(p)})`).join(', ')})`;
    case 'MultiLineString':
      return `MULTILINESTRING (${geom.coordinates.map(fmtRing).join(', ')})`;
    case 'MultiPolygon':
      return `MULTIPOLYGON (${geom.coordinates
        .map((poly) => `(${poly.map(fmtRing).join(', ')})`)
        .join(', ')})`;
    case 'GeometryCollection':
      return `GEOMETRYCOLLECTION (${geom.geometries.map(geometryToWkt).join(', ')})`;
    default:
      return '';
  }
}

/**
 * Parses a WKB / EWKB / GeoPackage Binary Geometry Uint8Array into a GeoJSON Geometry
 */
export function parseWkbOrGpkgBinary(bytes: Uint8Array): { geometry: Geometry | null; srsId?: number } {
  if (!bytes || bytes.byteLength < 5) return { geometry: null };

  let offset = 0;
  let srsId: number | undefined;

  // Check for GeoPackage Binary Header magic 'GP' (0x47, 0x50)
  if (bytes[0] === 0x47 && bytes[1] === 0x50) {
    const flags = bytes[3];
    const littleEndianHeader = (flags & 0x01) === 1;
    const envelopeType = (flags >> 1) & 0x07;
    const view = new DataView(bytes.buffer, bytes.byteOffset, bytes.byteLength);
    srsId = view.getInt32(4, littleEndianHeader);

    let envelopeBytes = 0;
    if (envelopeType === 1) envelopeBytes = 32; // [minx, maxx, miny, maxy]
    else if (envelopeType === 2 || envelopeType === 3) envelopeBytes = 48;
    else if (envelopeType === 4) envelopeBytes = 64;

    offset = 8 + envelopeBytes;
  }

  if (offset >= bytes.byteLength) return { geometry: null, srsId };

  const view = new DataView(bytes.buffer, bytes.byteOffset, bytes.byteLength);

  function readGeometry(): Geometry | null {
    if (offset + 5 > bytes.byteLength) return null;
    const byteOrder = view.getUint8(offset);
    offset += 1;
    const le = byteOrder === 1;

    let rawType = view.getUint32(offset, le);
    offset += 4;

    // Handle EWKB / ISO Z/M/SRID flags
    const hasSrid = (rawType & 0x20000000) !== 0;
    let hasZ = (rawType & 0x80000000) !== 0;
    let hasM = (rawType & 0x40000000) !== 0;

    if (hasSrid) {
      srsId = view.getInt32(offset, le);
      offset += 4;
    }

    let baseType = rawType & 0x0fffffff;
    if (baseType >= 1000 && baseType < 2000) {
      hasZ = true;
      baseType -= 1000;
    } else if (baseType >= 2000 && baseType < 3000) {
      hasM = true;
      baseType -= 2000;
    } else if (baseType >= 3000 && baseType < 4000) {
      hasZ = true;
      hasM = true;
      baseType -= 3000;
    }

    const dims = 2 + (hasZ ? 1 : 0) + (hasM ? 1 : 0);

    const readPointCoords = (): Position => {
      const x = view.getFloat64(offset, le);
      const y = view.getFloat64(offset + 8, le);
      offset += dims * 8;
      return [x, y];
    };

    const readLinearRing = (): Position[] => {
      const numPoints = view.getUint32(offset, le);
      offset += 4;
      const pts: Position[] = [];
      for (let i = 0; i < numPoints; i++) {
        pts.push(readPointCoords());
      }
      return pts;
    };

    switch (baseType) {
      case 1: // Point
        return {
          type: 'Point',
          coordinates: readPointCoords(),
        };
      case 2: // LineString
        return {
          type: 'LineString',
          coordinates: readLinearRing(),
        };
      case 3: {
        // Polygon
        const numRings = view.getUint32(offset, le);
        offset += 4;
        const rings: Position[][] = [];
        for (let r = 0; r < numRings; r++) {
          rings.push(readLinearRing());
        }
        return {
          type: 'Polygon',
          coordinates: rings,
        };
      }
      case 4: {
        // MultiPoint
        const num = view.getUint32(offset, le);
        offset += 4;
        const pts: Position[] = [];
        for (let i = 0; i < num; i++) {
          const g = readGeometry();
          if (g && g.type === 'Point') pts.push(g.coordinates);
        }
        return {
          type: 'MultiPoint',
          coordinates: pts,
        };
      }
      case 5: {
        // MultiLineString
        const num = view.getUint32(offset, le);
        offset += 4;
        const lines: Position[][] = [];
        for (let i = 0; i < num; i++) {
          const g = readGeometry();
          if (g && g.type === 'LineString') lines.push(g.coordinates);
        }
        return {
          type: 'MultiLineString',
          coordinates: lines,
        };
      }
      case 6: {
        // MultiPolygon
        const num = view.getUint32(offset, le);
        offset += 4;
        const polys: Position[][][] = [];
        for (let i = 0; i < num; i++) {
          const g = readGeometry();
          if (g && g.type === 'Polygon') polys.push(g.coordinates);
        }
        return {
          type: 'MultiPolygon',
          coordinates: polys,
        };
      }
      default:
        return null;
    }
  }

  try {
    return { geometry: readGeometry(), srsId };
  } catch {
    return { geometry: null, srsId };
  }
}

/**
 * Encodes a GeoJSON Geometry into a raw WKB Uint8Array (Little Endian)
 */
export function geometryToWkbBytes(geom: Geometry | null | undefined): Uint8Array {
  if (!geom) return new Uint8Array(0);
  const chunks: number[] = [];

  const pushByte = (b: number) => chunks.push(b & 0xff);
  const pushUint32LE = (val: number) => {
    const buf = new ArrayBuffer(4);
    new DataView(buf).setUint32(0, val, true);
    new Uint8Array(buf).forEach((b) => chunks.push(b));
  };
  const pushFloat64LE = (val: number) => {
    const buf = new ArrayBuffer(8);
    new DataView(buf).setFloat64(0, val, true);
    new Uint8Array(buf).forEach((b) => chunks.push(b));
  };

  function writeGeom(g: Geometry) {
    pushByte(1); // Little Endian
    switch (g.type) {
      case 'Point':
        pushUint32LE(1);
        pushFloat64LE(g.coordinates[0] ?? 0);
        pushFloat64LE(g.coordinates[1] ?? 0);
        break;
      case 'LineString':
        pushUint32LE(2);
        pushUint32LE(g.coordinates.length);
        for (const pt of g.coordinates) {
          pushFloat64LE(pt[0] ?? 0);
          pushFloat64LE(pt[1] ?? 0);
        }
        break;
      case 'Polygon':
        pushUint32LE(3);
        pushUint32LE(g.coordinates.length);
        for (const ring of g.coordinates) {
          pushUint32LE(ring.length);
          for (const pt of ring) {
            pushFloat64LE(pt[0] ?? 0);
            pushFloat64LE(pt[1] ?? 0);
          }
        }
        break;
      case 'MultiPoint':
        pushUint32LE(4);
        pushUint32LE(g.coordinates.length);
        for (const pt of g.coordinates) {
          writeGeom({ type: 'Point', coordinates: pt });
        }
        break;
      case 'MultiLineString':
        pushUint32LE(5);
        pushUint32LE(g.coordinates.length);
        for (const line of g.coordinates) {
          writeGeom({ type: 'LineString', coordinates: line });
        }
        break;
      case 'MultiPolygon':
        pushUint32LE(6);
        pushUint32LE(g.coordinates.length);
        for (const poly of g.coordinates) {
          writeGeom({ type: 'Polygon', coordinates: poly });
        }
        break;
      case 'GeometryCollection':
        pushUint32LE(7);
        pushUint32LE(g.geometries.length);
        for (const sub of g.geometries) {
          writeGeom(sub);
        }
        break;
    }
  }

  writeGeom(geom);
  return new Uint8Array(chunks);
}

/**
 * Encodes a GeoJSON Geometry into OGC GeoPackage Binary format ('GP' header + envelope + WKB)
 */
export function geometryToGpkgBinary(
  geom: Geometry | null | undefined,
  srsId = 4326
): Uint8Array {
  const wkb = geometryToWkbBytes(geom);
  if (wkb.byteLength === 0 || !geom) return new Uint8Array(0);

  let minX = Infinity;
  let minY = Infinity;
  let maxX = -Infinity;
  let maxY = -Infinity;

  const visitCoord = (pt: Position) => {
    const x = pt[0] ?? 0;
    const y = pt[1] ?? 0;
    if (x < minX) minX = x;
    if (y < minY) minY = y;
    if (x > maxX) maxX = x;
    if (y > maxY) maxY = y;
  };

  const visitGeom = (g: Geometry) => {
    switch (g.type) {
      case 'Point':
        visitCoord(g.coordinates);
        break;
      case 'MultiPoint':
      case 'LineString':
        g.coordinates.forEach(visitCoord);
        break;
      case 'MultiLineString':
      case 'Polygon':
        g.coordinates.forEach((r) => r.forEach(visitCoord));
        break;
      case 'MultiPolygon':
        g.coordinates.forEach((p) => p.forEach((r) => r.forEach(visitCoord)));
        break;
      case 'GeometryCollection':
        g.geometries.forEach(visitGeom);
        break;
    }
  };

  visitGeom(geom);
  const hasEnvelope = Number.isFinite(minX) && Number.isFinite(minY);
  const headerLen = hasEnvelope ? 40 : 8; // 8-byte GP header + optional 32-byte XY envelope
  const out = new Uint8Array(headerLen + wkb.byteLength);
  const view = new DataView(out.buffer);

  out[0] = 0x47; // 'G'
  out[1] = 0x50; // 'P'
  out[2] = 0x00; // Version 0
  // Flags: bit 0 = 1 (little-endian), bits 1..3 = envelope indicator (1 = [minX,maxX,minY,maxY], 0 = none)
  out[3] = hasEnvelope ? 0x03 : 0x01;
  view.setInt32(4, srsId, true);

  if (hasEnvelope) {
    view.setFloat64(8, minX, true);
    view.setFloat64(16, maxX, true);
    view.setFloat64(24, minY, true);
    view.setFloat64(32, maxY, true);
  }

  out.set(wkb, headerLen);
  return out;
}

import JSZip from 'jszip';
import type { GisFeature } from '../../types/gis';
import type { Position } from 'geojson';

/**
 * Pure browser-native Esri Shapefile (.shp, .shx, .dbf, .prj, .cpg) generator packed into a .zip
 * Supports UTF-8 Vietnamese attribute strings via .cpg = UTF-8 and multi-layer packs.
 */
export async function generateMultiLayerShapefileZip(
  layerEntries: { name: string; features: GisFeature[] }[],
  crsCode: string
): Promise<Blob> {
  const zip = new JSZip();
  const usedPrefixes = new Set<string>();

  for (let lIdx = 0; lIdx < layerEntries.length; lIdx++) {
    const entry = layerEntries[lIdx];
    const baseClean =
      entry.name
        .normalize('NFD')
        .replace(/[\u0300-\u036f]/g, '')
        .replace(/đ/g, 'd')
        .replace(/Đ/g, 'D')
        .replace(/[^a-zA-Z0-9_-]/g, '_')
        .replace(/^_+|_+$/g, '') || `layer_${lIdx + 1}`;

    let safeBase = baseClean;
    let dup = 2;
    while (usedPrefixes.has(safeBase.toLowerCase())) {
      safeBase = `${baseClean}_${dup++}`;
    }
    usedPrefixes.add(safeBase.toLowerCase());

    // Explode MultiPoint into individual Point features so zero coordinates are lost
    const expandedPoints: GisFeature[] = [];
    for (const f of entry.features) {
      if (f.geometry?.type === 'Point') {
        expandedPoints.push(f);
      } else if (f.geometry?.type === 'MultiPoint') {
        f.geometry.coordinates.forEach((pt, pIdx) => {
          expandedPoints.push({
            ...f,
            id: `${f.id}_pt_${pIdx}`,
            geometry: { type: 'Point', coordinates: pt },
          });
        });
      }
    }

    const lines = entry.features.filter(
      (f) => f.geometry?.type === 'LineString' || f.geometry?.type === 'MultiLineString'
    );
    const polygons = entry.features.filter(
      (f) => f.geometry?.type === 'Polygon' || f.geometry?.type === 'MultiPolygon'
    );

    const groups: { suffix: string; shpType: number; list: GisFeature[] }[] = [];
    if (expandedPoints.length > 0) groups.push({ suffix: '_point', shpType: 1, list: expandedPoints });
    if (lines.length > 0) groups.push({ suffix: '_line', shpType: 3, list: lines });
    if (polygons.length > 0) groups.push({ suffix: '_polygon', shpType: 5, list: polygons });

    for (const grp of groups) {
      const filePrefix = groups.length === 1 ? safeBase : `${safeBase}${grp.suffix}`;
      const { shpBuffer, shxBuffer } = buildShpAndShx(grp.list, grp.shpType);
      const dbfBuffer = buildDbf(grp.list);
      const prjText = getWktPrjForCrs(crsCode);

      zip.file(`${filePrefix}.shp`, shpBuffer);
      zip.file(`${filePrefix}.shx`, shxBuffer);
      zip.file(`${filePrefix}.dbf`, dbfBuffer);
      zip.file(`${filePrefix}.prj`, prjText);
      zip.file(`${filePrefix}.cpg`, 'UTF-8');
    }
  }

  return await zip.generateAsync({ type: 'blob' });
}

function buildShpAndShx(
  features: GisFeature[],
  shpType: number // 1 = Point, 3 = PolyLine, 5 = Polygon
): { shpBuffer: ArrayBuffer; shxBuffer: ArrayBuffer } {
  const recordBuffers: ArrayBuffer[] = [];
  let minX = Infinity;
  let minY = Infinity;
  let maxX = -Infinity;
  let maxY = -Infinity;

  const updateBounds = (x: number, y: number) => {
    if (x < minX) minX = x;
    if (y < minY) minY = y;
    if (x > maxX) maxX = x;
    if (y > maxY) maxY = y;
  };

  for (const feat of features) {
    const g = feat.geometry;
    if (!g) continue;

    if (shpType === 1) {
      const pt = g.type === 'Point' ? g.coordinates : [0, 0];
      const x = pt[0] ?? 0;
      const y = pt[1] ?? 0;
      updateBounds(x, y);

      const content = new ArrayBuffer(20);
      const v = new DataView(content);
      v.setInt32(0, 1, true);
      v.setFloat64(4, x, true);
      v.setFloat64(12, y, true);
      recordBuffers.push(content);
    } else {
      let parts: Position[][] = [];
      if (g.type === 'LineString') {
        parts = [g.coordinates];
      } else if (g.type === 'MultiLineString' || g.type === 'Polygon') {
        parts = g.coordinates;
      } else if (g.type === 'MultiPolygon') {
        for (const poly of g.coordinates) {
          parts.push(...poly);
        }
      }

      parts = parts.filter((r) => r.length >= 2);
      const numParts = parts.length;
      const allPts: Position[] = [];
      const partStartIndices: number[] = [];

      let rMinX = Infinity,
        rMinY = Infinity,
        rMaxX = -Infinity,
        rMaxY = -Infinity;

      for (const ring of parts) {
        partStartIndices.push(allPts.length);
        for (const pt of ring) {
          const x = pt[0] ?? 0;
          const y = pt[1] ?? 0;
          allPts.push([x, y]);
          updateBounds(x, y);
          if (x < rMinX) rMinX = x;
          if (y < rMinY) rMinY = y;
          if (x > rMaxX) rMaxX = x;
          if (y > rMaxY) rMaxY = y;
        }
      }

      const numPoints = allPts.length;
      const byteLength = 44 + 4 * numParts + 16 * numPoints;
      const content = new ArrayBuffer(byteLength);
      const v = new DataView(content);

      v.setInt32(0, shpType, true);
      v.setFloat64(4, Number.isFinite(rMinX) ? rMinX : 0, true);
      v.setFloat64(12, Number.isFinite(rMinY) ? rMinY : 0, true);
      v.setFloat64(20, Number.isFinite(rMaxX) ? rMaxX : 0, true);
      v.setFloat64(28, Number.isFinite(rMaxY) ? rMaxY : 0, true);
      v.setInt32(36, numParts, true);
      v.setInt32(40, numPoints, true);

      let offset = 44;
      for (const pIdx of partStartIndices) {
        v.setInt32(offset, pIdx, true);
        offset += 4;
      }
      for (const pt of allPts) {
        v.setFloat64(offset, pt[0], true);
        v.setFloat64(offset + 8, pt[1], true);
        offset += 16;
      }

      recordBuffers.push(content);
    }
  }

  if (!Number.isFinite(minX)) {
    minX = minY = maxX = maxY = 0;
  }

  const totalRecordBytes = recordBuffers.reduce((acc, b) => acc + 8 + b.byteLength, 0);
  const shpByteLength = 100 + totalRecordBytes;
  const shxByteLength = 100 + recordBuffers.length * 8;

  const shpBuffer = new ArrayBuffer(shpByteLength);
  const shxBuffer = new ArrayBuffer(shxByteLength);
  const shpView = new DataView(shpBuffer);
  const shxView = new DataView(shxBuffer);

  const writeHeader = (view: DataView, fileLenWords: number) => {
    view.setInt32(0, 9994, false);
    view.setInt32(24, fileLenWords, false);
    view.setInt32(28, 1000, true);
    view.setInt32(32, shpType, true);
    view.setFloat64(36, minX, true);
    view.setFloat64(44, minY, true);
    view.setFloat64(52, maxX, true);
    view.setFloat64(60, maxY, true);
  };

  writeHeader(shpView, shpByteLength / 2);
  writeHeader(shxView, shxByteLength / 2);

  let shpOffset = 100;
  let shxOffset = 100;

  recordBuffers.forEach((rec, idx) => {
    const contentWords = rec.byteLength / 2;

    shxView.setInt32(shxOffset, shpOffset / 2, false);
    shxView.setInt32(shxOffset + 4, contentWords, false);
    shxOffset += 8;

    shpView.setInt32(shpOffset, idx + 1, false);
    shpView.setInt32(shpOffset + 4, contentWords, false);
    new Uint8Array(shpBuffer, shpOffset + 8, rec.byteLength).set(new Uint8Array(rec));
    shpOffset += 8 + rec.byteLength;
  });

  return { shpBuffer, shxBuffer };
}

function buildDbf(features: GisFeature[]): ArrayBuffer {
  const encoder = new TextEncoder();
  const rawKeys = new Set<string>();
  for (const f of features) {
    if (f.properties) {
      Object.keys(f.properties).forEach((k) => {
        if (k !== '__geogis_id') rawKeys.add(k);
      });
    }
  }
  const fields = Array.from(rawKeys);
  if (fields.length === 0) fields.push('ID');

  const usedDbfNames = new Set<string>();
  const fieldDefs = fields.map((name, idx) => {
    const baseAscii =
      name
        .normalize('NFD')
        .replace(/[\u0300-\u036f]/g, '')
        .replace(/đ/g, 'd')
        .replace(/Đ/g, 'D')
        .replace(/[^a-zA-Z0-9_]/g, '_')
        .toUpperCase() || `FLD_${idx + 1}`;

    let candidate = baseAscii.slice(0, 10);
    let suffix = 2;
    while (usedDbfNames.has(candidate)) {
      const sfx = `_${suffix++}`;
      candidate = `${baseAscii.slice(0, 10 - sfx.length)}${sfx}`;
    }
    usedDbfNames.add(candidate);

    return {
      original: name,
      dbfName: candidate,
      size: 160, // 160 bytes UTF-8 character field
    };
  });

  const numRecords = features.length;
  const headerBytes = 32 + fieldDefs.length * 32 + 1;
  const recordBytes = 1 + fieldDefs.reduce((s, f) => s + f.size, 0);
  const totalBytes = headerBytes + numRecords * recordBytes + 1;

  const buffer = new ArrayBuffer(totalBytes);
  const view = new DataView(buffer);
  const uint8 = new Uint8Array(buffer);

  view.setUint8(0, 0x03);
  const now = new Date();
  view.setUint8(1, now.getFullYear() - 1900);
  view.setUint8(2, now.getMonth() + 1);
  view.setUint8(3, now.getDate());
  view.setUint32(4, numRecords, true);
  view.setUint16(8, headerBytes, true);
  view.setUint16(10, recordBytes, true);

  let offset = 32;
  for (const fd of fieldDefs) {
    const nameBytes = encoder.encode(fd.dbfName);
    uint8.set(nameBytes.slice(0, 10), offset);
    view.setUint8(offset + 11, 0x43); // 'C'
    view.setUint8(offset + 16, fd.size);
    offset += 32;
  }

  view.setUint8(offset, 0x0d);
  offset += 1;

  for (const feat of features) {
    view.setUint8(offset, 0x20);
    offset += 1;
    for (const fd of fieldDefs) {
      const val = feat.properties?.[fd.original];
      const str = val !== null && val !== undefined ? String(val) : '';
      const encoded = encoder.encode(str);
      uint8.fill(0x20, offset, offset + fd.size);
      uint8.set(encoded.slice(0, fd.size), offset);
      offset += fd.size;
    }
  }

  view.setUint8(offset, 0x1a);
  return buffer;
}

function getWktPrjForCrs(crsCode: string): string {
  if (crsCode === 'EPSG:3857') {
    return 'PROJCS["WGS 84 / Pseudo-Mercator",GEOGCS["WGS 84",DATUM["WGS_1984",SPHEROID["WGS 84",6378137,298.257223563]],PRIMEM["Greenwich",0],UNIT["degree",0.0174532925199433]],PROJECTION["Mercator_1SP"],PARAMETER["central_meridian",0],PARAMETER["scale_factor",1],PARAMETER["false_easting",0],PARAMETER["false_northing",0],UNIT["metre",1]]';
  }
  return 'GEOGCS["GCS_WGS_1984",DATUM["D_WGS_1984",SPHEROID["WGS_1984",6378137.0,298.257223563]],PRIMEM["Greenwich",0.0],UNIT["Degree",0.0174532925199433]]';
}

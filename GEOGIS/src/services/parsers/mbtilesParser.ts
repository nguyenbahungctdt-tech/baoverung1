import type { Database } from 'sql.js';
import maplibregl from 'maplibre-gl';
import type { GisFeatureCollection, RasterLayerConfig } from '../../types/gis';
import { normalizeFeatureCollection } from '../../store/useGisStore';
import { getSqlJs } from '../sqlLoader';

export interface ParsedMbtilesResult {
  name: string;
  data: GisFeatureCollection;
  raster: RasterLayerConfig;
}

// 1x1 transparent PNG fallback so MapLibre never throws errors on out-of-coverage edge tiles
const TRANSPARENT_PNG_1X1 = Uint8Array.from([
  0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a, 0x00, 0x00, 0x00, 0x0d, 0x49, 0x48, 0x44, 0x52,
  0x00, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x01, 0x08, 0x06, 0x00, 0x00, 0x00, 0x1f, 0x15, 0xc4,
  0x89, 0x00, 0x00, 0x00, 0x0a, 0x49, 0x44, 0x41, 0x54, 0x78, 0x9c, 0x63, 0x00, 0x01, 0x00, 0x00,
  0x05, 0x00, 0x01, 0x0d, 0x0a, 0x2d, 0xb4, 0x00, 0x00, 0x00, 0x00, 0x49, 0x45, 0x4e, 0x44, 0xae,
  0x42, 0x60, 0x82,
]);

const mbtilesDbRegistry = new Map<string, Database>();
let protocolRegistered = false;

export function ensureMbtilesProtocolRegistered(): void {
  if (protocolRegistered || typeof window === 'undefined') return;
  protocolRegistered = true;

  maplibregl.addProtocol('mbtiles', async (params) => {
    // URL format: mbtiles://{mbtilesId}/{z}/{x}/{y}
    const clean = params.url.replace(/^mbtiles:\/\//i, '');
    const parts = clean.split('/');
    const mbtilesId = parts[0];
    const z = parseInt(parts[1], 10);
    const x = parseInt(parts[2], 10);
    const y = parseInt(parts[3], 10);

    const db = mbtilesDbRegistry.get(mbtilesId);
    if (!db || !Number.isFinite(z) || !Number.isFinite(x) || !Number.isFinite(y)) {
      return { data: TRANSPARENT_PNG_1X1.slice().buffer };
    }

    // MBTiles stores tiles in OSGeo TMS scheme (origin at bottom-left)
    const tmsY = (1 << z) - 1 - y;

    try {
      const stmt = db.prepare(
        'SELECT tile_data FROM tiles WHERE zoom_level = ? AND tile_column = ? AND tile_row = ? LIMIT 1'
      );
      try {
        stmt.bind([z, x, tmsY]);
        if (stmt.step()) {
          const row = stmt.get();
          const tileData = row[0];
          if (tileData instanceof Uint8Array && tileData.byteLength > 0) {
            const copy = new Uint8Array(tileData.byteLength);
            copy.set(tileData);
            return { data: copy.buffer };
          }
        }
      } finally {
        stmt.free();
      }
    } catch {
      // Return transparent tile on missing/corrupt entry
    }

    return { data: TRANSPARENT_PNG_1X1.slice().buffer };
  });
}

export const MBTILES_SESSION_MAX_BYTES = 25 * 1024 * 1024;

export async function ensureMbtilesLayerHydrated(raster?: RasterLayerConfig): Promise<boolean> {
  if (!raster) return false;
  ensureMbtilesProtocolRegistered();
  if (mbtilesDbRegistry.has(raster.mbtilesId)) return true;
  if (!raster.sqliteBytes) return false;

  const raw = raster.sqliteBytes as unknown;
  const bytes =
    raw instanceof Uint8Array
      ? raw
      : ArrayBuffer.isView(raw)
      ? new Uint8Array(raw.buffer, raw.byteOffset, raw.byteLength)
      : raw instanceof ArrayBuffer
      ? new Uint8Array(raw)
      : new Uint8Array(Object.values(raw as Record<string, number>));
  if (bytes.byteLength === 0) return false;

  try {
    const SQL = await getSqlJs();
    const db = new SQL.Database(bytes);
    mbtilesDbRegistry.set(raster.mbtilesId, db);
    return true;
  } catch {
    return false;
  }
}

export function unregisterMbtilesDb(mbtilesId?: string): void {
  if (!mbtilesId) return;
  const db = mbtilesDbRegistry.get(mbtilesId);
  if (db) {
    try {
      db.close();
    } catch {
      // Ignore
    }
    mbtilesDbRegistry.delete(mbtilesId);
  }
}

function tmsTileBoundsToWgs84(
  z: number,
  minX: number,
  maxX: number,
  minTmsY: number,
  maxTmsY: number
): [number, number, number, number] {
  const n = Math.pow(2, z);
  const west = (minX / n) * 360 - 180;
  const east = ((maxX + 1) / n) * 360 - 180;

  // Convert TMS row to XYZ row
  const xyzMaxY = n - 1 - minTmsY; // southern edge uses xyzMaxY + 1
  const xyzMinY = n - 1 - maxTmsY; // northern edge uses xyzMinY

  const tileYToLat = (ty: number) => {
    const rad = Math.atan(Math.sinh(Math.PI * (1 - (2 * ty) / n)));
    return (rad * 180) / Math.PI;
  };

  const south = tileYToLat(xyzMaxY + 1);
  const north = tileYToLat(xyzMinY);
  return [
    Number(west.toFixed(6)),
    Number(south.toFixed(6)),
    Number(east.toFixed(6)),
    Number(north.toFixed(6)),
  ];
}

export async function parseMbtilesFile(file: File): Promise<ParsedMbtilesResult> {
  const baseName = file.name.replace(/\.mbtiles$/i, '');
  const buffer = await file.arrayBuffer();
  const rawBytes = new Uint8Array(buffer);

  const SQL = await getSqlJs();
  const db = new SQL.Database(rawBytes);

  const meta = new Map<string, string>();
  try {
    const metaRes = db.exec('SELECT name, value FROM metadata');
    if (metaRes.length > 0) {
      for (const row of metaRes[0].values) {
        if (row[0] !== null && row[1] !== null) {
          meta.set(String(row[0]).toLowerCase(), String(row[1]));
        }
      }
    }
  } catch {
    // Metadata table optional in some custom MBTiles
  }

  let minzoom = parseInt(meta.get('minzoom') || '', 10);
  let maxzoom = parseInt(meta.get('maxzoom') || '', 10);
  let tileCount = 0;

  try {
    const statRes = db.exec(
      'SELECT MIN(zoom_level), MAX(zoom_level), COUNT(*) FROM tiles'
    );
    if (statRes.length > 0 && statRes[0].values.length > 0) {
      const [dbMinZ, dbMaxZ, dbCnt] = statRes[0].values[0];
      if (!Number.isFinite(minzoom) && dbMinZ !== null) minzoom = Number(dbMinZ);
      if (!Number.isFinite(maxzoom) && dbMaxZ !== null) maxzoom = Number(dbMaxZ);
      if (dbCnt !== null) tileCount = Number(dbCnt);
    }
  } catch {
    db.close();
    throw new Error(`File MBTiles "${file.name}" không chứa bảng "tiles" hợp lệ.`);
  }

  if (tileCount === 0) {
    db.close();
    throw new Error(`File MBTiles "${file.name}" không có ô ảnh bản đồ (0 tiles).`);
  }

  if (!Number.isFinite(minzoom)) minzoom = 0;
  if (!Number.isFinite(maxzoom)) maxzoom = 18;

  const rawFmt = (meta.get('format') || 'png').toLowerCase();
  if (rawFmt.includes('pbf') || rawFmt.includes('mvt')) {
    db.close();
    throw new Error(
      `File MBTiles "${file.name}" ở dạng Vector PBF chưa có style đi kèm; hiện hỗ trợ trực tiếp MBTiles ảnh bản đồ (PNG / JPG / WebP).`
    );
  }
  const format: 'png' | 'jpg' | 'webp' = rawFmt.includes('jpg') || rawFmt.includes('jpeg')
    ? 'jpg'
    : rawFmt.includes('webp')
    ? 'webp'
    : 'png';

  let bounds: [number, number, number, number] | null = null;
  const boundsStr = meta.get('bounds');
  if (boundsStr) {
    const parts = boundsStr.split(',').map((s) => parseFloat(s.trim()));
    if (
      parts.length === 4 &&
      parts.every((n) => Number.isFinite(n)) &&
      Math.abs(parts[0]) <= 180 &&
      Math.abs(parts[2]) <= 180 &&
      Math.abs(parts[1]) <= 90 &&
      Math.abs(parts[3]) <= 90
    ) {
      bounds = [parts[0], parts[1], parts[2], parts[3]];
    }
  }

  if (!bounds) {
    const bRes = db.exec(
      `SELECT MIN(tile_column), MAX(tile_column), MIN(tile_row), MAX(tile_row) FROM tiles WHERE zoom_level = ${maxzoom}`
    );
    if (bRes.length > 0 && bRes[0].values.length > 0) {
      const [minX, maxX, minY, maxY] = bRes[0].values[0].map(Number);
      if ([minX, maxX, minY, maxY].every(Number.isFinite)) {
        bounds = tmsTileBoundsToWgs84(maxzoom, minX, maxX, minY, maxY);
      }
    }
  }

  if (!bounds) {
    bounds = [102.0, 8.0, 110.0, 24.0];
  }

  const mbtilesId = `mbt_${Date.now()}_${Math.random().toString(36).slice(2, 8)}`;
  mbtilesDbRegistry.set(mbtilesId, db);
  ensureMbtilesProtocolRegistered();

  const [west, south, east, north] = bounds;
  const title = meta.get('name') || baseName;
  const description = meta.get('description') || `Bản đồ ảnh MBTiles (${format.toUpperCase()}, Zoom ${minzoom}–${maxzoom}, ${tileCount} tiles)`;

  // Create 1 metadata footprint feature so Attribute Table & BBox helpers work seamlessly
  const footprintFc = normalizeFeatureCollection({
    type: 'FeatureCollection',
    features: [
      {
        type: 'Feature',
        id: `${mbtilesId}_extent`,
        geometry: {
          type: 'Polygon',
          coordinates: [
            [
              [west, south],
              [east, south],
              [east, north],
              [west, north],
              [west, south],
            ],
          ],
        },
        properties: {
          TenBanDo: title,
          DinhDangTile: format.toUpperCase(),
          ZoomMin: minzoom,
          ZoomMax: maxzoom,
          SoLuongTile: tileCount,
          PhamVi: `${south.toFixed(5)}, ${west.toFixed(5)} -> ${north.toFixed(5)}, ${east.toFixed(5)}`,
          MoTa: description,
        },
      },
    ],
  });

  // Persist inline bytes into IndexedDB only when <= 25 MB so reload works smoothly
  const persistedInSession = rawBytes.byteLength <= MBTILES_SESSION_MAX_BYTES;
  const sqliteBytes = persistedInSession ? rawBytes : undefined;

  return {
    name: baseName,
    data: footprintFc,
    raster: {
      mbtilesId,
      format,
      bounds,
      minzoom,
      maxzoom,
      tileCount,
      description,
      fileSizeBytes: rawBytes.byteLength,
      persistedInSession,
      sqliteBytes,
    },
  };
}

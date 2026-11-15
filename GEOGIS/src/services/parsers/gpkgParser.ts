import type { GisFeatureCollection } from '../../types/gis';
import { normalizeFeatureCollection } from '../../store/useGisStore';
import { parseWkbOrGpkgBinary, parseWkt } from './wktWkbUtils';
import { getSqlJs } from '../sqlLoader';
import type { Geometry } from 'geojson';

function mapSrsIdToCode(srsId?: number): string | undefined {
  if (!srsId) return undefined;
  if (srsId === 4326) return 'EPSG:4326';
  if (srsId === 3857) return 'EPSG:3857';
  if (srsId === 32648) return 'EPSG:32648';
  if (srsId === 32649) return 'EPSG:32649';
  return undefined;
}

export async function parseGeoPackageFile(
  file: File
): Promise<{ name: string; rawData: GisFeatureCollection; sourceCrs?: string }[]> {
  const SQL = await getSqlJs();
  const buffer = await file.arrayBuffer();
  const db = new SQL.Database(new Uint8Array(buffer));

  const results: { name: string; rawData: GisFeatureCollection; sourceCrs?: string }[] = [];

  try {
    // 1. Query gpkg_geometry_columns to identify feature tables and their geometry columns
    let geomTables: { tableName: string; geomCol: string; srsId: number }[] = [];

    try {
      const stmt = db.exec(
        `SELECT table_name, column_name, srs_id FROM gpkg_geometry_columns`
      );
      if (stmt.length > 0 && stmt[0].values) {
        geomTables = stmt[0].values.map((row: any[]) => ({
          tableName: String(row[0]),
          geomCol: String(row[1]),
          srsId: Number(row[2] || 4326),
        }));
      }
    } catch {
      // Fallback if gpkg_geometry_columns does not exist
    }

    if (geomTables.length === 0) {
      const tblRes = db.exec(
        `SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'gpkg_%' AND name NOT LIKE 'sqlite_%' AND name NOT LIKE 'rtree_%'`
      );
      if (tblRes.length > 0 && tblRes[0].values) {
        for (const r of tblRes[0].values) {
          geomTables.push({
            tableName: String(r[0]),
            geomCol: 'geom',
            srsId: 4326,
          });
        }
      }
    }

    for (const tbl of geomTables) {
      const safeTable = tbl.tableName.replace(/"/g, '""');
      const queryRes = db.exec(`SELECT * FROM "${safeTable}" LIMIT 25000`);
      if (queryRes.length === 0) continue;

      const { columns, values } = queryRes[0];
      const geomColIdx = columns.findIndex(
        (c: string) =>
          c.toLowerCase() === tbl.geomCol.toLowerCase() ||
          ['geom', 'geometry', 'the_geom', 'shape', 'wkb_geometry'].includes(c.toLowerCase())
      );

      if (geomColIdx === -1) continue;

      const features: any[] = [];
      let detectedSrs = tbl.srsId;

      for (let rIdx = 0; rIdx < values.length; rIdx++) {
        const row = values[rIdx];
        const rawGeom = row[geomColIdx];
        let geometry: Geometry | null = null;

        if (rawGeom instanceof Uint8Array) {
          const parsed = parseWkbOrGpkgBinary(rawGeom);
          geometry = parsed.geometry;
          if (parsed.srsId) detectedSrs = parsed.srsId;
        } else if (typeof rawGeom === 'string') {
          geometry = parseWkt(rawGeom);
        }

        if (geometry) {
          const props: Record<string, any> = {};
          columns.forEach((colName: string, cIdx: number) => {
            if (cIdx !== geomColIdx) {
              const val = row[cIdx];
              if (!(val instanceof Uint8Array)) {
                props[colName] = val;
              }
            }
          });

          features.push({
            type: 'Feature',
            id: `gpkg_${tbl.tableName}_${rIdx + 1}`,
            geometry,
            properties: props,
          });
        }
      }

      if (features.length > 0) {
        results.push({
          name: tbl.tableName,
          rawData: normalizeFeatureCollection({
            type: 'FeatureCollection',
            features,
          }),
          sourceCrs: mapSrsIdToCode(detectedSrs),
        });
      }
    }
  } finally {
    db.close();
  }

  if (results.length === 0) {
    throw new Error('Không tìm thấy bảng dữ liệu hình học hợp lệ nào trong file GeoPackage (.gpkg).');
  }

  return results;
}

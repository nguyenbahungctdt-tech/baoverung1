import * as turf from '@turf/turf';
import type { GisFeature } from '../../types/gis';
import { geometryToGpkgBinary } from '../parsers/wktWkbUtils';
import { getSqlJs } from '../sqlLoader';

const WGS84_WKT =
  'GEOGCS["WGS 84",DATUM["WGS_1984",SPHEROID["WGS 84",6378137,298.257223563,AUTHORITY["EPSG","7030"]],AUTHORITY["EPSG","6326"]],PRIMEM["Greenwich",0,AUTHORITY["EPSG","8901"]],UNIT["degree",0.0174532925199433,AUTHORITY["EPSG","9122"]],AUTHORITY["EPSG","4326"]]';

function sanitizeTableName(rawName: string, index: number, usedNames: Set<string>): string {
  let clean = rawName
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .replace(/đ/g, 'd')
    .replace(/Đ/g, 'D')
    .replace(/[^a-zA-Z0-9_]/g, '_')
    .replace(/^_+|_+$/g, '')
    .toLowerCase();

  if (!clean || /^[0-9]/.test(clean) || clean.startsWith('gpkg_') || clean.startsWith('sqlite_')) {
    clean = `layer_${index + 1}_${clean}`;
  }
  let candidate = clean.slice(0, 50) || `layer_${index + 1}`;
  let suffix = 2;
  while (usedNames.has(candidate)) {
    candidate = `${clean.slice(0, 45)}_${suffix++}`;
  }
  usedNames.add(candidate);
  return candidate;
}

function detectGpkgGeometryType(features: GisFeature[]): string {
  const types = new Set<string>();
  for (const f of features) {
    if (f.geometry?.type) {
      types.add(f.geometry.type.toUpperCase());
    }
  }
  if (types.size === 1) {
    return Array.from(types)[0];
  }
  return 'GEOMETRY';
}

/**
 * Generates an OGC GeoPackage 1.2 (.gpkg) SQLite binary Blob entirely in the browser (EPSG:4326).
 * Supports single or multiple feature layers inside one .gpkg file.
 */
export async function generateGeoPackageBlob(
  layerEntries: { name: string; features: GisFeature[] }[]
): Promise<Blob> {
  const SQL = await getSqlJs();
  const db = new SQL.Database();

  try {
    db.run(`
      PRAGMA application_id = 1196444487;
      PRAGMA user_version = 10200;

      CREATE TABLE gpkg_spatial_ref_sys (
        srs_name TEXT NOT NULL,
        srs_id INTEGER NOT NULL PRIMARY KEY,
        organization TEXT NOT NULL,
        organization_coordsys_id INTEGER NOT NULL,
        definition TEXT NOT NULL,
        description TEXT
      );

      INSERT INTO gpkg_spatial_ref_sys VALUES
        ('Undefined Cartesian SRS', -1, 'NONE', -1, 'undefined', 'undefined cartesian coordinate reference system'),
        ('Undefined Geographic SRS', 0, 'NONE', 0, 'undefined', 'undefined geographic coordinate reference system'),
        ('WGS 84 geodetic', 4326, 'EPSG', 4326, '${WGS84_WKT}', 'WGS 84 geographic 2D');

      CREATE TABLE gpkg_contents (
        table_name TEXT NOT NULL PRIMARY KEY,
        data_type TEXT NOT NULL,
        identifier TEXT UNIQUE,
        description TEXT DEFAULT '',
        last_change DATETIME NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
        min_x DOUBLE,
        min_y DOUBLE,
        max_x DOUBLE,
        max_y DOUBLE,
        srs_id INTEGER,
        CONSTRAINT fk_gc_r_srs_id FOREIGN KEY (srs_id) REFERENCES gpkg_spatial_ref_sys(srs_id)
      );

      CREATE TABLE gpkg_geometry_columns (
        table_name TEXT NOT NULL,
        column_name TEXT NOT NULL,
        geometry_type_name TEXT NOT NULL,
        srs_id INTEGER NOT NULL,
        z TINYINT NOT NULL,
        m TINYINT NOT NULL,
        CONSTRAINT pk_geom_cols PRIMARY KEY (table_name, column_name),
        CONSTRAINT fk_gc_tn FOREIGN KEY (table_name) REFERENCES gpkg_contents(table_name),
        CONSTRAINT fk_gc_srs FOREIGN KEY (srs_id) REFERENCES gpkg_spatial_ref_sys(srs_id)
      );
    `);

    const usedTables = new Set<string>();
    const usedIdentifiers = new Set<string>();
    const isoNow = new Date().toISOString();

    for (let idx = 0; idx < layerEntries.length; idx++) {
      const entry = layerEntries[idx];
      const tableName = sanitizeTableName(entry.name, idx, usedTables);
      const baseIdentifier = (entry.name || tableName).trim() || tableName;
      let identifier = baseIdentifier;
      let idSuffix = 2;
      while (usedIdentifiers.has(identifier.toLowerCase())) {
        identifier = `${baseIdentifier} (${idSuffix++})`;
      }
      usedIdentifiers.add(identifier.toLowerCase());
      const geomType = detectGpkgGeometryType(entry.features);

      // Collect attribute columns safely
      const rawPropKeys = new Set<string>();
      for (const f of entry.features) {
        if (f.properties) {
          for (const k of Object.keys(f.properties)) {
            if (k !== '__geogis_id') rawPropKeys.add(k);
          }
        }
      }

      const usedCols = new Set<string>(['fid', 'geom']);
      const colMappings: { propKey: string; sqlCol: string; sqlType: string }[] = [];

      for (const propKey of rawPropKeys) {
        let baseCol = propKey.replace(/"/g, '').trim() || 'col';
        let sqlCol = baseCol;
        let cSuffix = 2;
        while (usedCols.has(sqlCol.toLowerCase())) {
          sqlCol = `${baseCol}_${cSuffix++}`;
        }
        usedCols.add(sqlCol.toLowerCase());

        // Detect numeric vs text column
        let isNumeric = true;
        let hasSample = false;
        for (const f of entry.features) {
          const v = f.properties?.[propKey];
          if (v !== null && v !== undefined && v !== '') {
            hasSample = true;
            if (typeof v !== 'number') {
              isNumeric = false;
              break;
            }
          }
        }

        colMappings.push({
          propKey,
          sqlCol,
          sqlType: hasSample && isNumeric ? 'REAL' : 'TEXT',
        });
      }

      const colDefsSql = colMappings
        .map((c) => `"${c.sqlCol}" ${c.sqlType}`)
        .join(', ');

      db.run(
        `CREATE TABLE "${tableName}" (
          "fid" INTEGER PRIMARY KEY AUTOINCREMENT,
          "geom" ${geomType}${colDefsSql ? ', ' + colDefsSql : ''}
        );`
      );

      let minX = -180,
        minY = -90,
        maxX = 180,
        maxY = 90;
      if (entry.features.length > 0) {
        try {
          const bbox = turf.bbox({
            type: 'FeatureCollection',
            features: entry.features as any,
          });
          if (bbox && bbox.every((n) => Number.isFinite(n))) {
            [minX, minY, maxX, maxY] = bbox;
          }
        } catch {
          // Keep default world bounds
        }
      }

      db.run(
        `INSERT INTO gpkg_contents (table_name, data_type, identifier, description, last_change, min_x, min_y, max_x, max_y, srs_id)
         VALUES (?, 'features', ?, 'Exported by Bao Ve Rung (BVR)', ?, ?, ?, ?, ?, 4326);`,
        [tableName, identifier, isoNow, minX, minY, maxX, maxY]
      );

      db.run(
        `INSERT INTO gpkg_geometry_columns (table_name, column_name, geometry_type_name, srs_id, z, m)
         VALUES (?, 'geom', ?, 4326, 0, 0);`,
        [tableName, geomType]
      );

      if (entry.features.length > 0) {
        const quotedCols = ['"geom"', ...colMappings.map((c) => `"${c.sqlCol}"`)].join(', ');
        const placeholders = ['?', ...colMappings.map(() => '?')].join(', ');

        db.run('BEGIN TRANSACTION;');
        const insertStmt = db.prepare(
          `INSERT INTO "${tableName}" (${quotedCols}) VALUES (${placeholders});`
        );
        try {
          for (const feat of entry.features) {
            if (!feat.geometry) continue;
            const gpkgBytes = geometryToGpkgBinary(feat.geometry, 4326);
            const rowValues: any[] = [gpkgBytes];

            for (const cm of colMappings) {
              const rawVal = feat.properties?.[cm.propKey];
              if (rawVal === null || rawVal === undefined) {
                rowValues.push(null);
              } else if (cm.sqlType === 'REAL' && typeof rawVal === 'number') {
                rowValues.push(rawVal);
              } else {
                rowValues.push(String(rawVal));
              }
            }

            insertStmt.bind(rowValues);
            insertStmt.step();
            insertStmt.reset();
          }
        } finally {
          insertStmt.free();
        }
        db.run('COMMIT;');
      }
    }

    const exportedBytes: Uint8Array = db.export();
    const copy = new Uint8Array(exportedBytes.byteLength);
    copy.set(exportedBytes);
    return new Blob([copy], { type: 'application/geopackage+sqlite3' });
  } finally {
    db.close();
  }
}

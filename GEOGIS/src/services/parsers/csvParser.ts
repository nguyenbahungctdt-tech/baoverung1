import Papa from 'papaparse';
import type { GisFeatureCollection } from '../../types/gis';
import { normalizeFeatureCollection } from '../../store/useGisStore';
import { parseWkt } from './wktWkbUtils';
import type { Geometry } from 'geojson';

const LNG_CANDIDATES = ['lng', 'lon', 'longitude', 'x', 'kinh_do', 'kinhdo', 'east', 'easting'];
const LAT_CANDIDATES = ['lat', 'latitude', 'y', 'vi_do', 'vido', 'north', 'northing'];
const WKT_CANDIDATES = ['wkt', 'geom', 'geometry', 'the_geom', 'shape'];

export function convertTabularRowsToGeoJson(
  rows: Record<string, any>[],
  prefix = 'row'
): GisFeatureCollection {
  if (!rows || rows.length === 0) {
    throw new Error('Bảng dữ liệu trống hoặc không có dòng nào.');
  }

  const headers = Object.keys(rows[0]);
  const lowerMap = new Map<string, string>();
  headers.forEach((h) => lowerMap.set(h.trim().toLowerCase(), h));

  // 1. Check if there is a WKT geometry column
  let wktCol: string | undefined;
  for (const cand of WKT_CANDIDATES) {
    if (lowerMap.has(cand)) {
      wktCol = lowerMap.get(cand);
      break;
    }
  }

  // 2. Otherwise find X/Lng and Y/Lat columns
  let lngCol: string | undefined;
  let latCol: string | undefined;

  for (const cand of LNG_CANDIDATES) {
    if (lowerMap.has(cand)) {
      lngCol = lowerMap.get(cand);
      break;
    }
  }
  for (const cand of LAT_CANDIDATES) {
    if (lowerMap.has(cand)) {
      latCol = lowerMap.get(cand);
      break;
    }
  }

  // Fallback: look for any two numeric columns within WGS84 range
  if (!wktCol && (!lngCol || !latCol)) {
    const numericCols = headers.filter((h) => Number.isFinite(Number(rows[0][h])));
    if (numericCols.length >= 2) {
      const c0 = Number(rows[0][numericCols[0]]);
      const c1 = Number(rows[0][numericCols[1]]);
      // In Vietnam, Lat ~ 8..24, Lon ~ 102..110. Auto-swap if first col looks like Latitude!
      if (Math.abs(c0) <= 90 && Math.abs(c1) > 90 && Math.abs(c1) <= 180) {
        latCol = numericCols[0];
        lngCol = numericCols[1];
      } else {
        lngCol = numericCols[0];
        latCol = numericCols[1];
      }
    }
  }

  if (!wktCol && (!lngCol || !latCol)) {
    throw new Error(
      `Không tìm thấy cột tọa độ WGS84 (Lon/Lat, X/Y) hoặc cột WKT. Các cột hiện có: ${headers.join(', ')}`
    );
  }

  const features = [];
  for (let i = 0; i < rows.length; i++) {
    const row = rows[i];
    let geometry: Geometry | null = null;

    if (wktCol && typeof row[wktCol] === 'string') {
      geometry = parseWkt(row[wktCol]);
    } else if (lngCol && latCol) {
      const x = Number(row[lngCol]);
      const y = Number(row[latCol]);
      if (Number.isFinite(x) && Number.isFinite(y)) {
        geometry = {
          type: 'Point',
          coordinates: [x, y],
        };
      }
    }

    if (geometry) {
      const props = { ...row };
      if (wktCol) delete props[wktCol];
      features.push({
        type: 'Feature',
        id: `${prefix}_${i + 1}`,
        geometry,
        properties: props,
      });
    }
  }

  if (features.length === 0) {
    throw new Error('Không đọc được đối tượng không gian hợp lệ nào từ bảng dữ liệu.');
  }

  return normalizeFeatureCollection({
    type: 'FeatureCollection',
    features,
  });
}

export async function parseCsvOrTsvFile(file: File): Promise<GisFeatureCollection> {
  const text = await file.text();
  const parsed = Papa.parse<Record<string, any>>(text, {
    header: true,
    skipEmptyLines: true,
    dynamicTyping: true,
  });

  return convertTabularRowsToGeoJson(parsed.data || [], 'csv');
}

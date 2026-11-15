import type { GisFeatureCollection } from '../../types/gis';
import { normalizeFeatureCollection } from '../../store/useGisStore';

export async function parseGeoJsonFile(file: File): Promise<GisFeatureCollection> {
  const text = await file.text();
  const parsed = JSON.parse(text);

  if (parsed.type === 'FeatureCollection') {
    return normalizeFeatureCollection(parsed);
  }
  if (parsed.type === 'Feature') {
    return normalizeFeatureCollection({
      type: 'FeatureCollection',
      features: [parsed],
    });
  }
  if (
    parsed.type &&
    ['Point', 'LineString', 'Polygon', 'MultiPoint', 'MultiLineString', 'MultiPolygon'].includes(
      parsed.type
    )
  ) {
    return normalizeFeatureCollection({
      type: 'FeatureCollection',
      features: [{ type: 'Feature', geometry: parsed, properties: {} }],
    });
  }

  throw new Error('File JSON không đúng chuẩn cấu trúc GeoJSON.');
}

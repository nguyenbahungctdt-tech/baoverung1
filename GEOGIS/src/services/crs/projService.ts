import type { GisFeatureCollection, LayerStats } from '../../types/gis';
import type { Geometry } from 'geojson';

/**
 * Validates that ALL coordinates in the FeatureCollection are within valid WGS84 (EPSG:4326) bounds:
 * Longitude (X) in [-180, 180], Latitude (Y) in [-90, 90], and finite numbers.
 */
export function validateWgs84Coordinates(fc: GisFeatureCollection): {
  valid: boolean;
  sampleInvalidCoord?: [number, number];
} {
  for (let i = 0; i < fc.features.length; i++) {
    const invalid = findInvalidWgs84CoordInGeometry(fc.features[i]?.geometry);
    if (invalid) {
      return { valid: false, sampleInvalidCoord: invalid };
    }
  }
  return { valid: true };
}

function checkCoordTuple(coord: unknown): [number, number] | null {
  if (!Array.isArray(coord) || coord.length < 2) {
    return [NaN, NaN];
  }
  const x = coord[0];
  const y = coord[1];
  if (
    typeof x !== 'number' ||
    typeof y !== 'number' ||
    !Number.isFinite(x) ||
    !Number.isFinite(y) ||
    Math.abs(x) > 180 ||
    Math.abs(y) > 90
  ) {
    return [Number(x), Number(y)];
  }
  return null;
}

function findInvalidWgs84CoordInGeometry(
  geom: Geometry | null | undefined
): [number, number] | null {
  if (!geom) return null;

  switch (geom.type) {
    case 'Point':
      return checkCoordTuple(geom.coordinates);

    case 'MultiPoint':
    case 'LineString': {
      const coords = geom.coordinates;
      if (!Array.isArray(coords)) return [NaN, NaN];
      for (let i = 0; i < coords.length; i++) {
        const bad = checkCoordTuple(coords[i]);
        if (bad) return bad;
      }
      return null;
    }

    case 'MultiLineString':
    case 'Polygon': {
      const rings = geom.coordinates;
      if (!Array.isArray(rings)) return [NaN, NaN];
      for (let r = 0; r < rings.length; r++) {
        const ring = rings[r];
        if (!Array.isArray(ring)) return [NaN, NaN];
        for (let i = 0; i < ring.length; i++) {
          const bad = checkCoordTuple(ring[i]);
          if (bad) return bad;
        }
      }
      return null;
    }

    case 'MultiPolygon': {
      const polys = geom.coordinates;
      if (!Array.isArray(polys)) return [NaN, NaN];
      for (let p = 0; p < polys.length; p++) {
        const rings = polys[p];
        if (!Array.isArray(rings)) return [NaN, NaN];
        for (let r = 0; r < rings.length; r++) {
          const ring = rings[r];
          if (!Array.isArray(ring)) return [NaN, NaN];
          for (let i = 0; i < ring.length; i++) {
            const bad = checkCoordTuple(ring[i]);
            if (bad) return bad;
          }
        }
      }
      return null;
    }

    case 'GeometryCollection': {
      if (!Array.isArray(geom.geometries)) return [NaN, NaN];
      for (let i = 0; i < geom.geometries.length; i++) {
        const bad = findInvalidWgs84CoordInGeometry(geom.geometries[i]);
        if (bad) return bad;
      }
      return null;
    }

    default:
      return null;
  }
}

export function computeLayerStats(fc: GisFeatureCollection): LayerStats {
  let points = 0;
  let lines = 0;
  let polygons = 0;

  for (const f of fc.features) {
    const t = f.geometry?.type;
    if (t === 'Point' || t === 'MultiPoint') points++;
    else if (t === 'LineString' || t === 'MultiLineString') lines++;
    else if (t === 'Polygon' || t === 'MultiPolygon') polygons++;
  }

  return {
    total: fc.features.length,
    points,
    lines,
    polygons,
  };
}

export function extractLayerFields(fc: GisFeatureCollection): string[] {
  const fieldSet = new Set<string>();
  for (const f of fc.features) {
    if (f.properties) {
      for (const k of Object.keys(f.properties)) {
        if (k !== '__geogis_id') {
          fieldSet.add(k);
        }
      }
    }
  }
  return Array.from(fieldSet);
}

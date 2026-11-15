import type maplibregl from 'maplibre-gl';
import type { Geometry, Position } from 'geojson';
import type { GisLayer } from '../../types/gis';
import { filterLayerFeatures } from '../../store/useGisStore';

export interface SnapResult {
  snapped: boolean;
  kind: 'vertex' | 'edge' | null;
  coord: [number, number];
}

/**
 * Screen-space CAD/GIS snapping engine:
 * 1. Prioritizes snapping to existing vertices within `vertexPx` (default 12px)
 * 2. Falls back to snapping onto nearest segment edge within `edgePx` (default 10px)
 */
export function findSnapTarget(
  map: maplibregl.Map,
  rawCoord: [number, number],
  layers: GisLayer[],
  options?: {
    excludeFeatureId?: string | null;
    extraDraftCoords?: [number, number][];
    vertexPx?: number;
    edgePx?: number;
  }
): SnapResult {
  const vertexTolSq = (options?.vertexPx ?? 12) ** 2;
  const edgeTolSq = (options?.edgePx ?? 10) ** 2;

  const cursorPt = map.project(rawCoord);
  const bounds = map.getBounds();
  const padLng = (bounds.getEast() - bounds.getWest()) * 0.1;
  const padLat = (bounds.getNorth() - bounds.getSouth()) * 0.1;
  const minLng = bounds.getWest() - padLng;
  const maxLng = bounds.getEast() + padLng;
  const minLat = bounds.getSouth() - padLat;
  const maxLat = bounds.getNorth() + padLat;

  const inView = (c: Position) =>
    c[0] >= minLng && c[0] <= maxLng && c[1] >= minLat && c[1] <= maxLat;

  const segIntersectsView = (a: Position, b: Position) =>
    Math.max(a[0], b[0]) >= minLng &&
    Math.min(a[0], b[0]) <= maxLng &&
    Math.max(a[1], b[1]) >= minLat &&
    Math.min(a[1], b[1]) <= maxLat;

  let bestVertexDistSq = vertexTolSq;
  let bestVertexCoord: [number, number] | null = null;

  let bestEdgeDistSq = edgeTolSq;
  let bestEdgeScreenPt: [number, number] | null = null;

  const testVertexWithProj = (pt: Position, px: { x: number; y: number }) => {
    const dx = px.x - cursorPt.x;
    const dy = px.y - cursorPt.y;
    const dSq = dx * dx + dy * dy;
    if (dSq < bestVertexDistSq) {
      bestVertexDistSq = dSq;
      bestVertexCoord = [Number(pt[0].toFixed(6)), Number(pt[1].toFixed(6))];
    }
  };

  const testPointVertex = (pt: Position) => {
    if (!inView(pt)) return;
    testVertexWithProj(pt, map.project([pt[0], pt[1]]));
  };

  const testChain = (coords: Position[]) => {
    if (coords.length === 0) return;

    let prevPx: { x: number; y: number } | null = null;

    for (let i = 0; i < coords.length; i++) {
      const cur = coords[i];
      const curInView = inView(cur);
      const next = i + 1 < coords.length ? coords[i + 1] : null;
      const segVisible = next ? segIntersectsView(cur, next) : false;

      let curPx: { x: number; y: number } | null = prevPx;
      if (!curPx && (curInView || segVisible)) {
        curPx = map.project([cur[0], cur[1]]);
      }

      if (curInView && curPx) {
        testVertexWithProj(cur, curPx);
      }

      if (next && segVisible && curPx) {
        const nextPx = map.project([next[0], next[1]]);
        const vx = nextPx.x - curPx.x;
        const vy = nextPx.y - curPx.y;
        const lenSq = vx * vx + vy * vy;
        if (lenSq >= 1e-6) {
          let t = ((cursorPt.x - curPx.x) * vx + (cursorPt.y - curPx.y) * vy) / lenSq;
          t = Math.max(0, Math.min(1, t));
          const projX = curPx.x + t * vx;
          const projY = curPx.y + t * vy;
          const dx = cursorPt.x - projX;
          const dy = cursorPt.y - projY;
          const dSq = dx * dx + dy * dy;

          if (dSq < bestEdgeDistSq) {
            bestEdgeDistSq = dSq;
            bestEdgeScreenPt = [projX, projY];
          }
        }
        prevPx = nextPx;
      } else {
        prevPx = null;
      }
    }
  };

  const visitGeom = (geom: Geometry | null | undefined) => {
    if (!geom) return;
    switch (geom.type) {
      case 'Point':
        testPointVertex(geom.coordinates);
        break;
      case 'MultiPoint':
        geom.coordinates.forEach(testPointVertex);
        break;
      case 'LineString':
        testChain(geom.coordinates);
        break;
      case 'MultiLineString':
      case 'Polygon':
        geom.coordinates.forEach(testChain);
        break;
      case 'MultiPolygon':
        geom.coordinates.forEach((poly) => poly.forEach(testChain));
        break;
      case 'GeometryCollection':
        geom.geometries.forEach(visitGeom);
        break;
    }
  };

  // Snap to draft coordinates (e.g. closing first vertex while drawing)
  if (options?.extraDraftCoords && options.extraDraftCoords.length > 0) {
    options.extraDraftCoords.forEach(testPointVertex);
  }

  for (const layer of layers) {
    if (!layer.visible || layer.raster) continue;
    const visibleFeatures = filterLayerFeatures(layer);
    for (const feat of visibleFeatures) {
      if (options?.excludeFeatureId && feat.id === options.excludeFeatureId) continue;
      visitGeom(feat.geometry);
    }
  }

  if (bestVertexCoord) {
    return {
      snapped: true,
      kind: 'vertex',
      coord: bestVertexCoord,
    };
  }

  if (bestEdgeScreenPt) {
    const unproj = map.unproject(bestEdgeScreenPt);
    return {
      snapped: true,
      kind: 'edge',
      coord: [Number(unproj.lng.toFixed(6)), Number(unproj.lat.toFixed(6))],
    };
  }

  return {
    snapped: false,
    kind: null,
    coord: rawCoord,
  };
}

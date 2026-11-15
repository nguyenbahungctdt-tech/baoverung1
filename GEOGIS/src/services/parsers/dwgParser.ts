import type { Geometry, Position } from 'geojson';
import type { GisFeatureCollection, Vn2000LayerMeta } from '../../types/gis';
import { normalizeFeatureCollection } from '../../store/useGisStore';
import {
  convertFeatureCollectionToWgs84,
  type Vn2000ResolveOptions,
} from '../crs/vn2000Service';
import { cleanCadText } from './vietnameseEncoding';

export interface ParsedCadResult {
  name: string;
  data: GisFeatureCollection;
  vn2000Meta?: Vn2000LayerMeta;
}

// Singleton LibreDwg WASM instance so opening multiple .dwg files is instant after first load
let libreDwgPromise: Promise<any> | null = null;

async function getLibreDwgInstance(): Promise<any> {
  if (!libreDwgPromise) {
    libreDwgPromise = (async () => {
      const { LibreDwg } = await import('@mlightcad/libredwg-web');
      const isNode =
        typeof process !== 'undefined' &&
        Boolean((process as any).versions && (process as any).versions.node) &&
        typeof window === 'undefined';

      const baseUrl = import.meta.env.BASE_URL || '/';
      const normalizedBase = baseUrl.endsWith('/') ? baseUrl : `${baseUrl}/`;
      const wasmPath = isNode
        ? './node_modules/@mlightcad/libredwg-web/wasm'
        : `${normalizedBase}wasm`;
      return LibreDwg.create(wasmPath);
    })();
  }
  try {
    return await libreDwgPromise;
  } catch (err) {
    libreDwgPromise = null;
    throw err;
  }
}

export function tessellateBulgeSegment(
  p1: Position,
  p2: Position,
  bulge: number,
  segments = 12
): Position[] {
  if (!Number.isFinite(bulge) || Math.abs(bulge) < 1e-6) {
    return [p2];
  }
  const dx = p2[0] - p1[0];
  const dy = p2[1] - p1[1];
  const chord = Math.hypot(dx, dy);
  if (chord < 1e-9) return [p2];

  const theta = 4 * Math.atan(bulge);
  const radius = chord / (2 * Math.sin(Math.abs(theta) / 2));
  const midX = (p1[0] + p2[0]) / 2;
  const midY = (p1[1] + p2[1]) / 2;

  const distToCenter = radius * Math.cos(Math.abs(theta) / 2);
  const sign = bulge >= 0 ? 1 : -1;
  const perpX = (-dy / chord) * sign * (Math.abs(theta) > Math.PI ? -1 : 1);
  const perpY = (dx / chord) * sign * (Math.abs(theta) > Math.PI ? -1 : 1);

  const cx = midX + perpX * distToCenter;
  const cy = midY + perpY * distToCenter;
  const startAngle = Math.atan2(p1[1] - cy, p1[0] - cx);

  const pts: Position[] = [];
  const steps = Math.max(4, Math.min(segments, Math.ceil((Math.abs(theta) / (Math.PI / 12)) * 2)));
  for (let i = 1; i <= steps; i++) {
    const ang = startAngle + (theta * i) / steps;
    pts.push([cx + Math.abs(radius) * Math.cos(ang), cy + Math.abs(radius) * Math.sin(ang)]);
  }
  return pts;
}

export function buildCadPolylineGeometry(
  rawVertices: Array<{ x?: number; y?: number; point?: { x: number; y: number }; bulge?: number }>,
  isClosedFlag: boolean
): Geometry | null {
  const pts: Array<{ xy: Position; bulge: number }> = [];
  for (const v of rawVertices) {
    const x = v.x ?? v.point?.x;
    const y = v.y ?? v.point?.y;
    if (typeof x === 'number' && typeof y === 'number' && Number.isFinite(x) && Number.isFinite(y)) {
      pts.push({ xy: [x, y], bulge: typeof v.bulge === 'number' ? v.bulge : 0 });
    }
  }
  if (pts.length < 2) return null;

  const coords: Position[] = [pts[0].xy];
  for (let i = 0; i < pts.length - 1; i++) {
    coords.push(...tessellateBulgeSegment(pts[i].xy, pts[i + 1].xy, pts[i].bulge));
  }
  if (isClosedFlag && pts[pts.length - 1].bulge) {
    coords.push(...tessellateBulgeSegment(pts[pts.length - 1].xy, pts[0].xy, pts[pts.length - 1].bulge));
  }

  const first = coords[0];
  const last = coords[coords.length - 1];
  const sameEndpoints =
    coords.length >= 4 &&
    Math.hypot(first[0] - last[0], first[1] - last[1]) < 1e-4;
  const closed = isClosedFlag || sameEndpoints;

  if (closed && coords.length >= 3) {
    const ring = sameEndpoints ? coords : [...coords, [first[0], first[1]]];
    if (ring.length >= 4) {
      return { type: 'Polygon', coordinates: [ring] };
    }
  }

  return { type: 'LineString', coordinates: coords };
}

export function sampleCadArcPoints(
  cx: number,
  cy: number,
  radius: number,
  startAngleRad: number,
  endAngleRad: number,
  isDegrees = false
): Position[] {
  let a0 = isDegrees ? (startAngleRad * Math.PI) / 180 : startAngleRad;
  let a1 = isDegrees ? (endAngleRad * Math.PI) / 180 : endAngleRad;
  while (a1 <= a0) a1 += Math.PI * 2;
  const sweep = a1 - a0;
  const steps = Math.max(8, Math.ceil((sweep / (Math.PI * 2)) * 36));
  const pts: Position[] = [];
  for (let i = 0; i <= steps; i++) {
    const ang = a0 + (sweep * i) / steps;
    pts.push([cx + radius * Math.cos(ang), cy + radius * Math.sin(ang)]);
  }
  return pts;
}

export function extractCadEntityToFeature(ent: any, idx: number, idPrefix = 'dwg'): any | null {
  if (!ent || !ent.type || ent.isVisible === false) return null;
  const type = String(ent.type).toUpperCase();
  if (type === 'VIEWPORT') return null;

  let geometry: Geometry | null = null;
  let rawText = '';

  if (type === 'POINT') {
    const pt = ent.position || ent.location || ent;
    if (typeof pt?.x === 'number' && typeof pt?.y === 'number') {
      geometry = { type: 'Point', coordinates: [pt.x, pt.y] };
    }
  } else if (type === 'LINE') {
    const s = ent.startPoint || ent.vertices?.[0];
    const e = ent.endPoint || ent.vertices?.[1];
    if (
      typeof s?.x === 'number' &&
      typeof s?.y === 'number' &&
      typeof e?.x === 'number' &&
      typeof e?.y === 'number'
    ) {
      geometry = {
        type: 'LineString',
        coordinates: [
          [s.x, s.y],
          [e.x, e.y],
        ],
      };
    }
  } else if (
    type === 'LWPOLYLINE' ||
    type === 'POLYLINE' ||
    type === 'POLYLINE2D' ||
    type === 'POLYLINE3D'
  ) {
    if (Array.isArray(ent.vertices) && ent.vertices.length >= 2) {
      const closed =
        Boolean(ent.shape) ||
        Boolean(ent.closed) ||
        ((ent.flag ?? 0) & 1) === 1;
      geometry = buildCadPolylineGeometry(ent.vertices, closed);
    }
  } else if (type === 'CIRCLE') {
    const c = ent.center;
    const r = Number(ent.radius);
    if (c && Number.isFinite(c.x) && Number.isFinite(c.y) && Number.isFinite(r) && r > 0) {
      const ring = sampleCadArcPoints(c.x, c.y, r, 0, Math.PI * 2, false);
      ring[ring.length - 1] = [ring[0][0], ring[0][1]];
      geometry = { type: 'Polygon', coordinates: [ring] };
    }
  } else if (type === 'ARC') {
    const c = ent.center;
    const r = Number(ent.radius);
    if (c && Number.isFinite(c.x) && Number.isFinite(c.y) && Number.isFinite(r) && r > 0) {
      const startA = Number(ent.startAngle ?? 0);
      const endA = Number(ent.endAngle ?? Math.PI * 2);
      const isDeg = Math.abs(startA) > Math.PI * 2 + 0.01 || Math.abs(endA) > Math.PI * 2 + 0.01;
      geometry = {
        type: 'LineString',
        coordinates: sampleCadArcPoints(c.x, c.y, r, startA, endA, isDeg),
      };
    }
  } else if (type === 'ELLIPSE') {
    const c = ent.center;
    const maj = ent.majorAxisEndPoint || ent.majorAxis;
    const ratio = Number(ent.axisRatio ?? ent.minorAxisRatio ?? 1);
    if (c && maj && Number.isFinite(c.x) && Number.isFinite(maj.x)) {
      const rx = Math.hypot(maj.x, maj.y);
      const ry = rx * (Number.isFinite(ratio) && ratio > 0 ? ratio : 1);
      const rot = Math.atan2(maj.y, maj.x);
      if (rx > 0 && ry > 0) {
        const pts: Position[] = [];
        const steps = 32;
        for (let i = 0; i <= steps; i++) {
          const a = (i / steps) * Math.PI * 2;
          const lx = rx * Math.cos(a);
          const ly = ry * Math.sin(a);
          pts.push([c.x + lx * Math.cos(rot) - ly * Math.sin(rot), c.y + lx * Math.sin(rot) + ly * Math.cos(rot)]);
        }
        pts[pts.length - 1] = [pts[0][0], pts[0][1]];
        geometry = { type: 'Polygon', coordinates: [pts] };
      }
    }
  } else if (type === 'SPLINE') {
    const srcPts =
      Array.isArray(ent.fitPoints) && ent.fitPoints.length >= 2
        ? ent.fitPoints
        : Array.isArray(ent.controlPoints) && ent.controlPoints.length >= 2
        ? ent.controlPoints
        : null;
    if (srcPts) {
      const coords: Position[] = srcPts
        .filter((p: any) => Number.isFinite(p?.x) && Number.isFinite(p?.y))
        .map((p: any) => [p.x, p.y]);
      if (coords.length >= 2) {
        geometry = { type: 'LineString', coordinates: coords };
      }
    }
  } else if (type === 'TEXT' || type === 'MTEXT' || type === 'ATTRIB' || type === 'ATTDEF') {
    const pt = ent.startPoint || ent.insertionPoint || ent.alignmentPoint || ent.position;
    rawText = String(ent.text ?? ent.string ?? ent.value ?? '');
    if (pt && Number.isFinite(pt.x) && Number.isFinite(pt.y)) {
      geometry = { type: 'Point', coordinates: [pt.x, pt.y] };
    }
  } else if (type === 'INSERT') {
    const pt = ent.insertionPoint || ent.position;
    rawText = String(ent.name || '');
    if (pt && Number.isFinite(pt.x) && Number.isFinite(pt.y)) {
      geometry = { type: 'Point', coordinates: [pt.x, pt.y] };
    }
  } else if (type === 'SOLID' || type === '3DFACE') {
    const corners = [ent.corner1, ent.corner2, ent.corner3, ent.corner4, ...(ent.points || [])].filter(
      (p) => p && Number.isFinite(p.x) && Number.isFinite(p.y)
    );
    if (corners.length >= 3) {
      const ring: Position[] = corners.map((p) => [p.x, p.y]);
      ring.push([ring[0][0], ring[0][1]]);
      geometry = { type: 'Polygon', coordinates: [ring] };
    }
  }

  if (!geometry) return null;

  const layerName = cleanCadText(String(ent.layer || '0'));
  const styleHint = `${ent.styleName || ''} ${layerName}`;
  const decodedText = cleanCadText(rawText, styleHint);

  const props: Record<string, any> = {
    CadLayer: layerName || '0',
    EntityType: type,
    Handle: String(ent.handle || `${idx + 1}`),
  };
  if (typeof ent.colorIndex === 'number') {
    props.ColorIndex = ent.colorIndex;
  }
  if (decodedText) {
    props.Text = decodedText;
  }

  return {
    type: 'Feature',
    id: `${idPrefix}_${idx + 1}`,
    geometry,
    properties: props,
  };
}

export async function parseDwgFile(
  file: File,
  crsOptions?: Vn2000ResolveOptions
): Promise<ParsedCadResult> {
  const baseName = file.name.replace(/\.dwg$/i, '');
  const buffer = await file.arrayBuffer();

  const { Dwg_File_Type } = await import('@mlightcad/libredwg-web');
  const libredwg = await getLibreDwgInstance();

  const dwgPtr = libredwg.dwg_read_data(buffer, Dwg_File_Type.DWG);
  if (!dwgPtr) {
    throw new Error(`Không thể giải mã cấu trúc nhị phân AutoCAD DWG "${file.name}".`);
  }

  let db: any;
  try {
    db = libredwg.convert(dwgPtr);
  } finally {
    try {
      libredwg.dwg_free(dwgPtr);
    } catch {
      // Ignore cleanup errors
    }
  }

  const rawEntities = Array.isArray(db?.entities) ? db.entities : [];
  const features: any[] = [];

  for (let i = 0; i < rawEntities.length; i++) {
    const feat = extractCadEntityToFeature(rawEntities[i], i, 'dwg');
    if (feat) features.push(feat);
  }

  if (features.length === 0) {
    throw new Error(
      `Không tìm thấy đối tượng hình học hỗ trợ trong bản vẽ AutoCAD DWG "${file.name}".`
    );
  }

  const converted = convertFeatureCollectionToWgs84(
    { type: 'FeatureCollection', features },
    crsOptions
  );

  return {
    name: baseName,
    data: normalizeFeatureCollection(converted.data),
    vn2000Meta: converted.vn2000Meta,
  };
}

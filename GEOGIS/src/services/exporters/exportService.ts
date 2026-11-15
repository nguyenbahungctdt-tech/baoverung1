import type { GisFeature, GisFeatureCollection, GisLayer, Vn2000LayerMeta } from '../../types/gis';
import { filterLayerFeatures } from '../../store/useGisStore';
import { geometryToWkt } from '../parsers/wktWkbUtils';
import {
  DEFAULT_VN2000_SHIFT,
  findPresetForParams,
  formatMeridianDms,
  getSavedVn2000Preset,
  VN2000_PRESETS,
  wgs84ToVn2000,
} from '../crs/vn2000Service';
import { triggerDownload } from '../../utils/download';
import type { Geometry, Position } from 'geojson';

export type ExportFormatId =
  | 'geojson'
  | 'shapefile'
  | 'gpkg'
  | 'kml'
  | 'kmz'
  | 'csv'
  | 'excel'
  | 'gpx'
  | 'dxf';

export interface DxfExportCrsOptions {
  mode: 'vn2000' | 'wgs84';
  presetId?: string;
  centralMeridian?: number;
  zoneDegrees?: 3 | 6;
}

function cleanFeaturesForExport(layer: GisLayer, onlyFiltered: boolean): GisFeature[] {
  const sourceFeatures = onlyFiltered ? filterLayerFeatures(layer) : layer.data.features;
  return sourceFeatures.map((f) => {
    const cleanProps = { ...f.properties };
    delete cleanProps.__geogis_id;
    return {
      ...f,
      properties: cleanProps,
    };
  });
}

function toSafeFilename(rawName: string): string {
  return rawName.replace(/[\\/:*?"<>|]/g, '_').trim() || 'gis_vn_export';
}

export { triggerDownload };

export async function exportLayersData(params: {
  layers: GisLayer[];
  format: ExportFormatId;
  onlyFiltered: boolean;
  dxfCrs?: DxfExportCrsOptions;
}): Promise<void> {
  const { layers, format, onlyFiltered, dxfCrs } = params;
  if (layers.length === 0) return;

  const entries = layers.map((layer) => ({
    layer,
    name: layer.name,
    safeName: toSafeFilename(layer.name),
    color: layer.color,
    opacity: layer.opacity,
    features: cleanFeaturesForExport(layer, onlyFiltered),
  }));

  const isMulti = entries.length > 1;
  const masterName = isMulti ? 'gis_vn_tong_hop' : entries[0].safeName;

  switch (format) {
    case 'geojson': {
      if (!isMulti) {
        const fc: GisFeatureCollection = {
          type: 'FeatureCollection',
          features: entries[0].features,
        };
        triggerDownload(
          new Blob([JSON.stringify(fc, null, 2)], {
            type: 'application/geo+json;charset=utf-8',
          }),
          `${masterName}.geojson`
        );
      } else {
        const { default: JSZip } = await import('jszip');
        const zip = new JSZip();
        entries.forEach((e, idx) => {
          const fc: GisFeatureCollection = {
            type: 'FeatureCollection',
            features: e.features,
          };
          zip.file(`${idx + 1}_${e.safeName}.geojson`, JSON.stringify(fc, null, 2));
        });
        const blob = await zip.generateAsync({ type: 'blob' });
        triggerDownload(blob, `${masterName}_geojson.zip`);
      }
      break;
    }

    case 'shapefile': {
      const { generateMultiLayerShapefileZip } = await import('./shpWriter');
      const zipBlob = await generateMultiLayerShapefileZip(
        entries.map((e) => ({ name: e.name, features: e.features })),
        'EPSG:4326'
      );
      triggerDownload(zipBlob, `${masterName}_shp.zip`);
      break;
    }

    case 'gpkg': {
      const { generateGeoPackageBlob } = await import('./gpkgWriter');
      const gpkgBlob = await generateGeoPackageBlob(
        entries.map((e) => ({ name: e.name, features: e.features }))
      );
      triggerDownload(gpkgBlob, `${masterName}.gpkg`);
      break;
    }

    case 'kml': {
      const kmlText = buildMultiLayerKmlString(masterName, entries);
      triggerDownload(
        new Blob([kmlText], { type: 'application/vnd.google-earth.kml+xml;charset=utf-8' }),
        `${masterName}.kml`
      );
      break;
    }

    case 'kmz': {
      const { default: JSZip } = await import('jszip');
      const kmlText = buildMultiLayerKmlString(masterName, entries);
      const zip = new JSZip();
      zip.file('doc.kml', kmlText);
      const kmzBlob = await zip.generateAsync({ type: 'blob' });
      triggerDownload(kmzBlob, `${masterName}.kmz`);
      break;
    }

    case 'csv': {
      const { default: Papa } = await import('papaparse');
      if (!isMulti) {
        const rows = buildTabularRows(entries[0].features);
        const csv = '\uFEFF' + Papa.unparse(rows);
        triggerDownload(new Blob([csv], { type: 'text/csv;charset=utf-8' }), `${masterName}.csv`);
      } else {
        const { default: JSZip } = await import('jszip');
        const zip = new JSZip();
        entries.forEach((e, idx) => {
          const rows = buildTabularRows(e.features);
          const csv = '\uFEFF' + Papa.unparse(rows);
          zip.file(`${idx + 1}_${e.safeName}.csv`, csv);
        });
        const blob = await zip.generateAsync({ type: 'blob' });
        triggerDownload(blob, `${masterName}_csv.zip`);
      }
      break;
    }

    case 'excel': {
      const XLSX = await import('xlsx');
      const workbook = XLSX.utils.book_new();
      const usedSheetNames = new Set<string>();

      entries.forEach((e, idx) => {
        const rows = buildTabularRows(e.features);
        const worksheet = XLSX.utils.json_to_sheet(rows);
        let sheetName = e.name.replace(/[\\/?*[\]:]/g, '_').slice(0, 28) || `Lop_${idx + 1}`;
        let sfx = 2;
        while (usedSheetNames.has(sheetName.toLowerCase())) {
          sheetName = `${sheetName.slice(0, 24)}_${sfx++}`;
        }
        usedSheetNames.add(sheetName.toLowerCase());
        XLSX.utils.book_append_sheet(workbook, worksheet, sheetName);
      });

      const excelBuffer = XLSX.write(workbook, { bookType: 'xlsx', type: 'array' });
      triggerDownload(
        new Blob([excelBuffer], {
          type: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
        }),
        `${masterName}.xlsx`
      );
      break;
    }

    case 'gpx': {
      if (!isMulti) {
        const gpxText = buildGpxString(entries[0].name, entries[0].features);
        triggerDownload(
          new Blob([gpxText], { type: 'application/gpx+xml;charset=utf-8' }),
          `${masterName}.gpx`
        );
      } else {
        const { default: JSZip } = await import('jszip');
        const zip = new JSZip();
        entries.forEach((e, idx) => {
          zip.file(`${idx + 1}_${e.safeName}.gpx`, buildGpxString(e.name, e.features));
        });
        const blob = await zip.generateAsync({ type: 'blob' });
        triggerDownload(blob, `${masterName}_gpx.zip`);
      }
      break;
    }

    case 'dxf': {
      const effectiveDxfCrs: DxfExportCrsOptions = dxfCrs ?? { mode: 'vn2000' };
      const dxfText = buildMultiLayerDxfString(entries, effectiveDxfCrs);
      const crsSuffix = effectiveDxfCrs.mode === 'wgs84' ? '_WGS84' : '_VN2000';
      triggerDownload(
        new Blob([dxfText], { type: 'application/dxf;charset=utf-8' }),
        `${masterName}${crsSuffix}.dxf`
      );
      break;
    }
  }
}

function buildTabularRows(features: GisFeature[]): Record<string, any>[] {
  return features.map((f) => {
    const row: Record<string, any> = { ...f.properties };
    if (f.geometry?.type === 'Point') {
      row.Lon = f.geometry.coordinates[0];
      row.Lat = f.geometry.coordinates[1];
    }
    row.WKT = geometryToWkt(f.geometry);
    return row;
  });
}

function escapeXml(unsafe: string): string {
  return unsafe
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&apos;');
}

/**
 * Converts CSS hex #RRGGBB + opacity (0..1) into KML color format aabbggrr
 */
function hexToKmlColor(hex: string, opacity = 1): string {
  const clean = (hex || '#10b981').replace('#', '');
  const r = clean.slice(0, 2) || '10';
  const g = clean.slice(2, 4) || 'b9';
  const b = clean.slice(4, 6) || '81';
  const a = Math.round(Math.max(0, Math.min(1, opacity)) * 255)
    .toString(16)
    .padStart(2, '0');
  return `${a}${b}${g}${r}`.toLowerCase();
}

function buildMultiLayerKmlString(
  docName: string,
  entries: { name: string; color: string; opacity: number; features: GisFeature[] }[]
): string {
  const stylesXml = entries
    .map((entry, idx) => {
      const lineColor = hexToKmlColor(entry.color, entry.opacity);
      const polyColor = hexToKmlColor(entry.color, entry.opacity * 0.45);
      return `<Style id="style_layer_${idx}">
      <LineStyle><color>${lineColor}</color><width>2.5</width></LineStyle>
      <PolyStyle><color>${polyColor}</color><fill>1</fill><outline>1</outline></PolyStyle>
    </Style>`;
    })
    .join('\n    ');

  const foldersXml = entries
    .map((entry, lIdx) => {
      const placemarks = entry.features
        .map((f, fIdx) => {
          const props = f.properties || {};
          const nameVal =
            props.name ||
            props.Name ||
            props.TenDoiTuong ||
            props.TenTram ||
            props.TenDuong ||
            props.SoThua ||
            `#${fIdx + 1}`;
          const extData = Object.entries(props)
            .map(
              ([k, v]) =>
                `<Data name="${escapeXml(k)}"><value>${escapeXml(String(v ?? ''))}</value></Data>`
            )
            .join('');

          const geomXml = geomToKmlXml(f.geometry);
          if (!geomXml) return '';

          return `<Placemark>
        <name>${escapeXml(String(nameVal))}</name>
        <styleUrl>#style_layer_${lIdx}</styleUrl>
        <ExtendedData>${extData}</ExtendedData>
        ${geomXml}
      </Placemark>`;
        })
        .filter(Boolean)
        .join('\n      ');

      return `<Folder>
      <name>${escapeXml(entry.name)}</name>
      ${placemarks}
    </Folder>`;
    })
    .join('\n    ');

  return `<?xml version="1.0" encoding="UTF-8"?>
<kml xmlns="http://www.opengis.net/kml/2.2">
  <Document>
    <name>${escapeXml(docName)}</name>
    ${stylesXml}
    ${foldersXml}
  </Document>
</kml>`;
}

function geomToKmlXml(geom: Geometry | null | undefined): string {
  if (!geom) return '';
  const fmtCoords = (pts: Position[]) =>
    pts.map((p) => `${p[0]},${p[1]},${p[2] ?? 0}`).join(' ');

  const polygonRingsToKml = (rings: Position[][]): string => {
    if (!rings || rings.length === 0) return '';
    const outer = rings[0] || [];
    const inners = rings
      .slice(1)
      .map(
        (hole) =>
          `<innerBoundaryIs><LinearRing><coordinates>${fmtCoords(
            hole
          )}</coordinates></LinearRing></innerBoundaryIs>`
      )
      .join('');
    return `<Polygon><outerBoundaryIs><LinearRing><coordinates>${fmtCoords(
      outer
    )}</coordinates></LinearRing></outerBoundaryIs>${inners}</Polygon>`;
  };

  switch (geom.type) {
    case 'Point':
      return `<Point><coordinates>${geom.coordinates[0]},${geom.coordinates[1]},${
        geom.coordinates[2] ?? 0
      }</coordinates></Point>`;

    case 'LineString':
      return `<LineString><coordinates>${fmtCoords(geom.coordinates)}</coordinates></LineString>`;

    case 'Polygon':
      return polygonRingsToKml(geom.coordinates);

    case 'MultiPoint': {
      const ptsXml = geom.coordinates
        .map((c) => `<Point><coordinates>${c[0]},${c[1]},${c[2] ?? 0}</coordinates></Point>`)
        .join('');
      return ptsXml ? `<MultiGeometry>${ptsXml}</MultiGeometry>` : '';
    }

    case 'MultiLineString': {
      const linesXml = geom.coordinates
        .map((line) => `<LineString><coordinates>${fmtCoords(line)}</coordinates></LineString>`)
        .join('');
      return linesXml ? `<MultiGeometry>${linesXml}</MultiGeometry>` : '';
    }

    case 'MultiPolygon': {
      const polysXml = geom.coordinates.map(polygonRingsToKml).filter(Boolean).join('');
      return polysXml ? `<MultiGeometry>${polysXml}</MultiGeometry>` : '';
    }

    case 'GeometryCollection': {
      const subsXml = geom.geometries.map(geomToKmlXml).filter(Boolean).join('');
      return subsXml ? `<MultiGeometry>${subsXml}</MultiGeometry>` : '';
    }

    default:
      return '';
  }
}

function buildGpxString(docName: string, features: GisFeature[]): string {
  const wpts: string[] = [];
  const trks: string[] = [];

  const appendGeometryToGpx = (g: Geometry, name: string) => {
    switch (g.type) {
      case 'Point':
        wpts.push(
          `<wpt lat="${g.coordinates[1]}" lon="${g.coordinates[0]}"><name>${name}</name></wpt>`
        );
        break;
      case 'MultiPoint':
        g.coordinates.forEach((pt, idx) => {
          wpts.push(`<wpt lat="${pt[1]}" lon="${pt[0]}"><name>${name}_${idx + 1}</name></wpt>`);
        });
        break;
      case 'LineString': {
        const pts = g.coordinates
          .map((c) => `<trkpt lat="${c[1]}" lon="${c[0]}"></trkpt>`)
          .join('');
        trks.push(`<trk><name>${name}</name><trkseg>${pts}</trkseg></trk>`);
        break;
      }
      case 'MultiLineString': {
        const segs = g.coordinates
          .map(
            (line) =>
              `<trkseg>${line
                .map((c) => `<trkpt lat="${c[1]}" lon="${c[0]}"></trkpt>`)
                .join('')}</trkseg>`
          )
          .join('');
        trks.push(`<trk><name>${name}</name>${segs}</trk>`);
        break;
      }
      case 'Polygon': {
        const segs = g.coordinates
          .map(
            (ring) =>
              `<trkseg>${ring
                .map((c) => `<trkpt lat="${c[1]}" lon="${c[0]}"></trkpt>`)
                .join('')}</trkseg>`
          )
          .join('');
        trks.push(`<trk><name>${name}</name>${segs}</trk>`);
        break;
      }
      case 'MultiPolygon': {
        const segs = g.coordinates
          .flatMap((poly) =>
            poly.map(
              (ring) =>
                `<trkseg>${ring
                  .map((c) => `<trkpt lat="${c[1]}" lon="${c[0]}"></trkpt>`)
                  .join('')}</trkseg>`
            )
          )
          .join('');
        trks.push(`<trk><name>${name}</name>${segs}</trk>`);
        break;
      }
      case 'GeometryCollection':
        g.geometries.forEach((sub) => appendGeometryToGpx(sub, name));
        break;
    }
  };

  features.forEach((f, idx) => {
    if (!f.geometry) return;
    const name = escapeXml(
      String(
        f.properties?.name ||
          f.properties?.Name ||
          f.properties?.TenDoiTuong ||
          f.properties?.TenTram ||
          `Feature_${idx + 1}`
      )
    );
    appendGeometryToGpx(f.geometry, name);
  });

  return `<?xml version="1.0" encoding="UTF-8"?>
<gpx version="1.1" creator="Bao Ve Rung (BVR)" xmlns="http://www.topografix.com/GPX/1/1">
  <metadata><name>${escapeXml(docName)}</name></metadata>
  ${wpts.join('\n  ')}
  ${trks.join('\n  ')}
</gpx>`;
}

function stripVietnameseAccents(str: string): string {
  return str
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .replace(/đ/g, 'd')
    .replace(/Đ/g, 'D');
}

function resolveDxfVn2000Target(
  entries: { layer?: { vn2000Meta?: Vn2000LayerMeta } }[],
  dxfCrs?: DxfExportCrsOptions
): { centralMeridian: number; zoneDegrees: 3 | 6; labelAscii: string } {
  const explicitPreset = dxfCrs?.presetId
    ? VN2000_PRESETS.find((p) => p.id === dxfCrs.presetId)
    : undefined;
  const firstLayerMeta = entries.find((e) => e.layer?.vn2000Meta)?.layer?.vn2000Meta;
  const savedPreset = getSavedVn2000Preset();

  const centralMeridian =
    explicitPreset?.centralMeridian ??
    dxfCrs?.centralMeridian ??
    firstLayerMeta?.centralMeridian ??
    savedPreset.centralMeridian;

  const zoneDegrees: 3 | 6 =
    explicitPreset?.zoneDegrees ??
    dxfCrs?.zoneDegrees ??
    firstLayerMeta?.zoneDegrees ??
    savedPreset.zoneDegrees;

  const matchedPreset = explicitPreset ?? findPresetForParams(centralMeridian, zoneDegrees);
  const provinceAscii = matchedPreset ? stripVietnameseAccents(matchedPreset.province) : 'VN-2000';
  const dms = formatMeridianDms(centralMeridian).replace(/°/g, 'd');
  const labelAscii = `${provinceAscii} | KTT ${dms} (${centralMeridian}E) | Mui ${zoneDegrees} do`;

  return { centralMeridian, zoneDegrees, labelAscii };
}

export function buildMultiLayerDxfString(
  entries: {
    name: string;
    features: GisFeature[];
    layer?: { vn2000Meta?: Vn2000LayerMeta };
  }[],
  dxfCrs: DxfExportCrsOptions = { mode: 'vn2000' }
): string {
  const useVn2000 = dxfCrs.mode !== 'wgs84';
  const vnTarget = useVn2000 ? resolveDxfVn2000Target(entries, dxfCrs) : null;

  const crsComment =
    useVn2000 && vnTarget
      ? `Bao Ve Rung (BVR) | CRS: VN-2000 (${vnTarget.labelAscii}) | Units: Meters (m)`
      : 'Bao Ve Rung (BVR) | CRS: WGS84 (EPSG:4326) | Units: Decimal Degrees (Lon, Lat)';

  // $INSUNITS: 6 = Meters (for VN-2000 CAD drawings), 0 = Unitless (for geographic degrees)
  const insUnits = useVn2000 ? '6' : '0';

  const lines: string[] = [
    '999',
    crsComment,
    '0',
    'SECTION',
    '2',
    'HEADER',
    '9',
    '$INSUNITS',
    '70',
    insUnits,
    '9',
    '$MEASUREMENT',
    '70',
    '1',
    '0',
    'ENDSEC',
    '0',
    'SECTION',
    '2',
    'ENTITIES',
  ];

  const writePolyline = (
    ring: Position[],
    closed: boolean,
    cadLayer: string,
    projectPt: (pt: Position) => [number, number]
  ) => {
    let vertices = ring;
    if (
      closed &&
      ring.length >= 4 &&
      Math.hypot(ring[0][0] - ring[ring.length - 1][0], ring[0][1] - ring[ring.length - 1][1]) <
        1e-9
    ) {
      vertices = ring.slice(0, -1);
    }
    if (vertices.length < (closed ? 3 : 2)) return;
    lines.push(
      '0',
      'LWPOLYLINE',
      '8',
      cadLayer,
      '90',
      String(vertices.length),
      '70',
      closed ? '1' : '0'
    );
    for (const pt of vertices) {
      const [x, y] = projectPt(pt);
      lines.push('10', String(x), '20', String(y));
    }
  };

  const writePoint = (
    pt: Position,
    cadLayer: string,
    projectPt: (pt: Position) => [number, number]
  ) => {
    const [x, y] = projectPt(pt);
    lines.push(
      '0',
      'POINT',
      '8',
      cadLayer,
      '10',
      String(x),
      '20',
      String(y),
      '30',
      String(pt[2] ?? 0)
    );
  };

  const writeGeom = (
    g: Geometry,
    cadLayer: string,
    projectPt: (pt: Position) => [number, number]
  ) => {
    switch (g.type) {
      case 'Point':
        writePoint(g.coordinates, cadLayer, projectPt);
        break;
      case 'MultiPoint':
        g.coordinates.forEach((pt) => writePoint(pt, cadLayer, projectPt));
        break;
      case 'LineString':
        writePolyline(g.coordinates, false, cadLayer, projectPt);
        break;
      case 'Polygon':
        g.coordinates.forEach((ring) => writePolyline(ring, true, cadLayer, projectPt));
        break;
      case 'MultiLineString':
        g.coordinates.forEach((l) => writePolyline(l, false, cadLayer, projectPt));
        break;
      case 'MultiPolygon':
        g.coordinates.forEach((poly) =>
          poly.forEach((ring) => writePolyline(ring, true, cadLayer, projectPt))
        );
        break;
      case 'GeometryCollection':
        g.geometries.forEach((sub) => writeGeom(sub, cadLayer, projectPt));
        break;
    }
  };

  for (const entry of entries) {
    const defaultCadLayer =
      stripVietnameseAccents(entry.name).replace(/[^a-zA-Z0-9_-]/g, '_') || 'GIS_VN';

    const layerShift = entry.layer?.vn2000Meta?.shift ?? DEFAULT_VN2000_SHIFT;
    const projectPt = (pt: Position): [number, number] => {
      const lng = pt[0] ?? 0;
      const lat = pt[1] ?? 0;
      if (useVn2000 && vnTarget) {
        const [easting, northing] = wgs84ToVn2000(
          lng,
          lat,
          vnTarget.centralMeridian,
          vnTarget.zoneDegrees,
          layerShift
        );
        return [Number(easting.toFixed(4)), Number(northing.toFixed(4))];
      }
      return [lng, lat];
    };

    for (const f of entry.features) {
      if (!f.geometry) continue;
      const rawCadLayer = String(
        f.properties?.CadLayer || f.properties?.Layer || defaultCadLayer
      );
      const cadLayer =
        stripVietnameseAccents(rawCadLayer)
          .replace(/[<>/\\":;?*|=']/g, '_')
          .replace(/\s+/g, '_')
          .trim() || defaultCadLayer;
      writeGeom(f.geometry, cadLayer, projectPt);
    }
  }

  lines.push('0', 'ENDSEC', '0', 'EOF');
  return lines.join('\n');
}

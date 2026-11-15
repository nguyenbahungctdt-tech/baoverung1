import { parseShp } from 'shpjs';
import JSZip from 'jszip';
import type { GisFeatureCollection, Vn2000LayerMeta } from '../../types/gis';
import { normalizeFeatureCollection } from '../../store/useGisStore';
import {
  convertFeatureCollectionToWgs84,
  parsePrjText,
  type Vn2000ResolveOptions,
} from '../crs/vn2000Service';
import { parseDbfOrDatBinary } from './vietnameseEncoding';

export interface ShapefileCompanionGroup {
  baseName: string;
  shpBuffer: ArrayBuffer;
  dbfBuffer?: ArrayBuffer;
  prjText?: string | null;
  cpgText?: string | null;
}

export interface ParsedShapefileLayer {
  name: string;
  data: GisFeatureCollection;
  vn2000Meta?: Vn2000LayerMeta;
}

export function parseShapefileBuffers(
  group: ShapefileCompanionGroup,
  crsOptions?: Vn2000ResolveOptions
): ParsedShapefileLayer {
  // parseShp parses raw binary .shp geometry without passing prj so we apply our exact QĐ 05/2007 VN-2000 engine
  const geometries = parseShp(group.shpBuffer) as any[];
  const rows = group.dbfBuffer
    ? parseDbfOrDatBinary(group.dbfBuffer, { cpgText: group.cpgText })
    : [];

  const features: any[] = [];
  for (let i = 0; i < geometries.length; i++) {
    const geom = geometries[i];
    if (!geom) continue;
    const baseProps = rows[i] ? { ...rows[i] } : { FID: i + 1 };
    features.push({
      type: 'Feature',
      id: `shp_${i + 1}`,
      geometry: geom,
      properties: baseProps,
    });
  }

  if (features.length === 0) {
    throw new Error(`Không tìm thấy đối tượng hình học hợp lệ trong Shapefile "${group.baseName}".`);
  }

  const embeddedCrs = parsePrjText(group.prjText);
  const rawFc = normalizeFeatureCollection({
    type: 'FeatureCollection',
    features,
  });

  const converted = convertFeatureCollectionToWgs84(rawFc, {
    ...crsOptions,
    embeddedCrs: embeddedCrs ?? crsOptions?.embeddedCrs,
  });

  return {
    name: group.baseName,
    data: normalizeFeatureCollection(converted.data),
    vn2000Meta: converted.vn2000Meta,
  };
}

export async function parseShapefileZip(
  file: File,
  crsOptions?: Vn2000ResolveOptions
): Promise<ParsedShapefileLayer[]> {
  const ext = file.name.split('.').pop()?.toLowerCase() || '';
  const baseName = file.name.replace(/\.(zip|shp)$/i, '');
  const buffer = await file.arrayBuffer();

  // Standalone .shp file (no .zip)
  if (ext === 'shp') {
    return [
      parseShapefileBuffers(
        {
          baseName,
          shpBuffer: buffer,
        },
        crsOptions
      ),
    ];
  }

  // Extract companion sets (.shp + .dbf + .prj + .cpg) from .zip
  const zip = await JSZip.loadAsync(buffer);
  const entriesByStem = new Map<
    string,
    {
      displayName: string;
      shp?: JSZip.JSZipObject;
      dbf?: JSZip.JSZipObject;
      prj?: JSZip.JSZipObject;
      cpg?: JSZip.JSZipObject;
    }
  >();

  zip.forEach((relPath, zipObj) => {
    if (zipObj.dir || relPath.includes('__MACOSX')) return;
    const m = relPath.match(/^(.*?)\.([^.\/\\]+)$/);
    if (!m) return;
    const stemKey = m[1].toLowerCase();
    const fExt = m[2].toLowerCase();
    if (!['shp', 'dbf', 'prj', 'cpg'].includes(fExt)) return;

    const fileDisplay = m[1].split(/[\/\\]/).pop() || baseName;
    const group = entriesByStem.get(stemKey) || { displayName: fileDisplay };
    if (fExt === 'shp') group.shp = zipObj;
    else if (fExt === 'dbf') group.dbf = zipObj;
    else if (fExt === 'prj') group.prj = zipObj;
    else if (fExt === 'cpg') group.cpg = zipObj;
    entriesByStem.set(stemKey, group);
  });

  const layers: ParsedShapefileLayer[] = [];
  for (const [, grp] of entriesByStem) {
    if (!grp.shp) continue;
    const shpBuffer = await grp.shp.async('arraybuffer');
    const dbfBuffer = grp.dbf ? await grp.dbf.async('arraybuffer') : undefined;
    const prjText = grp.prj ? await grp.prj.async('string') : null;
    const cpgText = grp.cpg ? await grp.cpg.async('string') : null;

    layers.push(
      parseShapefileBuffers(
        {
          baseName: grp.displayName,
          shpBuffer,
          dbfBuffer,
          prjText,
          cpgText,
        },
        crsOptions
      )
    );
  }

  if (layers.length === 0) {
    throw new Error(`Không tìm thấy file .shp nào bên trong gói nén "${file.name}".`);
  }

  return layers;
}

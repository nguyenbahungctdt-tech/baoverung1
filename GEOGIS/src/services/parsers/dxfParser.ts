import DxfParser from 'dxf-parser';
import type { GisFeatureCollection, Vn2000LayerMeta } from '../../types/gis';
import { normalizeFeatureCollection } from '../../store/useGisStore';
import {
  convertFeatureCollectionToWgs84,
  type Vn2000ResolveOptions,
} from '../crs/vn2000Service';
import { extractCadEntityToFeature } from './dwgParser';
import { decodeVietnameseBytes } from './vietnameseEncoding';

export async function parseDxfFileWithMeta(
  file: File,
  crsOptions?: Vn2000ResolveOptions
): Promise<{ data: GisFeatureCollection; vn2000Meta?: Vn2000LayerMeta }> {
  const buf = await file.arrayBuffer();
  const text = decodeVietnameseBytes(new Uint8Array(buf), 'utf8');
  const parser = new DxfParser();
  const dxf = parser.parseSync(text);

  if (!dxf || !Array.isArray(dxf.entities)) {
    throw new Error('Không đọc được cấu trúc thực thể (entities) trong file AutoCAD .dxf');
  }

  const features: any[] = [];
  for (let i = 0; i < dxf.entities.length; i++) {
    const feat = extractCadEntityToFeature(dxf.entities[i], i, 'dxf');
    if (feat) features.push(feat);
  }

  if (features.length === 0) {
    throw new Error(
      'Không tìm thấy đối tượng hình học hỗ trợ (Point, Line, Polyline, Circle, Arc, Spline, Text) trong file DXF.'
    );
  }

  const converted = convertFeatureCollectionToWgs84(
    { type: 'FeatureCollection', features },
    crsOptions
  );
  return {
    data: normalizeFeatureCollection(converted.data),
    vn2000Meta: converted.vn2000Meta,
  };
}

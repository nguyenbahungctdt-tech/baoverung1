import { kml, gpx } from '@tmcw/togeojson';
import JSZip from 'jszip';
import type { GisFeatureCollection } from '../../types/gis';
import { normalizeFeatureCollection } from '../../store/useGisStore';

export async function parseKmlOrGpxFile(
  file: File,
  ext: 'kml' | 'kmz' | 'gpx'
): Promise<GisFeatureCollection> {
  let xmlText = '';

  if (ext === 'kmz') {
    const buffer = await file.arrayBuffer();
    const zip = await JSZip.loadAsync(buffer);
    const kmlEntry = Object.values(zip.files).find((f) => f.name.toLowerCase().endsWith('.kml'));
    if (!kmlEntry) {
      throw new Error('Không tìm thấy file .kml bên trong gói nén .kmz');
    }
    xmlText = await kmlEntry.async('string');
  } else {
    xmlText = await file.text();
  }

  const dom = new DOMParser().parseFromString(xmlText, 'text/xml');
  const geojson = ext === 'gpx' ? gpx(dom) : kml(dom);
  return normalizeFeatureCollection(geojson);
}

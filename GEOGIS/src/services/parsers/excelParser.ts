import * as XLSX from 'xlsx';
import type { GisFeatureCollection } from '../../types/gis';
import { convertTabularRowsToGeoJson } from './csvParser';

export async function parseExcelFile(
  file: File
): Promise<{ name: string; rawData: GisFeatureCollection }[]> {
  const buffer = await file.arrayBuffer();
  const workbook = XLSX.read(buffer, { type: 'array' });
  const baseName = file.name.replace(/\.(xlsx|xls)$/i, '');

  const results: { name: string; rawData: GisFeatureCollection }[] = [];

  for (const sheetName of workbook.SheetNames) {
    const worksheet = workbook.Sheets[sheetName];
    const rows = XLSX.utils.sheet_to_json<Record<string, any>>(worksheet, { defval: '' });
    if (rows.length === 0) continue;

    try {
      const fc = convertTabularRowsToGeoJson(rows, `xls_${sheetName}`);
      results.push({
        name: workbook.SheetNames.length > 1 ? `${baseName} - ${sheetName}` : baseName,
        rawData: fc,
      });
    } catch {
      // Skip sheets that do not have spatial columns
    }
  }

  if (results.length === 0) {
    throw new Error(
      'Không tìm thấy cột tọa độ WGS84 (Lon/Lat, X/Y) hoặc cột WKT trong file Excel (.xlsx/.xls).'
    );
  }

  return results;
}

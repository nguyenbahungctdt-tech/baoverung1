import type JSZip from 'jszip';
import type {
  GisFeatureCollection,
  RasterLayerConfig,
  SourceFileFormat,
  Vn2000LayerMeta,
} from '../../types/gis';
import { validateWgs84Coordinates } from '../crs/projService';
import {
  convertFeatureCollectionToWgs84,
  type Vn2000ResolveOptions,
} from '../crs/vn2000Service';
import { normalizeFeatureCollection } from '../../store/useGisStore';

export interface ParsedLayerResult {
  name: string;
  format: SourceFileFormat;
  data: GisFeatureCollection;
  vn2000Meta?: Vn2000LayerMeta;
  raster?: RasterLayerConfig;
}

function finalizeLayerResult(
  item: ParsedLayerResult,
  fileName: string,
  crsOptions?: Vn2000ResolveOptions
): ParsedLayerResult {
  if (item.raster) return item;

  let check = validateWgs84Coordinates(item.data);
  if (!check.valid) {
    const converted = convertFeatureCollectionToWgs84(item.data, crsOptions);
    item = {
      ...item,
      data: normalizeFeatureCollection(converted.data),
      vn2000Meta: item.vn2000Meta ?? converted.vn2000Meta,
    };
    check = validateWgs84Coordinates(item.data);
  }

  if (!check.valid) {
    const [x, y] = check.sampleInvalidCoord || [0, 0];
    throw new Error(
      `File "${fileName}" chứa tọa độ (${x}, ${y}) không thể quy đổi về chuẩn WGS84.`
    );
  }

  return item;
}

async function parseZipArchiveSmart(
  zipFile: File,
  crsOptions?: Vn2000ResolveOptions
): Promise<ParsedLayerResult[]> {
  const [{ default: JSZipLib }, buf] = await Promise.all([
    import('jszip'),
    zipFile.arrayBuffer(),
  ]);
  const zip = await JSZipLib.loadAsync(buf);

  const byStem = new Map<
    string,
    {
      displayName: string;
      exts: Map<string, JSZip.JSZipObject>;
    }
  >();

  zip.forEach((relPath, obj) => {
    if (obj.dir || relPath.includes('__MACOSX')) return;
    const m = relPath.match(/^(.*?)\.([^.\/\\]+)$/);
    if (!m) return;
    const stemKey = m[1].toLowerCase();
    const ext = m[2].toLowerCase();
    const displayName = m[1].split(/[\/\\]/).pop() || zipFile.name.replace(/\.zip$/i, '');
    const grp = byStem.get(stemKey) || { displayName, exts: new Map() };
    grp.exts.set(ext, obj);
    byStem.set(stemKey, grp);
  });

  const out: ParsedLayerResult[] = [];

  for (const [, grp] of byStem) {
    const { displayName, exts } = grp;
    if (exts.has('tab')) {
      const [{ parseMapInfoTabGroup }, tabBuffer, mapBuffer, datBuffer, idBuffer] =
        await Promise.all([
          import('./mapinfoParser'),
          exts.get('tab')!.async('arraybuffer'),
          exts.has('map') ? exts.get('map')!.async('arraybuffer') : Promise.resolve(undefined),
          exts.has('dat') ? exts.get('dat')!.async('arraybuffer') : Promise.resolve(undefined),
          exts.has('id') ? exts.get('id')!.async('arraybuffer') : Promise.resolve(undefined),
        ]);
      const parsed = parseMapInfoTabGroup(
        { baseName: displayName, tabBuffer, mapBuffer, datBuffer, idBuffer },
        crsOptions
      );
      out.push(finalizeLayerResult(parsed, zipFile.name, crsOptions));
    } else if (exts.has('mif')) {
      const [{ parseMapInfoMifGroup }, mifBuffer, midBuffer] = await Promise.all([
        import('./mapinfoParser'),
        exts.get('mif')!.async('arraybuffer'),
        exts.has('mid') ? exts.get('mid')!.async('arraybuffer') : Promise.resolve(undefined),
      ]);
      const parsed = parseMapInfoMifGroup(
        { baseName: displayName, mifBuffer, midBuffer },
        crsOptions
      );
      out.push(finalizeLayerResult(parsed, zipFile.name, crsOptions));
    } else if (exts.has('shp')) {
      const [{ parseShapefileBuffers }, shpBuffer, dbfBuffer, prjText, cpgText] =
        await Promise.all([
          import('./shapefileParser'),
          exts.get('shp')!.async('arraybuffer'),
          exts.has('dbf') ? exts.get('dbf')!.async('arraybuffer') : Promise.resolve(undefined),
          exts.has('prj') ? exts.get('prj')!.async('string') : Promise.resolve(null),
          exts.has('cpg') ? exts.get('cpg')!.async('string') : Promise.resolve(null),
        ]);
      const parsed = parseShapefileBuffers(
        { baseName: displayName, shpBuffer, dbfBuffer, prjText, cpgText },
        crsOptions
      );
      out.push(
        finalizeLayerResult(
          {
            name: parsed.name,
            format: 'shapefile',
            data: parsed.data,
            vn2000Meta: parsed.vn2000Meta,
          },
          zipFile.name,
          crsOptions
        )
      );
    } else if (exts.has('dgn')) {
      const [{ parseDgnFile }, bytes] = await Promise.all([
        import('./dgnParser'),
        exts.get('dgn')!.async('arraybuffer'),
      ]);
      const f = new File([bytes], `${displayName}.dgn`);
      const parsed = await parseDgnFile(f, crsOptions);
      out.push(
        finalizeLayerResult(
          { name: parsed.name, format: 'dgn', data: parsed.data, vn2000Meta: parsed.vn2000Meta },
          zipFile.name,
          crsOptions
        )
      );
    } else if (exts.has('dwg')) {
      const [{ parseDwgFile }, bytes] = await Promise.all([
        import('./dwgParser'),
        exts.get('dwg')!.async('arraybuffer'),
      ]);
      const f = new File([bytes], `${displayName}.dwg`);
      const parsed = await parseDwgFile(f, crsOptions);
      out.push(
        finalizeLayerResult(
          { name: parsed.name, format: 'dwg', data: parsed.data, vn2000Meta: parsed.vn2000Meta },
          zipFile.name,
          crsOptions
        )
      );
    } else if (exts.has('dxf')) {
      const [{ parseDxfFileWithMeta }, bytes] = await Promise.all([
        import('./dxfParser'),
        exts.get('dxf')!.async('arraybuffer'),
      ]);
      const f = new File([bytes], `${displayName}.dxf`);
      const parsed = await parseDxfFileWithMeta(f, crsOptions);
      out.push(
        finalizeLayerResult(
          { name: displayName, format: 'dxf', data: parsed.data, vn2000Meta: parsed.vn2000Meta },
          zipFile.name,
          crsOptions
        )
      );
    }
  }

  if (out.length === 0) {
    throw new Error(
      `Không tìm thấy dữ liệu bản đồ hỗ trợ (.SHP, .TAB, .MIF, .DGN, .DWG, .DXF) bên trong gói nén "${zipFile.name}".`
    );
  }

  return out;
}

/**
 * Đọc thông minh danh sách nhiều file cùng lúc:
 * Tự động ghép cặp các bộ file đi kèm cùng tên gốc:
 * - MapInfo Native (.TAB + .MAP + .DAT + .ID) và MapInfo MIF (.MIF + .MID)
 * - ESRI Shapefile rời hoặc đủ bộ (.SHP + .DBF + .SHX + .PRJ + .CPG)
 * - Gói nén .ZIP, MicroStation .DGN (V7/V8), AutoCAD .DWG/.DXF, .MBTILES, .KML/.KMZ/.GPX, .GPKG, .GEOJSON, .CSV/.XLSX
 */
export async function parseSpatialFiles(
  fileList: FileList | File[],
  crsOptions?: Vn2000ResolveOptions
): Promise<ParsedLayerResult[]> {
  const files = Array.from(fileList);
  if (files.length === 0) return [];

  const COMPANION_EXTS = new Set([
    'tab',
    'map',
    'dat',
    'id',
    'ind',
    'mif',
    'mid',
    'shp',
    'dbf',
    'shx',
    'prj',
    'cpg',
    'sbn',
    'sbx',
  ]);

  const companionGroups = new Map<
    string,
    {
      baseName: string;
      byExt: Map<string, File>;
    }
  >();
  const standaloneFiles: File[] = [];

  for (const file of files) {
    const ext = file.name.split('.').pop()?.toLowerCase() || '';
    const baseName = file.name.replace(/\.[^/.]+$/, '');
    if (COMPANION_EXTS.has(ext)) {
      const key = baseName.toLowerCase();
      const grp = companionGroups.get(key) || { baseName, byExt: new Map<string, File>() };
      grp.byExt.set(ext, file);
      companionGroups.set(key, grp);
    } else {
      standaloneFiles.push(file);
    }
  }

  const results: ParsedLayerResult[] = [];

  // 1. Process grouped multi-file formats (MapInfo TAB/MIF & Shapefile sets)
  for (const [, grp] of companionGroups) {
    const { baseName, byExt } = grp;

    if (byExt.has('tab') || byExt.has('map') || byExt.has('id')) {
      if (!byExt.has('tab')) {
        throw new Error(
          `Bộ file MapInfo "${baseName}" thiếu file định nghĩa "${baseName}.TAB". Vui lòng chọn đầy đủ cả bộ (.TAB, .MAP, .DAT, .ID).`
        );
      }
      const [{ parseMapInfoTabGroup }, tabBuffer, mapBuffer, datBuffer, idBuffer] =
        await Promise.all([
          import('./mapinfoParser'),
          byExt.get('tab')!.arrayBuffer(),
          byExt.has('map') ? byExt.get('map')!.arrayBuffer() : Promise.resolve(undefined),
          byExt.has('dat') ? byExt.get('dat')!.arrayBuffer() : Promise.resolve(undefined),
          byExt.has('id') ? byExt.get('id')!.arrayBuffer() : Promise.resolve(undefined),
        ]);

      const parsed = parseMapInfoTabGroup(
        { baseName, tabBuffer, mapBuffer, datBuffer, idBuffer },
        crsOptions
      );
      results.push(finalizeLayerResult(parsed, `${baseName}.TAB`, crsOptions));
      continue;
    }

    if (byExt.has('mif') || byExt.has('mid')) {
      if (!byExt.has('mif')) {
        throw new Error(
          `File "${baseName}.MID" cần đi kèm file hình học "${baseName}.MIF". Vui lòng chọn cùng lúc cả .MIF và .MID.`
        );
      }
      const [{ parseMapInfoMifGroup }, mifBuffer, midBuffer] = await Promise.all([
        import('./mapinfoParser'),
        byExt.get('mif')!.arrayBuffer(),
        byExt.has('mid') ? byExt.get('mid')!.arrayBuffer() : Promise.resolve(undefined),
      ]);
      const parsed = parseMapInfoMifGroup({ baseName, mifBuffer, midBuffer }, crsOptions);
      results.push(finalizeLayerResult(parsed, `${baseName}.MIF`, crsOptions));
      continue;
    }

    if (byExt.has('shp')) {
      const [{ parseShapefileBuffers }, shpBuffer, dbfBuffer, prjText, cpgText] =
        await Promise.all([
          import('./shapefileParser'),
          byExt.get('shp')!.arrayBuffer(),
          byExt.has('dbf') ? byExt.get('dbf')!.arrayBuffer() : Promise.resolve(undefined),
          byExt.has('prj') ? byExt.get('prj')!.text() : Promise.resolve(null),
          byExt.has('cpg') ? byExt.get('cpg')!.text() : Promise.resolve(null),
        ]);
      const parsed = parseShapefileBuffers(
        { baseName, shpBuffer, dbfBuffer, prjText, cpgText },
        crsOptions
      );
      results.push(
        finalizeLayerResult(
          {
            name: parsed.name,
            format: 'shapefile',
            data: parsed.data,
            vn2000Meta: parsed.vn2000Meta,
          },
          `${baseName}.shp`,
          crsOptions
        )
      );
      continue;
    }

    // Orphan companion files without primary geometry file
    const extsPresent = Array.from(byExt.keys())
      .map((e) => `.${e.toUpperCase()}`)
      .join(', ');
    throw new Error(
      `File phụ trợ "${baseName}" (${extsPresent}) không chứa hình học độc lập. Vui lòng chọn kèm file chính (.SHP cho Shapefile hoặc .TAB + .MAP + .ID cho MapInfo).`
    );
  }

  // 2. Process standalone formats
  for (const file of standaloneFiles) {
    const fileName = file.name;
    const ext = fileName.split('.').pop()?.toLowerCase() || '';
    const baseName = fileName.replace(/\.[^/.]+$/, '');

    switch (ext) {
      case 'geojson':
      case 'json': {
        const { parseGeoJsonFile } = await import('./geojsonParser');
        const data = await parseGeoJsonFile(file);
        results.push(
          finalizeLayerResult({ name: baseName, format: 'geojson', data }, fileName, crsOptions)
        );
        break;
      }

      case 'zip': {
        const zipLayers = await parseZipArchiveSmart(file, crsOptions);
        results.push(...zipLayers);
        break;
      }

      case 'kml':
      case 'kmz':
      case 'gpx': {
        const { parseKmlOrGpxFile } = await import('./kmlGpxParser');
        const data = await parseKmlOrGpxFile(file, ext as 'kml' | 'kmz' | 'gpx');
        results.push(
          finalizeLayerResult(
            { name: baseName, format: ext as SourceFileFormat, data },
            fileName,
            crsOptions
          )
        );
        break;
      }

      case 'csv':
      case 'tsv': {
        const { parseCsvOrTsvFile } = await import('./csvParser');
        const data = await parseCsvOrTsvFile(file);
        results.push(
          finalizeLayerResult({ name: baseName, format: 'csv', data }, fileName, crsOptions)
        );
        break;
      }

      case 'xlsx':
      case 'xls': {
        const { parseExcelFile } = await import('./excelParser');
        const sheets = await parseExcelFile(file);
        for (const r of sheets) {
          results.push(
            finalizeLayerResult(
              { name: r.name, format: 'excel', data: r.rawData },
              fileName,
              crsOptions
            )
          );
        }
        break;
      }

      case 'dxf': {
        const { parseDxfFileWithMeta } = await import('./dxfParser');
        const parsed = await parseDxfFileWithMeta(file, crsOptions);
        results.push(
          finalizeLayerResult(
            {
              name: baseName,
              format: 'dxf',
              data: parsed.data,
              vn2000Meta: parsed.vn2000Meta,
            },
            fileName,
            crsOptions
          )
        );
        break;
      }

      case 'dwg': {
        const { parseDwgFile } = await import('./dwgParser');
        const parsed = await parseDwgFile(file, crsOptions);
        results.push(
          finalizeLayerResult(
            {
              name: parsed.name,
              format: 'dwg',
              data: parsed.data,
              vn2000Meta: parsed.vn2000Meta,
            },
            fileName,
            crsOptions
          )
        );
        break;
      }

      case 'dgn': {
        const { parseDgnFile } = await import('./dgnParser');
        const parsed = await parseDgnFile(file, crsOptions);
        results.push(
          finalizeLayerResult(
            {
              name: parsed.name,
              format: 'dgn',
              data: parsed.data,
              vn2000Meta: parsed.vn2000Meta,
            },
            fileName,
            crsOptions
          )
        );
        break;
      }

      case 'mbtiles': {
        const { parseMbtilesFile } = await import('./mbtilesParser');
        const parsed = await parseMbtilesFile(file);
        results.push({
          name: parsed.name,
          format: 'mbtiles',
          data: parsed.data,
          raster: parsed.raster,
        });
        break;
      }

      case 'gpkg': {
        const { parseGeoPackageFile } = await import('./gpkgParser');
        const gpkgLayers = await parseGeoPackageFile(file);
        for (const r of gpkgLayers) {
          results.push(
            finalizeLayerResult(
              { name: `${baseName} - ${r.name}`, format: 'gpkg', data: r.rawData },
              fileName,
              crsOptions
            )
          );
        }
        break;
      }

      default:
        throw new Error(
          `Định dạng .${ext} chưa được hỗ trợ. Hỗ trợ: KML, KMZ, GeoJSON, SHP/ZIP, MapInfo (TAB/MAP/DAT/ID, MIF/MID), MicroStation DGN (V7/V8), AutoCAD (DWG/DXF), MBTiles, GPKG, CSV, Excel (.xlsx/.xls), GPX.`
        );
    }
  }

  return results;
}

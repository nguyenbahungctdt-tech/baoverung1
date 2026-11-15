import type { Feature, FeatureCollection, Geometry } from 'geojson';

export type BasemapId =
  | 'hybrid'
  | 'satellite'
  | 'streets-vector'
  | 'topo-vector'
  | 'gray-vector'
  | 'dark-gray-vector'
  | 'google-hybrid'
  | 'google-satellite'
  | 'google-streets'
  | 'google-terrain';

export type ActiveTool =
  | 'select'
  | 'draw_point'
  | 'draw_line'
  | 'draw_polygon'
  | 'edit_vertices'
  | 'measure_distance'
  | 'measure_area';

export type SourceFileFormat =
  | 'kml'
  | 'kmz'
  | 'geojson'
  | 'shapefile'
  | 'tab'
  | 'mif'
  | 'dgn'
  | 'dwg'
  | 'mbtiles'
  | 'gpkg'
  | 'csv'
  | 'excel'
  | 'gpx'
  | 'dxf'
  | 'custom';

export interface Vn2000DatumShift {
  dx: number;
  dy: number;
  dz: number;
  wxArcsec: number;
  wyArcsec: number;
  wzArcsec: number;
  scalePpm: number;
  is7Param: boolean;
}

export interface Vn2000LayerMeta {
  centralMeridian: number;
  zoneDegrees: 3 | 6;
  presetId?: string;
  label?: string;
  /** True if CRS came from embedded .prj / MapInfo CoordSys rather than fallback preset */
  hasEmbeddedCrs?: boolean;
  /** Optional custom datum shift preserved from MapInfo CoordSys */
  shift?: Vn2000DatumShift;
}

export interface RasterLayerConfig {
  mbtilesId: string;
  format: 'png' | 'jpg' | 'webp';
  bounds: [number, number, number, number]; // [west, south, east, north]
  minzoom: number;
  maxzoom: number;
  tileCount: number;
  description?: string;
  /** Original .mbtiles file size in bytes */
  fileSizeBytes?: number;
  /** Whether inline SQLite bytes are persisted for automatic session reload */
  persistedInSession?: boolean;
  /** Optional inline SQLite bytes (for small MBTiles <= 25MB) so IndexedDB session reload works */
  sqliteBytes?: Uint8Array;
}

export type FilterOperator =
  | 'equals'
  | 'not_equals'
  | 'contains'
  | 'greater_than'
  | 'less_than';

export interface FilterRule {
  id: string;
  field: string;
  operator: FilterOperator;
  value: string;
  enabled: boolean;
}

export interface GisFeature extends Feature<Geometry, Record<string, any>> {
  id: string;
}

export interface GisFeatureCollection extends FeatureCollection<Geometry, Record<string, any>> {
  features: GisFeature[];
}

export interface LayerStats {
  total: number;
  points: number;
  lines: number;
  polygons: number;
}

export interface GisLayer {
  id: string;
  name: string;
  format: SourceFileFormat;
  visible: boolean;
  color: string;
  opacity: number;
  /** Optional attribute field name used to render map labels */
  labelField?: string | null;
  /** Optional VN-2000 projection metadata enabling live KTT reprojection */
  vn2000Meta?: Vn2000LayerMeta;
  /** Optional Raster Tileset metadata (for .mbtiles layers) */
  raster?: RasterLayerConfig;
  /** Standard WGS84 (EPSG:4326) GeoJSON FeatureCollection */
  data: GisFeatureCollection;
  fields: string[];
  stats: LayerStats;
  filters: FilterRule[];
  searchQuery: string;
  createdAt: number;
}

export interface SearchPin {
  lng: number;
  lat: number;
  label: string;
}

export interface AppToast {
  id: number;
  type: 'success' | 'error' | 'info';
  message: string;
}

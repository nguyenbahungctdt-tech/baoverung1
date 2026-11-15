import { create } from 'zustand';
import * as turf from '@turf/turf';
import type {
  ActiveTool,
  AppToast,
  BasemapId,
  FilterRule,
  GisFeature,
  GisFeatureCollection,
  GisLayer,
  RasterLayerConfig,
  SearchPin,
  SourceFileFormat,
  Vn2000LayerMeta,
} from '../types/gis';
import { computeLayerStats, extractLayerFields } from '../services/crs/projService';
import {
  getSavedVn2000Preset,
  reprojectVn2000FeatureCollection,
  saveVn2000PresetId,
  VN2000_PRESETS,
} from '../services/crs/vn2000Service';
import { ensureMbtilesLayerHydrated, unregisterMbtilesDb } from '../services/parsers/mbtilesParser';
import {
  clearWorkspaceSession,
  loadWorkspaceSession,
  saveWorkspaceSession,
} from '../services/storage/sessionStorageService';
import type { Geometry } from 'geojson';

const LAYER_PALETTE = [
  '#f59e0b', // gis.vn Studio Amber Gold
  '#38bdf8', // Sky Blue
  '#10b981', // Emerald
  '#fbbf24', // Warm Gold
  '#06b6d4', // Electric Cyan
  '#fb7185', // Coral Rose
  '#3b82f6', // Cobalt Blue
  '#a855f7', // Violet
];

const MAX_HISTORY = 25;

interface HistorySnapshot {
  layers: GisLayer[];
  activeLayerId: string | null;
}

interface GisStoreState {
  layers: GisLayer[];
  activeLayerId: string | null;
  selectedFeatureId: string | null;
  basemap: BasemapId;
  activeTool: ActiveTool;
  snappingEnabled: boolean;
  isSidebarCollapsed: boolean;
  isAttributeTableOpen: boolean;
  attributeTableHeight: number;
  cursorCoords: { lng: number; lat: number } | null;
  searchPin: SearchPin | null;
  toast: AppToast | null;
  sessionHydrated: boolean;
  activeVn2000PresetId: string;

  // Undo / Redo stacks
  historyPast: HistorySnapshot[];
  historyFuture: HistorySnapshot[];

  // Map triggers
  zoomToLayerTrigger: { layerId: string; timestamp: number } | null;
  zoomAllLayersTrigger: number | null;
  flyToFeatureTrigger: { layerId: string; featureId: string; timestamp: number } | null;
  flyToCoordsTrigger: { lng: number; lat: number; zoom?: number; timestamp: number } | null;
  captureScreenshotTrigger: number | null;
  isExportModalOpen: boolean;

  // Session & Toast
  hydrateSession: () => Promise<void>;
  showToast: (type: AppToast['type'], message: string) => void;
  dismissToast: () => void;

  // History Actions
  recordHistory: () => void;
  undo: () => void;
  redo: () => void;

  // Layer Actions
  addLayer: (params: {
    name: string;
    format: SourceFileFormat;
    data: GisFeatureCollection;
    color?: string;
    vn2000Meta?: Vn2000LayerMeta;
    raster?: RasterLayerConfig;
    skipHistory?: boolean;
  }) => GisLayer;
  setActiveVn2000Preset: (presetId: string) => void;
  reprojectLayerVn2000: (layerId: string, presetId: string) => void;
  removeLayer: (layerId: string) => void;
  clearAllLayers: () => void;
  reorderLayer: (layerId: string, direction: 'up' | 'down') => void;
  duplicateLayer: (layerId: string) => void;
  setActiveLayer: (layerId: string | null) => void;
  toggleLayerVisibility: (layerId: string) => void;
  updateLayerStyle: (
    layerId: string,
    updates: { color?: string; opacity?: number; name?: string; labelField?: string | null }
  ) => void;

  // Selection, Layout & Map Navigation
  setSelectedFeature: (layerId: string | null, featureId: string | null, flyTo?: boolean) => void;
  triggerZoomToLayer: (layerId: string) => void;
  triggerZoomAllLayers: () => void;
  triggerFlyToCoords: (lng: number, lat: number, zoom?: number) => void;
  setSearchPin: (pin: SearchPin | null, flyTo?: boolean) => void;
  triggerCaptureScreenshot: () => void;
  setBasemap: (basemap: BasemapId) => void;
  setActiveTool: (tool: ActiveTool) => void;
  toggleSnapping: () => void;
  toggleSidebarCollapsed: () => void;
  setSidebarCollapsed: (collapsed: boolean) => void;
  setAttributeTableOpen: (open: boolean) => void;
  setAttributeTableHeight: (height: number) => void;
  setCursorCoords: (coords: { lng: number; lat: number } | null) => void;
  setExportModalOpen: (open: boolean) => void;

  // Attribute Editing & Filtering
  updateFeatureProperty: (layerId: string, featureId: string, field: string, value: any) => void;
  addFieldToLayer: (layerId: string, fieldName: string, defaultValue?: any) => void;
  renameFieldInLayer: (layerId: string, oldName: string, newName: string) => void;
  removeFieldFromLayer: (layerId: string, fieldName: string) => void;
  calculateGeometryFields: (layerId: string) => void;
  deleteFeature: (layerId: string, featureId: string) => void;
  setLayerSearchQuery: (layerId: string, query: string) => void;
  addFilterRule: (layerId: string, rule: Omit<FilterRule, 'id'>) => void;
  updateFilterRule: (layerId: string, ruleId: string, updates: Partial<FilterRule>) => void;
  removeFilterRule: (layerId: string, ruleId: string) => void;
  clearLayerFilters: (layerId: string) => void;

  // Geometry Drawing & Editing
  addFeatureToLayer: (
    layerId: string,
    geometry: Geometry,
    properties?: Record<string, any>
  ) => GisFeature;
  updateFeatureGeometry: (
    layerId: string,
    featureId: string,
    geometry: Geometry,
    options?: { skipHistory?: boolean }
  ) => void;
  createNewDrawingLayer: (name?: string) => GisLayer;
}

export function normalizeFeatureCollection(fc: any): GisFeatureCollection {
  const rawFeatures = Array.isArray(fc?.features) ? fc.features : [];
  if (
    fc?.type === 'FeatureCollection' &&
    rawFeatures.every(
      (f: any) =>
        f &&
        f.type === 'Feature' &&
        f.geometry &&
        typeof f.id === 'string' &&
        f.properties &&
        f.properties.__geogis_id === f.id
    )
  ) {
    return fc as GisFeatureCollection;
  }

  const features: GisFeature[] = rawFeatures
    .filter((f: any) => f && f.geometry)
    .map((f: any, idx: number) => {
      const id = String(f.id ?? f.properties?.__geogis_id ?? `feat_${Date.now()}_${idx}`);
      const props = { ...(f.properties || {}), __geogis_id: id };
      return {
        type: 'Feature',
        id,
        geometry: f.geometry,
        properties: props,
      };
    });

  return {
    type: 'FeatureCollection',
    features,
  };
}

export function filterLayerFeatures(layer: GisLayer): GisFeature[] {
  const q = layer.searchQuery.trim().toLowerCase();
  const activeRules = layer.filters.filter((r) => r.enabled && r.field);

  if (!q && activeRules.length === 0) {
    return layer.data.features;
  }

  return layer.data.features.filter((feat) => {
    const props = feat.properties || {};

    if (q) {
      const matchesSearch = Object.entries(props).some(([k, v]) => {
        if (k === '__geogis_id') return false;
        return String(v ?? '')
          .toLowerCase()
          .includes(q);
      });
      if (!matchesSearch) return false;
    }

    for (const rule of activeRules) {
      const rawVal = props[rule.field];
      const strVal = String(rawVal ?? '').toLowerCase();
      const targetStr = rule.value.toLowerCase();
      const numVal = Number(rawVal);
      const targetNum = Number(rule.value);

      switch (rule.operator) {
        case 'equals':
          if (strVal !== targetStr) return false;
          break;
        case 'not_equals':
          if (strVal === targetStr) return false;
          break;
        case 'contains':
          if (!strVal.includes(targetStr)) return false;
          break;
        case 'greater_than':
          if (Number.isNaN(numVal) || Number.isNaN(targetNum) || !(numVal > targetNum)) {
            return false;
          }
          break;
        case 'less_than':
          if (Number.isNaN(numVal) || Number.isNaN(targetNum) || !(numVal < targetNum)) {
            return false;
          }
          break;
      }
    }

    return true;
  });
}

function syncDynamicGeometryProps(
  props: Record<string, any>,
  geometry: Geometry
): Record<string, any> {
  const next = { ...props };
  try {
    const feat = { type: 'Feature' as const, geometry, properties: {} };
    if (geometry.type === 'Point') {
      if ('KinhDo' in next) next.KinhDo = Number(geometry.coordinates[0].toFixed(6));
      if ('ViDo' in next) next.ViDo = Number(geometry.coordinates[1].toFixed(6));
    } else if (geometry.type === 'LineString' || geometry.type === 'MultiLineString') {
      const lenKm = turf.length(feat as any, { units: 'kilometers' });
      if ('ChieuDai_m' in next) next.ChieuDai_m = Number((lenKm * 1000).toFixed(1));
      if ('ChieuDai_km' in next) next.ChieuDai_km = Number(lenKm.toFixed(3));
    } else if (geometry.type === 'Polygon' || geometry.type === 'MultiPolygon') {
      const areaSqm = turf.area(feat as any);
      if ('DienTich_m2' in next) next.DienTich_m2 = Number(areaSqm.toFixed(1));
      if ('DienTich_ha' in next) next.DienTich_ha = Number((areaSqm / 10000).toFixed(4));
      if ('ChuVi_m' in next) {
        const line = turf.polygonToLine(feat as any);
        const perimM = turf.length(line as any, { units: 'kilometers' }) * 1000;
        next.ChuVi_m = Number(perimM.toFixed(1));
      }
    }
  } catch {
    // Ignore invalid transient geometry
  }
  return next;
}

const BASEMAP_STORAGE_KEY = 'geogis_bandonen';
const TABLE_HEIGHT_STORAGE_KEY = 'geogis_table_height';

const VALID_BASEMAPS = new Set<BasemapId>([
  'hybrid',
  'satellite',
  'streets-vector',
  'topo-vector',
  'gray-vector',
  'dark-gray-vector',
  'google-hybrid',
  'google-satellite',
  'google-streets',
  'google-terrain',
]);

function readInitialBasemap(): BasemapId {
  try {
    const saved = window.localStorage.getItem(BASEMAP_STORAGE_KEY) as BasemapId | null;
    if (saved && VALID_BASEMAPS.has(saved)) {
      return saved;
    }
  } catch {
    // Ignore
  }
  return 'google-hybrid';
}

function readInitialTableHeight(): number {
  try {
    const saved = Number(window.localStorage.getItem(TABLE_HEIGHT_STORAGE_KEY));
    if (Number.isFinite(saved) && saved >= 180 && saved <= 720) {
      return saved;
    }
  } catch {
    // Ignore
  }
  return 300;
}

let hydratingSessionPromise: Promise<void> | null = null;
let saveSessionTimer: ReturnType<typeof setTimeout> | null = null;

export function cancelScheduledSessionSave() {
  if (saveSessionTimer) {
    clearTimeout(saveSessionTimer);
    saveSessionTimer = null;
  }
}

function scheduleSessionSave(layers: GisLayer[], activeLayerId: string | null) {
  cancelScheduledSessionSave();
  saveSessionTimer = setTimeout(() => {
    saveSessionTimer = null;
    if (layers.length === 0) {
      void clearWorkspaceSession();
    } else {
      void saveWorkspaceSession({
        layers,
        activeLayerId,
        updatedAt: Date.now(),
      });
    }
  }, 600);
}

let toastTimer: ReturnType<typeof setTimeout> | null = null;

/**
 * Structural-sharing snapshot: all store actions update layers/features immutably (copy-on-write),
 * so snapshots share unchanged layers, features, geometries, and large MBTiles buffers by reference
 * instead of deep-cloning the entire workspace on every edit.
 */
function createHistorySnapshot(
  state: Pick<GisStoreState, 'layers' | 'activeLayerId'>
): HistorySnapshot {
  return {
    layers: [...state.layers],
    activeLayerId: state.activeLayerId,
  };
}

export const useGisStore = create<GisStoreState>((set, get) => {
  const pushSnapshot = (state: GisStoreState): HistorySnapshot[] => {
    const snap = createHistorySnapshot(state);
    const nextPast = [...state.historyPast, snap];
    return nextPast.length > MAX_HISTORY ? nextPast.slice(nextPast.length - MAX_HISTORY) : nextPast;
  };

  return {
    layers: [],
    activeLayerId: null,
    selectedFeatureId: null,
    basemap: readInitialBasemap(),
    activeTool: 'select',
    snappingEnabled: true,
    isSidebarCollapsed: typeof window !== 'undefined' ? window.innerWidth < 860 : false,
    isAttributeTableOpen: false,
    attributeTableHeight: readInitialTableHeight(),
    cursorCoords: null,
    searchPin: null,
    toast: null,
    sessionHydrated: false,
    activeVn2000PresetId: getSavedVn2000Preset().id,

    historyPast: [],
    historyFuture: [],

    zoomToLayerTrigger: null,
    zoomAllLayersTrigger: null,
    flyToFeatureTrigger: null,
    flyToCoordsTrigger: null,
    captureScreenshotTrigger: null,
    isExportModalOpen: false,

    hydrateSession: async () => {
      if (get().sessionHydrated) return;
      if (hydratingSessionPromise) return hydratingSessionPromise;

      hydratingSessionPromise = (async () => {
        try {
          const saved = await loadWorkspaceSession();
          const currentLayers = get().layers;
          if (
            saved &&
            Array.isArray(saved.layers) &&
            saved.layers.length > 0 &&
            currentLayers.length === 0
          ) {
            const hydratedLayers: GisLayer[] = [];
            const skippedMbtilesNames: string[] = [];

            for (const l of saved.layers) {
              if (l.raster) {
                const ok = await ensureMbtilesLayerHydrated(l.raster);
                if (!ok) {
                  skippedMbtilesNames.push(l.name);
                  continue;
                }
              }
              hydratedLayers.push(l);
            }

            // Guard in case user added layers or cleared while async hydration was running
            if (get().layers.length > 0) {
              set({ sessionHydrated: true });
              return;
            }

            if (hydratedLayers.length > 0) {
              const activeId =
                saved.activeLayerId && hydratedLayers.some((l) => l.id === saved.activeLayerId)
                  ? saved.activeLayerId
                  : hydratedLayers[0].id;
              set({
                layers: hydratedLayers,
                activeLayerId: activeId,
                sessionHydrated: true,
                zoomAllLayersTrigger: Date.now(),
              });
              if (skippedMbtilesNames.length > 0) {
                scheduleSessionSave(hydratedLayers, activeId);
              }
            } else {
              set({ sessionHydrated: true });
              if (skippedMbtilesNames.length > 0) {
                cancelScheduledSessionSave();
                void clearWorkspaceSession();
              }
            }

            if (skippedMbtilesNames.length > 0) {
              get().showToast(
                'info',
                `Lớp MBTiles "${skippedMbtilesNames.join(', ')}" (> 25 MB) không lưu tự động vào bộ nhớ trình duyệt — vui lòng chọn mở lại file từ máy.`
              );
            }
          } else {
            set({ sessionHydrated: true });
          }
        } finally {
          hydratingSessionPromise = null;
        }
      })();

      return hydratingSessionPromise;
    },

    showToast: (type, message) => {
      if (toastTimer) clearTimeout(toastTimer);
      const id = Date.now();
      set({ toast: { id, type, message } });
      toastTimer = setTimeout(() => {
        set((s) => (s.toast?.id === id ? { toast: null } : s));
      }, 4500);
    },

    dismissToast: () => set({ toast: null }),

    recordHistory: () =>
      set((state) => ({
        historyPast: pushSnapshot(state),
        historyFuture: [],
      })),

    undo: () => {
      const state = get();
      if (state.historyPast.length === 0) return;
      const previous = state.historyPast[state.historyPast.length - 1];
      const remainingPast = state.historyPast.slice(0, -1);
      const currentSnap = createHistorySnapshot(state);
      set({
        layers: previous.layers,
        activeLayerId: previous.activeLayerId,
        selectedFeatureId: null,
        historyPast: remainingPast,
        historyFuture: [currentSnap, ...state.historyFuture].slice(0, MAX_HISTORY),
      });
      scheduleSessionSave(previous.layers, previous.activeLayerId);
      get().showToast('info', 'Đã hoàn tác thao tác trước đó (Undo).');
    },

    redo: () => {
      const state = get();
      if (state.historyFuture.length === 0) return;
      const next = state.historyFuture[0];
      const remainingFuture = state.historyFuture.slice(1);
      const currentSnap = createHistorySnapshot(state);
      set({
        layers: next.layers,
        activeLayerId: next.activeLayerId,
        selectedFeatureId: null,
        historyPast: [...state.historyPast, currentSnap].slice(-MAX_HISTORY),
        historyFuture: remainingFuture,
      });
      scheduleSessionSave(next.layers, next.activeLayerId);
      get().showToast('info', 'Đã làm lại thao tác (Redo).');
    },

    addLayer: ({ name, format, data, color, vn2000Meta, raster, skipHistory }) => {
      const normalizedData = normalizeFeatureCollection(data);
      const fields = extractLayerFields(normalizedData);
      const stats = computeLayerStats(normalizedData);

      const existingCount = get().layers.length;
      const assignedColor = color || LAYER_PALETTE[existingCount % LAYER_PALETTE.length];
      const layerId = `layer_${Date.now()}_${Math.random().toString(36).slice(2, 7)}`;

      const newLayer: GisLayer = {
        id: layerId,
        name,
        format,
        visible: true,
        color: assignedColor,
        opacity: raster ? 0.95 : 0.75,
        labelField: null,
        vn2000Meta,
        raster,
        data: normalizedData,
        fields,
        stats,
        filters: [],
        searchQuery: '',
        createdAt: Date.now(),
      };

      set((state) => {
        const nextLayers = [newLayer, ...state.layers];
        scheduleSessionSave(nextLayers, layerId);
        return {
          historyPast: skipHistory ? state.historyPast : pushSnapshot(state),
          historyFuture: skipHistory ? state.historyFuture : [],
          layers: nextLayers,
          activeLayerId: layerId,
          zoomToLayerTrigger: { layerId, timestamp: Date.now() },
        };
      });

      return newLayer;
    },

    setActiveVn2000Preset: (presetId) => {
      const preset = saveVn2000PresetId(presetId);
      const state = get();
      const regimeLabel =
        preset.group === '6deg_common'
          ? 'Múi 6° dùng chung'
          : preset.group === '3deg_before'
          ? 'Múi 3° trước sáp nhập'
          : 'Múi 3° sau sáp nhập';

      const allVn2000 = state.layers.filter((l) => Boolean(l.vn2000Meta));
      if (allVn2000.length === 0) {
        set({ activeVn2000PresetId: preset.id });
        get().showToast(
          'info',
          `Đã chọn KTT: ${preset.province} (${preset.meridianDms} • ${regimeLabel}).`
        );
        return;
      }

      const hasUnembedded = allVn2000.some((l) => !l.vn2000Meta?.hasEmbeddedCrs);
      const targetIds = new Set(
        allVn2000
          .filter(
            (l) =>
              !l.vn2000Meta?.hasEmbeddedCrs ||
              l.id === state.activeLayerId ||
              !hasUnembedded
          )
          .map((l) => l.id)
      );

      let reprojectedCount = 0;
      let singleTargetId: string | null = null;

      const nextLayers = state.layers.map((l) => {
        if (!targetIds.has(l.id) || !l.vn2000Meta) return l;
        reprojectedCount++;
        singleTargetId = l.id;

        const { data: reprojected, vn2000Meta } = reprojectVn2000FeatureCollection(
          l.data,
          l.vn2000Meta,
          preset.centralMeridian,
          preset.zoneDegrees,
          preset.province,
          preset.id
        );

        const syncedFeatures = reprojected.features.map((f) =>
          f.geometry ? { ...f, properties: syncDynamicGeometryProps(f.properties, f.geometry) } : f
        );
        const normalized = normalizeFeatureCollection({
          ...reprojected,
          features: syncedFeatures,
        });

        return {
          ...l,
          data: normalized,
          vn2000Meta,
        };
      });

      if (reprojectedCount === 0) {
        set({ activeVn2000PresetId: preset.id });
        get().showToast(
          'info',
          `Đã chọn KTT VN-2000: ${preset.province} (${preset.meridianDms} • Múi ${preset.zoneDegrees}°).`
        );
        return;
      }

      scheduleSessionSave(nextLayers, state.activeLayerId);
      const now = Date.now();
      set({
        activeVn2000PresetId: preset.id,
        historyPast: pushSnapshot(state),
        historyFuture: [],
        layers: nextLayers,
        ...(reprojectedCount === 1 && singleTargetId
          ? { zoomToLayerTrigger: { layerId: singleTargetId, timestamp: now } }
          : { zoomAllLayersTrigger: now }),
      });

      get().showToast(
        'success',
        `Đã áp dụng KTT ${preset.province} (${preset.meridianDms} • ${regimeLabel}) và cập nhật ${reprojectedCount} lớp trên bản đồ!`
      );
    },

    reprojectLayerVn2000: (layerId, presetId) => {
      const preset = VN2000_PRESETS.find((p) => p.id === presetId);
      if (!preset) return;
      const state = get();
      const target = state.layers.find((l) => l.id === layerId);
      if (!target || !target.vn2000Meta) return;

      const { data: reprojected, vn2000Meta } = reprojectVn2000FeatureCollection(
        target.data,
        target.vn2000Meta,
        preset.centralMeridian,
        preset.zoneDegrees,
        preset.province,
        preset.id
      );

      const syncedFeatures = reprojected.features.map((f) =>
        f.geometry ? { ...f, properties: syncDynamicGeometryProps(f.properties, f.geometry) } : f
      );
      const normalized = normalizeFeatureCollection({
        ...reprojected,
        features: syncedFeatures,
      });

      set((curr) => {
        const nextLayers = curr.layers.map((l) =>
          l.id === layerId
            ? {
                ...l,
                data: normalized,
                vn2000Meta,
              }
            : l
        );
        scheduleSessionSave(nextLayers, curr.activeLayerId);
        return {
          historyPast: pushSnapshot(curr),
          historyFuture: [],
          layers: nextLayers,
          zoomToLayerTrigger: { layerId, timestamp: Date.now() },
        };
      });

      get().showToast(
        'success',
        `Đã chiếu lại lớp "${target.name}" sang hệ VN-2000: ${preset.province} (${preset.meridianDms} • Múi ${preset.zoneDegrees}°).`
      );
    },

    removeLayer: (layerId) =>
      set((state) => {
        const remaining = state.layers.filter((l) => l.id !== layerId);
        const nextActive =
          state.activeLayerId === layerId ? (remaining[0]?.id ?? null) : state.activeLayerId;
        scheduleSessionSave(remaining, nextActive);
        return {
          historyPast: pushSnapshot(state),
          historyFuture: [],
          layers: remaining,
          activeLayerId: nextActive,
          selectedFeatureId: state.activeLayerId === layerId ? null : state.selectedFeatureId,
        };
      }),

    clearAllLayers: () =>
      set((state) => {
        if (state.layers.length === 0) return state;
        cancelScheduledSessionSave();
        void clearWorkspaceSession();
        return {
          historyPast: pushSnapshot(state),
          historyFuture: [],
          layers: [],
          activeLayerId: null,
          selectedFeatureId: null,
          isAttributeTableOpen: false,
        };
      }),

    reorderLayer: (layerId, direction) =>
      set((state) => {
        const idx = state.layers.findIndex((l) => l.id === layerId);
        if (idx === -1) return state;
        const targetIdx = direction === 'up' ? idx - 1 : idx + 1;
        if (targetIdx < 0 || targetIdx >= state.layers.length) return state;

        const nextLayers = [...state.layers];
        const [moved] = nextLayers.splice(idx, 1);
        nextLayers.splice(targetIdx, 0, moved);
        scheduleSessionSave(nextLayers, state.activeLayerId);
        return {
          historyPast: pushSnapshot(state),
          historyFuture: [],
          layers: nextLayers,
        };
      }),

    duplicateLayer: (layerId) =>
      set((state) => {
        const src = state.layers.find((l) => l.id === layerId);
        if (!src) return state;
        const now = Date.now();
        const copyId = `layer_${now}_${Math.random().toString(36).slice(2, 7)}`;
        const clonedFeatures: GisFeature[] = src.data.features.map((f, idx) => {
          const featId = `feat_${now}_${idx}_${Math.random().toString(36).slice(2, 5)}`;
          return {
            type: 'Feature',
            id: featId,
            geometry: structuredClone(f.geometry),
            properties: { ...(f.properties || {}), __geogis_id: featId },
          };
        });
        const nextColor = LAYER_PALETTE[(state.layers.length + 1) % LAYER_PALETTE.length];
        const copyLayer: GisLayer = {
          ...src,
          id: copyId,
          name: `${src.name} (Bản sao)`,
          color: nextColor,
          fields: [...src.fields],
          stats: { ...src.stats },
          filters: src.filters.map((r) => ({ ...r })),
          vn2000Meta: src.vn2000Meta ? { ...src.vn2000Meta } : undefined,
          // Share read-only raster config / sqliteBytes without duplicating large buffers
          raster: src.raster ? { ...src.raster } : undefined,
          data: {
            type: 'FeatureCollection',
            features: clonedFeatures,
          },
          createdAt: now,
        };
        const nextLayers = [copyLayer, ...state.layers];
        scheduleSessionSave(nextLayers, copyId);
        return {
          historyPast: pushSnapshot(state),
          historyFuture: [],
          layers: nextLayers,
          activeLayerId: copyId,
        };
      }),

    setActiveLayer: (layerId) =>
      set((state) => {
        scheduleSessionSave(state.layers, layerId);
        return {
          activeLayerId: layerId,
          selectedFeatureId: null,
        };
      }),

    toggleLayerVisibility: (layerId) =>
      set((state) => {
        const nextLayers = state.layers.map((l) =>
          l.id === layerId ? { ...l, visible: !l.visible } : l
        );
        scheduleSessionSave(nextLayers, state.activeLayerId);
        return { layers: nextLayers };
      }),

    updateLayerStyle: (layerId, updates) =>
      set((state) => {
        const nextLayers = state.layers.map((l) => (l.id === layerId ? { ...l, ...updates } : l));
        scheduleSessionSave(nextLayers, state.activeLayerId);
        return { layers: nextLayers };
      }),

    setSelectedFeature: (layerId, featureId, flyTo = false) =>
      set((state) => ({
        activeLayerId: layerId ?? state.activeLayerId,
        selectedFeatureId: featureId,
        flyToFeatureTrigger:
          flyTo && layerId && featureId
            ? { layerId, featureId, timestamp: Date.now() }
            : state.flyToFeatureTrigger,
      })),

    triggerZoomToLayer: (layerId) =>
      set({
        activeLayerId: layerId,
        zoomToLayerTrigger: { layerId, timestamp: Date.now() },
      }),

    triggerZoomAllLayers: () =>
      set({
        zoomAllLayersTrigger: Date.now(),
      }),

    triggerFlyToCoords: (lng, lat, zoom = 16) =>
      set({
        flyToCoordsTrigger: { lng, lat, zoom, timestamp: Date.now() },
      }),

    setSearchPin: (searchPin, flyTo = false) =>
      set((state) => ({
        searchPin,
        flyToCoordsTrigger:
          flyTo && searchPin
            ? { lng: searchPin.lng, lat: searchPin.lat, zoom: 16, timestamp: Date.now() }
            : state.flyToCoordsTrigger,
      })),

    triggerCaptureScreenshot: () =>
      set({
        captureScreenshotTrigger: Date.now(),
      }),

    setBasemap: (basemap) => {
      try {
        window.localStorage.setItem(BASEMAP_STORAGE_KEY, basemap);
      } catch {
        // Ignore
      }
      set({ basemap });
    },

    setActiveTool: (activeTool) => set({ activeTool }),
    toggleSnapping: () => set((s) => ({ snappingEnabled: !s.snappingEnabled })),
    toggleSidebarCollapsed: () => set((s) => ({ isSidebarCollapsed: !s.isSidebarCollapsed })),
    setSidebarCollapsed: (isSidebarCollapsed) => set({ isSidebarCollapsed }),
    setAttributeTableOpen: (isAttributeTableOpen) => set({ isAttributeTableOpen }),

    setAttributeTableHeight: (height) => {
      const clamped = Math.max(180, Math.min(720, Math.round(height)));
      try {
        window.localStorage.setItem(TABLE_HEIGHT_STORAGE_KEY, String(clamped));
      } catch {
        // Ignore
      }
      set({ attributeTableHeight: clamped });
    },

    setCursorCoords: (cursorCoords) => set({ cursorCoords }),
    setExportModalOpen: (isExportModalOpen) => set({ isExportModalOpen }),

    updateFeatureProperty: (layerId, featureId, field, value) =>
      set((state) => {
        const nextLayers = state.layers.map((l) => {
          if (l.id !== layerId) return l;
          const nextFields = l.fields.includes(field) ? l.fields : [...l.fields, field];
          const updateFeat = (f: GisFeature): GisFeature =>
            f.id === featureId ? { ...f, properties: { ...f.properties, [field]: value } } : f;
          return {
            ...l,
            fields: nextFields,
            data: { ...l.data, features: l.data.features.map(updateFeat) },
          };
        });
        scheduleSessionSave(nextLayers, state.activeLayerId);
        return {
          historyPast: pushSnapshot(state),
          historyFuture: [],
          layers: nextLayers,
        };
      }),

    addFieldToLayer: (layerId, fieldName, defaultValue = '') =>
      set((state) => {
        const trimmed = fieldName.trim();
        if (!trimmed || trimmed === '__geogis_id') return state;
        const nextLayers = state.layers.map((l) => {
          if (l.id !== layerId || l.fields.includes(trimmed)) return l;
          const addProp = (f: GisFeature): GisFeature => ({
            ...f,
            properties: { ...f.properties, [trimmed]: defaultValue },
          });
          return {
            ...l,
            fields: [...l.fields, trimmed],
            data: { ...l.data, features: l.data.features.map(addProp) },
          };
        });
        scheduleSessionSave(nextLayers, state.activeLayerId);
        return {
          historyPast: pushSnapshot(state),
          historyFuture: [],
          layers: nextLayers,
        };
      }),

    renameFieldInLayer: (layerId, oldName, newName) =>
      set((state) => {
        const trimmed = newName.trim();
        if (!trimmed || trimmed === oldName || trimmed === '__geogis_id') return state;
        const target = state.layers.find((l) => l.id === layerId);
        if (!target || target.fields.includes(trimmed)) return state;

        const nextLayers = state.layers.map((l) => {
          if (l.id !== layerId) return l;
          const nextFields = l.fields.map((fld) => (fld === oldName ? trimmed : fld));
          const nextFeatures = l.data.features.map((f) => {
            const nextProps = { ...f.properties };
            nextProps[trimmed] = nextProps[oldName];
            delete nextProps[oldName];
            return { ...f, properties: nextProps };
          });
          return {
            ...l,
            fields: nextFields,
            labelField: l.labelField === oldName ? trimmed : l.labelField,
            filters: l.filters.map((r) => (r.field === oldName ? { ...r, field: trimmed } : r)),
            data: { ...l.data, features: nextFeatures },
          };
        });
        scheduleSessionSave(nextLayers, state.activeLayerId);
        return {
          historyPast: pushSnapshot(state),
          historyFuture: [],
          layers: nextLayers,
        };
      }),

    removeFieldFromLayer: (layerId, fieldName) =>
      set((state) => {
        const nextLayers = state.layers.map((l) => {
          if (l.id !== layerId) return l;
          const stripProp = (f: GisFeature): GisFeature => {
            const nextProps = { ...f.properties };
            delete nextProps[fieldName];
            return { ...f, properties: nextProps };
          };
          return {
            ...l,
            fields: l.fields.filter((fld) => fld !== fieldName),
            labelField: l.labelField === fieldName ? null : l.labelField,
            filters: l.filters.filter((r) => r.field !== fieldName),
            data: { ...l.data, features: l.data.features.map(stripProp) },
          };
        });
        scheduleSessionSave(nextLayers, state.activeLayerId);
        return {
          historyPast: pushSnapshot(state),
          historyFuture: [],
          layers: nextLayers,
        };
      }),

    calculateGeometryFields: (layerId) => {
      const state = get();
      const target = state.layers.find((l) => l.id === layerId);
      if (!target || target.data.features.length === 0) return;

      const addedFields = new Set<string>(target.fields);
      const updatedFeatures = target.data.features.map((f) => {
        const g = f.geometry;
        if (!g) return f;
        const props = { ...f.properties };
        try {
          if (g.type === 'Point') {
            props.ViDo = Number(g.coordinates[1].toFixed(6));
            props.KinhDo = Number(g.coordinates[0].toFixed(6));
            addedFields.add('ViDo');
            addedFields.add('KinhDo');
          } else if (g.type === 'MultiPoint' && g.coordinates[0]) {
            props.ViDo = Number(g.coordinates[0][1].toFixed(6));
            props.KinhDo = Number(g.coordinates[0][0].toFixed(6));
            addedFields.add('ViDo');
            addedFields.add('KinhDo');
          } else if (g.type === 'LineString' || g.type === 'MultiLineString') {
            const lenKm = turf.length(f as any, { units: 'kilometers' });
            props.ChieuDai_m = Number((lenKm * 1000).toFixed(1));
            props.ChieuDai_km = Number(lenKm.toFixed(3));
            addedFields.add('ChieuDai_m');
            addedFields.add('ChieuDai_km');
          } else if (g.type === 'Polygon' || g.type === 'MultiPolygon') {
            const areaSqm = turf.area(f as any);
            const line = turf.polygonToLine(f as any);
            const perimM = turf.length(line as any, { units: 'kilometers' }) * 1000;
            props.DienTich_m2 = Number(areaSqm.toFixed(1));
            props.DienTich_ha = Number((areaSqm / 10000).toFixed(4));
            props.ChuVi_m = Number(perimM.toFixed(1));
            addedFields.add('DienTich_m2');
            addedFields.add('DienTich_ha');
            addedFields.add('ChuVi_m');
          }
        } catch {
          // Ignore malformed geometry
        }
        return { ...f, properties: props };
      });

      set((curr) => {
        const nextLayers = curr.layers.map((l) =>
          l.id === layerId
            ? {
                ...l,
                fields: Array.from(addedFields),
                data: { ...l.data, features: updatedFeatures },
              }
            : l
        );
        scheduleSessionSave(nextLayers, curr.activeLayerId);
        return {
          historyPast: pushSnapshot(curr),
          historyFuture: [],
          layers: nextLayers,
        };
      });

      get().showToast(
        'success',
        `Đã tự động tính toán cột hình học (Diện tích / Chu vi / Chiều dài / Tọa độ) cho lớp "${target.name}".`
      );
    },

    deleteFeature: (layerId, featureId) =>
      set((state) => {
        const nextLayers = state.layers.map((l) => {
          if (l.id !== layerId) return l;
          const nextData = {
            ...l.data,
            features: l.data.features.filter((f) => f.id !== featureId),
          };
          return {
            ...l,
            data: nextData,
            stats: computeLayerStats(nextData),
          };
        });
        scheduleSessionSave(nextLayers, state.activeLayerId);
        return {
          historyPast: pushSnapshot(state),
          historyFuture: [],
          selectedFeatureId: state.selectedFeatureId === featureId ? null : state.selectedFeatureId,
          layers: nextLayers,
        };
      }),

    setLayerSearchQuery: (layerId, searchQuery) =>
      set((state) => {
        const nextLayers = state.layers.map((l) => (l.id === layerId ? { ...l, searchQuery } : l));
        scheduleSessionSave(nextLayers, state.activeLayerId);
        return { layers: nextLayers };
      }),

    addFilterRule: (layerId, rule) =>
      set((state) => {
        const nextLayers = state.layers.map((l) =>
          l.id === layerId
            ? {
                ...l,
                filters: [...l.filters, { ...rule, id: `rule_${Date.now()}` }],
              }
            : l
        );
        scheduleSessionSave(nextLayers, state.activeLayerId);
        return { layers: nextLayers };
      }),

    updateFilterRule: (layerId, ruleId, updates) =>
      set((state) => {
        const nextLayers = state.layers.map((l) =>
          l.id === layerId
            ? {
                ...l,
                filters: l.filters.map((r) => (r.id === ruleId ? { ...r, ...updates } : r)),
              }
            : l
        );
        scheduleSessionSave(nextLayers, state.activeLayerId);
        return { layers: nextLayers };
      }),

    removeFilterRule: (layerId, ruleId) =>
      set((state) => {
        const nextLayers = state.layers.map((l) =>
          l.id === layerId ? { ...l, filters: l.filters.filter((r) => r.id !== ruleId) } : l
        );
        scheduleSessionSave(nextLayers, state.activeLayerId);
        return { layers: nextLayers };
      }),

    clearLayerFilters: (layerId) =>
      set((state) => {
        const nextLayers = state.layers.map((l) =>
          l.id === layerId ? { ...l, filters: [], searchQuery: '' } : l
        );
        scheduleSessionSave(nextLayers, state.activeLayerId);
        return { layers: nextLayers };
      }),

    addFeatureToLayer: (layerId, geometry, properties = {}) => {
      const featId = `feat_${Date.now()}_${Math.random().toString(36).slice(2, 6)}`;
      const baseProps = {
        TenDoiTuong: `Đối tượng #${Date.now().toString().slice(-4)}`,
        ...properties,
        __geogis_id: featId,
      };

      const newFeat: GisFeature = {
        type: 'Feature',
        id: featId,
        geometry,
        properties: baseProps,
      };

      set((state) => {
        const nextLayers = state.layers.map((l) => {
          if (l.id !== layerId) return l;
          const nextData: GisFeatureCollection = {
            type: 'FeatureCollection',
            features: [...l.data.features, newFeat],
          };
          const mergedFields = Array.from(
            new Set([...l.fields, ...extractLayerFields(nextData)])
          );
          return {
            ...l,
            data: nextData,
            fields: mergedFields,
            stats: computeLayerStats(nextData),
          };
        });
        scheduleSessionSave(nextLayers, layerId);
        return {
          historyPast: pushSnapshot(state),
          historyFuture: [],
          activeLayerId: layerId,
          selectedFeatureId: featId,
          layers: nextLayers,
        };
      });

      return newFeat;
    },

    updateFeatureGeometry: (layerId, featureId, geometry, options) =>
      set((state) => {
        const nextLayers = state.layers.map((l) => {
          if (l.id !== layerId) return l;
          const updateGeom = (f: GisFeature): GisFeature =>
            f.id === featureId
              ? {
                  ...f,
                  geometry,
                  properties: syncDynamicGeometryProps(f.properties || {}, geometry),
                }
              : f;
          const nextData = { ...l.data, features: l.data.features.map(updateGeom) };
          return {
            ...l,
            data: nextData,
            stats: computeLayerStats(nextData),
          };
        });
        scheduleSessionSave(nextLayers, state.activeLayerId);
        return {
          historyPast: options?.skipHistory ? state.historyPast : pushSnapshot(state),
          historyFuture: options?.skipHistory ? state.historyFuture : [],
          layers: nextLayers,
        };
      }),

    createNewDrawingLayer: (name = 'Lớp Bản Vẽ Mới') => {
      const emptyFc: GisFeatureCollection = {
        type: 'FeatureCollection',
        features: [],
      };
      const created = get().addLayer({
        name,
        format: 'custom',
        data: emptyFc,
      });

      set((state) => {
        const nextLayers = state.layers.map((l) =>
          l.id === created.id ? { ...l, fields: ['TenDoiTuong', 'GhiChu'] } : l
        );
        scheduleSessionSave(nextLayers, created.id);
        return { layers: nextLayers };
      });
      return created;
    },
  };
});

// Automatically close evicted MBTiles SQLite WASM databases once no longer reachable in layers or Undo/Redo stacks
const trackedStoreMbtilesIds = new Set<string>();
useGisStore.subscribe((state, prevState) => {
  if (
    state.layers === prevState.layers &&
    state.historyPast === prevState.historyPast &&
    state.historyFuture === prevState.historyFuture
  ) {
    return;
  }

  const reachableIds = new Set<string>();
  const collectFromLayers = (list: GisLayer[]) => {
    for (let i = 0; i < list.length; i++) {
      const id = list[i].raster?.mbtilesId;
      if (id) {
        reachableIds.add(id);
        trackedStoreMbtilesIds.add(id);
      }
    }
  };

  collectFromLayers(state.layers);
  for (let i = 0; i < state.historyPast.length; i++) {
    collectFromLayers(state.historyPast[i].layers);
  }
  for (let i = 0; i < state.historyFuture.length; i++) {
    collectFromLayers(state.historyFuture[i].layers);
  }

  for (const trackedId of Array.from(trackedStoreMbtilesIds)) {
    if (!reachableIds.has(trackedId)) {
      unregisterMbtilesDb(trackedId);
      trackedStoreMbtilesIds.delete(trackedId);
    }
  }
});

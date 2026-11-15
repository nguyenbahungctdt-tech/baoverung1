import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import maplibregl from 'maplibre-gl';
import * as turf from '@turf/turf';
import { useGisStore, filterLayerFeatures } from '../../store/useGisStore';
import { BASEMAP_CONFIGS, BasemapSwitcher } from './BasemapSwitcher';
import { DrawToolbar } from './DrawToolbar';
import { findSnapTarget } from '../../services/map/snappingService';
import { VIETNAM_ARCHIPELAGOS } from '../../services/map/vietnamArchipelagos';
import { triggerDownload } from '../../utils/download';
import {
  ensureMbtilesLayerHydrated,
  ensureMbtilesProtocolRegistered,
} from '../../services/parsers/mbtilesParser';
import { VN2000_PRESETS, wgs84ToVn2000 } from '../../services/crs/vn2000Service';
import type { GisFeature } from '../../types/gis';
import type { Geometry, Position } from 'geojson';
import {
  Check,
  Copy,
  Edit3,
  Layers,
  Maximize2,
  Plus,
  Ruler,
  Trash2,
  X,
} from 'lucide-react';

function dedupeConsecutiveCoords(pts: [number, number][]): [number, number][] {
  const out: [number, number][] = [];
  for (const p of pts) {
    const prev = out[out.length - 1];
    if (!prev || Math.abs(prev[0] - p[0]) > 1e-8 || Math.abs(prev[1] - p[1]) > 1e-8) {
      out.push(p);
    }
  }
  return out;
}

function isInputFocused(): boolean {
  const el = document.activeElement;
  if (!el) return false;
  const tag = el.tagName.toLowerCase();
  return tag === 'input' || tag === 'textarea' || tag === 'select' || (el as HTMLElement).isContentEditable;
}

function computeMetricScale(
  map: maplibregl.Map,
  maxWidth = 96
): { label: string; widthPx: number } | null {
  const container = map.getContainer();
  const cx = (container?.clientWidth || 800) / 2;
  const cy = (container?.clientHeight || 600) / 2;
  const left = map.unproject([cx - maxWidth / 2, cy]);
  const right = map.unproject([cx + maxWidth / 2, cy]);
  const maxMeters = left.distanceTo(right);
  if (!Number.isFinite(maxMeters) || maxMeters <= 0) return null;

  const pow10 = Math.pow(10, Math.floor(Math.log10(maxMeters)));
  const ratio = maxMeters / pow10;
  const step = ratio >= 10 ? 10 : ratio >= 5 ? 5 : ratio >= 3 ? 3 : ratio >= 2 ? 2 : 1;
  const distance = pow10 * step;
  const widthPx = Math.max(28, Math.round(maxWidth * (distance / maxMeters)));

  let label: string;
  if (distance >= 1000) {
    label = `${Math.round(distance / 1000)} km`;
  } else if (distance >= 1) {
    label = `${Math.round(distance)} m`;
  } else {
    label = `${Math.round(distance * 100)} cm`;
  }
  return { label, widthPx };
}

function getFeatureLabelAnchor(geom: Geometry | null | undefined): [number, number] | null {
  if (!geom) return null;
  try {
    switch (geom.type) {
      case 'Point':
        return [geom.coordinates[0], geom.coordinates[1]];
      case 'MultiPoint':
        return geom.coordinates[0] ? [geom.coordinates[0][0], geom.coordinates[0][1]] : null;
      case 'LineString': {
        const coords = geom.coordinates;
        if (coords.length === 0) return null;
        const mid = coords[Math.floor(coords.length / 2)];
        return [mid[0], mid[1]];
      }
      case 'MultiLineString': {
        const first = geom.coordinates[0];
        if (!first || first.length === 0) return null;
        const mid = first[Math.floor(first.length / 2)];
        return [mid[0], mid[1]];
      }
      case 'Polygon':
      case 'MultiPolygon': {
        const pt = turf.pointOnFeature({ type: 'Feature', geometry: geom, properties: {} } as any);
        return [pt.geometry.coordinates[0], pt.geometry.coordinates[1]];
      }
      default:
        return null;
    }
  } catch {
    return null;
  }
}

interface MapStatusBarProps {
  snapped: boolean;
  scaleBar: { label: string; widthPx: number };
}

const MapStatusBar: React.FC<MapStatusBarProps> = React.memo(({ snapped, scaleBar }) => {
  const cursorCoords = useGisStore((s) => s.cursorCoords);
  const activeVn2000PresetId = useGisStore((s) => s.activeVn2000PresetId);

  const activePreset = useMemo(
    () => VN2000_PRESETS.find((x) => x.id === activeVn2000PresetId) || VN2000_PRESETS[0],
    [activeVn2000PresetId]
  );

  const vn2000Readout =
    cursorCoords &&
    cursorCoords.lng >= 100 &&
    cursorCoords.lng <= 118.5 &&
    cursorCoords.lat >= 4 &&
    cursorCoords.lat <= 25.5
      ? wgs84ToVn2000(
          cursorCoords.lng,
          cursorCoords.lat,
          activePreset.centralMeridian,
          activePreset.zoneDegrees
        )
      : null;

  return (
    <div className="pointer-events-none select-none absolute bottom-0 right-0 z-10 inline-flex max-w-full items-center gap-2 bg-slate-950/90 backdrop-blur-md border-t border-l border-slate-700/80 px-2.5 h-[20px] text-[10.5px] leading-none text-slate-200 whitespace-nowrap overflow-hidden">
      <span className="shrink-0 font-semibold text-amber-300">WGS84</span>
      <span className="font-mono text-white">
        {cursorCoords ? (
          <>
            {Math.abs(cursorCoords.lat).toFixed(5)}°{cursorCoords.lat < 0 ? 'S' : 'N'}
            <span className="px-1 text-slate-400">·</span>
            {Math.abs(cursorCoords.lng).toFixed(5)}°{cursorCoords.lng < 0 ? 'W' : 'E'}
          </>
        ) : (
          'Tọa độ con trỏ'
        )}
      </span>
      {vn2000Readout && (
        <span className="hidden lg:inline-flex shrink-0 items-center gap-1.5 border-l border-white/20 pl-2">
          <span className="font-semibold text-sky-300">
            VN-2000 <span className="font-normal text-slate-300">{activePreset.meridianDms}</span>
          </span>
          <span className="font-mono text-white">
            X(B) {vn2000Readout[1].toFixed(0)} <span className="text-slate-400">·</span> Y(Đ){' '}
            {vn2000Readout[0].toFixed(0)}
          </span>
        </span>
      )}
      {snapped && (
        <span className="shrink-0 border-l border-white/20 pl-2 font-semibold text-emerald-300">
          Bắt dính
        </span>
      )}
      <span className="inline-flex shrink-0 items-center gap-1.5 border-l border-white/20 pl-2">
        <span className="font-bold text-white">{scaleBar.label}</span>
        <span
          style={{ width: `${scaleBar.widthPx}px` }}
          className="inline-block h-[6px] border-b-[1.5px] border-l-[1.5px] border-r-[1.5px] border-white"
        />
      </span>
    </div>
  );
});

export const MapViewport: React.FC = () => {
  const wrapperRef = useRef<HTMLDivElement | null>(null);
  const mapContainerRef = useRef<HTMLDivElement | null>(null);
  const labelCanvasRef = useRef<HTMLCanvasElement | null>(null);
  const mapRef = useRef<maplibregl.Map | null>(null);
  const vertexMarkersRef = useRef<maplibregl.Marker[]>([]);
  const searchMarkerRef = useRef<maplibregl.Marker | null>(null);
  const syncedSourceStateRef = useRef<
    Map<string, { data: unknown; searchQuery: string; filters: unknown }>
  >(new Map());
  const [mapReady, setMapReady] = useState(false);
  const [vertexRebuildKey, setVertexRebuildKey] = useState(0);

  const layers = useGisStore((s) => s.layers);
  const activeLayerId = useGisStore((s) => s.activeLayerId);
  const selectedFeatureId = useGisStore((s) => s.selectedFeatureId);
  const basemap = useGisStore((s) => s.basemap);
  const activeTool = useGisStore((s) => s.activeTool);
  const snappingEnabled = useGisStore((s) => s.snappingEnabled);
  const isRubberBandTool =
    activeTool === 'draw_line' ||
    activeTool === 'draw_polygon' ||
    activeTool === 'measure_distance' ||
    activeTool === 'measure_area';
  const draftCursorCoords = useGisStore((s) => (isRubberBandTool ? s.cursorCoords : null));
  const searchPin = useGisStore((s) => s.searchPin);
  const zoomToLayerTrigger = useGisStore((s) => s.zoomToLayerTrigger);
  const zoomAllLayersTrigger = useGisStore((s) => s.zoomAllLayersTrigger);
  const flyToFeatureTrigger = useGisStore((s) => s.flyToFeatureTrigger);
  const flyToCoordsTrigger = useGisStore((s) => s.flyToCoordsTrigger);
  const captureScreenshotTrigger = useGisStore((s) => s.captureScreenshotTrigger);

  const setSelectedFeature = useGisStore((s) => s.setSelectedFeature);
  const setCursorCoords = useGisStore((s) => s.setCursorCoords);
  const setSearchPin = useGisStore((s) => s.setSearchPin);
  const deleteFeature = useGisStore((s) => s.deleteFeature);
  const addFeatureToLayer = useGisStore((s) => s.addFeatureToLayer);
  const updateFeatureGeometry = useGisStore((s) => s.updateFeatureGeometry);
  const updateFeatureProperty = useGisStore((s) => s.updateFeatureProperty);
  const createNewDrawingLayer = useGisStore((s) => s.createNewDrawingLayer);
  const setActiveTool = useGisStore((s) => s.setActiveTool);
  const recordHistory = useGisStore((s) => s.recordHistory);
  const undo = useGisStore((s) => s.undo);
  const redo = useGisStore((s) => s.redo);
  const showToast = useGisStore((s) => s.showToast);

  const [draftCoords, setDraftCoords] = useState<[number, number][]>([]);
  const draftCoordsRef = useRef<[number, number][]>([]);
  draftCoordsRef.current = draftCoords;

  const [snappedCoord, setSnappedCoord] = useState<[number, number] | null>(null);
  const snappedCoordRef = useRef<[number, number] | null>(null);
  snappedCoordRef.current = snappedCoord;

  // Live-synced Popup Open flag (feature data is read live from Zustand store)
  const [isPopupOpen, setIsPopupOpen] = useState(false);
  const [editingPopupField, setEditingPopupField] = useState<{
    field: string;
    value: string;
  } | null>(null);
  const [addingPopupProp, setAddingPopupProp] = useState(false);
  const [newPropKey, setNewPropKey] = useState('');
  const [newPropVal, setNewPropVal] = useState('');
  const [locatingGps, setLocatingGps] = useState(false);
  const [scaleBar, setScaleBar] = useState<{ label: string; widthPx: number }>({
    label: '1 km',
    widthPx: 68,
  });

  const popupTarget = useMemo(() => {
    if (!isPopupOpen || !activeLayerId || !selectedFeatureId) return null;
    const layer = layers.find((l) => l.id === activeLayerId);
    if (!layer) return null;
    const feature = layer.data.features.find((f) => f.id === selectedFeatureId);
    if (!feature) return null;
    return { layer, feature };
  }, [isPopupOpen, activeLayerId, selectedFeatureId, layers]);

  const ensureTargetLayerId = useCallback((): string => {
    const st = useGisStore.getState();
    if (st.activeLayerId && st.layers.some((l) => l.id === st.activeLayerId)) {
      return st.activeLayerId;
    }
    if (st.layers.length > 0) {
      return st.layers[0].id;
    }
    const created = createNewDrawingLayer('Lớp Bản Vẽ Mới');
    return created.id;
  }, [createNewDrawingLayer]);

  const finishDraft = useCallback(() => {
    const tool = useGisStore.getState().activeTool;
    const pts = dedupeConsecutiveCoords(draftCoordsRef.current);

    if (tool === 'draw_line' && pts.length >= 2) {
      const targetLayerId = ensureTargetLayerId();
      const geom: Geometry = {
        type: 'LineString',
        coordinates: pts,
      };
      const lenMeters = Number(
        (
          turf.length({ type: 'Feature', geometry: geom, properties: {} }, { units: 'kilometers' }) *
          1000
        ).toFixed(1)
      );
      addFeatureToLayer(targetLayerId, geom, {
        TenDoiTuong: `Tuyến mới #${Date.now().toString().slice(-4)}`,
        ChieuDai_m: lenMeters,
      });
      setDraftCoords([]);
      setActiveTool('select');
      setIsPopupOpen(true);
    } else if (tool === 'draw_polygon' && pts.length >= 3) {
      const targetLayerId = ensureTargetLayerId();
      const ring = [...pts, pts[0]];
      const geom: Geometry = {
        type: 'Polygon',
        coordinates: [ring],
      };
      const featObj = { type: 'Feature' as const, geometry: geom, properties: {} };
      const areaSqm = Number(turf.area(featObj).toFixed(1));
      const perimM = Number(
        (turf.length(turf.polygonToLine(featObj as any) as any, { units: 'kilometers' }) * 1000).toFixed(1)
      );
      addFeatureToLayer(targetLayerId, geom, {
        TenDoiTuong: `Vùng mới #${Date.now().toString().slice(-4)}`,
        DienTich_m2: areaSqm,
        ChuVi_m: perimM,
      });
      setDraftCoords([]);
      setActiveTool('select');
      setIsPopupOpen(true);
    } else if (tool === 'measure_distance' || tool === 'measure_area') {
      setDraftCoords([]);
    }
  }, [addFeatureToLayer, ensureTargetLayerId, setActiveTool]);

  const undoLastDraftPoint = useCallback(() => {
    setDraftCoords((prev) => (prev.length > 0 ? prev.slice(0, -1) : prev));
  }, []);

  const cancelDraft = useCallback(() => {
    setDraftCoords([]);
  }, []);

  // Keyboard shortcuts: Enter, Escape, Backspace (undo vertex), Ctrl+Z / Ctrl+Y (Undo/Redo)
  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if (isInputFocused()) return;

      if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 'z') {
        e.preventDefault();
        if (e.shiftKey) {
          redo();
        } else {
          undo();
        }
        setVertexRebuildKey((k) => k + 1);
        return;
      }

      if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 'y') {
        e.preventDefault();
        redo();
        setVertexRebuildKey((k) => k + 1);
        return;
      }

      if (e.key === 'Backspace' && draftCoordsRef.current.length > 0) {
        e.preventDefault();
        undoLastDraftPoint();
      } else if (e.key === 'Enter' && draftCoordsRef.current.length >= 2) {
        e.preventDefault();
        finishDraft();
      } else if (e.key === 'Escape') {
        cancelDraft();
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [finishDraft, cancelDraft, undoLastDraftPoint, undo, redo]);

  // Draw crisp 2D Vietnamese labels with collision avoidance
  const renderMapLabels = useCallback(() => {
    const map = mapRef.current;
    const canvas = labelCanvasRef.current;
    if (!map || !canvas) return;

    const rect = canvas.getBoundingClientRect();
    const dpr = window.devicePixelRatio || 1;
    const targetW = Math.round(rect.width * dpr);
    const targetH = Math.round(rect.height * dpr);

    if (canvas.width !== targetW || canvas.height !== targetH) {
      canvas.width = targetW;
      canvas.height = targetH;
    }

    const ctx = canvas.getContext('2d');
    if (!ctx) return;
    ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    ctx.clearRect(0, 0, rect.width, rect.height);

    const bounds = map.getBounds();
    const minLng = bounds.getWest();
    const maxLng = bounds.getEast();
    const minLat = bounds.getSouth();
    const maxLat = bounds.getNorth();

    const placedBoxes: { x1: number; y1: number; x2: number; y2: number }[] = [];

    // 1. Luôn hiển thị nhãn chủ quyền Quần đảo Hoàng Sa & Trường Sa (Việt Nam) chuẩn gis.vn
    const currentZoom = map.getZoom();
    if (currentZoom >= 3) {
      const esriLikeZoom = currentZoom + 1;
      const qdSizePx =
        esriLikeZoom <= 14
          ? Math.round(Math.max(((esriLikeZoom / 7) * 6 * 14) / 15, 10) * 2) / 2
          : 12;
      const qdFontSize = Math.min(14, Math.max(12, qdSizePx));
      const qdLineHeight = qdFontSize + 3;

      ctx.save();
      ctx.font = `bold ${qdFontSize}px Arial, "Segoe UI", sans-serif`;
      ctx.textAlign = 'center';
      ctx.textBaseline = 'middle';
      ctx.lineJoin = 'round';
      ctx.miterLimit = 2;

      for (const qd of VIETNAM_ARCHIPELAGOS) {
        if (
          qd.lng < minLng - 1.5 ||
          qd.lng > maxLng + 1.5 ||
          qd.lat < minLat - 1.5 ||
          qd.lat > maxLat + 1.5
        ) {
          continue;
        }
        const pt = map.project([qd.lng, qd.lat]);
        const yCenter = pt.y - 10; // đồng bộ yoffset '-10px' từ dxf_core_map.js của gis.vn
        const line1Y = yCenter - qdLineHeight / 2;
        const line2Y = yCenter + qdLineHeight / 2;
        const maxW = Math.max(
          ctx.measureText(qd.name).width,
          ctx.measureText(qd.countrySuffix).width
        );

        const qdBox = {
          x1: pt.x - maxW / 2 - 4,
          y1: yCenter - qdLineHeight - 2,
          x2: pt.x + maxW / 2 + 4,
          y2: yCenter + qdLineHeight + 2,
        };
        if (qdBox.x2 < 0 || qdBox.x1 > rect.width || qdBox.y2 < 0 || qdBox.y1 > rect.height) {
          continue;
        }
        placedBoxes.push(qdBox);

        // Viền đen halo 1.5px + chữ trắng đậm đồng bộ 100% với gis.vn
        ctx.strokeStyle = '#000000';
        ctx.lineWidth = 3;
        ctx.strokeText(qd.name, pt.x, line1Y);
        ctx.strokeText(qd.countrySuffix, pt.x, line2Y);

        ctx.fillStyle = '#ffffff';
        ctx.fillText(qd.name, pt.x, line1Y);
        ctx.fillText(qd.countrySuffix, pt.x, line2Y);
      }
      ctx.restore();
    }

    // 2. Hiển thị nhãn thuộc tính của các lớp dữ liệu người dùng đang bật
    const currentLayers = useGisStore.getState().layers;
    const labeledLayers = currentLayers.filter((l) => l.visible && l.labelField);
    if (labeledLayers.length === 0) return;

    ctx.font = '600 12.5px Inter, "Segoe UI", system-ui, sans-serif';
    ctx.textAlign = 'center';
    ctx.textBaseline = 'bottom';
    ctx.lineJoin = 'round';
    ctx.miterLimit = 2;

    for (const layer of labeledLayers) {
      const fld = layer.labelField!;
      const visibleFeats = filterLayerFeatures(layer);

      for (const feat of visibleFeats) {
        const rawText = feat.properties?.[fld];
        if (rawText === null || rawText === undefined || rawText === '') continue;
        const text = String(rawText).trim();
        if (!text) continue;

        const anchor = getFeatureLabelAnchor(feat.geometry);
        if (!anchor) continue;
        const [lng, lat] = anchor;
        if (lng < minLng || lng > maxLng || lat < minLat || lat > maxLat) continue;

        const pt = map.project([lng, lat]);
        const displayStr = text.length > 36 ? text.slice(0, 34) + '…' : text;
        const textWidth = ctx.measureText(displayStr).width;
        const yOffset = feat.geometry?.type === 'Point' ? -9 : 0;

        const box = {
          x1: pt.x - textWidth / 2 - 4,
          y1: pt.y + yOffset - 16,
          x2: pt.x + textWidth / 2 + 4,
          y2: pt.y + yOffset + 2,
        };

        if (box.x2 < 0 || box.x1 > rect.width || box.y2 < 0 || box.y1 > rect.height) continue;

        const collides = placedBoxes.some(
          (b) => !(box.x2 < b.x1 || box.x1 > b.x2 || box.y2 < b.y1 || box.y1 > b.y2)
        );
        if (collides) continue;

        placedBoxes.push(box);

        ctx.strokeStyle = 'rgba(15, 23, 42, 0.92)';
        ctx.lineWidth = 3.5;
        ctx.strokeText(displayStr, pt.x, pt.y + yOffset);

        ctx.fillStyle = '#ffffff';
        ctx.fillText(displayStr, pt.x, pt.y + yOffset);
      }
    }
  }, []);

  // Initialize MapLibre GL map
  useEffect(() => {
    if (!mapContainerRef.current || mapRef.current) return;

    const bm = BASEMAP_CONFIGS[basemap] || BASEMAP_CONFIGS['google-hybrid'];
    const initialSources: Record<string, any> = {
      basemap_source: {
        type: 'raster',
        tiles: bm.tiles,
        tileSize: 256,
        attribution: bm.attribution,
        maxzoom: bm.maxzoom,
      },
    };
    const initialLayers: any[] = [
      {
        id: 'basemap_layer',
        type: 'raster',
        source: 'basemap_source',
      },
    ];

    if (bm.referenceTiles && bm.referenceTiles.length > 0) {
      initialSources.basemap_ref_source = {
        type: 'raster',
        tiles: bm.referenceTiles,
        tileSize: 256,
        attribution: bm.attribution,
        maxzoom: bm.maxzoom,
      };
      initialLayers.push({
        id: 'basemap_ref_layer',
        type: 'raster',
        source: 'basemap_ref_source',
      });
    }

    const map = new maplibregl.Map({
      container: mapContainerRef.current,
      style: {
        version: 8,
        sources: initialSources,
        layers: initialLayers,
      },
      center: [108.222, 16.068], // Đà Nẵng, Việt Nam
      zoom: 13.5,
      attributionControl: false,
      doubleClickZoom: false,
      preserveDrawingBuffer: true,
    });

    const syncScaleBar = () => {
      const next = computeMetricScale(map);
      if (!next) return;
      setScaleBar((prev) =>
        prev.label === next.label && prev.widthPx === next.widthPx ? prev : next
      );
    };

    syncScaleBar();

    map.on('load', () => {
      // Draft drawing / measurement preview source & layers
      map.addSource('draft_source', {
        type: 'geojson',
        data: { type: 'FeatureCollection', features: [] },
      });

      map.addLayer({
        id: 'draft_fill',
        type: 'fill',
        source: 'draft_source',
        filter: ['==', ['geometry-type'], 'Polygon'],
        paint: {
          'fill-color': '#facc15',
          'fill-opacity': 0.25,
        },
      });

      map.addLayer({
        id: 'draft_line',
        type: 'line',
        source: 'draft_source',
        filter: ['in', ['geometry-type'], ['literal', ['LineString', 'Polygon']]],
        paint: {
          'line-color': '#facc15',
          'line-width': 3,
          'line-dasharray': [2, 2],
        },
      });

      map.addLayer({
        id: 'draft_points',
        type: 'circle',
        source: 'draft_source',
        filter: ['==', ['geometry-type'], 'Point'],
        paint: {
          'circle-radius': 5.5,
          'circle-color': '#facc15',
          'circle-stroke-width': 2,
          'circle-stroke-color': '#0f172a',
        },
      });

      // Snapping indicator ring source & layer
      map.addSource('snap_source', {
        type: 'geojson',
        data: { type: 'FeatureCollection', features: [] },
      });

      map.addLayer({
        id: 'snap_indicator_outer',
        type: 'circle',
        source: 'snap_source',
        paint: {
          'circle-radius': 9,
          'circle-color': 'rgba(6, 182, 212, 0.22)',
          'circle-stroke-width': 2,
          'circle-stroke-color': '#22d3ee',
        },
      });

      map.addLayer({
        id: 'snap_indicator_inner',
        type: 'circle',
        source: 'snap_source',
        paint: {
          'circle-radius': 3,
          'circle-color': '#22d3ee',
        },
      });

      setMapReady(true);
      renderMapLabels();
      syncScaleBar();
    });

    map.on('move', renderMapLabels);
    map.on('zoom', renderMapLabels);
    map.on('resize', renderMapLabels);
    map.on('move', syncScaleBar);
    map.on('zoom', syncScaleBar);
    map.on('resize', syncScaleBar);

    map.on('mousemove', (e) => {
      const rawLng = Number(e.lngLat.lng.toFixed(6));
      const rawLat = Number(e.lngLat.lat.toFixed(6));
      const state = useGisStore.getState();
      const tool = state.activeTool;

      const isDrawingOrMeasuring =
        tool === 'draw_point' ||
        tool === 'draw_line' ||
        tool === 'draw_polygon' ||
        tool === 'measure_distance' ||
        tool === 'measure_area';

      if (state.snappingEnabled && isDrawingOrMeasuring) {
        const snap = findSnapTarget(map, [rawLng, rawLat], state.layers, {
          extraDraftCoords: draftCoordsRef.current,
        });
        if (snap.snapped) {
          setSnappedCoord(snap.coord);
          setCursorCoords({ lng: snap.coord[0], lat: snap.coord[1] });
          return;
        }
      }

      if (snappedCoordRef.current) {
        setSnappedCoord(null);
      }
      setCursorCoords({ lng: rawLng, lat: rawLat });
    });

    // Double-click finishes active multi-point drawing / measurement
    map.on('dblclick', (e) => {
      const tool = useGisStore.getState().activeTool;
      if (
        tool === 'draw_line' ||
        tool === 'draw_polygon' ||
        tool === 'measure_distance' ||
        tool === 'measure_area'
      ) {
        e.preventDefault();
        finishDraft();
      }
    });

    // Click handler for Selection and Drawing/Measurement tools
    map.on('click', (e) => {
      const state = useGisStore.getState();
      const tool = state.activeTool;
      const rawCoord: [number, number] = [
        Number(e.lngLat.lng.toFixed(6)),
        Number(e.lngLat.lat.toFixed(6)),
      ];
      const effectiveCoord = snappedCoordRef.current || rawCoord;

      if (tool === 'draw_point') {
        const targetLayerId = ensureTargetLayerId();
        const geom: Geometry = {
          type: 'Point',
          coordinates: effectiveCoord,
        };
        addFeatureToLayer(targetLayerId, geom, {
          TenDoiTuong: `Điểm mới #${Date.now().toString().slice(-4)}`,
          KinhDo: effectiveCoord[0],
          ViDo: effectiveCoord[1],
        });
        setIsPopupOpen(true);
        return;
      }

      if (
        tool === 'draw_line' ||
        tool === 'draw_polygon' ||
        tool === 'measure_distance' ||
        tool === 'measure_area'
      ) {
        setDraftCoords((prev) => [...prev, effectiveCoord]);
        return;
      }

      // Select or Edit Vertices mode: pick feature under cursor
      const currentLayers = state.layers;
      const queryLayerIds: string[] = [];

      for (const l of currentLayers) {
        if (!l.visible) continue;
        const fillId = `gis_fill_${l.id}`;
        const lineId = `gis_line_${l.id}`;
        const pointId = `gis_point_${l.id}`;
        if (map.getLayer(pointId)) queryLayerIds.push(pointId);
        if (map.getLayer(lineId)) queryLayerIds.push(lineId);
        if (map.getLayer(fillId)) queryLayerIds.push(fillId);
      }

      if (queryLayerIds.length === 0) {
        setSelectedFeature(null, null);
        setIsPopupOpen(false);
        return;
      }

      const bbox: [maplibregl.PointLike, maplibregl.PointLike] = [
        [e.point.x - 6, e.point.y - 6],
        [e.point.x + 6, e.point.y + 6],
      ];

      const hits = map.queryRenderedFeatures(bbox, { layers: queryLayerIds });
      if (hits.length > 0) {
        const topHit = hits[0];
        const hitLayerId = topHit.layer.id.replace(/^gis_(fill|line|point)_/, '');
        const featId = String(topHit.properties?.__geogis_id || '');
        const matchedLayer = currentLayers.find((l) => l.id === hitLayerId);
        const matchedFeat = matchedLayer?.data.features.find((f) => f.id === featId);

        if (matchedLayer && matchedFeat) {
          setSelectedFeature(matchedLayer.id, matchedFeat.id, false);
          setEditingPopupField(null);
          setAddingPopupProp(false);
          if (tool === 'select') {
            setIsPopupOpen(true);
          }
          return;
        }
      }

      if (tool === 'select') {
        setSelectedFeature(null, null);
        setIsPopupOpen(false);
      }
    });

    // ResizeObserver for smooth Sidebar collapse & AttributeTable drag-resize
    const ro = new ResizeObserver(() => {
      map.resize();
      renderMapLabels();
      syncScaleBar();
    });
    if (wrapperRef.current) {
      ro.observe(wrapperRef.current);
    }

    mapRef.current = map;

    return () => {
      ro.disconnect();
      map.remove();
      mapRef.current = null;
    };
  }, []);

  // Re-render 2D labels whenever layers or filters change
  useEffect(() => {
    if (mapReady) {
      renderMapLabels();
    }
  }, [layers, mapReady, renderMapLabels]);

  // Sync snapping indicator circle on MapLibre
  useEffect(() => {
    const map = mapRef.current;
    if (!map || !mapReady) return;
    const src = map.getSource('snap_source') as maplibregl.GeoJSONSource | undefined;
    if (!src) return;

    if (snappedCoord) {
      src.setData({
        type: 'FeatureCollection',
        features: [
          {
            type: 'Feature',
            geometry: { type: 'Point', coordinates: snappedCoord },
            properties: {},
          },
        ],
      });
    } else {
      src.setData({ type: 'FeatureCollection', features: [] });
    }
  }, [snappedCoord, mapReady]);

  // Update cursor style based on active tool & dismiss feature inspector when entering multi-point/edit tools
  useEffect(() => {
    if (activeTool !== 'select' && activeTool !== 'draw_point') {
      setIsPopupOpen(false);
    }
    const map = mapRef.current;
    if (!map) return;
    const canvas = map.getCanvas();
    if (activeTool === 'select') {
      canvas.style.cursor = '';
    } else {
      canvas.style.cursor = 'crosshair';
      setSnappedCoord(null);
    }
  }, [activeTool]);

  // Update draft preview GeoJSON source when drawing or measuring
  useEffect(() => {
    const map = mapRef.current;
    if (!map || !mapReady) return;
    const src = map.getSource('draft_source') as maplibregl.GeoJSONSource | undefined;
    if (!src) return;

    const features: any[] = [];
    const pts = draftCursorCoords
      ? [...draftCoords, [draftCursorCoords.lng, draftCursorCoords.lat] as [number, number]]
      : draftCoords;

    for (const c of draftCoords) {
      features.push({
        type: 'Feature',
        geometry: { type: 'Point', coordinates: c },
        properties: {},
      });
    }

    if (
      (activeTool === 'draw_line' || activeTool === 'measure_distance') &&
      pts.length >= 2
    ) {
      features.push({
        type: 'Feature',
        geometry: { type: 'LineString', coordinates: pts },
        properties: {},
      });
    } else if (
      (activeTool === 'draw_polygon' || activeTool === 'measure_area') &&
      pts.length >= 3
    ) {
      features.push({
        type: 'Feature',
        geometry: { type: 'Polygon', coordinates: [[...pts, pts[0]]] },
        properties: {},
      });
    } else if (pts.length === 2) {
      features.push({
        type: 'Feature',
        geometry: { type: 'LineString', coordinates: pts },
        properties: {},
      });
    }

    src.setData({
      type: 'FeatureCollection',
      features,
    });
  }, [draftCoords, draftCursorCoords, activeTool, mapReady]);

  // Compute live measurement string for DrawToolbar
  const liveMeasurement = useMemo(() => {
    const pts = draftCursorCoords
      ? [...draftCoords, [draftCursorCoords.lng, draftCursorCoords.lat] as [number, number]]
      : draftCoords;
    try {
      if (
        (activeTool === 'draw_line' || activeTool === 'measure_distance') &&
        pts.length >= 2
      ) {
        const lenKm = turf.length(
          { type: 'Feature', geometry: { type: 'LineString', coordinates: pts }, properties: {} },
          { units: 'kilometers' }
        );
        return lenKm < 1
          ? `Chiều dài: ${(lenKm * 1000).toFixed(1)} m`
          : `Chiều dài: ${lenKm.toFixed(3)} km`;
      }
      if (
        (activeTool === 'draw_polygon' || activeTool === 'measure_area') &&
        pts.length >= 3
      ) {
        const poly = {
          type: 'Feature' as const,
          geometry: { type: 'Polygon' as const, coordinates: [[...pts, pts[0]]] },
          properties: {},
        };
        const areaSqm = turf.area(poly);
        const perimKm = turf.length(turf.polygonToLine(poly as any) as any, {
          units: 'kilometers',
        });
        const perimStr =
          perimKm < 1 ? `${(perimKm * 1000).toFixed(1)} m` : `${perimKm.toFixed(2)} km`;
        return areaSqm >= 10000
          ? `Diện tích: ${(areaSqm / 10000).toFixed(2)} ha • Chu vi: ${perimStr}`
          : `Diện tích: ${areaSqm.toFixed(1)} m² • Chu vi: ${perimStr}`;
      }
    } catch {
      return null;
    }
    return null;
  }, [draftCoords, draftCursorCoords, activeTool]);

  // Pro Vertex Editing: Primary Vertices (drag to move, right-click to delete) + Midpoints (click/drag to insert)
  useEffect(() => {
    vertexMarkersRef.current.forEach((m) => m.remove());
    vertexMarkersRef.current = [];

    const map = mapRef.current;
    if (!map || !mapReady || activeTool !== 'edit_vertices' || !activeLayerId || !selectedFeatureId) {
      return;
    }

    const layer = useGisStore.getState().layers.find((l) => l.id === activeLayerId);
    const feat = layer?.data.features.find((f) => f.id === selectedFeatureId);
    if (!layer || !feat || !feat.geometry) return;

    const createPrimaryHandleEl = (canDelete: boolean) => {
      const el = document.createElement('div');
      el.className =
        'w-3.5 h-3.5 rounded-full bg-amber-400 border-2 border-slate-950 shadow-md cursor-move hover:scale-125 transition-transform';
      el.title = canDelete
        ? 'Kéo để di chuyển đỉnh • Click chuột phải để xóa đỉnh này'
        : 'Kéo để di chuyển đỉnh';
      return el;
    };

    const createMidpointHandleEl = () => {
      const el = document.createElement('div');
      el.className =
        'w-2.5 h-2.5 rounded-full bg-white/90 hover:bg-sky-400 border border-gis-950 shadow cursor-pointer hover:scale-125 transition-transform';
      el.title = 'Click vào chấm này để chèn thêm đỉnh mới';
      return el;
    };

    const resolveSnappedLngLat = (lngLat: maplibregl.LngLat): [number, number] => {
      const raw: [number, number] = [
        Number(lngLat.lng.toFixed(6)),
        Number(lngLat.lat.toFixed(6)),
      ];
      const st = useGisStore.getState();
      if (st.snappingEnabled) {
        const snap = findSnapTarget(map, raw, st.layers, { excludeFeatureId: feat.id });
        setSnappedCoord(snap.snapped ? snap.coord : null);
        if (snap.snapped) return snap.coord;
      }
      return raw;
    };

    const geom = structuredClone(feat.geometry);

    const mountChainHandles = (
      chain: Position[],
      isClosedRing: boolean,
      applyUpdatedChain: (nextChain: Position[], skipHistory: boolean) => void
    ) => {
      const uniqueCount = isClosedRing && chain.length > 1 ? chain.length - 1 : chain.length;
      const minRequired = isClosedRing ? 3 : 2;
      const canDelete = uniqueCount > minRequired;

      for (let idx = 0; idx < uniqueCount; idx++) {
        const coord = chain[idx];
        const el = createPrimaryHandleEl(canDelete);
        const marker = new maplibregl.Marker({ element: el, draggable: true })
          .setLngLat([coord[0], coord[1]])
          .addTo(map);

        marker.on('dragstart', () => {
          recordHistory();
        });

        marker.on('drag', () => {
          const snapped = resolveSnappedLngLat(marker.getLngLat());
          if (snapped[0] !== marker.getLngLat().lng || snapped[1] !== marker.getLngLat().lat) {
            marker.setLngLat(snapped);
          }
          const next = chain.map((c) => [...c]);
          next[idx] = snapped;
          if (isClosedRing && idx === 0 && next.length > 1) {
            next[next.length - 1] = snapped;
          }
          chain = next;
          applyUpdatedChain(next, true);
        });

        marker.on('dragend', () => {
          setSnappedCoord(null);
          setVertexRebuildKey((k) => k + 1);
        });

        if (canDelete) {
          el.addEventListener('contextmenu', (ev) => {
            ev.preventDefault();
            ev.stopPropagation();
            const next = chain.slice(0, uniqueCount).filter((_, i) => i !== idx);
            if (isClosedRing && next.length >= 3) {
              next.push([...next[0]]);
            }
            applyUpdatedChain(next, false);
            setVertexRebuildKey((k) => k + 1);
          });
        }

        vertexMarkersRef.current.push(marker);

        // Midpoint insertion handle between idx and nextIdx
        const hasNextSegment = isClosedRing ? uniqueCount >= 3 : idx + 1 < uniqueCount;
        if (hasNextSegment) {
          const nextPt = chain[(idx + 1) % uniqueCount];
          const midCoord: [number, number] = [
            Number(((coord[0] + nextPt[0]) / 2).toFixed(6)),
            Number(((coord[1] + nextPt[1]) / 2).toFixed(6)),
          ];
          const midEl = createMidpointHandleEl();
          const midMarker = new maplibregl.Marker({ element: midEl, draggable: false })
            .setLngLat(midCoord)
            .addTo(map);

          midEl.addEventListener('click', (ev) => {
            ev.preventDefault();
            ev.stopPropagation();
            const basePts = chain.slice(0, uniqueCount).map((c) => [...c]);
            basePts.splice(idx + 1, 0, midCoord);
            if (isClosedRing && basePts.length >= 3) {
              basePts.push([...basePts[0]]);
            }
            applyUpdatedChain(basePts, false);
            setVertexRebuildKey((k) => k + 1);
          });

          vertexMarkersRef.current.push(midMarker);
        }
      }
    };

    if (geom.type === 'Point') {
      const el = createPrimaryHandleEl(false);
      const marker = new maplibregl.Marker({ element: el, draggable: true })
        .setLngLat([geom.coordinates[0], geom.coordinates[1]])
        .addTo(map);

      marker.on('dragstart', () => recordHistory());
      marker.on('drag', () => {
        const pt = resolveSnappedLngLat(marker.getLngLat());
        updateFeatureGeometry(
          layer.id,
          feat.id,
          { type: 'Point', coordinates: pt },
          { skipHistory: true }
        );
      });
      marker.on('dragend', () => setSnappedCoord(null));
      vertexMarkersRef.current.push(marker);
    } else if (geom.type === 'MultiPoint') {
      geom.coordinates.forEach((coord, pIdx) => {
        const canDel = geom.coordinates.length > 1;
        const el = createPrimaryHandleEl(canDel);
        const marker = new maplibregl.Marker({ element: el, draggable: true })
          .setLngLat([coord[0], coord[1]])
          .addTo(map);

        marker.on('dragstart', () => recordHistory());
        marker.on('drag', () => {
          const curFeat = useGisStore
            .getState()
            .layers.find((l) => l.id === layer.id)
            ?.data.features.find((f) => f.id === feat.id);
          if (!curFeat || curFeat.geometry.type !== 'MultiPoint') return;
          const nextPts = curFeat.geometry.coordinates.map((c) => [...c]);
          nextPts[pIdx] = resolveSnappedLngLat(marker.getLngLat());
          updateFeatureGeometry(
            layer.id,
            feat.id,
            { type: 'MultiPoint', coordinates: nextPts },
            { skipHistory: true }
          );
        });
        marker.on('dragend', () => setSnappedCoord(null));

        if (canDel) {
          el.addEventListener('contextmenu', (ev) => {
            ev.preventDefault();
            ev.stopPropagation();
            const nextPts = geom.coordinates.filter((_, i) => i !== pIdx);
            updateFeatureGeometry(layer.id, feat.id, {
              type: 'MultiPoint',
              coordinates: nextPts,
            });
            setVertexRebuildKey((k) => k + 1);
          });
        }
        vertexMarkersRef.current.push(marker);
      });
    } else if (geom.type === 'LineString') {
      mountChainHandles(geom.coordinates, false, (nextChain, skipHistory) => {
        updateFeatureGeometry(
          layer.id,
          feat.id,
          { type: 'LineString', coordinates: nextChain },
          { skipHistory }
        );
      });
    } else if (geom.type === 'MultiLineString') {
      geom.coordinates.forEach((lineCoords, lIdx) => {
        mountChainHandles(lineCoords, false, (nextChain, skipHistory) => {
          const curFeat = useGisStore
            .getState()
            .layers.find((l) => l.id === layer.id)
            ?.data.features.find((f) => f.id === feat.id);
          if (!curFeat || curFeat.geometry.type !== 'MultiLineString') return;
          const nextLines = curFeat.geometry.coordinates.map((l) => l.map((c) => [...c]));
          nextLines[lIdx] = nextChain;
          updateFeatureGeometry(
            layer.id,
            feat.id,
            { type: 'MultiLineString', coordinates: nextLines },
            { skipHistory }
          );
        });
      });
    } else if (geom.type === 'Polygon') {
      geom.coordinates.forEach((ringCoords, rIdx) => {
        mountChainHandles(ringCoords, true, (nextRing, skipHistory) => {
          const curFeat = useGisStore
            .getState()
            .layers.find((l) => l.id === layer.id)
            ?.data.features.find((f) => f.id === feat.id);
          if (!curFeat || curFeat.geometry.type !== 'Polygon') return;
          const nextRings = curFeat.geometry.coordinates.map((r) => r.map((c) => [...c]));
          nextRings[rIdx] = nextRing;
          updateFeatureGeometry(
            layer.id,
            feat.id,
            { type: 'Polygon', coordinates: nextRings },
            { skipHistory }
          );
        });
      });
    } else if (geom.type === 'MultiPolygon') {
      geom.coordinates.forEach((polyRings, pIdx) => {
        polyRings.forEach((ringCoords, rIdx) => {
          mountChainHandles(ringCoords, true, (nextRing, skipHistory) => {
            const curFeat = useGisStore
              .getState()
              .layers.find((l) => l.id === layer.id)
              ?.data.features.find((f) => f.id === feat.id);
            if (!curFeat || curFeat.geometry.type !== 'MultiPolygon') return;
            const nextPolys = curFeat.geometry.coordinates.map((p) =>
              p.map((r) => r.map((c) => [...c]))
            );
            nextPolys[pIdx][rIdx] = nextRing;
            updateFeatureGeometry(
              layer.id,
              feat.id,
              { type: 'MultiPolygon', coordinates: nextPolys },
              { skipHistory }
            );
          });
        });
      });
    }

    return () => {
      vertexMarkersRef.current.forEach((m) => m.remove());
      vertexMarkersRef.current = [];
    };
  }, [activeTool, activeLayerId, selectedFeatureId, mapReady, vertexRebuildKey, recordHistory, updateFeatureGeometry]);

  // Update Basemap tiles when basemap changes
  useEffect(() => {
    const map = mapRef.current;
    if (!map || !mapReady) return;

    const bm = BASEMAP_CONFIGS[basemap] || BASEMAP_CONFIGS['google-hybrid'];

    if (map.getLayer('basemap_ref_layer')) {
      map.removeLayer('basemap_ref_layer');
    }
    if (map.getSource('basemap_ref_source')) {
      map.removeSource('basemap_ref_source');
    }
    if (map.getLayer('basemap_layer')) {
      map.removeLayer('basemap_layer');
    }
    if (map.getSource('basemap_source')) {
      map.removeSource('basemap_source');
    }

    map.addSource('basemap_source', {
      type: 'raster',
      tiles: bm.tiles,
      tileSize: 256,
      attribution: bm.attribution,
      maxzoom: bm.maxzoom,
    });

    const firstOverlayLayer = map
      .getStyle()
      .layers?.find((l) => l.id.startsWith('gis_') || l.id.startsWith('draft_'))?.id;

    map.addLayer(
      {
        id: 'basemap_layer',
        type: 'raster',
        source: 'basemap_source',
      },
      firstOverlayLayer
    );

    if (bm.referenceTiles && bm.referenceTiles.length > 0) {
      map.addSource('basemap_ref_source', {
        type: 'raster',
        tiles: bm.referenceTiles,
        tileSize: 256,
        attribution: bm.attribution,
        maxzoom: bm.maxzoom,
      });
      map.addLayer(
        {
          id: 'basemap_ref_layer',
          type: 'raster',
          source: 'basemap_ref_source',
        },
        firstOverlayLayer
      );
    }
  }, [basemap, mapReady]);

  // Synchronize GIS layers, Z-order & selection highlight with MapLibre sources & layers
  useEffect(() => {
    const map = mapRef.current;
    if (!map || !mapReady) return;

    const style = map.getStyle();
    const existingSources = Object.keys(style.sources || {}).filter((s) =>
      s.startsWith('gis_src_')
    );
    const activeSourceIds = new Set(layers.map((l) => `gis_src_${l.id}`));

    for (const srcId of existingSources) {
      if (!activeSourceIds.has(srcId)) {
        const lid = srcId.replace('gis_src_', '');
        ['raster', 'fill', 'outline', 'line', 'point', 'highlight'].forEach((prefix) => {
          const mapLayerId = `gis_${prefix}_${lid}`;
          if (map.getLayer(mapLayerId)) map.removeLayer(mapLayerId);
        });
        if (map.getSource(srcId)) map.removeSource(srcId);
        syncedSourceStateRef.current.delete(lid);
      }
    }

    // Bottom-to-top rendering order: last item in sidebar draws at bottom, top item in sidebar draws on top
    const orderedLayers = [...layers].reverse();
    const beforeDraft = map.getLayer('draft_fill') ? 'draft_fill' : undefined;

    for (const layer of orderedLayers) {
      const srcId = `gis_src_${layer.id}`;
      const visibility = layer.visible ? 'visible' : 'none';

      // Raster Tileset Layer (e.g. .mbtiles)
      if (layer.raster) {
        ensureMbtilesProtocolRegistered();
        void ensureMbtilesLayerHydrated(layer.raster).then(() => {
          map.triggerRepaint();
        });

        const rasterLayerId = `gis_raster_${layer.id}`;
        if (!map.getSource(srcId)) {
          map.addSource(srcId, {
            type: 'raster',
            tiles: [`mbtiles://${layer.raster.mbtilesId}/{z}/{x}/{y}`],
            tileSize: 256,
            bounds: layer.raster.bounds,
            minzoom: layer.raster.minzoom,
            maxzoom: layer.raster.maxzoom,
          });
        }

        if (!map.getLayer(rasterLayerId)) {
          map.addLayer(
            {
              id: rasterLayerId,
              type: 'raster',
              source: srcId,
              layout: { visibility },
              paint: {
                'raster-opacity': layer.opacity,
              },
            },
            beforeDraft
          );
        } else {
          map.setLayoutProperty(rasterLayerId, 'visibility', visibility);
          map.setPaintProperty(rasterLayerId, 'raster-opacity', layer.opacity);
          map.moveLayer(rasterLayerId, beforeDraft);
        }
        continue;
      }

      const fillId = `gis_fill_${layer.id}`;
      const outlineId = `gis_outline_${layer.id}`;
      const lineId = `gis_line_${layer.id}`;
      const pointId = `gis_point_${layer.id}`;
      const highlightId = `gis_highlight_${layer.id}`;

      const existingSrc = map.getSource(srcId) as maplibregl.GeoJSONSource | undefined;
      const prevSync = syncedSourceStateRef.current.get(layer.id);
      const dataChanged =
        !prevSync ||
        prevSync.data !== layer.data ||
        prevSync.searchQuery !== layer.searchQuery ||
        prevSync.filters !== layer.filters;

      if (!existingSrc) {
        const fcData = {
          type: 'FeatureCollection' as const,
          features: filterLayerFeatures(layer),
        };
        map.addSource(srcId, {
          type: 'geojson',
          data: fcData as any,
        });
        syncedSourceStateRef.current.set(layer.id, {
          data: layer.data,
          searchQuery: layer.searchQuery,
          filters: layer.filters,
        });
      } else if (dataChanged) {
        const fcData = {
          type: 'FeatureCollection' as const,
          features: filterLayerFeatures(layer),
        };
        existingSrc.setData(fcData as any);
        syncedSourceStateRef.current.set(layer.id, {
          data: layer.data,
          searchQuery: layer.searchQuery,
          filters: layer.filters,
        });
      }

      const selectedId =
        activeLayerId === layer.id && selectedFeatureId ? selectedFeatureId : '__none__';

      // 1. Polygon fill
      if (!map.getLayer(fillId)) {
        map.addLayer(
          {
            id: fillId,
            type: 'fill',
            source: srcId,
            filter: ['in', ['geometry-type'], ['literal', ['Polygon', 'MultiPolygon']]],
            layout: { visibility },
            paint: {
              'fill-color': layer.color,
              'fill-opacity': layer.opacity * 0.45,
            },
          },
          beforeDraft
        );
      } else {
        map.setLayoutProperty(fillId, 'visibility', visibility);
        map.setPaintProperty(fillId, 'fill-color', layer.color);
        map.setPaintProperty(fillId, 'fill-opacity', layer.opacity * 0.45);
        map.moveLayer(fillId, beforeDraft);
      }

      // 2. Polygon outline
      if (!map.getLayer(outlineId)) {
        map.addLayer(
          {
            id: outlineId,
            type: 'line',
            source: srcId,
            filter: ['in', ['geometry-type'], ['literal', ['Polygon', 'MultiPolygon']]],
            layout: { visibility },
            paint: {
              'line-color': layer.color,
              'line-width': 2,
              'line-opacity': layer.opacity,
            },
          },
          beforeDraft
        );
      } else {
        map.setLayoutProperty(outlineId, 'visibility', visibility);
        map.setPaintProperty(outlineId, 'line-color', layer.color);
        map.setPaintProperty(outlineId, 'line-opacity', layer.opacity);
        map.moveLayer(outlineId, beforeDraft);
      }

      // 3. LineString
      if (!map.getLayer(lineId)) {
        map.addLayer(
          {
            id: lineId,
            type: 'line',
            source: srcId,
            filter: ['in', ['geometry-type'], ['literal', ['LineString', 'MultiLineString']]],
            layout: {
              visibility,
              'line-cap': 'round',
              'line-join': 'round',
            },
            paint: {
              'line-color': layer.color,
              'line-width': 3.5,
              'line-opacity': layer.opacity,
            },
          },
          beforeDraft
        );
      } else {
        map.setLayoutProperty(lineId, 'visibility', visibility);
        map.setPaintProperty(lineId, 'line-color', layer.color);
        map.setPaintProperty(lineId, 'line-opacity', layer.opacity);
        map.moveLayer(lineId, beforeDraft);
      }

      // 4. Point
      if (!map.getLayer(pointId)) {
        map.addLayer(
          {
            id: pointId,
            type: 'circle',
            source: srcId,
            filter: ['in', ['geometry-type'], ['literal', ['Point', 'MultiPoint']]],
            layout: { visibility },
            paint: {
              'circle-radius': [
                'case',
                ['==', ['get', '__geogis_id'], selectedId],
                9,
                6.5,
              ],
              'circle-color': [
                'case',
                ['==', ['get', '__geogis_id'], selectedId],
                '#facc15',
                layer.color,
              ],
              'circle-stroke-width': 2,
              'circle-stroke-color': '#0f172a',
              'circle-opacity': layer.opacity,
            },
          },
          beforeDraft
        );
      } else {
        map.setLayoutProperty(pointId, 'visibility', visibility);
        map.setPaintProperty(pointId, 'circle-radius', [
          'case',
          ['==', ['get', '__geogis_id'], selectedId],
          9,
          6.5,
        ]);
        map.setPaintProperty(pointId, 'circle-color', [
          'case',
          ['==', ['get', '__geogis_id'], selectedId],
          '#facc15',
          layer.color,
        ]);
        map.setPaintProperty(pointId, 'circle-opacity', layer.opacity);
        map.moveLayer(pointId, beforeDraft);
      }

      // 5. Highlight outline for selected feature
      if (!map.getLayer(highlightId)) {
        map.addLayer(
          {
            id: highlightId,
            type: 'line',
            source: srcId,
            filter: ['==', ['get', '__geogis_id'], selectedId],
            layout: { visibility },
            paint: {
              'line-color': '#facc15',
              'line-width': 4,
            },
          },
          beforeDraft
        );
      } else {
        map.setLayoutProperty(highlightId, 'visibility', visibility);
        map.setFilter(highlightId, ['==', ['get', '__geogis_id'], selectedId]);
        map.moveLayer(highlightId, beforeDraft);
      }
    }
  }, [layers, activeLayerId, selectedFeatureId, mapReady]);

  // Search Pin Marker on Map
  useEffect(() => {
    if (searchMarkerRef.current) {
      searchMarkerRef.current.remove();
      searchMarkerRef.current = null;
    }
    const map = mapRef.current;
    if (!map || !mapReady || !searchPin) return;

    const el = document.createElement('div');
    el.className = 'flex flex-col items-center pointer-events-auto';
    el.innerHTML = `
      <div class="px-2.5 py-1 rounded-xl bg-[#263347]/95 border border-amber-400/75 text-white text-xs font-semibold shadow-xl mb-1 flex items-center gap-1.5 whitespace-nowrap max-w-[240px]">
        <span class="w-1.5 h-1.5 rounded-full bg-amber-400 shrink-0"></span>
        <span class="truncate">${searchPin.label.replace(/</g, '&lt;')}</span>
        <button type="button" data-close="1" class="text-slate-400 hover:text-amber-300 ml-1 text-sm leading-none">&times;</button>
      </div>
      <div class="w-4 h-4 rounded-full bg-amber-400 border-2 border-[#1A2432] shadow-[0_0_12px_rgba(245,158,11,0.8)]"></div>
    `;
    el.querySelector('[data-close="1"]')?.addEventListener('click', (ev) => {
      ev.stopPropagation();
      setSearchPin(null);
    });

    const marker = new maplibregl.Marker({ element: el, anchor: 'bottom' })
      .setLngLat([searchPin.lng, searchPin.lat])
      .addTo(map);
    searchMarkerRef.current = marker;

    return () => {
      marker.remove();
    };
  }, [searchPin, mapReady, setSearchPin]);

  // Zoom to single layer extent
  useEffect(() => {
    const map = mapRef.current;
    if (!map || !mapReady || !zoomToLayerTrigger) return;

    const target = layers.find((l) => l.id === zoomToLayerTrigger.layerId);
    if (!target || target.data.features.length === 0) return;

    try {
      const bbox = turf.bbox(target.data as any);
      if (bbox && bbox.every((n) => Number.isFinite(n))) {
        const [minX, minY, maxX, maxY] = bbox;
        if (Math.abs(maxX - minX) < 0.00001 && Math.abs(maxY - minY) < 0.00001) {
          map.flyTo({ center: [minX, minY], zoom: 16, duration: 900 });
        } else {
          map.fitBounds(
            [
              [minX, minY],
              [maxX, maxY],
            ],
            { padding: 64, maxZoom: 18, duration: 900 }
          );
        }
      }
    } catch {
      // Ignore empty bbox
    }
  }, [zoomToLayerTrigger, mapReady]);

  // Zoom to ALL visible layers extent
  useEffect(() => {
    const map = mapRef.current;
    if (!map || !mapReady || !zoomAllLayersTrigger) return;

    const allVisibleFeatures = layers
      .filter((l) => l.visible)
      .flatMap((l) => l.data.features);
    if (allVisibleFeatures.length === 0) return;

    try {
      const bbox = turf.bbox({
        type: 'FeatureCollection',
        features: allVisibleFeatures as any,
      });
      if (bbox && bbox.every((n) => Number.isFinite(n))) {
        const [minX, minY, maxX, maxY] = bbox;
        if (Math.abs(maxX - minX) < 0.00001 && Math.abs(maxY - minY) < 0.00001) {
          map.flyTo({ center: [minX, minY], zoom: 16, duration: 900 });
        } else {
          map.fitBounds(
            [
              [minX, minY],
              [maxX, maxY],
            ],
            { padding: 64, maxZoom: 18, duration: 900 }
          );
        }
      }
    } catch {
      // Ignore
    }
  }, [zoomAllLayersTrigger, mapReady]);

  // Fly to arbitrary coordinates (Search / GPS)
  useEffect(() => {
    const map = mapRef.current;
    if (!map || !mapReady || !flyToCoordsTrigger) return;
    map.flyTo({
      center: [flyToCoordsTrigger.lng, flyToCoordsTrigger.lat],
      zoom: flyToCoordsTrigger.zoom ?? 16,
      duration: 900,
    });
  }, [flyToCoordsTrigger, mapReady]);

  // Fly to specific feature when clicked from Attribute Table
  useEffect(() => {
    const map = mapRef.current;
    if (!map || !mapReady || !flyToFeatureTrigger) return;

    const layer = layers.find((l) => l.id === flyToFeatureTrigger.layerId);
    const feat = layer?.data.features.find((f) => f.id === flyToFeatureTrigger.featureId);
    if (!layer || !feat || !feat.geometry) return;

    setIsPopupOpen(true);

    try {
      const bbox = turf.bbox(feat as any);
      if (bbox && bbox.every((n) => Number.isFinite(n))) {
        const [minX, minY, maxX, maxY] = bbox;
        if (Math.abs(maxX - minX) < 0.00005 && Math.abs(maxY - minY) < 0.00005) {
          map.flyTo({ center: [minX, minY], zoom: 17, duration: 800 });
        } else {
          map.fitBounds(
            [
              [minX, minY],
              [maxX, maxY],
            ],
            { padding: 100, maxZoom: 18, duration: 800 }
          );
        }
      }
    } catch {
      // Ignore
    }
  }, [flyToFeatureTrigger, mapReady]);

  // Capture High-Res Map Screenshot (PNG) with Labels + gis.vn Stamp
  useEffect(() => {
    const map = mapRef.current;
    if (!map || !mapReady || !captureScreenshotTrigger) return;

    try {
      map.triggerRepaint();
      renderMapLabels();

      const glCanvas = map.getCanvas();
      const outCanvas = document.createElement('canvas');
      outCanvas.width = glCanvas.width;
      outCanvas.height = glCanvas.height;
      const ctx = outCanvas.getContext('2d');
      if (!ctx) return;

      ctx.drawImage(glCanvas, 0, 0);
      if (labelCanvasRef.current) {
        ctx.drawImage(labelCanvasRef.current, 0, 0, outCanvas.width, outCanvas.height);
      }

      // Draw subtle BVR watermark badge at bottom-right
      const dpr = window.devicePixelRatio || 1;
      const nowStr = new Date().toLocaleString('vi-VN');
      const stampText = `Bảo Vệ Rừng (BVR) • ${nowStr}`;
      ctx.save();
      ctx.font = `700 ${Math.round(12 * dpr)}px "Be Vietnam Pro", Inter, "Segoe UI", sans-serif`;
      const metrics = ctx.measureText(stampText);
      const padX = 11 * dpr;
      const boxW = metrics.width + padX * 2;
      const boxH = 25 * dpr;
      const x = outCanvas.width - boxW - 12 * dpr;
      const y = outCanvas.height - boxH - 12 * dpr;

      ctx.fillStyle = 'rgba(24, 33, 47, 0.94)';
      ctx.strokeStyle = 'rgba(251, 191, 36, 0.55)';
      ctx.lineWidth = 1 * dpr;
      ctx.beginPath();
      ctx.roundRect(x, y, boxW, boxH, 7 * dpr);
      ctx.fill();
      ctx.stroke();

      ctx.fillStyle = '#f59e0b';
      ctx.beginPath();
      ctx.roundRect(x, y, 4 * dpr, boxH, [7 * dpr, 0, 0, 7 * dpr]);
      ctx.fill();

      ctx.fillStyle = '#fef3c7';
      ctx.textBaseline = 'middle';
      ctx.fillText(stampText, x + padX + 2 * dpr, y + boxH / 2);
      ctx.restore();

      outCanvas.toBlob((blob) => {
        if (blob) {
          const ts = new Date().toISOString().slice(0, 19).replace(/[:T]/g, '-');
          triggerDownload(blob, `ban-do-bvr-${ts}.png`);
          showToast('success', 'Đã chụp và tải ảnh bản đồ PNG thành công!');
        }
      }, 'image/png');
    } catch {
      showToast('error', 'Không thể xuất ảnh từ nền bản đồ hiện tại do giới hạn bảo mật CORS.');
    }
  }, [captureScreenshotTrigger, mapReady, renderMapLabels, showToast]);

  const handleLocateMyGps = () => {
    if (!navigator.geolocation) {
      showToast('error', 'Trình duyệt của bạn không hỗ trợ định vị GPS.');
      return;
    }
    setLocatingGps(true);
    navigator.geolocation.getCurrentPosition(
      (pos) => {
        setLocatingGps(false);
        const lat = Number(pos.coords.latitude.toFixed(6));
        const lng = Number(pos.coords.longitude.toFixed(6));
        const acc = pos.coords.accuracy ? ` (±${Math.round(pos.coords.accuracy)}m)` : '';
        setSearchPin({ lat, lng, label: `Vị trí đứng của bạn${acc}` }, true);
        showToast('success', `Đã định vị vị trí đứng: ${lat}, ${lng}${acc}`);
      },
      () => {
        setLocatingGps(false);
        showToast('error', 'Không lấy được vị trí GPS. Hãy kiểm tra quyền truy cập vị trí trên trình duyệt.');
      },
      { enableHighAccuracy: true, timeout: 10000 }
    );
  };

  useEffect(() => {
    const onLocateEvent = () => handleLocateMyGps();
    window.addEventListener('bvr-locate-gps', onLocateEvent);
    return () => window.removeEventListener('bvr-locate-gps', onLocateEvent);
  }, []);

  const computeFeatureMeasurement = (feat: GisFeature): string | null => {
    if (!feat.geometry) return null;
    try {
      const t = feat.geometry.type;
      if (t === 'Polygon' || t === 'MultiPolygon') {
        const areaSqm = turf.area(feat as any);
        const perimKm = turf.length(turf.polygonToLine(feat as any) as any, {
          units: 'kilometers',
        });
        const perimStr =
          perimKm < 1 ? `${(perimKm * 1000).toFixed(1)} m` : `${perimKm.toFixed(2)} km`;
        if (areaSqm >= 10000) {
          return `Diện tích: ${(areaSqm / 10000).toFixed(2)} ha (${Math.round(
            areaSqm
          ).toLocaleString('vi-VN')} m²) • Chu vi: ${perimStr}`;
        }
        return `Diện tích: ${areaSqm.toFixed(1)} m² • Chu vi: ${perimStr}`;
      }
      if (t === 'LineString' || t === 'MultiLineString') {
        const lenKm = turf.length(feat as any, { units: 'kilometers' });
        if (lenKm < 1) {
          return `Chiều dài: ${(lenKm * 1000).toFixed(1)} m`;
        }
        return `Chiều dài: ${lenKm.toFixed(3)} km`;
      }
      if (t === 'Point') {
        const [lng, lat] = feat.geometry.coordinates;
        return `Vĩ độ: ${lat.toFixed(6)}° • Kinh độ: ${lng.toFixed(6)}°`;
      }
    } catch {
      return null;
    }
    return null;
  };

  const commitPopupInlineEdit = () => {
    if (!editingPopupField || !popupTarget) return;
    const raw = editingPopupField.value.trim();
    const numVal = Number(raw);
    const finalVal =
      raw !== '' && !Number.isNaN(numVal) && /^-?\d+(\.\d+)?$/.test(raw)
        ? numVal
        : editingPopupField.value;
    updateFeatureProperty(
      popupTarget.layer.id,
      popupTarget.feature.id,
      editingPopupField.field,
      finalVal
    );
    setEditingPopupField(null);
  };

  const handleAddPopupProperty = (e: React.FormEvent) => {
    e.preventDefault();
    if (!popupTarget || !newPropKey.trim()) return;
    const raw = newPropVal.trim();
    const numVal = Number(raw);
    const finalVal =
      raw !== '' && !Number.isNaN(numVal) && /^-?\d+(\.\d+)?$/.test(raw) ? numVal : newPropVal;
    updateFeatureProperty(popupTarget.layer.id, popupTarget.feature.id, newPropKey.trim(), finalVal);
    setNewPropKey('');
    setNewPropVal('');
    setAddingPopupProp(false);
  };

  return (
    <div ref={wrapperRef} className="relative flex-1 h-full w-full bg-gis-950 overflow-hidden">
      {/* MapLibre WebGL Canvas */}
      <div ref={mapContainerRef} className="w-full h-full" />

      {/* Crisp 2D Vietnamese Label Overlay Canvas */}
      <canvas
        ref={labelCanvasRef}
        className="pointer-events-none absolute inset-0 w-full h-full z-[5]"
      />

      {/* Bottom-Left Overlay: Nút "Nền" chuẩn hệ sinh thái GIS.VN */}
      <div className="absolute bottom-[15px] left-[15px] z-20">
        <BasemapSwitcher />
      </div>

      {/* Right-Side Vertical CAD / GIS Toolbar & Adjacent Inspector / Helper Cards */}
      <div className="absolute top-2.5 right-2.5 bottom-10 z-20 flex flex-row-reverse items-start gap-2.5 pointer-events-none max-w-[calc(100%-1.25rem)]">
        <DrawToolbar
          draftCoordsCount={draftCoords.length}
          liveMeasurement={liveMeasurement}
          locatingGps={locatingGps}
          onLocateGps={handleLocateMyGps}
          onUndoLastDraftPoint={undoLastDraftPoint}
          onFinishDraft={finishDraft}
          onCancelDraft={cancelDraft}
        />

        {/* Live-Synced Selected Feature Floating Inspector Card */}
        {popupTarget && (
          <div className="pointer-events-auto w-72 sm:w-80 max-w-[calc(100vw-8.5rem)] max-h-full flex flex-col bg-slate-950/92 backdrop-blur-md border border-slate-700/85 rounded-xl shadow-xl shadow-black/45 overflow-hidden">
            <div className="px-3 py-1.5 bg-slate-900/95 border-b border-slate-800 flex items-center justify-between gap-2 shrink-0">
              <div className="flex items-center gap-1.5 min-w-0">
                <Layers className="w-3.5 h-3.5 text-amber-400 shrink-0" />
                <span className="text-xs font-bold leading-snug text-white truncate">
                  {popupTarget.layer.name}
                </span>
              </div>
              <div className="flex items-center gap-0.5 shrink-0">
                <button
                  type="button"
                  onClick={() => setAddingPopupProp((v) => !v)}
                  className="text-amber-300 hover:text-amber-200 text-[11px] font-semibold px-1.5 py-0.5 rounded-md hover:bg-slate-800 flex items-center gap-0.5 transition-colors"
                >
                  <Plus className="w-3 h-3" />
                  <span>Thêm ô</span>
                </button>
                <button
                  type="button"
                  onClick={() => {
                    setIsPopupOpen(false);
                    setSelectedFeature(null, null);
                  }}
                  className="text-slate-400 hover:text-white p-0.5 rounded-md hover:bg-slate-800 transition-colors"
                  aria-label="Đóng"
                >
                  <X className="w-3.5 h-3.5" />
                </button>
              </div>
            </div>

            {computeFeatureMeasurement(popupTarget.feature) && (
              <div className="px-3 py-1 bg-amber-500/[0.10] border-b border-slate-800 flex items-center justify-between gap-1.5 text-[11px] text-amber-200 font-semibold shrink-0">
                <div className="flex items-center gap-1.5 min-w-0">
                  <Ruler className="w-3 h-3 text-amber-400 shrink-0" />
                  <span className="leading-snug truncate">
                    {computeFeatureMeasurement(popupTarget.feature)}
                  </span>
                </div>
                {popupTarget.feature.geometry?.type === 'Point' && (
                  <button
                    type="button"
                    onClick={() => {
                      if (popupTarget.feature.geometry.type === 'Point') {
                        const [lng, lat] = popupTarget.feature.geometry.coordinates;
                        navigator.clipboard?.writeText(`${lat.toFixed(6)}, ${lng.toFixed(6)}`);
                        showToast('info', 'Đã sao chép tọa độ vào bộ nhớ tạm!');
                      }
                    }}
                    className="p-0.5 rounded hover:bg-amber-500/20 text-amber-300 shrink-0 transition-colors"
                    title="Sao chép tọa độ Lat, Lon"
                  >
                    <Copy className="w-3 h-3" />
                  </button>
                )}
              </div>
            )}

            {addingPopupProp && (
              <form
                onSubmit={handleAddPopupProperty}
                className="p-2 bg-slate-900 border-b border-slate-800 flex items-center gap-1 shrink-0"
              >
                <input
                  type="text"
                  placeholder="Tên cột..."
                  autoFocus
                  value={newPropKey}
                  onChange={(e) => setNewPropKey(e.target.value)}
                  className="w-24 bg-slate-950 border border-slate-700 focus:border-amber-400 rounded-md px-2 py-1 text-[11px] text-white outline-none"
                />
                <input
                  type="text"
                  placeholder="Giá trị..."
                  value={newPropVal}
                  onChange={(e) => setNewPropVal(e.target.value)}
                  className="flex-1 min-w-0 bg-slate-950 border border-slate-700 focus:border-amber-400 rounded-md px-2 py-1 text-[11px] text-white outline-none"
                />
                <button
                  type="submit"
                  className="p-1 rounded-md bg-amber-400 hover:bg-amber-300 text-slate-950 font-bold shadow-sm"
                  aria-label="Lưu"
                >
                  <Check className="w-3 h-3" />
                </button>
              </form>
            )}

            <div className="flex-1 min-h-0 max-h-56 overflow-y-auto divide-y divide-slate-800/90 text-xs">
              {Object.entries(popupTarget.feature.properties || {})
                .filter(([k]) => k !== '__geogis_id')
                .map(([key, val]) => {
                  const isEditing = editingPopupField?.field === key;
                  return (
                    <div
                      key={key}
                      onClick={() => {
                        if (!isEditing) {
                          setEditingPopupField({
                            field: key,
                            value: val !== null && val !== undefined ? String(val) : '',
                          });
                        }
                      }}
                      className="px-3 py-1.5 flex items-center justify-between gap-2.5 hover:bg-slate-800/75 cursor-pointer group transition-colors"
                    >
                      <span className="text-slate-300 font-medium leading-snug truncate max-w-[42%]">
                        {key}
                      </span>

                      {isEditing ? (
                        <input
                          type="text"
                          autoFocus
                          value={editingPopupField.value}
                          onClick={(e) => e.stopPropagation()}
                          onChange={(e) =>
                            setEditingPopupField({ ...editingPopupField, value: e.target.value })
                          }
                          onBlur={commitPopupInlineEdit}
                          onKeyDown={(e) => {
                            if (e.key === 'Enter') commitPopupInlineEdit();
                            if (e.key === 'Escape') setEditingPopupField(null);
                          }}
                          className="flex-1 bg-slate-900 border border-amber-400 rounded px-1.5 py-0.5 text-[11px] text-white font-mono outline-none"
                        />
                      ) : (
                        <div className="flex items-center gap-1 min-w-0">
                          <span className="text-white text-right break-all font-mono text-[11.5px]">
                            {val !== null && val !== undefined && val !== '' ? String(val) : '—'}
                          </span>
                          <Edit3 className="w-3 h-3 text-amber-400 opacity-0 group-hover:opacity-100 shrink-0" />
                        </div>
                      )}
                    </div>
                  );
                })}
            </div>

            <div className="px-3 py-1.5 bg-slate-900/95 border-t border-slate-800 flex items-center justify-between shrink-0 text-[11px]">
              <button
                type="button"
                onClick={() =>
                  setSelectedFeature(popupTarget.layer.id, popupTarget.feature.id, true)
                }
                className="flex items-center gap-1 text-slate-200 hover:text-amber-300 font-semibold transition-colors"
              >
                <Maximize2 className="w-3.5 h-3.5" />
                <span>Phóng tới</span>
              </button>

              <button
                type="button"
                onClick={() => {
                  setActiveTool('edit_vertices');
                  setIsPopupOpen(false);
                }}
                className="flex items-center gap-1 text-amber-300 hover:text-amber-200 font-semibold transition-colors"
              >
                <span>Sửa đỉnh</span>
              </button>

              <button
                type="button"
                onClick={() => {
                  deleteFeature(popupTarget.layer.id, popupTarget.feature.id);
                  setIsPopupOpen(false);
                }}
                className="flex items-center gap-1 text-rose-400 hover:text-rose-300 font-semibold transition-colors"
              >
                <Trash2 className="w-3.5 h-3.5" />
                <span>Xóa</span>
              </button>
            </div>
          </div>
        )}
      </div>

      {/* Flush bottom-right status & scale bar (Google Maps style) */}
      <MapStatusBar snapped={Boolean(snappedCoord)} scaleBar={scaleBar} />
    </div>
  );
};

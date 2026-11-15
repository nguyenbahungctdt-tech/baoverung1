import React, { Suspense, lazy, useEffect, useRef, useState } from 'react';
import { FILE_INPUT_ACCEPT, TopToolbar } from './components/layout/TopToolbar';
import { SidebarLayers } from './components/layout/SidebarLayers';
import { MapViewport } from './components/map/MapViewport';
import { GlobalTooltipPortal } from './components/common/GlobalTooltipPortal';
import { useGisStore } from './store/useGisStore';
import { getSavedVn2000Preset } from './services/crs/vn2000Service';
import { AlertCircle, CheckCircle2, Info, Loader2, UploadCloud, X } from 'lucide-react';

const AttributeTable = lazy(() =>
  import('./components/table/AttributeTable').then((m) => ({ default: m.AttributeTable }))
);
const ExportModal = lazy(() =>
  import('./components/modals/ExportModal').then((m) => ({ default: m.ExportModal }))
);

export const App: React.FC = () => {
  const addLayer = useGisStore((s) => s.addLayer);
  const hydrateSession = useGisStore((s) => s.hydrateSession);
  const isAttributeTableOpen = useGisStore((s) => s.isAttributeTableOpen);
  const isExportModalOpen = useGisStore((s) => s.isExportModalOpen);
  const toast = useGisStore((s) => s.toast);
  const showToast = useGisStore((s) => s.showToast);
  const dismissToast = useGisStore((s) => s.dismissToast);

  const [isDragging, setIsDragging] = useState(false);
  const [isLoading, setIsLoading] = useState(false);
  const hiddenPickerRef = useRef<HTMLInputElement | null>(null);

  // Restore auto-saved layers from IndexedDB on startup
  useEffect(() => {
    void hydrateSession();
  }, [hydrateSession]);

  // Bridge for Web Admin (quantri.html) to push synced field data & control GEOGIS tools
  useEffect(() => {
    const handleMessage = (event: MessageEvent) => {
      const msg = event.data;
      if (!msg || !msg.type) return;

      const store = useGisStore.getState();

      if (msg.type === 'BVR_SET_TOOL' && msg.tool) {
        store.setActiveTool(msg.tool);
        return;
      }

      if (msg.type === 'BVR_TOGGLE_TABLE') {
        store.setAttributeTableOpen(!store.isAttributeTableOpen);
        return;
      }

      if (msg.type === 'BVR_LOCATE_GPS') {
        window.dispatchEvent(new CustomEvent('bvr-locate-gps'));
        return;
      }

      if (msg.type === 'BVR_IMPORT_FILES' && Array.isArray(msg.files) && msg.files.length > 0) {
        const fileObjs = msg.files.map((f: any) =>
          f instanceof File ? f : new File([f.buffer], f.name, { type: f.mime || 'application/octet-stream' })
        );
        void handleFilesSelected(fileObjs);
        return;
      }

      if (msg.type !== 'BVR_LOAD_SYNCED_LAYERS') return;

      // Remove previous synced field layers while keeping user-uploaded GIS layers
      const syncedIds = store.layers
        .filter((l) => l.name.startsWith('[Thực địa] '))
        .map((l) => l.id);
      syncedIds.forEach((id) => store.removeLayer(id));

      const incoming = Array.isArray(msg.layers) ? msg.layers : [];
      let totalFeatures = 0;
      incoming.forEach((item: { name: string; color?: string; geojson: any }) => {
        if (!item?.geojson?.features || item.geojson.features.length === 0) return;
        totalFeatures += item.geojson.features.length;
        store.addLayer({
          name: `[Thực địa] ${item.name}`,
          format: 'geojson',
          data: item.geojson,
          color: item.color,
          skipHistory: true,
        });
      });

      if (totalFeatures > 0) {
        if (typeof window !== 'undefined' && window.innerWidth >= 768 && store.isSidebarCollapsed) {
          store.setSidebarCollapsed(false);
        }
        store.triggerZoomAllLayers();
        if (!msg.silent) {
          store.showToast('success', `Đã nạp ${totalFeatures} đối tượng thực địa lên bản đồ.`);
        }
      }
    };

    window.addEventListener('message', handleMessage);
    if (window.parent && window.parent !== window) {
      window.parent.postMessage({ type: 'BVR_GEOGIS_READY' }, '*');
    }
    return () => window.removeEventListener('message', handleMessage);
  }, []);

  const handleFilesSelected = async (fileList: FileList | File[]) => {
    const files = Array.from(fileList);
    if (files.length === 0) return;

    setIsLoading(true);
    let importedCount = 0;

    try {
      const [{ parseSpatialFiles }, preset] = await Promise.all([
        import('./services/parsers'),
        Promise.resolve(getSavedVn2000Preset()),
      ]);
      const parsedResults = await parseSpatialFiles(files, {
        centralMeridian: preset.centralMeridian,
        zoneDegrees: preset.zoneDegrees,
        presetId: preset.id,
        label: preset.province,
      });

      const unpersistedMbtiles: string[] = [];
      for (const res of parsedResults) {
        addLayer({
          name: res.name,
          format: res.format,
          data: res.data,
          vn2000Meta: res.vn2000Meta,
          raster: res.raster,
        });
        if (res.raster && res.raster.persistedInSession === false) {
          unpersistedMbtiles.push(res.name);
        }
        importedCount++;
      }

      if (unpersistedMbtiles.length > 0) {
        showToast(
          'info',
          `Đã mở ${importedCount} lớp. MBTiles "${unpersistedMbtiles.join(', ')}" (> 25 MB) chỉ giữ trong phiên hiện tại.`
        );
      } else {
        showToast('success', `Đã mở ${importedCount} lớp dữ liệu.`);
      }
    } catch (err: any) {
      showToast('error', err?.message || 'Lỗi khi đọc file dữ liệu không gian.');
    } finally {
      setIsLoading(false);
    }
  };

  return (
    <div
      className="h-screen w-screen flex flex-col bg-gis-950 text-slate-50 overflow-hidden relative"
      onDragOver={(e) => {
        e.preventDefault();
        e.stopPropagation();
        if (!isDragging) setIsDragging(true);
      }}
      onDragLeave={(e) => {
        e.preventDefault();
        e.stopPropagation();
        if (e.currentTarget.contains(e.relatedTarget as Node)) return;
        setIsDragging(false);
      }}
      onDrop={(e) => {
        e.preventDefault();
        e.stopPropagation();
        setIsDragging(false);
        if (e.dataTransfer.files && e.dataTransfer.files.length > 0) {
          void handleFilesSelected(e.dataTransfer.files);
        }
      }}
    >
      <input
        ref={hiddenPickerRef}
        type="file"
        multiple
        accept={FILE_INPUT_ACCEPT}
        className="hidden"
        onChange={(e) => {
          if (e.target.files && e.target.files.length > 0) {
            void handleFilesSelected(e.target.files);
            e.target.value = '';
          }
        }}
      />

      {/* Top Navigation & Tool Bar */}
      <TopToolbar onFilesSelected={handleFilesSelected} />

      {/* Main Content Area */}
      <div className="flex-1 flex min-h-0 relative">
        <SidebarLayers onOpenFilePicker={() => hiddenPickerRef.current?.click()} />
        <div className="flex-1 flex flex-col min-w-0 min-h-0 relative">
          <MapViewport />
          {isAttributeTableOpen && (
            <Suspense fallback={null}>
              <AttributeTable />
            </Suspense>
          )}
        </div>
      </div>

      {/* 9-Format Export Modal */}
      {isExportModalOpen && (
        <Suspense fallback={null}>
          <ExportModal />
        </Suspense>
      )}

      {/* Unified Custom gis.vn Tooltip Portal */}
      <GlobalTooltipPortal />

      {/* Drag & Drop Overlay */}
      {isDragging && (
        <div className="absolute inset-0 z-50 bg-black/75 border-2 border-dashed border-amber-400 m-2.5 rounded-2xl flex flex-col items-center justify-center pointer-events-none">
          <div className="w-14 h-14 rounded-xl bg-amber-400 text-slate-950 flex items-center justify-center mb-3 shadow-lg">
            <UploadCloud className="w-7 h-7" />
          </div>
          <h3 className="text-sm font-bold text-white mb-1">
            Thả tệp vào đây để mở trên bản đồ
          </h3>
          <p className="text-xs text-slate-300 text-center max-w-lg px-4">
            SHP/ZIP · TAB/MIF · DGN · DWG/DXF · GeoJSON · KML/KMZ · GPKG · MBTiles · Excel/CSV · GPX
          </p>
        </div>
      )}

      {/* Loading Indicator */}
      {isLoading && (
        <div className="absolute inset-0 z-50 bg-black/65 flex items-center justify-center">
          <div className="bg-slate-950/95 border border-slate-700 rounded-xl px-4 py-3 flex items-center gap-2.5 shadow-xl">
            <Loader2 className="w-4 h-4 text-amber-400 animate-spin shrink-0" />
            <span className="text-xs font-semibold text-white">
              Đang đọc dữ liệu không gian...
            </span>
          </div>
        </div>
      )}

      {/* Global Toast Notification */}
      {toast && (
        <div
          className={`fixed bottom-8 left-3 right-3 z-50 flex items-center gap-2 rounded-lg border px-3 py-2 text-xs font-medium shadow-lg transition-all sm:left-auto sm:right-4 sm:max-w-md ${
            toast.type === 'success'
              ? 'bg-slate-950/95 border-amber-400/60 text-slate-50'
              : toast.type === 'error'
              ? 'bg-rose-950/95 border-rose-400/70 text-rose-100'
              : 'bg-slate-950/95 border-amber-400/45 text-slate-100'
          }`}
        >
          {toast.type === 'success' ? (
            <CheckCircle2 className="w-3.5 h-3.5 text-amber-400 shrink-0" />
          ) : toast.type === 'error' ? (
            <AlertCircle className="w-3.5 h-3.5 text-rose-400 shrink-0" />
          ) : (
            <Info className="w-3.5 h-3.5 text-amber-300 shrink-0" />
          )}
          <span className="leading-snug">{toast.message}</span>
          <button
            onClick={dismissToast}
            className="ml-1 p-0.5 rounded hover:bg-white/10 text-slate-400 hover:text-white shrink-0"
            data-tooltip="Đóng thông báo"
          >
            <X className="w-3 h-3" />
          </button>
        </div>
      )}
    </div>
  );
};

export default App;

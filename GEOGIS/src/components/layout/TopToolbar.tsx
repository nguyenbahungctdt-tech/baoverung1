import React, { useRef, useState } from 'react';
import {
  Box,
  Camera,
  ChevronLeft,
  ChevronRight,
  Database,
  Download,
  Globe2,
  LocateFixed,
  Maximize2,
  Redo2,
  Table2,
  Trash2,
  Undo2,
  UploadCloud,
} from 'lucide-react';
import { useGisStore } from '../../store/useGisStore';
import { GisLogo } from '../common/GisLogo';
import { Vn2000Select } from '../common/Vn2000Select';
import { MapSearchBox } from '../map/MapSearchBox';

interface TopToolbarProps {
  onFilesSelected: (files: FileList | File[]) => void;
}

export const FILE_INPUT_ACCEPT =
  '.kml,.kmz,.geojson,.json,.zip,.shp,.dbf,.shx,.prj,.cpg,.tab,.map,.dat,.id,.mif,.mid,.dgn,.dwg,.dxf,.mbtiles,.gpkg,.csv,.tsv,.xlsx,.xls,.gpx';

export const TopToolbar: React.FC<TopToolbarProps> = ({ onFilesSelected }) => {
  const fileInputRef = useRef<HTMLInputElement | null>(null);
  const layers = useGisStore((s) => s.layers);
  const isAttributeTableOpen = useGisStore((s) => s.isAttributeTableOpen);
  const setAttributeTableOpen = useGisStore((s) => s.setAttributeTableOpen);
  const setExportModalOpen = useGisStore((s) => s.setExportModalOpen);
  const historyPast = useGisStore((s) => s.historyPast);
  const historyFuture = useGisStore((s) => s.historyFuture);
  const undo = useGisStore((s) => s.undo);
  const redo = useGisStore((s) => s.redo);
  const clearAllLayers = useGisStore((s) => s.clearAllLayers);
  const triggerCaptureScreenshot = useGisStore((s) => s.triggerCaptureScreenshot);
  const showToast = useGisStore((s) => s.showToast);
  const activeVn2000PresetId = useGisStore((s) => s.activeVn2000PresetId);
  const setActiveVn2000Preset = useGisStore((s) => s.setActiveVn2000Preset);
  const isSidebarCollapsed = useGisStore((s) => s.isSidebarCollapsed);
  const toggleSidebarCollapsed = useGisStore((s) => s.toggleSidebarCollapsed);
  const triggerZoomAllLayers = useGisStore((s) => s.triggerZoomAllLayers);

  const [confirmClear, setConfirmClear] = useState(false);
  const vectorLayersCount = layers.reduce((acc, layer) => acc + (layer.raster ? 0 : 1), 0);
  const totalFeatures = layers.reduce(
    (acc, layer) => acc + (layer.raster ? 0 : layer.stats.total),
    0
  );

  const openFiles = () => fileInputRef.current?.click();
  const renderCoordinatePicker = () => (
    <Vn2000Select
      variant="toolbar"
      value={activeVn2000PresetId}
      onChange={setActiveVn2000Preset}
      showTooltip={false}
    />
  );

  return (
    <header className="gis-header-bg relative z-40 flex flex-col gap-1.5 border-b border-slate-500/70 px-3 py-1.5 text-slate-100 shadow-lg shadow-black/10 sm:px-4 xl:grid xl:h-[46px] xl:grid-cols-[auto_minmax(0,1fr)_auto] xl:items-center xl:gap-3 xl:py-0 xl:pl-0 xl:pr-4">
      <input
        ref={fileInputRef}
        type="file"
        multiple
        accept={FILE_INPUT_ACCEPT}
        className="hidden"
        onChange={(event) => {
          if (event.target.files?.length) {
            onFilesSelected(event.target.files);
            event.target.value = '';
          }
        }}
      />

      <div className="flex w-full min-w-0 items-center gap-1.5 xl:mr-2 xl:h-full xl:w-[350px] xl:justify-start">
        <div className="w-full min-w-0 xl:h-full xl:w-[280px] xl:max-w-[280px] xl:flex-none xl:border-r xl:border-slate-500/70">
          <div className="flex h-full w-full min-w-0 items-center justify-start gap-2 xl:justify-between xl:px-2.5">
            <GisLogo className="h-8 w-8 shrink-0 xl:hidden" />

            <div className="hidden min-w-0 flex-1 items-center gap-2 xl:flex">
              <GisLogo className="h-8 w-8 shrink-0" />
              <div className="flex min-w-0 flex-col justify-center">
                <span className="truncate text-xs font-bold leading-snug text-white">
                  Lớp dữ liệu
                </span>
                <div className="flex items-center gap-1.5 text-[10.5px] font-medium leading-none text-slate-300 tabular-nums whitespace-nowrap">
                  <span className="inline-flex items-center gap-1">
                    <Database className="h-2.5 w-2.5 shrink-0 text-amber-400/80" />
                    <span>{layers.length}</span>
                  </span>
                  <span className="h-2 w-px bg-slate-500/70" />
                  <span className="inline-flex items-center gap-1">
                    <Box className="h-2.5 w-2.5 shrink-0 text-sky-400/85" />
                    <span>{totalFeatures}</span>
                  </span>
                </div>
              </div>
            </div>

            <button
              type="button"
              onClick={openFiles}
              className="inline-flex h-8 shrink-0 items-center justify-center gap-1.5 rounded-lg bg-amber-400 px-2.5 text-xs font-bold text-slate-950 shadow-sm transition-colors hover:bg-amber-300 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-amber-200"
              data-tooltip={'GIS: SHP/ZIP · TAB/MAP/DAT/ID · MIF/MID · GeoJSON/JSON · GPKG\nCAD & bản đồ: DGN · DWG/DXF · KML/KMZ · MBTiles\nBảng & GPS: CSV/TSV · XLS/XLSX · GPX'}
              data-tooltip-pos="bottom"
            >
              <UploadCloud className="h-3.5 w-3.5" />
              <span className="hidden sm:inline">Mở dữ liệu</span>
              <span className="sm:hidden">Mở</span>
            </button>
          </div>
        </div>

        <button
          type="button"
          onClick={toggleSidebarCollapsed}
          className="hidden h-7 w-7 shrink-0 place-items-center rounded-full border border-slate-600/80 bg-slate-900/35 text-slate-300 transition-colors hover:border-amber-400/60 hover:bg-slate-800 hover:text-white xl:ml-1 xl:grid"
          aria-label={isSidebarCollapsed ? 'Mở danh sách lớp' : 'Thu gọn danh sách lớp'}
        >
          {isSidebarCollapsed ? <ChevronRight className="h-3.5 w-3.5" /> : <ChevronLeft className="h-3.5 w-3.5" />}
        </button>

        {layers.length > 0 && (
          <button
            type="button"
            onClick={triggerZoomAllLayers}
            className="hidden h-7 w-7 shrink-0 place-items-center rounded-md border border-slate-600/80 bg-slate-900/35 text-slate-300 transition-colors hover:border-amber-400/60 hover:bg-slate-800 hover:text-amber-300 xl:grid"
            title="Phóng tới tất cả lớp"
            aria-label="Phóng tới tất cả lớp"
          >
            <Maximize2 className="h-3.5 w-3.5" />
          </button>
        )}

      </div>

      <div className="hidden min-w-0 items-center justify-center gap-2 xl:flex">
        <div className="min-w-[150px] max-w-[280px] flex-1">
          <MapSearchBox />
        </div>

        <div className="flex h-8 min-w-0 shrink-0 items-center gap-2 rounded-lg border border-slate-700 bg-slate-900/60 px-2.5">
          <Globe2 className="h-3.5 w-3.5 shrink-0 text-amber-400" />
          <span className="text-[11px] font-semibold text-slate-400">VN-2000</span>
          <div className="max-w-[240px] min-w-0">{renderCoordinatePicker()}</div>
        </div>
      </div>

      <div className="flex w-full items-center gap-2 xl:hidden">
        <div className="min-w-0 flex-1">
          <MapSearchBox />
        </div>
        <div className="flex h-8 min-w-0 max-w-[46%] shrink-0 items-center gap-1.5 rounded-lg border border-slate-700 bg-slate-900/60 px-2">
          <Globe2 className="hidden h-3.5 w-3.5 shrink-0 text-amber-400 sm:block" />
          <span className="hidden text-[11px] font-semibold text-slate-400 sm:inline">KTT</span>
          <div className="min-w-0 max-w-[155px]">{renderCoordinatePicker()}</div>
        </div>
      </div>

      <div className="absolute right-3 top-1.5 flex items-center gap-1.5 sm:right-4 xl:static xl:ml-0">
        <div className="hidden h-8 items-center rounded-lg border border-slate-700 bg-slate-900/70 p-0.5 sm:flex">
          <button
            type="button"
            disabled={historyPast.length === 0}
            onClick={undo}
            className="grid h-7 w-7 place-items-center rounded-md text-slate-300 transition-colors hover:bg-slate-700 hover:text-white disabled:pointer-events-none disabled:opacity-35"
            title="Hoàn tác (Ctrl+Z)"
            aria-label="Hoàn tác"
          >
            <Undo2 className="h-3.5 w-3.5" />
          </button>
          <button
            type="button"
            disabled={historyFuture.length === 0}
            onClick={redo}
            className="grid h-7 w-7 place-items-center rounded-md text-slate-300 transition-colors hover:bg-slate-700 hover:text-white disabled:pointer-events-none disabled:opacity-35"
            title="Làm lại (Ctrl+Y)"
            aria-label="Làm lại"
          >
            <Redo2 className="h-3.5 w-3.5" />
          </button>
        </div>

        <button
          type="button"
          onClick={() => window.dispatchEvent(new CustomEvent('bvr-locate-gps'))}
          className="inline-flex h-8 shrink-0 items-center justify-center gap-1.5 rounded-lg border border-sky-400/50 bg-sky-600/90 px-2.5 text-xs font-bold text-white shadow-sm transition-colors hover:bg-sky-500"
          title="Định vị vị trí đứng (GPS)"
          aria-label="Định vị vị trí đứng"
        >
          <LocateFixed className="h-3.5 w-3.5 shrink-0" />
          <span className="hidden sm:inline">Vị trí đứng</span>
        </button>

        <button
          type="button"
          onClick={triggerCaptureScreenshot}
          className="grid h-8 w-8 shrink-0 place-items-center rounded-lg border border-slate-700 bg-slate-800/80 text-slate-200 transition-colors hover:border-slate-500 hover:bg-slate-700"
          title="Chụp ảnh bản đồ"
          aria-label="Chụp ảnh bản đồ"
        >
          <Camera className="h-3.5 w-3.5" />
        </button>

        {layers.length > 0 && (
          <button
            type="button"
            onClick={() => {
              if (!confirmClear) {
                setConfirmClear(true);
                setTimeout(() => setConfirmClear(false), 3000);
              } else {
                clearAllLayers();
                setConfirmClear(false);
                showToast('info', 'Đã làm mới toàn bộ không gian bản đồ.');
              }
            }}
            className={`grid h-8 w-8 shrink-0 place-items-center rounded-lg border transition-colors ${
              confirmClear
                ? 'border-rose-400 bg-rose-600 text-white'
                : 'border-slate-700 bg-slate-800/80 text-slate-300 hover:border-rose-400/60 hover:text-rose-300'
            }`}
            title={confirmClear ? 'Nhấn lần nữa để xóa tất cả lớp' : 'Xóa tất cả lớp'}
            aria-label={confirmClear ? 'Xác nhận xóa tất cả lớp' : 'Xóa tất cả lớp'}
          >
            <Trash2 className="h-3.5 w-3.5" />
          </button>
        )}

        <button
          type="button"
          disabled={layers.length === 0 && !isAttributeTableOpen}
          onClick={() => setAttributeTableOpen(!isAttributeTableOpen)}
          className={`inline-flex h-8 w-8 shrink-0 items-center justify-center gap-1.5 rounded-lg border text-[11px] font-semibold transition-colors disabled:pointer-events-none disabled:opacity-40 xl:w-auto xl:px-2.5 ${
            isAttributeTableOpen && layers.length > 0
              ? 'border-amber-400/70 bg-amber-400/10 text-amber-200'
              : 'border-slate-700 bg-slate-800/80 text-slate-200 hover:border-slate-500 hover:bg-slate-700'
          }`}
          aria-label="Bảng thuộc tính"
        >
          <Table2 className="h-3.5 w-3.5 shrink-0" />
          <span className="hidden xl:inline">Bảng thuộc tính</span>
        </button>

        <button
          type="button"
          disabled={vectorLayersCount === 0}
          onClick={() => setExportModalOpen(true)}
          className="inline-flex h-8 shrink-0 items-center justify-center gap-1 rounded-lg bg-amber-400 px-2.5 text-xs font-bold text-slate-950 transition-colors hover:bg-amber-300 disabled:pointer-events-none disabled:opacity-40"
          aria-label="Xuất dữ liệu"
        >
          <Download className="h-3.5 w-3.5" />
          <span className="hidden sm:inline">Xuất</span>
        </button>
      </div>
    </header>
  );
};

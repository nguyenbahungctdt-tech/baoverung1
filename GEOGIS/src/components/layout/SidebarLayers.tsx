import React, { useState } from 'react';
import {
  ArrowDown,
  ArrowUp,
  ChevronLeft,
  ChevronRight,
  Copy,
  Eye,
  EyeOff,
  Focus,
  Globe2,
  Layers,
  Maximize2,
  Pencil,
  Sliders,
  Tag,
  Trash2,
  UploadCloud,
} from 'lucide-react';
import { useGisStore, filterLayerFeatures } from '../../store/useGisStore';
import { formatMeridianDms, VN2000_PRESETS } from '../../services/crs/vn2000Service';
import type { SourceFileFormat } from '../../types/gis';
import { Vn2000Select } from '../common/Vn2000Select';

const FORMAT_BADGE_LABELS: Partial<Record<SourceFileFormat, string>> = {
  shapefile: 'SHP',
  geojson: 'GeoJSON',
  excel: 'XLSX',
  mbtiles: 'MBTiles',
};

interface SidebarLayersProps {
  onOpenFilePicker: () => void;
}

const SUPPORTED_FORMAT_GROUPS = [
  {
    label: 'GIS & bản đồ',
    dotClass: 'bg-amber-400',
    labelClass: 'text-amber-300',
    chipClass: 'border-amber-400/30 bg-amber-500/10 text-amber-100',
    formats: ['SHP/ZIP', 'TAB/MAP/DAT/ID', 'MIF/MID', 'GeoJSON', 'GPKG', 'KML/KMZ', 'MBTiles'],
  },
  {
    label: 'CAD',
    dotClass: 'bg-sky-400',
    labelClass: 'text-sky-300',
    chipClass: 'border-sky-400/30 bg-sky-500/10 text-sky-100',
    formats: ['DGN', 'DWG/DXF'],
  },
  {
    label: 'Bảng & GPS',
    dotClass: 'bg-emerald-400',
    labelClass: 'text-emerald-300',
    chipClass: 'border-emerald-400/30 bg-emerald-500/10 text-emerald-100',
    formats: ['CSV/TSV', 'XLS/XLSX', 'GPX'],
  },
];

export const SidebarLayers: React.FC<SidebarLayersProps> = ({ onOpenFilePicker }) => {
  const layers = useGisStore((s) => s.layers);
  const activeLayerId = useGisStore((s) => s.activeLayerId);
  const isSidebarCollapsed = useGisStore((s) => s.isSidebarCollapsed);
  const toggleSidebarCollapsed = useGisStore((s) => s.toggleSidebarCollapsed);
  const setActiveLayer = useGisStore((s) => s.setActiveLayer);
  const toggleLayerVisibility = useGisStore((s) => s.toggleLayerVisibility);
  const updateLayerStyle = useGisStore((s) => s.updateLayerStyle);
  const reorderLayer = useGisStore((s) => s.reorderLayer);
  const duplicateLayer = useGisStore((s) => s.duplicateLayer);
  const removeLayer = useGisStore((s) => s.removeLayer);
  const triggerZoomToLayer = useGisStore((s) => s.triggerZoomToLayer);
  const triggerZoomAllLayers = useGisStore((s) => s.triggerZoomAllLayers);
  const recordHistory = useGisStore((s) => s.recordHistory);
  const reprojectLayerVn2000 = useGisStore((s) => s.reprojectLayerVn2000);

  const [renamingId, setRenamingId] = useState<string | null>(null);
  const [renameDraft, setRenameDraft] = useState('');

  if (isSidebarCollapsed) {
    return (
      <button
        type="button"
        onClick={toggleSidebarCollapsed}
        className="absolute left-3 top-3 z-20 inline-flex h-10 items-center gap-2 rounded-lg border border-slate-600 bg-[#1B3449]/95 px-3 text-[13px] font-semibold text-slate-100 shadow-lg transition-colors hover:border-amber-400/60 hover:bg-slate-800 xl:hidden"
        data-tooltip="Mở lại bảng Quản lý lớp"
        data-tooltip-pos="right"
      >
        <Layers className="w-3.5 h-3.5 text-amber-400 shrink-0" />
        <span>Lớp dữ liệu</span>
        <span className="px-1.5 py-0.5 rounded bg-amber-500/15 border border-amber-400/35 text-xs leading-none font-mono font-bold text-amber-300">
          {layers.length}
        </span>
        <ChevronRight className="w-3.5 h-3.5 text-amber-300 shrink-0" />
      </button>
    );
  }

  const commitRename = (layerId: string) => {
    const trimmed = renameDraft.trim();
    if (trimmed) {
      recordHistory();
      updateLayerStyle(layerId, { name: trimmed });
    }
    setRenamingId(null);
  };

  return (
    <aside className="gis-sidebar-bg w-[280px] max-w-[84vw] h-full border-r border-slate-500/70 flex flex-col select-none shrink-0 z-20 shadow-xl shadow-black/20">
      {/* Header */}
      <div className="px-3 py-3 border-b border-slate-500/70 flex items-center justify-between gap-2 xl:hidden">
        <div className="flex items-center gap-1.5 min-w-0">
          <Layers className="w-4 h-4 text-amber-400 shrink-0" />
          <h2 className="text-sm font-semibold text-white truncate">
            Lớp dữ liệu
          </h2>
          <span className="px-1.5 py-0.5 rounded-md bg-slate-800 text-xs leading-none font-medium text-slate-300 shrink-0">
            {layers.length}
          </span>
        </div>

        <div className="flex items-center gap-0.5 shrink-0">
          {layers.length > 0 && (
            <button
              type="button"
              onClick={triggerZoomAllLayers}
              className="grid h-8 w-8 place-items-center rounded-md border border-slate-600/80 bg-slate-900/35 text-slate-300 transition-colors hover:border-amber-400/60 hover:bg-slate-800 hover:text-amber-300"
              title="Phóng tới tất cả lớp"
              aria-label="Phóng tới tất cả lớp"
            >
              <Maximize2 className="h-4 w-4" />
            </button>
          )}
          <button
            type="button"
            onClick={toggleSidebarCollapsed}
              className="grid h-8 w-8 place-items-center rounded-md border border-slate-600/80 bg-slate-900/35 text-slate-400 transition-colors hover:border-amber-400/60 hover:bg-slate-800 hover:text-white"
            aria-label="Thu gọn danh sách lớp"
          >
            <ChevronLeft className="h-4 w-4" />
          </button>
        </div>
      </div>

      {/* Layer List or Compact Empty State */}
      {layers.length === 0 ? (
        <div className="flex-1 overflow-y-auto p-3">
          <div
            onClick={onOpenFilePicker}
            role="button"
            tabIndex={0}
            onKeyDown={(e) => {
              if (e.key === 'Enter' || e.key === ' ') {
                e.preventDefault();
                onOpenFilePicker();
              }
            }}
            className="group rounded-xl border border-dashed border-slate-500/75 bg-slate-950/45 px-3 py-5 cursor-pointer transition-all hover:border-amber-400/65 hover:bg-slate-950/70"
          >
            <div className="flex flex-col items-center text-center">
              <div className="mb-2.5 grid h-9 w-9 place-items-center rounded-xl border border-amber-400/35 bg-amber-400/10 text-amber-400 shadow-sm transition-transform duration-200 group-hover:-translate-y-0.5 group-hover:border-amber-400/60 group-hover:bg-amber-400/15">
                <UploadCloud className="h-4 w-4" />
              </div>
              <p className="text-xs font-bold text-white">Chưa có lớp dữ liệu</p>
              <p className="mt-1.5 text-[11px] leading-relaxed text-slate-300/90">
                <span className="whitespace-nowrap">Kéo thả tệp vào bản đồ hoặc</span>
                <br />
                <span className="whitespace-nowrap font-semibold text-amber-300 group-hover:underline">
                  nhấn để chọn tệp
                </span>
              </p>
            </div>

            <div className="my-4 h-px bg-gradient-to-r from-transparent via-slate-600/80 to-transparent" />

            <div className="space-y-[18px] text-left">
              {SUPPORTED_FORMAT_GROUPS.map((group) => (
                <div key={group.label}>
                  <div className="mb-2 flex items-center gap-1.5">
                    <span className={`h-1.5 w-1.5 rounded-full ${group.dotClass}`} />
                    <p
                      className={`text-[10px] font-bold uppercase tracking-wider leading-none ${group.labelClass}`}
                    >
                      {group.label}
                    </p>
                  </div>
                  <div className="flex flex-wrap justify-center gap-x-1 gap-y-2">
                    {group.formats.map((format) => (
                      <span
                        key={format}
                        className={`inline-flex items-center justify-center rounded-md border px-[5px] py-1 text-center text-[9.5px] font-medium leading-none ${group.chipClass}`}
                      >
                        {format}
                      </span>
                    ))}
                  </div>
                </div>
              ))}
              <p className="border-t border-slate-800/90 pt-3.5 text-center text-[10px] leading-snug text-slate-400">
                Hỗ trợ bộ SHP kèm DBF · SHX · PRJ · CPG
              </p>
            </div>
          </div>
        </div>
      ) : (
        <div className="flex-1 overflow-y-auto p-2.5 space-y-2">
          {layers.map((layer, idx) => {
            const isActive = layer.id === activeLayerId;
            const filteredCount = filterLayerFeatures(layer).length;
            const isFiltered = filteredCount !== layer.stats.total;
            const isRenaming = renamingId === layer.id;
            const showFormatBadge = layer.format !== 'custom';
            const formatLabel = FORMAT_BADGE_LABELS[layer.format] || layer.format;
            const showReorder = layers.length > 1;
            const hasLeftBadges = showFormatBadge || showReorder;

            const nonZeroGeomParts = !layer.raster
              ? [
                  layer.stats.points > 0
                    ? { label: 'Điểm', unit: 'điểm', count: layer.stats.points }
                    : null,
                  layer.stats.lines > 0
                    ? { label: 'Đường', unit: 'đường', count: layer.stats.lines }
                    : null,
                  layer.stats.polygons > 0
                    ? { label: 'Vùng', unit: 'vùng', count: layer.stats.polygons }
                    : null,
                ].filter((x): x is { label: string; unit: string; count: number } => x !== null)
              : [];

            const countUnit =
              nonZeroGeomParts.length === 1 ? nonZeroGeomParts[0].unit : 'đối tượng';

            const geometrySummary =
              nonZeroGeomParts.length > 1 ? (
                <div className="flex items-center gap-1 text-[11px] text-slate-400 whitespace-nowrap min-w-0 overflow-hidden">
                  {nonZeroGeomParts.map((part, pIdx) => (
                    <React.Fragment key={part.label}>
                      {pIdx > 0 && <span className="text-slate-600">•</span>}
                      <span>
                        {part.label} <strong className="text-white">{part.count}</strong>
                      </span>
                    </React.Fragment>
                  ))}
                </div>
              ) : null;

            const inlineStatsOnRow2 = isActive && Boolean(geometrySummary) && !hasLeftBadges;

            return (
              <div
                key={layer.id}
                onClick={() => setActiveLayer(layer.id)}
                className={`relative overflow-hidden rounded-xl border p-2 transition-all cursor-pointer ${
                  isActive
                    ? 'bg-amber-500/[0.12] border-amber-400/75 shadow-md shadow-amber-950/25'
                    : 'bg-gis-850 border-gis-700 hover:bg-gis-800 hover:border-amber-400/40'
                }`}
              >
                {/* Row 1: Visibility, Color, Name, Quick Actions */}
                <div className="flex items-center justify-between gap-1">
                  <div className="flex items-center gap-1.5 min-w-0 flex-1">
                    <button
                      type="button"
                      onClick={(e) => {
                        e.stopPropagation();
                        toggleLayerVisibility(layer.id);
                      }}
                      className="text-slate-400 hover:text-white p-0.5 rounded hover:bg-gis-750 shrink-0 transition-colors"
                      data-tooltip={layer.visible ? 'Ẩn lớp này' : 'Hiện lớp này'}
                    >
                      {layer.visible ? (
                        <Eye className="w-3.5 h-3.5 text-amber-400" />
                      ) : (
                        <EyeOff className="w-3.5 h-3.5 text-slate-500" />
                      )}
                    </button>

                    {layer.raster ? (
                      <span
                        className="w-3.5 h-3.5 rounded bg-gradient-to-br from-amber-300 to-amber-500 border border-white/30 shrink-0"
                        data-tooltip={`Ảnh bản đồ Raster (${layer.raster.format.toUpperCase()})`}
                      />
                    ) : (
                      <input
                        type="color"
                        value={layer.color}
                        onClick={(e) => e.stopPropagation()}
                        onChange={(e) => updateLayerStyle(layer.id, { color: e.target.value })}
                        className="w-3.5 h-3.5 rounded cursor-pointer bg-transparent border-0 p-0 shrink-0"
                        data-tooltip="Đổi màu hiển thị của lớp"
                      />
                    )}

                    {isRenaming ? (
                      <input
                        type="text"
                        autoFocus
                        value={renameDraft}
                        onClick={(e) => e.stopPropagation()}
                        onChange={(e) => setRenameDraft(e.target.value)}
                        onBlur={() => commitRename(layer.id)}
                        onKeyDown={(e) => {
                          if (e.key === 'Enter') commitRename(layer.id);
                          if (e.key === 'Escape') setRenamingId(null);
                        }}
                        className="w-full bg-gis-950 border border-amber-400 rounded px-1.5 py-0.5 text-xs text-white outline-none"
                      />
                    ) : (
                      <span
                        onDoubleClick={(e) => {
                          e.stopPropagation();
                          setRenamingId(layer.id);
                          setRenameDraft(layer.name);
                        }}
                        className={`text-xs font-bold leading-snug truncate ${
                          isActive ? 'text-amber-200' : 'text-white'
                        }`}
                        data-tooltip={`${layer.name} (Nhấp đúp đổi tên)`}
                      >
                        {layer.name}
                      </span>
                    )}
                  </div>

                  <div className="flex items-center gap-0.5 shrink-0">
                    <button
                      type="button"
                      onClick={(e) => {
                        e.stopPropagation();
                        triggerZoomToLayer(layer.id);
                      }}
                      className="p-[3px] rounded text-slate-300 hover:text-amber-300 hover:bg-gis-750 transition-colors"
                    >
                      <Focus className="w-3 h-3" />
                    </button>

                    {!layer.raster && (
                      <button
                        type="button"
                        onClick={(e) => {
                          e.stopPropagation();
                          duplicateLayer(layer.id);
                        }}
                        className="p-[3px] rounded text-slate-400 hover:text-amber-300 hover:bg-gis-750 transition-colors"
                      >
                        <Copy className="w-3 h-3" />
                      </button>
                    )}

                    <button
                      type="button"
                      onClick={(e) => {
                        e.stopPropagation();
                        setRenamingId(layer.id);
                        setRenameDraft(layer.name);
                      }}
                      className="p-[3px] rounded text-slate-400 hover:text-white hover:bg-gis-750 transition-colors"
                    >
                      <Pencil className="w-3 h-3" />
                    </button>

                    <button
                      type="button"
                      onClick={(e) => {
                        e.stopPropagation();
                        removeLayer(layer.id);
                      }}
                      className="p-[3px] rounded text-slate-400 hover:text-rose-400 hover:bg-gis-750 transition-colors"
                    >
                      <Trash2 className="w-3 h-3" />
                    </button>
                  </div>
                </div>

                {/* Row 2: Compact Summary (Format / Reorder / Count) */}
                <div
                  className={`mt-1 flex items-center gap-1.5 text-xs ${
                    hasLeftBadges || inlineStatsOnRow2 ? 'justify-between' : 'pl-5'
                  }`}
                >
                  {hasLeftBadges ? (
                    <div className="flex items-center gap-1 min-w-0">
                      {showFormatBadge && (
                        <span className="px-1.5 py-0.5 rounded bg-[#1B2635] border border-amber-400/30 text-amber-300 text-[10.5px] leading-none font-mono font-bold uppercase">
                          {formatLabel}
                        </span>
                      )}

                      {showReorder && (
                        <div className="flex items-center bg-[#1B2635] border border-gis-600 rounded overflow-hidden">
                          <button
                            type="button"
                            disabled={idx === 0}
                            onClick={(e) => {
                              e.stopPropagation();
                              reorderLayer(layer.id, 'up');
                            }}
                            className="px-1 py-0.5 text-slate-300 hover:text-amber-300 hover:bg-gis-750 disabled:opacity-25"
                          >
                            <ArrowUp className="w-2.5 h-2.5" />
                          </button>
                          <button
                            type="button"
                            disabled={idx === layers.length - 1}
                            onClick={(e) => {
                              e.stopPropagation();
                              reorderLayer(layer.id, 'down');
                            }}
                            className="px-1 py-0.5 text-slate-300 hover:text-amber-300 hover:bg-gis-750 disabled:opacity-25"
                          >
                            <ArrowDown className="w-2.5 h-2.5" />
                          </button>
                        </div>
                      )}
                    </div>
                  ) : inlineStatsOnRow2 ? (
                    geometrySummary
                  ) : null}

                  <span className="text-[10.5px] text-slate-300 font-medium tabular-nums whitespace-nowrap shrink-0">
                    {layer.raster ? (
                      <span className="text-amber-300">
                        {layer.raster.tileCount} tiles • Z{layer.raster.minzoom}–{layer.raster.maxzoom}
                      </span>
                    ) : isFiltered ? (
                      <span className="text-amber-300">
                        {filteredCount}/{layer.stats.total} {countUnit}
                      </span>
                    ) : (
                      <span className={isActive ? 'text-slate-200' : 'text-slate-400'}>
                        {layer.stats.total} {countUnit}
                      </span>
                    )}
                  </span>
                </div>

                {/* Row 3: Expanded Controls for Active Layer */}
                {isActive && (
                  <div
                    onClick={(e) => e.stopPropagation()}
                    className="mt-1.5 pt-1.5 border-t border-amber-400/20 space-y-1.5 cursor-default"
                  >
                    {!layer.raster && hasLeftBadges && geometrySummary}

                    {/* Opacity Slider */}
                    <div className="flex items-center gap-1.5">
                      <Sliders className="w-3 h-3 text-amber-400 shrink-0" />
                      <span className="text-xs text-slate-300 w-11 shrink-0 whitespace-nowrap">
                        Độ đậm
                      </span>
                      <input
                        type="range"
                        min={0.1}
                        max={1}
                        step={0.05}
                        value={layer.opacity}
                        onChange={(e) =>
                          updateLayerStyle(layer.id, { opacity: parseFloat(e.target.value) })
                        }
                        className="flex-1 min-w-0 accent-amber-400 h-1 bg-[#1B2635] rounded-lg cursor-pointer"
                      />
                      <span className="text-xs font-mono font-bold text-amber-300 w-8 shrink-0 text-right">
                        {Math.round(layer.opacity * 100)}%
                      </span>
                    </div>

                    {/* Per-Layer VN-2000 Central Meridian Searchable Switcher */}
                    {layer.vn2000Meta && (
                      <div className="flex items-center gap-1.5">
                        <Globe2 className="w-3 h-3 text-amber-400 shrink-0" />
                        <span className="text-xs text-slate-300 w-11 shrink-0 whitespace-nowrap">
                          Hệ KTT
                        </span>
                        <Vn2000Select
                          variant="layer"
                          value={
                            layer.vn2000Meta.presetId ||
                            VN2000_PRESETS.find(
                              (p) =>
                                p.zoneDegrees === layer.vn2000Meta?.zoneDegrees &&
                                Math.abs(p.centralMeridian - (layer.vn2000Meta?.centralMeridian ?? 0)) < 1e-4
                            )?.id ||
                            ''
                          }
                          fallbackLabel={`${formatMeridianDms(layer.vn2000Meta.centralMeridian)} / ${layer.vn2000Meta.zoneDegrees}°`}
                          onChange={(presetId) => reprojectLayerVn2000(layer.id, presetId)}
                          showTooltip={false}
                        />
                      </div>
                    )}

                    {/* Map Label Selector */}
                    {!layer.raster && layer.fields.length > 0 && (
                      <div className="flex items-center gap-1.5">
                        <Tag className="w-3 h-3 text-amber-400 shrink-0" />
                        <span className="text-xs text-slate-300 w-11 shrink-0 whitespace-nowrap">
                          Nhãn
                        </span>
                        <select
                          value={layer.labelField || ''}
                          onChange={(e) =>
                            updateLayerStyle(layer.id, {
                              labelField: e.target.value ? e.target.value : null,
                            })
                          }
                          className="flex-1 min-w-0 bg-[#1B2635] border border-gis-600 focus:border-amber-400 rounded-md px-1.5 py-0.5 text-xs text-white outline-none focus-visible:outline-none cursor-pointer"
                        >
                          <option value="">Không hiện nhãn</option>
                          {layer.fields.map((fld) => (
                            <option key={fld} value={fld}>
                              {fld}
                            </option>
                          ))}
                        </select>
                      </div>
                    )}
                  </div>
                )}
              </div>
            );
          })}
        </div>
      )}

    </aside>
  );
};

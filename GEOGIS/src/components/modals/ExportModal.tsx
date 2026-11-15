import React, { useEffect, useMemo, useState } from 'react';
import { Check, Download, X } from 'lucide-react';
import { useGisStore, filterLayerFeatures } from '../../store/useGisStore';
import {
  exportLayersData,
  type DxfExportCrsOptions,
  type ExportFormatId,
} from '../../services/exporters/exportService';
import { findPresetForParams, VN2000_PRESETS } from '../../services/crs/vn2000Service';
import { Vn2000Select } from '../common/Vn2000Select';

const ALL_VISIBLE_VALUE = '__ALL_VISIBLE__';
const ALL_LAYERS_VALUE = '__ALL_LAYERS__';

const EXPORT_FORMATS: {
  id: ExportFormatId;
  name: string;
  ext: string;
}[] = [
  { id: 'geojson', name: 'GeoJSON', ext: '.geojson' },
  { id: 'shapefile', name: 'Shapefile', ext: '.zip' },
  { id: 'gpkg', name: 'GeoPackage', ext: '.gpkg' },
  { id: 'kml', name: 'KML', ext: '.kml' },
  { id: 'kmz', name: 'KMZ', ext: '.kmz' },
  { id: 'excel', name: 'Excel', ext: '.xlsx' },
  { id: 'csv', name: 'CSV', ext: '.csv' },
  { id: 'gpx', name: 'GPX', ext: '.gpx' },
  { id: 'dxf', name: 'AutoCAD', ext: '.dxf' },
];

export const ExportModal: React.FC = () => {
  const isExportModalOpen = useGisStore((s) => s.isExportModalOpen);
  const setExportModalOpen = useGisStore((s) => s.setExportModalOpen);
  const layers = useGisStore((s) => s.layers);
  const activeLayerId = useGisStore((s) => s.activeLayerId);
  const activeVn2000PresetId = useGisStore((s) => s.activeVn2000PresetId);
  const showToast = useGisStore((s) => s.showToast);

  const [selectedLayerId, setSelectedLayerId] = useState<string>('');
  const [selectedFormat, setSelectedFormat] = useState<ExportFormatId>('geojson');
  const [dxfCrsMode, setDxfCrsMode] = useState<'vn2000' | 'wgs84'>('vn2000');
  const [dxfPresetId, setDxfPresetId] = useState<string>(activeVn2000PresetId);
  const [onlyFiltered, setOnlyFiltered] = useState<boolean>(true);
  const [isExporting, setIsExporting] = useState<boolean>(false);

  const vectorLayers = useMemo(() => layers.filter((l) => !l.raster), [layers]);

  useEffect(() => {
    if (isExportModalOpen && vectorLayers.length > 0) {
      const validActive = vectorLayers.find((l) => l.id === activeLayerId);
      const initialLayer = validActive ?? vectorLayers[0];
      setSelectedLayerId(initialLayer.id);

      const meta = initialLayer.vn2000Meta;
      const matchedPresetId =
        meta?.presetId ??
        (meta ? findPresetForParams(meta.centralMeridian, meta.zoneDegrees)?.id : undefined) ??
        activeVn2000PresetId;
      setDxfPresetId(matchedPresetId);
    }
  }, [isExportModalOpen, activeLayerId, vectorLayers, activeVn2000PresetId]);

  useEffect(() => {
    if (!isExportModalOpen) return;
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape' && !isExporting) {
        setExportModalOpen(false);
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [isExportModalOpen, isExporting, setExportModalOpen]);

  const visibleLayers = useMemo(
    () => vectorLayers.filter((l) => l.visible),
    [vectorLayers]
  );

  const targetLayers = useMemo(() => {
    if (vectorLayers.length === 0) return [];
    if (selectedLayerId === ALL_VISIBLE_VALUE && visibleLayers.length > 0) {
      return visibleLayers;
    }
    if (selectedLayerId === ALL_LAYERS_VALUE) {
      return vectorLayers;
    }
    const single = vectorLayers.find((l) => l.id === selectedLayerId) || vectorLayers[0];
    return single ? [single] : [];
  }, [vectorLayers, visibleLayers, selectedLayerId]);

  const totalCount = useMemo(
    () => targetLayers.reduce((acc, l) => acc + l.stats.total, 0),
    [targetLayers]
  );

  const filteredCount = useMemo(
    () => targetLayers.reduce((acc, l) => acc + filterLayerFeatures(l).length, 0),
    [targetLayers]
  );

  if (!isExportModalOpen || vectorLayers.length === 0 || targetLayers.length === 0) return null;

  const effectiveSelectValue =
    selectedLayerId === ALL_VISIBLE_VALUE && visibleLayers.length > 1
      ? ALL_VISIBLE_VALUE
      : selectedLayerId === ALL_LAYERS_VALUE && vectorLayers.length > 1
      ? ALL_LAYERS_VALUE
      : targetLayers[0].id;

  const handleExport = async () => {
    setIsExporting(true);
    try {
      const dxfCrs: DxfExportCrsOptions | undefined =
        selectedFormat === 'dxf'
          ? dxfCrsMode === 'vn2000'
            ? { mode: 'vn2000', presetId: dxfPresetId }
            : { mode: 'wgs84' }
          : undefined;

      await exportLayersData({
        layers: targetLayers,
        format: selectedFormat,
        onlyFiltered,
        dxfCrs,
      });
      const fmtInfo = EXPORT_FORMATS.find((f) => f.id === selectedFormat);
      const dxfPreset =
        selectedFormat === 'dxf' && dxfCrsMode === 'vn2000'
          ? VN2000_PRESETS.find((p) => p.id === dxfPresetId)
          : undefined;
      const crsNote =
        selectedFormat === 'dxf'
          ? dxfCrsMode === 'vn2000'
            ? ` (Hệ VN-2000 mét${dxfPreset ? ` • ${dxfPreset.province} ${dxfPreset.meridianDms}` : ''})`
            : ' (Hệ địa lý WGS84 độ thập phân)'
          : '';
      showToast(
        'success',
        `Đã xuất thành công ${onlyFiltered ? filteredCount : totalCount} đối tượng sang định dạng ${fmtInfo?.name || selectedFormat.toUpperCase()}${crsNote}.`
      );
      setExportModalOpen(false);
    } catch (err: any) {
      showToast('error', err?.message || 'Có lỗi xảy ra khi đóng gói file xuất.');
    } finally {
      setIsExporting(false);
    }
  };

  const exportCount = onlyFiltered ? filteredCount : totalCount;

  return (
    <div
      className="fixed inset-0 z-50 bg-black/70 flex items-center justify-center p-3"
      onClick={() => !isExporting && setExportModalOpen(false)}
    >
      <div
        className="bg-[#182230] border border-[#2B3950] rounded-xl w-full max-w-[480px] shadow-2xl shadow-black/75 overflow-hidden flex flex-col max-h-[90vh]"
        onClick={(e) => e.stopPropagation()}
      >
        {/* Header */}
        <div className="px-3 py-2 bg-[#131B27] border-b border-[#253246] flex items-center justify-between">
          <div className="flex items-center gap-1.5">
            <Download className="w-3.5 h-3.5 text-amber-400 shrink-0" />
            <h3 className="text-xs font-bold text-white">Xuất dữ liệu</h3>
          </div>
          <button
            type="button"
            onClick={() => setExportModalOpen(false)}
            className="p-0.5 rounded text-slate-400 hover:text-white hover:bg-[#253246] transition-colors"
            aria-label="Đóng"
          >
            <X className="w-3.5 h-3.5" />
          </button>
        </div>

        {/* Body */}
        <div className="flex-1 overflow-y-auto p-2.5 space-y-2">
          {/* Layer Selection */}
          <div>
            <label className="block text-[11px] font-semibold text-slate-300 mb-1">
              Lớp dữ liệu
            </label>
            <select
              value={effectiveSelectValue}
              onChange={(e) => {
                const nextId = e.target.value;
                setSelectedLayerId(nextId);
                const chosenLayer = vectorLayers.find((l) => l.id === nextId);
                if (chosenLayer?.vn2000Meta) {
                  const meta = chosenLayer.vn2000Meta;
                  const matched =
                    meta.presetId ??
                    findPresetForParams(meta.centralMeridian, meta.zoneDegrees)?.id;
                  if (matched) setDxfPresetId(matched);
                }
              }}
              className="w-full h-7 bg-[#131B27] border border-[#2B3950] rounded-md px-2 text-[11px] text-white outline-none focus:border-amber-400/80 transition-colors cursor-pointer"
            >
              {visibleLayers.length > 1 && (
                <option value={ALL_VISIBLE_VALUE}>
                  Gộp các lớp đang bật ({visibleLayers.length} lớp •{' '}
                  {visibleLayers.reduce((s, l) => s + l.stats.total, 0)} đối tượng)
                </option>
              )}
              {vectorLayers.length > 1 && visibleLayers.length !== vectorLayers.length && (
                <option value={ALL_LAYERS_VALUE}>
                  Gộp toàn bộ dự án ({vectorLayers.length} lớp •{' '}
                  {vectorLayers.reduce((s, l) => s + l.stats.total, 0)} đối tượng)
                </option>
              )}
              {vectorLayers.map((l) => (
                <option key={l.id} value={l.id}>
                  {l.name} ({l.stats.total} đối tượng)
                </option>
              ))}
            </select>
          </div>

          {/* Filter toggle */}
          {filteredCount < totalCount && (
            <label className="flex items-center gap-1.5 px-2 py-1 rounded-md bg-amber-500/[0.12] border border-amber-400/40 text-[11px] text-amber-200 cursor-pointer">
              <input
                type="checkbox"
                checked={onlyFiltered}
                onChange={(e) => setOnlyFiltered(e.target.checked)}
                className="accent-amber-400 rounded w-3 h-3"
              />
              <span>
                Chỉ xuất đối tượng đang lọc (<strong>{filteredCount}</strong>/{totalCount})
              </span>
            </label>
          )}

          {/* Format Grid */}
          <div>
            <label className="block text-[11px] font-semibold text-slate-300 mb-1">
              Định dạng
            </label>

            <div className="grid grid-cols-3 gap-1">
              {EXPORT_FORMATS.map((fmt) => {
                const active = selectedFormat === fmt.id;
                return (
                  <button
                    key={fmt.id}
                    type="button"
                    onClick={() => setSelectedFormat(fmt.id)}
                    className={`px-2 py-1.5 rounded-md border text-left transition-colors flex items-center justify-between gap-1 cursor-pointer ${
                      active
                        ? 'bg-amber-400/15 border-amber-400 text-white shadow-sm'
                        : 'bg-[#1F2B3D] border-[#2B3950] hover:bg-[#26354B] hover:border-amber-400/45 text-slate-200'
                    }`}
                  >
                    <span className="text-[11px] font-semibold whitespace-nowrap">{fmt.name}</span>
                    <span className="flex items-center gap-0.5 shrink-0">
                      <span
                        className={`text-[9.5px] font-mono ${
                          active ? 'text-amber-300 font-bold' : 'text-slate-400'
                        }`}
                      >
                        {fmt.ext}
                      </span>
                      {active && <Check className="w-3 h-3 text-amber-400 shrink-0" />}
                    </span>
                  </button>
                );
              })}
            </div>
          </div>

          {/* DXF Coordinate System Options */}
          {selectedFormat === 'dxf' && (
            <div className="p-2 rounded-md bg-[#131B27] border border-amber-400/35 space-y-1.5">
              <div className="flex items-center justify-between gap-2">
                <span className="text-[11px] font-semibold text-slate-300">Hệ tọa độ CAD</span>
                <div className="inline-flex rounded bg-[#1C2636] p-0.5 border border-[#2B3950]">
                  <button
                    type="button"
                    onClick={() => setDxfCrsMode('vn2000')}
                    className={`px-2 py-0.5 rounded text-[10.5px] font-semibold transition-colors ${
                      dxfCrsMode === 'vn2000'
                        ? 'bg-amber-400 text-slate-950 font-bold'
                        : 'text-slate-300 hover:text-white'
                    }`}
                  >
                    VN-2000 (Mét)
                  </button>
                  <button
                    type="button"
                    onClick={() => setDxfCrsMode('wgs84')}
                    className={`px-2 py-0.5 rounded text-[10.5px] font-semibold transition-colors ${
                      dxfCrsMode === 'wgs84'
                        ? 'bg-amber-400 text-slate-950 font-bold'
                        : 'text-slate-300 hover:text-white'
                    }`}
                  >
                    WGS84 (Độ)
                  </button>
                </div>
              </div>

              {dxfCrsMode === 'vn2000' && (
                <div className="flex items-center gap-2">
                  <span className="text-[11px] text-slate-400 shrink-0">Kinh tuyến trục</span>
                  <div className="flex-1 min-w-0">
                    <Vn2000Select
                      variant="layer"
                      value={dxfPresetId}
                      onChange={setDxfPresetId}
                      showTooltip={false}
                    />
                  </div>
                </div>
              )}
            </div>
          )}
        </div>

        {/* Footer */}
        <div className="px-3 py-2 bg-[#131B27] border-t border-[#253246] flex items-center justify-between gap-2">
          <span className="text-[11px] text-slate-400">
            <strong className="text-white font-bold">{exportCount}</strong> đối tượng
            {targetLayers.length > 1 ? (
              <span className="text-amber-300 font-semibold"> • {targetLayers.length} lớp</span>
            ) : null}
          </span>

          <button
            type="button"
            disabled={isExporting || exportCount === 0}
            onClick={handleExport}
            className="inline-flex h-7 items-center gap-1 px-3 rounded-md bg-amber-400 hover:bg-amber-300 disabled:opacity-50 text-slate-950 text-[11px] font-bold shadow-sm transition-colors"
          >
            <Download className="w-3 h-3 stroke-[2.4]" />
            <span>{isExporting ? 'Đang xuất...' : 'Tải xuống'}</span>
          </button>
        </div>
      </div>
    </div>
  );
};

import React from 'react';
import {
  Check,
  CircleDot,
  CornerUpLeft,
  FilePlus2,
  GitCommitHorizontal,
  LocateFixed,
  Magnet,
  MousePointer,
  Move,
  Pentagon,
  Ruler,
  Scaling,
  X,
} from 'lucide-react';
import { useGisStore } from '../../store/useGisStore';
import type { ActiveTool } from '../../types/gis';

interface DrawToolbarProps {
  draftCoordsCount: number;
  liveMeasurement: string | null;
  locatingGps: boolean;
  onLocateGps: () => void;
  onUndoLastDraftPoint: () => void;
  onFinishDraft: () => void;
  onCancelDraft: () => void;
}

export const DrawToolbar: React.FC<DrawToolbarProps> = ({
  draftCoordsCount,
  liveMeasurement,
  locatingGps,
  onLocateGps,
  onUndoLastDraftPoint,
  onFinishDraft,
  onCancelDraft,
}) => {
  const activeTool = useGisStore((s) => s.activeTool);
  const setActiveTool = useGisStore((s) => s.setActiveTool);
  const snappingEnabled = useGisStore((s) => s.snappingEnabled);
  const toggleSnapping = useGisStore((s) => s.toggleSnapping);
  const selectedFeatureId = useGisStore((s) => s.selectedFeatureId);
  const createNewDrawingLayer = useGisStore((s) => s.createNewDrawingLayer);

  const tools: {
    id: ActiveTool;
    label: string;
    icon: React.ReactNode;
  }[] = [
    {
      id: 'select',
      label: 'Chọn',
      icon: <MousePointer className="w-3 h-3 shrink-0" />,
    },
    {
      id: 'draw_point',
      label: 'Vẽ Điểm',
      icon: <CircleDot className="w-3 h-3 shrink-0" />,
    },
    {
      id: 'draw_line',
      label: 'Vẽ Đường',
      icon: <GitCommitHorizontal className="w-3 h-3 shrink-0" />,
    },
    {
      id: 'draw_polygon',
      label: 'Vẽ Vùng',
      icon: <Pentagon className="w-3 h-3 shrink-0" />,
    },
    {
      id: 'edit_vertices',
      label: 'Sửa Đỉnh',
      icon: <Move className="w-3 h-3 shrink-0" />,
    },
    {
      id: 'measure_distance',
      label: 'Đo Dài',
      icon: <Ruler className="w-3 h-3 shrink-0" />,
    },
    {
      id: 'measure_area',
      label: 'Đo Vùng',
      icon: <Scaling className="w-3 h-3 shrink-0" />,
    },
  ];

  const isMultiPointTool =
    activeTool === 'draw_line' ||
    activeTool === 'draw_polygon' ||
    activeTool === 'measure_distance' ||
    activeTool === 'measure_area';

  const minPointsNeeded =
    activeTool === 'draw_polygon' || activeTool === 'measure_area' ? 3 : 2;

  return (
    <div className="flex flex-row-reverse items-start gap-1.5 max-h-full pointer-events-none">
      {/* Compact Vertical CAD/GIS Tool Strip on Right Side — gis.vn STUDIO Gold Theme */}
      <div className="pointer-events-auto max-h-full overflow-y-auto rounded-lg border border-slate-700/80 bg-slate-950/90 p-1 shadow-xl shadow-black/40 backdrop-blur-md whitespace-nowrap shrink-0">
        <div className="space-y-0.5">
          {tools.map((tool) => {
            const isActive = activeTool === tool.id;
            return (
              <button
                key={tool.id}
                type="button"
                onClick={() => {
                  onCancelDraft();
                  setActiveTool(tool.id);
                }}
                className={`flex h-6 w-full items-center justify-start gap-1.5 rounded-md border px-1.5 text-[11px] leading-none transition-colors whitespace-nowrap shrink-0 ${
                  isActive
                    ? 'border-amber-300/60 bg-amber-400 text-slate-950 font-bold shadow-sm'
                    : 'border-transparent text-slate-200 font-medium hover:bg-slate-800/90 hover:text-white'
                }`}
              >
                {tool.icon}
                <span>{tool.label}</span>
              </button>
            );
          })}
        </div>

        <div className="my-1 h-px bg-slate-800" />

        {/* Compact utility actions (Snapping + GPS) */}
        <div className="grid grid-cols-2 gap-1">
          <button
            type="button"
            onClick={toggleSnapping}
            className={`flex h-6 w-full items-center justify-center rounded border transition-colors ${
              snappingEnabled
                ? 'bg-amber-500/20 border-amber-400/65 text-amber-300 shadow-[0_0_10px_rgba(245,158,11,0.18)]'
                : 'bg-slate-900/90 border-slate-700/80 text-slate-300 hover:text-amber-300 hover:border-amber-400/45 hover:bg-slate-800'
            }`}
            title={
              snappingEnabled
                ? 'Bắt dính đỉnh & cạnh (Đang bật)'
                : 'Bắt dính đỉnh & cạnh (Đang tắt)'
            }
            aria-label="Bật hoặc tắt bắt dính"
          >
            <Magnet className="w-3 h-3" />
          </button>

          <button
            type="button"
            onClick={onLocateGps}
            className={`flex h-6 w-full items-center justify-center rounded border transition-colors ${
              locatingGps
                ? 'bg-amber-500/25 border-amber-400/60 text-amber-300 animate-pulse'
                : 'bg-slate-900/90 border-slate-700/80 text-slate-300 hover:text-amber-300 hover:border-amber-400/45 hover:bg-slate-800'
            }`}
            title="Định vị vị trí của bạn"
            aria-label="Định vị vị trí của bạn"
          >
            <LocateFixed className="w-3 h-3" />
          </button>
        </div>

        <button
          key="create-layer-btn"
          type="button"
          onClick={() => {
            createNewDrawingLayer(`Lớp Bản Vẽ #${useGisStore.getState().layers.length + 1}`);
          }}
          className="mt-1 inline-flex h-6 w-full items-center justify-center gap-1 rounded-md border border-slate-700/80 bg-slate-900/90 px-2 text-[11px] leading-none font-semibold text-slate-100 transition-colors hover:bg-slate-800 hover:border-amber-400/60 hover:text-amber-200 whitespace-nowrap shrink-0"
        >
          <FilePlus2 className="w-3 h-3 text-amber-400 shrink-0" />
          <span>Tạo lớp mới</span>
        </button>
      </div>

      {/* Active Drawing / Measurement Banner (shown beside the vertical toolbar) */}
      {isMultiPointTool && (
        <div className="pointer-events-auto bg-slate-950/90 backdrop-blur-md border border-amber-400/55 rounded-lg px-2 py-1 flex flex-wrap items-center justify-end gap-2 text-[11px] text-slate-100 shadow-xl shadow-black/40 max-w-[calc(100vw-9.5rem)]">
          <span className="whitespace-nowrap">
            <strong className="text-amber-300 font-bold">{draftCoordsCount}</strong> đỉnh
          </span>

          {liveMeasurement && (
            <>
              <span className="text-slate-700 hidden sm:inline">|</span>
              <span className="font-mono text-amber-300 font-semibold whitespace-nowrap">
                {liveMeasurement}
              </span>
            </>
          )}

          <div className="flex items-center gap-1 ml-0.5">
            <button
              type="button"
              disabled={draftCoordsCount === 0}
              onClick={onUndoLastDraftPoint}
              className="flex items-center gap-1 px-2 py-0.5 rounded-md bg-slate-900 hover:bg-slate-800 border border-slate-700 disabled:opacity-35 text-slate-200 text-[11px] whitespace-nowrap transition-colors"
              data-tooltip="Xóa đỉnh vừa chấm gần nhất (Backspace)"
              data-tooltip-pos="bottom"
            >
              <CornerUpLeft className="w-3 h-3" />
              <span>Lùi</span>
            </button>

            <button
              type="button"
              disabled={draftCoordsCount < minPointsNeeded}
              onClick={onFinishDraft}
              className="flex items-center gap-1 px-2 py-0.5 rounded-md bg-gradient-to-r from-amber-400 via-amber-500 to-amber-500 hover:from-amber-300 hover:to-amber-400 disabled:opacity-40 text-slate-950 text-[11px] font-extrabold shadow-sm whitespace-nowrap transition-all"
              data-tooltip="Kết thúc vẽ đối tượng (Enter / Nhấp đúp)"
              data-tooltip-pos="bottom"
            >
              <Check className="w-3 h-3" />
              <span>Hoàn tất</span>
            </button>

            <button
              type="button"
              onClick={onCancelDraft}
              className="flex items-center gap-1 px-2 py-0.5 rounded-md bg-slate-900 hover:bg-slate-800 border border-slate-700 text-slate-200 text-[11px] whitespace-nowrap transition-colors"
              data-tooltip="Hủy thao tác (Esc)"
              data-tooltip-pos="bottom"
            >
              <X className="w-3 h-3" />
              <span>Hủy</span>
            </button>
          </div>
        </div>
      )}

      {activeTool === 'edit_vertices' && (
        <div className="pointer-events-auto bg-slate-950/90 backdrop-blur-md border border-amber-400/55 rounded-lg px-2 py-1 text-[11px] text-amber-200 shadow-xl shadow-black/40 max-w-[calc(100vw-9.5rem)] leading-snug">
          {selectedFeatureId
            ? '💡 Kéo chốt vàng để dời đỉnh • Kéo chấm trắng giữa cạnh để chèn đỉnh • Chuột phải vào đỉnh để xóa'
            : '💡 Hãy click chọn một đối tượng trên bản đồ trước để hiển thị các đỉnh cần chỉnh sửa.'}
        </div>
      )}
    </div>
  );
};

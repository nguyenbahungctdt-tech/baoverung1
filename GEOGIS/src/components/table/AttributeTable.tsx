import React, { useEffect, useMemo, useRef, useState } from 'react';
import {
  ArrowDown,
  ArrowUp,
  ArrowUpDown,
  ChevronDown,
  ChevronLeft,
  ChevronRight,
  Crosshair,
  Edit3,
  GripHorizontal,
  Maximize2,
  Minimize2,
  Pencil,
  Trash2,
  X,
} from 'lucide-react';
import { useGisStore, filterLayerFeatures } from '../../store/useGisStore';
import { FilterBar } from './FilterBar';

const PAGE_SIZE = 100;

function compareValues(a: any, b: any, dir: 'asc' | 'desc'): number {
  const aEmpty = a === null || a === undefined || a === '';
  const bEmpty = b === null || b === undefined || b === '';
  if (aEmpty && bEmpty) return 0;
  if (aEmpty) return 1; // Always push empty cells to bottom
  if (bEmpty) return -1;

  const numA = typeof a === 'number' ? a : Number(String(a).trim());
  const numB = typeof b === 'number' ? b : Number(String(b).trim());
  const bothNumeric =
    !Number.isNaN(numA) &&
    !Number.isNaN(numB) &&
    String(a).trim() !== '' &&
    String(b).trim() !== '';

  let cmp = 0;
  if (bothNumeric) {
    cmp = numA - numB;
  } else {
    cmp = String(a).localeCompare(String(b), 'vi', {
      numeric: true,
      sensitivity: 'base',
    });
  }
  return dir === 'asc' ? cmp : -cmp;
}

export const AttributeTable: React.FC = () => {
  const layers = useGisStore((s) => s.layers);
  const activeLayerId = useGisStore((s) => s.activeLayerId);
  const selectedFeatureId = useGisStore((s) => s.selectedFeatureId);
  const isAttributeTableOpen = useGisStore((s) => s.isAttributeTableOpen);
  const attributeTableHeight = useGisStore((s) => s.attributeTableHeight);

  const setActiveLayer = useGisStore((s) => s.setActiveLayer);
  const setAttributeTableOpen = useGisStore((s) => s.setAttributeTableOpen);
  const setAttributeTableHeight = useGisStore((s) => s.setAttributeTableHeight);
  const setSelectedFeature = useGisStore((s) => s.setSelectedFeature);
  const updateFeatureProperty = useGisStore((s) => s.updateFeatureProperty);
  const addFieldToLayer = useGisStore((s) => s.addFieldToLayer);
  const renameFieldInLayer = useGisStore((s) => s.renameFieldInLayer);
  const removeFieldFromLayer = useGisStore((s) => s.removeFieldFromLayer);
  const deleteFeature = useGisStore((s) => s.deleteFeature);

  const [editingCell, setEditingCell] = useState<{
    featureId: string;
    field: string;
    value: string;
  } | null>(null);

  const [renamingField, setRenamingField] = useState<{
    oldName: string;
    newName: string;
  } | null>(null);

  const [sortConfig, setSortConfig] = useState<{
    field: string;
    dir: 'asc' | 'desc';
  } | null>(null);

  const [page, setPage] = useState(0);
  const selectedRowRef = useRef<HTMLTableRowElement | null>(null);

  const activeLayer = useMemo(
    () => layers.find((l) => l.id === activeLayerId) || layers[0] || null,
    [layers, activeLayerId]
  );

  const sortedFilteredFeatures = useMemo(() => {
    if (!activeLayer) return [];
    const base = filterLayerFeatures(activeLayer);
    if (!sortConfig) return base;

    const { field, dir } = sortConfig;
    return [...base].sort((fa, fb) => {
      const va = field === '__geom__' ? fa.geometry?.type : fa.properties?.[field];
      const vb = field === '__geom__' ? fb.geometry?.type : fb.properties?.[field];
      return compareValues(va, vb, dir);
    });
  }, [activeLayer, sortConfig]);

  // Auto-jump to page containing selectedFeatureId when user clicks on map
  useEffect(() => {
    if (!isAttributeTableOpen || !selectedFeatureId || sortedFilteredFeatures.length === 0) {
      return;
    }
    const idx = sortedFilteredFeatures.findIndex((f) => f.id === selectedFeatureId);
    if (idx >= 0) {
      const targetPage = Math.floor(idx / PAGE_SIZE);
      setPage(targetPage);
      requestAnimationFrame(() => {
        selectedRowRef.current?.scrollIntoView({ behavior: 'smooth', block: 'nearest' });
      });
    }
  }, [selectedFeatureId, isAttributeTableOpen, sortedFilteredFeatures]);

  const totalPages = Math.max(1, Math.ceil(sortedFilteredFeatures.length / PAGE_SIZE));
  const currentPage = Math.min(page, totalPages - 1);
  const visibleRows = useMemo(
    () => sortedFilteredFeatures.slice(currentPage * PAGE_SIZE, (currentPage + 1) * PAGE_SIZE),
    [sortedFilteredFeatures, currentPage]
  );

  if (!isAttributeTableOpen || !activeLayer) return null;

  const commitCellEdit = () => {
    if (!editingCell) return;
    const raw = editingCell.value.trim();
    const numVal = Number(raw);
    const finalVal =
      raw !== '' && !Number.isNaN(numVal) && /^-?\d+(\.\d+)?$/.test(raw)
        ? numVal
        : editingCell.value;

    updateFeatureProperty(activeLayer.id, editingCell.featureId, editingCell.field, finalVal);
    setEditingCell(null);
  };

  const commitFieldRename = () => {
    if (!renamingField) return;
    const cleanNew = renamingField.newName.trim();
    if (cleanNew && cleanNew !== renamingField.oldName) {
      renameFieldInLayer(activeLayer.id, renamingField.oldName, cleanNew);
      if (sortConfig?.field === renamingField.oldName) {
        setSortConfig({ field: cleanNew, dir: sortConfig.dir });
      }
    }
    setRenamingField(null);
  };

  const toggleSortField = (field: string) => {
    setSortConfig((prev) => {
      if (!prev || prev.field !== field) return { field, dir: 'asc' };
      if (prev.dir === 'asc') return { field, dir: 'desc' };
      return null;
    });
  };

  const handleStartResize = (e: React.MouseEvent) => {
    e.preventDefault();
    const startY = e.clientY;
    const startHeight = attributeTableHeight;

    const onMouseMove = (moveEvent: MouseEvent) => {
      const deltaY = startY - moveEvent.clientY;
      const maxAllowed = Math.max(260, window.innerHeight - 130);
      setAttributeTableHeight(Math.min(maxAllowed, Math.max(180, startHeight + deltaY)));
    };

    const onMouseUp = () => {
      window.removeEventListener('mousemove', onMouseMove);
      window.removeEventListener('mouseup', onMouseUp);
    };

    window.addEventListener('mousemove', onMouseMove);
    window.addEventListener('mouseup', onMouseUp);
  };

  const isMaximized = attributeTableHeight >= 480;

  return (
    <div
      style={{ height: `${attributeTableHeight}px` }}
      className="bg-[#202B3B] border-t border-[#253246] flex flex-col select-none z-20 shrink-0 shadow-[0_-10px_30px_rgba(8,12,20,0.6)] relative"
    >
      {/* Drag Resize Top Handle */}
      <div
        onMouseDown={handleStartResize}
        data-tooltip="Kéo lên / xuống để thay đổi chiều cao bảng thuộc tính"
        className="h-2 bg-[#1A2432] hover:bg-amber-500/25 cursor-ns-resize flex items-center justify-center border-b border-[#253246] transition-all shrink-0 group"
      >
        <GripHorizontal className="w-4 h-3 text-slate-500 group-hover:text-amber-300" />
      </div>

      {/* Header Bar with Layer Tabs */}
      <div className="px-2.5 py-1 gis-header-bg border-b border-[#253246] flex items-center justify-between gap-2 shrink-0">
        <div className="flex items-center gap-1.5 overflow-x-auto">
          {layers.map((l) => {
            const isTabActive = l.id === activeLayer.id;
            return (
              <button
                key={l.id}
                onClick={() => {
                  setActiveLayer(l.id);
                  setSortConfig(null);
                  setPage(0);
                }}
                className={`px-2.5 py-1 rounded-lg text-xs font-semibold flex items-center gap-1.5 shrink-0 transition-all border ${
                  isTabActive
                    ? 'bg-amber-500/[0.14] text-white border-amber-400/70 shadow-sm'
                    : 'bg-[#1B2635] border-[#263347] text-slate-300 hover:text-white hover:bg-[#2C3B52]'
                }`}
              >
                <span
                  className="w-2 h-2 rounded-full shrink-0 ring-1 ring-white/30"
                  style={{ backgroundColor: l.color }}
                />
                <span className="max-w-[180px] leading-snug truncate">{l.name}</span>
                <span
                  className={`text-[11px] font-mono ${
                    isTabActive ? 'text-amber-300 font-bold' : 'text-slate-400'
                  }`}
                >
                  {l.stats.total}
                </span>
              </button>
            );
          })}
        </div>

        <div className="flex items-center gap-1 shrink-0">
          <button
            onClick={() =>
              setAttributeTableHeight(
                isMaximized ? 310 : Math.min(540, window.innerHeight - 150)
              )
            }
            className="p-1 rounded-md hover:bg-[#2C3B52] text-slate-300 hover:text-amber-300 transition-colors"
            data-tooltip={isMaximized ? 'Thu vừa chiều cao bảng' : 'Mở rộng chiều cao bảng'}
          >
            {isMaximized ? (
              <Minimize2 className="w-3.5 h-3.5" />
            ) : (
              <Maximize2 className="w-3.5 h-3.5" />
            )}
          </button>
          <button
            onClick={() => setAttributeTableOpen(false)}
            className="p-1 rounded-md hover:bg-[#2C3B52] text-slate-300 hover:text-white transition-colors"
            data-tooltip="Ẩn bảng thuộc tính"
          >
            <ChevronDown className="w-3.5 h-3.5" />
          </button>
        </div>
      </div>

      {/* Search & Filter Bar */}
      <FilterBar
        layer={activeLayer}
        onAddColumn={(colName) => addFieldToLayer(activeLayer.id, colName, '')}
      />

      {/* Data Grid */}
      <div className="flex-1 overflow-auto bg-[#202B3B]">
        <table className="w-full border-collapse text-left text-xs">
          <thead className="sticky top-0 bg-[#263347]/95 backdrop-blur-sm border-b border-[#2B3950] text-slate-200 z-10">
            <tr>
              <th className="py-1.5 px-2 w-20 font-bold border-r border-[#2B3950] text-center">
                Thao tác
              </th>
              <th
                onClick={() => toggleSortField('__geom__')}
                className="py-1.5 px-2.5 w-24 font-bold border-r border-[#2B3950] cursor-pointer hover:bg-[#2C3B52] transition-colors"
                data-tooltip="Sắp xếp theo loại hình học"
              >
                <div className="flex items-center justify-between gap-1">
                  <span>Hình học</span>
                  {sortConfig?.field === '__geom__' ? (
                    sortConfig.dir === 'asc' ? (
                      <ArrowUp className="w-3 h-3 text-amber-400 shrink-0" />
                    ) : (
                      <ArrowDown className="w-3 h-3 text-amber-400 shrink-0" />
                    )
                  ) : (
                    <ArrowUpDown className="w-3 h-3 text-slate-400 shrink-0" />
                  )}
                </div>
              </th>
              {activeLayer.fields.map((field) => {
                const isRenaming = renamingField?.oldName === field;
                const isSorted = sortConfig?.field === field;

                return (
                  <th
                    key={field}
                    className="py-1.5 px-2.5 font-bold border-r border-[#2B3950] min-w-[130px] group hover:bg-[#2C3B52] transition-colors"
                  >
                    {isRenaming ? (
                      <input
                        type="text"
                        autoFocus
                        value={renamingField.newName}
                        onChange={(e) =>
                          setRenamingField({ ...renamingField, newName: e.target.value })
                        }
                        onBlur={commitFieldRename}
                        onKeyDown={(e) => {
                          if (e.key === 'Enter') commitFieldRename();
                          if (e.key === 'Escape') setRenamingField(null);
                        }}
                        className="w-full bg-[#1B2634] border border-amber-400 rounded px-1.5 py-0.5 text-xs text-white font-medium outline-none"
                      />
                    ) : (
                      <div className="flex items-center justify-between gap-1">
                        <button
                          type="button"
                          onClick={() => toggleSortField(field)}
                          onDoubleClick={(e) => {
                            e.stopPropagation();
                            setRenamingField({ oldName: field, newName: field });
                          }}
                          className="flex items-center gap-1 leading-snug truncate text-left flex-1 min-w-0"
                          data-tooltip={`Sắp xếp cột "${field}" (Nhấp đúp đổi tên)`}
                        >
                          <span className="leading-snug truncate">{field}</span>
                          {isSorted ? (
                            sortConfig.dir === 'asc' ? (
                              <ArrowUp className="w-3.5 h-3.5 text-amber-400 shrink-0" />
                            ) : (
                              <ArrowDown className="w-3.5 h-3.5 text-amber-400 shrink-0" />
                            )
                          ) : (
                            <ArrowUpDown className="w-3 h-3 text-slate-400 opacity-0 group-hover:opacity-100 shrink-0" />
                          )}
                        </button>

                        <div className="flex items-center gap-0.5 opacity-0 group-hover:opacity-100 transition-opacity shrink-0">
                          <button
                            type="button"
                            onClick={(e) => {
                              e.stopPropagation();
                              setRenamingField({ oldName: field, newName: field });
                            }}
                            className="text-slate-400 hover:text-amber-300 p-0.5 rounded"
                            data-tooltip={`Đổi tên cột "${field}"`}
                          >
                            <Pencil className="w-3 h-3" />
                          </button>
                          <button
                            type="button"
                            onClick={(e) => {
                              e.stopPropagation();
                              removeFieldFromLayer(activeLayer.id, field);
                            }}
                            className="text-slate-400 hover:text-rose-400 p-0.5 rounded"
                            data-tooltip={`Xóa cột "${field}"`}
                          >
                            <X className="w-3.5 h-3.5" />
                          </button>
                        </div>
                      </div>
                    )}
                  </th>
                );
              })}
            </tr>
          </thead>

          <tbody className="divide-y divide-[#253246]">
            {visibleRows.length === 0 ? (
              <tr>
                <td
                  colSpan={activeLayer.fields.length + 2}
                  className="py-6 text-center text-slate-400 text-xs"
                >
                  Không có đối tượng nào.
                </td>
              </tr>
            ) : (
              visibleRows.map((feat) => {
                const isSelected = feat.id === selectedFeatureId;
                return (
                  <tr
                    key={feat.id}
                    ref={isSelected ? selectedRowRef : undefined}
                    onClick={() => setSelectedFeature(activeLayer.id, feat.id, false)}
                    className={`transition-colors cursor-pointer ${
                      isSelected
                        ? 'bg-amber-500/[0.14] text-white'
                        : 'hover:bg-[#2C3B52]/70 text-slate-100'
                    }`}
                  >
                    {/* Action buttons */}
                    <td className="py-1 px-1.5 border-r border-[#253246] text-center">
                      <div className="flex items-center justify-center gap-1">
                        <button
                          onClick={(e) => {
                            e.stopPropagation();
                            setSelectedFeature(activeLayer.id, feat.id, true);
                          }}
                          className="p-0.5 rounded hover:bg-amber-500/20 text-amber-400 hover:text-amber-300 transition-colors"
                          data-tooltip="Phóng tới đối tượng trên bản đồ"
                        >
                          <Crosshair className="w-3.5 h-3.5" />
                        </button>
                        <button
                          onClick={(e) => {
                            e.stopPropagation();
                            deleteFeature(activeLayer.id, feat.id);
                          }}
                          className="p-0.5 rounded hover:bg-rose-500/15 text-slate-400 hover:text-rose-400 transition-colors"
                          data-tooltip="Xóa đối tượng này"
                        >
                          <Trash2 className="w-3.5 h-3.5" />
                        </button>
                      </div>
                    </td>

                    {/* Geometry Type Badge */}
                    <td className="py-1 px-2.5 border-r border-[#253246] font-mono text-[11px] text-amber-300/90">
                      {feat.geometry?.type || 'None'}
                    </td>

                    {/* Dynamic Attribute Cells */}
                    {activeLayer.fields.map((field) => {
                      const cellVal = feat.properties?.[field];
                      const isEditing =
                        editingCell?.featureId === feat.id && editingCell?.field === field;

                      return (
                        <td
                          key={field}
                          onDoubleClick={(e) => {
                            e.stopPropagation();
                            setEditingCell({
                              featureId: feat.id,
                              field,
                              value:
                                cellVal !== null && cellVal !== undefined ? String(cellVal) : '',
                            });
                          }}
                          className="py-1 px-2.5 border-r border-[#253246] font-mono max-w-[240px] leading-snug truncate relative group"
                        >
                          {isEditing ? (
                            <input
                              type="text"
                              autoFocus
                              value={editingCell.value}
                              onChange={(e) =>
                                setEditingCell({ ...editingCell, value: e.target.value })
                              }
                              onBlur={commitCellEdit}
                              onKeyDown={(e) => {
                                if (e.key === 'Enter') commitCellEdit();
                                if (e.key === 'Escape') setEditingCell(null);
                              }}
                              className="w-full bg-[#1B2634] border border-amber-400 rounded px-1.5 py-0.5 text-xs text-white outline-none"
                            />
                          ) : (
                            <div className="flex items-center justify-between gap-1">
                              <span className="leading-snug truncate">
                                {cellVal !== null && cellVal !== undefined && cellVal !== ''
                                  ? String(cellVal)
                                  : '—'}
                              </span>
                              <button
                                onClick={(e) => {
                                  e.stopPropagation();
                                  setEditingCell({
                                    featureId: feat.id,
                                    field,
                                    value:
                                      cellVal !== null && cellVal !== undefined
                                        ? String(cellVal)
                                        : '',
                                  });
                                }}
                                className="opacity-0 group-hover:opacity-100 text-slate-400 hover:text-amber-300 shrink-0"
                                data-tooltip="Sửa giá trị"
                              >
                                <Edit3 className="w-3 h-3" />
                              </button>
                            </div>
                          )}
                        </td>
                      );
                    })}
                  </tr>
                );
              })
            )}
          </tbody>
        </table>
      </div>

      {/* Footer / Pagination */}
      <div className="px-2.5 py-1 bg-[#1A2432] border-t border-[#253246] flex items-center justify-between text-[11px] text-slate-300 shrink-0">
        <div className="flex items-center gap-2">
          <span>
            <strong className="text-white font-bold">{sortedFilteredFeatures.length}</strong> /{' '}
            {activeLayer.stats.total} đối tượng
          </span>
          {sortConfig && (
            <span className="text-amber-300 font-medium">
              • Xếp theo{' '}
              <strong>
                {sortConfig.field === '__geom__' ? 'Hình học' : sortConfig.field}
              </strong>{' '}
              ({sortConfig.dir === 'asc' ? '↑' : '↓'})
            </span>
          )}
        </div>

        {totalPages > 1 && (
          <div className="flex items-center gap-1.5">
            <button
              disabled={currentPage === 0}
              onClick={() => setPage((p) => Math.max(0, p - 1))}
              className="p-0.5 rounded hover:bg-[#2C3B52] disabled:opacity-40"
              data-tooltip="Trang trước"
            >
              <ChevronLeft className="w-3.5 h-3.5" />
            </button>
            <span className="font-mono font-semibold text-white">
              {currentPage + 1} / {totalPages}
            </span>
            <button
              disabled={currentPage >= totalPages - 1}
              onClick={() => setPage((p) => Math.min(totalPages - 1, p + 1))}
              className="p-0.5 rounded hover:bg-[#2C3B52] disabled:opacity-40"
              data-tooltip="Trang sau"
            >
              <ChevronRight className="w-3.5 h-3.5" />
            </button>
          </div>
        )}
      </div>
    </div>
  );
};

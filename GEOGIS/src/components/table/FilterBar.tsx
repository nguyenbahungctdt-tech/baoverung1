import React, { useState } from 'react';
import { Calculator, Filter, Plus, RotateCcw, Search, Trash2, X } from 'lucide-react';
import { useGisStore } from '../../store/useGisStore';
import type { FilterOperator, GisLayer } from '../../types/gis';

interface FilterBarProps {
  layer: GisLayer;
  onAddColumn: (colName: string) => void;
}

const OPERATOR_LABELS: { value: FilterOperator; label: string }[] = [
  { value: 'contains', label: 'Chứa' },
  { value: 'equals', label: 'Bằng (=)' },
  { value: 'not_equals', label: 'Khác (!=)' },
  { value: 'greater_than', label: 'Lớn hơn (>)' },
  { value: 'less_than', label: 'Nhỏ hơn (<)' },
];

export const FilterBar: React.FC<FilterBarProps> = ({ layer, onAddColumn }) => {
  const setLayerSearchQuery = useGisStore((s) => s.setLayerSearchQuery);
  const addFilterRule = useGisStore((s) => s.addFilterRule);
  const updateFilterRule = useGisStore((s) => s.updateFilterRule);
  const removeFilterRule = useGisStore((s) => s.removeFilterRule);
  const clearLayerFilters = useGisStore((s) => s.clearLayerFilters);
  const calculateGeometryFields = useGisStore((s) => s.calculateGeometryFields);

  const [showFilterBuilder, setShowFilterBuilder] = useState(false);
  const [newColInput, setNewColInput] = useState('');
  const [showAddCol, setShowAddCol] = useState(false);

  const handleCreateRule = () => {
    const defaultField = layer.fields[0] || '';
    addFilterRule(layer.id, {
      field: defaultField,
      operator: 'contains',
      value: '',
      enabled: true,
    });
    setShowFilterBuilder(true);
  };

  const handleConfirmAddCol = (e: React.FormEvent) => {
    e.preventDefault();
    if (!newColInput.trim()) return;
    onAddColumn(newColInput.trim());
    setNewColInput('');
    setShowAddCol(false);
  };

  return (
    <div className="bg-[#263347]/90 border-b border-[#253246] px-2.5 py-1.5 space-y-1.5">
      {/* Main Toolbar Row */}
      <div className="flex flex-wrap items-center justify-between gap-1.5">
        {/* Search Input */}
        <div className="relative flex-1 min-w-[200px] max-w-sm">
          <Search className="w-3.5 h-3.5 text-slate-400 absolute left-2.5 top-1/2 -translate-y-1/2" />
          <input
            type="text"
            value={layer.searchQuery}
            onChange={(e) => setLayerSearchQuery(layer.id, e.target.value)}
            placeholder="Tìm trong bảng thuộc tính..."
            className="w-full h-7 bg-[#1B2634] border border-[#2B3950] focus:border-amber-400/80 rounded-lg pl-8 pr-7 text-xs text-white placeholder:text-slate-400 outline-none transition-colors"
          />
          {layer.searchQuery && (
            <button
              onClick={() => setLayerSearchQuery(layer.id, '')}
              className="absolute right-2 top-1/2 -translate-y-1/2 text-slate-400 hover:text-amber-300 transition-colors"
              data-tooltip="Xóa từ khóa"
            >
              <X className="w-3.5 h-3.5" />
            </button>
          )}
        </div>

        {/* Filter, Geometry Calc & Column Actions */}
        <div className="flex flex-wrap items-center gap-1.5">
          <button
            onClick={() => {
              if (layer.filters.length === 0) {
                handleCreateRule();
              } else {
                setShowFilterBuilder(!showFilterBuilder);
              }
            }}
            className={`flex h-7 items-center gap-1 px-2.5 rounded-lg text-xs font-semibold border transition-colors ${
              layer.filters.length > 0
                ? 'bg-amber-500/20 border-amber-400/65 text-amber-300'
                : 'bg-[#2C3B52] hover:bg-[#34445C] border-[#32425C] text-slate-200'
            }`}
          >
            <Filter className="w-3 h-3" />
            <span>
              Lọc{layer.filters.length > 0 ? ` (${layer.filters.length})` : ''}
            </span>
          </button>

          {(layer.filters.length > 0 || layer.searchQuery) && (
            <button
              onClick={() => clearLayerFilters(layer.id)}
              className="flex h-7 items-center gap-1 px-2 rounded-lg bg-[#2C3B52] hover:bg-[#34445C] border border-[#32425C] text-slate-200 text-xs transition-colors"
            >
              <RotateCcw className="w-3 h-3" />
              <span>Bỏ lọc</span>
            </button>
          )}

          <button
            onClick={() => calculateGeometryFields(layer.id)}
            disabled={layer.stats.total === 0}
            className="flex h-7 items-center gap-1 px-2.5 rounded-lg bg-[#2C3B52] hover:bg-[#34445C] disabled:opacity-40 border border-[#32425C] hover:border-amber-400/45 text-amber-300 text-xs font-semibold transition-colors"
            data-tooltip="Tự động tính & thêm cột Diện tích, Chu vi, Chiều dài, Vĩ độ / Kinh độ"
          >
            <Calculator className="w-3 h-3 text-amber-400" />
            <span>Tính hình học</span>
          </button>

          {showAddCol ? (
            <form onSubmit={handleConfirmAddCol} className="flex items-center gap-1">
              <input
                type="text"
                value={newColInput}
                onChange={(e) => setNewColInput(e.target.value)}
                placeholder="Tên cột mới..."
                autoFocus
                className="h-7 bg-[#1B2634] border border-amber-400 rounded-lg px-2 text-xs text-white w-32 outline-none"
              />
              <button
                type="submit"
                className="h-7 px-2.5 rounded-lg bg-gradient-to-r from-amber-400 to-amber-500 hover:from-amber-300 hover:to-amber-400 text-slate-950 text-xs font-bold shadow-sm"
              >
                Thêm
              </button>
              <button
                type="button"
                onClick={() => setShowAddCol(false)}
                className="p-1 text-slate-400 hover:text-white"
              >
                <X className="w-3.5 h-3.5" />
              </button>
            </form>
          ) : (
            <button
              onClick={() => setShowAddCol(true)}
              className="flex h-7 items-center gap-1 px-2.5 rounded-lg bg-amber-500/[0.14] hover:bg-amber-500/[0.24] border border-amber-400/50 text-amber-300 text-xs font-bold transition-colors"
            >
              <Plus className="w-3 h-3 text-amber-400" />
              <span>Thêm cột</span>
            </button>
          )}
        </div>
      </div>

      {/* Expandable Filter Rules Panel */}
      {showFilterBuilder && layer.filters.length > 0 && (
        <div className="bg-[#1B2635] border border-[#2B3950] rounded-lg p-2 space-y-1.5">
          <div className="flex items-center justify-between text-[11px] text-slate-300">
            <span>Thỏa mãn tất cả điều kiện (AND):</span>
            <button
              onClick={handleCreateRule}
              className="text-amber-300 hover:text-amber-200 font-semibold flex items-center gap-1"
            >
              <Plus className="w-3 h-3" />
              <span>Thêm điều kiện</span>
            </button>
          </div>

          <div className="space-y-1.5">
            {layer.filters.map((rule) => (
              <div key={rule.id} className="flex flex-wrap items-center gap-1.5 text-xs">
                <input
                  type="checkbox"
                  checked={rule.enabled}
                  onChange={(e) =>
                    updateFilterRule(layer.id, rule.id, { enabled: e.target.checked })
                  }
                  className="accent-amber-400 rounded cursor-pointer w-3.5 h-3.5"
                />

                <select
                  value={rule.field}
                  onChange={(e) =>
                    updateFilterRule(layer.id, rule.id, { field: e.target.value })
                  }
                  className="h-7 bg-[#202B3B] border border-[#2B3950] rounded-md px-2 text-xs text-white outline-none focus:border-amber-400/80"
                >
                  {layer.fields.map((fld) => (
                    <option key={fld} value={fld}>
                      {fld}
                    </option>
                  ))}
                </select>

                <select
                  value={rule.operator}
                  onChange={(e) =>
                    updateFilterRule(layer.id, rule.id, {
                      operator: e.target.value as FilterOperator,
                    })
                  }
                  className="h-7 bg-[#202B3B] border border-[#2B3950] rounded-md px-2 text-xs text-white outline-none focus:border-amber-400/80"
                >
                  {OPERATOR_LABELS.map((op) => (
                    <option key={op.value} value={op.value}>
                      {op.label}
                    </option>
                  ))}
                </select>

                <input
                  type="text"
                  value={rule.value}
                  onChange={(e) =>
                    updateFilterRule(layer.id, rule.id, { value: e.target.value })
                  }
                  placeholder="Giá trị cần lọc..."
                  className="flex-1 min-w-[140px] h-7 bg-[#202B3B] border border-[#2B3950] focus:border-amber-400/80 rounded-md px-2.5 text-xs text-white outline-none"
                />

                <button
                  onClick={() => removeFilterRule(layer.id, rule.id)}
                  className="p-1 text-slate-400 hover:text-rose-400 transition-colors"
                  title="Xóa điều kiện này"
                >
                  <Trash2 className="w-3.5 h-3.5" />
                </button>
              </div>
            ))}
          </div>
        </div>
      )}
    </div>
  );
};

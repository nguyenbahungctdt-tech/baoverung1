import React, { useEffect, useLayoutEffect, useMemo, useRef, useState } from 'react';
import { createPortal } from 'react-dom';
import { Check, ChevronDown, Search, X } from 'lucide-react';
import {
  VN2000_PRESETS,
  type Vn2000Preset,
  type Vn2000PresetGroup,
} from '../../services/crs/vn2000Service';

interface Vn2000SelectProps {
  value: string;
  onChange: (presetId: string) => void;
  fallbackLabel?: string;
  variant?: 'toolbar' | 'sidebar' | 'layer';
  title?: string;
  showTooltip?: boolean;
}

const GROUP_META: Record<
  Vn2000PresetGroup,
  { tabLabel: string; shortBadge: string; sectionTitle: string }
> = {
  '3deg_after': {
    tabLabel: '3° Sau sáp nhập',
    shortBadge: '3° Sau SN',
    sectionTitle: 'Múi 3° Sau sáp nhập (34 Tỉnh/TP)',
  },
  '3deg_before': {
    tabLabel: '3° Trước sáp nhập',
    shortBadge: '3° Trước SN',
    sectionTitle: 'Múi 3° Trước sáp nhập (63 Tỉnh/TP cũ)',
  },
  '6deg_common': {
    tabLabel: '6° UTM',
    shortBadge: '6° UTM',
    sectionTitle: 'Múi 6° UTM dùng chung toàn quốc',
  },
};

const TAB_ORDER: Vn2000PresetGroup[] = ['3deg_before', '3deg_after', '6deg_common'];

const PRESET_ALIASES: Record<string, string> = {
  UTM48: 'utm 48 48n mui 6 dung chung toan quoc lam nghiep mien bac mien tay',
  UTM49: 'utm 49 49n mui 6 dung chung toan quoc lam nghiep mien trung tay nguyen hoang sa',
  UTM50: 'utm 50 50n mui 6 dung chung bien dong truong sa',
  N01: 'hn hanoi thu do ha noi',
  N02: 'hcm tphcm sg saigon sai gon binh duong brvt vung tau ba ria',
  N03: 'dn danang da nang qnam quang nam hoi an tam ky',
  N04: 'hp haiphong hai phong hai duong',
  N05: 'ct cantho can tho hau giang soc trang',
  N06: 'hue tth thua thien hue tp hue',
  N11: 'dak lak dac lac daklak bmt buon ma thuot phu yen tuy hoa',
  N13: 'dong nai bien hoa binh phuoc',
  N15: 'gia lai pleiku binh dinh quy nhon',
  N18: 'khanh hoa nha trang ninh thuan phan rang',
  N22: 'lam dong da lat dalat dak nong dac nong gia nghia binh thuan phan thiet',
  N26: 'quang ngai kon tum kontum',
  N27: 'quang ninh ha long',
  DC24: 'hn hanoi thu do ha noi',
  DC29: 'hcm tphcm sg saigon sai gon tp ho chi minh',
  DC15: 'dn danang da nang',
  DC27: 'hp haiphong hai phong',
  DC13: 'ct cantho can tho',
  DC02: 'brvt vung tau ba ria',
  DC57: 'hue tth thua thien hue tp hue',
  DC17: 'dak nong dac nong daknong gia nghia',
  DC16: 'dak lak dac lac daklak bmt buon ma thuot',
  DC38: 'lam dong da lat dalat',
  DC32: 'khanh hoa nha trang',
  DC49: 'quang ninh ha long',
  DC09: 'binh dinh quy nhon',
  DC08: 'binh duong thu dau mot',
  DC19: 'dong nai bien hoa',
  DC33: 'kien giang phu quoc rach gia',
};

function normalizeSearchToken(str: string): string {
  return str
    .toLowerCase()
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .replace(/đ/g, 'd')
    .replace(/[°'"′″\-/,()+•]/g, ' ')
    .replace(/\s+/g, ' ')
    .trim();
}

function matchesPreset(preset: Vn2000Preset, rawQuery: string): boolean {
  const trimmed = rawQuery.trim();
  if (!trimmed) return true;

  const normQuery = normalizeSearchToken(trimmed);
  const compactDigits = trimmed.replace(/[^\d.]/g, '');

  const searchable = normalizeSearchToken(
    `${preset.province} ${preset.subLabel || ''} ${preset.meridianDms} ${
      preset.centralMeridian
    } mui ${preset.zoneDegrees} ${GROUP_META[preset.group].tabLabel} ${
      PRESET_ALIASES[preset.id] || ''
    }`
  );

  const queryTokens = normQuery.split(' ').filter(Boolean);
  if (queryTokens.length > 0 && queryTokens.every((tk) => searchable.includes(tk))) {
    return true;
  }

  if (compactDigits.length >= 3) {
    const dmsDigits = preset.meridianDms.replace(/\D/g, '');
    const decStr = String(preset.centralMeridian);
    if (dmsDigits.includes(compactDigits) || decStr.includes(compactDigits)) {
      return true;
    }
  }

  return false;
}

const GROUP_COUNTS: Record<Vn2000PresetGroup, number> = {
  '3deg_after': VN2000_PRESETS.filter((p) => p.group === '3deg_after').length,
  '3deg_before': VN2000_PRESETS.filter((p) => p.group === '3deg_before').length,
  '6deg_common': VN2000_PRESETS.filter((p) => p.group === '6deg_common').length,
};

export const Vn2000Select: React.FC<Vn2000SelectProps> = ({
  value,
  onChange,
  fallbackLabel,
  variant = 'sidebar',
  title,
  showTooltip = true,
}) => {
  const [open, setOpen] = useState(false);
  const [query, setQuery] = useState('');
  const [activeGroup, setActiveGroup] = useState<Vn2000PresetGroup>('3deg_after');
  const [highlightIdx, setHighlightIdx] = useState(0);
  const [dropdownStyle, setDropdownStyle] = useState<React.CSSProperties>({});

  const triggerRef = useRef<HTMLButtonElement | null>(null);
  const dropdownRef = useRef<HTMLDivElement | null>(null);
  const searchInputRef = useRef<HTMLInputElement | null>(null);
  const listRef = useRef<HTMLDivElement | null>(null);

  const selectedPreset = useMemo(
    () => VN2000_PRESETS.find((p) => p.id === value) || null,
    [value]
  );

  const { primaryList, otherSections, flatList } = useMemo(() => {
    const isSearching = query.trim().length > 0;
    const primary = VN2000_PRESETS.filter(
      (p) => p.group === activeGroup && matchesPreset(p, query)
    );

    if (!isSearching) {
      return {
        primaryList: primary,
        otherSections: [] as Array<{ group: Vn2000PresetGroup; items: Vn2000Preset[] }>,
        flatList: primary,
      };
    }

    const others = TAB_ORDER.filter((g) => g !== activeGroup)
      .map((group) => ({
        group,
        items: VN2000_PRESETS.filter((p) => p.group === group && matchesPreset(p, query)),
      }))
      .filter((sec) => sec.items.length > 0);

    return {
      primaryList: primary,
      otherSections: others,
      flatList: [...primary, ...others.flatMap((s) => s.items)],
    };
  }, [query, activeGroup]);

  const updatePosition = () => {
    const btn = triggerRef.current;
    if (!btn) return;
    const rect = btn.getBoundingClientRect();
    const width = Math.min(416, Math.max(rect.width, 396), window.innerWidth - 16);
    const left = Math.min(Math.max(8, rect.left), window.innerWidth - width - 8);
    const spaceBelow = window.innerHeight - rect.bottom;
    const openUpward = spaceBelow < 340 && rect.top > spaceBelow;

    if (openUpward) {
      setDropdownStyle({
        position: 'fixed',
        left: `${left}px`,
        bottom: `${window.innerHeight - rect.top + 6}px`,
        width: `${width}px`,
        zIndex: 9999,
      });
    } else {
      setDropdownStyle({
        position: 'fixed',
        left: `${left}px`,
        top: `${rect.bottom + 6}px`,
        width: `${width}px`,
        zIndex: 9999,
      });
    }
  };

  useLayoutEffect(() => {
    if (!open) return;
    updatePosition();
    const activeIndex = flatList.findIndex((p) => p.id === value);
    setHighlightIdx(activeIndex >= 0 ? activeIndex : 0);

    const raf = requestAnimationFrame(() => {
      searchInputRef.current?.focus();
      const activeEl = listRef.current?.querySelector('[data-selected="true"]');
      activeEl?.scrollIntoView({ block: 'nearest' });
    });
    return () => cancelAnimationFrame(raf);
  }, [open]);

  useEffect(() => {
    if (!open) return;

    const handlePointerDown = (e: MouseEvent) => {
      const target = e.target as Node;
      if (triggerRef.current?.contains(target) || dropdownRef.current?.contains(target)) {
        return;
      }
      setOpen(false);
    };

    const handleScrollOrResize = (e: Event) => {
      if (e.target && dropdownRef.current?.contains(e.target as Node)) {
        return;
      }
      updatePosition();
    };

    document.addEventListener('mousedown', handlePointerDown);
    window.addEventListener('resize', handleScrollOrResize);
    window.addEventListener('scroll', handleScrollOrResize, true);
    return () => {
      document.removeEventListener('mousedown', handlePointerDown);
      window.removeEventListener('resize', handleScrollOrResize);
      window.removeEventListener('scroll', handleScrollOrResize, true);
    };
  }, [open]);

  useEffect(() => {
    setHighlightIdx(0);
  }, [query, activeGroup]);

  useEffect(() => {
    if (!open) return;
    const el = listRef.current?.querySelector(`[data-idx="${highlightIdx}"]`);
    el?.scrollIntoView({ block: 'nearest' });
  }, [highlightIdx, open]);

  const handleSelect = (preset: Vn2000Preset) => {
    onChange(preset.id);
    setOpen(false);
    setQuery('');
  };

  const displayLabel = selectedPreset
    ? `${selectedPreset.province} (${selectedPreset.meridianDms})`
    : fallbackLabel || 'Chọn KTT VN-2000...';

  const badgeStyle =
    selectedPreset?.group === '6deg_common'
      ? 'bg-emerald-500/20 border-emerald-400/50 text-emerald-300'
      : selectedPreset?.group === '3deg_before'
      ? 'bg-sky-500/15 border-sky-400/45 text-sky-300'
      : 'bg-amber-500/20 border-amber-400/50 text-amber-300';

  const triggerClass =
    variant === 'toolbar'
      ? `flex w-full min-w-0 items-center justify-between gap-1.5 text-xs font-semibold text-white outline-none cursor-pointer text-left group`
      : variant === 'layer'
      ? `flex-1 min-w-0 flex items-center justify-between gap-1 bg-[#1B3449] border ${
          open ? 'border-amber-400' : 'border-amber-400/35 hover:border-amber-400/70'
        } rounded-md px-1.5 py-1 text-xs text-amber-200 outline-none cursor-pointer transition-colors text-left`
      : `flex-1 min-w-0 flex items-center justify-between gap-1 bg-gis-850 border ${
          open ? 'border-amber-400' : 'border-gis-600 hover:border-amber-400/55'
        } rounded-md px-2 py-1 text-xs font-semibold text-slate-100 outline-none cursor-pointer transition-colors text-left`;

  const renderOptionRow = (preset: Vn2000Preset, flatIndex: number) => {
    const isSelected = preset.id === value;
    const isHighlighted = flatIndex === highlightIdx;

    return (
      <button
        key={preset.id}
        type="button"
        data-idx={flatIndex}
        data-selected={isSelected ? 'true' : undefined}
        onMouseEnter={() => setHighlightIdx(flatIndex)}
        onClick={() => handleSelect(preset)}
        className={`w-full px-2.5 py-1.5 rounded-lg flex items-center justify-between gap-2 text-left border transition-colors ${
          isSelected
            ? 'bg-amber-500/[0.16] border-amber-400/70 text-amber-200'
            : isHighlighted
            ? 'bg-slate-800/90 border-slate-700 text-white'
            : 'border-transparent text-slate-200 hover:bg-slate-800/70'
        }`}
      >
        <div className="flex items-center gap-2 min-w-0">
          <span
            className={`w-3.5 h-3.5 flex items-center justify-center shrink-0 ${
              isSelected ? 'text-amber-400' : 'text-transparent'
            }`}
          >
            <Check className="w-3.5 h-3.5 stroke-[2.6]" />
          </span>
          <div className="min-w-0">
            <div className={`text-xs truncate ${isSelected ? 'font-bold text-amber-200' : 'font-semibold text-white'}`}>
              {preset.province}
            </div>
            {preset.subLabel && (
              <div className="text-xs text-slate-400 truncate leading-tight">
                {preset.subLabel}
              </div>
            )}
          </div>
        </div>

        <span
          className={`px-2 py-0.5 rounded-md font-mono text-xs font-bold shrink-0 border ${
            preset.zoneDegrees === 6
              ? 'bg-emerald-500/15 border-emerald-400/45 text-emerald-300'
              : preset.group === '3deg_before'
              ? 'bg-[#1A2432] border-sky-400/35 text-sky-200'
              : 'bg-[#1A2432] border-amber-400/40 text-amber-300'
          }`}
        >
          {preset.meridianDms} • {preset.zoneDegrees}°
        </span>
      </button>
    );
  };

  let runningFlatIdx = 0;

  return (
    <>
      <button
        ref={triggerRef}
        type="button"
        aria-expanded={open}
        onClick={(e) => {
          e.stopPropagation();
          setOpen((prev) => {
            if (!prev) {
              setQuery('');
              setActiveGroup(selectedPreset?.group || '3deg_after');
            }
            return !prev;
          });
        }}
        className={triggerClass}
        data-tooltip={showTooltip ? title || displayLabel : undefined}
      >
        <div className="flex items-center gap-1.5 min-w-0">
          {selectedPreset && (
            <span
              className={`px-1.5 py-[0.5px] rounded border text-xs font-bold whitespace-nowrap shrink-0 ${badgeStyle}`}
            >
              {GROUP_META[selectedPreset.group].shortBadge}
            </span>
          )}
          <span className="truncate">{displayLabel}</span>
        </div>
        <ChevronDown
          className={`w-3.5 h-3.5 shrink-0 text-amber-400 transition-transform ${
            open ? 'rotate-180' : ''
          }`}
        />
      </button>

      {open &&
        typeof document !== 'undefined' &&
        createPortal(
          <div
            ref={dropdownRef}
            style={dropdownStyle}
            onClick={(e) => e.stopPropagation()}
            className="bg-slate-950/95 backdrop-blur-md border border-slate-700/85 rounded-xl shadow-[0_20px_52px_rgba(0,0,0,0.85)] overflow-hidden flex flex-col select-none"
          >
            {/* Select2 Search Input + 3 Domain Regime Tabs */}
            <div className="p-2.5 bg-slate-900/90 border-b border-slate-800 space-y-2">
              <div className="relative flex items-center">
                <Search className="w-3.5 h-3.5 text-amber-400 absolute left-2.5 pointer-events-none" />
                <input
                  ref={searchInputRef}
                  type="text"
                  value={query}
                  onChange={(e) => setQuery(e.target.value)}
                  onKeyDown={(e) => {
                    if (e.key === 'ArrowDown') {
                      e.preventDefault();
                      setHighlightIdx((i) => (flatList.length > 0 ? (i + 1) % flatList.length : 0));
                    } else if (e.key === 'ArrowUp') {
                      e.preventDefault();
                      setHighlightIdx((i) =>
                        flatList.length > 0 ? (i - 1 + flatList.length) % flatList.length : 0
                      );
                    } else if (e.key === 'Enter') {
                      e.preventDefault();
                      const chosen = flatList[highlightIdx];
                      if (chosen) handleSelect(chosen);
                    } else if (e.key === 'Escape') {
                      e.preventDefault();
                      setOpen(false);
                    }
                  }}
                  placeholder="Tìm tỉnh/TP mới, tỉnh cũ hoặc kinh tuyến (VD: Đà Nẵng, Kon Tum, 107 45)..."
                  className="w-full rounded-lg border border-slate-700 bg-slate-950 pl-8 pr-7 py-2 text-xs text-white placeholder:text-slate-400 outline-none ring-0 transition-colors focus:border-amber-400/70 focus-visible:outline-none focus:ring-0"
                />
                {query && (
                  <button
                    type="button"
                    onClick={() => {
                      setQuery('');
                      searchInputRef.current?.focus();
                    }}
                    className="absolute right-2 text-slate-400 hover:text-amber-300"
                    data-tooltip="Xóa từ khóa"
                  >
                    <X className="w-3.5 h-3.5" />
                  </button>
                )}
              </div>

              {/* 3 Domain Regime Tabs: 3° Sau sáp nhập | 3° Trước sáp nhập | 6° UTM */}
              <div className="grid grid-cols-3 gap-1">
                {TAB_ORDER.map((grp) => {
                  const active = activeGroup === grp;
                  const meta = GROUP_META[grp];
                  const activeColors =
                    grp === '6deg_common'
                      ? 'bg-emerald-500/20 border-emerald-400/70 text-emerald-300 shadow-sm'
                      : grp === '3deg_before'
                      ? 'bg-sky-500/20 border-sky-400/70 text-sky-200 shadow-sm'
                      : 'bg-amber-500/20 border-amber-400/70 text-amber-300 shadow-sm';

                  return (
                    <button
                      key={grp}
                      type="button"
                      aria-label={`${meta.tabLabel} (${GROUP_COUNTS[grp]})`}
                      aria-pressed={active}
                      onClick={() => {
                        setActiveGroup(grp);
                        searchInputRef.current?.focus();
                      }}
                      className={`min-w-0 w-full px-1.5 py-1.5 rounded-lg text-xs font-bold border flex flex-col items-center justify-center gap-0.5 transition-colors ${
                        active
                          ? activeColors
                          : 'bg-slate-900 border-slate-800 text-slate-300 hover:text-white hover:border-slate-600'
                      }`}
                    >
                      <span className="block max-w-full truncate leading-tight">{meta.tabLabel}</span>
                      <span className="rounded-full bg-black/15 px-1.5 py-0.5 text-xs font-mono leading-none opacity-90">
                        {GROUP_COUNTS[grp]}
                      </span>
                    </button>
                  );
                })}
              </div>
            </div>

            {/* Scrollable Options List */}
            <div ref={listRef} className="max-h-72 overflow-y-auto p-1.5 space-y-0.5">
              {flatList.length === 0 ? (
                <div className="py-6 px-3 text-center text-xs text-slate-400">
                  Không tìm thấy tỉnh/thành hoặc kinh tuyến trục khớp với{' '}
                  <strong className="text-amber-300">"{query}"</strong>
                </div>
              ) : (
                <>
                  {primaryList.length > 0 && (
                    <>
                      {otherSections.length > 0 && (
                        <div className="px-2.5 py-1 text-[10.5px] font-extrabold uppercase tracking-wider text-slate-400 flex items-center justify-between">
                          <span>{GROUP_META[activeGroup].sectionTitle}</span>
                          <span className="font-mono">{primaryList.length} mục</span>
                        </div>
                      )}
                      {primaryList.map((preset) => {
                        const idx = runningFlatIdx++;
                        return renderOptionRow(preset, idx);
                      })}
                    </>
                  )}

                  {otherSections.map((sec) => (
                    <div key={sec.group} className="pt-1.5 mt-1 border-t border-[#253246]">
                      <div className="px-2.5 py-1 text-[10.5px] font-extrabold uppercase tracking-wider text-amber-300/90 flex items-center justify-between">
                        <span>Khớp ở {GROUP_META[sec.group].sectionTitle}</span>
                        <span className="font-mono">{sec.items.length} mục</span>
                      </div>
                      {sec.items.map((preset) => {
                        const idx = runningFlatIdx++;
                        return renderOptionRow(preset, idx);
                      })}
                    </div>
                  ))}
                </>
              )}
            </div>
          </div>,
          document.body
        )}
    </>
  );
};

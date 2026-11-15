import React, { useEffect, useMemo, useRef, useState } from 'react';
import { Crosshair, Loader2, MapPin, PlusCircle, Search, X } from 'lucide-react';
import { useGisStore } from '../../store/useGisStore';
import { VIETNAM_ARCHIPELAGOS } from '../../services/map/vietnamArchipelagos';
import {
  GeocodeResultItem,
  normalizeSearchVi,
  searchVietnamPlaces,
} from '../../services/map/geocodeService';

/**
 * Parses coordinate pairs in either "Lat, Lon", "Lon, Lat", or DMS (e.g. 16°04'05"N 108°13'19"E)
 */
function parseSmartCoordinateInput(raw: string): { lat: number; lng: number } | null {
  const text = raw.trim();
  if (!text) return null;

  // 1. Check DMS pattern: 16°04'05.2"N, 108°13'19.1"E
  const dmsRegex =
    /(\d{1,3})\s*[°d]\s*(\d{1,2})\s*['′m]\s*(\d{1,2}(?:\.\d+)?)\s*["″s]?\s*([NSns])[\s,;]+(\d{1,3})\s*[°d]\s*(\d{1,2})\s*['′m]\s*(\d{1,2}(?:\.\d+)?)\s*["″s]?\s*([EWew])/;
  const dmsMatch = text.match(dmsRegex);
  if (dmsMatch) {
    let lat =
      Number(dmsMatch[1]) + Number(dmsMatch[2]) / 60 + Number(dmsMatch[3]) / 3600;
    if (dmsMatch[4].toUpperCase() === 'S') lat = -lat;
    let lng =
      Number(dmsMatch[5]) + Number(dmsMatch[6]) / 60 + Number(dmsMatch[7]) / 3600;
    if (dmsMatch[8].toUpperCase() === 'W') lng = -lng;
    if (Math.abs(lat) <= 90 && Math.abs(lng) <= 180) {
      return { lat: Number(lat.toFixed(6)), lng: Number(lng.toFixed(6)) };
    }
  }

  // 2. Check Decimal pair: "16.0678, 108.2208" or "108.2208 16.0678"
  const decMatch = text.match(/^([+-]?\d+(?:\.\d+)?)[\s,;]+([+-]?\d+(?:\.\d+)?)$/);
  if (decMatch) {
    const a = parseFloat(decMatch[1]);
    const b = parseFloat(decMatch[2]);
    if (!Number.isFinite(a) || !Number.isFinite(b)) return null;

    if (Math.abs(a) <= 90 && Math.abs(b) > 90 && Math.abs(b) <= 180) {
      return { lat: a, lng: b };
    }
    if (Math.abs(a) > 90 && Math.abs(a) <= 180 && Math.abs(b) <= 90) {
      return { lat: b, lng: a };
    }
    if (Math.abs(a) <= 90 && Math.abs(b) <= 90) {
      return { lat: a, lng: b };
    }
  }

  return null;
}

export const MapSearchBox: React.FC = () => {
  const setSearchPin = useGisStore((s) => s.setSearchPin);
  const triggerFlyToCoords = useGisStore((s) => s.triggerFlyToCoords);
  const searchPin = useGisStore((s) => s.searchPin);
  const addFeatureToLayer = useGisStore((s) => s.addFeatureToLayer);
  const createNewDrawingLayer = useGisStore((s) => s.createNewDrawingLayer);
  const showToast = useGisStore((s) => s.showToast);

  const [query, setQuery] = useState('');
  const [results, setResults] = useState<GeocodeResultItem[]>([]);
  const [loading, setLoading] = useState(false);
  const [open, setOpen] = useState(false);
  const [hasSearched, setHasSearched] = useState(false);
  const [searchError, setSearchError] = useState(false);
  const [activeIndex, setActiveIndex] = useState(-1);
  const containerRef = useRef<HTMLDivElement | null>(null);

  const parsedCoord = useMemo(() => parseSmartCoordinateInput(query), [query]);

  // Built-in sovereign Vietnam archipelago matches (Hoàng Sa & Trường Sa)
  const localSovereignMatches = useMemo<GeocodeResultItem[]>(() => {
    const norm = normalizeSearchVi(query);
    if (norm.length < 2 || parsedCoord) return [];
    return VIETNAM_ARCHIPELAGOS.filter(
      (qd) =>
        qd.searchKeywords.some((kw) => normalizeSearchVi(kw).includes(norm)) ||
        norm.includes(normalizeSearchVi(qd.name))
    ).map((qd) => {
      const parts = qd.adminFullTitle.split(',').map((p) => p.trim());
      return {
        id: `sovereign-${qd.id}`,
        label: qd.adminFullTitle,
        mainTitle: parts[0] || qd.name,
        subTitle: parts.slice(1).join(', '),
        lat: qd.lat,
        lon: qd.lng,
        zoom: qd.flyZoom,
        source: 'sovereign',
      };
    });
  }, [query, parsedCoord]);

  useEffect(() => {
    const onDocClick = (e: MouseEvent) => {
      if (containerRef.current && !containerRef.current.contains(e.target as Node)) {
        setOpen(false);
      }
    };
    document.addEventListener('mousedown', onDocClick);
    return () => document.removeEventListener('mousedown', onDocClick);
  }, []);

  useEffect(() => {
    const trimmed = query.trim();
    setActiveIndex(-1);

    if (!trimmed || trimmed.length < 2 || parsedCoord) {
      setResults([]);
      setLoading(false);
      setHasSearched(false);
      setSearchError(false);
      return;
    }

    const controller = new AbortController();
    setHasSearched(false);
    setSearchError(false);

    const timer = setTimeout(async () => {
      setLoading(true);
      try {
        const res = await searchVietnamPlaces(trimmed, controller.signal);
        if (!controller.signal.aborted) {
          setResults(res.results);
          setHasSearched(true);
          setSearchError(false);
          setOpen(true);
        }
      } catch {
        if (!controller.signal.aborted) {
          setResults([]);
          setHasSearched(true);
          setSearchError(true);
          setOpen(true);
        }
      } finally {
        if (!controller.signal.aborted) {
          setLoading(false);
        }
      }
    }, 380);

    return () => {
      clearTimeout(timer);
      controller.abort();
    };
  }, [query, parsedCoord]);

  const combinedResults = useMemo(() => {
    if (localSovereignMatches.length === 0) return results;
    const sovereignNorms = new Set(
      localSovereignMatches.map((s) => normalizeSearchVi(s.mainTitle))
    );
    const filteredRemote = results.filter(
      (r) => !sovereignNorms.has(normalizeSearchVi(r.mainTitle))
    );
    return [...localSovereignMatches, ...filteredRemote];
  }, [localSovereignMatches, results]);

  const handleJumpToCoord = (lat: number, lng: number, label?: string, zoom?: number) => {
    const pinLabel = label || `${lat.toFixed(6)}, ${lng.toFixed(6)}`;
    if (zoom !== undefined) {
      setSearchPin({ lat, lng, label: pinLabel }, false);
      triggerFlyToCoords(lng, lat, zoom);
    } else {
      setSearchPin({ lat, lng, label: pinLabel }, true);
    }
    setOpen(false);
  };

  const handleSavePointToLayer = (lat: number, lng: number, label: string) => {
    const st = useGisStore.getState();
    const targetId =
      st.activeLayerId && st.layers.some((l) => l.id === st.activeLayerId)
        ? st.activeLayerId
        : st.layers[0]?.id || createNewDrawingLayer('Điểm Tìm Kiếm').id;

    addFeatureToLayer(
      targetId,
      { type: 'Point', coordinates: [lng, lat] },
      {
        TenDoiTuong: label,
        ViDo: Number(lat.toFixed(6)),
        KinhDo: Number(lng.toFixed(6)),
      }
    );
    setSearchPin({ lat, lng, label }, true);
    setOpen(false);
    showToast('success', `Đã thêm điểm "${label}" vào lớp bản đồ.`);
  };

  const showEmptyNotice =
    !parsedCoord &&
    !loading &&
    hasSearched &&
    query.trim().length >= 2 &&
    combinedResults.length === 0;

  return (
    <div ref={containerRef} className="relative w-full min-w-0">
      <div className="relative flex items-center">
        <Search className="w-3.5 h-3.5 text-slate-400 absolute left-2.5 pointer-events-none" />
        <input
          type="text"
          value={query}
          onFocus={() => setOpen(true)}
          onChange={(e) => {
            setQuery(e.target.value);
            setOpen(true);
          }}
          onKeyDown={(e) => {
            if (e.key === 'ArrowDown') {
              if (combinedResults.length > 0) {
                e.preventDefault();
                setOpen(true);
                setActiveIndex((prev) =>
                  prev < combinedResults.length - 1 ? prev + 1 : 0
                );
              }
            } else if (e.key === 'ArrowUp') {
              if (combinedResults.length > 0) {
                e.preventDefault();
                setOpen(true);
                setActiveIndex((prev) =>
                  prev > 0 ? prev - 1 : combinedResults.length - 1
                );
              }
            } else if (e.key === 'Enter') {
              if (parsedCoord) {
                handleJumpToCoord(parsedCoord.lat, parsedCoord.lng);
              } else if (combinedResults.length > 0) {
                const chosen =
                  activeIndex >= 0 && activeIndex < combinedResults.length
                    ? combinedResults[activeIndex]
                    : combinedResults[0];
                setQuery(chosen.mainTitle);
                handleJumpToCoord(chosen.lat, chosen.lon, chosen.mainTitle, chosen.zoom);
              }
            } else if (e.key === 'Escape') {
              setOpen(false);
            }
          }}
          placeholder="Tìm địa danh hoặc tọa độ..."
          aria-label="Tìm địa danh hoặc tọa độ"
          className="w-full h-8 rounded-lg border border-slate-700 bg-slate-900/75 pl-8 pr-7 text-xs text-white placeholder:text-slate-400 outline-none transition-colors focus:border-amber-400/80 focus-visible:outline-none focus-visible:ring-0"
        />
        {loading ? (
          <Loader2 className="w-3.5 h-3.5 text-amber-400 animate-spin absolute right-2.5" />
        ) : query || searchPin ? (
          <button
            type="button"
            onClick={() => {
              setQuery('');
              setResults([]);
              setHasSearched(false);
              setSearchError(false);
              setActiveIndex(-1);
              setSearchPin(null);
              setOpen(false);
            }}
            className="absolute right-2.5 text-slate-400 hover:text-amber-300 transition-colors"
            data-tooltip="Xóa tìm kiếm & gỡ ghim trên bản đồ"
            data-tooltip-pos="bottom"
          >
            <X className="w-4 h-4" />
          </button>
        ) : null}
      </div>

      {/* Dropdown Suggestions */}
      {open && (parsedCoord || combinedResults.length > 0 || showEmptyNotice) && (
        <div className="absolute top-full left-0 right-0 mt-1.5 bg-slate-950/95 backdrop-blur-md border border-slate-700/80 rounded-xl shadow-2xl shadow-black/65 overflow-hidden z-50 divide-y divide-slate-800/85 max-h-[380px] overflow-y-auto">
          {parsedCoord && (
            <div className="p-2.5 bg-amber-500/[0.10] flex items-center justify-between gap-2">
              <button
                type="button"
                onClick={() => handleJumpToCoord(parsedCoord.lat, parsedCoord.lng)}
                className="flex items-center gap-2 text-left flex-1 min-w-0 hover:text-amber-200"
              >
                <Crosshair className="w-4 h-4 text-amber-400 shrink-0" />
                <div className="truncate">
                  <div className="text-[13px] font-bold text-amber-300">
                    Bay tới tọa độ này
                  </div>
                  <div className="text-xs font-mono text-slate-100">
                    Lat: {parsedCoord.lat.toFixed(6)}°, Lon: {parsedCoord.lng.toFixed(6)}°
                  </div>
                </div>
              </button>

              <button
                type="button"
                onClick={() =>
                  handleSavePointToLayer(
                    parsedCoord.lat,
                    parsedCoord.lng,
                    `Điểm (${parsedCoord.lat.toFixed(5)}, ${parsedCoord.lng.toFixed(5)})`
                  )
                }
                className="flex items-center gap-1 px-2.5 py-1.5 rounded-lg bg-gradient-to-r from-amber-400 to-amber-500 hover:from-amber-300 hover:to-amber-400 text-slate-950 text-xs font-extrabold shrink-0 shadow-sm transition-all"
                data-tooltip="Lưu điểm tọa độ này vào lớp bản đồ"
              >
                <PlusCircle className="w-3.5 h-3.5" />
                <span>Lưu điểm</span>
              </button>
            </div>
          )}

          {combinedResults.map((item, idx) => {
            const isSovereign = item.source === 'sovereign';
            const isActive = idx === activeIndex;

            return (
              <div
                key={item.id}
                onMouseEnter={() => setActiveIndex(idx)}
                className={`px-3 py-2 flex items-center justify-between gap-2 transition-colors ${
                  isActive ? 'bg-slate-800/90' : 'hover:bg-slate-800/70'
                }`}
              >
                <button
                  type="button"
                  onClick={() => {
                    setQuery(item.mainTitle);
                    handleJumpToCoord(item.lat, item.lon, item.mainTitle, item.zoom);
                  }}
                  className="flex items-start gap-2.5 text-left flex-1 min-w-0"
                >
                  <MapPin
                    className={`w-4 h-4 shrink-0 mt-0.5 ${
                      isSovereign ? 'text-amber-400' : 'text-slate-400'
                    }`}
                  />
                  <div className="min-w-0">
                    <div className="text-[13px] font-semibold text-white truncate flex items-center gap-1.5">
                      <span className="truncate">{item.mainTitle}</span>
                      {isSovereign && (
                        <span className="px-1.5 py-[1px] rounded bg-amber-500/20 border border-amber-400/50 text-xs font-bold text-amber-300 shrink-0">
                          Việt Nam
                        </span>
                      )}
                    </div>
                    {item.subTitle && (
                      <div className="text-xs text-slate-400 truncate">{item.subTitle}</div>
                    )}
                  </div>
                </button>

                <button
                  type="button"
                  onClick={() => handleSavePointToLayer(item.lat, item.lon, item.mainTitle)}
                  className="p-1.5 rounded-lg text-slate-400 hover:text-amber-300 hover:bg-[#34445C] shrink-0 transition-colors"
                  data-tooltip="Lưu vị trí này thành đối tượng Điểm vào lớp bản đồ"
                >
                  <PlusCircle className="w-4 h-4" />
                </button>
              </div>
            );
          })}

          {showEmptyNotice && (
            <div className="px-3.5 py-2.5 text-xs text-slate-400">
              {searchError
                ? 'Không kết nối được dịch vụ tìm kiếm trực tuyến. Vui lòng kiểm tra mạng và thử lại.'
                : `Không tìm thấy địa danh Việt Nam phù hợp cho "${query.trim()}".`}
            </div>
          )}
        </div>
      )}
    </div>
  );
};

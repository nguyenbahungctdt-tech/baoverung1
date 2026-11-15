import React, { useEffect, useRef, useState } from 'react';
import { Layers } from 'lucide-react';
import { useGisStore } from '../../store/useGisStore';
import type { BasemapId } from '../../types/gis';

export interface BasemapConfig {
  id: BasemapId;
  label: string;
  provider: 'arcgis' | 'google';
  separatorBefore?: boolean;
  tiles: string[];
  referenceTiles?: string[];
  attribution: string;
  maxzoom: number;
}

export const BASEMAP_OPTIONS: BasemapConfig[] = [
  {
    id: 'hybrid',
    label: 'Vệ tinh (Nhãn)',
    provider: 'arcgis',
    tiles: [
      'https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}',
    ],
    referenceTiles: [
      'https://server.arcgisonline.com/ArcGIS/rest/services/Reference/World_Boundaries_and_Places/MapServer/tile/{z}/{y}/{x}',
    ],
    attribution: '© Esri',
    maxzoom: 22,
  },
  {
    id: 'satellite',
    label: 'Vệ tinh (Không)',
    provider: 'arcgis',
    tiles: [
      'https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}',
    ],
    attribution: '© Esri',
    maxzoom: 22,
  },
  {
    id: 'streets-vector',
    label: 'Đường phố',
    provider: 'arcgis',
    tiles: [
      'https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/{z}/{y}/{x}',
    ],
    attribution: '© Esri',
    maxzoom: 22,
  },
  {
    id: 'topo-vector',
    label: 'Địa hình',
    provider: 'arcgis',
    tiles: [
      'https://server.arcgisonline.com/ArcGIS/rest/services/World_Topo_Map/MapServer/tile/{z}/{y}/{x}',
    ],
    attribution: '© Esri',
    maxzoom: 22,
  },
  {
    id: 'gray-vector',
    label: 'Xám nhạt',
    provider: 'arcgis',
    tiles: [
      'https://server.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Light_Gray_Base/MapServer/tile/{z}/{y}/{x}',
    ],
    attribution: '© Esri',
    maxzoom: 16,
  },
  {
    id: 'dark-gray-vector',
    label: 'Xám đậm',
    provider: 'arcgis',
    tiles: [
      'https://server.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Dark_Gray_Base/MapServer/tile/{z}/{y}/{x}',
    ],
    attribution: '© Esri',
    maxzoom: 16,
  },
  {
    id: 'google-hybrid',
    label: 'Vệ tinh (Nhãn)',
    provider: 'google',
    separatorBefore: true,
    tiles: ['https://mt1.google.com/vt/lyrs=y&x={x}&y={y}&z={z}'],
    attribution: '© Google',
    maxzoom: 22,
  },
  {
    id: 'google-satellite',
    label: 'Vệ tinh (Không)',
    provider: 'google',
    tiles: ['https://mt1.google.com/vt/lyrs=s&x={x}&y={y}&z={z}'],
    attribution: '© Google',
    maxzoom: 22,
  },
  {
    id: 'google-streets',
    label: 'Đường phố',
    provider: 'google',
    tiles: ['https://mt1.google.com/vt/lyrs=m&x={x}&y={y}&z={z}'],
    attribution: '© Google',
    maxzoom: 22,
  },
  {
    id: 'google-terrain',
    label: 'Địa hình',
    provider: 'google',
    tiles: ['https://mt1.google.com/vt/lyrs=p&x={x}&y={y}&z={z}'],
    attribution: '© Google',
    maxzoom: 22,
  },
];

export const BASEMAP_CONFIGS: Record<BasemapId, BasemapConfig> = BASEMAP_OPTIONS.reduce(
  (acc, item) => {
    acc[item.id] = item;
    return acc;
  },
  {} as Record<BasemapId, BasemapConfig>
);

const ArcgisIcon: React.FC = () => (
  <svg
    className="w-3.5 h-3.5 shrink-0 mr-0.5"
    viewBox="0 0 24 24"
    fill="none"
    aria-hidden="true"
  >
    <circle cx="12" cy="12" r="11" fill="#0ea5e9" />
    <path
      d="M3 7h18M1 12h22M3 17h18M12 1v22M8.5 2c-4.5 6-4.5 14 0 20M15.5 2c4.5 6 4.5 14 0 20"
      stroke="white"
      strokeWidth="1.5"
      fill="none"
    />
  </svg>
);

const GoogleIcon: React.FC = () => (
  <svg className="w-3.5 h-3.5 shrink-0 mr-0.5" viewBox="0 0 24 24" aria-hidden="true">
    <path
      d="M22.56 12.25c0-.78-.07-1.53-.2-2.25H12v4.26h5.92c-.26 1.37-1.04 2.53-2.21 3.31v2.77h3.57c2.08-1.92 3.28-4.74 3.28-8.09z"
      fill="#4285F4"
    />
    <path
      d="M12 23c2.97 0 5.46-.98 7.28-2.66l-3.57-2.77c-.98.66-2.23 1.06-3.71 1.06-2.86 0-5.29-1.93-6.16-4.53H2.18v2.84C3.99 20.53 7.7 23 12 23z"
      fill="#34A853"
    />
    <path
      d="M5.84 14.09c-.22-.66-.35-1.36-.35-2.09s.13-1.43.35-2.09V7.07H2.18C1.43 8.55 1 10.22 1 12s.43 3.45 1.18 4.93l2.85-2.22.81-.62z"
      fill="#FBBC05"
    />
    <path
      d="M12 5.38c1.62 0 3.06.56 4.21 1.64l3.15-3.15C17.45 2.09 14.97 1 12 1 7.7 1 3.99 3.47 2.18 7.07l3.66 2.84c.87-2.6 3.3-4.53 6.16-4.53z"
      fill="#EA4335"
    />
  </svg>
);

export const BasemapSwitcher: React.FC = () => {
  const basemap = useGisStore((s) => s.basemap);
  const setBasemap = useGisStore((s) => s.setBasemap);
  const [isOpen, setIsOpen] = useState(false);
  const containerRef = useRef<HTMLDivElement | null>(null);

  const currentLabel = BASEMAP_CONFIGS[basemap]?.label || 'Bản đồ nền';

  useEffect(() => {
    const handleClickOutside = (e: MouseEvent) => {
      if (containerRef.current && !containerRef.current.contains(e.target as Node)) {
        setIsOpen(false);
      }
    };
    const handleKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        setIsOpen(false);
      }
    };
    document.addEventListener('click', handleClickOutside);
    document.addEventListener('keydown', handleKeyDown);
    return () => {
      document.removeEventListener('click', handleClickOutside);
      document.removeEventListener('keydown', handleKeyDown);
    };
  }, []);

  return (
    <div ref={containerRef} className="relative select-none">
      {/* Exclusive gis.vn STUDIO HUD Basemap Pill */}
      <button
        type="button"
        onClick={(e) => {
          e.stopPropagation();
          setIsOpen((prev) => !prev);
        }}
        aria-expanded={isOpen}
        aria-label="Chọn nền bản đồ"
        className="flex items-center gap-1 px-2 py-1 rounded-full bg-slate-950/90 backdrop-blur-md hover:bg-slate-900/95 border border-slate-700/80 hover:border-amber-400/60 text-white font-semibold text-[10px] shadow-xl shadow-black/40 transition-all cursor-pointer"
      >
        <span className="inline-flex items-center justify-center w-4 h-4 rounded-full bg-gradient-to-br from-amber-300 via-amber-400 to-amber-500 text-slate-950 shrink-0 shadow-sm">
          <Layers className="w-2.5 h-2.5 stroke-[2.4]" />
        </span>
        <span className="text-amber-300 font-bold leading-snug truncate max-w-[140px] sm:max-w-none">
          {currentLabel}
        </span>
        <svg
          className={`w-2 h-2 text-slate-300 transition-transform ${
            isOpen ? 'rotate-180' : ''
          }`}
          viewBox="0 0 10 6"
          fill="currentColor"
          aria-hidden="true"
        >
          <path d="M0 0l5 6 5-6H0z" />
        </svg>
      </button>

      {/* Popup danh sách 10 bản đồ nền (6 ArcGIS + 4 Google) */}
      {isOpen && (
        <div
          role="radiogroup"
          aria-label="Chọn nền bản đồ"
          className="absolute bottom-full left-0 mb-2 w-max bg-slate-950/92 backdrop-blur-md rounded-xl p-1 border border-slate-700/80 shadow-xl shadow-black/40 flex flex-col gap-0.5 whitespace-nowrap z-30"
        >
          {BASEMAP_OPTIONS.map((option) => {
            const active = basemap === option.id;
            return (
              <React.Fragment key={option.id}>
                {option.separatorBefore && (
                  <div
                    role="separator"
                    className="h-px my-0.5 bg-slate-800"
                  />
                )}
                <label
                  className={`flex items-center gap-1.5 px-2 py-1 rounded-lg cursor-pointer text-[11px] leading-snug transition-colors ${
                    active
                      ? 'bg-amber-500/[0.14] border border-amber-400/65 text-white font-semibold'
                      : 'border border-transparent hover:bg-slate-800/90 text-slate-200 font-normal'
                  }`}
                >
                  <input
                    type="radio"
                    name="arcgis_basemap"
                    value={option.id}
                    checked={active}
                    onChange={() => setBasemap(option.id)}
                    className="m-0 h-3 w-3 cursor-pointer accent-amber-400"
                  />
                  {option.provider === 'arcgis' ? <ArcgisIcon /> : <GoogleIcon />}
                  <span>{option.label}</span>
                </label>
              </React.Fragment>
            );
          })}
        </div>
      )}
    </div>
  );
};

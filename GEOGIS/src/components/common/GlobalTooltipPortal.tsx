import React, { useEffect, useLayoutEffect, useRef, useState } from 'react';
import { createPortal } from 'react-dom';

export type TooltipPlacement = 'top' | 'bottom' | 'left' | 'right';

interface ActiveTooltipState {
  anchor: HTMLElement;
  text: string;
  preferredPos: TooltipPlacement | null;
}

interface ComputedPosition {
  left: number;
  top: number;
  placement: TooltipPlacement;
  arrowOffset: number;
  ready: boolean;
}

/**
 * Splits a trailing parenthetical hint/shortcut like "Hoàn tác thao tác trước (Ctrl + Z)"
 * into main label + highlighted badge when short enough to be a shortcut/hint.
 */
function parseTooltipContent(raw: string): { main: string; badge: string | null } {
  const match = raw.match(/^(.*?)\s*\(([^()]{2,26})\)\s*$/);
  if (!match) {
    return { main: raw, badge: null };
  }
  return {
    main: match[1].trim(),
    badge: match[2].trim(),
  };
}

function getTooltipGroupClass(group: string): string {
  const normalized = group.toLocaleLowerCase();
  if (normalized.includes('cad')) {
    return 'border-sky-400/35 bg-sky-500/10 text-sky-200';
  }
  if (normalized.includes('bảng') || normalized.includes('gps')) {
    return 'border-emerald-400/35 bg-emerald-500/10 text-emerald-200';
  }
  return 'border-amber-400/35 bg-amber-500/10 text-amber-200';
}

export const GlobalTooltipPortal: React.FC = () => {
  const [active, setActive] = useState<ActiveTooltipState | null>(null);
  const [pos, setPos] = useState<ComputedPosition>({
    left: -9999,
    top: -9999,
    placement: 'top',
    arrowOffset: 16,
    ready: false,
  });

  const tooltipRef = useRef<HTMLDivElement | null>(null);
  const activeAnchorRef = useRef<HTMLElement | null>(null);
  const showTimerRef = useRef<number | null>(null);

  useEffect(() => {
    activeAnchorRef.current = active?.anchor ?? null;
  }, [active]);

  useEffect(() => {
    const clearTimer = () => {
      if (showTimerRef.current !== null) {
        window.clearTimeout(showTimerRef.current);
        showTimerRef.current = null;
      }
    };

    const resolveTooltipTarget = (node: EventTarget | null): HTMLElement | null => {
      if (!(node instanceof Element)) return null;

      // Migrate any native [title] inside the hovered ancestry so OS white tooltips never appear
      let cursor: Element | null = node;
      while (cursor && cursor !== document.body) {
        if (cursor instanceof HTMLElement) {
          const nativeTitle = cursor.getAttribute('title');
          if (nativeTitle !== null) {
            if (nativeTitle.trim() && !cursor.hasAttribute('data-tooltip')) {
              cursor.setAttribute('data-tooltip', nativeTitle.trim());
            }
            cursor.removeAttribute('title');
          }
        }
        cursor = cursor.parentElement;
      }

      const target = node.closest('[data-tooltip]') as HTMLElement | null;
      if (!target) return null;
      if (
        (target as HTMLButtonElement).disabled ||
        target.getAttribute('aria-expanded') === 'true'
      ) {
        return null;
      }
      const text = target.getAttribute('data-tooltip')?.trim();
      if (!text) return null;
      return target;
    };

    const showForTarget = (target: HTMLElement, immediate: boolean) => {
      clearTimer();
      const apply = () => {
        if (!target.isConnected || target.getAttribute('aria-expanded') === 'true') {
          setActive(null);
          return;
        }
        const text = target.getAttribute('data-tooltip')?.trim();
        if (!text) {
          setActive(null);
          return;
        }
        const rawPos = target.getAttribute('data-tooltip-pos');
        const preferredPos: TooltipPlacement | null =
          rawPos === 'left' || rawPos === 'right' || rawPos === 'top' || rawPos === 'bottom'
            ? rawPos
            : null;

        setActive((prev) => {
          if (
            prev &&
            prev.anchor === target &&
            prev.text === text &&
            prev.preferredPos === preferredPos
          ) {
            return prev;
          }
          return { anchor: target, text, preferredPos };
        });
      };

      if (immediate) {
        apply();
      } else {
        showTimerRef.current = window.setTimeout(apply, 65);
      }
    };

    const handleMouseOver = (e: MouseEvent) => {
      const target = resolveTooltipTarget(e.target);
      if (!target) {
        clearTimer();
        setActive(null);
        return;
      }
      if (activeAnchorRef.current === target) return;
      // Instant transition when gliding from one button to an adjacent button
      const isWarm = activeAnchorRef.current !== null;
      showForTarget(target, isWarm);
    };

    const handleMouseOut = (e: MouseEvent) => {
      const current = activeAnchorRef.current;
      const related = e.relatedTarget as Node | null;
      if (current && related && current.contains(related)) {
        return;
      }
      const nextTarget = resolveTooltipTarget(related);
      if (nextTarget) {
        showForTarget(nextTarget, true);
      } else {
        clearTimer();
        setActive(null);
      }
    };

    const handleClick = () => {
      const current = activeAnchorRef.current;
      if (!current) return;
      requestAnimationFrame(() => {
        if (
          !current.isConnected ||
          (current as HTMLButtonElement).disabled ||
          current.getAttribute('aria-expanded') === 'true'
        ) {
          setActive(null);
          return;
        }
        const updatedText = current.getAttribute('data-tooltip')?.trim();
        if (!updatedText) {
          setActive(null);
        } else {
          setActive((prev) => (prev && prev.anchor === current ? { ...prev, text: updatedText } : prev));
        }
      });
    };

    const handleDismiss = () => {
      clearTimer();
      setActive(null);
    };

    document.addEventListener('mouseover', handleMouseOver, true);
    document.addEventListener('mouseout', handleMouseOut, true);
    document.addEventListener('click', handleClick, true);
    document.addEventListener('keydown', handleDismiss, true);
    window.addEventListener('scroll', handleDismiss, true);
    window.addEventListener('wheel', handleDismiss, { passive: true, capture: true });
    window.addEventListener('resize', handleDismiss);
    window.addEventListener('blur', handleDismiss);

    return () => {
      clearTimer();
      document.removeEventListener('mouseover', handleMouseOver, true);
      document.removeEventListener('mouseout', handleMouseOut, true);
      document.removeEventListener('click', handleClick, true);
      document.removeEventListener('keydown', handleDismiss, true);
      window.removeEventListener('scroll', handleDismiss, true);
      window.removeEventListener('wheel', handleDismiss, true);
      window.removeEventListener('resize', handleDismiss);
      window.removeEventListener('blur', handleDismiss);
    };
  }, []);

  useLayoutEffect(() => {
    if (!active || !tooltipRef.current || !active.anchor.isConnected) {
      setPos((p) => (p.ready ? { ...p, ready: false } : p));
      return;
    }

    const rect = active.anchor.getBoundingClientRect();
    if (rect.width === 0 && rect.height === 0) {
      setPos((p) => (p.ready ? { ...p, ready: false } : p));
      return;
    }

    const tipRect = tooltipRef.current.getBoundingClientRect();
    const tw = tipRect.width;
    const th = tipRect.height;
    const vw = window.innerWidth;
    const vh = window.innerHeight;
    const gap = 9;
    const margin = 8;

    let placement: TooltipPlacement = active.preferredPos ?? 'top';
    if (!active.preferredPos) {
      if (rect.right > vw - 150 && rect.left > vw * 0.65 && rect.height < 64) {
        placement = 'left';
      } else if (rect.top < 76) {
        placement = 'bottom';
      } else {
        placement = 'top';
      }
    }

    // Flip automatically if clipped by viewport
    if (placement === 'left' && rect.left - tw - gap < margin) {
      placement = rect.bottom + th + gap <= vh - margin ? 'bottom' : 'top';
    } else if (placement === 'right' && rect.right + tw + gap > vw - margin) {
      placement = rect.bottom + th + gap <= vh - margin ? 'bottom' : 'top';
    } else if (placement === 'top' && rect.top - th - gap < margin) {
      placement = 'bottom';
    } else if (placement === 'bottom' && rect.bottom + th + gap > vh - margin) {
      placement = 'top';
    }

    let left = 0;
    let top = 0;
    let arrowOffset = 16;

    if (placement === 'left' || placement === 'right') {
      left = placement === 'left' ? rect.left - tw - gap : rect.right + gap;
      left = Math.min(Math.max(margin, left), vw - tw - margin);

      const anchorCy = rect.top + rect.height / 2;
      top = Math.min(Math.max(margin, anchorCy - th / 2), vh - th - margin);
      arrowOffset = Math.min(Math.max(10, anchorCy - top), th - 10);
    } else {
      top = placement === 'top' ? rect.top - th - gap : rect.bottom + gap;
      top = Math.min(Math.max(margin, top), vh - th - margin);

      const anchorCx = rect.left + rect.width / 2;
      left = Math.min(Math.max(margin, anchorCx - tw / 2), vw - tw - margin);
      arrowOffset = Math.min(Math.max(12, anchorCx - left), tw - 12);
    }

    setPos({
      left: Math.round(left),
      top: Math.round(top),
      placement,
      arrowOffset: Math.round(arrowOffset),
      ready: true,
    });
  }, [active]);

  if (!active || typeof document === 'undefined') return null;

  const { main, badge } = parseTooltipContent(active.text);
  const tooltipLines = main.split('\n').map((line) => line.trim()).filter(Boolean);

  const arrowStyle: React.CSSProperties =
    pos.placement === 'left'
      ? {
          right: -4.5,
          top: pos.arrowOffset - 4,
        }
      : pos.placement === 'right'
      ? {
          left: -4.5,
          top: pos.arrowOffset - 4,
        }
      : pos.placement === 'top'
      ? {
          bottom: -4.5,
          left: pos.arrowOffset - 4,
        }
      : {
          top: -4.5,
          left: pos.arrowOffset - 4,
        };

  const arrowBorderClass =
    pos.placement === 'left'
      ? 'border-t border-r'
      : pos.placement === 'right'
      ? 'border-b border-l'
      : pos.placement === 'top'
      ? 'border-b border-r'
      : 'border-t border-l';

  return createPortal(
    <div
      ref={tooltipRef}
      role="tooltip"
      style={{
        position: 'fixed',
        left: `${pos.left}px`,
        top: `${pos.top}px`,
        zIndex: 10000,
        opacity: pos.ready ? 1 : 0,
      }}
      className={`pointer-events-none select-none transition-opacity duration-100 ${
        tooltipLines.length > 1 ? 'max-w-[440px]' : 'max-w-[340px]'
      }`}
    >
      <div className="relative bg-[#1B3449] border border-amber-400/70 rounded-lg px-3 py-1.5 shadow-[0_10px_28px_rgba(0,0,0,0.88)] flex items-center gap-2">
        {/* Rotated Pointer Diamond */}
        <span
          style={arrowStyle}
          className={`w-2 h-2 rotate-45 bg-[#1B3449] border-amber-400/70 ${arrowBorderClass} absolute`}
        />

        {/* Amber Accent Indicator */}
        {tooltipLines.length === 1 && <span className="w-1.5 h-1.5 rounded-full bg-amber-400 shrink-0" />}

        {/* Tooltip Copy + Optional Shortcut Badge */}
        <div
          className={`min-w-0 text-xs font-medium text-white leading-snug ${
            tooltipLines.length > 1 ? 'flex flex-col gap-1' : 'flex flex-wrap items-center gap-1.5'
          }`}
        >
          {tooltipLines.length > 1
            ? tooltipLines.map((line, index) => {
                const divider = line.indexOf(':');
                const group = divider >= 0 ? line.slice(0, divider).trim() : '';
                const formats = divider >= 0 ? line.slice(divider + 1).trim() : line;
                return (
                  <div key={`${group}-${index}`} className="flex min-w-0 items-baseline gap-2">
                    {group && (
                      <span
                        className={`shrink-0 rounded border px-1.5 py-0.5 text-[10px] font-bold uppercase tracking-wide ${getTooltipGroupClass(group)}`}
                      >
                        {group}
                      </span>
                    )}
                    <span className="min-w-0 text-[11px] leading-4 text-slate-100">{formats}</span>
                  </div>
                );
              })
            : <span>{main}</span>}
          {badge && (
            <span className="px-1.5 py-[1px] rounded bg-amber-500/20 border border-amber-400/50 text-xs font-mono font-bold text-amber-300 whitespace-nowrap">
              {badge}
            </span>
          )}
        </div>
      </div>
    </div>,
    document.body
  );
};

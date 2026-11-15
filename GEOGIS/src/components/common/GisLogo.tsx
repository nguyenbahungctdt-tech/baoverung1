import React from 'react';

interface GisLogoProps {
  className?: string;
  showWordmark?: boolean;
  subtitle?: string;
}

export const GisLogo: React.FC<GisLogoProps> = ({
  className = 'h-8 w-8',
  showWordmark = false,
  subtitle = 'Bảo Vệ Rừng (BVR)',
}) => {
  const badge = (
    <img
      src={`${import.meta.env.BASE_URL}bvr-logo.webp`}
      alt="Bảo Vệ Rừng (BVR) Logo"
      className={`${className} rounded-lg object-cover shadow-md border border-emerald-400/40 bg-emerald-950`}
    />
  );

  if (!showWordmark) {
    return badge;
  }

  return (
    <div className="flex min-w-0 items-center gap-2 select-none">
      <div className="shrink-0">{badge}</div>
      <div className="flex min-w-0 flex-col justify-center leading-none">
        <span className="text-[15px] font-extrabold tracking-tight text-white">
          Bảo Vệ Rừng <span className="text-emerald-400">(BVR)</span>
        </span>
        {subtitle && (
          <span className="mt-0.5 truncate text-[10.5px] font-medium text-slate-300">
            {subtitle}
          </span>
        )}
      </div>
    </div>
  );
};

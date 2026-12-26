import React from 'react';

interface LogoProps {
  size?: number;
  showWordmark?: boolean;
  subtitle?: string;
}

/**
 * Geometric ResQ-Nova team fox head logo matching the redesigned Android app.
 */
export const ResQNovaLogo: React.FC<LogoProps> = ({
  size = 34,
  showWordmark = false,
  subtitle,
}) => {
  return (
    <div className="inline-flex items-center gap-2.5 select-none">
      <svg
        width={size}
        height={size}
        viewBox="0 0 64 64"
        fill="none"
        xmlns="http://www.w3.org/2000/svg"
        aria-label="ResQ-Nova logo"
        className="shrink-0"
      >
        <path d="M8 6L23 20L32 23L32 56L12 37L8 6Z" fill="#FF7300" />
        <path d="M56 6L41 20L32 23L32 56L52 37L56 6Z" fill="#FF7300" />
        <path d="M23 20L32 17L41 20L32 55L23 20Z" fill="#FF8F2B" />
        <path d="M11 12L19 21L13 28L11 12Z" fill="#081B3D" />
        <path d="M53 12L45 21L51 28L53 12Z" fill="#081B3D" />
        <circle cx="22.5" cy="34" r="2.8" fill="#081B3D" />
        <circle cx="41.5" cy="34" r="2.8" fill="#081B3D" />
        <path d="M27.5 49H36.5L32 57L27.5 49Z" fill="#081B3D" />
      </svg>
      {showWordmark && (
        <div className="leading-tight">
          <div className="font-extrabold tracking-tight text-lg text-[#081B3D]">
            ResQ-Nova
          </div>
          {subtitle && (
            <div className="text-[11px] font-medium text-[#475569]">
              {subtitle}
            </div>
          )}
        </div>
      )}
    </div>
  );
};

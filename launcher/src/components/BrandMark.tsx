interface BrandMarkProps {
  size?: number;
  showOrbit?: boolean;
}

export function BrandMark({ size = 46, showOrbit = false }: BrandMarkProps) {
  const uid = showOrbit ? 'hero' : 'compact';
  return (
    <svg
      className={showOrbit ? 'brand-mark brand-mark--hero' : 'brand-mark'}
      width={size}
      height={size}
      viewBox="0 0 96 96"
      role="img"
      aria-label="Spyglass Client 标志"
    >
      <defs>
        <linearGradient id={`sg-edge-${uid}`} x1="0" y1="0" x2="1" y2="1">
          <stop offset="0%" stopColor="#27D9F2" />
          <stop offset="100%" stopColor="#895BFF" />
        </linearGradient>
        <linearGradient id={`sg-lens-${uid}`} x1="0" y1="0" x2="1" y2="1">
          <stop offset="0%" stopColor="#27D9F2" stopOpacity="0.92" />
          <stop offset="55%" stopColor="#3C9CFF" stopOpacity="0.42" />
          <stop offset="100%" stopColor="#895BFF" stopOpacity="0.88" />
        </linearGradient>
        <radialGradient id={`sg-core-${uid}`} cx="38%" cy="32%" r="70%">
          <stop offset="0%" stopColor="#F3F7FF" stopOpacity="0.96" />
          <stop offset="46%" stopColor="#27D9F2" stopOpacity="0.52" />
          <stop offset="100%" stopColor="#080B14" stopOpacity="0.2" />
        </radialGradient>
      </defs>
      <rect x="9" y="9" width="78" height="78" rx="24" fill="#0A1022" stroke={`url(#sg-edge-${uid})`} strokeWidth="2.5" />
      <circle cx="42" cy="42" r="22" fill={`url(#sg-lens-${uid})`} stroke="#F3F7FF" strokeOpacity="0.72" strokeWidth="2" />
      <circle cx="42" cy="42" r="12.5" fill={`url(#sg-core-${uid})`} />
      <path d="M42 25.5 A16.5 16.5 0 0 0 42 58.5" fill="none" stroke="#895BFF" strokeOpacity="0.72" strokeWidth="3.4" strokeLinecap="round" />
      <circle cx="34" cy="34" r="3.6" fill="#F3F7FF" fillOpacity="0.92" />
      <path d="M58.5 58.5 L77 77" stroke={`url(#sg-edge-${uid})`} strokeWidth="8" strokeLinecap="round" />
      <path d="M60.5 60.5 L75.5 75.5" stroke="#F3F7FF" strokeOpacity="0.34" strokeWidth="1.5" strokeLinecap="round" />
      <path d="M23 54 C31 70 52 75 68 63" fill="none" stroke="#27D9F2" strokeOpacity="0.22" strokeWidth="2" strokeLinecap="round" />
    </svg>
  );
}

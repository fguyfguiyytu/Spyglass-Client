import logoUrl from '../assets/brand/spyglass-logo.png';

interface BrandMarkProps {
  size?: number;
  showOrbit?: boolean;
}

export function BrandMark({ size = 46 }: BrandMarkProps) {
  return (
    <img
      className="brand-mark"
      width={size}
      height={size}
      src={logoUrl}
      alt="Spyglass Client 标志"
      draggable={false}
    />
  );
}

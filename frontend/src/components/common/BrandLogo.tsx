import { cn } from '@/lib/utils';

interface BrandLogoProps {
  subtitle?: string;
  compact?: boolean;
  className?: string;
}

export function BrandLogo({ subtitle, compact = false, className }: BrandLogoProps) {
  return (
    <span className={cn('inline-flex items-center gap-2.5 shrink-0', className)}>
      <span
        className="flex h-9 w-9 items-center justify-center rounded-xl shadow-glow"
        style={{ background: 'linear-gradient(135deg, #ff6b35, #ff8a47 58%, #ffc857)' }}
        aria-hidden="true"
      >
        <svg viewBox="0 0 24 24" className="h-5 w-5" fill="none">
          <circle cx="12" cy="13.5" r="6.5" fill="#09090B" />
          <path d="M12 7C12 5 13.6 3.7 15.2 3.7" stroke="#09090B" strokeWidth="2.1" strokeLinecap="round" />
          <path
            d="M9.2 7.6C10.2 8.4 11.1 8.8 12 8.8C12.9 8.8 13.8 8.4 14.8 7.6"
            stroke="#FFC857"
            strokeWidth="1.8"
            strokeLinecap="round"
          />
        </svg>
      </span>
      {!compact && (
        <span className="flex flex-col leading-none">
          <span className="font-display text-[16px] font-bold tracking-tight text-charcoal">
            Tomato <span className="text-brand-text">Live</span>
          </span>
          {subtitle && (
            <span className="mt-0.5 text-[11px] font-medium text-muted-foreground">{subtitle}</span>
          )}
        </span>
      )}
    </span>
  );
}

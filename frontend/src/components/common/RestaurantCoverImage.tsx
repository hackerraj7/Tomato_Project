import { useState } from 'react';
import { Store } from 'lucide-react';
import { cn } from '@/lib/utils';

interface RestaurantCoverImageProps {
  src: string | null;
  alt: string;
  className?: string;
  aspectClassName?: string;
  children?: React.ReactNode;
}

export function RestaurantCoverImage({
  src,
  alt,
  className,
  aspectClassName = 'aspect-[2.1/1]',
  children,
}: RestaurantCoverImageProps) {
  const [failedSrc, setFailedSrc] = useState<string | null>(null);
  const showImage = Boolean(src && failedSrc !== src);

  return (
    <div
      className={cn(
        'relative overflow-hidden bg-gradient-to-br from-[#23140e] via-[#171214] to-[#0e0d10]',
        aspectClassName,
        className,
      )}
    >
      {showImage ? (
        <img
          src={src!}
          alt={alt}
          loading="lazy"
          onError={() => setFailedSrc(src)}
          className="h-full w-full object-cover transition-transform duration-500 group-hover:scale-105"
        />
      ) : (
        <div
          className="flex h-full w-full items-center justify-center"
          style={{
            backgroundImage:
              'radial-gradient(22rem 12rem at 20% 20%, rgba(255, 107, 53, 0.24), transparent 65%), radial-gradient(18rem 10rem at 85% 85%, rgba(255, 200, 87, 0.16), transparent 65%)',
          }}
        >
          <span className="flex h-12 w-12 items-center justify-center rounded-2xl border border-[#ff6b35]/30 bg-[#ff6b35]/10 text-[#ff8559]">
            <Store className="h-6 w-6" aria-hidden="true" />
          </span>
        </div>
      )}

      {/* Bottom-to-top readability scrim */}
      <div
        aria-hidden="true"
        className="pointer-events-none absolute inset-0 bg-gradient-to-t from-black/75 via-black/15 to-transparent"
      />

      {children}
    </div>
  );
}

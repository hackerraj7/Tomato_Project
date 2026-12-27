import { useState } from 'react';
import { MapPin, Minus, Plus } from 'lucide-react';
import { Button } from '@/components/ui/button';

function latLngToTile(lat: number, lng: number, zoom: number) {
  const n = Math.pow(2, zoom);
  const x = Math.floor(((lng + 180) / 360) * n);
  const latRad = (lat * Math.PI) / 180;
  const y = Math.floor(
    ((1 - Math.log(Math.tan(latRad) + 1 / Math.cos(latRad)) / Math.PI) / 2) * n,
  );
  return { x, y };
}

interface RiderLocationMapProps {
  latitude: number | null;
  longitude: number | null;
  accuracyMeters?: number | null;
}

/**
 * Lightweight OpenStreetMap tile viewer centered on the rider's coordinates.
 * Uses standard Web Mercator slippy-map tiles directly (zero extra runtime bundle)
 * with graceful fallback when tiles are unreachable in offline environments.
 */
export function RiderLocationMap({ latitude, longitude, accuracyMeters }: RiderLocationMapProps) {
  const [zoom, setZoom] = useState(15);
  const [tileError, setTileError] = useState(false);

  if (latitude === null || longitude === null) {
    return (
      <div className="flex h-52 flex-col items-center justify-center rounded-xl border border-dashed border-border bg-muted/30 px-4 text-center">
        <MapPin className="h-6 w-6 text-muted-foreground" aria-hidden="true" />
        <p className="mt-2 text-xs font-medium text-charcoal">No GPS fix yet</p>
        <p className="mt-0.5 text-[11px] text-muted-foreground">
          Grant location permission and go online to display your live position.
        </p>
      </div>
    );
  }

  const centerTile = latLngToTile(latitude, longitude, zoom);

  return (
    <div className="relative overflow-hidden rounded-xl border border-border bg-muted/40">
      <div className="relative h-56 w-full overflow-hidden">
        {!tileError ? (
          <div className="grid h-full w-full grid-cols-3 grid-rows-1">
            {[-1, 0, 1].map((dx) => (
              <img
                key={`${zoom}-${centerTile.x + dx}-${centerTile.y}`}
                src={`https://tile.openstreetmap.org/${zoom}/${centerTile.x + dx}/${centerTile.y}.png`}
                alt=""
                aria-hidden="true"
                className="h-full w-full object-cover"
                onError={() => setTileError(true)}
              />
            ))}
          </div>
        ) : (
          <div className="flex h-full w-full flex-col items-center justify-center bg-warm/70 px-4 text-center">
            <MapPin className="h-6 w-6 text-brand-text" aria-hidden="true" />
            <p className="mt-1 text-xs font-semibold text-charcoal">Map tiles unavailable offline</p>
            <p className="mt-0.5 font-mono text-[11px] text-muted-foreground">
              {latitude.toFixed(5)}, {longitude.toFixed(5)}
            </p>
          </div>
        )}

        {/* Center Rider Pin */}
        {!tileError && (
          <div className="pointer-events-none absolute inset-0 flex items-center justify-center">
            <span className="flex h-10 w-10 items-center justify-center rounded-full bg-brand/20">
              <span className="flex h-5 w-5 items-center justify-center rounded-full border-2 border-white bg-brand shadow-sm">
                <span className="h-1.5 w-1.5 rounded-full bg-white" />
              </span>
            </span>
          </div>
        )}

        {/* Zoom Controls */}
        <div className="absolute right-2 top-2 flex flex-col gap-1">
          <Button
            type="button"
            variant="outline"
            size="icon"
            aria-label="Zoom in map"
            className="h-7 w-7 bg-white/95"
            onClick={() => setZoom((z) => Math.min(18, z + 1))}
          >
            <Plus className="h-3.5 w-3.5" aria-hidden="true" />
          </Button>
          <Button
            type="button"
            variant="outline"
            size="icon"
            aria-label="Zoom out map"
            className="h-7 w-7 bg-white/95"
            onClick={() => setZoom((z) => Math.max(10, z - 1))}
          >
            <Minus className="h-3.5 w-3.5" aria-hidden="true" />
          </Button>
        </div>
      </div>

      {/* Coordinates & Attribution */}
      <div className="flex flex-wrap items-center justify-between gap-2 border-t border-border bg-white px-3 py-2 text-[11px] text-muted-foreground">
        <span className="font-mono text-charcoal">
          {latitude.toFixed(5)}, {longitude.toFixed(5)}
          {accuracyMeters !== null && accuracyMeters !== undefined && (
            <span className="ml-1.5 text-muted-foreground">±{Math.round(accuracyMeters)}m</span>
          )}
        </span>
        <a
          href="https://www.openstreetmap.org/copyright"
          target="_blank"
          rel="noreferrer"
          className="underline hover:text-charcoal"
        >
          © OpenStreetMap
        </a>
      </div>
    </div>
  );
}

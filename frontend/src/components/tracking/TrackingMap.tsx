import { useState } from 'react';
import { Bike, Home, MapPin, Minus, Plus, Store } from 'lucide-react';
import { Button } from '@/components/ui/button';
import type {
  AssignedRiderTrackingDto,
  DeliveryDestinationDto,
  RestaurantLocationDto,
} from '@/types/tracking';

function latLngToTile(lat: number, lng: number, zoom: number) {
  const n = Math.pow(2, zoom);
  const x = Math.floor(((lng + 180) / 360) * n);
  const latRad = (lat * Math.PI) / 180;
  const y = Math.floor(
    ((1 - Math.log(Math.tan(latRad) + 1 / Math.cos(latRad)) / Math.PI) / 2) * n,
  );
  return { x, y };
}

interface TrackingMapProps {
  restaurant: RestaurantLocationDto | null;
  delivery: DeliveryDestinationDto;
  assignedRider: AssignedRiderTrackingDto | null;
}

export function TrackingMap({ restaurant, delivery, assignedRider }: TrackingMapProps) {
  const [zoom, setZoom] = useState(14);
  const [tileError, setTileError] = useState(false);

  const riderFresh =
    Boolean(assignedRider?.location?.fresh) &&
    assignedRider?.location?.latitude !== null &&
    assignedRider?.location?.longitude !== null;

  const focusLat =
    (riderFresh ? assignedRider?.location?.latitude : null) ??
    restaurant?.latitude ??
    delivery.latitude;
  const focusLng =
    (riderFresh ? assignedRider?.location?.longitude : null) ??
    restaurant?.longitude ??
    delivery.longitude;

  if (focusLat === null || focusLat === undefined || focusLng === null || focusLng === undefined) {
    return (
      <div className="flex h-60 flex-col items-center justify-center rounded-xl border border-dashed border-border bg-muted/30 px-4 text-center">
        <MapPin className="h-6 w-6 text-muted-foreground" aria-hidden="true" />
        <p className="mt-2 text-xs font-medium text-charcoal">Map coordinates unavailable</p>
        <p className="mt-0.5 text-[11px] text-muted-foreground">
          Add restaurant or delivery coordinates to preview the OpenStreetMap tracking view.
        </p>
      </div>
    );
  }

  const centerTile = latLngToTile(focusLat, focusLng, zoom);

  return (
    <div className="overflow-hidden rounded-xl border border-border bg-white">
      <div className="relative h-64 w-full overflow-hidden bg-muted/30">
        {!tileError ? (
          <div className="grid h-full w-full grid-cols-3">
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
              {focusLat.toFixed(5)}, {focusLng.toFixed(5)}
            </p>
          </div>
        )}

        {/* Active Center Pin (Rider ONLY when assigned & fresh) */}
        {!tileError && (
          <div className="pointer-events-none absolute inset-0 flex items-center justify-center">
            <span
              aria-label={riderFresh ? 'Assigned rider marker' : 'Order location marker'}
              className={`flex h-10 w-10 items-center justify-center rounded-full border-2 border-white text-white shadow-md ${
                riderFresh ? 'bg-brand' : 'bg-charcoal'
              }`}
            >
              {riderFresh ? (
                <Bike className="h-5 w-5" aria-hidden="true" />
              ) : (
                <Store className="h-4 w-4" aria-hidden="true" />
              )}
            </span>
          </div>
        )}

        <div className="absolute right-2 top-2 flex flex-col gap-1">
          <Button
            type="button"
            variant="outline"
            size="icon"
            aria-label="Zoom in tracking map"
            className="h-7 w-7 bg-white/95"
            onClick={() => setZoom((z) => Math.min(18, z + 1))}
          >
            <Plus className="h-3.5 w-3.5" aria-hidden="true" />
          </Button>
          <Button
            type="button"
            variant="outline"
            size="icon"
            aria-label="Zoom out tracking map"
            className="h-7 w-7 bg-white/95"
            onClick={() => setZoom((z) => Math.max(10, z - 1))}
          >
            <Minus className="h-3.5 w-3.5" aria-hidden="true" />
          </Button>
        </div>
      </div>

      {/* Location Legend */}
      <div className="grid gap-2 border-t border-border bg-white p-3 text-xs sm:grid-cols-3">
        <div className="flex items-start gap-1.5">
          <Store className="mt-0.5 h-3.5 w-3.5 shrink-0 text-charcoal" aria-hidden="true" />
          <div className="min-w-0">
            <p className="font-semibold text-charcoal">Restaurant</p>
            <p className="truncate text-[11px] text-muted-foreground">
              {restaurant?.name || '—'}
            </p>
          </div>
        </div>
        <div className="flex items-start gap-1.5">
          <Home className="mt-0.5 h-3.5 w-3.5 shrink-0 text-success" aria-hidden="true" />
          <div className="min-w-0">
            <p className="font-semibold text-charcoal">Delivery</p>
            <p className="truncate text-[11px] text-muted-foreground">{delivery.addressLine}</p>
          </div>
        </div>
        <div className="flex items-start gap-1.5">
          <Bike
            className={`mt-0.5 h-3.5 w-3.5 shrink-0 ${
              riderFresh ? 'text-brand-text' : 'text-muted-foreground'
            }`}
            aria-hidden="true"
          />
          <div className="min-w-0">
            <p className="font-semibold text-charcoal">Rider</p>
            <p className="truncate text-[11px] text-muted-foreground">
              {!assignedRider
                ? 'Not assigned yet'
                : riderFresh
                  ? `${assignedRider.location?.latitude?.toFixed(4)}, ${assignedRider.location?.longitude?.toFixed(4)}`
                  : 'GPS temporarily unavailable'}
            </p>
          </div>
        </div>
      </div>
      <div className="flex justify-end border-t border-border bg-muted/20 px-3 py-1 text-[10px] text-muted-foreground">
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

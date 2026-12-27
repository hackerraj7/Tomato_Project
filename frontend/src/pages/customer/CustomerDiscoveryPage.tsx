import { useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import {
  ChevronLeft,
  ChevronRight,
  Clock,
  MapPin,
  Search,
  Store,
} from 'lucide-react';
import { Card, CardContent } from '@/components/ui/card';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Skeleton } from '@/components/ui/skeleton';
import { EmptyState } from '@/components/common/EmptyState';
import { ErrorState } from '@/components/common/ErrorState';
import { RestaurantCoverImage } from '@/components/common/RestaurantCoverImage';
import { useDiscoverRestaurants } from '@/hooks/useCustomer';
import { env } from '@/config/env';
import { cn } from '@/lib/utils';

const CUISINE_FILTERS = ['All', 'Biryani', 'North Indian', 'Pizza', 'Burgers', 'Chinese', 'Desserts'];

function resolveImage(url: string | null): string | null {
  if (!url) return null;
  if (url.startsWith('http://') || url.startsWith('https://')) return url;
  return `${env.apiBaseUrl}${url}`;
}

export function CustomerDiscoveryPage() {
  const [searchParams] = useSearchParams();
  const [search, setSearch] = useState(searchParams.get('search') ?? '');
  const [cuisine, setCuisine] = useState('');
  const [city, setCity] = useState('');
  const [openOnly, setOpenOnly] = useState(false);
  const [sort, setSort] = useState('');
  const [page, setPage] = useState(0);

  const { data, isLoading, isError, refetch } = useDiscoverRestaurants({
    page,
    size: 24,
    search,
    cuisine,
    city,
    openOnly,
    sort,
  });

  return (
    <div className="space-y-6">
      <div className="space-y-1">
        <h1 className="font-display text-3xl font-bold tracking-tight text-charcoal">
          Discover <span className="gradient-text-bazaar">restaurants</span>
        </h1>
        <p className="text-sm text-muted-foreground">
          Showing approved, active partner kitchens from the live Tomato Live catalogue.
        </p>
      </div>

      {/* Filters Toolbar */}
      <div className="glass-card space-y-3 rounded-[20px] p-4 sm:p-5">
        <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
          <div className="relative lg:col-span-2">
            <label htmlFor="discover-search" className="visually-hidden">
              Search restaurants
            </label>
            <Search
              className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-muted-foreground"
              aria-hidden="true"
            />
            <Input
              id="discover-search"
              type="search"
              value={search}
              onChange={(e) => {
                setSearch(e.target.value);
                setPage(0);
              }}
              placeholder="Search restaurant name or cuisine..."
              className="pl-9"
            />
          </div>

          <Input
            aria-label="Filter by city"
            placeholder="City (e.g. Hyderabad)"
            value={city}
            onChange={(e) => {
              setCity(e.target.value);
              setPage(0);
            }}
          />

          <select
            aria-label="Sort restaurants"
            value={sort}
            onChange={(e) => setSort(e.target.value)}
            className="h-10 rounded-xl border border-input bg-white px-3 text-sm text-charcoal"
          >
            <option value="">Open first</option>
            <option value="prep_asc">Fastest prep time</option>
            <option value="min_order_asc">Lowest minimum order</option>
            <option value="name_asc">Name A–Z</option>
          </select>
        </div>

        <div className="flex flex-wrap items-center justify-between gap-3 pt-1">
          <div className="flex flex-wrap gap-2" role="group" aria-label="Filter by cuisine">
            {CUISINE_FILTERS.map((c) => {
              const value = c === 'All' ? '' : c;
              const active = cuisine === value;
              return (
                <button
                  key={c}
                  type="button"
                  onClick={() => {
                    setCuisine(value);
                    setPage(0);
                  }}
                  aria-pressed={active}
                  className={cn(
                    'rounded-full px-3.5 py-1.5 text-xs font-semibold transition-all',
                    active ? 'btn-bazaar-primary' : 'btn-bazaar-secondary text-[var(--ink-secondary)]',
                  )}
                >
                  {c}
                </button>
              );
            })}
          </div>

          <label className="inline-flex cursor-pointer items-center gap-2 text-xs font-semibold text-charcoal">
            <input
              type="checkbox"
              checked={openOnly}
              onChange={(e) => {
                setOpenOnly(e.target.checked);
                setPage(0);
              }}
              className="h-4 w-4 rounded border-input accent-brand"
            />
            Open now only
          </label>
        </div>
      </div>

      {/* Results */}
      {isLoading ? (
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
          {[1, 2, 3, 4, 5, 6].map((i) => (
            <Skeleton key={i} className="h-64 w-full rounded-[20px]" />
          ))}
        </div>
      ) : isError ? (
        <ErrorState
          title="Unable to load restaurants"
          message="Check that the backend API is running and try again."
          onRetry={() => void refetch()}
        />
      ) : !data || data.content.length === 0 ? (
        <EmptyState
          icon={Store}
          title="No matching restaurants found"
          description="Try clearing your filters or check back once an administrator approves partner kitchens."
        />
      ) : (
        <div className="space-y-6">
          <div className="grid gap-5 sm:grid-cols-2 lg:grid-cols-3">
            {data.content.map((r) => {
              const img = resolveImage(r.bannerImageUrl ?? r.restaurantImageUrl);
              return (
                <Link
                  key={r.id}
                  to={`/customer/restaurants/${r.id}`}
                  className="group block rounded-[20px] focus-visible:outline-2"
                >
                  <Card className="card-sweep h-full overflow-hidden rounded-[20px]">
                    <RestaurantCoverImage src={img} alt={r.restaurantName} aspectClassName="aspect-[16/10]">
                      <div className="absolute right-3 top-3 z-10">
                        <span
                          className={cn(
                            'inline-flex items-center gap-1.5 rounded-full border px-2.5 py-0.5 text-[11px] font-semibold backdrop-blur-md',
                            r.isOpen
                              ? 'border-emerald-400/35 bg-black/75 text-emerald-300'
                              : 'border-white/15 bg-black/75 text-zinc-300',
                          )}
                        >
                          <span
                            className={cn(
                              'h-1.5 w-1.5 rounded-full',
                              r.isOpen ? 'bg-emerald-400' : 'bg-zinc-400',
                            )}
                            aria-hidden="true"
                          />
                          {r.isOpen ? 'Open' : 'Closed'}
                        </span>
                      </div>
                      <div className="absolute bottom-3 left-4 right-4 z-10">
                        <h2 className="truncate font-display text-base font-bold text-[#f5f1ea] group-hover:text-[#ffc857]">
                          {r.restaurantName}
                        </h2>
                        <p className="truncate text-xs text-[#d4cfc7]">
                          {r.cuisineTypes.join(' · ') || 'Kitchen'}
                        </p>
                      </div>
                    </RestaurantCoverImage>

                    <CardContent className="relative z-10 space-y-2.5 p-4">
                      <div className="flex flex-wrap items-center justify-between gap-2 text-xs text-muted-foreground">
                        <span className="inline-flex items-center gap-1">
                          <Clock className="h-3.5 w-3.5 text-[#ff8559]" aria-hidden="true" />
                          {r.averagePreparationMinutes} min prep
                        </span>
                        <span className="font-semibold text-[#ffc857]">
                          Min ₹{Number(r.minimumOrderAmount).toFixed(0)}
                        </span>
                      </div>

                      <p className="flex items-center gap-1 truncate border-t border-[var(--border-subtle)] pt-2.5 text-[11px] text-muted-foreground">
                        <MapPin className="h-3 w-3 shrink-0 text-[#ff8559]" aria-hidden="true" />
                        {r.city}, {r.state}
                      </p>
                    </CardContent>
                  </Card>
                </Link>
              );
            })}
          </div>

          {data.totalPages > 1 && (
            <div className="flex items-center justify-between text-xs text-muted-foreground">
              <span>
                Page {data.page + 1} of {data.totalPages} ({data.totalElements} restaurants)
              </span>
              <div className="flex items-center gap-2">
                <Button
                  variant="outline"
                  size="sm"
                  disabled={data.first}
                  onClick={() => setPage((p) => Math.max(0, p - 1))}
                >
                  <ChevronLeft className="h-3.5 w-3.5" aria-hidden="true" />
                  Previous
                </Button>
                <Button
                  variant="outline"
                  size="sm"
                  disabled={data.last}
                  onClick={() => setPage((p) => p + 1)}
                >
                  Next
                  <ChevronRight className="h-3.5 w-3.5" aria-hidden="true" />
                </Button>
              </div>
            </div>
          )}
        </div>
      )}
    </div>
  );
}

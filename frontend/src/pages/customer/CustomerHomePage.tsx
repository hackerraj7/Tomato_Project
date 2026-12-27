import { useEffect, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import {
  ArrowRight,
  Bike,
  CheckCircle2,
  Clock,
  Flame,
  Lock,
  MapPin,
  Pause,
  Pizza,
  Play,
  Salad,
  ShieldCheck,
  Soup,
  Sparkles,
  Store,
  UtensilsCrossed,
  WifiOff,
  X,
  Zap,
} from 'lucide-react';
import { Button } from '@/components/ui/button';
import { Badge } from '@/components/ui/badge';
import { Card, CardContent } from '@/components/ui/card';
import { EmptyState } from '@/components/common/EmptyState';
import { Skeleton } from '@/components/ui/skeleton';
import { RestaurantCoverImage } from '@/components/common/RestaurantCoverImage';
import { useHealthCheck } from '@/hooks/useHealthCheck';
import { usePublicRestaurants } from '@/hooks/useRestaurant';
import { useAuthStore } from '@/stores/auth.store';
import { ROLE_PORTALS } from '@/types/roles';
import { ROLE_DASHBOARD_PATH } from '@/types/auth';
import { env } from '@/config/env';
import { cn } from '@/lib/utils';

const AI_PROMPTS = [
  '“Where is my latest order right now?”',
  '“Why is my delivery taking longer than expected?”',
  '“Has my payment been verified by webhook?”',
  '“What is my rider’s live ETA?”',
];

const CUISINE_TICKER = [
  'Hyderabadi Dum Biryani',
  'Wood-Fired Margherita',
  'Grilled Paneer Grain Bowls',
  'Double Smash Burgers',
  'Street Tacos',
  'Tonkotsu Ramen & Sushi',
  'Charcoal Seekh Kebabs',
  'Mumbai Butter Pav Bhaji',
  'Belgian Sugar Waffles',
  'Malabar Fish Curry',
  'Crispy Masala Dosa',
  'Hakka Chow Mein',
];

const CUISINE_CATEGORIES = [
  { id: 'biryani', label: 'Biryani', query: 'Biryani', icon: Flame },
  { id: 'indian', label: 'Indian', query: 'Indian', icon: Soup },
  { id: 'pizza', label: 'Pizza', query: 'Pizza', icon: Pizza },
  { id: 'healthy', label: 'Healthy Bowls', query: 'Healthy', icon: Salad },
  { id: 'fast', label: 'Fast Food', query: 'Fast Food', icon: Clock },
];

const PORTAL_BADGES = {
  customer: {
    tag: 'Order Live',
    sub: 'Browse kitchens, pay securely & track GPS',
    tone: 'bg-emerald-500/15 text-emerald-400 border-emerald-500/30',
  },
  restaurant: {
    tag: 'Kitchen',
    sub: 'Manage menus, accept paid orders & mark ready',
    tone: 'bg-amber-500/15 text-amber-400 border-amber-500/30',
  },
  rider: {
    tag: 'Fleet',
    sub: 'Share GPS, accept offers & complete drops',
    tone: 'bg-sky-500/15 text-sky-400 border-sky-500/30',
  },
  admin: {
    tag: 'Ops HQ',
    sub: 'Approvals, dispatch metrics & live analytics',
    tone: 'bg-[#ff6b35]/15 text-[#ff8559] border-[#ff6b35]/30',
  },
};

const PORTAL_ICONS = {
  customer: UtensilsCrossed,
  restaurant: Store,
  rider: Bike,
  admin: ShieldCheck,
};

const FEATURE_HIGHLIGHTS = [
  {
    icon: ShieldCheck,
    title: 'HMAC-SHA256 Payments',
    description:
      'Signed webhook verification with timestamp freshness, raw-body integrity, and idempotent order eligibility.',
  },
  {
    icon: Zap,
    title: 'Atomic Zero-Double Dispatch',
    description:
      'Redis Streams async queue paired with PostgreSQL row locks so no order is ever assigned to two riders.',
  },
  {
    icon: Sparkles,
    title: 'Grounded AI Support',
    description:
      'Live order lookups, delay-reason diagnostics, and multi-turn chat backed by real backend tool calls.',
  },
];

function resolveImage(url: string | null): string | null {
  if (!url) return null;
  if (url.startsWith('http://') || url.startsWith('https://')) return url;
  return `${env.apiBaseUrl}${url}`;
}

export function CustomerHomePage() {
  const { data: health, isError, isLoading } = useHealthCheck();
  const user = useAuthStore((s) => s.user);
  const [searchParams, setSearchParams] = useSearchParams();
  const [selectedCuisine, setSelectedCuisine] = useState('');
  const [promptIndex, setPromptIndex] = useState(0);
  const [motionPaused, setMotionPaused] = useState(false);

  useEffect(() => {
    if (motionPaused) return;
    const timer = window.setInterval(() => {
      setPromptIndex((prev) => (prev + 1) % AI_PROMPTS.length);
    }, 3400);
    return () => window.clearInterval(timer);
  }, [motionPaused]);

  const searchTerm = (searchParams.get('search') ?? '').trim();

  const restaurantsQuery = usePublicRestaurants({
    page: 0,
    size: 24,
    search: searchTerm || undefined,
    cuisine: selectedCuisine || undefined,
  });

  const restaurants = restaurantsQuery.data?.content ?? [];
  const hasFilters = Boolean(searchTerm || selectedCuisine);

  const handleCuisineClick = (cuisineQuery: string) => {
    setSelectedCuisine((prev) => (prev === cuisineQuery ? '' : cuisineQuery));
  };

  const clearFilters = () => {
    setSelectedCuisine('');
    if (searchParams.has('search')) {
      const next = new URLSearchParams(searchParams);
      next.delete('search');
      setSearchParams(next);
    }
  };

  return (
    <div className={cn('relative pb-6', motionPaused && 'bazaar-motion-paused')}>
      {/* Scroll-driven top progress indicator (pure compositor CSS) */}
      <div className="bazaar-scroll-progress" aria-hidden="true" />

      {/* Drifting ambient ember bokeh orbs behind hero */}
      <div aria-hidden="true" className="pointer-events-none fixed inset-0 overflow-hidden z-0">
        <div
          className="bazaar-orb bazaar-orb-a h-72 w-72 -top-12 -left-16"
          style={{ background: 'radial-gradient(circle, rgba(255,107,53,0.48), transparent 70%)' }}
        />
        <div
          className="bazaar-orb bazaar-orb-b h-80 w-80 top-40 -right-24"
          style={{ background: 'radial-gradient(circle, rgba(255,200,87,0.34), transparent 70%)' }}
        />
      </div>

      {/* Edge-to-Edge Full-Viewport Animated Food Hero (ONLY on front page '/', tight & balanced on ultrawide!) */}
      <section className="hero-fullbleed z-10 py-6 sm:py-8 lg:py-9">
        {/* Animated full-viewport background photo — vivid slow zoom in & zoom out */}
        <img
          src="/hero-bazaar.jpg"
          alt=""
          aria-hidden="true"
          className="bazaar-kenburns pointer-events-none absolute inset-0 h-full w-full object-cover object-center"
        />
        <div aria-hidden="true" className="hero-bg-scrim pointer-events-none absolute inset-0" />

        <div className="relative z-10 mx-auto grid w-full max-w-[1600px] gap-8 px-5 sm:px-8 lg:grid-cols-[1.3fr_minmax(420px,490px)] lg:items-center lg:gap-12 lg:px-12 xl:px-14">
          {/* Left Hero Column — crisp white typography over vivid dark scrim in BOTH dark & light mode */}
          <div className="space-y-5">
            <div className="bazaar-enter flex flex-wrap items-center justify-between gap-2">
              <span className="inline-flex items-center gap-2 rounded-full border border-[#ffc857]/45 bg-black/55 px-3.5 py-1.5 text-xs font-semibold text-[#ffd166] backdrop-blur-md">
                <Zap className="h-3.5 w-3.5" aria-hidden="true" />
                Live Dispatch · Real-Time Food Delivery
              </span>
              <button
                type="button"
                onClick={() => setMotionPaused((p) => !p)}
                aria-label={motionPaused ? 'Play homepage animations' : 'Pause homepage animations'}
                className="inline-flex items-center gap-1.5 rounded-full border border-white/20 bg-black/55 px-3 py-1 text-[11px] font-medium text-[#f5f1ea] backdrop-blur-md transition-colors hover:border-[#ff6b35]/60"
              >
                {motionPaused ? (
                  <>
                    <Play className="h-3 w-3 text-[#ff8559]" aria-hidden="true" />
                    <span>Play motion</span>
                  </>
                ) : (
                  <>
                    <Pause className="h-3 w-3 text-[#ffc857]" aria-hidden="true" />
                    <span>Pause motion</span>
                  </>
                )}
              </button>
            </div>

            <h1 className="bazaar-enter bazaar-delay-1 hero-text-shadow font-display text-4xl font-bold leading-[1.03] tracking-tight text-white sm:text-5xl lg:text-[60px] xl:text-[68px]">
              Fresh Meals,
              <br />
              <span className="hero-gradient-text">Delivered Live.</span>
            </h1>

            <p className="bazaar-enter bazaar-delay-2 hero-text-shadow max-w-2xl text-sm leading-relaxed text-[#f1ece4] sm:text-base xl:text-[17px]">
              Order from approved local kitchens with signed payment verification, asynchronous
              PostGIS rider dispatch, live SSE tracking with ETA, and grounded AI order support.
            </p>

            {/* Floating Live Status Chips right over the full-screen animated backdrop */}
            <div className="bazaar-enter bazaar-delay-3 flex flex-wrap items-center gap-2.5">
              <span className="bazaar-float-a inline-flex items-center gap-2 rounded-full border border-white/20 bg-black/65 px-3.5 py-1.5 text-xs font-semibold text-[#f5f1ea] backdrop-blur-md">
                <span className="h-2 w-2 rounded-full bg-emerald-400 shadow-[0_0_8px_#4ade80]" aria-hidden="true" />
                {restaurantsQuery.data?.totalElements ?? (restaurantsQuery.isLoading ? '…' : 0)} Kitchens Live
              </span>
              <span className="bazaar-float-b inline-flex items-center gap-1.5 rounded-full border border-[#ffc857]/40 bg-black/65 px-3.5 py-1.5 text-xs font-semibold text-[#ffd166] backdrop-blur-md">
                <Bike className="h-3.5 w-3.5 text-[#ff8559]" aria-hidden="true" />
                Atomic Zero-Clash Dispatch
              </span>
            </div>

            {/* Animated JUST ASK TOMATO AI Prompt Card */}
            <Link
              to={user?.role === 'CUSTOMER' ? '/customer/support' : '/login'}
              className="bazaar-enter bazaar-delay-4 glass-card card-sweep group flex items-center gap-4 rounded-[20px] px-5 py-4"
            >
              <span
                className="flex h-11 w-11 shrink-0 items-center justify-center rounded-2xl shadow-glow"
                style={{ background: 'linear-gradient(135deg, #ff6b35, #ff8a47 58%, #ffc857)' }}
                aria-hidden="true"
              >
                <Sparkles className="h-5 w-5 text-[#09090b]" />
              </span>
              <div className="min-w-0 flex-1">
                <p className="text-[11px] font-bold uppercase tracking-[0.14em] text-gold">
                  Just Ask Tomato AI
                </p>
                <p className="mt-0.5 truncate font-display text-sm font-semibold text-charcoal sm:text-base">
                  {AI_PROMPTS[promptIndex]}
                  <span className="ml-0.5 inline-block h-4 w-[2px] animate-pulse bg-[#ff6b35] align-middle" />
                </p>
              </div>
              <ArrowRight
                className="h-4 w-4 shrink-0 text-[#ff8559] transition-transform group-hover:translate-x-1"
                aria-hidden="true"
              />
            </Link>

            <div className="bazaar-enter bazaar-delay-5 flex flex-wrap items-center gap-3 pt-1">
              {user ? (
                <Button size="lg" asChild>
                  <Link to={ROLE_DASHBOARD_PATH[user.role]}>
                    Open your dashboard
                    <ArrowRight className="h-4 w-4" aria-hidden="true" />
                  </Link>
                </Button>
              ) : (
                <>
                  <Button size="lg" asChild>
                    <Link to="/register/customer">
                      Create account
                      <ArrowRight className="h-4 w-4" aria-hidden="true" />
                    </Link>
                  </Button>
                  <Button
                    variant="outline"
                    size="lg"
                    asChild
                    className="border-white/30 bg-black/50 text-white backdrop-blur-md hover:border-[#ff6b35]/60 hover:bg-black/70 hover:text-white"
                  >
                    <Link to="/login">Sign in</Link>
                  </Button>
                </>
              )}
            </div>
          </div>

          {/* Right Column: Glassmorphic 4-Portal Quick Access + Live Platform Probe */}
          <aside className="bazaar-enter bazaar-delay-2 glass-card rounded-[26px] p-6 sm:p-7">
            <h2 className="font-display text-xl font-bold tracking-tight text-charcoal">
              Jump into a Live Portal
            </h2>
            <p className="mt-1 text-xs leading-relaxed text-muted-foreground">
              Each role runs on isolated JWT authorization — explore customer ordering, kitchen prep,
              fleet GPS, or platform operations.
            </p>

            <div className="mt-5 space-y-2.5">
              {ROLE_PORTALS.map((portal) => {
                const Icon = PORTAL_ICONS[portal.id];
                const meta = PORTAL_BADGES[portal.id];
                return (
                  <Link
                    key={portal.id}
                    to={portal.path}
                    className="card-sweep group flex items-center justify-between gap-3 rounded-2xl border border-[var(--border-glass)] bg-[var(--surface-muted)]/75 px-4 py-3.5 transition-colors hover:bg-[var(--surface-hover)]"
                  >
                    <div className="min-w-0 flex-1">
                      <div className="flex flex-wrap items-center gap-2">
                        <Icon className="h-3.5 w-3.5 shrink-0 text-[#ff8559]" aria-hidden="true" />
                        <span className="text-sm font-semibold text-charcoal">
                          {portal.label} App
                        </span>
                        <span
                          className={cn(
                            'inline-flex items-center rounded-full border px-2 py-0.5 text-[10px] font-semibold',
                            meta.tone,
                          )}
                        >
                          {meta.tag}
                        </span>
                      </div>
                      <p className="mt-1 truncate text-xs text-muted-foreground">{meta.sub}</p>
                    </div>
                    <ArrowRight
                      className="h-4 w-4 shrink-0 text-[#ff8559] transition-transform group-hover:translate-x-1"
                      aria-hidden="true"
                    />
                  </Link>
                );
              })}
            </div>

            {/* Grounded Live Connectivity Probe */}
            <div className="mt-6 rounded-2xl border border-[var(--border-subtle)] bg-[var(--bg)]/55 p-4">
              <div className="flex items-center justify-between gap-2 pb-2.5">
                <span className="inline-flex items-center gap-1.5 text-[11px] font-semibold uppercase tracking-wider text-muted-foreground">
                  <Lock className="h-3 w-3 text-[#ffc857]" aria-hidden="true" />
                  Live Platform Probe
                </span>
                {isLoading ? (
                  <Badge variant="neutral">Checking</Badge>
                ) : isError || health?.status !== 'UP' ? (
                  <Badge variant="destructive">
                    <WifiOff className="h-3 w-3" aria-hidden="true" />
                    Offline
                  </Badge>
                ) : (
                  <Badge variant="success">
                    <CheckCircle2 className="h-3 w-3" aria-hidden="true" />
                    Connected
                  </Badge>
                )}
              </div>

              <dl className="grid grid-cols-2 gap-x-4 gap-y-2 border-t border-[var(--border-subtle)] pt-3 text-xs">
                <div>
                  <dt className="text-muted-foreground">Service ID</dt>
                  <dd className="mt-0.5 truncate font-mono font-semibold text-charcoal">
                    {health?.service ?? (isError ? 'Unreachable' : 'Checking...')}
                  </dd>
                </div>
                <div className="text-right">
                  <dt className="text-muted-foreground">Active restaurants</dt>
                <dd className="mt-0.5 font-display text-sm font-bold text-gold">
                  {restaurantsQuery.data?.totalElements ?? (restaurantsQuery.isLoading ? '…' : 0)}
                </dd>
                </div>
                <div>
                  <dt className="text-muted-foreground">Endpoint</dt>
                  <dd className="mt-0.5 font-mono text-[11px] text-[var(--ink-secondary)]">
                    GET /api/health
                  </dd>
                </div>
                <div className="text-right">
                  <dt className="text-muted-foreground">API status</dt>
                  <dd className="mt-0.5 font-semibold text-charcoal">
                    {health?.status ?? (isError ? 'DOWN' : 'Pending')}
                  </dd>
                </div>
              </dl>
            </div>
          </aside>
        </div>
      </section>

      {/* Below-the-fold sections wrapped cleanly in space-y-10 so hero touches the navbar flush */}
      <div className="mt-10 space-y-10">
      {/* Smooth Infinite Cuisine Ticker Strip */}
      <section
        aria-label="Popular dishes ribbon"
        className={cn(
          'bazaar-marquee-viewport relative z-10 overflow-hidden rounded-full border border-[var(--border-glass)] bg-[var(--surface-muted)]/55 py-2.5 backdrop-blur-md',
          motionPaused && 'bazaar-marquee-paused',
        )}
        style={{
          maskImage: 'linear-gradient(to right, transparent, black 8%, black 92%, transparent)',
          WebkitMaskImage: 'linear-gradient(to right, transparent, black 8%, black 92%, transparent)',
        }}
      >
        <div className="bazaar-marquee-track">
          {[...CUISINE_TICKER, ...CUISINE_TICKER].map((label, idx) => (
            <span
              key={`${label}-${idx}`}
              className="inline-flex shrink-0 items-center gap-2 whitespace-nowrap rounded-full border border-[var(--border-subtle)] bg-[var(--surface)]/80 px-3.5 py-1 text-xs font-medium text-[var(--ink-secondary)]"
            >
              <Flame className="h-3 w-3 text-[#ff8559]" aria-hidden="true" />
              {label}
            </span>
          ))}
        </div>
      </section>

      {/* 3-Card Platform Engineering Strip */}
      <section aria-label="Platform capabilities" className="relative z-10 grid gap-4 md:grid-cols-3">
        {FEATURE_HIGHLIGHTS.map(({ icon: Icon, title, description }) => (
          <div
            key={title}
            className="bazaar-reveal-on-scroll glass-card card-hover flex items-start gap-3.5 rounded-[20px] p-5"
          >
            <span className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl border border-[#ff6b35]/30 bg-[#ff6b35]/12 text-[#ff8559]">
              <Icon className="h-5 w-5" aria-hidden="true" />
            </span>
            <div className="min-w-0">
              <h3 className="font-display text-sm font-bold text-charcoal">{title}</h3>
              <p className="mt-1 text-xs leading-relaxed text-muted-foreground">{description}</p>
            </div>
          </div>
        ))}
      </section>

      {/* Cuisine Categories Filter Strip */}
      <section aria-labelledby="categories-heading" className="space-y-3">
        <div className="flex items-baseline justify-between gap-3">
          <h2 id="categories-heading" className="font-display text-lg font-bold text-charcoal">
            Cuisine discovery
          </h2>
          {hasFilters ? (
            <button
              type="button"
              onClick={clearFilters}
              className="inline-flex items-center gap-1 text-xs font-semibold text-brand-text hover:underline"
            >
              <X className="h-3.5 w-3.5" aria-hidden="true" />
              Clear filters
            </button>
          ) : (
            <span className="text-xs text-muted-foreground">Filter live kitchens</span>
          )}
        </div>

        <div className="flex flex-wrap gap-2.5">
          <button
            type="button"
            aria-pressed={!selectedCuisine}
            onClick={() => setSelectedCuisine('')}
            className={cn(
              'inline-flex items-center gap-2 rounded-full px-4 py-2 text-xs font-semibold transition-all',
              !selectedCuisine
                ? 'btn-bazaar-primary'
                : 'btn-bazaar-secondary text-[var(--ink-secondary)]',
            )}
          >
            All Kitchens
          </button>
          {CUISINE_CATEGORIES.map(({ id, label, query, icon: Icon }) => {
            const active = selectedCuisine === query;
            return (
              <button
                key={id}
                type="button"
                aria-pressed={active}
                onClick={() => handleCuisineClick(query)}
                className={cn(
                  'inline-flex items-center gap-2 rounded-full px-4 py-2 text-xs font-semibold transition-all',
                  active ? 'btn-bazaar-primary' : 'btn-bazaar-secondary text-[var(--ink-secondary)]',
                )}
              >
                <Icon className="h-3.5 w-3.5" aria-hidden="true" />
                <span>{label}</span>
              </button>
            );
          })}
        </div>
      </section>

      {/* Live Approved Restaurants */}
      <section aria-labelledby="nearby-heading" className="space-y-4">
        <div className="flex items-center justify-between gap-3">
          <h2 id="nearby-heading" className="font-display text-lg font-bold text-charcoal">
            {searchTerm ? `Results for “${searchTerm}”` : 'Partner restaurants'}
          </h2>
          <span className="inline-flex items-center gap-1.5 rounded-full border border-[var(--border-glass)] bg-[var(--surface-muted)]/70 px-3 py-1 text-xs font-medium text-muted-foreground">
            <MapPin className="h-3.5 w-3.5 text-[#ff8559]" aria-hidden="true" />
            {restaurants.length} showing
          </span>
        </div>

        {restaurantsQuery.isLoading ? (
          <div className="grid gap-5 sm:grid-cols-2 lg:grid-cols-3">
            {[0, 1, 2].map((i) => (
              <Skeleton key={i} className="h-72 rounded-[20px]" />
            ))}
          </div>
        ) : restaurantsQuery.isError ? (
          <EmptyState
            icon={WifiOff}
            title="Could not load restaurants"
            description="Check that the backend API is running and try refreshing."
          />
        ) : restaurants.length === 0 ? (
          <EmptyState
            icon={Store}
            title={hasFilters ? 'No matching restaurants found' : 'No approved restaurants yet'}
            description={
              hasFilters
                ? 'Try clearing your search or choosing another cuisine filter.'
                : 'Approved and active partner kitchens will appear here automatically.'
            }
            action={
              hasFilters ? (
                <Button variant="outline" size="sm" onClick={clearFilters}>
                  Clear filters
                </Button>
              ) : undefined
            }
          />
        ) : (
          <div className="grid gap-5 sm:grid-cols-2 lg:grid-cols-3">
            {restaurants.map((rest) => {
              const target =
                user?.role === 'CUSTOMER' ? `/customer/restaurants/${rest.id}` : '/login';
              const imageSrc = resolveImage(rest.bannerImageUrl ?? rest.restaurantImageUrl);
              return (
                <Link
                  key={rest.id}
                  to={target}
                  className="bazaar-reveal-on-scroll group block rounded-[20px] focus-visible:outline-2"
                >
                  <Card className="card-sweep flex h-full flex-col overflow-hidden rounded-[20px]">
                    <RestaurantCoverImage
                      src={imageSrc}
                      alt={rest.restaurantName}
                      aspectClassName="aspect-[2.1/1]"
                    >
                      <div className="absolute right-3 top-3 z-10">
                        <span
                          className={cn(
                            'inline-flex items-center gap-1.5 rounded-full border px-2.5 py-0.5 text-[11px] font-semibold backdrop-blur-md',
                            rest.isOpen
                              ? 'border-emerald-400/35 bg-black/75 text-emerald-300'
                              : 'border-white/15 bg-black/75 text-zinc-300',
                          )}
                        >
                          <span
                            className={cn(
                              'h-1.5 w-1.5 rounded-full',
                              rest.isOpen ? 'bg-emerald-400' : 'bg-zinc-400',
                            )}
                            aria-hidden="true"
                          />
                          {rest.isOpen ? 'Open' : 'Closed'}
                        </span>
                      </div>
                      <div className="absolute bottom-3 left-4 right-4 z-10">
                        <h3 className="truncate font-display text-base font-bold text-[#f5f1ea]">
                          {rest.restaurantName}
                        </h3>
                        <p className="truncate text-xs text-[#d4cfc7]">
                          {rest.cuisineTypes.join(' · ') || 'Multi-cuisine'}
                        </p>
                      </div>
                    </RestaurantCoverImage>

                    <CardContent className="relative z-10 flex flex-1 flex-col p-4">
                      <p className="line-clamp-2 flex-1 text-xs leading-relaxed text-muted-foreground">
                        {rest.description || 'Freshly prepared to order and dispatched live.'}
                      </p>

                      <div className="mt-4 flex items-center justify-between border-t border-[var(--border-subtle)] pt-3 text-xs">
                        <span className="inline-flex items-center gap-1 text-muted-foreground">
                          <Clock className="h-3.5 w-3.5 text-[#ff8559]" aria-hidden="true" />
                          {rest.averagePreparationMinutes} mins
                        </span>
                        <span className="font-semibold text-[#ffc857]">
                          Min ₹{Number(rest.minimumOrderAmount).toFixed(0)}
                        </span>
                        <span className="inline-flex items-center gap-1 font-semibold text-brand-text">
                          {user?.role === 'CUSTOMER' ? 'View menu' : 'Order'}
                          <ArrowRight
                            className="h-3.5 w-3.5 transition-transform group-hover:translate-x-0.5"
                            aria-hidden="true"
                          />
                        </span>
                      </div>
                    </CardContent>
                  </Card>
                </Link>
              );
            })}
          </div>
        )}
      </section>
      </div>
    </div>
  );
}

interface BarDatum {
  label: string;
  value: number;
  formattedValue?: string;
}

interface BarTrendChartProps {
  title: string;
  data: BarDatum[];
  emptyMessage?: string;
  barColorClass?: string;
}

export function BarTrendChart({
  title,
  data,
  emptyMessage = 'No records in selected date range.',
  barColorClass = 'bg-brand',
}: BarTrendChartProps) {
  const maxVal = Math.max(1, ...data.map((d) => d.value));

  if (data.length === 0) {
    return (
      <figure aria-label={title} className="flex h-40 items-center justify-center rounded-lg border border-dashed border-border bg-muted/20 text-xs text-muted-foreground">
        {emptyMessage}
      </figure>
    );
  }

  return (
    <figure aria-label={title} className="space-y-2">
      <div className="flex h-40 items-end gap-2 rounded-lg border border-border bg-warm/30 px-3 pb-2 pt-4 overflow-x-auto">
        {data.map((d) => {
          const heightPct = Math.max(4, Math.round((d.value / maxVal) * 100));
          return (
            <div key={d.label} className="flex min-w-[28px] flex-1 flex-col items-center gap-1">
              <span className="text-[10px] font-semibold tabular-nums text-charcoal">
                {d.formattedValue ?? d.value}
              </span>
              <div
                role="img"
                aria-label={`${d.label}: ${d.formattedValue ?? d.value}`}
                title={`${d.label}: ${d.formattedValue ?? d.value}`}
                className={`w-full max-w-[36px] rounded-t-md transition-all ${barColorClass}`}
                style={{ height: `${heightPct}%` }}
              />
              <span className="truncate text-[10px] text-muted-foreground">
                {d.label.slice(5)}
              </span>
            </div>
          );
        })}
      </div>
    </figure>
  );
}

export function DistributionBarList({
  items,
  emptyMessage = 'No distribution data available.',
}: {
  items: BarDatum[];
  emptyMessage?: string;
}) {
  const total = items.reduce((sum, i) => sum + i.value, 0);
  if (total === 0) {
    return <p className="text-xs text-muted-foreground">{emptyMessage}</p>;
  }

  return (
    <ul className="space-y-2.5 text-xs">
      {items.map((item) => {
        const pct = Math.round((item.value / total) * 100);
        return (
          <li key={item.label} className="space-y-1">
            <div className="flex items-center justify-between gap-2">
              <span className="font-medium text-charcoal">{item.label}</span>
              <span className="tabular-nums text-muted-foreground">
                {item.formattedValue ?? item.value} ({pct}%)
              </span>
            </div>
            <div className="h-2 w-full overflow-hidden rounded-full bg-muted">
              <div
                className="h-full rounded-full bg-brand-hover transition-all"
                style={{ width: `${pct}%` }}
              />
            </div>
          </li>
        );
      })}
    </ul>
  );
}

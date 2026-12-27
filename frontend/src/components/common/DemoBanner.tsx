import { Info } from 'lucide-react';

interface DemoBannerProps {
  message: string;
}

export function DemoBanner({ message }: DemoBannerProps) {
  return (
    <div className="flex items-start gap-2.5 rounded-lg border border-warning/25 bg-warning-soft px-3.5 py-2.5 text-xs text-warning">
      <Info className="mt-0.5 h-3.5 w-3.5 shrink-0" aria-hidden="true" />
      <p className="leading-relaxed">
        <strong className="font-semibold">Phase 1 Shell:</strong> {message}
      </p>
    </div>
  );
}

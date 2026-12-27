import { Check, Circle } from 'lucide-react';
import { evaluatePasswordStrength } from '@/lib/auth-validation';
import { cn } from '@/lib/utils';

interface PasswordStrengthMeterProps {
  id: string;
  password: string;
}

export function PasswordStrengthMeter({ id, password }: PasswordStrengthMeterProps) {
  const { score, label, rules } = evaluatePasswordStrength(password);

  const barColor =
    score <= 2 ? 'bg-destructive' : score === 3 ? 'bg-warning' : score === 4 ? 'bg-brand' : 'bg-success';

  const textColor =
    score <= 2
      ? 'text-destructive'
      : score === 3
        ? 'text-warning'
        : score === 4
          ? 'text-brand-text'
          : 'text-success';

  return (
    <div id={id} className="space-y-2 rounded-lg border border-border bg-warm/70 p-3">
      <div className="flex items-center justify-between text-xs">
        <span className="font-medium text-muted-foreground">Password requirements</span>
        {password.length > 0 && (
          <span className={cn('font-semibold', textColor)}>{label}</span>
        )}
      </div>

      <div className="grid grid-cols-5 gap-1" aria-hidden="true">
        {[1, 2, 3, 4, 5].map((segment) => (
          <div
            key={segment}
            className={cn(
              'h-1.5 rounded-full transition-colors',
              password.length > 0 && score >= segment ? barColor : 'bg-border',
            )}
          />
        ))}
      </div>

      <ul className="grid gap-1 text-[11px] sm:grid-cols-2">
        {rules.map((rule) => (
          <li
            key={rule.id}
            className={cn(
              'flex items-center gap-1.5',
              rule.passed ? 'text-success font-medium' : 'text-muted-foreground',
            )}
          >
            {rule.passed ? (
              <Check className="h-3 w-3 shrink-0" aria-hidden="true" />
            ) : (
              <Circle className="h-2.5 w-2.5 shrink-0" aria-hidden="true" />
            )}
            <span>{rule.label}</span>
          </li>
        ))}
      </ul>
    </div>
  );
}

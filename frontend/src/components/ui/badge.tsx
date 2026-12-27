import * as React from 'react';
import { cva, type VariantProps } from 'class-variance-authority';
import { cn } from '@/lib/utils';

const badgeVariants = cva(
  'inline-flex items-center gap-1.5 rounded-full border px-2.5 py-0.5 text-[11px] font-semibold whitespace-nowrap transition-colors',
  {
    variants: {
      variant: {
        default: 'border-brand-muted bg-brand-soft text-brand-text',
        neutral: 'border-border bg-muted text-muted-foreground',
        success: 'border-[#4ade80]/30 bg-success-soft text-success',
        warning: 'border-[#ffc857]/35 bg-warning-soft text-warning',
        destructive: 'border-destructive/35 bg-destructive/15 text-[#fca5a5]',
        outline: 'border-border bg-transparent text-charcoal',
      },
    },
    defaultVariants: {
      variant: 'neutral',
    },
  },
);

export interface BadgeProps
  extends React.HTMLAttributes<HTMLSpanElement>,
    VariantProps<typeof badgeVariants> {}

function Badge({ className, variant, ...props }: BadgeProps) {
  return <span className={cn(badgeVariants({ variant }), className)} {...props} />;
}

export { Badge, badgeVariants };

import {
  CheckCircle2,
  ChefHat,
  Clock,
  PackageCheck,
  Truck,
  XCircle,
} from 'lucide-react';
import { Badge } from '@/components/ui/badge';
import type { OrderStatus } from '@/types/customer';

const STATUS_META: Record<
  OrderStatus,
  {
    label: string;
    variant: 'default' | 'success' | 'warning' | 'destructive' | 'neutral' | 'outline';
    icon: typeof Clock;
  }
> = {
  PLACED: { label: 'PLACED', variant: 'default', icon: Clock },
  ACCEPTED: { label: 'ACCEPTED', variant: 'warning', icon: CheckCircle2 },
  PREPARING: { label: 'PREPARING', variant: 'warning', icon: ChefHat },
  READY: { label: 'READY', variant: 'success', icon: PackageCheck },
  PICKED_UP: { label: 'PICKED UP', variant: 'default', icon: Truck },
  OUT_FOR_DELIVERY: { label: 'OUT FOR DELIVERY', variant: 'default', icon: Truck },
  DELIVERED: { label: 'DELIVERED', variant: 'success', icon: CheckCircle2 },
  CANCELLED: { label: 'CANCELLED', variant: 'destructive', icon: XCircle },
  REJECTED: { label: 'REJECTED', variant: 'destructive', icon: XCircle },
};

export function OrderStatusBadge({ status }: { status: OrderStatus }) {
  const meta = STATUS_META[status] ?? { label: status, variant: 'neutral' as const, icon: Clock };
  const Icon = meta.icon;
  return (
    <Badge variant={meta.variant}>
      <Icon className="h-3 w-3" aria-hidden="true" />
      {meta.label}
    </Badge>
  );
}

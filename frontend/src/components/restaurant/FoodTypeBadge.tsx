import { Badge } from '@/components/ui/badge';
import { FOOD_TYPE_LABELS, type FoodType } from '@/types/restaurant';

const COLOR_MAP: Record<FoodType, string> = {
  VEG: 'border-success bg-success',
  VEGAN: 'border-success bg-success',
  EGG: 'border-warning bg-warning',
  NON_VEG: 'border-destructive bg-destructive',
};

export function FoodTypeBadge({ foodType }: { foodType: FoodType }) {
  return (
    <Badge variant="outline" className="gap-1.5 text-[11px]">
      <span
        aria-hidden="true"
        className={`inline-block h-2 w-2 rounded-full ${COLOR_MAP[foodType]}`}
      />
      {FOOD_TYPE_LABELS[foodType]}
    </Badge>
  );
}

export type ApprovalStatus = 'PENDING' | 'APPROVED' | 'REJECTED' | 'SUSPENDED';
export type FoodType = 'VEG' | 'NON_VEG' | 'VEGAN' | 'EGG';
export type DayOfWeek =
  | 'MONDAY'
  | 'TUESDAY'
  | 'WEDNESDAY'
  | 'THURSDAY'
  | 'FRIDAY'
  | 'SATURDAY'
  | 'SUNDAY';
export type RestaurantImageType = 'LOGO' | 'BANNER' | 'GALLERY' | 'MENU_ITEM';

export interface PageResponse<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  first: boolean;
  last: boolean;
}

export interface RestaurantDto {
  id: string;
  ownerUserId: string;
  restaurantName: string;
  slug: string;
  description: string | null;
  email: string;
  phoneNumber: string;
  addressLine: string;
  city: string;
  state: string;
  postalCode: string;
  country: string;
  latitude: number | null;
  longitude: number | null;
  cuisineTypes: string[];
  averagePreparationMinutes: number;
  minimumOrderAmount: number;
  restaurantImageUrl: string | null;
  bannerImageUrl: string | null;
  isOpen: boolean;
  isActive: boolean;
  approvalStatus: ApprovalStatus;
  approvalNotes: string | null;
  approvedAt: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface PublicRestaurantDto {
  id: string;
  restaurantName: string;
  slug: string;
  description: string | null;
  addressLine: string;
  city: string;
  state: string;
  latitude: number | null;
  longitude: number | null;
  cuisineTypes: string[];
  averagePreparationMinutes: number;
  minimumOrderAmount: number;
  restaurantImageUrl: string | null;
  bannerImageUrl: string | null;
  isOpen: boolean;
}

export interface RestaurantUpsertPayload {
  restaurantName: string;
  description?: string;
  email: string;
  phoneNumber: string;
  addressLine: string;
  city: string;
  state: string;
  postalCode: string;
  country: string;
  latitude?: number | null;
  longitude?: number | null;
  cuisineTypes: string[];
  averagePreparationMinutes: number;
  minimumOrderAmount: number;
}

export interface RestaurantSummaryStats {
  hasRestaurantProfile: boolean;
  profileCompletionPercent: number;
  approvalStatus: string;
  isOpen: boolean;
  totalCategories: number;
  totalMenuItems: number;
  availableMenuItems: number;
  unavailableMenuItems: number;
}

export interface OperatingHourEntry {
  dayOfWeek: DayOfWeek;
  openingTime: string | null;
  closingTime: string | null;
  isClosed: boolean;
  isOvernight: boolean;
}

export interface CategoryDto {
  id: string;
  categoryName: string;
  description: string | null;
  displayOrder: number;
  isActive: boolean;
  itemCount: number;
  createdAt: string;
  updatedAt: string;
}

export interface CategoryUpsertPayload {
  categoryName: string;
  description?: string;
  displayOrder?: number;
  isActive?: boolean;
}

export interface MenuItemDto {
  id: string;
  categoryId: string;
  categoryName: string;
  itemName: string;
  slug: string;
  description: string | null;
  price: number;
  discountedPrice: number | null;
  imageUrl: string | null;
  foodType: FoodType;
  preparationTimeMinutes: number;
  isAvailable: boolean;
  isFeatured: boolean;
  isActive: boolean;
  displayOrder: number;
  createdAt: string;
  updatedAt: string;
}

export interface MenuItemUpsertPayload {
  categoryId: string;
  itemName: string;
  description?: string;
  price: number;
  discountedPrice?: number | null;
  imageUrl?: string | null;
  foodType: FoodType;
  preparationTimeMinutes: number;
  isAvailable?: boolean;
  isFeatured?: boolean;
  isActive?: boolean;
  displayOrder?: number;
}

export interface ImageUploadResult {
  id: string;
  imageUrl: string;
  imageType: RestaurantImageType;
  contentType: string;
  sizeBytes: number;
}

export interface RestaurantAuditLog {
  id: string;
  restaurantId: string;
  actorUserId: string;
  action: string;
  previousStatus: string | null;
  newStatus: string | null;
  reason: string | null;
  createdAt: string;
}

export interface AdminRestaurantDetailDto {
  restaurant: RestaurantDto;
  categoryCount: number;
  menuItemCount: number;
  menuItems: MenuItemDto[];
  auditLogs: RestaurantAuditLog[];
}

export interface PublicMenuSection {
  categoryId: string;
  categoryName: string;
  description: string | null;
  displayOrder: number;
  items: MenuItemDto[];
}

export interface PublicMenuResponse {
  restaurantId: string;
  restaurantName: string;
  isOpen: boolean;
  categories: PublicMenuSection[];
}

export const DAYS_OF_WEEK: DayOfWeek[] = [
  'MONDAY',
  'TUESDAY',
  'WEDNESDAY',
  'THURSDAY',
  'FRIDAY',
  'SATURDAY',
  'SUNDAY',
];

export const FOOD_TYPE_LABELS: Record<FoodType, string> = {
  VEG: 'Veg',
  NON_VEG: 'Non-Veg',
  VEGAN: 'Vegan',
  EGG: 'Egg',
};

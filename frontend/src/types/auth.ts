export type UserRole = 'CUSTOMER' | 'RESTAURANT' | 'RIDER' | 'ADMIN';

export interface UserProfile {
  id: string;
  fullName: string;
  email: string;
  phoneNumber?: string | null;
  role: UserRole;
  accountStatus: string;
  emailVerified: boolean;
  restaurantName?: string | null;
  createdAt?: string;
  lastLoginAt?: string | null;
}

export interface AuthResponseData {
  accessToken: string;
  tokenType: string;
  expiresIn: number;
  user: UserProfile;
}

export interface LoginPayload {
  email: string;
  password: string;
}

export interface CustomerRegisterPayload {
  fullName: string;
  email: string;
  phoneNumber: string;
  password: string;
  confirmPassword: string;
}

export interface RestaurantRegisterPayload extends CustomerRegisterPayload {
  restaurantName: string;
}

export interface RiderRegisterPayload extends CustomerRegisterPayload {}

export interface ForgotPasswordPayload {
  email: string;
}

export interface ResetPasswordPayload {
  token: string;
  newPassword: string;
  confirmPassword: string;
}

export const ROLE_DASHBOARD_PATH: Record<UserRole, string> = {
  CUSTOMER: '/customer',
  RESTAURANT: '/restaurant',
  RIDER: '/rider',
  ADMIN: '/admin',
};

export const ROLE_LABELS: Record<UserRole, string> = {
  CUSTOMER: 'Customer',
  RESTAURANT: 'Restaurant Partner',
  RIDER: 'Delivery Rider',
  ADMIN: 'Administrator',
};

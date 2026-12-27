import { apiClient, refreshAccessTokenOnce } from '@/lib/api-client';
import type { ApiResponse } from '@/types/api';
import type {
  AuthResponseData,
  CustomerRegisterPayload,
  ForgotPasswordPayload,
  LoginPayload,
  ResetPasswordPayload,
  RestaurantRegisterPayload,
  RiderRegisterPayload,
  UserProfile,
} from '@/types/auth';

export async function loginApi(payload: LoginPayload): Promise<ApiResponse<AuthResponseData>> {
  const { data } = await apiClient.post<ApiResponse<AuthResponseData>>('/api/auth/login', payload);
  return data;
}

export async function registerCustomerApi(
  payload: CustomerRegisterPayload,
): Promise<ApiResponse<AuthResponseData>> {
  const { data } = await apiClient.post<ApiResponse<AuthResponseData>>(
    '/api/auth/register/customer',
    payload,
  );
  return data;
}

export async function registerRestaurantApi(
  payload: RestaurantRegisterPayload,
): Promise<ApiResponse<AuthResponseData>> {
  const { data } = await apiClient.post<ApiResponse<AuthResponseData>>(
    '/api/auth/register/restaurant',
    payload,
  );
  return data;
}

export async function registerRiderApi(
  payload: RiderRegisterPayload,
): Promise<ApiResponse<AuthResponseData>> {
  const { data } = await apiClient.post<ApiResponse<AuthResponseData>>(
    '/api/auth/register/rider',
    payload,
  );
  return data;
}

export async function refreshSessionApi(): Promise<string | null> {
  return refreshAccessTokenOnce();
}

export async function logoutApi(): Promise<void> {
  await apiClient.post('/api/auth/logout');
}

export async function fetchCurrentUserApi(): Promise<UserProfile> {
  const { data } = await apiClient.get<ApiResponse<UserProfile>>('/api/auth/me');
  return data.data;
}

export async function forgotPasswordApi(
  payload: ForgotPasswordPayload,
): Promise<ApiResponse<null>> {
  const { data } = await apiClient.post<ApiResponse<null>>('/api/auth/forgot-password', payload);
  return data;
}

export async function resetPasswordApi(payload: ResetPasswordPayload): Promise<ApiResponse<null>> {
  const { data } = await apiClient.post<ApiResponse<null>>('/api/auth/reset-password', payload);
  return data;
}

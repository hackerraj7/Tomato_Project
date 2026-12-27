import { apiClient } from '@/lib/api-client';
import type { ApiResponse } from '@/types/api';
import type {
  SupportChatResponse,
  SupportConversationDetailDto,
  SupportConversationSummaryDto,
} from '@/types/support';

export async function sendSupportChat(payload: {
  message: string;
  conversationId?: string;
  orderId?: string;
}): Promise<SupportChatResponse> {
  const { data } = await apiClient.post<ApiResponse<SupportChatResponse>>(
    '/api/support/chat',
    payload,
  );
  return data.data;
}

export async function fetchSupportConversations(): Promise<SupportConversationSummaryDto[]> {
  const { data } = await apiClient.get<ApiResponse<SupportConversationSummaryDto[]>>(
    '/api/support/conversations',
  );
  return data.data;
}

export async function fetchSupportConversation(
  conversationId: string,
): Promise<SupportConversationDetailDto> {
  const { data } = await apiClient.get<ApiResponse<SupportConversationDetailDto>>(
    `/api/support/conversations/${conversationId}`,
  );
  return data.data;
}

export async function postSupportFollowUp(
  conversationId: string,
  payload: { message: string; orderId?: string },
): Promise<SupportChatResponse> {
  const { data } = await apiClient.post<ApiResponse<SupportChatResponse>>(
    `/api/support/conversations/${conversationId}/messages`,
    payload,
  );
  return data.data;
}

export async function deleteSupportConversation(conversationId: string): Promise<void> {
  await apiClient.delete(`/api/support/conversations/${conversationId}`);
}

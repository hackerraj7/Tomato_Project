export type SupportIntent =
  | 'ORDER_STATUS'
  | 'ORDER_LOCATION'
  | 'ORDER_DELAY'
  | 'DELIVERY_ETA'
  | 'PAYMENT_STATUS'
  | 'ORDER_CANCELLATION'
  | 'RESTAURANT_INFORMATION'
  | 'GENERAL_SUPPORT'
  | 'HUMAN_SUPPORT_REQUIRED'
  | 'UNKNOWN';

export type SupportMessageRole = 'CUSTOMER' | 'ASSISTANT' | 'SYSTEM';

export interface SupportMessageDto {
  id: string;
  role: SupportMessageRole;
  content: string;
  intent: SupportIntent | null;
  orderId: string | null;
  requiresHumanSupport: boolean;
  createdAt: string;
}

export interface SupportConversationSummaryDto {
  id: string;
  orderId: string | null;
  title: string;
  lastIntent: SupportIntent | null;
  requiresHumanSupport: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface SupportConversationDetailDto extends SupportConversationSummaryDto {
  messages: SupportMessageDto[];
}

export interface SupportChatResponse {
  conversationId: string;
  messageId: string;
  message: string;
  intent: SupportIntent;
  orderId: string | null;
  orderNumber: string | null;
  requiresHumanSupport: boolean;
  usedFallback: boolean;
  provider: string;
  timestamp: string;
}

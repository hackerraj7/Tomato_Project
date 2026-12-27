import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import * as Dialog from '@radix-ui/react-dialog';
import {
  AlertTriangle,
  Bot,
  Loader2,
  MessageSquarePlus,
  Send,
  Trash2,
  User,
} from 'lucide-react';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card';
import { Button } from '@/components/ui/button';
import { Badge } from '@/components/ui/badge';
import { Skeleton } from '@/components/ui/skeleton';
import { useMyOrders } from '@/hooks/useCustomer';
import {
  deleteSupportConversation,
  fetchSupportConversation,
  fetchSupportConversations,
  postSupportFollowUp,
  sendSupportChat,
} from '@/services/support.service';
import { useUiStore } from '@/stores/ui.store';
import type { NormalizedApiError } from '@/lib/api-client';

const SUGGESTED_QUESTIONS = [
  'Where is my order?',
  'Why is my order delayed?',
  'What is my delivery ETA?',
  'Has my payment succeeded?',
];

export function CustomerSupportPage() {
  const qc = useQueryClient();
  const addToast = useUiStore((s) => s.addToast);

  const [activeConvId, setActiveConvId] = useState<string | undefined>(undefined);
  const [selectedOrderId, setSelectedOrderId] = useState<string>('');
  const [input, setInput] = useState('');
  const [pendingDelete, setPendingDelete] = useState<{ id: string; title: string } | null>(null);

  const ordersQuery = useMyOrders(0, 20);
  const conversationsQuery = useQuery({
    queryKey: ['support', 'conversations'],
    queryFn: fetchSupportConversations,
  });
  const detailQuery = useQuery({
    queryKey: ['support', 'conversation', activeConvId],
    queryFn: () => fetchSupportConversation(activeConvId!),
    enabled: Boolean(activeConvId),
  });

  const sendMutation = useMutation({
    mutationFn: (text: string) => {
      const orderId = selectedOrderId || undefined;
      return activeConvId
        ? postSupportFollowUp(activeConvId, { message: text, orderId })
        : sendSupportChat({ message: text, orderId });
    },
    onSuccess: (res) => {
      setInput('');
      setActiveConvId(res.conversationId);
      void qc.invalidateQueries({ queryKey: ['support', 'conversations'] });
      void qc.invalidateQueries({ queryKey: ['support', 'conversation', res.conversationId] });
    },
    onError: (err) => {
      const apiErr = err as unknown as NormalizedApiError;
      addToast({
        variant: 'error',
        title: 'Support request failed',
        description: apiErr.message || 'Please try sending your message again.',
      });
    },
  });

  const deleteMutation = useMutation({
    mutationFn: (conversationId: string) => deleteSupportConversation(conversationId),
    onSuccess: (_data, deletedId) => {
      setPendingDelete(null);
      if (activeConvId === deletedId) {
        setActiveConvId(undefined);
      }
      qc.removeQueries({ queryKey: ['support', 'conversation', deletedId] });
      void qc.invalidateQueries({ queryKey: ['support', 'conversations'] });
      addToast({
        variant: 'success',
        title: 'Chat deleted',
        description: 'The conversation and its messages were permanently removed.',
      });
    },
    onError: (err) => {
      const apiErr = err as unknown as NormalizedApiError;
      addToast({
        variant: 'error',
        title: 'Could not delete chat',
        description: apiErr.message || 'Please try again.',
      });
    },
  });

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    const trimmed = input.trim();
    if (!trimmed || sendMutation.isPending) return;
    sendMutation.mutate(trimmed);
  };

  const messages = detailQuery.data?.messages ?? [];
  const orders = ordersQuery.data?.content ?? [];
  const conversations = conversationsQuery.data ?? [];

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-xl font-bold tracking-tight text-charcoal">AI Order Support</h1>
          <p className="text-sm text-muted-foreground">
            Answers grounded strictly in your real order status, payment records, dispatch state,
            and delivery ETA.
          </p>
        </div>
        <Button
          variant="outline"
          size="sm"
          onClick={() => {
            setActiveConvId(undefined);
            setInput('');
          }}
        >
          <MessageSquarePlus className="h-4 w-4" aria-hidden="true" />
          New chat
        </Button>
      </div>

      <div className="grid gap-6 lg:grid-cols-[260px_1fr]">
        {/* Conversation History Sidebar */}
        <Card className="h-fit">
          <CardHeader className="p-4 pb-2">
            <CardTitle className="text-sm">Conversations</CardTitle>
          </CardHeader>
          <CardContent className="p-3 pt-1">
            {conversationsQuery.isLoading ? (
              <Skeleton className="h-24 w-full" />
            ) : conversations.length === 0 ? (
              <p className="px-2 py-4 text-xs text-muted-foreground">
                No previous conversations yet.
              </p>
            ) : (
              <ul className="space-y-1">
                {conversations.map((conv) => (
                  <li key={conv.id} className="group flex items-center gap-1">
                    <button
                      type="button"
                      onClick={() => setActiveConvId(conv.id)}
                      className={`min-w-0 flex-1 rounded-lg px-3 py-2 text-left text-xs transition-colors ${
                        conv.id === activeConvId
                          ? 'bg-brand-soft font-semibold text-brand-text'
                          : 'text-charcoal hover:bg-warm'
                      }`}
                    >
                      <p className="truncate">{conv.title}</p>
                      <p className="mt-0.5 text-[11px] text-muted-foreground">
                        {conv.lastIntent ?? 'GENERAL_SUPPORT'}
                      </p>
                    </button>
                    <Button
                      type="button"
                      variant="ghost"
                      size="icon"
                      aria-label={`Delete conversation ${conv.title}`}
                      disabled={deleteMutation.isPending}
                      onClick={() => setPendingDelete({ id: conv.id, title: conv.title })}
                      className="h-8 w-8 shrink-0 text-muted-foreground hover:bg-red-50 hover:text-red-600"
                    >
                      <Trash2 className="h-3.5 w-3.5" aria-hidden="true" />
                    </Button>
                  </li>
                ))}
              </ul>
            )}
          </CardContent>
        </Card>

        {/* Main Chat Panel */}
        <Card className="flex flex-col">
          <CardHeader className="border-b border-border p-4">
            <div className="flex flex-wrap items-center justify-between gap-3">
              <div>
                <CardTitle className="flex items-center gap-2 text-base">
                  <Bot className="h-4 w-4 text-brand-text" aria-hidden="true" />
                  Tomato Live Assistant
                </CardTitle>
                <CardDescription className="text-xs">
                  Read-only lookup assistant — cannot alter orders or payments.
                </CardDescription>
              </div>
              <div className="w-full sm:w-56">
                <label htmlFor="support-order-select" className="visually-hidden">
                  Select order context
                </label>
                <select
                  id="support-order-select"
                  value={selectedOrderId}
                  onChange={(e) => setSelectedOrderId(e.target.value)}
                  className="h-9 w-full rounded-lg border border-border bg-white px-2.5 text-xs text-charcoal"
                >
                  <option value="">Auto-select latest order</option>
                  {orders.map((ord) => (
                    <option key={ord.id} value={ord.id}>
                      {ord.orderNumber} · {ord.restaurantName} ({ord.status})
                    </option>
                  ))}
                </select>
              </div>
            </div>
          </CardHeader>

          <CardContent className="flex flex-1 flex-col gap-4 p-4">
            {/* Message Thread */}
            <div className="min-h-[260px] max-h-[420px] space-y-3 overflow-y-auto pr-1">
              {detailQuery.isLoading ? (
                <Skeleton className="h-32 w-full" />
              ) : messages.length === 0 ? (
                <div className="space-y-3 py-6 text-center">
                  <p className="text-sm font-medium text-charcoal">
                    How can we help with your order?
                  </p>
                  <div className="flex flex-wrap justify-center gap-2">
                    {SUGGESTED_QUESTIONS.map((q) => (
                      <Button
                        key={q}
                        type="button"
                        variant="outline"
                        size="sm"
                        disabled={sendMutation.isPending}
                        onClick={() => sendMutation.mutate(q)}
                      >
                        {q}
                      </Button>
                    ))}
                  </div>
                </div>
              ) : (
                messages.map((msg) => {
                  const isUser = msg.role === 'CUSTOMER';
                  return (
                    <div
                      key={msg.id}
                      className={`flex gap-2.5 ${isUser ? 'justify-end' : 'justify-start'}`}
                    >
                      {!isUser && (
                        <span className="flex h-7 w-7 shrink-0 items-center justify-center rounded-full bg-brand-soft text-brand-text">
                          <Bot className="h-4 w-4" aria-hidden="true" />
                        </span>
                      )}
                      <div
                        className={`max-w-[80%] rounded-xl px-3.5 py-2.5 text-sm ${
                          isUser
                            ? 'bg-charcoal text-white'
                            : 'border border-border bg-warm/60 text-charcoal'
                        }`}
                      >
                        <p className="whitespace-pre-wrap leading-relaxed">{msg.content}</p>
                        {!isUser && msg.intent && (
                          <div className="mt-1.5 flex flex-wrap items-center gap-1.5">
                            <Badge variant="neutral">{msg.intent}</Badge>
                            {msg.requiresHumanSupport && (
                              <Badge variant="warning">
                                <AlertTriangle className="h-3 w-3" aria-hidden="true" />
                                Human support flagged
                              </Badge>
                            )}
                          </div>
                        )}
                      </div>
                      {isUser && (
                        <span className="flex h-7 w-7 shrink-0 items-center justify-center rounded-full bg-muted text-charcoal">
                          <User className="h-4 w-4" aria-hidden="true" />
                        </span>
                      )}
                    </div>
                  );
                })
              )}

              {sendMutation.isPending && (
                <div className="flex items-center gap-2 text-xs text-muted-foreground">
                  <Loader2 className="h-3.5 w-3.5 animate-spin text-brand-text" aria-hidden="true" />
                  Checking live order data...
                </div>
              )}
            </div>

            {/* Composer */}
            <form onSubmit={handleSubmit} className="flex gap-2 border-t border-border pt-3">
              <label htmlFor="support-message-input" className="visually-hidden">
                Type your support message
              </label>
              <input
                id="support-message-input"
                type="text"
                value={input}
                onChange={(e) => setInput(e.target.value)}
                maxLength={1000}
                placeholder="Ask about your order status, delay, ETA, or payment..."
                className="h-10 flex-1 rounded-lg border border-input bg-white px-3 text-sm text-charcoal placeholder:text-muted-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
              />
              <Button type="submit" disabled={sendMutation.isPending || !input.trim()}>
                {sendMutation.isPending ? (
                  <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />
                ) : (
                  <Send className="h-4 w-4" aria-hidden="true" />
                )}
                Send
              </Button>
            </form>
          </CardContent>
        </Card>
      </div>

      {/* Delete Conversation Confirmation Dialog */}
      <Dialog.Root
        open={Boolean(pendingDelete)}
        onOpenChange={(open) => {
          if (!open && !deleteMutation.isPending) setPendingDelete(null);
        }}
      >
        <Dialog.Portal>
          <Dialog.Overlay className="fixed inset-0 z-40 bg-charcoal/40" />
          <Dialog.Content className="fixed left-1/2 top-1/2 z-50 w-[calc(100%-2rem)] max-w-sm -translate-x-1/2 -translate-y-1/2 rounded-2xl border border-border bg-white p-6 shadow-card">
            <Dialog.Title className="text-base font-semibold text-charcoal">
              Delete this chat?
            </Dialog.Title>
            <Dialog.Description className="mt-2 text-sm text-muted-foreground">
              <span className="font-medium text-charcoal">“{pendingDelete?.title}”</span> and all
              its messages will be permanently deleted from your history and the database.
            </Dialog.Description>
            <div className="mt-5 flex justify-end gap-2">
              <Button
                type="button"
                variant="outline"
                size="sm"
                disabled={deleteMutation.isPending}
                onClick={() => setPendingDelete(null)}
              >
                Cancel
              </Button>
              <Button
                type="button"
                variant="destructive"
                size="sm"
                disabled={deleteMutation.isPending || !pendingDelete}
                onClick={() => {
                  if (pendingDelete) deleteMutation.mutate(pendingDelete.id);
                }}
              >
                {deleteMutation.isPending && (
                  <Loader2 className="h-3.5 w-3.5 animate-spin" aria-hidden="true" />
                )}
                Delete chat
              </Button>
            </div>
          </Dialog.Content>
        </Dialog.Portal>
      </Dialog.Root>
    </div>
  );
}

import { useNavigate } from 'react-router-dom';
import { logoutApi } from '@/services/auth.service';
import { useAuthStore } from '@/stores/auth.store';
import { useUiStore } from '@/stores/ui.store';

export function useLogout() {
  const clearSession = useAuthStore((s) => s.clearSession);
  const addToast = useUiStore((s) => s.addToast);
  const navigate = useNavigate();

  return async () => {
    try {
      await logoutApi();
    } catch {
      // Always clear local session even if the server cookie already expired.
    } finally {
      clearSession();
      addToast({
        variant: 'info',
        title: 'Signed out',
        description: 'Your session has been cleared securely.',
      });
      navigate('/login', { replace: true });
    }
  };
}

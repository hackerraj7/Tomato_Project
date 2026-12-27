import { Link } from 'react-router-dom';
import { CheckCircle2, LogOut, Mail, Phone, ShieldCheck, ShoppingBag, User } from 'lucide-react';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { Badge } from '@/components/ui/badge';
import { Button } from '@/components/ui/button';
import { EmptyState } from '@/components/common/EmptyState';
import { useAuthStore } from '@/stores/auth.store';
import { useLogout } from '@/hooks/useAuthActions';
import { ROLE_LABELS } from '@/types/auth';

export function CustomerDashboardPage() {
  const user = useAuthStore((s) => s.user);
  const logout = useLogout();

  if (!user) return null;

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-xl font-bold tracking-tight text-charcoal">
            Welcome, {user.fullName}
          </h1>
          <p className="text-sm text-muted-foreground">
            Your authenticated Tomato Live customer account.
          </p>
        </div>
        <div className="flex items-center gap-2">
          <Button variant="outline" asChild>
            <Link to="/">Browse restaurants</Link>
          </Button>
          <Button variant="outline" onClick={() => void logout()}>
            <LogOut className="h-4 w-4" aria-hidden="true" />
            Sign out
          </Button>
        </div>
      </div>

      <Card>
        <CardHeader>
          <div className="flex items-center justify-between gap-3">
            <CardTitle className="flex items-center gap-2">
              <User className="h-4 w-4 text-brand-text" aria-hidden="true" />
              Account Profile
            </CardTitle>
            <Badge variant="success">
              <CheckCircle2 className="h-3 w-3" aria-hidden="true" />
              {user.accountStatus}
            </Badge>
          </div>
        </CardHeader>
        <CardContent className="grid gap-4 text-sm sm:grid-cols-3">
          <div className="flex items-start gap-2.5">
            <Mail className="mt-0.5 h-4 w-4 text-muted-foreground" aria-hidden="true" />
            <div>
              <p className="text-xs text-muted-foreground">Email</p>
              <p className="font-medium text-charcoal">{user.email}</p>
            </div>
          </div>
          <div className="flex items-start gap-2.5">
            <Phone className="mt-0.5 h-4 w-4 text-muted-foreground" aria-hidden="true" />
            <div>
              <p className="text-xs text-muted-foreground">Phone</p>
              <p className="font-medium text-charcoal">{user.phoneNumber || 'Not provided'}</p>
            </div>
          </div>
          <div className="flex items-start gap-2.5">
            <ShieldCheck className="mt-0.5 h-4 w-4 text-muted-foreground" aria-hidden="true" />
            <div>
              <p className="text-xs text-muted-foreground">Role</p>
              <p className="font-medium text-charcoal">{ROLE_LABELS[user.role]}</p>
            </div>
          </div>
        </CardContent>
      </Card>

      <EmptyState
        icon={ShoppingBag}
        title="No orders yet"
        description="Browse approved restaurants and place an order to see your history and live delivery tracking here."
      />
    </div>
  );
}

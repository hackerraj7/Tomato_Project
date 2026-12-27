import { CheckCircle2, Clock, PauseCircle, XCircle } from 'lucide-react';
import { Badge } from '@/components/ui/badge';

export function ApprovalStatusBadge({ status }: { status: string }) {
  switch (status) {
    case 'APPROVED':
      return (
        <Badge variant="success">
          <CheckCircle2 className="h-3 w-3" aria-hidden="true" />
          Approved
        </Badge>
      );
    case 'PENDING':
      return (
        <Badge variant="warning">
          <Clock className="h-3 w-3" aria-hidden="true" />
          Pending Approval
        </Badge>
      );
    case 'REJECTED':
      return (
        <Badge variant="destructive">
          <XCircle className="h-3 w-3" aria-hidden="true" />
          Rejected
        </Badge>
      );
    case 'SUSPENDED':
      return (
        <Badge variant="destructive">
          <PauseCircle className="h-3 w-3" aria-hidden="true" />
          Suspended
        </Badge>
      );
    default:
      return <Badge variant="neutral">Not Submitted</Badge>;
  }
}

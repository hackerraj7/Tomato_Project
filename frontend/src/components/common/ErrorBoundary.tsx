import * as React from 'react';
import { AlertTriangle, RotateCcw } from 'lucide-react';
import { Button } from '@/components/ui/button';

interface ErrorBoundaryProps {
  children: React.ReactNode;
}

interface ErrorBoundaryState {
  hasError: boolean;
  errorMessage: string;
}

export class ErrorBoundary extends React.Component<ErrorBoundaryProps, ErrorBoundaryState> {
  constructor(props: ErrorBoundaryProps) {
    super(props);
    this.state = { hasError: false, errorMessage: '' };
  }

  static getDerivedStateFromError(error: Error): ErrorBoundaryState {
    return {
      hasError: true,
      errorMessage: error.message || 'An unexpected rendering error occurred.',
    };
  }

  componentDidCatch(error: Error, info: React.ErrorInfo): void {
    console.error('Tomato Live ErrorBoundary caught error:', error, info);
  }

  handleReload = (): void => {
    this.setState({ hasError: false, errorMessage: '' });
    window.location.reload();
  };

  render() {
    if (this.state.hasError) {
      return (
        <main className="flex min-h-[100dvh] items-center justify-center bg-warm p-6">
          <div className="w-full max-w-md rounded-xl border border-border bg-white p-6 text-center shadow-card">
            <div className="mx-auto mb-4 flex h-11 w-11 items-center justify-center rounded-lg bg-red-50 text-destructive">
              <AlertTriangle className="h-5 w-5" aria-hidden="true" />
            </div>
            <h1 className="text-lg font-semibold text-charcoal">Something went wrong</h1>
            <p className="mt-2 text-sm text-muted-foreground">{this.state.errorMessage}</p>
            <Button onClick={this.handleReload} className="mt-5">
              <RotateCcw className="h-4 w-4" aria-hidden="true" />
              Reload application
            </Button>
          </div>
        </main>
      );
    }

    return this.props.children;
  }
}

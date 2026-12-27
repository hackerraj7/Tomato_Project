import { useEffect, useState } from 'react';
import { Moon, Sun } from 'lucide-react';
import { cn } from '@/lib/utils';

type Theme = 'dark' | 'light';

function getInitialTheme(): Theme {
  try {
    const stored = localStorage.getItem('tomato-theme');
    if (stored === 'light' || stored === 'dark') return stored;
  } catch {
    // ignore storage access issues
  }
  return 'dark';
}

export function ThemeToggle({ className }: { className?: string }) {
  const [theme, setTheme] = useState<Theme>(getInitialTheme);

  useEffect(() => {
    const root = document.documentElement;
    root.setAttribute('data-theme', theme);
    root.classList.toggle('dark', theme === 'dark');
    try {
      localStorage.setItem('tomato-theme', theme);
    } catch {
      // ignore
    }
  }, [theme]);

  const isDark = theme === 'dark';

  return (
    <button
      type="button"
      onClick={() => setTheme(isDark ? 'light' : 'dark')}
      aria-label={isDark ? 'Switch to light mode' : 'Switch to dark mode'}
      title={isDark ? 'Light mode' : 'Dark mode'}
      className={cn(
        'btn-bazaar-secondary inline-flex h-10 w-10 shrink-0 items-center justify-center rounded-xl',
        className,
      )}
    >
      {isDark ? (
        <Sun className="h-4 w-4 text-[#FFC857]" aria-hidden="true" />
      ) : (
        <Moon className="h-4 w-4 text-charcoal" aria-hidden="true" />
      )}
    </button>
  );
}

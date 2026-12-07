import { useEffect, useState } from 'react';

export default function ColdStartBanner() {
  const [warmingUp, setWarmingUp] = useState(false);

  useEffect(() => {
    const handler = (event: Event) => {
      const custom = event as CustomEvent<boolean>;
      setWarmingUp(Boolean(custom.detail));
    };
    window.addEventListener('td:cold-start', handler);

    // Silently wake up AI service in parallel on first visit without blocking UI
    const baseUrl = import.meta.env.VITE_API_BASE_URL;
    if (baseUrl && !baseUrl.includes('localhost')) {
      fetch(`${baseUrl}/ai/status`).catch(() => {});
    }

    return () => window.removeEventListener('td:cold-start', handler);
  }, []);

  if (!warmingUp) return null;

  return (
    <div
      role="status"
      aria-live="polite"
      className="fixed bottom-4 left-4 z-50 flex max-w-xs items-center gap-3 rounded-2xl border border-indigo-500/30 bg-white/95 px-4 py-3 text-xs font-medium text-zinc-800 shadow-lg backdrop-blur-md dark:border-indigo-400/30 dark:bg-zinc-900/95 dark:text-zinc-100"
    >
      <span className="relative flex h-2.5 w-2.5 shrink-0">
        <span className="absolute inline-flex h-full w-full animate-ping rounded-full bg-indigo-500 opacity-75" />
        <span className="relative inline-flex h-2.5 w-2.5 rounded-full bg-indigo-600 dark:bg-indigo-400" />
      </span>
      <span>
        Waking up live backend servers…{' '}
        <span className="text-zinc-500 dark:text-zinc-400">(~25s on first visit)</span>
      </span>
    </div>
  );
}


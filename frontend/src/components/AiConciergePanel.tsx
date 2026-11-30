import { useEffect, useRef, useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import { useMutation } from '@tanstack/react-query';
import {
  ArrowRight,
  Calendar,
  MapPin,
  RotateCcw,
  Send,
  Sparkles,
  Ticket,
  X,
} from 'lucide-react';
import { apiClient } from '../lib/api';
import { formatRupees, type ConciergeEventPick, type ConciergeResponse } from '../types/event';

interface ChatMessage {
  id: string;
  sender: 'user' | 'ai';
  text: string;
  picks?: ConciergeEventPick[];
  timestamp: string;
  animate?: boolean;
}

const CATEGORY_COVERS: Record<string, string> = {
  CONCERT: 'https://images.unsplash.com/photo-1470229722913-7c0e2dbbafd3?auto=format&fit=crop&w=600&q=80',
  COMEDY: 'https://images.unsplash.com/photo-1585699324551-f6c309eedeca?auto=format&fit=crop&w=600&q=80',
  FESTIVAL: 'https://images.unsplash.com/photo-1514525253161-7a46d19cd819?auto=format&fit=crop&w=600&q=80',
  SPORTS: 'https://images.unsplash.com/photo-1540747913346-19e32dc3e97e?auto=format&fit=crop&w=600&q=80',
  TECH: 'https://images.unsplash.com/photo-1505373877841-8d25f7d46678?auto=format&fit=crop&w=600&q=80',
};

const QUICK_PROMPTS = [
  'Best live drops right now',
  'Events under ₹1,000',
  'Open-ground standing concerts',
  'How does Auto-Waitlist work?',
];

const FOLLOWUP_PROMPTS = [
  'Under ₹2,000',
  'Standing concerts?',
  'Most passes open',
];

function nowTime() {
  return new Date().toLocaleTimeString('en-IN', { hour: '2-digit', minute: '2-digit' });
}

function renderFormattedText(text: string) {
  return text.split('\n').map((line, lineIdx) => (
    <p key={lineIdx} className={lineIdx > 0 ? 'mt-1.5' : ''}>
      {line.split('**').map((part, i) =>
        i % 2 === 1 ? (
          <strong key={i} className="font-extrabold text-zinc-900 dark:text-white">
            {part}
          </strong>
        ) : (
          part
        ),
      )}
    </p>
  ));
}

function TypewriterMessage({ text, animate }: { text: string; animate?: boolean }) {
  const [shownLen, setShownLen] = useState(animate ? 0 : text.length);

  useEffect(() => {
    if (!animate) {
      setShownLen(text.length);
      return;
    }
    setShownLen(0);
    const step = Math.max(2, Math.ceil(text.length / 42));
    const timer = setInterval(() => {
      setShownLen((prev) => {
        if (prev + step >= text.length) {
          clearInterval(timer);
          return text.length;
        }
        return prev + step;
      });
    }, 16);
    return () => clearInterval(timer);
  }, [text, animate]);

  return <>{renderFormattedText(text.slice(0, shownLen))}</>;
}

const createWelcomeMsg = (): ChatMessage => ({
  id: 'welcome',
  sender: 'ai',
  text: "Hey! I'm **DropBot**, your personal TicketDrop AI concierge. Tell me your budget, city, or vibe and I'll match you with live drops right now!",
  timestamp: nowTime(),
});

export default function DropBotWidget() {
  const [open, setOpen] = useState(false);
  const [input, setInput] = useState('');
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [messages, setMessages] = useState<ChatMessage[]>(() => [createWelcomeMsg()]);
  const scrollEndRef = useRef<HTMLDivElement | null>(null);

  useEffect(() => {
    if (!open) return;
    scrollEndRef.current?.scrollIntoView({ behavior: 'smooth' });
  }, [messages, errorMsg, open]);

  useEffect(() => {
    if (!open) return;
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') setOpen(false);
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [open]);

  const chatMutation = useMutation({
    mutationFn: async (message: string) =>
      (await apiClient.post<ConciergeResponse>('/ai/concierge', { message })).data,
    onSuccess: (res) => {
      setErrorMsg(null);
      setMessages((prev) => [
        ...prev,
        {
          id: crypto.randomUUID(),
          sender: 'ai',
          text: res.reply,
          picks: res.recommendedEvents,
          timestamp: nowTime(),
          animate: true,
        },
      ]);
    },
    onError: () => {
      setErrorMsg('DropBot is offline right now. Make sure ai-service (port 8083) is running.');
    },
  });

  const sendPrompt = (text: string) => {
    const clean = text.trim();
    if (!clean || chatMutation.isPending) return;
    setErrorMsg(null);
    setMessages((prev) => [
      ...prev,
      { id: crypto.randomUUID(), sender: 'user', text: clean, timestamp: nowTime() },
    ]);
    setInput('');
    chatMutation.mutate(clean);
  };

  const handleSubmit = (e: FormEvent) => {
    e.preventDefault();
    sendPrompt(input);
  };

  return (
    <>
      {/* Floating Chat Popup Window */}
      {open && (
        <div className="animate-modal-pop fixed right-4 bottom-20 z-50 flex h-[540px] max-h-[78vh] w-[calc(100vw-2rem)] flex-col overflow-hidden rounded-3xl border border-zinc-200/90 bg-white/98 shadow-2xl shadow-zinc-900/25 backdrop-blur-xl sm:right-6 sm:bottom-22 sm:w-[395px] dark:border-zinc-800/90 dark:bg-[#101014]/98 dark:shadow-black/70">
          {/* Branded Gradient Header */}
          <div className="relative overflow-hidden bg-gradient-to-r from-[#FF3366] via-[#E62958] to-amber-500 px-4 py-3.5 text-white">
            <div className="relative flex items-center justify-between gap-2">
              <div className="flex items-center gap-2.5">
                <div className="relative flex h-9 w-9 items-center justify-center rounded-2xl bg-white/20 backdrop-blur-sm ring-1 ring-white/30">
                  <Sparkles className="h-4.5 w-4.5 text-white" />
                  <span className="absolute -right-0.5 -bottom-0.5 h-2.5 w-2.5 rounded-full bg-emerald-400 ring-2 ring-[#FF3366]" />
                </div>
                <div className="leading-tight">
                  <div className="text-sm font-extrabold tracking-tight">DropBot</div>
                  <div className="font-mono text-[10px] font-medium text-white/85">
                    AI Event Concierge · Online
                  </div>
                </div>
              </div>

              <div className="flex items-center gap-1">
                {messages.length > 1 && (
                  <button
                    type="button"
                    title="Reset conversation"
                    onClick={() => {
                      setMessages([createWelcomeMsg()]);
                      setErrorMsg(null);
                    }}
                    className="flex h-8 w-8 items-center justify-center rounded-xl bg-white/15 text-white transition hover:bg-white/25"
                  >
                    <RotateCcw className="h-3.5 w-3.5" />
                  </button>
                )}
                <button
                  type="button"
                  title="Minimize DropBot"
                  onClick={() => setOpen(false)}
                  className="flex h-8 w-8 items-center justify-center rounded-xl bg-white/15 text-white transition hover:bg-white/25"
                >
                  <X className="h-4 w-4" />
                </button>
              </div>
            </div>
          </div>

          {/* Messages Scroll Area */}
          <div className="flex-1 space-y-4 overflow-y-auto p-4">
            {messages.map((msg, idx) => {
              const isLastAi = msg.sender === 'ai' && idx === messages.length - 1;
              return (
                <div
                  key={msg.id}
                  className={`animate-slide-reveal flex flex-col gap-2 ${
                    msg.sender === 'user' ? 'items-end' : 'items-start'
                  }`}
                >
                  <div
                    className={`max-w-[88%] rounded-2xl px-3.5 py-2.5 text-xs leading-relaxed ${
                      msg.sender === 'user'
                        ? 'rounded-tr-sm bg-[#FF3366] font-medium text-white shadow-md shadow-[#FF3366]/20'
                        : 'rounded-tl-sm border border-zinc-200/90 bg-zinc-50 text-zinc-700 dark:border-zinc-800 dark:bg-zinc-900/80 dark:text-zinc-300'
                    }`}
                  >
                    {msg.sender === 'ai' ? (
                      <TypewriterMessage text={msg.text} animate={msg.animate} />
                    ) : (
                      msg.text
                    )}
                  </div>

                  {/* Compact Visual Event Cards */}
                  {msg.picks && msg.picks.length > 0 && (
                    <div className="w-full space-y-2.5">
                      {msg.picks.map((ev) => {
                        const cover = CATEGORY_COVERS[ev.category.toUpperCase()] ?? CATEGORY_COVERS.CONCERT;
                        return (
                          <div
                            key={ev.id}
                            className="group overflow-hidden rounded-2xl border border-zinc-200 bg-white shadow-sm transition hover:border-[#FF3366]/50 hover:shadow-md dark:border-zinc-800 dark:bg-[#15151B]"
                          >
                            <div className="flex gap-3 p-2.5">
                              <img
                                src={cover}
                                alt={ev.title}
                                className="h-18 w-18 shrink-0 rounded-xl object-cover transition duration-300 group-hover:scale-105"
                              />
                              <div className="min-w-0 flex-1">
                                <div className="flex items-center justify-between gap-1">
                                  <span className="rounded bg-[#FF3366]/10 px-1.5 py-0.5 font-mono text-[9px] font-bold text-[#FF3366]">
                                    {ev.category}
                                  </span>
                                  <span className="font-mono text-[9px] font-bold text-emerald-500">
                                    {ev.availableSeats} open
                                  </span>
                                </div>
                                <h4 className="mt-1 truncate text-xs font-extrabold text-zinc-900 dark:text-white">
                                  {ev.title}
                                </h4>
                                <p className="mt-0.5 flex items-center gap-1 truncate text-[10px] text-zinc-500">
                                  <MapPin className="h-2.5 w-2.5 shrink-0 text-[#FF3366]" />
                                  <span className="truncate">{ev.venueName}, {ev.city}</span>
                                </p>
                                <div className="mt-1.5 flex items-center justify-between">
                                  <span className="font-mono text-xs font-extrabold text-zinc-900 dark:text-white">
                                    From {formatRupees(ev.minPricePaise)}
                                  </span>
                                  <Link
                                    to={`/events/${ev.id}`}
                                    onClick={() => setOpen(false)}
                                    className="inline-flex items-center gap-1 rounded-lg bg-[#FF3366] px-2.5 py-1 text-[10px] font-bold text-white transition hover:bg-[#E62958]"
                                  >
                                    <Ticket className="h-2.5 w-2.5" /> Book <ArrowRight className="h-2.5 w-2.5" />
                                  </Link>
                                </div>
                              </div>
                            </div>
                          </div>
                        );
                      })}
                    </div>
                  )}

                  {/* Quick / Follow-Up Chips */}
                  {isLastAi && !chatMutation.isPending && (
                    <div className="flex flex-wrap gap-1.5 pt-0.5">
                      {(messages.length === 1 ? QUICK_PROMPTS : FOLLOWUP_PROMPTS).map((chip) => (
                        <button
                          key={chip}
                          type="button"
                          onClick={() => sendPrompt(chip)}
                          className="rounded-full border border-zinc-200 bg-white px-2.5 py-1 text-[10px] font-semibold text-zinc-600 transition hover:border-[#FF3366]/50 hover:bg-[#FF3366]/5 hover:text-[#FF3366] active:scale-95 dark:border-zinc-800 dark:bg-zinc-900 dark:text-zinc-300"
                        >
                          ✨ {chip}
                        </button>
                      ))}
                    </div>
                  )}

                  <span className="flex items-center gap-1 font-mono text-[9px] text-zinc-400">
                    {msg.sender === 'ai' && <Calendar className="hidden" />}
                    {msg.timestamp}
                  </span>
                </div>
              );
            })}

            {chatMutation.isPending && (
              <div className="animate-slide-reveal inline-flex items-center gap-2 rounded-2xl rounded-tl-sm border border-zinc-200 bg-zinc-50 px-3.5 py-2.5 text-[11px] font-medium text-zinc-500 dark:border-zinc-800 dark:bg-zinc-900">
                <span>DropBot is checking live drops</span>
                <span className="flex gap-1">
                  <span className="h-1.5 w-1.5 animate-bounce rounded-full bg-[#FF3366] [animation-delay:0ms]" />
                  <span className="h-1.5 w-1.5 animate-bounce rounded-full bg-amber-500 [animation-delay:150ms]" />
                  <span className="h-1.5 w-1.5 animate-bounce rounded-full bg-violet-500 [animation-delay:300ms]" />
                </span>
              </div>
            )}

            {errorMsg && (
              <div className="rounded-xl border border-rose-500/35 bg-rose-500/10 px-3 py-2.5 text-[11px] font-semibold text-rose-600 dark:text-rose-300">
                {errorMsg}
              </div>
            )}

            <div ref={scrollEndRef} />
          </div>

          {/* Sleek Bottom Input Composer */}
          <form
            onSubmit={handleSubmit}
            className="border-t border-zinc-200 bg-zinc-50/90 p-3 dark:border-zinc-800 dark:bg-zinc-950/90"
          >
            <div className="flex items-center gap-1.5 rounded-2xl border border-zinc-200 bg-white p-1 shadow-xs transition focus-within:border-[#FF3366] focus-within:ring-2 focus-within:ring-[#FF3366]/15 dark:border-zinc-800 dark:bg-[#111115]">
              <input
                value={input}
                onChange={(e) => setInput(e.target.value)}
                placeholder="Ask DropBot about events or budget..."
                className="h-9 flex-1 bg-transparent px-3 text-xs text-zinc-900 outline-none placeholder:text-zinc-400 dark:text-white"
              />
              <button
                type="submit"
                disabled={!input.trim() || chatMutation.isPending}
                aria-label="Send message to DropBot"
                className="flex h-9 w-9 shrink-0 items-center justify-center rounded-xl bg-[#FF3366] text-white shadow-sm shadow-[#FF3366]/30 transition hover:bg-[#E62958] active:scale-95 disabled:opacity-40"
              >
                <Send className="h-3.5 w-3.5" />
              </button>
            </div>
          </form>
        </div>
      )}

      {/* Floating Bottom-Right DropBot Launcher */}
      <button
        type="button"
        onClick={() => setOpen((v) => !v)}
        aria-label={open ? 'Close DropBot' : 'Open DropBot'}
        className="group fixed right-4 bottom-4 z-50 rounded-full bg-gradient-to-r from-[#FF3366] via-amber-500 to-violet-500 p-[1.5px] shadow-2xl shadow-[#FF3366]/35 transition-all duration-300 hover:-translate-y-1 hover:shadow-[#FF3366]/55 active:scale-95 sm:right-6 sm:bottom-6"
      >
        <span className="relative flex items-center gap-2.5 overflow-hidden rounded-full bg-white/95 px-3.5 py-2.5 backdrop-blur-xl transition-colors dark:bg-[#111116]/95">
          <span
            aria-hidden="true"
            className="animate-shimmer pointer-events-none absolute inset-y-0 left-0 w-1/3 bg-gradient-to-r from-transparent via-[#FF3366]/15 to-transparent dark:via-white/10"
          />
          <span className="relative flex h-7 w-7 items-center justify-center rounded-full bg-gradient-to-br from-[#FF3366] to-amber-500 text-white shadow-md shadow-[#FF3366]/40 transition-transform duration-300 group-hover:scale-105">
            {open ? <X className="h-3.5 w-3.5" /> : <Sparkles className="h-3.5 w-3.5" />}
            {!open && (
              <span className="absolute -top-0.5 -right-0.5 flex h-2.5 w-2.5">
                <span className="absolute inline-flex h-full w-full animate-ping rounded-full bg-emerald-400 opacity-80" />
                <span className="relative inline-flex h-2.5 w-2.5 rounded-full bg-emerald-400 ring-2 ring-white dark:ring-[#111116]" />
              </span>
            )}
          </span>
          <span className="relative hidden items-center gap-1.5 pr-1 sm:inline-flex">
            <span className="text-xs font-extrabold tracking-tight text-zinc-900 dark:text-white">
              DropBot
            </span>
            <span className="rounded-md bg-[#FF3366]/15 px-1.5 py-0.5 font-mono text-[9px] font-extrabold text-[#FF3366]">
              AI
            </span>
          </span>
        </span>
      </button>
    </>
  );
}

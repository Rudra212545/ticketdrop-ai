import { useEffect, useState } from 'react';
import { useMutation } from '@tanstack/react-query';
import {
  ArrowDownRight,
  ArrowRight,
  ArrowUpRight,
  CheckCircle2,
  ChevronDown,
  IndianRupee,
  Layers,
  Minus,
  RefreshCw,
  Sparkles,
  TrendingUp,
} from 'lucide-react';
import { apiClient } from '../lib/api';
import {
  formatRupees,
  type EventSummary,
  type PricingCopilotResponse,
} from '../types/event';

interface AiPricingCopilotProps {
  events: EventSummary[];
  onErrorNotice: (msg: string) => void;
}

export default function AiPricingCopilot({ events, onErrorNotice }: AiPricingCopilotProps) {
  const [selectedEventId, setSelectedEventId] = useState<string>(events[0]?.id ?? '');
  const [analysis, setAnalysis] = useState<PricingCopilotResponse | null>(null);

  const analyzeMutation = useMutation({
    mutationFn: async (eventId: string) =>
      (await apiClient.post<PricingCopilotResponse>('/ai/pricing-copilot', { eventId })).data,
    onSuccess: (res) => setAnalysis(res),
    onError: (err: unknown) => {
      const msg =
        (err as { response?: { data?: { detail?: string } } })?.response?.data?.detail ||
        'AI Pricing Co-Pilot is unavailable. Ensure ai-service (port 8083) is running.';
      onErrorNotice(msg);
    },
  });

  useEffect(() => {
    if (!selectedEventId && events.length > 0) {
      setSelectedEventId(events[0].id);
    }
  }, [events, selectedEventId]);

  // Auto-run analysis whenever the selected event changes so there is never an empty screen
  useEffect(() => {
    if (!selectedEventId) return;
    analyzeMutation.mutate(selectedEventId);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [selectedEventId]);

  if (events.length === 0) {
    return (
      <div className="animate-fade-up rounded-3xl border border-dashed border-zinc-300 bg-white p-14 text-center dark:border-zinc-800 dark:bg-[#111115]">
        <div className="mx-auto flex h-14 w-14 items-center justify-center rounded-2xl bg-[#FF3366]/15 text-[#FF3366]">
          <Sparkles className="h-7 w-7" />
        </div>
        <h3 className="mt-4 text-base font-extrabold text-zinc-900 dark:text-white">
          Create an event to unlock AI Pricing Co-Pilot
        </h3>
        <p className="mx-auto mt-1.5 max-w-md text-xs leading-relaxed text-zinc-500">
          Once you launch at least one event drop, AI Co-Pilot analyzes live tier sell-through and recommends dynamic pricing adjustments.
        </p>
      </div>
    );
  }

  const selectedEvent = events.find((e) => e.id === selectedEventId) ?? events[0];
  const demandBadgeColor = (level: string) => {
    if (level === 'SURGING') return 'bg-[#FF3366]/20 text-[#FF3366] ring-1 ring-[#FF3366]/35';
    if (level === 'HEALTHY') return 'bg-emerald-500/20 text-emerald-500 ring-1 ring-emerald-500/35';
    if (level === 'BUILDING') return 'bg-amber-500/20 text-amber-500 ring-1 ring-amber-500/35';
    return 'bg-sky-500/20 text-sky-400 ring-1 ring-sky-500/35';
  };

  const potentialDeltaPaise = (analysis?.tierAdvice ?? []).reduce(
    (sum, t) => sum + (t.suggestedPricePaise - t.currentPricePaise) * t.availableSeats,
    0,
  );
  const ringCircumference = 2 * Math.PI * 18;
  const ringOffset = ringCircumference * (1 - (analysis?.overallSellThroughPct ?? 0) / 100);

  return (
    <div className="animate-fade-up space-y-6">
      {/* Flagship Command Hero Banner */}
      <div className="relative overflow-hidden rounded-3xl border border-zinc-200 bg-gradient-to-br from-zinc-900 via-[#13131A] to-[#1D0F18] p-6 text-white shadow-2xl sm:p-7 dark:border-zinc-800">
        <div
          aria-hidden="true"
          className="pointer-events-none absolute inset-0 bg-[radial-gradient(circle_at_1px_1px,rgba(255,255,255,0.07)_1px,transparent_0)] [background-size:24px_24px] [mask-image:radial-gradient(ellipse_75%_80%_at_70%_30%,#000_40%,transparent_100%)]"
        />
        <div
          aria-hidden="true"
          className="animate-aurora pointer-events-none absolute -top-24 -right-24 h-72 w-72 rounded-full bg-[#FF3366]/25 blur-3xl"
        />
        <div
          aria-hidden="true"
          className="animate-aurora-delayed pointer-events-none absolute -bottom-24 left-1/3 h-64 w-64 rounded-full bg-violet-500/20 blur-3xl"
        />

        <div className="relative z-10 flex flex-col justify-between gap-5 lg:flex-row lg:items-end">
          <div>
            <div className="flex flex-wrap items-center gap-2">
              <span className="inline-flex items-center gap-1.5 rounded-full bg-[#FF3366]/20 px-3 py-1 font-mono text-[10px] font-bold text-[#FF3366] ring-1 ring-[#FF3366]/35">
                <Sparkles className="h-3 w-3" /> DYNAMIC DEMAND &amp; YIELD CO-PILOT
              </span>
              {analysis && (
                <span className="inline-flex items-center gap-1.5 rounded-full bg-emerald-500/15 px-3 py-1 font-mono text-[10px] font-semibold text-emerald-300 ring-1 ring-emerald-500/25">
                  <span className="h-1.5 w-1.5 animate-pulse rounded-full bg-emerald-400" />
                  Resilience4j · {analysis.circuitState}
                </span>
              )}
            </div>
            <h2 className="mt-3 text-2xl font-extrabold tracking-tight sm:text-3xl">
              AI Pricing Co-Pilot
            </h2>
            <p className="mt-1 max-w-xl text-xs leading-relaxed text-zinc-400 sm:text-sm">
              Real-time sell-through intelligence, tier-by-tier yield pricing, and launch playbooks grounded directly in your live inventory.
            </p>
          </div>

          <div className="flex flex-col gap-2.5 sm:flex-row sm:items-center">
            <div className="relative min-w-[250px]">
              <select
                value={selectedEventId}
                onChange={(e) => setSelectedEventId(e.target.value)}
                className="h-11 w-full cursor-pointer appearance-none rounded-xl border border-white/15 bg-black/50 pr-10 pl-3.5 text-xs font-bold text-white backdrop-blur-md outline-none transition focus:border-[#FF3366]"
              >
                {events.map((ev) => (
                  <option key={ev.id} value={ev.id} className="bg-zinc-900 text-white">
                    {ev.title} ({ev.status})
                  </option>
                ))}
              </select>
              <ChevronDown className="pointer-events-none absolute top-1/2 right-3 h-4 w-4 -translate-y-1/2 text-zinc-400" />
            </div>

            <button
              type="button"
              disabled={!selectedEventId || analyzeMutation.isPending}
              onClick={() => analyzeMutation.mutate(selectedEventId)}
              className="group relative inline-flex h-11 items-center justify-center gap-2 overflow-hidden rounded-xl bg-[#FF3366] px-5 text-xs font-bold text-white shadow-lg shadow-[#FF3366]/35 transition hover:-translate-y-0.5 hover:bg-[#E62958] active:scale-95 disabled:opacity-50"
            >
              <span
                aria-hidden="true"
                className="animate-shimmer pointer-events-none absolute inset-y-0 left-0 w-1/3 bg-gradient-to-r from-transparent via-white/25 to-transparent"
              />
              <RefreshCw className={`relative h-3.5 w-3.5 ${analyzeMutation.isPending ? 'animate-spin' : ''}`} />
              <span className="relative">
                {analyzeMutation.isPending ? 'Analyzing...' : 'Refresh Analysis'}
              </span>
            </button>
          </div>
        </div>
      </div>

      {/* Loading Skeleton */}
      {analyzeMutation.isPending && !analysis && (
        <div className="space-y-4">
          <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
            {[0, 1, 2, 3].map((i) => (
              <div
                key={i}
                className="h-28 animate-pulse rounded-2xl border border-zinc-200 bg-zinc-200/60 dark:border-zinc-800 dark:bg-zinc-900/70"
              />
            ))}
          </div>
          <div className="h-44 animate-pulse rounded-3xl border border-zinc-200 bg-zinc-200/60 dark:border-zinc-800 dark:bg-zinc-900/70" />
        </div>
      )}

      {/* Rich Live Analysis Dashboard */}
      {analysis && (
        <div className="animate-fade-up space-y-6">
          {/* 4 Live Yield KPI Cards */}
          <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
            <div className="group rounded-2xl border border-zinc-200 bg-white p-5 transition hover:-translate-y-0.5 hover:border-[#FF3366]/45 dark:border-zinc-800/80 dark:bg-[#111115]">
              <div className="flex items-center justify-between gap-2">
                <div>
                  <div className="font-mono text-[10px] font-semibold uppercase tracking-wider text-zinc-400">
                    SELL-THROUGH
                  </div>
                  <div className="mt-2 font-mono text-2xl font-extrabold text-zinc-900 dark:text-white">
                    {analysis.overallSellThroughPct}%
                  </div>
                  <div className="mt-1 text-[11px] text-zinc-500">
                    {selectedEvent.totalSeats - selectedEvent.availableSeats} of {selectedEvent.totalSeats} booked
                  </div>
                </div>
                <div className="relative flex h-12 w-12 shrink-0 items-center justify-center">
                  <svg className="h-12 w-12 -rotate-90" viewBox="0 0 44 44" aria-hidden="true">
                    <circle
                      cx="22"
                      cy="22"
                      r="18"
                      fill="none"
                      stroke="currentColor"
                      strokeWidth="3.5"
                      className="text-zinc-100 dark:text-zinc-800"
                    />
                    <circle
                      cx="22"
                      cy="22"
                      r="18"
                      fill="none"
                      stroke="#FF3366"
                      strokeWidth="3.5"
                      strokeLinecap="round"
                      strokeDasharray={ringCircumference}
                      strokeDashoffset={ringOffset}
                      className="transition-[stroke-dashoffset] duration-700 ease-out"
                    />
                  </svg>
                  <TrendingUp className="absolute h-4 w-4 text-[#FF3366]" />
                </div>
              </div>
            </div>

            <div className="group rounded-2xl border border-zinc-200 bg-white p-5 transition hover:-translate-y-0.5 hover:border-amber-500/45 dark:border-zinc-800/80 dark:bg-[#111115]">
              <div className="font-mono text-[10px] font-semibold uppercase tracking-wider text-zinc-400">
                DEMAND VELOCITY
              </div>
              <div className="mt-3">
                <span
                  className={`inline-flex rounded-full px-3 py-1 font-mono text-xs font-extrabold ${demandBadgeColor(
                    analysis.demandLevel,
                  )}`}
                >
                  {analysis.demandLevel.replace('_', ' ')}
                </span>
              </div>
              <div className="mt-2 text-[11px] text-zinc-500">
                Mode: {selectedEvent.seatingMode === 'STANDING' ? 'Open-Ground Standing' : 'Assigned Seating'}
              </div>
            </div>

            <div className="group rounded-2xl border border-zinc-200 bg-white p-5 transition hover:-translate-y-0.5 hover:border-emerald-500/45 dark:border-zinc-800/80 dark:bg-[#111115]">
              <div className="flex items-center justify-between text-xs font-medium text-zinc-500">
                <span className="font-mono text-[10px] font-semibold uppercase tracking-wider text-zinc-400">
                  EST. REMAINING IMPACT
                </span>
                <div className="flex h-7 w-7 items-center justify-center rounded-lg bg-emerald-500/15 text-emerald-500">
                  <IndianRupee className="h-3.5 w-3.5" />
                </div>
              </div>
              <div
                className={`mt-2 font-mono text-2xl font-extrabold ${
                  potentialDeltaPaise > 0
                    ? 'text-emerald-500'
                    : potentialDeltaPaise < 0
                      ? 'text-amber-500'
                      : 'text-zinc-900 dark:text-white'
                }`}
              >
                {potentialDeltaPaise > 0 ? '+' : potentialDeltaPaise < 0 ? '-' : ''}
                {formatRupees(Math.abs(potentialDeltaPaise))}
              </div>
              <div className="mt-1 text-[11px] text-zinc-500">
                {potentialDeltaPaise >= 0 ? 'Projected yield on open inventory' : 'Promo discount investment to boost velocity'}
              </div>
            </div>

            <div className="group rounded-2xl border border-zinc-200 bg-white p-5 transition hover:-translate-y-0.5 hover:border-violet-500/45 dark:border-zinc-800/80 dark:bg-[#111115]">
              <div className="flex items-center justify-between text-xs font-medium text-zinc-500">
                <span className="font-mono text-[10px] font-semibold uppercase tracking-wider text-zinc-400">
                  TIERS ANALYZED
                </span>
                <div className="flex h-7 w-7 items-center justify-center rounded-lg bg-violet-500/15 text-violet-400">
                  <Layers className="h-3.5 w-3.5" />
                </div>
              </div>
              <div className="mt-2 font-mono text-2xl font-extrabold text-zinc-900 dark:text-white">
                {analysis.tierAdvice.length}
              </div>
              <div className="mt-1 text-[11px] text-zinc-500">
                Starting from {formatRupees(selectedEvent.minPricePaise)}
              </div>
            </div>
          </div>

          {/* Executive AI Strategy Card */}
          <div className="relative overflow-hidden rounded-3xl border border-zinc-200 bg-white p-6 shadow-sm dark:border-zinc-800 dark:bg-[#111115]">
            <div className="absolute inset-y-0 left-0 w-1.5 bg-gradient-to-b from-[#FF3366] via-amber-500 to-violet-500" />
            <div className="pl-2">
              <div className="flex items-center gap-2 font-mono text-[10px] font-bold uppercase tracking-wider text-[#FF3366]">
                <Sparkles className="h-3.5 w-3.5" /> EXECUTIVE AI BRIEF · {analysis.eventTitle}
              </div>
              <p className="mt-2.5 text-sm leading-relaxed text-zinc-700 dark:text-zinc-200">
                {analysis.summary}
              </p>

              {/* Actionable Strategy Playbook */}
              <div className="mt-5 grid gap-3 sm:grid-cols-3">
                {analysis.actionItems.map((item, idx) => (
                  <div
                    key={idx}
                    className="flex items-start gap-2.5 rounded-2xl border border-zinc-200/80 bg-zinc-50/90 p-4 text-xs leading-relaxed text-zinc-700 transition hover:border-[#FF3366]/40 dark:border-zinc-800 dark:bg-zinc-950/70 dark:text-zinc-300"
                  >
                    <span className="flex h-6 w-6 shrink-0 items-center justify-center rounded-lg bg-emerald-500/15 font-mono text-[10px] font-extrabold text-emerald-500">
                      0{idx + 1}
                    </span>
                    <div>
                      <div className="mb-1 flex items-center gap-1 font-mono text-[9px] font-bold uppercase text-emerald-600 dark:text-emerald-400">
                        <CheckCircle2 className="h-3 w-3" /> Recommended Play
                      </div>
                      <span>{item}</span>
                    </div>
                  </div>
                ))}
              </div>
            </div>
          </div>

          {/* Per-Tier Price Optimization Cards */}
          <div>
            <div className="mb-3 flex items-center justify-between">
              <div>
                <h3 className="text-base font-extrabold text-zinc-900 dark:text-white">
                  Tier-by-Tier Price Optimization
                </h3>
                <p className="text-xs text-zinc-500">
                  Suggested face-value adjustments calibrated to each zone&apos;s real occupancy.
                </p>
              </div>
            </div>

            <div className="grid gap-5 md:grid-cols-2 lg:grid-cols-3">
              {analysis.tierAdvice.map((tier, idx) => {
                const delta = tier.suggestedPricePaise - tier.currentPricePaise;
                const pctDiff =
                  tier.currentPricePaise > 0
                    ? Math.round((delta / tier.currentPricePaise) * 100)
                    : 0;
                const accentRibbon =
                  delta > 0
                    ? 'from-emerald-500 to-teal-400'
                    : delta < 0
                      ? 'from-amber-500 to-orange-400'
                      : 'from-zinc-400 to-zinc-500';

                return (
                  <div
                    key={tier.tierName}
                    style={{ animationDelay: `${idx * 65}ms` }}
                    className="animate-fade-up group overflow-hidden rounded-3xl border border-zinc-200/90 bg-white shadow-sm transition-all duration-300 hover:-translate-y-1 hover:border-[#FF3366]/45 hover:shadow-xl dark:border-zinc-800/90 dark:bg-[#111115]"
                  >
                    <div className={`h-1.5 bg-gradient-to-r ${accentRibbon}`} />
                    <div className="p-5">
                      <div className="flex items-center justify-between gap-2">
                        <h4 className="truncate text-sm font-extrabold text-zinc-900 dark:text-white">
                          {tier.tierName}
                        </h4>
                        <span
                          className={`inline-flex shrink-0 items-center gap-0.5 rounded-full px-2.5 py-0.5 font-mono text-[10px] font-extrabold ${
                            delta > 0
                              ? 'bg-emerald-500/15 text-emerald-500'
                              : delta < 0
                                ? 'bg-amber-500/15 text-amber-500'
                                : 'bg-zinc-100 text-zinc-500 dark:bg-zinc-900 dark:text-zinc-400'
                          }`}
                        >
                          {delta > 0 ? (
                            <ArrowUpRight className="h-3 w-3" />
                          ) : delta < 0 ? (
                            <ArrowDownRight className="h-3 w-3" />
                          ) : (
                            <Minus className="h-3 w-3" />
                          )}
                          {delta > 0
                            ? `RAISE +${pctDiff}%`
                            : delta < 0
                              ? `PROMO ${pctDiff}%`
                              : 'HOLD STEADY'}
                        </span>
                      </div>

                      {/* Price Comparison Box */}
                      <div className="mt-4 flex items-center justify-between rounded-2xl border border-zinc-200/80 bg-zinc-50 px-4 py-3 dark:border-zinc-800 dark:bg-zinc-950/70">
                        <div>
                          <div className="font-mono text-[9px] font-semibold uppercase text-zinc-400">
                            CURRENT
                          </div>
                          <div className="mt-0.5 font-mono text-base font-bold text-zinc-600 dark:text-zinc-400">
                            {formatRupees(tier.currentPricePaise)}
                          </div>
                        </div>

                        <ArrowRight className="h-4 w-4 text-zinc-400" />

                        <div className="text-right">
                          <div className="font-mono text-[9px] font-bold uppercase text-[#FF3366]">
                            SUGGESTED
                          </div>
                          <div className="mt-0.5 font-mono text-xl font-extrabold text-zinc-900 dark:text-white">
                            {formatRupees(tier.suggestedPricePaise)}
                          </div>
                        </div>
                      </div>

                      {/* Sell-through Bar */}
                      <div className="mt-4">
                        <div className="flex justify-between font-mono text-[10px] text-zinc-500">
                          <span>{tier.sellThroughPct}% sold</span>
                          <span>{tier.availableSeats} / {tier.totalSeats} open</span>
                        </div>
                        <div className="mt-1.5 h-1.5 overflow-hidden rounded-full bg-zinc-100 dark:bg-zinc-800">
                          <div
                            style={{ width: `${tier.sellThroughPct}%` }}
                            className="h-full rounded-full bg-gradient-to-r from-[#FF3366] to-amber-500 transition-all duration-700"
                          />
                        </div>
                      </div>

                      <p className="mt-3.5 text-[11px] leading-relaxed text-zinc-500 dark:text-zinc-400">
                        {tier.recommendation}
                      </p>
                    </div>
                  </div>
                );
              })}
            </div>
          </div>
        </div>
      )}
    </div>
  );
}

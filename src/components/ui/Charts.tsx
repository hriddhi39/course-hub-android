"use client";

import React from "react";
import { motion } from "framer-motion";
import { useTheme } from "@/components/providers/ThemeProvider";

/** Circular Progress Ring */
export function CircularProgressRing({
  percent,
  size = 132,
  strokeWidth = 11,
  label = "Completed",
}: {
  percent: number;
  size?: number;
  strokeWidth?: number;
  label?: string;
}) {
  const { glassStyle } = useTheme();
  const isWarmFluid = glassStyle === "dark_liquid_fluid";

  const clamped = Math.max(0, Math.min(100, Math.round(percent)));
  const radius = (size - strokeWidth) / 2;
  const circumference = 2 * Math.PI * radius;
  const offset = circumference - (clamped / 100) * circumference;
  const gradId = isWarmFluid ? "coursehub-ring-grad-dlfg" : "coursehub-ring-grad";

  return (
    <div className="relative inline-flex items-center justify-center" style={{ width: size, height: size }}>
      <svg width={size} height={size} className="-rotate-90">
        <defs>
          {isWarmFluid ? (
            <linearGradient id={gradId} x1="0%" y1="0%" x2="100%" y2="100%">
              <stop offset="0%" stopColor="#e0784d" />
              <stop offset="58%" stopColor="#d49370" />
              <stop offset="100%" stopColor="#6ecbb8" />
            </linearGradient>
          ) : (
            <linearGradient id={gradId} x1="0%" y1="0%" x2="100%" y2="100%">
              <stop offset="0%" stopColor="#A3E635" />
              <stop offset="50%" stopColor="#38BDF8" />
              <stop offset="100%" stopColor="#A855F7" />
            </linearGradient>
          )}
        </defs>
        <circle
          cx={size / 2}
          cy={size / 2}
          r={radius}
          fill="none"
          stroke="currentColor"
          className="text-slate-300/30 dark:text-white/10"
          strokeWidth={strokeWidth}
        />
        <motion.circle
          cx={size / 2}
          cy={size / 2}
          r={radius}
          fill="none"
          stroke={`url(#${gradId})`}
          strokeWidth={strokeWidth}
          strokeLinecap="round"
          strokeDasharray={circumference}
          initial={{ strokeDashoffset: circumference }}
          animate={{ strokeDashoffset: offset }}
          transition={{ duration: 0.75, ease: [0.22, 1, 0.36, 1] }}
        />
      </svg>
      <div className="absolute inset-0 flex flex-col items-center justify-center text-center">
        <span className="text-2xl font-bold tracking-tight">{clamped}%</span>
        <span className="text-[11px] text-slate-500 dark:text-slate-400">{label}</span>
      </div>
    </div>
  );
}

/** 7-Day Activity Capsule Bar Chart */
export function ActivityCapsuleBars({
  data,
}: {
  data: { day: string; value: number; active?: boolean }[];
}) {
  const { glassStyle } = useTheme();
  const isWarmFluid = glassStyle === "dark_liquid_fluid";
  const max = Math.max(...data.map((d) => d.value), 1);

  return (
    <div className="flex items-end justify-between gap-2.5 h-44 pt-4">
      {data.map((item, idx) => {
        const heightPct = Math.max(18, Math.round((item.value / max) * 100));
        const activeBarClass = isWarmFluid
          ? "w-full rounded-full bg-gradient-to-t from-[#b25836] via-[#e0784d] to-[#f4cdb8] shadow-[0_0_16px_rgba(224,120,77,0.34)]"
          : "w-full rounded-full bg-gradient-to-t from-aurora-aqua via-white to-aurora-lime shadow-[0_0_24px_rgba(56,189,248,0.45)]";

        return (
          <div key={item.day} className="flex-1 flex flex-col items-center gap-2 h-full justify-end">
            <div className="relative w-full max-w-[34px] h-full flex items-end justify-center">
              <motion.div
                initial={{ height: 0 }}
                animate={{ height: `${heightPct}%` }}
                transition={{ delay: idx * 0.04, duration: 0.55, ease: [0.22, 1, 0.36, 1] }}
                className={
                  item.active
                    ? activeBarClass
                    : "w-full rounded-full bg-slate-300/60 dark:bg-white/10 hover:bg-white/20 transition-colors border border-white/10"
                }
                title={`${item.day}: ${item.value} mins`}
              />
            </div>
            <span className="text-[11px] font-medium text-slate-500 dark:text-slate-400">
              {item.day}
            </span>
          </div>
        );
      })}
    </div>
  );
}

/** Smooth Analytics Area Chart */
export function AnalyticsAreaChart({
  points,
}: {
  points: { label: string; value: number }[];
}) {
  const { glassStyle } = useTheme();
  const isWarmFluid = glassStyle === "dark_liquid_fluid";

  if (!points.length) return null;
  const width = 620;
  const height = 210;
  const padX = 24;
  const padY = 20;
  const max = Math.max(...points.map((p) => p.value), 1);

  const coords = points.map((p, i) => {
    const x = padX + (i / Math.max(points.length - 1, 1)) * (width - padX * 2);
    const y = height - padY - (p.value / max) * (height - padY * 2);
    return { x, y, ...p };
  });

  const linePath = coords.map((c, i) => `${i === 0 ? "M" : "L"} ${c.x} ${c.y}`).join(" ");
  const areaPath = `${linePath} L ${coords[coords.length - 1].x} ${height - padY} L ${coords[0].x} ${height - padY} Z`;
  const fillId = isWarmFluid ? "coursehub-area-fill-dlfg" : "coursehub-area-fill";
  const strokeId = isWarmFluid ? "coursehub-area-stroke-dlfg" : "coursehub-area-stroke";

  return (
    <div className="w-full overflow-x-auto">
      <svg viewBox={`0 0 ${width} ${height}`} className="w-full h-52 min-w-[420px]">
        <defs>
          {isWarmFluid ? (
            <>
              <linearGradient id={fillId} x1="0" y1="0" x2="0" y2="1">
                <stop offset="0%" stopColor="#e0784d" stopOpacity="0.26" />
                <stop offset="65%" stopColor="#7a4434" stopOpacity="0.09" />
                <stop offset="100%" stopColor="#372420" stopOpacity="0" />
              </linearGradient>
              <linearGradient id={strokeId} x1="0" y1="0" x2="1" y2="0">
                <stop offset="0%" stopColor="#c86742" />
                <stop offset="55%" stopColor="#e0784d" />
                <stop offset="100%" stopColor="#ef8b5e" />
              </linearGradient>
            </>
          ) : (
            <>
              <linearGradient id={fillId} x1="0" y1="0" x2="0" y2="1">
                <stop offset="0%" stopColor="#FB923C" stopOpacity="0.38" />
                <stop offset="55%" stopColor="#A855F7" stopOpacity="0.14" />
                <stop offset="100%" stopColor="#38BDF8" stopOpacity="0" />
              </linearGradient>
              <linearGradient id={strokeId} x1="0" y1="0" x2="1" y2="0">
                <stop offset="0%" stopColor="#A3E635" />
                <stop offset="45%" stopColor="#38BDF8" />
                <stop offset="100%" stopColor="#FB923C" />
              </linearGradient>
            </>
          )}
        </defs>
        {[0.25, 0.5, 0.75].map((r) => (
          <line
            key={r}
            x1={padX}
            y1={padY + r * (height - padY * 2)}
            x2={width - padX}
            y2={padY + r * (height - padY * 2)}
            stroke="currentColor"
            className="text-slate-400/15"
            strokeDasharray="4 4"
          />
        ))}
        <path d={areaPath} fill={`url(#${fillId})`} />
        <motion.path
          d={linePath}
          fill="none"
          stroke={`url(#${strokeId})`}
          strokeWidth="3"
          strokeLinecap="round"
          initial={{ pathLength: 0 }}
          animate={{ pathLength: 1 }}
          transition={{ duration: 0.8, ease: "easeOut" }}
        />
        {coords.map((c) => (
          <g key={c.label}>
            <circle
              cx={c.x}
              cy={c.y}
              r="4.5"
              fill={isWarmFluid ? "#2f221e" : "#07090F"}
              stroke={isWarmFluid ? "#ef8b5e" : "#38BDF8"}
              strokeWidth="2.5"
            />
            <text
              x={c.x}
              y={height - 3}
              textAnchor="middle"
              className="fill-slate-400 text-[10px]"
            >
              {c.label}
            </text>
          </g>
        ))}
      </svg>
    </div>
  );
}

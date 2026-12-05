"use client";

import React, { useCallback, useEffect, useRef, useState } from "react";
import { createPortal } from "react-dom";
import { AnimatePresence, motion } from "framer-motion";
import { Palette, Moon, Sun, Sparkles, Check, Droplets } from "lucide-react";
import { useTheme, type AccentTint } from "@/components/providers/ThemeProvider";

const ACCENT_OPTIONS: { id: AccentTint; label: string; dot: string }[] = [
  { id: "aqua", label: "Aurora Aqua", dot: "bg-sky-400" },
  { id: "violet", label: "Royal Violet", dot: "bg-purple-400" },
  { id: "mint", label: "Emerald Mint", dot: "bg-emerald-400" },
];

export function ThemeAppearanceMenu() {
  const { theme, accent, glassStyle, setTheme, setAccent, setGlassStyle } = useTheme();
  const [open, setOpen] = useState(false);
  const [mounted, setMounted] = useState(false);
  const [coords, setCoords] = useState<{ top: number; left: number }>({ top: 72, left: 16 });
  const buttonRef = useRef<HTMLButtonElement | null>(null);
  const menuRef = useRef<HTMLDivElement | null>(null);

  useEffect(() => {
    setMounted(true);
  }, []);

  const updatePosition = useCallback(() => {
    if (!buttonRef.current) return;
    const rect = buttonRef.current.getBoundingClientRect();
    const menuWidth = 276;
    const margin = 12;
    let left = rect.right - menuWidth;
    if (left < margin) left = margin;
    if (left + menuWidth > window.innerWidth - margin) {
      left = Math.max(margin, window.innerWidth - menuWidth - margin);
    }
    const top = Math.min(rect.bottom + 10, window.innerHeight - 420);
    setCoords({ top: Math.max(12, top), left });
  }, []);

  useEffect(() => {
    if (!open) return;
    updatePosition();

    function handleOutside(e: MouseEvent) {
      const target = e.target as Node;
      if (
        menuRef.current &&
        !menuRef.current.contains(target) &&
        buttonRef.current &&
        !buttonRef.current.contains(target)
      ) {
        setOpen(false);
      }
    }
    function handleKey(e: KeyboardEvent) {
      if (e.key === "Escape") setOpen(false);
    }

    document.addEventListener("mousedown", handleOutside);
    window.addEventListener("resize", updatePosition);
    window.addEventListener("scroll", updatePosition, true);
    window.addEventListener("keydown", handleKey);
    return () => {
      document.removeEventListener("mousedown", handleOutside);
      window.removeEventListener("resize", updatePosition);
      window.removeEventListener("scroll", updatePosition, true);
      window.removeEventListener("keydown", handleKey);
    };
  }, [open, updatePosition]);

  const isDarkLiquidFluid = glassStyle === "dark_liquid_fluid";

  return (
    <>
      <button
        ref={buttonRef}
        type="button"
        onClick={() => {
          updatePosition();
          setOpen((v) => !v);
        }}
        className={`w-9 h-9 rounded-full flex items-center justify-center transition-colors shrink-0 ${
          open
            ? "bg-[var(--accent-soft)] border border-[var(--accent-primary)]"
            : "bg-black/5 dark:bg-white/[0.08] hover:bg-black/10 dark:hover:bg-white/15"
        }`}
        aria-label="Liquid Glass Appearance Settings"
        aria-expanded={open}
        title="Theme & Liquid Glass Appearance"
      >
        <Palette className="w-4 h-4 text-[var(--accent-primary)]" />
      </button>

      {mounted &&
        createPortal(
          <AnimatePresence>
            {open && (
              <motion.div
                ref={menuRef}
                initial={{ opacity: 0, scale: 0.92, y: -8 }}
                animate={{ opacity: 1, scale: 1, y: 0 }}
                exit={{ opacity: 0, scale: 0.94, y: -6 }}
                transition={{ type: "spring", stiffness: 420, damping: 28 }}
                style={{ top: coords.top, left: coords.left, width: 276 }}
                className="fixed z-[220] liquid-glass rounded-3xl p-4 space-y-4 shadow-2xl"
              >
                <div className="flex items-center justify-between">
                  <span className="text-xs font-bold uppercase tracking-wider text-slate-400 flex items-center gap-1.5">
                    <Sparkles className="w-3.5 h-3.5 text-[var(--accent-primary)]" /> Liquid Glass UI
                  </span>
                </div>

                {/* Mode Toggle */}
                <div className="grid grid-cols-2 gap-1.5 p-1 rounded-2xl bg-black/10 dark:bg-white/[0.06]">
                  <button
                    type="button"
                    onClick={() => setTheme("dark")}
                    className={`py-1.5 rounded-xl text-xs font-semibold flex items-center justify-center gap-1.5 transition-all ${
                      theme === "dark"
                        ? "bg-white/15 text-white shadow-sm"
                        : "text-slate-500 dark:text-slate-400 hover:text-slate-900 dark:hover:text-white"
                    }`}
                  >
                    <Moon className="w-3.5 h-3.5" /> Obsidian
                  </button>
                  <button
                    type="button"
                    onClick={() => setTheme("light")}
                    className={`py-1.5 rounded-xl text-xs font-semibold flex items-center justify-center gap-1.5 transition-all ${
                      theme === "light"
                        ? "bg-white text-slate-900 shadow-sm"
                        : "text-slate-500 dark:text-slate-400 hover:text-slate-900 dark:hover:text-white"
                    }`}
                  >
                    <Sun className="w-3.5 h-3.5" /> Clear Light
                  </button>
                </div>

                {/* Glass Style & Theme Presets */}
                <div className="space-y-2">
                  <p className="text-[11px] font-semibold text-slate-400">Glass Material &amp; Theme</p>
                  <div className="grid grid-cols-2 gap-1.5">
                    <button
                      type="button"
                      onClick={() => setGlassStyle("obsidian_clear")}
                      className={`px-2.5 py-2 rounded-xl text-[11px] font-semibold border transition-all ${
                        glassStyle === "obsidian_clear"
                          ? "border-[var(--accent-primary)] bg-[var(--accent-soft)]"
                          : "border-white/10 bg-white/[0.03] opacity-75 hover:opacity-100"
                      }`}
                    >
                      Liquid Clear
                    </button>
                    <button
                      type="button"
                      onClick={() => setGlassStyle("classic")}
                      className={`px-2.5 py-2 rounded-xl text-[11px] font-semibold border transition-all ${
                        glassStyle === "classic"
                          ? "border-[var(--accent-primary)] bg-[var(--accent-soft)]"
                          : "border-white/10 bg-white/[0.03] opacity-75 hover:opacity-100"
                      }`}
                    >
                      Solid Frosted
                    </button>
                  </div>

                  {/* Dedicated New Theme Option: Dark Liquid Fluid Glass */}
                  <button
                    type="button"
                    onClick={() => setGlassStyle("dark_liquid_fluid")}
                    className={`w-full p-2.5 rounded-2xl border text-left transition-all flex items-center justify-between gap-2.5 ${
                      isDarkLiquidFluid
                        ? "border-[#d48c64]/70 bg-[#2b2420]/70 shadow-md"
                        : "border-white/10 bg-white/[0.03] hover:bg-white/[0.07]"
                    }`}
                  >
                    <div className="flex items-center gap-2.5 min-w-0">
                      <span
                        className="w-8 h-8 rounded-xl shrink-0 border border-white/20 flex items-center justify-center shadow-inner"
                        style={{
                          background:
                            "linear-gradient(180deg, #3b4654 0%, #5a4640 48%, #472a24 100%)",
                        }}
                      >
                        <Droplets className="w-4 h-4 text-[#e8d5c8]" />
                      </span>
                      <div className="min-w-0">
                        <p className="text-xs font-bold leading-tight truncate">
                          Dark Liquid Fluid Glass
                        </p>
                        <p className="text-[10px] text-slate-400 truncate">
                          Double-layer frosted • Twilight umber
                        </p>
                      </div>
                    </div>
                    {isDarkLiquidFluid && (
                      <Check className="w-4 h-4 text-[#d48c64] shrink-0" />
                    )}
                  </button>
                </div>

                {/* Accent Tint (applies to Liquid Clear & Solid Frosted themes) */}
                <div className={`space-y-1.5 transition-opacity ${isDarkLiquidFluid ? "opacity-55" : ""}`}>
                  <div className="flex items-center justify-between">
                    <p className="text-[11px] font-semibold text-slate-400">Accent Tint</p>
                    {isDarkLiquidFluid && (
                      <span className="text-[9px] uppercase tracking-wider text-slate-400">
                        Warm Atmospheric
                      </span>
                    )}
                  </div>
                  <div className="space-y-1.5">
                    {ACCENT_OPTIONS.map((opt) => {
                      const selected = accent === opt.id && !isDarkLiquidFluid;
                      return (
                        <button
                          key={opt.id}
                          type="button"
                          onClick={() => {
                            if (isDarkLiquidFluid) setGlassStyle("obsidian_clear");
                            setAccent(opt.id);
                          }}
                          className={`w-full px-3 py-2 rounded-xl text-xs font-semibold flex items-center justify-between border transition-all ${
                            selected
                              ? "border-[var(--accent-primary)] bg-[var(--accent-soft)]"
                              : "border-transparent hover:bg-white/[0.06]"
                          }`}
                        >
                          <span className="flex items-center gap-2.5">
                            <span className={`w-3 h-3 rounded-full ${opt.dot} shadow-sm`} />
                            {opt.label}
                          </span>
                          {selected && <Check className="w-3.5 h-3.5 text-[var(--accent-primary)]" />}
                        </button>
                      );
                    })}
                  </div>
                </div>
              </motion.div>
            )}
          </AnimatePresence>,
          document.body
        )}
    </>
  );
}

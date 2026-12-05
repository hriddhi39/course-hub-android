"use client";

import React from "react";
import { useTheme } from "@/components/providers/ThemeProvider";

/**
 * Lightweight, zero-overhead atmospheric backdrop exclusively for the
 * Dark Liquid Fluid Glass theme. Matches the exact twilight-slate top to
 * warm sunset-umber/mahogany bottom gradient of the reference UI.
 */
export function DarkLiquidFluidOverlay() {
  const { glassStyle } = useTheme();
  if (glassStyle !== "dark_liquid_fluid") return null;

  return <div className="dlfg-atmospheric-backdrop" aria-hidden="true" />;
}

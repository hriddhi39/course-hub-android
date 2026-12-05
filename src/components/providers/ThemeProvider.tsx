"use client";

import React, { createContext, useContext, useEffect, useState } from "react";

export type Theme = "dark" | "light";
export type AccentTint = "aqua" | "violet" | "mint";
export type GlassStyle = "obsidian_clear" | "classic" | "dark_liquid_fluid";

interface ThemeContextValue {
  theme: Theme;
  accent: AccentTint;
  glassStyle: GlassStyle;
  toggleTheme: () => void;
  setTheme: (t: Theme) => void;
  setAccent: (a: AccentTint) => void;
  setGlassStyle: (g: GlassStyle) => void;
}

const ThemeContext = createContext<ThemeContextValue>({
  theme: "dark",
  accent: "aqua",
  glassStyle: "dark_liquid_fluid",
  toggleTheme: () => {},
  setTheme: () => {},
  setAccent: () => {},
  setGlassStyle: () => {},
});

export function ThemeProvider({
  children,
  defaultTheme = "dark",
}: {
  children: React.ReactNode;
  defaultTheme?: Theme;
}) {
  const [theme, setThemeState] = useState<Theme>(defaultTheme);
  const [accent, setAccentState] = useState<AccentTint>("aqua");
  const [glassStyle, setGlassStyleState] = useState<GlassStyle>("dark_liquid_fluid");

  useEffect(() => {
    const savedTheme = window.localStorage.getItem("coursehub-theme") as Theme | null;
    const savedAccent = window.localStorage.getItem("coursehub-accent") as AccentTint | null;
    const savedGlass = window.localStorage.getItem("coursehub-glass") as GlassStyle | null;

    const initialGlass: GlassStyle =
      savedGlass === "obsidian_clear" ||
      savedGlass === "classic" ||
      savedGlass === "dark_liquid_fluid"
        ? savedGlass
        : "dark_liquid_fluid";

    const initialTheme: Theme =
      initialGlass === "dark_liquid_fluid"
        ? "dark"
        : savedTheme === "light" || savedTheme === "dark"
        ? savedTheme
        : defaultTheme;

    const initialAccent: AccentTint =
      savedAccent === "aqua" || savedAccent === "violet" || savedAccent === "mint"
        ? savedAccent
        : "aqua";

    setThemeState(initialTheme);
    setAccentState(initialAccent);
    setGlassStyleState(initialGlass);

    document.documentElement.classList.toggle("dark", initialTheme === "dark");
    document.documentElement.setAttribute("data-accent", initialAccent);
    document.documentElement.setAttribute("data-glass", initialGlass);
  }, [defaultTheme]);

  const setTheme = (t: Theme) => {
    setThemeState(t);
    window.localStorage.setItem("coursehub-theme", t);
    document.documentElement.classList.toggle("dark", t === "dark");

    // If user switches to Clear Light while Dark Liquid Fluid Glass is active, restore Liquid Clear
    if (t === "light" && glassStyle === "dark_liquid_fluid") {
      setGlassStyleState("obsidian_clear");
      window.localStorage.setItem("coursehub-glass", "obsidian_clear");
      document.documentElement.setAttribute("data-glass", "obsidian_clear");
    }
  };

  const setAccent = (a: AccentTint) => {
    setAccentState(a);
    window.localStorage.setItem("coursehub-accent", a);
    document.documentElement.setAttribute("data-accent", a);
  };

  const setGlassStyle = (g: GlassStyle) => {
    setGlassStyleState(g);
    window.localStorage.setItem("coursehub-glass", g);
    document.documentElement.setAttribute("data-glass", g);

    // Dark Liquid Fluid Glass always operates on dark charcoal atmospheric mode
    if (g === "dark_liquid_fluid" && theme !== "dark") {
      setThemeState("dark");
      window.localStorage.setItem("coursehub-theme", "dark");
      document.documentElement.classList.add("dark");
    }
  };

  const toggleTheme = () => setTheme(theme === "dark" ? "light" : "dark");

  return (
    <ThemeContext.Provider
      value={{
        theme,
        accent,
        glassStyle,
        toggleTheme,
        setTheme,
        setAccent,
        setGlassStyle,
      }}
    >
      {children}
    </ThemeContext.Provider>
  );
}

export function useTheme() {
  return useContext(ThemeContext);
}

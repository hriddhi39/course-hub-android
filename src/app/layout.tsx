import type { Metadata } from "next";
import { Inter, Plus_Jakarta_Sans } from "next/font/google";
import { ThemeProvider } from "@/components/providers/ThemeProvider";
import { RealtimeProvider } from "@/components/providers/RealtimeProvider";
import { PersistentUpdateBanner } from "@/components/providers/PersistentUpdateBanner";
import { NavigationProgress } from "@/components/ui/NavigationProgress";
import { DarkLiquidFluidOverlay } from "@/components/ui/DarkLiquidFluidOverlay";
import "./globals.css";

const inter = Inter({ subsets: ["latin"], variable: "--font-inter" });
const jakarta = Plus_Jakarta_Sans({ subsets: ["latin"], variable: "--font-jakarta" });

export const metadata: Metadata = {
  title: "Course Hub — Premium Glassmorphism Online Learning Platform",
  description:
    "Professional EdTech LMS with Liquid Glass design, individual course enrollment, YouTube Unlisted learning player, secure PDF/DOCX delivery, and real-time Super Admin control.",
};

export default function RootLayout({ children }: { children: React.ReactNode }) {
  return (
    <html
      lang="en"
      data-glass="dark_liquid_fluid"
      className={`dark ${inter.variable} ${jakarta.variable}`}
      suppressHydrationWarning
    >
      <body className="min-h-screen font-sans antialiased selection:bg-aurora-aqua/30 selection:text-white">
        <div className="coursehub-ambient-bg" />
        <NavigationProgress />
        <ThemeProvider defaultTheme="dark">
          <DarkLiquidFluidOverlay />
          <RealtimeProvider>
            <PersistentUpdateBanner />
            {children}
          </RealtimeProvider>
        </ThemeProvider>
      </body>
    </html>
  );
}

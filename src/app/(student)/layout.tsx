import React from "react";
import { FloatingNavbar } from "@/components/ui/FloatingNavbar";
import { requireStudentPageAuth } from "@/lib/auth/guards";

const STUDENT_NAV = [
  { label: "Dashboard", href: "/dashboard" },
  { label: "My Courses", href: "/my-courses" },
  { label: "Marketplace", href: "/marketplace" },
  { label: "Documents", href: "/documents" },
  { label: "Messages", href: "/messages" },
  { label: "Support", href: "/support" },
];

export default async function StudentLayout({ children }: { children: React.ReactNode }) {
  const ctx = await requireStudentPageAuth();

  return (
    <div className="min-h-screen flex flex-col">
      <FloatingNavbar
        items={STUDENT_NAV}
        user={{
          full_name: ctx.profile.full_name,
          email: ctx.email,
          avatar_url: ctx.profile.avatar_url,
          isAdmin: ctx.isAdmin,
        }}
      />
      <main className="flex-1 max-w-7xl w-full mx-auto px-4 sm:px-6 py-8 dlfg-outer-shell">{children}</main>
    </div>
  );
}

import React from "react";
import { redirect } from "next/navigation";
import { getServerAuthContext } from "@/lib/auth/guards";
import { formatRoleLabel } from "@/lib/auth/rbac-catalog";
import { AdminSidebar } from "@/components/admin/AdminSidebar";
import { StaffPresenceHeartbeat } from "@/components/admin/StaffPresenceHeartbeat";

export default async function AdminLayout({ children }: { children: React.ReactNode }) {
  const ctx = await getServerAuthContext();
  if (!ctx) redirect("/login");
  if (!ctx.isAdmin) redirect("/dashboard");
  if (ctx.profile.must_change_password) redirect("/force-password-change");

  const allowedPermissions = Object.values(ctx.effectivePermissions)
    .filter((p) => p.allowed)
    .map((p) => p.key);

  return (
    <div className="min-h-screen max-w-[1440px] mx-auto px-4 sm:px-6 py-6 flex flex-col lg:flex-row gap-6 dlfg-admin-shell">
      <StaffPresenceHeartbeat />
      <AdminSidebar
        adminName={ctx.profile.full_name}
        adminEmail={ctx.email}
        isSuperAdmin={ctx.isSuperAdmin}
        roleLabel={formatRoleLabel(ctx.primaryRole)}
        allowedPermissions={allowedPermissions}
      />
      <main className="flex-1 min-w-0 space-y-6">{children}</main>
    </div>
  );
}

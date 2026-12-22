import { Building2, CircleHelp } from "lucide-react";
import { NavLink } from "react-router-dom";
import { adminSections } from "../../constants/navigation";

type AdminSidebarProps = {
  mobileOpen: boolean;
  onNavigate: () => void;
};

export default function AdminSidebar({ mobileOpen, onNavigate }: AdminSidebarProps) {
  return (
    <>
      {mobileOpen && (
        <button
          aria-label="Close navigation menu"
          className="fixed inset-0 z-40 bg-navy/40 lg:hidden"
          onClick={onNavigate}
          type="button"
        />
      )}
      <aside
        aria-label="Main navigation"
        className={`fixed inset-y-0 left-0 z-50 flex w-[min(18rem,85vw)] flex-col border-r border-border bg-white transition-transform duration-200 lg:w-64 lg:translate-x-0 ${mobileOpen ? "translate-x-0" : "-translate-x-full"}`}
      >
        <div className="flex h-16 shrink-0 items-center gap-3 border-b border-border px-5">
          <span className="flex size-9 items-center justify-center rounded-lg bg-primary text-white">
            <Building2 aria-hidden="true" size={20} />
          </span>
          <div className="min-w-0">
            <p className="text-sm font-bold tracking-wide text-navy">UniFix</p>
            <p className="text-xs text-secondary">Campus administration</p>
          </div>
        </div>

        <nav aria-label="Admin sections" className="flex-1 overflow-y-auto px-3 py-5">
          <p className="px-3 pb-3 text-xs font-semibold uppercase tracking-wider text-secondary">
            Workspace
          </p>
          <ul className="space-y-1">
            {adminSections.map(({ label, path, icon: Icon }) => (
              <li key={path}>
                <NavLink
                  className={({ isActive }) =>
                    `flex min-h-11 items-center gap-3 rounded-lg px-3 text-sm font-medium transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary ${
                      isActive
                        ? "bg-blue-50 text-primary"
                        : "text-secondary hover:bg-slate-50 hover:text-navy"
                    }`
                  }
                  end={path === "/"}
                  onClick={onNavigate}
                  to={path}
                >
                  <Icon aria-hidden="true" size={19} strokeWidth={1.8} />
                  <span>{label}</span>
                </NavLink>
              </li>
            ))}
          </ul>
        </nav>

        <div className="border-t border-border p-4">
          <div className="flex gap-3 rounded-xl bg-slate-50 p-3">
            <CircleHelp aria-hidden="true" className="mt-0.5 shrink-0 text-secondary" size={18} />
            <p className="text-xs leading-5 text-secondary">
              Manage maintenance staff accounts and campus access here.
            </p>
          </div>
        </div>
      </aside>
    </>
  );
}

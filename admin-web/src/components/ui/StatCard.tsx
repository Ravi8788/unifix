import type { LucideIcon } from "lucide-react";

type StatCardProps = {
  label: string;
  icon: LucideIcon;
  value?: string;
  helper?: string;
};

export default function StatCard({
  label,
  icon: Icon,
  value = "—",
  helper = "Live data will appear when connected.",
}: StatCardProps) {
  return (
    <article className="admin-card-hover flex h-full min-h-[152px] flex-col rounded-card border border-border bg-white p-5 shadow-card">
      <div className="flex items-start justify-between gap-3">
        <h2 className="text-sm font-medium text-secondary">{label}</h2>
        <span className="flex size-10 shrink-0 items-center justify-center rounded-lg bg-blue-50 text-primary">
          <Icon aria-hidden="true" size={20} />
        </span>
      </div>
      <p className="mt-4 font-display text-[32px] font-bold tracking-tight text-navy">{value}</p>
      <p className="mt-auto pt-1 text-xs leading-5 text-secondary">{helper}</p>
    </article>
  );
}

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
    <article className="rounded-xl border border-border bg-white p-5 shadow-sm transition-shadow hover:shadow-md">
      <div className="flex items-start justify-between gap-3">
        <h2 className="text-sm font-medium text-secondary">{label}</h2>
        <span className="flex size-10 shrink-0 items-center justify-center rounded-lg bg-blue-50 text-primary">
          <Icon aria-hidden="true" size={20} />
        </span>
      </div>
      <p className="mt-4 text-3xl font-bold tracking-tight text-navy">{value}</p>
      <p className="mt-1 text-xs leading-5 text-secondary">{helper}</p>
    </article>
  );
}

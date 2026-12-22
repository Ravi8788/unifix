import type { ReactNode } from "react";

type Status =
  | "submitted"
  | "under_review"
  | "assigned"
  | "in_progress"
  | "resolved"
  | "closed"
  | "rejected";

const statusStyles: Record<Status, string> = {
  submitted: "border-blue-200 bg-blue-50 text-blue-700",
  under_review: "border-amber-200 bg-amber-50 text-amber-800",
  assigned: "border-indigo-200 bg-indigo-50 text-indigo-700",
  in_progress: "border-amber-200 bg-amber-100 text-amber-900",
  resolved: "border-green-200 bg-green-50 text-green-700",
  closed: "border-slate-200 bg-slate-100 text-slate-700",
  rejected: "border-red-200 bg-red-50 text-red-700",
};

function readableLabel(value: string) {
  return value.replaceAll("_", " ").replace(/\b\w/g, (letter) => letter.toUpperCase());
}

export function StatusBadge({ status }: { status: Status }) {
  return (
    <span className={`inline-flex min-h-7 items-center rounded-full border px-2.5 text-xs font-semibold ${statusStyles[status]}`}>
      {readableLabel(status)}
    </span>
  );
}

type Priority = "low" | "medium" | "high";

const priorityStyles: Record<Priority, string> = {
  low: "bg-slate-100 text-slate-700",
  medium: "bg-blue-50 text-blue-700",
  high: "bg-amber-50 text-amber-800",
};

export function PriorityBadge({ priority }: { priority: Priority }) {
  return (
    <span className={`inline-flex min-h-7 items-center gap-2 rounded-full px-2.5 text-xs font-semibold ${priorityStyles[priority]}`}>
      <span aria-hidden="true" className="size-1.5 rounded-full bg-current" />
      {readableLabel(priority)}
    </span>
  );
}

export function StatePill({ children }: { children: ReactNode }) {
  return (
    <span className="inline-flex min-h-7 items-center rounded-full border border-border bg-slate-50 px-2.5 text-xs font-medium text-secondary">
      {children}
    </span>
  );
}

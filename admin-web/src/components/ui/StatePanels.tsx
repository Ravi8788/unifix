import { AlertCircle, CheckCircle2, Inbox, LoaderCircle } from "lucide-react";
import type { ReactNode } from "react";
import Button from "./Button";

type StatePanelProps = {
  title: string;
  description: string;
  icon?: ReactNode;
  action?: ReactNode;
};

export function EmptyState({
  title = "No information yet",
  description = "When information is available, it will appear here.",
  action,
}: Partial<StatePanelProps>) {
  return (
    <div className="flex flex-col items-center justify-center px-5 py-12 text-center">
      <span className="flex size-12 items-center justify-center rounded-full bg-slate-100 text-secondary">
        <Inbox aria-hidden="true" size={22} />
      </span>
      <h3 className="mt-4 text-base font-semibold text-navy">{title}</h3>
      <p className="mt-2 max-w-md text-sm leading-6 text-secondary">{description}</p>
      {action && <div className="mt-5">{action}</div>}
    </div>
  );
}

export function ErrorState({
  title = "We couldn’t load this",
  description = "Check your connection and try again.",
  onRetry,
}: Partial<StatePanelProps> & { onRetry?: () => void }) {
  return (
    <div className="flex flex-col items-center justify-center px-5 py-12 text-center" role="alert">
      <span className="flex size-12 items-center justify-center rounded-full bg-red-50 text-error">
        <AlertCircle aria-hidden="true" size={22} />
      </span>
      <h3 className="mt-4 text-base font-semibold text-navy">{title}</h3>
      <p className="mt-2 max-w-md text-sm leading-6 text-secondary">{description}</p>
      {onRetry && (
        <Button className="mt-5" onClick={onRetry} variant="secondary">
          Try again
        </Button>
      )}
    </div>
  );
}

export function LoadingSkeleton({ rows = 3 }: { rows?: number }) {
  return (
    <div aria-label="Loading" className="space-y-3" role="status">
      {Array.from({ length: rows }, (_, index) => (
        <div className="animate-pulse rounded-lg border border-border bg-white p-4" key={index}>
          <div className="h-4 w-1/3 rounded bg-slate-200" />
          <div className="mt-3 h-3 w-2/3 rounded bg-slate-100" />
        </div>
      ))}
      <span className="sr-only">Loading content</span>
    </div>
  );
}

export function SuccessMessage({ children }: { children: ReactNode }) {
  return (
    <div className="flex items-start gap-3 rounded-lg border border-green-200 bg-green-50 px-4 py-3 text-sm text-green-800" role="status">
      <CheckCircle2 aria-hidden="true" className="mt-0.5 shrink-0" size={18} />
      <p>{children}</p>
    </div>
  );
}

export function InlineLoading({ label = "Loading" }: { label?: string }) {
  return (
    <div className="flex items-center gap-2 text-sm text-secondary" role="status">
      <LoaderCircle aria-hidden="true" className="animate-spin" size={18} />
      {label}
    </div>
  );
}

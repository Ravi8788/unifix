import { useMemo, useState } from "react";
import PageHeading from "../components/ui/PageHeading";
import { TextField } from "../components/ui/FormControls";
import { ErrorState, LoadingSkeleton } from "../components/ui/StatePanels";
import Button from "../components/ui/Button";
import { useAdminData } from "../hooks/useAdminData";
import { useAdminMetrics } from "../hooks/useAdminMetrics";

type CountRow = { label: string; count: number };

const STATUSES = [
  "submitted",
  "under_review",
  "assigned",
  "in_progress",
  "resolved",
  "closed",
  "rejected",
] as const;

function countBy(values: string[]) {
  const counts = new Map<string, number>();
  values.forEach((value) => counts.set(value, (counts.get(value) ?? 0) + 1));
  return [...counts.entries()]
    .map(([label, count]) => ({ label, count }))
    .sort((left, right) => right.count - left.count);
}

function Distribution({ rows }: { rows: CountRow[] }) {
  if (rows.length === 0) return <p className="mt-4 text-sm text-secondary">No records.</p>;
  const max = Math.max(1, ...rows.map((row) => row.count));
  return (
    <div className="mt-4 space-y-3">
      {rows.map((row) => (
        <div className="grid grid-cols-[minmax(6rem,9rem)_1fr_2rem] items-center gap-3" key={row.label}>
          <span className="truncate text-sm capitalize text-secondary">{row.label.replaceAll("_", " ")}</span>
          <div className="h-2.5 rounded-full bg-slate-100">
            <div className="h-full rounded-full bg-primary" style={{ width: `${row.count / max * 100}%` }} />
          </div>
          <span className="text-right text-sm font-semibold text-navy">{row.count}</span>
        </div>
      ))}
    </div>
  );
}

export default function ReportsPage() {
  const { complaints, categories, locations, staff, loading, error, retry } = useAdminData();
  const overview = useAdminMetrics();
  const [from, setFrom] = useState("");
  const [to, setTo] = useState("");
  const invalidRange = Boolean(from && to && from > to);
  const reportLoading = loading || overview.loading;
  const reportError = error ?? overview.error;

  const filtered = useMemo(() => {
    if (invalidRange) return [];
    const after = from ? new Date(`${from}T00:00:00`).getTime() : Number.NEGATIVE_INFINITY;
    const before = to ? new Date(`${to}T23:59:59.999`).getTime() : Number.POSITIVE_INFINITY;
    return complaints.filter((item) => item.createdAt >= after && item.createdAt <= before);
  }, [complaints, from, to, invalidRange]);

  const report = useMemo(() => {
    const statusRows = STATUSES.map((status) => ({
      label: status,
      count: filtered.filter((complaint) => complaint.status === status).length,
    }));
    const categoryLabels = new Map(categories.map((item) => [item.id, item.label]));
    const locationLabels = new Map(locations.map((item) => [item.id, item.label]));
    const staffLabels = new Map(staff.map((item) => [item.uid, item.name]));
    const mappedCounts = (values: string[], labels: Map<string, string>) =>
      countBy(values).map((item) => ({ ...item, label: labels.get(item.label) ?? item.label }));
    const assignedStaff = filtered
      .map((complaint) => complaint.assignedStaffId)
      .filter((uid): uid is string => Boolean(uid));
    const priorities = countBy(filtered.map((complaint) => complaint.priority));
    return {
      total: filtered.length,
      statusRows,
      categories: mappedCounts(filtered.map((item) => item.categoryId), categoryLabels),
      locations: mappedCounts(filtered.map((item) => item.locationId), locationLabels),
      priorities,
      staff: mappedCounts(assignedStaff, staffLabels),
    };
  }, [categories, filtered, locations, staff]);

  if (reportLoading) return <LoadingSkeleton rows={6} />;
  if (reportError) {
    return (
      <>
        <PageHeading description="Live reports from Firebase records." title="Reports" />
        <ErrorState description={reportError} title="Report data unavailable" />
        <Button className="mt-3" onClick={() => { retry(); overview.retry(); }} variant="secondary">
          Retry
        </Button>
      </>
    );
  }

  const summary = overview.metrics;
  const groups: Array<{ title: string; rows: CountRow[] }> = [
    { title: "Complaints by status", rows: report.statusRows },
    { title: "Complaints by category", rows: report.categories },
    { title: "Complaints by location", rows: report.locations },
    { title: "Complaints by priority", rows: report.priorities },
    { title: "Staff assignments", rows: report.staff },
    {
      title: "Student feedback ratings",
      rows: summary.ratingDistribution.map((count, index) => ({
        label: `${index + 1} star`,
        count,
      })),
    },
  ];

  return (
    <>
      <PageHeading description="Live counts; date filters apply to complaint breakdowns." title="Reports" />
      <section className="mb-5 grid gap-3 sm:grid-cols-2">
        <TextField label="Complaint start date" onChange={(event) => setFrom(event.target.value)} type="date" value={from} />
        <TextField label="Complaint end date" onChange={(event) => setTo(event.target.value)} type="date" value={to} />
      </section>
      {invalidRange && (
        <p className="mb-5 rounded-lg border border-red-200 bg-red-50 p-3 text-sm text-error" role="alert">
          The start date must be on or before the end date.
        </p>
      )}
      <section className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
        {[
          ["Complaints", invalidRange ? "—" : report.total],
          ["Active students", summary.activeStudents],
          ["Active staff", summary.activeStaff],
          ["Lost reports", summary.lostReports],
          ["Found reports", summary.foundReports],
          ["Pending handovers", summary.pendingHandovers],
          ["Pending ownership claims", summary.pendingClaims],
          ["Returned items", summary.returnedItems],
          ["Student feedback", summary.feedbackCount],
          ["Average rating", summary.feedbackAverage.toFixed(1)],
        ].map(([label, value]) => (
          <article className="rounded-xl border border-border bg-white p-5" key={String(label)}>
            <p className="text-sm text-secondary">{label}</p>
            <p className="mt-2 text-3xl font-bold text-navy">{value}</p>
          </article>
        ))}
      </section>
      <section className="mt-5 grid gap-5 xl:grid-cols-2">
        {invalidRange ? (
          <p className="rounded-lg border border-red-200 bg-red-50 p-3 text-sm text-error" role="alert">
            Clear or correct the date range to view complaint breakdowns.
          </p>
        ) : groups.map((group) => (
          <article className="rounded-xl border border-border bg-white p-5" key={group.title}>
            <h2 className="font-semibold text-navy">{group.title}</h2>
            <Distribution rows={group.rows} />
          </article>
        ))}
      </section>
    </>
  );
}

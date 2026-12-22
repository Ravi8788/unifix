import { ClipboardCheck, Clock3, ListTodo, ShieldCheck } from "lucide-react";
import DataTable, { type TableColumn } from "../components/ui/DataTable";
import PageHeading from "../components/ui/PageHeading";
import StatCard from "../components/ui/StatCard";

type ComplaintRow = {
  id: string;
};

const columns: TableColumn<ComplaintRow>[] = [
  { key: "reference", header: "Reference", render: (row) => row.id },
  { key: "issue", header: "Issue", render: () => "—" },
  { key: "status", header: "Status", render: () => "—" },
  { key: "updated", header: "Last updated", render: () => "—" },
];

export default function HomePage() {
  return (
    <>
      <PageHeading
        description="A clear view of campus concerns and their progress."
        title="Dashboard"
      />
      <section aria-label="Complaint overview" className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
        <StatCard icon={ListTodo} label="Open complaints" />
        <StatCard icon={Clock3} label="Awaiting review" />
        <StatCard icon={ClipboardCheck} label="In progress" />
        <StatCard icon={ShieldCheck} label="Resolved" />
      </section>
      <section className="mt-8 overflow-hidden rounded-xl border border-border bg-white">
        <div className="border-b border-border px-4 py-4 sm:px-5">
          <h2 className="text-base font-semibold text-navy">Recent complaints</h2>
          <p className="mt-1 text-sm text-secondary">
            Live records will be shown when complaint data is connected.
          </p>
        </div>
        <DataTable columns={columns} rowKey={(row) => row.id} rows={[]} />
      </section>
      <div className="mt-5 rounded-xl border border-blue-100 bg-blue-50/70 px-4 py-3 text-sm leading-6 text-blue-900">
        This admin shell contains no sample records or calculated statistics.
      </div>
    </>
  );
}

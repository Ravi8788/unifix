import type { ReactNode } from "react";
import { EmptyState } from "./StatePanels";

export type TableColumn<Row> = {
  key: string;
  header: string;
  render: (row: Row) => ReactNode;
  className?: string;
};

type DataTableProps<Row> = {
  columns: TableColumn<Row>[];
  rows: Row[];
  rowKey: (row: Row) => string;
  emptyTitle?: string;
  emptyDescription?: string;
};

export default function DataTable<Row>({
  columns,
  rows,
  rowKey,
  emptyTitle,
  emptyDescription,
}: DataTableProps<Row>) {
  if (rows.length === 0) {
    return (
      <EmptyState
        description={emptyDescription ?? "There are no records to show yet."}
        title={emptyTitle ?? "No records"}
      />
    );
  }

  return (
    <div className="max-w-full overflow-x-auto">
      <table className="w-full min-w-[640px] border-collapse text-left text-sm">
        <thead className="bg-slate-50 text-xs font-semibold uppercase tracking-wide text-secondary">
          <tr>
            {columns.map((column) => (
              <th className={`px-4 py-3 ${column.className ?? ""}`} key={column.key} scope="col">
                {column.header}
              </th>
            ))}
          </tr>
        </thead>
        <tbody className="divide-y divide-border">
          {rows.map((row) => (
            <tr className="bg-white transition-colors hover:bg-slate-50" key={rowKey(row)}>
              {columns.map((column) => (
                <td className={`px-4 py-4 text-navy ${column.className ?? ""}`} key={column.key}>
                  {column.render(row)}
                </td>
              ))}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

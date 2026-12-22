import { useEffect, useMemo, useState, type FormEvent } from "react";
import { Pencil, Plus, ToggleLeft, ToggleRight } from "lucide-react";
import Button from "../components/ui/Button";
import Dialog, { ConfirmationModal } from "../components/ui/Dialog";
import { FilterControl, SearchField, TextField } from "../components/ui/FormControls";
import PageHeading from "../components/ui/PageHeading";
import { EmptyState, ErrorState, LoadingSkeleton } from "../components/ui/StatePanels";
import { useToast } from "../components/ui/ToastProvider";
import { authErrorMessage } from "../services/authErrors";
import {
  observeCatalog,
  saveCatalogItem,
  setCatalogActive,
  type CatalogItem,
  type CatalogKind,
} from "../services/catalogService";

type Props = { kind: CatalogKind };
type FormValue = { name: string; building: string; floor: string; room: string; description: string };
const empty: FormValue = { name: "", building: "", floor: "", room: "", description: "" };

export default function CatalogPage({ kind }: Props) {
  const isCategory = kind !== "locations";
  const isItemCategory = kind === "itemCategories";
  const [items, setItems] = useState<CatalogItem[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [editing, setEditing] = useState<CatalogItem | null | undefined>(undefined);
  const [toggleTarget, setToggleTarget] = useState<CatalogItem | null>(null);
  const [form, setForm] = useState(empty);
  const [busy, setBusy] = useState(false);
  const [search, setSearch] = useState("");
  const [activeFilter, setActiveFilter] = useState("");
  const [reloadToken, setReloadToken] = useState(0);
  const toast = useToast();
  const activeCount = items.filter((item) => item.isActive === true).length;

  useEffect(() => observeCatalog(kind, (records) => {
    setItems(records);
    setLoading(false);
    setError(null);
  }, (reason) => {
    setLoading(false);
    setError(authErrorMessage(reason));
  }), [kind, reloadToken]);

  const normalize = (value: string) => value.trim().replace(/\s+/g, " ").toLocaleLowerCase();
  const duplicate = useMemo(() => {
    if (editing === undefined || busy) return false;
    return items.some((item) => item.id !== editing?.id && (
      isCategory
        ? normalize(item.name ?? "") === normalize(form.name)
        : normalize(item.building ?? "") === normalize(form.building)
          && normalize(item.floor ?? "") === normalize(form.floor)
          && normalize(item.room ?? "") === normalize(form.room)
    ));
  }, [busy, editing, form, isCategory, items]);

  const visibleItems = useMemo(() => {
    const needle = normalize(search);
    return items.filter((item) => (
      (!activeFilter
        || (activeFilter === "active" ? item.isActive === true : item.isActive !== true))
      && (!needle || normalize(item.label).includes(needle)
        || normalize(item.description ?? "").includes(needle))
    ));
  }, [activeFilter, items, search]);

  function beginEdit(item?: CatalogItem) {
    setEditing(item ?? null);
    setForm(item ? {
      name: item.name ?? "",
      building: item.building ?? "",
      floor: item.floor ?? "",
      room: item.room ?? "",
      description: item.description ?? "",
    } : empty);
  }

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (busy) return;
    const primary = isCategory ? form.name.trim() : form.building.trim();
    if (primary.length < (isCategory ? 2 : 1) || duplicate) {
      toast(duplicate ? "An entry with these details already exists." : "Check the required fields.", "error");
      return;
    }
    if (form.name.trim().length > 80 || form.building.trim().length > 80
      || form.floor.trim().length > 40 || form.room.trim().length > 40
      || form.description.trim().length > 300) {
      toast("One or more fields exceed the allowed length.", "error");
      return;
    }
    setBusy(true);
    try {
      await saveCatalogItem(kind, editing ?? {}, form);
      setEditing(undefined);
      toast(`${isCategory ? "Category" : "Location"} saved.`);
    } catch (reason) {
      toast(authErrorMessage(reason), "error");
    } finally {
      setBusy(false);
    }
  }

  async function toggleActive(item: CatalogItem) {
    if (busy) return;
    setBusy(true);
    try {
      await setCatalogActive(kind, item, !item.isActive);
      toast(`${item.label} ${item.isActive ? "deactivated" : "activated"}.`);
    } catch (reason) {
      toast(authErrorMessage(reason), "error");
    } finally {
      setBusy(false);
    }
  }

  const title = isItemCategory ? "Item Categories" : isCategory ? "Categories" : "Locations";
  const catalogNoun = isItemCategory ? "item categories"
    : isCategory ? "complaint categories" : "locations";
  return (
    <>
      <PageHeading
        actions={<Button onClick={() => beginEdit()}><Plus aria-hidden="true" size={18} /> Add {isCategory ? "category" : "location"}</Button>}
        description={`Add, edit, and deactivate ${isItemCategory ? "Lost & Found item categories" : isCategory ? "complaint categories" : "campus locations"}. Records are retained so existing reports keep their labels.`}
        title={title}
      />
      <div className="mb-4 grid max-w-2xl gap-3 sm:grid-cols-[minmax(0,1fr)_12rem]">
        <SearchField
          label={`Search ${title}`}
          onChange={(event) => setSearch(event.target.value)}
          placeholder={`Search ${title.toLowerCase()}`}
          value={search}
        />
        <FilterControl
          label="Status"
          onChange={(event) => setActiveFilter(event.target.value)}
          options={[{ value: "active", label: "Active" }, { value: "inactive", label: "Inactive" }]}
          value={activeFilter}
        />
      </div>
      <section className="overflow-hidden rounded-xl border border-border bg-white">
        {!loading && !error && activeCount === 0 && (
          <div className="border-b border-amber-200 bg-amber-50 px-4 py-3 text-sm text-warning">
            No active {catalogNoun} are available to students for new reports.
          </div>
        )}
        {loading ? <div className="p-5"><LoadingSkeleton rows={4} /></div>
          : error ? <ErrorState description={error} onRetry={() => {
            setLoading(true);
            setError(null);
            setReloadToken((value) => value + 1);
          }} />
            : visibleItems.length === 0 ? <EmptyState description={search || activeFilter ? "No entries match your search and status filter." : `Add the first ${isCategory ? "category" : "location"} to make it available for new records.`} title={`No ${title.toLowerCase()} found`} />
              : (
                <ul className="divide-y divide-border">
                  {visibleItems.map((item) => (
                    <li className="flex flex-wrap items-center justify-between gap-4 p-4 sm:px-5" key={item.id}>
                      <div className="min-w-0">
                        <p className="break-words font-semibold text-navy">{item.label}</p>
                        {item.description && <p className="mt-1 break-words text-sm text-secondary">{item.description}</p>}
                        <span className={`mt-2 inline-flex rounded-full px-2.5 py-1 text-xs font-medium ${item.isActive ? "bg-green-50 text-green-700" : "bg-slate-100 text-secondary"}`}>{item.isActive ? "Active" : "Inactive"}</span>
                      </div>
                      <div className="flex shrink-0 gap-2">
                        <Button aria-label={`Edit ${item.label}`} onClick={() => beginEdit(item)} size="small" variant="secondary"><Pencil size={16} /> Edit</Button>
                        <Button aria-label={`${item.isActive ? "Deactivate" : "Activate"} ${item.label}`} disabled={busy} onClick={() => setToggleTarget(item)} size="small" variant="secondary">
                          {item.isActive ? <ToggleRight size={17} /> : <ToggleLeft size={17} />}{item.isActive ? "Deactivate" : "Activate"}
                        </Button>
                      </div>
                    </li>
                  ))}
                </ul>
              )}
      </section>
      <Dialog
        footer={<><Button disabled={busy} onClick={() => setEditing(undefined)} variant="secondary">Cancel</Button><Button disabled={busy || duplicate} form="catalog-form" type="submit">{busy ? "Saving…" : "Save"}</Button></>}
        onClose={() => setEditing(undefined)}
        open={editing !== undefined}
        title={`${editing?.id ? "Edit" : "Add"} ${isCategory ? "category" : "location"}`}
      >
        <form className="grid gap-4 sm:grid-cols-2" id="catalog-form" onSubmit={(event) => void submit(event)}>
          {isCategory ? (
            <TextField className="sm:col-span-2" label="Category name" maxLength={80} minLength={2} onChange={(event) => setForm((value) => ({ ...value, name: event.target.value }))} required value={form.name} />
          ) : (
            <>
              <TextField className="sm:col-span-2" label="Building" maxLength={80} onChange={(event) => setForm((value) => ({ ...value, building: event.target.value }))} required value={form.building} />
              <TextField label="Floor (optional)" maxLength={40} onChange={(event) => setForm((value) => ({ ...value, floor: event.target.value }))} value={form.floor} />
              <TextField label="Room (optional)" maxLength={40} onChange={(event) => setForm((value) => ({ ...value, room: event.target.value }))} value={form.room} />
            </>
          )}
          <label className="block space-y-2 text-sm font-medium text-navy sm:col-span-2">
            Description (optional)
            <textarea className="min-h-24 w-full rounded-lg border border-border p-3 text-sm font-normal focus:border-primary focus:outline-none focus:ring-2 focus:ring-primary/20" maxLength={300} onChange={(event) => setForm((value) => ({ ...value, description: event.target.value }))} value={form.description} />
          </label>
          {duplicate && <p className="text-sm text-error sm:col-span-2" role="alert">An entry with these details already exists.</p>}
        </form>
      </Dialog>
      <ConfirmationModal
        confirmLabel={toggleTarget?.isActive ? "Deactivate" : "Activate"}
        description={`${toggleTarget?.label ?? "This entry"} will be ${toggleTarget?.isActive ? "hidden from new complaints" : "available for new complaints"}. Existing complaints are unchanged.`}
        onCancel={() => setToggleTarget(null)}
        onConfirm={() => {
          if (toggleTarget) void toggleActive(toggleTarget);
          setToggleTarget(null);
        }}
        open={toggleTarget !== null}
        title={`${toggleTarget?.isActive ? "Deactivate" : "Activate"} ${isCategory ? "category" : "location"}`}
      />
    </>
  );
}

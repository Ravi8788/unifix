import { useCallback, useEffect, useState, type FormEvent } from "react";
import PageHeading from "../components/ui/PageHeading";
import Button from "../components/ui/Button";
import { TextField } from "../components/ui/FormControls";
import { EmptyState } from "../components/ui/StatePanels";
import Dialog from "../components/ui/Dialog";
import { useToast } from "../components/ui/ToastProvider";
import { authErrorMessage } from "../services/authErrors";
import {
  activateStaff,
  createStaffAccount,
  deactivateStaff,
  getStaffProfiles,
  updateStaffProfile,
  type StaffCreationInput,
} from "../services/userService";
import type { User } from "../types/user";
import { useAdminData } from "../hooks/useAdminData";

const emptyForm: StaffCreationInput = {
  name: "",
  email: "",
  phone: "",
  department: "",
  specialization: "",
  temporaryPassword: "",
};

export default function StaffManagementPage() {
  const [form, setForm] = useState(emptyForm);
  const [staff, setStaff] = useState<User[]>([]);
  const [submitting, setSubmitting] = useState(false);
  const [loadingStaff, setLoadingStaff] = useState(true);
  const [deactivatingUid, setDeactivatingUid] = useState<string | null>(null);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [editing, setEditing] = useState<User | null>(null);
  const [editForm, setEditForm] = useState({ name: "", phone: "", department: "", specialization: "" });
  const [savingEdit, setSavingEdit] = useState(false);
  const showToast = useToast();
  const { complaints } = useAdminData();

  const refreshStaff = useCallback(async () => {
    setLoadingStaff(true);
    setLoadError(null);
    try {
      setStaff(await getStaffProfiles());
    } catch (error) {
      setLoadError(authErrorMessage(error));
    } finally {
      setLoadingStaff(false);
    }
  }, []);

  useEffect(() => {
    void refreshStaff();
  }, [refreshStaff]);

  function updateField(field: keyof StaffCreationInput, value: string) {
    setForm((current) => ({ ...current, [field]: value }));
  }

  async function createStaff(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (submitting) return;
    if (
      !form.name.trim() ||
      !form.email.trim() ||
      !form.phone.trim() ||
      !form.department.trim() ||
      !form.specialization.trim()
    ) {
      showToast("Complete all staff details before creating the account.", "error");
      return;
    }
    if (form.temporaryPassword.length < 6) {
      showToast("Choose a temporary password with at least 6 characters.", "error");
      return;
    }
    setSubmitting(true);
    try {
      const result = await createStaffAccount(form);
      setForm(emptyForm);
      showToast(
        result.resetEmailSent
          ? "Staff account created. A password reset email was sent."
          : "Staff account created, but the password reset email could not be sent. Ask the staff member to use Forgot password.",
        result.resetEmailSent ? "success" : "error",
      );
      await refreshStaff();
    } catch (error) {
      showToast(authErrorMessage(error), "error");
    } finally {
      setSubmitting(false);
    }
  }

  async function deactivate(user: User) {
    if (deactivatingUid || !user.isActive || !window.confirm(
      `Deactivate ${user.name}? They will lose UniFix access; their Authentication account will remain.`,
    )) {
      return;
    }
    setDeactivatingUid(user.uid);
    try {
      await deactivateStaff(user.uid);
      setStaff((current) =>
        current.map((item) => (item.uid === user.uid ? { ...item, isActive: false } : item)),
      );
      showToast("Staff deactivated. Their Authentication account was not deleted.");
    } catch (error) {
      showToast(authErrorMessage(error), "error");
    } finally {
      setDeactivatingUid(null);
    }
  }

  function openEdit(user: User) {
    setEditing(user);
    setEditForm({
      name: user.name,
      phone: user.phone ?? "",
      department: user.department ?? "",
      specialization: user.specialization ?? "",
    });
  }

  async function saveEdit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!editing || savingEdit) return;
    if (editForm.name.trim().length < 2 || editForm.name.trim().length > 100
      || editForm.phone.trim().length > 20 || editForm.department.trim().length > 100
      || editForm.specialization.trim().length > 100) {
      showToast("Check the staff profile fields and their lengths.", "error");
      return;
    }
    setSavingEdit(true);
    try {
      await updateStaffProfile(editing.uid, {
        name: editForm.name.trim(),
        phone: editForm.phone.trim(),
        department: editForm.department.trim(),
        specialization: editForm.specialization.trim(),
      });
      setEditing(null);
      showToast("Staff profile updated.");
      await refreshStaff();
    } catch (error) {
      showToast(authErrorMessage(error), "error");
    } finally {
      setSavingEdit(false);
    }
  }

  async function activate(user: User) {
    if (!window.confirm(`Reactivate ${user.name}? They will regain UniFix access.`)) return;
    setDeactivatingUid(user.uid);
    try {
      await activateStaff(user.uid);
      setStaff((current) => current.map((item) => item.uid === user.uid ? { ...item, isActive: true } : item));
      showToast("Staff account activated.");
    } catch (error) {
      showToast(authErrorMessage(error), "error");
    } finally {
      setDeactivatingUid(null);
    }
  }

  return (
    <>
      <PageHeading
        description="Create maintenance staff accounts and manage their UniFix access."
        title="Maintenance Staff"
      />

      <section className="rounded-xl border border-border bg-white p-5 sm:p-6">
        <h2 className="text-base font-semibold text-navy">Add Staff</h2>
        <p className="mt-1 text-sm leading-6 text-secondary">
          The temporary password is used only to create the account. Staff receive a reset email
          to choose their own password.
        </p>
        <form className="mt-5 grid gap-4 sm:grid-cols-2" onSubmit={createStaff}>
          <TextField
            autoComplete="name"
            label="Name"
            maxLength={100}
            name="name"
            onChange={(event) => updateField("name", event.target.value)}
            required
            value={form.name}
          />
          <TextField
            autoComplete="email"
            label="Email"
            maxLength={254}
            name="email"
            onChange={(event) => updateField("email", event.target.value)}
            required
            type="email"
            value={form.email}
          />
          <TextField
            autoComplete="tel"
            label="Mobile"
            maxLength={20}
            name="phone"
            onChange={(event) => updateField("phone", event.target.value)}
            pattern="\\+?[0-9][0-9 ()-]{5,18}[0-9]"
            required
            type="tel"
            value={form.phone}
          />
          <TextField
            label="Department"
            maxLength={100}
            name="department"
            onChange={(event) => updateField("department", event.target.value)}
            required
            value={form.department}
          />
          <TextField
            label="Specialization"
            maxLength={100}
            name="specialization"
            onChange={(event) => updateField("specialization", event.target.value)}
            required
            value={form.specialization}
          />
          <TextField
            autoComplete="new-password"
            label="Temporary password"
            minLength={6}
            name="temporaryPassword"
            onChange={(event) => updateField("temporaryPassword", event.target.value)}
            required
            type="password"
            value={form.temporaryPassword}
          />
          <div className="sm:col-span-2">
            <Button className="w-full sm:w-auto" disabled={submitting} type="submit">
              {submitting ? "Creating account…" : "Create staff account"}
            </Button>
          </div>
        </form>
      </section>

      <section className="mt-8 rounded-xl border border-border bg-white p-5 sm:p-6">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div>
            <h2 className="text-base font-semibold text-navy">Staff accounts</h2>
            <p className="mt-1 text-sm text-secondary">
              Deactivation removes UniFix access but does not delete the Authentication account.
            </p>
          </div>
          <Button
            disabled={loadingStaff}
            onClick={() => void refreshStaff()}
            size="small"
            variant="secondary"
          >
            Refresh
          </Button>
        </div>

        {loadError && (
          <div
            className="mt-4 flex flex-wrap items-center justify-between gap-3 rounded-lg border border-red-200 bg-red-50 p-3 text-sm text-error"
            role="alert"
          >
            <span>{loadError}</span>
            <Button onClick={() => void refreshStaff()} size="small" variant="secondary">
              Try again
            </Button>
          </div>
        )}

        {loadingStaff ? (
          <p aria-live="polite" className="mt-5 text-sm text-secondary">
            Loading staff accounts…
          </p>
        ) : !loadError && staff.length === 0 ? (
          <div className="mt-5">
            <EmptyState
              description="Staff accounts created by an administrator will appear here."
              title="No staff accounts yet"
            />
          </div>
        ) : (
          !loadError && (
            <div className="mt-5 overflow-x-auto">
              <table className="w-full min-w-[42rem] text-left text-sm">
                <thead className="border-b border-border text-xs uppercase tracking-wide text-secondary">
                  <tr>
                    <th className="px-3 py-3 font-semibold">Staff member</th>
                    <th className="px-3 py-3 font-semibold">Department</th>
                    <th className="px-3 py-3 font-semibold">Specialization</th>
                    <th className="px-3 py-3 font-semibold">Status</th>
                    <th className="px-3 py-3 text-right font-semibold">Action</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-border">
                  {staff.map((user) => (
                    <tr key={user.uid}>
                      <td className="px-3 py-4">
                        <p className="font-medium text-navy">{user.name}</p>
                        <p className="mt-1 text-xs text-secondary">{user.email}</p>
                        <p className="mt-1 text-xs text-secondary">{user.phone ?? ""}</p>
                      </td>
                      <td className="px-3 py-4 text-secondary">{user.department ?? "—"}</td>
                      <td className="px-3 py-4 text-secondary">{user.specialization ?? "—"}</td>
                      <td className="px-3 py-4">
                        <span
                          className={`rounded-full px-2.5 py-1 text-xs font-medium ${
                            user.isActive
                              ? "bg-green-50 text-green-700"
                              : "bg-slate-100 text-secondary"
                          }`}
                        >
                          {user.isActive ? "Active" : "Inactive"}
                        </span>
                      </td>
                      <td className="px-3 py-4 text-right">
                        <div className="flex flex-wrap justify-end gap-2">
                          <Button onClick={() => openEdit(user)} size="small" variant="secondary">Details / Edit</Button>
                          {user.isActive ? (
                          <Button
                            disabled={deactivatingUid !== null}
                            onClick={() => void deactivate(user)}
                            size="small"
                            variant="danger"
                          >
                            {deactivatingUid === user.uid ? "Deactivating…" : "Deactivate"}
                          </Button>
                          ) : (
                            <Button disabled={deactivatingUid !== null} onClick={() => void activate(user)} size="small" variant="secondary">
                              {deactivatingUid === user.uid ? "Updating…" : "Activate"}
                            </Button>
                          )}
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )
        )}
      </section>
      <Dialog
        footer={<><Button disabled={savingEdit} onClick={() => setEditing(null)} variant="secondary">Cancel</Button><Button disabled={savingEdit} form="staff-edit-form" type="submit">{savingEdit ? "Saving…" : "Save profile"}</Button></>}
        onClose={() => setEditing(null)}
        open={editing !== null}
        title="Staff details and workload"
      >
        {editing && (
          <div className="space-y-5">
            <div className="grid gap-3 rounded-lg bg-slate-50 p-4 text-sm sm:grid-cols-2">
              <p><span className="text-secondary">Status:</span> {editing.isActive ? "Active" : "Inactive"}</p>
              <p><span className="text-secondary">Open workload:</span> {complaints.filter((item) => item.assignedStaffId === editing.uid && ["assigned", "in_progress"].includes(item.status)).length}</p>
              <p><span className="text-secondary">Completed:</span> {complaints.filter((item) => item.assignedStaffId === editing.uid && ["resolved", "closed"].includes(item.status)).length}</p>
            </div>
            <form className="grid gap-4 sm:grid-cols-2" id="staff-edit-form" onSubmit={(event) => void saveEdit(event)}>
              <TextField autoComplete="name" label="Name" maxLength={100} minLength={2} onChange={(event) => setEditForm((current) => ({ ...current, name: event.target.value }))} required value={editForm.name} />
              <TextField autoComplete="tel" label="Phone" maxLength={20} onChange={(event) => setEditForm((current) => ({ ...current, phone: event.target.value }))} value={editForm.phone} />
              <TextField label="Department" maxLength={100} onChange={(event) => setEditForm((current) => ({ ...current, department: event.target.value }))} value={editForm.department} />
              <TextField label="Specialization" maxLength={100} onChange={(event) => setEditForm((current) => ({ ...current, specialization: event.target.value }))} value={editForm.specialization} />
            </form>
          </div>
        )}
      </Dialog>
    </>
  );
}

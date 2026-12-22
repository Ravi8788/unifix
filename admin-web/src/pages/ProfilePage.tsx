import { useState, type FormEvent } from "react";
import { push, ref, serverTimestamp, update } from "@firebase/database";
import Button from "../components/ui/Button";
import PageHeading from "../components/ui/PageHeading";
import { TextField } from "../components/ui/FormControls";
import { useAuth } from "../context/AuthContext";
import { database } from "../config/firebase";
import { authErrorMessage } from "../services/authErrors";
import { ensureActiveAdmin } from "../services/adminAuthorization";
import { useToast } from "../components/ui/ToastProvider";

export default function ProfilePage() {
  const { profile, retryProfile } = useAuth();
  const toast = useToast();
  const [name, setName] = useState(profile?.name ?? "");
  const [phone, setPhone] = useState(profile?.phone ?? "");
  const [department, setDepartment] = useState(profile?.department ?? "");
  const [saving, setSaving] = useState(false);

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!profile || saving) return;
    if (name.trim().length < 2 || name.trim().length > 100 || phone.trim().length > 20 || department.trim().length > 100) {
      toast("Check the name, phone, and department fields.", "error");
      return;
    }
    setSaving(true);
    try {
      await ensureActiveAdmin();
      const auditId = push(ref(database, "auditLogs")).key;
      if (!auditId) throw new Error("database/unavailable");
      await update(ref(database), {
        [`users/${profile.uid}/name`]: name.trim(),
        [`users/${profile.uid}/phone`]: phone.trim(),
        [`users/${profile.uid}/department`]: department.trim(),
        [`users/${profile.uid}/updatedAt`]: serverTimestamp(),
        [`auditLogs/${auditId}`]: {
          logId: auditId,
          actorId: profile.uid,
          actorRole: "admin",
          action: "admin_profile_updated",
          entityType: "user",
          entityId: profile.uid,
          summary: "Administrator updated their profile.",
          createdAt: serverTimestamp(),
        },
      });
      await retryProfile();
      toast("Profile saved.");
    } catch (reason) {
      toast(authErrorMessage(reason), "error");
    } finally {
      setSaving(false);
    }
  }

  return (
    <>
      <PageHeading description="Update the profile details permitted for your administrator account." title="Profile" />
      <section className="max-w-2xl rounded-xl border border-border bg-white p-5 sm:p-6">
        <form className="grid gap-4 sm:grid-cols-2" onSubmit={(event) => void submit(event)}>
          <TextField autoComplete="name" label="Name" maxLength={100} minLength={2} onChange={(event) => setName(event.target.value)} required value={name} />
          <TextField autoComplete="email" label="Email" readOnly value={profile?.email ?? ""} />
          <TextField autoComplete="tel" label="Phone" maxLength={20} onChange={(event) => setPhone(event.target.value)} value={phone} />
          <TextField label="Department" maxLength={100} onChange={(event) => setDepartment(event.target.value)} value={department} />
          <div className="sm:col-span-2"><Button disabled={saving} type="submit">{saving ? "Saving…" : "Save profile"}</Button></div>
        </form>
      </section>
    </>
  );
}

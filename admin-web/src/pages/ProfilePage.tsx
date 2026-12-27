import { Camera, UserRound } from "lucide-react";
import { useEffect, useState, type ChangeEvent, type FormEvent } from "react";
import { push, ref, serverTimestamp, update } from "@firebase/database";
import Button from "../components/ui/Button";
import PageHeading from "../components/ui/PageHeading";
import { TextField } from "../components/ui/FormControls";
import { useAuth } from "../context/AuthContext";
import { database } from "../config/firebase";
import { authErrorMessage } from "../services/authErrors";
import { ensureActiveAdmin } from "../services/adminAuthorization";
import { loadProfilePhoto, saveProfilePhoto } from "../services/profilePhotoService";
import { compressProfilePhoto, ProfilePhotoError } from "../services/profilePhotoImage";
import { useToast } from "../components/ui/ToastProvider";

export default function ProfilePage() {
  const { profile, retryProfile } = useAuth();
  const toast = useToast();
  const [name, setName] = useState(profile?.name ?? "");
  const [phone, setPhone] = useState(profile?.phone ?? "");
  const [department, setDepartment] = useState(profile?.department ?? "");
  const [saving, setSaving] = useState(false);
  const [photoData, setPhotoData] = useState<string | null>(null);
  const [photoLoading, setPhotoLoading] = useState(true);
  const [photoSaving, setPhotoSaving] = useState(false);
  const [photoError, setPhotoError] = useState<string | null>(null);

  useEffect(() => {
    const uid = profile?.uid;
    let active = true;
    if (!uid) {
      setPhotoData(null);
      setPhotoLoading(false);
      return () => {
        active = false;
      };
    }
    setPhotoData(null);
    setPhotoError(null);
    setPhotoLoading(true);
    void loadProfilePhoto(uid)
      .then((data) => {
        if (active) setPhotoData(data);
      })
      .catch((error: unknown) => {
        if (active) {
          setPhotoError(error instanceof ProfilePhotoError
            ? error.message : authErrorMessage(error));
        }
      })
      .finally(() => {
        if (active) setPhotoLoading(false);
      });
    return () => {
      active = false;
    };
  }, [profile?.uid]);

  async function chooseProfilePhoto(event: ChangeEvent<HTMLInputElement>) {
    const file = event.currentTarget.files?.[0];
    event.currentTarget.value = "";
    if (!file || !profile || photoSaving) return;

    setPhotoSaving(true);
    setPhotoError(null);
    try {
      const data = await compressProfilePhoto(file);
      await saveProfilePhoto(profile.uid, data);
      setPhotoData(data);
      toast("Profile photo saved.");
    } catch (error) {
      const message = error instanceof ProfilePhotoError
        ? error.message : authErrorMessage(error);
      setPhotoError(message);
      toast(message, "error");
    } finally {
      setPhotoSaving(false);
    }
  }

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
      <section
        aria-labelledby="profile-photo-heading"
        className="mb-5 flex max-w-2xl flex-col gap-5 rounded-xl border border-border bg-white p-5 sm:flex-row sm:items-center sm:p-6"
      >
        <div className="flex size-24 shrink-0 items-center justify-center overflow-hidden rounded-full border-4 border-white bg-blue-100 text-primary shadow-sm">
          {photoLoading ? (
            <span className="auth-spinner" aria-label="Loading profile photo" role="status" />
          ) : photoData ? (
            <img
              alt={`${profile?.name ?? "Administrator"} profile`}
              className="size-full object-cover"
              src={`data:image/jpeg;base64,${photoData}`}
            />
          ) : profile?.name ? (
            <span aria-label="No profile photo" className="text-2xl font-bold">
              {profile.name.trim().split(/\s+/).slice(0, 2).map((part) => part[0]).join("").toUpperCase()}
            </span>
          ) : (
            <UserRound aria-hidden="true" size={36} />
          )}
        </div>
        <div className="min-w-0 flex-1">
          <h2 className="flex items-center gap-2 text-base font-semibold text-navy" id="profile-photo-heading">
            <Camera aria-hidden="true" size={18} />
            Profile photo
          </h2>
          <p className="mt-1 text-sm leading-5 text-secondary">
            Add or change your photo. It is private to your account.
          </p>
          <label className="mt-3 block text-sm font-medium text-navy" htmlFor="admin-profile-photo">
            Choose an image
          </label>
          <input
            accept="image/*"
            aria-describedby="admin-profile-photo-help"
            className="mt-2 block w-full min-w-0 text-sm text-secondary file:mr-3 file:min-h-10 file:cursor-pointer file:rounded-lg file:border-0 file:bg-primary file:px-4 file:font-semibold file:text-white file:transition-colors hover:file:bg-primary-dark focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary disabled:cursor-not-allowed disabled:opacity-60"
            disabled={photoLoading || photoSaving}
            id="admin-profile-photo"
            onChange={(event) => void chooseProfilePhoto(event)}
            type="file"
          />
          <p className="mt-2 text-xs leading-5 text-secondary" id="admin-profile-photo-help">
            Images are resized to at most 512 × 512 pixels and compressed to 200 KB.
          </p>
          {photoSaving && (
            <p className="mt-2 text-sm text-secondary" role="status">Saving profile photo…</p>
          )}
          {photoError && (
            <p className="mt-2 text-sm text-error" role="alert">{photoError}</p>
          )}
        </div>
      </section>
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

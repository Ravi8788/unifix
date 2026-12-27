import { get, ref, serverTimestamp, set } from "@firebase/database";
import { auth, database } from "../config/firebase";
import { ensureActiveAdmin } from "./adminAuthorization";
import { ProfilePhotoError } from "./profilePhotoImage";
const MAX_PROFILE_PHOTO_BASE64_LENGTH = 280_000;


function isProfilePhotoData(value: unknown): value is string {
  return typeof value === "string"
    && value.length > 0
    && value.length <= MAX_PROFILE_PHOTO_BASE64_LENGTH
    && /^[A-Za-z0-9+/]+={0,2}$/.test(value);
}

export async function loadProfilePhoto(uid: string): Promise<string | null> {
  const snapshot = await get(ref(database, `profileImages/${uid}`));
  if (!snapshot.exists()) return null;
  const value: unknown = snapshot.val();
  if (typeof value !== "object" || value === null || Array.isArray(value)
    || !("ownerId" in value) || value.ownerId !== uid
    || !("data" in value) || !isProfilePhotoData(value.data)) {
    throw new ProfilePhotoError(`The profile photo at profileImages/${uid} is invalid.`);
  }
  return value.data;
}

export async function saveProfilePhoto(uid: string, data: string): Promise<void> {
  if (!isProfilePhotoData(data)) {
    throw new ProfilePhotoError("The selected image is invalid. Choose it again.");
  }
  const activeAdminUid = await ensureActiveAdmin();
  if (activeAdminUid !== uid || auth.currentUser?.uid !== uid) {
    throw new ProfilePhotoError("Your administrator session changed. Sign in again.");
  }
  await set(ref(database, `profileImages/${uid}`), {
    ownerId: uid,
    data,
    updatedAt: serverTimestamp(),
  });
}

import {
  onValue,
  push,
  ref,
  serverTimestamp,
  update,
  type Unsubscribe,
} from "@firebase/database";
import { auth, database } from "../config/firebase";
import type { CatalogRecord } from "./complaintService";
import { ensureActiveAdmin } from "./adminAuthorization";

export type CatalogKind = "categories" | "itemCategories" | "locations";

export type CatalogItem = CatalogRecord & {
  id: string;
  label: string;
};

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === "object" && value !== null && !Array.isArray(value);
}

function catalogType(kind: CatalogKind): "category" | "itemCategory" | "location" {
  if (kind === "itemCategories") return "itemCategory";
  return kind === "categories" ? "category" : "location";
}

export function observeCatalog(
  kind: CatalogKind,
  onChange: (items: CatalogItem[]) => void,
  onError: (error: Error) => void,
): Unsubscribe {
  return onValue(ref(database, kind), (snapshot) => {
    const items: CatalogItem[] = [];
    snapshot.forEach((child) => {
      const value = child.val() as CatalogRecord | null;
      if (!value) return;
      const id = (kind === "locations" ? value.locationId : value.categoryId) ?? child.key;
      if (typeof id !== "string") return;
      const label = kind !== "locations"
        ? value.name ?? "Unnamed category"
        : [value.building, value.floor, value.room].filter(Boolean).join(", ");
      items.push({ ...value, id, label });
    });
    onChange(items.sort((left, right) => left.label.localeCompare(right.label)));
  }, onError);
}

export async function saveCatalogItem(
  kind: CatalogKind,
  item: Partial<CatalogItem>,
  values: Pick<CatalogRecord, "name" | "building" | "floor" | "room" | "description">,
): Promise<void> {
  await ensureActiveAdmin();
  const user = auth.currentUser;
  if (!user) throw new Error("database/permission-denied");
  const collection = ref(database, kind);
  const id = item.id ?? push(collection).key;
  if (!id) throw new Error("database/unavailable");
  const creating = !item.id;
  const path = `${kind}/${id}`;
  const timestamp = serverTimestamp();
  const entityType = catalogType(kind);
  const data = kind !== "locations"
    ? {
        categoryId: id,
        name: values.name?.trim() ?? "",
        description: values.description?.trim() ?? "",
        isActive: creating ? true : item.isActive === true,
        createdAt: creating ? timestamp : item.createdAt ?? timestamp,
        updatedAt: timestamp,
      }
    : {
        locationId: id,
        building: values.building?.trim() ?? "",
        floor: values.floor?.trim() ?? "",
        room: values.room?.trim() ?? "",
        description: values.description?.trim() ?? "",
        isActive: creating ? true : item.isActive === true,
        createdAt: creating ? timestamp : item.createdAt ?? timestamp,
        updatedAt: timestamp,
      };
  const updates: Record<string, unknown> = { [path]: data };
  const auditId = push(ref(database, "auditLogs")).key;
  if (!auditId) throw new Error("database/unavailable");
  updates[`auditLogs/${auditId}`] = {
    logId: auditId,
    actorId: user.uid,
    actorRole: "admin",
    action: `${entityType}_${creating ? "created" : "updated"}`,
    entityType,
    entityId: id,
    summary: `${creating ? "Created" : "Updated"} ${entityType}: ${
      values.name?.trim() ?? values.building?.trim() ?? id
    }`,
    createdAt: timestamp,
  };
  await update(ref(database), updates);
}

export async function setCatalogActive(
  kind: CatalogKind,
  item: CatalogItem,
  isActive: boolean,
): Promise<void> {
  await ensureActiveAdmin();
  const user = auth.currentUser;
  if (!user) throw new Error("database/permission-denied");
  const auditId = push(ref(database, "auditLogs")).key;
  if (!auditId) throw new Error("database/unavailable");
  const type = catalogType(kind);
  const updates: Record<string, unknown> = {
    [`${kind}/${item.id}/isActive`]: isActive,
    [`${kind}/${item.id}/updatedAt`]: serverTimestamp(),
    [`auditLogs/${auditId}`]: {
      logId: auditId,
      actorId: user.uid,
      actorRole: "admin",
      action: `${type}_${isActive ? "activated" : "deactivated"}`,
      entityType: type,
      entityId: item.id,
      summary: `${isActive ? "Activated" : "Deactivated"} ${type}: ${item.label}`,
      createdAt: serverTimestamp(),
    },
  };
  await update(ref(database), updates);
}

export type AppSettings = {
  referencePrefix: string;
  lostFoundMatchThreshold: number;
  campusName: string;
  campusAddress: string;
  officeHours: string;
};

export function observeSettings(
  onChange: (settings: Partial<AppSettings>) => void,
  onError: (error: Error) => void,
): Unsubscribe {
  return onValue(ref(database, "settings/appConfig"), (snapshot) => {
    const value: unknown = snapshot.val();
    if (value === null) {
      onChange({});
      return;
    }
    if (!isRecord(value)) {
      onError(new Error("Invalid settings/appConfig record."));
      return;
    }
    const record = value;
    if ((record.referencePrefix !== undefined && typeof record.referencePrefix !== "string")
      || (record.lostFoundMatchThreshold !== undefined
        && typeof record.lostFoundMatchThreshold !== "number")
      || (record.campusName !== undefined && typeof record.campusName !== "string")
      || (record.campusAddress !== undefined && typeof record.campusAddress !== "string")
      || (record.officeHours !== undefined && typeof record.officeHours !== "string")) {
      onError(new Error("Invalid field types at settings/appConfig."));
      return;
    }
    onChange({
      ...(typeof record.referencePrefix === "string"
        ? { referencePrefix: record.referencePrefix } : {}),
      ...(typeof record.lostFoundMatchThreshold === "number"
        ? { lostFoundMatchThreshold: record.lostFoundMatchThreshold } : {}),
      ...(typeof record.campusName === "string" ? { campusName: record.campusName } : {}),
      ...(typeof record.campusAddress === "string"
        ? { campusAddress: record.campusAddress } : {}),
      ...(typeof record.officeHours === "string" ? { officeHours: record.officeHours } : {}),
    });
  }, onError);
}

export async function saveSettings(
  settings: AppSettings,
): Promise<void> {
  await ensureActiveAdmin();
  const user = auth.currentUser;
  if (!user) throw new Error("database/permission-denied");
  const referencePrefix = settings.referencePrefix.trim();
  const lostFoundMatchThreshold = settings.lostFoundMatchThreshold;
  const campusName = settings.campusName.trim();
  const campusAddress = settings.campusAddress.trim();
  const officeHours = settings.officeHours.trim();
  if (!/^[A-Z]{2,5}$/.test(referencePrefix)
    || !Number.isInteger(lostFoundMatchThreshold)
    || lostFoundMatchThreshold < 10 || lostFoundMatchThreshold > 100
    || campusName.length > 120 || campusAddress.length > 300 || officeHours.length > 120) {
    throw new Error("Check application settings and their allowed lengths.");
  }
  const auditId = push(ref(database, "auditLogs")).key;
  if (!auditId) throw new Error("database/unavailable");
  const timestamp = serverTimestamp();
  await update(ref(database), {
    "settings/appConfig/referencePrefix": referencePrefix,
    "settings/appConfig/lostFoundMatchThreshold": lostFoundMatchThreshold,
    "settings/appConfig/campusName": campusName,
    "settings/appConfig/campusAddress": campusAddress,
    "settings/appConfig/officeHours": officeHours,
    "settings/appConfig/updatedBy": user.uid,
    "settings/appConfig/updatedAt": timestamp,
    [`auditLogs/${auditId}`]: {
      logId: auditId,
      actorId: user.uid,
      actorRole: "admin",
      action: "settings_updated",
      entityType: "settings",
      entityId: "appConfig",
      summary: "Updated application settings.",
      createdAt: timestamp,
    },
  });
}

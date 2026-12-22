import { equalTo, onValue, orderByChild, query, ref } from "@firebase/database";
import { useEffect, useState } from "react";
import { database } from "../config/firebase";
import { authErrorMessage } from "../services/authErrors";
import { observeComplaints } from "../services/complaintService";
import type { Complaint } from "../types/complaint";
import type { User } from "../types/user";
import type { CatalogItem } from "../services/catalogService";

type Source = "complaints" | "categories" | "locations" | "staff";
type SourceStatus = Record<Source, { ready: boolean; error: string | null }>;

type AdminData = {
  complaints: Complaint[];
  categories: CatalogItem[];
  locations: CatalogItem[];
  staff: User[];
  loading: boolean;
  error: string | null;
  retry: () => void;
};

const EMPTY_STATUS: SourceStatus = {
  complaints: { ready: false, error: null },
  categories: { ready: false, error: null },
  locations: { ready: false, error: null },
  staff: { ready: false, error: null },
};

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === "object" && value !== null && !Array.isArray(value);
}

function catalogItems(value: unknown, kind: "categories" | "locations"): CatalogItem[] {
  if (!value || typeof value !== "object") return [];
  return Object.entries(value as Record<string, unknown>)
    .flatMap(([key, rawRecord]) => {
      if (!isRecord(rawRecord)) {
        throw new Error(`Invalid ${kind} record at ${kind}/${key}.`);
      }
      const record = rawRecord;
      const idValue = (kind === "categories" ? record.categoryId : record.locationId) ?? key;
      if (typeof idValue !== "string") return [];
      const label = kind === "categories"
        ? typeof record.name === "string" ? record.name : "Unnamed category"
        : [record.building, record.floor, record.room]
          .filter((part): part is string => typeof part === "string" && part.length > 0)
          .join(", ");
      return [{ ...record, id: idValue, label } as CatalogItem];
    })
    .sort((left, right) => left.label.localeCompare(right.label));
}

export function useAdminData(): AdminData {
  const [complaints, setComplaints] = useState<Complaint[]>([]);
  const [categories, setCategories] = useState<CatalogItem[]>([]);
  const [locations, setLocations] = useState<CatalogItem[]>([]);
  const [staff, setStaff] = useState<User[]>([]);
  const [sources, setSources] = useState(EMPTY_STATUS);
  const [retryKey, setRetryKey] = useState(0);

  useEffect(() => {
    let active = true;
    setComplaints([]);
    setCategories([]);
    setLocations([]);
    setStaff([]);
    setSources(EMPTY_STATUS);
    const complete = (source: Source) => {
      if (active) {
        setSources((current) => ({
          ...current,
          [source]: { ready: true, error: null },
        }));
      }
    };
    const fail = (source: Source, reason: Error) => {
      if (active) {
        setSources((current) => ({
          ...current,
          [source]: { ready: true, error: authErrorMessage(reason) },
        }));
      }
    };
    const stopComplaints = observeComplaints((records) => {
      if (!active) return;
      setComplaints(records);
      complete("complaints");
    }, (reason) => fail("complaints", reason));
    const stopCategories = onValue(ref(database, "categories"), (snapshot) => {
      if (!active) return;
      try {
        setCategories(catalogItems(snapshot.val(), "categories"));
        complete("categories");
      } catch (reason) {
        fail("categories", reason instanceof Error ? reason : new Error("Invalid category data."));
      }
    }, (reason) => fail("categories", reason));
    const stopLocations = onValue(ref(database, "locations"), (snapshot) => {
      if (!active) return;
      try {
        setLocations(catalogItems(snapshot.val(), "locations"));
        complete("locations");
      } catch (reason) {
        fail("locations", reason instanceof Error ? reason : new Error("Invalid location data."));
      }
    }, (reason) => fail("locations", reason));
    const stopStaff = onValue(
      query(ref(database, "users"), orderByChild("role"), equalTo("staff")),
      (snapshot) => {
        if (!active) return;
        const users: User[] = [];
        snapshot.forEach((child) => {
          const user = child.val() as User | null;
          if (user?.uid) users.push(user);
        });
        setStaff(users);
        complete("staff");
      },
      (reason) => fail("staff", reason),
    );
    return () => {
      active = false;
      stopComplaints();
      stopCategories();
      stopLocations();
      stopStaff();
    };
  }, [retryKey]);

  const loading = Object.values(sources).some((source) => !source.ready);
  const error = Object.values(sources).map((source) => source.error).find(Boolean) ?? null;
  return {
    complaints,
    categories,
    locations,
    staff,
    loading,
    error,
    retry: () => setRetryKey((value) => value + 1),
  };
}

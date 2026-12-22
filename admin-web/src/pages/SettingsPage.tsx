import { useEffect, useState, type FormEvent } from "react";
import Button from "../components/ui/Button";
import PageHeading from "../components/ui/PageHeading";
import { TextField } from "../components/ui/FormControls";
import { ErrorState, LoadingSkeleton } from "../components/ui/StatePanels";
import { useToast } from "../components/ui/ToastProvider";
import { authErrorMessage } from "../services/authErrors";
import { observeSettings, saveSettings } from "../services/catalogService";

export default function SettingsPage() {
  const toast = useToast();
  const [prefix, setPrefix] = useState("UF");
  const [threshold, setThreshold] = useState("50");
  const [campusName, setCampusName] = useState("");
  const [campusAddress, setCampusAddress] = useState("");
  const [officeHours, setOfficeHours] = useState("");
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [retryKey, setRetryKey] = useState(0);

  useEffect(() => {
    setLoading(true);
    setError(null);
    return observeSettings((settings) => {
      if (typeof settings.referencePrefix === "string") setPrefix(settings.referencePrefix);
      if (typeof settings.lostFoundMatchThreshold === "number") {
        setThreshold(String(settings.lostFoundMatchThreshold));
      }
      if (typeof settings.campusName === "string") setCampusName(settings.campusName);
      if (typeof settings.campusAddress === "string") setCampusAddress(settings.campusAddress);
      if (typeof settings.officeHours === "string") setOfficeHours(settings.officeHours);
      setLoading(false);
    }, (reason) => {
      setError(authErrorMessage(reason));
      setLoading(false);
    });
  }, [retryKey]);

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (saving) return;
    const parsedThreshold = Number(threshold);
    if (!/^[A-Z]{2,5}$/.test(prefix)
      || !Number.isInteger(parsedThreshold) || parsedThreshold < 10 || parsedThreshold > 100
      || campusName.trim().length > 120 || campusAddress.trim().length > 300
      || officeHours.trim().length > 120) {
      toast("Check the prefix, whole-number threshold (10–100), and campus field lengths.", "error");
      return;
    }
    setSaving(true);
    try {
      await saveSettings({
        referencePrefix: prefix,
        lostFoundMatchThreshold: parsedThreshold,
        campusName,
        campusAddress,
        officeHours,
      });
      toast("Settings saved.");
      setError(null);
    } catch (reason) {
      toast(authErrorMessage(reason), "error");
    } finally {
      setSaving(false);
    }
  }

  return (
    <>
      <PageHeading description="Configure the supported application settings." title="Settings" />
      {loading ? <LoadingSkeleton rows={4} /> : error ? (
        <>
          <ErrorState description={error} title="Settings unavailable" />
          <Button className="mt-3" onClick={() => setRetryKey((value) => value + 1)} variant="secondary">
            Retry
          </Button>
        </>
      ) : (
        <section className="max-w-2xl rounded-xl border border-border bg-white p-5 sm:p-6">
          <form className="space-y-5" onSubmit={(event) => void submit(event)}>
            <TextField label="Complaint reference prefix" maxLength={5} minLength={2} onChange={(event) => setPrefix(event.target.value.toUpperCase())} pattern="[A-Z]{2,5}" required value={prefix} />
            <TextField label="Lost & Found match threshold (10–100)" max="100" min="10" onChange={(event) => setThreshold(event.target.value)} required type="number" value={threshold} />
            <TextField label="Campus name" maxLength={120} onChange={(event) => setCampusName(event.target.value)} value={campusName} />
            <TextField label="Campus address / information" maxLength={300} onChange={(event) => setCampusAddress(event.target.value)} value={campusAddress} />
            <TextField label="Office hours" maxLength={120} onChange={(event) => setOfficeHours(event.target.value)} value={officeHours} />
            <Button disabled={saving} type="submit">{saving ? "Saving…" : "Save settings"}</Button>
          </form>
        </section>
      )}
    </>
  );
}

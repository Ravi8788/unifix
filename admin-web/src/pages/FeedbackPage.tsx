import { useEffect, useMemo, useState } from "react";
import { onValue, ref } from "@firebase/database";
import { database } from "../config/firebase";
import PageHeading from "../components/ui/PageHeading";
import { EmptyState, ErrorState, LoadingSkeleton } from "../components/ui/StatePanels";
import { authErrorMessage } from "../services/authErrors";
import { observeComplaints } from "../services/complaintService";
import type { Complaint } from "../types/complaint";
import Button from "../components/ui/Button";

type Feedback = {
  complaintId: string;
  studentId: string;
  rating: number;
  comment?: string;
  createdAt: number;
};

export default function FeedbackPage() {
  const [feedback, setFeedback] = useState<Feedback[]>([]);
  const [complaints, setComplaints] = useState<Map<string, Complaint>>(new Map());
  const [ready, setReady] = useState({ feedback: false, complaints: false });
  const [errors, setErrors] = useState<{ feedback: string | null; complaints: string | null }>({
    feedback: null,
    complaints: null,
  });
  const [retryKey, setRetryKey] = useState(0);

  useEffect(() => {
    setReady({ feedback: false, complaints: false });
    setErrors({ feedback: null, complaints: null });
    const stopFeedback = onValue(ref(database, "feedback"), (snapshot) => {
      try {
        const rows: Feedback[] = [];
        snapshot.forEach((child) => {
          const value: unknown = child.val();
          if (typeof value !== "object" || value === null || Array.isArray(value)) {
            throw new Error(`Invalid feedback at feedback/${child.key ?? "unknown"}.`);
          }
          const record = value as Record<string, unknown>;
          if (typeof record.complaintId !== "string" || typeof record.studentId !== "string"
            || typeof record.rating !== "number" || !Number.isInteger(record.rating)
            || record.rating < 1 || record.rating > 5 || typeof record.createdAt !== "number") {
            throw new Error(`Invalid feedback fields at feedback/${child.key ?? "unknown"}.`);
          }
          rows.push({
            complaintId: record.complaintId,
            studentId: record.studentId,
            rating: record.rating,
            ...(typeof record.comment === "string" ? { comment: record.comment } : {}),
            createdAt: record.createdAt,
          });
        });
        setFeedback(rows.sort((left, right) => right.createdAt - left.createdAt));
        setReady((current) => ({ ...current, feedback: true }));
        setErrors((current) => ({ ...current, feedback: null }));
      } catch (reason) {
        setReady((current) => ({ ...current, feedback: true }));
        setErrors((current) => ({
          ...current,
          feedback: reason instanceof Error ? reason.message : "Invalid feedback data.",
        }));
      }
    }, (reason) => {
      setReady((current) => ({ ...current, feedback: true }));
      setErrors((current) => ({ ...current, feedback: authErrorMessage(reason) }));
    });
    const stopComplaints = observeComplaints((records) => {
      setComplaints(new Map(records.map((complaint) => [complaint.complaintId, complaint])));
      setReady((current) => ({ ...current, complaints: true }));
      setErrors((current) => ({ ...current, complaints: null }));
    }, (reason) => {
      setReady((current) => ({ ...current, complaints: true }));
      setErrors((current) => ({ ...current, complaints: authErrorMessage(reason) }));
    });
    return () => {
      stopFeedback();
      stopComplaints();
    };
  }, [retryKey]);

  const loading = !ready.feedback || !ready.complaints;
  const error = errors.feedback ?? errors.complaints;
  const summary = useMemo(() => {
    const distribution = [1, 2, 3, 4, 5].map((rating) =>
      ({ rating, count: feedback.filter((item) => item.rating === rating).length }));
    const average = feedback.length === 0
      ? 0
      : feedback.reduce((total, item) => total + item.rating, 0) / feedback.length;
    return { distribution, average, count: feedback.length };
  }, [feedback]);

  return (
    <>
      <PageHeading description="Read-only student feedback for closed complaints." title="Feedback" />
      {loading ? <LoadingSkeleton rows={4} /> : error ? (
        <>
          <ErrorState description={error} />
          <Button className="mt-3" onClick={() => setRetryKey((value) => value + 1)} variant="secondary">
            Retry
          </Button>
        </>
      ) : (
        <>
          <section className="grid gap-4 sm:grid-cols-3">
            <article className="rounded-xl border border-border bg-white p-5"><p className="text-sm text-secondary">Average rating</p><p className="mt-2 text-3xl font-bold text-navy">{summary.average.toFixed(1)} / 5</p></article>
            <article className="rounded-xl border border-border bg-white p-5"><p className="text-sm text-secondary">Feedback count</p><p className="mt-2 text-3xl font-bold text-navy">{summary.count}</p></article>
            <article className="rounded-xl border border-border bg-white p-5"><p className="text-sm text-secondary">Highest rating</p><p className="mt-2 text-3xl font-bold text-navy">{summary.distribution.sort((left, right) => right.count - left.count)[0]?.rating ?? "—"}</p></article>
          </section>
          <section className="mt-5 rounded-xl border border-border bg-white p-5">
            <h2 className="font-semibold text-navy">Rating distribution</h2>
            <div className="mt-4 space-y-3">
              {summary.distribution.map(({ rating, count }) => (
                <div className="grid grid-cols-[3rem_1fr_2rem] items-center gap-3" key={rating}>
                  <span className="text-sm text-secondary">{rating} star</span>
                  <div className="h-2.5 rounded-full bg-slate-100"><div className="h-full rounded-full bg-primary" style={{ width: `${summary.count === 0 ? 0 : count / summary.count * 100}%` }} /></div>
                  <span className="text-right text-sm font-semibold text-navy">{count}</span>
                </div>
              ))}
            </div>
          </section>
          <section className="mt-5 overflow-hidden rounded-xl border border-border bg-white">
            {feedback.length === 0 ? <EmptyState description="Closed complaints do not have feedback yet." title="No feedback" /> : (
              <ul className="divide-y divide-border">
                {feedback.map((item) => (
                  <li className="p-4 sm:px-5" key={item.complaintId}>
                    <div className="flex flex-wrap items-center justify-between gap-3"><p className="font-semibold text-navy">{item.rating} / 5</p><time className="text-xs text-secondary">{item.createdAt ? new Date(item.createdAt).toLocaleString() : "—"}</time></div>
                    {complaints.get(item.complaintId) && (
                      <p className="mt-2 text-sm font-medium text-navy">
                        {complaints.get(item.complaintId)?.complaintReference}: {complaints.get(item.complaintId)?.title}
                        {" · "}{complaints.get(item.complaintId)?.status.replaceAll("_", " ")}
                      </p>
                    )}
                    {item.comment && <p className="mt-2 break-words text-sm leading-6 text-secondary">{item.comment}</p>}
                  </li>
                ))}
              </ul>
            )}
          </section>
        </>
      )}
    </>
  );
}

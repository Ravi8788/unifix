import { AlertCircle, RefreshCw, ShieldCheck } from "lucide-react";
import { QRCodeSVG } from "qrcode.react";
import { useCallback, useEffect, useRef, useState } from "react";
import Button from "../ui/Button";
import { useAuth } from "../../context/AuthContext";
import { createQrLoginSession, pollQrLoginSession, type QrLoginSession } from "../../services/qrLoginService";

type PanelStatus = "idle" | "starting" | "pending" | "failed" | "signingIn";

function formatCountdown(milliseconds: number): string {
  const seconds = Math.max(0, Math.ceil(milliseconds / 1000));
  return `${String(Math.floor(seconds / 60)).padStart(2, "0")}:${String(seconds % 60).padStart(2, "0")}`;
}

function rejectionMessage(reason: string | undefined): string {
  if (reason === "wrong_code") return "The match code did not match. This QR session was rejected.";
  if (reason === "admin_rejected") return "The administrator rejected this sign-in request.";
  if (reason === "admin_unavailable") return "The approving administrator is no longer active.";
  return "This QR sign-in was rejected.";
}

export default function QrLoginPanel() {
  const { errorMessage: authError, signInWithCustomToken, status: authStatus } = useAuth();
  const [session, setSession] = useState<QrLoginSession | null>(null);
  const [status, setStatus] = useState<PanelStatus>("idle");
  const [message, setMessage] = useState<string | null>(null);
  const [remaining, setRemaining] = useState(0);
  const attempt = useRef(0);

  const startNewQr = useCallback(async () => {
    const currentAttempt = ++attempt.current;
    setSession(null);
    setMessage(null);
    setRemaining(0);
    setStatus("starting");
    try {
      const nextSession = await createQrLoginSession();
      if (currentAttempt !== attempt.current) return;
      setSession(nextSession);
      setRemaining(Math.max(0, nextSession.expiresAt - Date.now()));
      setStatus("pending");
    } catch (error) {
      if (currentAttempt !== attempt.current) return;
      setMessage(error instanceof Error ? error.message : "Could not start QR sign-in.");
      setStatus("failed");
    }
  }, []);

  useEffect(() => () => {
      attempt.current += 1;
  }, []);

  useEffect(() => {
    if (!session) return undefined;
    const updateCountdown = () => {
      setRemaining(Math.max(0, session.expiresAt - Date.now()));
    };
    updateCountdown();
    const timer = window.setInterval(updateCountdown, 250);
    return () => window.clearInterval(timer);
  }, [session]);

  useEffect(() => {
    if (!session || status !== "pending") return undefined;
    const activeSession = session;
    let active = true;
    let timer = 0;
    const schedule = (delay: number) => {
      if (active) timer = window.setTimeout(() => void poll(), delay);
    };
    async function poll() {
      if (!active) return;
      if (Date.now() >= activeSession.expiresAt) {
        setMessage("This QR code expired. Start a new QR sign-in.");
        setStatus("failed");
        return;
      }
      try {
        const result = await pollQrLoginSession(
          activeSession.sessionId,
          activeSession.browserSecret,
        );
        if (!active) return;
        if (result.status === "pending" || result.status === "claiming") {
          schedule(1200);
          return;
        }
        if (result.status === "expired") {
          setMessage("This QR code expired. Start a new QR sign-in.");
          setStatus("failed");
          return;
        }
        if (result.status === "rejected") {
          setMessage(rejectionMessage(result.reason));
          setStatus("failed");
          return;
        }
        if (result.status === "used" && result.customToken) {
          setStatus("signingIn");
          try {
            await signInWithCustomToken(result.customToken);
          } catch (error) {
            if (!active) return;
            setMessage(error instanceof Error
              ? error.message : "Could not complete administrator sign-in.");
            setStatus("failed");
          }
          return;
        }
        setMessage("This QR sign-in was already used. Start a new QR sign-in.");
        setStatus("failed");
      } catch (error) {
        if (!active) return;
        setMessage(error instanceof Error
          ? error.message : "Unable to check this QR sign-in.");
        schedule(3000);
      }
    }
    void poll();
    return () => {
      active = false;
      window.clearTimeout(timer);
    };
  }, [session, signInWithCustomToken, status]);

  useEffect(() => {
    if (status !== "signingIn") return;
    setMessage("Sign-in approved. Verifying administrator access…");
  }, [status]);

  useEffect(() => {
    if (status !== "signingIn" || !["offline", "error"].includes(authStatus)) return;
    setMessage(authError ?? "Could not verify administrator access. Start a new QR sign-in.");
    setStatus("failed");
  }, [authError, authStatus, status]);

  return (
    <section aria-live="polite" className="mt-6 space-y-5">
      {status === "idle" && (
        <div className="flex min-h-56 flex-col items-center justify-center gap-4 rounded-xl border border-slate-200 bg-white p-6 text-center">
          <p className="max-w-xs text-sm leading-6 text-secondary">
            Generate a short-lived QR code, then approve it from the UniFix Android app.
          </p>
          <Button onClick={() => void startNewQr()} type="button">
            Generate QR
          </Button>
        </div>
      )}

      {status === "starting" && (
        <div className="flex min-h-56 flex-col items-center justify-center gap-3 rounded-xl border border-slate-200 bg-white p-6 text-center">
          <span className="auth-spinner" aria-hidden="true" />
          <p className="text-sm text-secondary">Preparing a secure QR session…</p>
        </div>
      )}

      {session && status === "pending" && (
        <div className="flex flex-col items-center rounded-xl border border-slate-200 bg-white p-5 text-center">
          <div className="rounded-lg border border-slate-100 bg-white p-3">
            <QRCodeSVG
              aria-label="Scan this code with the UniFix Android app"
              bgColor="#FFFFFF"
              fgColor="#000000"
              level="M"
              marginSize={4}
              size={280}
              value={session.sessionId}
            />
          </div>
          <p className="mt-4 text-sm font-semibold text-navy">
            Scan with the UniFix Android app
          </p>
          <p className="mt-3 text-xs font-medium uppercase tracking-wide text-secondary">
            Two-digit match code
          </p>
          <p className="mt-1 font-mono text-3xl font-bold tracking-[0.35em] text-primary">
            {session.matchCode}
          </p>
          <p className="mt-3 text-sm text-secondary">
            Expires in <span className="font-semibold tabular-nums text-navy">{formatCountdown(remaining)}</span>
          </p>
          <p className="mt-3 max-w-xs text-xs leading-5 text-secondary">
            The QR contains only a temporary session ID. Confirm the same code on your phone.
          </p>
        </div>
      )}

      {message && (
        <div
          className={`flex gap-2.5 rounded-[10px] border p-3 text-sm ${
            status === "signingIn"
              ? "border-blue-200 bg-blue-50 text-blue-900"
              : status === "failed"
                ? "border-red-200 bg-red-50 text-red-800"
                : "border-amber-200 bg-amber-50 text-amber-900"
          }`}
          role={status === "failed" ? "alert" : "status"}
        >
          {status === "signingIn"
            ? <ShieldCheck aria-hidden="true" className="mt-0.5 shrink-0" size={17} />
            : <AlertCircle aria-hidden="true" className="mt-0.5 shrink-0" size={17} />}
          <p>{message}</p>
        </div>
      )}

      {status === "failed" && (
        <Button
          className="w-full"
          onClick={() => void startNewQr()}
          type="button"
        >
          <RefreshCw aria-hidden="true" className="mr-2" size={16} />
          New QR
        </Button>
      )}

      {status === "signingIn" && (
        <p className="text-center text-xs text-secondary">
          <span className="auth-spinner mr-2 inline-block align-middle" aria-hidden="true" />
          Checking the existing admin authorization…
        </p>
      )}
    </section>
  );
}

import {
  AlertCircle,
  ClipboardList,
  Eye,
  EyeOff,
  LockKeyhole,
  Mail,
  SearchCheck,
  ShieldCheck,
  UserRoundCog,
} from "lucide-react";
import { useState, type FormEvent, type KeyboardEvent } from "react";
import { Link, Navigate, useLocation, useNavigate } from "react-router-dom";
import QrLoginPanel from "../components/auth/QrLoginPanel";
import Button from "../components/ui/Button";
import { QR_LOGIN_ENABLED } from "../constants/featureFlags";
import { useAuth } from "../context/AuthContext";

const features = [
  { icon: ClipboardList, label: "Complaint tracking" },
  { icon: UserRoundCog, label: "Staff assignment" },
  { icon: SearchCheck, label: "Lost & Found" },
];

function Brand({ compact = false }: { compact?: boolean }) {
  const logo = (
    <img
      alt="UniFix - Report, Track, Resolve"
      className={`${compact ? "size-24" : "size-28"} object-contain`}
      src="/unifix-logo.png"
    />
  );
  if (!compact) return logo;
  return (
    <div className="flex flex-col items-center text-center">
      {logo}
      <p className="mt-2 max-w-xs text-xs font-medium leading-5 text-secondary">
        Campus Problem Reporting &amp; Resolution System
      </p>
    </div>
  );
}

function CampusIllustration() {
  return (
    <svg
      aria-hidden="true"
      className="pointer-events-none absolute bottom-16 right-4 h-[280px] w-[min(56%,520px)] text-white/20"
      fill="none"
      viewBox="0 0 520 280"
    >
      <path d="M20 245h480M55 245V115l92-55 92 55v130M239 245V91l100-59 100 59v154" stroke="currentColor" strokeWidth="2" />
      <path d="M38 115h218M221 91h236M83 245v-64h35v64m39 0v-64h35v64m54-90h34v38h-34zm64 0h34v38h-34zm63 0h34v38h-34zm-126 62h35v28h-35zm64 0h35v28h-35zm63 0h35v28h-35z" stroke="currentColor" strokeWidth="2" />
      <path d="m32 115 115-68 115 68M207 91 339 15l132 76M122 40V20h50v20" stroke="currentColor" strokeWidth="2" />
      <circle cx="444" cy="45" r="15" stroke="currentColor" strokeWidth="2" />
      <path d="M444 20v-9m0 68v-9m25-25h9m-68 0h9m42-18 7-7m-48 48 7-7m34 0 7 7m-48-48 7 7" stroke="currentColor" strokeWidth="2" />
      <path d="M0 264c96-28 163 19 263-2 81-17 154-4 257-25" stroke="currentColor" strokeWidth="2" />
    </svg>
  );
}

export default function LoginPage() {
  const { status, errorMessage: authStatusMessage, signIn } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [showPassword, setShowPassword] = useState(false);
  const [capsLockOn, setCapsLockOn] = useState(false);
  const [loading, setLoading] = useState(false);
  const [emailError, setEmailError] = useState<string | null>(null);
  const [passwordError, setPasswordError] = useState<string | null>(null);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);
  const [authMethod, setAuthMethod] = useState<"email" | "qr">("email");

  if (status === "authorized") return <Navigate replace to="/" />;
  if (status === "unauthorized" || status === "missingProfile"
    || status === "inactive" || status === "denied") {
    return <Navigate replace to="/unauthorized" />;
  }

  function updateCapsLock(event: KeyboardEvent<HTMLInputElement>) {
    setCapsLockOn(event.getModifierState("CapsLock"));
  }

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (loading) return;
    const trimmedEmail = email.trim();
    const nextEmailError = !trimmedEmail
      ? "Enter your email address."
      : !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(trimmedEmail)
        ? "Enter a valid email address."
        : null;
    const nextPasswordError = password ? null : "Enter your password.";
    setEmailError(nextEmailError);
    setPasswordError(nextPasswordError);
    if (nextEmailError || nextPasswordError) return;

    setErrorMessage(null);
    setLoading(true);
    try {
      await signIn(trimmedEmail, password);
      const destination = (location.state as { from?: { pathname?: string } } | null)?.from
        ?.pathname;
      navigate(destination && destination !== "/login" ? destination : "/", { replace: true });
    } catch (error) {
      setErrorMessage(
        error instanceof Error ? error.message : "We couldn't sign you in. Please try again.",
      );
    } finally {
      setLoading(false);
    }
  }

  return (
    <main className="auth-page flex min-h-dvh w-full bg-background text-primary-text">
      <aside className="auth-story-panel relative hidden min-h-0 w-[52%] flex-col overflow-hidden px-12 py-9 text-white lg:flex xl:px-16">
        <div className="absolute inset-0 opacity-[0.12]" aria-hidden="true">
          <div className="auth-dot-pattern absolute inset-0" />
        </div>
        <div className="relative z-10">
          <Brand />
        </div>

        <div className="relative z-10 my-auto max-w-xl pb-7 pt-8">
          <p className="mb-4 text-xs font-semibold uppercase tracking-[0.22em] text-blue-100/80">
            Campus operations, connected
          </p>
          <h1 className="whitespace-nowrap text-3xl font-bold leading-[1.08] tracking-tight sm:text-4xl xl:text-5xl">
            Report. Track. <span className="text-orange">Resolve.</span>
          </h1>
          <p className="mt-5 max-w-lg text-base leading-7 text-blue-50/85">
            Manage campus complaints and Lost &amp; Found from one place.
          </p>

          <ul className="mt-8 space-y-4">
            {features.map(({ icon: Icon, label }) => (
              <li className="flex items-center gap-3 text-sm font-medium text-white/90" key={label}>
                <span className="flex size-9 items-center justify-center rounded-lg bg-white/10 ring-1 ring-white/10">
                  <Icon aria-hidden="true" size={18} strokeWidth={1.8} />
                </span>
                {label}
              </li>
            ))}
          </ul>
        </div>

        <CampusIllustration />
        <footer className="relative z-10 mt-auto border-t border-white/15 pt-5 text-xs font-medium tracking-wide text-blue-100/75">
          Campus Problem Reporting &amp; Resolution System
        </footer>
      </aside>

      <section className="auth-form-panel flex min-h-dvh w-full flex-col bg-background px-5 py-7 sm:px-8 lg:min-h-0 lg:w-[48%] lg:items-center lg:justify-center lg:px-8 xl:px-10 lg:py-8">
        <header className="mb-8 lg:hidden">
          <Brand compact />
        </header>
        <div className="auth-form-content mx-auto w-full max-w-[420px] animate-auth-fade">
          <div className="mb-7 flex size-12 items-center justify-center rounded-xl bg-blue-100 text-primary">
            <ShieldCheck aria-hidden="true" size={25} strokeWidth={1.9} />
          </div>
          <h2 className="auth-title text-3xl font-bold tracking-tight text-navy">
            Welcome back
          </h2>
          <p className="auth-subtitle mt-2 text-sm leading-6 text-secondary">
            Sign in to the admin portal
          </p>

          {QR_LOGIN_ENABLED && (
            <div
              aria-label="Admin sign-in method"
              className="mt-6 grid grid-cols-2 gap-1 rounded-xl bg-slate-100 p-1"
              role="tablist"
            >
              {(["email", "qr"] as const).map((method) => (
                <button
                  aria-selected={authMethod === method}
                  className={`min-h-10 rounded-lg px-3 text-sm font-semibold transition focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary ${
                    authMethod === method
                      ? "bg-white text-navy shadow-sm"
                      : "text-secondary hover:text-navy"
                  }`}
                  id={`login-method-${method}`}
                  key={method}
                  onClick={() => {
                    setAuthMethod(method);
                    setErrorMessage(null);
                  }}
                  role="tab"
                  type="button"
                >
                  {method === "email" ? "Email" : "QR code"}
                </button>
              ))}
            </div>
          )}

          {!QR_LOGIN_ENABLED || authMethod === "email" ? (
            <div aria-labelledby="login-method-email" role="tabpanel">
          <form className="mt-7 space-y-5" noValidate onSubmit={submit}>
            <div>
              <label className="auth-label mb-2 block text-sm font-semibold text-navy" htmlFor="admin-email">
                Email address
              </label>
              <div className="auth-input-wrap flex h-[46px] items-center gap-3 rounded-control border border-slate-300 bg-white px-3 transition focus-within:border-primary focus-within:ring-[3px] focus-within:ring-blue-500/20">
                <Mail aria-hidden="true" className="shrink-0 text-slate-400" size={18} />
                <input
                  aria-describedby={emailError ? "admin-email-error" : undefined}
                  aria-invalid={Boolean(emailError)}
                  autoComplete="email"
                  className="auth-input min-w-0 flex-1 border-0 bg-transparent text-sm text-slate-900 outline-none placeholder:text-slate-400"
                  id="admin-email"
                  name="email"
                  onChange={(event) => {
                    setEmail(event.target.value);
                    if (emailError) setEmailError(null);
                    if (errorMessage) setErrorMessage(null);
                  }}
                  placeholder="you@campus.edu"
                  required
                  type="email"
                  value={email}
                />
              </div>
              {emailError && (
                <p className="mt-1.5 text-xs font-medium text-red-600" id="admin-email-error">
                  {emailError}
                </p>
              )}
            </div>

            <div>
              <label className="auth-label mb-2 block text-sm font-semibold text-navy" htmlFor="admin-password">
                Password
              </label>
              <div className="auth-input-wrap flex h-[46px] items-center gap-3 rounded-control border border-slate-300 bg-white px-3 transition focus-within:border-primary focus-within:ring-[3px] focus-within:ring-blue-500/20">
                <LockKeyhole aria-hidden="true" className="shrink-0 text-slate-400" size={18} />
                <input
                  aria-describedby={[
                    passwordError ? "admin-password-error" : null,
                    capsLockOn ? "caps-lock-warning" : null,
                  ].filter(Boolean).join(" ") || undefined}
                  aria-invalid={Boolean(passwordError)}
                  autoComplete="current-password"
                  className="auth-input min-w-0 flex-1 border-0 bg-transparent text-sm text-slate-900 outline-none placeholder:text-slate-400"
                  id="admin-password"
                  name="password"
                  onChange={(event) => {
                    setPassword(event.target.value);
                    if (passwordError) setPasswordError(null);
                    if (errorMessage) setErrorMessage(null);
                  }}
                  onKeyDown={updateCapsLock}
                  onKeyUp={updateCapsLock}
                  placeholder="Enter your password"
                  required
                  type={showPassword ? "text" : "password"}
                  value={password}
                />
                <button
                  aria-label={showPassword ? "Hide password" : "Show password"}
                  aria-pressed={showPassword}
                  className="auth-icon-button flex size-8 shrink-0 items-center justify-center rounded-md text-slate-500 transition hover:bg-slate-100 hover:text-slate-800 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary"
                  onClick={() => setShowPassword((visible) => !visible)}
                  type="button"
                >
                  {showPassword
                    ? <EyeOff aria-hidden="true" size={18} />
                    : <Eye aria-hidden="true" size={18} />}
                </button>
              </div>
              {passwordError && (
                <p className="mt-1.5 text-xs font-medium text-red-600" id="admin-password-error">
                  {passwordError}
                </p>
              )}
              {capsLockOn && (
                <p className="mt-1.5 text-xs font-medium text-amber-700" id="caps-lock-warning" role="status">
                  Caps Lock is on.
                </p>
              )}
              <div className="mt-2 flex justify-end">
                <Link
                  className="auth-link inline-flex min-h-8 items-center text-sm font-semibold text-primary hover:underline focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary focus-visible:ring-offset-2"
                  to="/forgot-password"
                >
                  Forgot password?
                </Link>
              </div>
            </div>

            {errorMessage && (
              <div className="auth-alert auth-alert--error flex gap-2.5 rounded-[10px] border border-red-200 bg-red-50 p-3 text-sm text-red-800" role="alert">
                <AlertCircle aria-hidden="true" className="mt-0.5 shrink-0" size={17} />
                <p>{errorMessage}</p>
              </div>
            )}
            {status === "error" && (
              <div className="auth-alert auth-alert--warning flex gap-2.5 rounded-[10px] border border-amber-200 bg-amber-50 p-3 text-sm text-amber-900" role="alert">
                <AlertCircle aria-hidden="true" className="mt-0.5 shrink-0" size={17} />
                <p>
                  Your sign-in succeeded, but UniFix couldn&apos;t verify the account profile.
                  Check your connection and try again.
                </p>
              </div>
            )}
            {status === "offline" && !errorMessage && (
              <div className="auth-alert auth-alert--warning flex gap-2.5 rounded-[10px] border border-amber-200 bg-amber-50 p-3 text-sm text-amber-900" role="alert">
                <AlertCircle aria-hidden="true" className="mt-0.5 shrink-0" size={17} />
                <p>{authStatusMessage ?? "Check your connection and try again."}</p>
              </div>
            )}

            <Button
              aria-busy={loading}
              className="auth-submit h-[46px] min-h-[46px] w-full rounded-[10px] text-sm font-semibold"
              disabled={loading}
              type="submit"
            >
              {loading ? (
                <>
                  <span className="auth-spinner" aria-hidden="true" />
                  Signing in…
                </>
              ) : (
                "Sign in"
              )}
            </Button>
          </form>
          <p className="auth-footnote mt-6 text-center text-xs leading-5 text-secondary">
            Access is limited to authorized, active UniFix administrators.
          </p>
            </div>
          ) : (
            <div aria-labelledby="login-method-qr" role="tabpanel">
              <QrLoginPanel />
              <p className="auth-footnote mt-5 text-center text-xs leading-5 text-secondary">
                QR sign-in requires an active UniFix administrator account and the UniFix Android app.
              </p>
            </div>
          )}
        </div>
      </section>
    </main>
  );
}

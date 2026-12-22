import { Eye, EyeOff, ShieldCheck } from "lucide-react";
import { useState, type FormEvent } from "react";
import { Link, Navigate, useLocation, useNavigate } from "react-router-dom";
import Button from "../components/ui/Button";
import { TextField } from "../components/ui/FormControls";
import { useAuth } from "../context/AuthContext";

export default function LoginPage() {
  const { status, signIn } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [showPassword, setShowPassword] = useState(false);
  const [loading, setLoading] = useState(false);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);

  if (status === "authorized") return <Navigate replace to="/" />;
  if (status === "unauthorized" || status === "missingProfile"
    || status === "inactive" || status === "denied") {
    return <Navigate replace to="/unauthorized" />;
  }

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (loading) return;
    setErrorMessage(null);
    setLoading(true);
    try {
      await signIn(email, password);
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
    <main className="flex min-h-screen items-center justify-center bg-background px-4 py-8">
      <section className="w-full max-w-md rounded-2xl border border-border bg-white p-6 shadow-sm sm:p-8">
        <div className="mb-6 flex size-12 items-center justify-center rounded-xl bg-primary/10 text-primary">
          <ShieldCheck aria-hidden="true" size={25} />
        </div>
        <h1 className="text-2xl font-bold text-navy">Admin sign in</h1>
        <p className="mt-2 text-sm leading-6 text-secondary">
          Sign in with an active UniFix administrator account.
        </p>
        <form className="mt-6 space-y-5" onSubmit={submit}>
          <TextField
            autoComplete="username"
            label="Email address"
            name="email"
            onChange={(event) => setEmail(event.target.value)}
            required
            type="email"
            value={email}
          />
          <div className="space-y-2">
            <div className="relative">
              <TextField
                autoComplete="current-password"
                className="pr-12"
                label="Password"
                name="password"
                onChange={(event) => setPassword(event.target.value)}
                required
                type={showPassword ? "text" : "password"}
                value={password}
              />
              <button
                aria-label={showPassword ? "Hide password" : "Show password"}
                className="absolute bottom-0 right-1 flex size-11 items-center justify-center rounded-lg text-secondary hover:bg-slate-100 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary"
                onClick={() => setShowPassword((visible) => !visible)}
                type="button"
              >
                {showPassword
                  ? <EyeOff aria-hidden="true" size={18} />
                  : <Eye aria-hidden="true" size={18} />}
              </button>
            </div>
            <div className="flex justify-end">
              <Link className="text-sm font-medium text-primary hover:underline" to="/forgot-password">
                Forgot password?
              </Link>
            </div>
          </div>
          {errorMessage && (
            <p className="rounded-lg border border-red-200 bg-red-50 p-3 text-sm text-error" role="alert">
              {errorMessage}
            </p>
          )}
          {status === "error" && (
            <p className="rounded-lg border border-amber-200 bg-amber-50 p-3 text-sm text-amber-800" role="alert">
              Your sign-in succeeded, but UniFix couldn't verify the account profile. Check your connection and try again.
            </p>
          )}
          <Button className="w-full" disabled={loading} type="submit">
            {loading ? "Signing in…" : "Sign in"}
          </Button>
        </form>
      </section>
    </main>
  );
}

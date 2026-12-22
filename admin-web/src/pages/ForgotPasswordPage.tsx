import { useState, type FormEvent } from "react";
import { Link } from "react-router-dom";
import Button from "../components/ui/Button";
import { TextField } from "../components/ui/FormControls";
import { useAuth } from "../context/AuthContext";

export default function ForgotPasswordPage() {
  const { requestPasswordReset } = useAuth();
  const [email, setEmail] = useState("");
  const [loading, setLoading] = useState(false);
  const [message, setMessage] = useState<string | null>(null);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (loading) return;
    setLoading(true);
    setMessage(null);
    setErrorMessage(null);
    try {
      await requestPasswordReset(email);
      setMessage("If an account exists for this email, a password reset link will be sent.");
    } catch (error) {
      setErrorMessage(
        error instanceof Error ? error.message : "We couldn't process the request. Please try again.",
      );
    } finally {
      setLoading(false);
    }
  }

  return (
    <main className="flex min-h-screen items-center justify-center bg-background px-4 py-8">
      <section className="w-full max-w-md rounded-2xl border border-border bg-white p-6 shadow-sm sm:p-8">
        <h1 className="text-2xl font-bold text-navy">Reset your password</h1>
        <p className="mt-2 text-sm leading-6 text-secondary">
          Enter your email address and we’ll send a reset link if an account exists.
        </p>
        <form className="mt-6 space-y-5" onSubmit={submit}>
          <TextField
            autoComplete="email"
            label="Email address"
            name="email"
            onChange={(event) => setEmail(event.target.value)}
            required
            type="email"
            value={email}
          />
          {message && (
            <p className="rounded-lg border border-green-200 bg-green-50 p-3 text-sm text-green-800" role="status">
              {message}
            </p>
          )}
          {errorMessage && (
            <p className="rounded-lg border border-red-200 bg-red-50 p-3 text-sm text-error" role="alert">
              {errorMessage}
            </p>
          )}
          <Button className="w-full" disabled={loading} type="submit">
            {loading ? "Sending…" : "Send reset link"}
          </Button>
        </form>
        <Link className="mt-5 inline-flex min-h-11 items-center text-sm font-medium text-primary hover:underline" to="/login">
          Back to sign in
        </Link>
      </section>
    </main>
  );
}

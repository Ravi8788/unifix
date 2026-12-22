import { Navigate, Outlet, useLocation } from "react-router-dom";
import { useAuth } from "../../context/AuthContext";
import Button from "../ui/Button";

function SessionLoading() {
  return (
    <main className="flex min-h-screen items-center justify-center bg-background px-4">
      <p className="text-sm text-secondary" role="status">Verifying administrator access…</p>
    </main>
  );
}

export default function RequireAdmin() {
  const { status, errorMessage, retryProfile, signOut } = useAuth();
  const location = useLocation();

  if (status === "loading") return <SessionLoading />;
  if (status === "signedOut") {
    return <Navigate replace state={{ from: location }} to="/login" />;
  }
  if (status === "unauthorized") return <Navigate replace to="/unauthorized" />;
  if (status === "error") {
    return (
      <main className="flex min-h-screen items-center justify-center bg-background px-4">
        <section className="w-full max-w-md space-y-4 rounded-2xl border border-border bg-white p-6 shadow-sm">
          <h1 className="text-xl font-semibold text-navy">Unable to verify access</h1>
          <p className="text-sm text-secondary" role="alert">
            {errorMessage ?? "We couldn't verify your administrator account."}
          </p>
          <div className="flex flex-wrap gap-3">
            <Button onClick={() => void retryProfile()}>Try again</Button>
            <Button onClick={() => void signOut()} variant="secondary">Sign out</Button>
          </div>
        </section>
      </main>
    );
  }
  return <Outlet />;
}

import { ShieldAlert } from "lucide-react";
import { Link, useLocation } from "react-router-dom";
import Button from "../components/ui/Button";
import { useAuth } from "../context/AuthContext";

export default function UnauthorizedPage() {
  const { signOut } = useAuth();
  const location = useLocation();
  const message = (location.state as { message?: string } | null)?.message;

  return (
    <main className="flex min-h-screen items-center justify-center bg-background px-4 py-8">
      <section className="w-full max-w-md rounded-2xl border border-border bg-white p-6 text-center shadow-sm sm:p-8">
        <ShieldAlert aria-hidden="true" className="mx-auto text-error" size={36} />
        <h1 className="mt-4 text-2xl font-bold text-navy">Administrator access required</h1>
        <p className="mt-2 text-sm leading-6 text-secondary">
          {message ?? "Only active administrator accounts can use the web panel. Ask your campus administrator if you need access."}
        </p>
        <div className="mt-6 flex flex-col justify-center gap-3 sm:flex-row">
          <Button onClick={() => void signOut()} variant="secondary">Sign out</Button>
          <Link to="/login">
            <Button>Back to sign in</Button>
          </Link>
        </div>
      </section>
    </main>
  );
}

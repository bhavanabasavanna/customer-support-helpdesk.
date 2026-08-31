import { CheckCircle2, Eye, EyeOff, LifeBuoy, XCircle } from "lucide-react";
import { useState, type FormEvent, type ReactNode } from "react";
import { Link, useSearchParams } from "react-router-dom";
import { ApiError } from "../api/client";
import { Button } from "../components/common/Button";
import { fieldClasses } from "../components/common/FormField";
import { LoadingState } from "../components/common/LoadingState";
import { useAcceptInvitationMutation, useValidateInvitationQuery } from "../hooks/useInvitation";

const REASON_MESSAGES: Record<string, string> = {
  invalid: "This invitation link is invalid.",
  expired: "This invitation link has expired. Ask an admin to resend your invitation.",
  used: "This invitation has already been used. Try logging in instead.",
};

function Shell({ children }: { children: ReactNode }) {
  return (
    <div className="relative flex min-h-screen items-center justify-center overflow-hidden bg-[var(--bg-main)] px-4 py-12">
      <div className="w-full max-w-sm">
        <div className="mb-8 flex flex-col items-center gap-2.5">
          <span className="flex h-11 w-11 items-center justify-center rounded-xl bg-[var(--av-primary-blue)] text-white">
            <LifeBuoy className="h-5.5 w-5.5" strokeWidth={2.25} />
          </span>
          <div className="text-center">
            <h1 className="text-lg font-semibold text-[var(--text-primary)]">Helpdesk</h1>
            <p className="text-sm text-[var(--text-secondary)]">Activate your account</p>
          </div>
        </div>

        <div className="flex flex-col gap-4 rounded-[var(--radius-card)] border border-[var(--border-card)] bg-[var(--bg-card)] p-6 shadow-[var(--shadow-card)]">
          {children}
        </div>
      </div>
    </div>
  );
}

export function AcceptInvitePage() {
  const [searchParams] = useSearchParams();
  const token = searchParams.get("token") ?? "";

  const { data: validation, isLoading: isValidating } = useValidateInvitationQuery(token);
  const acceptMutation = useAcceptInvitationMutation();

  const [password, setPassword] = useState("");
  const [confirmPassword, setConfirmPassword] = useState("");
  const [showPassword, setShowPassword] = useState(false);
  const [errors, setErrors] = useState<{ password?: string; confirmPassword?: string }>({});
  const [formError, setFormError] = useState<string | null>(null);
  const [accepted, setAccepted] = useState(false);

  if (!token || isValidating || (validation && !validation.valid)) {
    return (
      <Shell>
        {!token ? (
          <InvalidState message="This invitation link is missing its token." />
        ) : isValidating ? (
          <LoadingState label="Checking your invitation…" />
        ) : (
          <InvalidState message={REASON_MESSAGES[validation?.reason ?? "invalid"] ?? REASON_MESSAGES.invalid} />
        )}
      </Shell>
    );
  }

  if (accepted) {
    return (
      <Shell>
        <div className="flex flex-col items-center gap-3 py-2 text-center">
          <CheckCircle2 className="h-10 w-10 text-brand-green" />
          <p className="text-sm font-medium text-[var(--text-primary)]">Your password has been set.</p>
          <p className="text-sm text-[var(--text-secondary)]">You can now sign in with your new password.</p>
          <Link to="/login" className="mt-2 w-full">
            <Button className="w-full">Go to Login</Button>
          </Link>
        </div>
      </Shell>
    );
  }

  function validate() {
    const next: typeof errors = {};
    if (password.length < 8) next.password = "Password must be at least 8 characters.";
    if (confirmPassword !== password) next.confirmPassword = "Passwords do not match.";
    return next;
  }

  async function handleSubmit(e: FormEvent) {
    e.preventDefault();
    const validationErrors = validate();
    setErrors(validationErrors);
    setFormError(null);
    if (Object.keys(validationErrors).length > 0) return;

    try {
      await acceptMutation.mutateAsync({ token, password });
      setAccepted(true);
    } catch (err) {
      setFormError(err instanceof ApiError ? err.message : "Could not activate your account. Please try again.");
    }
  }

  return (
    <Shell>
      <div className="text-center">
        <p className="text-sm font-medium text-[var(--text-primary)]">Welcome, {validation?.name}</p>
        <p className="text-xs text-[var(--text-secondary)]">{validation?.email}</p>
      </div>

      <form onSubmit={handleSubmit} className="flex flex-col gap-4" noValidate>
        {formError && (
          <div className="rounded-md bg-brand-red/10 px-3 py-2.5 text-sm font-medium text-brand-red ring-1 ring-inset ring-brand-red/30">
            {formError}
          </div>
        )}

        <div className="flex flex-col gap-1.5">
          <label htmlFor="new-password" className="text-sm font-medium text-[var(--text-primary)]">
            New Password
          </label>
          <div className="relative">
            <input
              id="new-password"
              type={showPassword ? "text" : "password"}
              autoComplete="new-password"
              autoFocus
              value={password}
              onChange={(e) => {
                setPassword(e.target.value);
                if (errors.password) setErrors((prev) => ({ ...prev, password: undefined }));
              }}
              placeholder="••••••••"
              className={`${fieldClasses(Boolean(errors.password))} pr-10`}
            />
            <button
              type="button"
              onClick={() => setShowPassword((v) => !v)}
              aria-label={showPassword ? "Hide password" : "Show password"}
              className="absolute right-2.5 top-1/2 -translate-y-1/2 text-[var(--text-secondary)] hover:text-[var(--text-primary)]"
            >
              {showPassword ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
            </button>
          </div>
          {errors.password && <p className="text-xs font-medium text-brand-red">{errors.password}</p>}
        </div>

        <div className="flex flex-col gap-1.5">
          <label htmlFor="confirm-password" className="text-sm font-medium text-[var(--text-primary)]">
            Confirm Password
          </label>
          <input
            id="confirm-password"
            type={showPassword ? "text" : "password"}
            autoComplete="new-password"
            value={confirmPassword}
            onChange={(e) => {
              setConfirmPassword(e.target.value);
              if (errors.confirmPassword) setErrors((prev) => ({ ...prev, confirmPassword: undefined }));
            }}
            placeholder="••••••••"
            className={fieldClasses(Boolean(errors.confirmPassword))}
          />
          {errors.confirmPassword && <p className="text-xs font-medium text-brand-red">{errors.confirmPassword}</p>}
        </div>

        <Button type="submit" loading={acceptMutation.isPending} className="mt-1 w-full">
          Set Password
        </Button>
      </form>
    </Shell>
  );
}

function InvalidState({ message }: { message: string }) {
  return (
    <div className="flex flex-col items-center gap-3 py-2 text-center">
      <XCircle className="h-10 w-10 text-brand-red" />
      <p className="text-sm font-medium text-[var(--text-primary)]">{message}</p>
      <Link to="/login" className="mt-2 w-full">
        <Button variant="secondary" className="w-full">
          Go to Login
        </Button>
      </Link>
    </div>
  );
}

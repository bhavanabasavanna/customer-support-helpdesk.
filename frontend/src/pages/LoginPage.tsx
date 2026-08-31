import { Eye, EyeOff, LifeBuoy, LogIn } from "lucide-react";
import { useState, type FormEvent } from "react";
import { Navigate, useLocation } from "react-router-dom";
import { toast } from "sonner";
import { ApiError } from "../api/client";
import { Button } from "../components/common/Button";
import { fieldClasses } from "../components/common/FormField";
import { useAuth } from "../hooks/useAuth";

interface LocationState {
  from?: { pathname: string };
}

export function LoginPage() {
  const { user, login } = useAuth();
  const location = useLocation();

  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [showPassword, setShowPassword] = useState(false);
  const [rememberMe, setRememberMe] = useState(false);
  const [errors, setErrors] = useState<{ email?: string; password?: string }>({});
  const [formError, setFormError] = useState<string | null>(null);
  const [isSubmitting, setIsSubmitting] = useState(false);

  if (user) {
    const redirectTo = (location.state as LocationState | null)?.from?.pathname ?? "/";
    return <Navigate to={redirectTo} replace />;
  }

  function validate() {
    const next: { email?: string; password?: string } = {};
    if (!email.trim()) next.email = "Email is required.";
    if (!password) next.password = "Password is required.";
    return next;
  }

  async function handleSubmit(e: FormEvent) {
    e.preventDefault();
    const validationErrors = validate();
    setErrors(validationErrors);
    setFormError(null);
    if (Object.keys(validationErrors).length > 0) return;

    setIsSubmitting(true);
    try {
      // No explicit navigate() here: once login() resolves, useAuth's `user` becomes non-null,
      // this component re-renders, and the `if (user)` redirect above fires - using the same
      // from-aware destination in both the "already logged in" and "just logged in" cases,
      // rather than two redirect paths that could disagree about where to send the user.
      await login(email.trim(), password, rememberMe);
    } catch (err) {
      if (err instanceof ApiError && (err.status === 401 || err.status === 403)) {
        setFormError(err.message);
      } else {
        setFormError(err instanceof Error ? err.message : "Could not log in. Please try again.");
      }
    } finally {
      setIsSubmitting(false);
    }
  }

  return (
    <div className="relative flex min-h-screen items-center justify-center overflow-hidden bg-[var(--bg-main)] px-4 py-12">
      <div className="w-full max-w-sm">
        <div className="mb-8 flex flex-col items-center gap-2.5">
          <span className="flex h-11 w-11 items-center justify-center rounded-xl bg-[var(--av-primary-blue)] text-white">
            <LifeBuoy className="h-5.5 w-5.5" strokeWidth={2.25} />
          </span>
          <div className="text-center">
            <h1 className="text-lg font-semibold text-[var(--text-primary)]">Helpdesk</h1>
            <p className="text-sm text-[var(--text-secondary)]">Sign in to the support console</p>
          </div>
        </div>

        <form
          onSubmit={handleSubmit}
          className="flex flex-col gap-4 rounded-[var(--radius-card)] border border-[var(--border-card)] bg-[var(--bg-card)] p-6 shadow-[var(--shadow-card)]"
          noValidate
        >
          {formError && (
            <div className="rounded-md bg-brand-red/10 px-3 py-2.5 text-sm font-medium text-brand-red ring-1 ring-inset ring-brand-red/30">
              {formError}
            </div>
          )}

          <div className="flex flex-col gap-1.5">
            <label htmlFor="email" className="text-sm font-medium text-[var(--text-primary)]">
              Email
            </label>
            <input
              id="email"
              type="email"
              autoComplete="username"
              autoFocus
              value={email}
              onChange={(e) => {
                setEmail(e.target.value);
                if (errors.email) setErrors((prev) => ({ ...prev, email: undefined }));
              }}
              placeholder="you@company.com"
              className={fieldClasses(Boolean(errors.email))}
            />
            {errors.email && <p className="text-xs font-medium text-brand-red">{errors.email}</p>}
          </div>

          <div className="flex flex-col gap-1.5">
            <div className="flex items-center justify-between">
              <label htmlFor="password" className="text-sm font-medium text-[var(--text-primary)]">
                Password
              </label>
              <button
                type="button"
                onClick={() => toast.info("Contact an administrator to reset your password.")}
                className="text-xs font-medium text-brand-purple hover:brightness-125"
              >
                Forgot password?
              </button>
            </div>
            <div className="relative">
              <input
                id="password"
                type={showPassword ? "text" : "password"}
                autoComplete="current-password"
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

          <label className="flex items-center gap-2 text-sm text-[var(--text-secondary)]">
            <input
              type="checkbox"
              checked={rememberMe}
              onChange={(e) => setRememberMe(e.target.checked)}
              className="h-4 w-4 rounded border-[var(--border-card)] bg-[var(--bg-card)] text-brand-purple focus:ring-brand-purple/40"
            />
            Remember me
          </label>

          <Button type="submit" loading={isSubmitting} className="mt-1 w-full">
            {!isSubmitting && <LogIn className="h-4 w-4" />}
            Sign in
          </Button>
        </form>
      </div>
    </div>
  );
}

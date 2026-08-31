import type { ReactNode } from "react";

interface FormFieldProps {
  label: string;
  htmlFor: string;
  required?: boolean;
  helperText?: string;
  error?: string;
  children: ReactNode;
}

export function FormField({ label, htmlFor, required, helperText, error, children }: FormFieldProps) {
  return (
    <div className="flex flex-col gap-1.5">
      <label htmlFor={htmlFor} className="text-sm font-medium text-[var(--text-primary)]">
        {label}
        {required && <span className="ml-0.5 text-brand-red">*</span>}
      </label>
      {children}
      {error ? (
        <p className="text-xs font-medium text-brand-red">{error}</p>
      ) : helperText ? (
        <p className="text-xs text-[var(--text-secondary)]">{helperText}</p>
      ) : null}
    </div>
  );
}

const baseControl =
  "w-full rounded-md border bg-[var(--bg-card)] px-3 py-2 text-sm text-[var(--text-primary)] transition-colors placeholder:text-[var(--text-secondary)] focus:outline-none focus:ring-2 focus:ring-brand-purple/40";

export function fieldClasses(hasError?: boolean) {
  return `${baseControl} ${hasError ? "border-brand-red/40 focus:border-brand-red/60" : "border-[var(--border-card)] focus:border-brand-purple/50"}`;
}

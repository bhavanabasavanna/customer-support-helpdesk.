import { Loader2 } from "lucide-react";
import type { ButtonHTMLAttributes } from "react";
import clsx from "clsx";

type ButtonVariant = "primary" | "secondary" | "ghost" | "danger";
type ButtonSize = "sm" | "md";

interface ButtonProps extends ButtonHTMLAttributes<HTMLButtonElement> {
  variant?: ButtonVariant;
  size?: ButtonSize;
  loading?: boolean;
}

export const BUTTON_VARIANTS: Record<ButtonVariant, string> = {
  primary:
    "bg-[var(--av-primary-blue)] text-white hover:bg-[var(--av-deep-blue)] disabled:opacity-40 disabled:hover:bg-[var(--av-primary-blue)]",
  secondary:
    "bg-[var(--bg-section)] text-[var(--text-primary)] ring-1 ring-inset ring-[var(--border-card)] hover:bg-[var(--border-card)] disabled:text-[var(--text-secondary)] disabled:opacity-50",
  ghost:
    "bg-transparent text-[var(--text-secondary)] hover:bg-[var(--bg-section)] hover:text-[var(--text-primary)] disabled:opacity-40",
  danger: "bg-brand-red text-white hover:brightness-110 disabled:opacity-40",
};

export const BUTTON_SIZES: Record<ButtonSize, string> = {
  sm: "px-3 py-1.5 text-sm",
  md: "px-4 py-2 text-sm",
};

export function buttonClasses(variant: ButtonVariant = "primary", size: ButtonSize = "md", className?: string) {
  return clsx(
    "inline-flex items-center justify-center gap-2 rounded-md font-medium transition-all duration-150 focus-visible:outline-2 focus-visible:outline-brand-purple disabled:cursor-not-allowed",
    BUTTON_VARIANTS[variant],
    BUTTON_SIZES[size],
    className,
  );
}

export function Button({
  variant = "primary",
  size = "md",
  loading = false,
  disabled,
  className,
  children,
  ...rest
}: ButtonProps) {
  return (
    <button disabled={disabled || loading} className={buttonClasses(variant, size, className)} {...rest}>
      {loading && <Loader2 className="h-4 w-4 animate-spin" />}
      {children}
    </button>
  );
}

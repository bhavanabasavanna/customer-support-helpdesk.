import { Check, ChevronDown } from "lucide-react";
import { useEffect, useId, useRef, useState, type KeyboardEvent } from "react";

export interface SelectOption {
  value: string;
  label: string;
  disabled?: boolean;
}

interface SelectProps {
  value: string;
  onChange: (value: string) => void;
  options: SelectOption[];
  id?: string;
  "aria-label"?: string;
  disabled?: boolean;
  hasError?: boolean;
  className?: string;
  placeholder?: string;
}

const baseTrigger =
  "flex w-full items-center justify-between gap-2 rounded-md border bg-[var(--bg-card)] px-3 py-2 text-sm text-[var(--text-primary)] transition-colors focus:outline-none focus:ring-2 focus:ring-brand-purple/40 disabled:cursor-not-allowed disabled:opacity-50";

/**
 * A themed, keyboard-accessible replacement for native `<select>`. Native select popups are
 * OS/browser UA chrome that CSS can't reliably restyle across browsers - this renders its own
 * popup instead, so it looks identical everywhere and always matches the app's own theme tokens.
 */
export function Select({
  value,
  onChange,
  options,
  id,
  disabled,
  hasError,
  className = "",
  placeholder,
  ...rest
}: SelectProps) {
  const [open, setOpen] = useState(false);
  const [highlighted, setHighlighted] = useState(0);
  const rootRef = useRef<HTMLDivElement>(null);
  const listId = useId();
  const ariaLabel = rest["aria-label"];

  const selected = options.find((o) => o.value === value);
  const enabledIndices = options.reduce<number[]>((acc, o, i) => {
    if (!o.disabled) acc.push(i);
    return acc;
  }, []);

  useEffect(() => {
    if (!open) return;
    function onDocMouseDown(e: MouseEvent) {
      if (rootRef.current && !rootRef.current.contains(e.target as Node)) setOpen(false);
    }
    document.addEventListener("mousedown", onDocMouseDown);
    return () => document.removeEventListener("mousedown", onDocMouseDown);
  }, [open]);

  useEffect(() => {
    if (!open) return;
    const idx = options.findIndex((o) => o.value === value);
    setHighlighted(idx >= 0 ? idx : (enabledIndices[0] ?? 0));
    // Only re-sync when the popup opens - re-running this while the user is arrowing through
    // options would fight their navigation.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [open]);

  function commit(index: number) {
    const opt = options[index];
    if (!opt || opt.disabled) return;
    onChange(opt.value);
    setOpen(false);
  }

  function moveHighlight(delta: number) {
    if (enabledIndices.length === 0) return;
    const currentPos = enabledIndices.indexOf(highlighted);
    const nextPos = currentPos === -1 ? 0 : (currentPos + delta + enabledIndices.length) % enabledIndices.length;
    setHighlighted(enabledIndices[nextPos]);
  }

  function handleKeyDown(e: KeyboardEvent<HTMLButtonElement>) {
    if (disabled) return;
    if (!open) {
      if (e.key === "ArrowDown" || e.key === "ArrowUp" || e.key === "Enter" || e.key === " ") {
        e.preventDefault();
        setOpen(true);
      }
      return;
    }
    switch (e.key) {
      case "ArrowDown":
        e.preventDefault();
        moveHighlight(1);
        break;
      case "ArrowUp":
        e.preventDefault();
        moveHighlight(-1);
        break;
      case "Home":
        e.preventDefault();
        if (enabledIndices.length) setHighlighted(enabledIndices[0]);
        break;
      case "End":
        e.preventDefault();
        if (enabledIndices.length) setHighlighted(enabledIndices[enabledIndices.length - 1]);
        break;
      case "Enter":
      case " ":
        e.preventDefault();
        commit(highlighted);
        break;
      case "Escape":
        e.preventDefault();
        setOpen(false);
        break;
      case "Tab":
        setOpen(false);
        break;
    }
  }

  return (
    <div ref={rootRef} className="relative">
      <button
        type="button"
        id={id}
        role="combobox"
        aria-haspopup="listbox"
        aria-expanded={open}
        aria-controls={listId}
        aria-label={ariaLabel}
        aria-activedescendant={open ? `${listId}-opt-${highlighted}` : undefined}
        disabled={disabled}
        onClick={() => setOpen((o) => !o)}
        onKeyDown={handleKeyDown}
        className={`${baseTrigger} ${
          hasError ? "border-brand-red/40 focus:border-brand-red/60" : "border-[var(--border-card)] focus:border-brand-purple/50"
        } ${className}`}
      >
        <span className={`truncate ${!selected ? "text-[var(--text-secondary)]" : ""}`}>
          {selected ? selected.label : (placeholder ?? "")}
        </span>
        <ChevronDown className={`h-4 w-4 shrink-0 text-[var(--text-secondary)] transition-transform ${open ? "rotate-180" : ""}`} />
      </button>

      {open && (
        <ul
          id={listId}
          role="listbox"
          aria-label={ariaLabel}
          className="absolute z-50 mt-1 max-h-60 w-full min-w-max overflow-auto rounded-md border border-[var(--border-card)] bg-[var(--bg-card)] py-1 shadow-[var(--shadow-popover)] focus:outline-none"
        >
          {options.map((opt, index) => (
            <li
              key={opt.value}
              id={`${listId}-opt-${index}`}
              role="option"
              aria-selected={opt.value === value}
              aria-disabled={opt.disabled}
              onMouseEnter={() => !opt.disabled && setHighlighted(index)}
              onClick={() => commit(index)}
              className={`flex cursor-pointer items-center justify-between gap-2 px-3 py-2 text-sm transition-colors ${
                opt.disabled
                  ? "cursor-not-allowed text-[var(--text-secondary)] opacity-60"
                  : index === highlighted
                    ? "bg-brand-purple/10 text-[var(--text-primary)]"
                    : "text-[var(--text-primary)] hover:bg-[var(--bg-section)]"
              }`}
            >
              <span className="truncate">{opt.label}</span>
              {opt.value === value && !opt.disabled && <Check className="h-3.5 w-3.5 shrink-0 text-brand-purple" />}
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}

import { Search } from "lucide-react";
import { useState, type FormEvent } from "react";
import { useNavigate } from "react-router-dom";

export function SearchBar() {
  const [value, setValue] = useState("");
  const navigate = useNavigate();

  function handleSubmit(e: FormEvent) {
    e.preventDefault();
    const trimmed = value.trim();
    navigate(trimmed ? `/tickets?search=${encodeURIComponent(trimmed)}` : "/tickets");
  }

  return (
    <form onSubmit={handleSubmit} className="relative hidden w-full max-w-sm sm:block">
      <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-[var(--text-secondary)]" />
      <input
        type="search"
        value={value}
        onChange={(e) => setValue(e.target.value)}
        placeholder="Search tickets, users, or anything…"
        aria-label="Search tickets"
        className="w-full rounded-lg border border-[var(--border-card)] bg-[var(--bg-card)] py-2 pl-9 pr-3 text-sm text-[var(--text-primary)] transition-colors placeholder:text-[var(--text-secondary)] focus:border-brand-purple/50 focus:outline-none focus:ring-2 focus:ring-brand-purple/30"
      />
    </form>
  );
}

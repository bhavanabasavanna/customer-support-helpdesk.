import { initials } from "../../lib/format";

const PALETTE = [
  "bg-brand-purple/15 text-brand-purple",
  "bg-brand-green/15 text-brand-green",
  "bg-brand-violet/15 text-brand-violet",
  "bg-brand-red/15 text-brand-red",
  "bg-brand-amber/15 text-brand-amber",
  "bg-brand-gray/15 text-brand-gray",
];

function colorFor(name: string): string {
  let hash = 0;
  for (let i = 0; i < name.length; i++) hash = (hash + name.charCodeAt(i)) % PALETTE.length;
  return PALETTE[hash];
}

export function Avatar({ name, size = "sm" }: { name: string; size?: "sm" | "md" }) {
  const dimension = size === "sm" ? "h-7 w-7 text-xs" : "h-9 w-9 text-sm";
  return (
    <span
      className={`inline-flex ${dimension} shrink-0 items-center justify-center rounded-full font-semibold ${colorFor(name)}`}
      aria-hidden
    >
      {initials(name)}
    </span>
  );
}

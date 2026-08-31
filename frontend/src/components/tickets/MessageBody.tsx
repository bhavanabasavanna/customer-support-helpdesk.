import { useState, type ReactNode } from "react";

// Recognizes the two most common mail-client quote markers ("On <date>, <name> wrote:" and a
// leading "> ") so a long quoted reply chain can be visually tucked away instead of dominating
// the conversation - this never touches the stored message, only what's rendered.
const QUOTE_MARKER = /^(On .{0,160}wrote:\s*$|>.*$)/m;
const URL_PATTERN = /(https?:\/\/[^\s<>"')]+)/g;

function collapseBlankLines(text: string): string {
  return text.replace(/\n{3,}/g, "\n\n");
}

function splitQuoted(text: string): { main: string; quoted: string | null } {
  const match = QUOTE_MARKER.exec(text);
  if (!match || match.index === 0) return { main: text, quoted: null };
  return { main: text.slice(0, match.index).trimEnd(), quoted: text.slice(match.index) };
}

function renderWithLinks(text: string, keyPrefix: string): ReactNode[] {
  return text.split(URL_PATTERN).map((part, i) =>
    i % 2 === 1 ? (
      <a
        key={`${keyPrefix}-${i}`}
        href={part}
        target="_blank"
        rel="noopener noreferrer"
        className="break-words text-brand-purple underline decoration-brand-purple/40 underline-offset-2 hover:brightness-125 [overflow-wrap:anywhere]"
      >
        {part}
      </a>
    ) : (
      <span key={`${keyPrefix}-${i}`}>{part}</span>
    ),
  );
}

/**
 * Renders a plain-text ticket/comment body safely: guaranteed to wrap (never widens its
 * container, however long an unbroken URL is), bare URLs become clickable links, excessive
 * blank lines are collapsed, and a trailing quoted-reply chain is collapsed behind a toggle.
 * Never uses dangerouslySetInnerHTML - every inbound email body is already plain text by the
 * time it reaches the frontend (converted server-side before storage), so there is no HTML to
 * sanitize here in the first place.
 */
export function MessageBody({ text }: { text: string }) {
  const [showQuoted, setShowQuoted] = useState(false);
  const cleaned = collapseBlankLines(text);
  const { main, quoted } = splitQuoted(cleaned);

  return (
    <div className="min-w-0 whitespace-pre-wrap break-words text-sm leading-relaxed text-[var(--text-secondary)] [overflow-wrap:anywhere]">
      {renderWithLinks(main, "main")}
      {quoted && (
        <div className="mt-2">
          <button
            type="button"
            onClick={() => setShowQuoted((v) => !v)}
            className="text-xs font-medium text-[var(--text-secondary)] underline decoration-dotted underline-offset-2 hover:text-[var(--text-primary)]"
          >
            {showQuoted ? "Hide quoted text" : "Show quoted text"}
          </button>
          {showQuoted && (
            <div className="mt-2 border-l-2 border-[var(--border-card)] pl-3 text-[var(--text-secondary)]/70">
              {renderWithLinks(quoted, "quoted")}
            </div>
          )}
        </div>
      )}
    </div>
  );
}

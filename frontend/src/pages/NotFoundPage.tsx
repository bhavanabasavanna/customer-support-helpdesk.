import { Compass } from "lucide-react";
import { EmptyState } from "../components/common/EmptyState";
import { LinkButton } from "../components/common/LinkButton";

export function NotFoundPage() {
  return (
    <div className="flex flex-1 items-center justify-center p-6">
      <EmptyState
        icon={Compass}
        title="Page not found"
        description="The page you're looking for doesn't exist or may have moved."
        action={<LinkButton to="/">Go to Dashboard</LinkButton>}
      />
    </div>
  );
}

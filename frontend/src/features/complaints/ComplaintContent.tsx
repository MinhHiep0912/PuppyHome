import { useState } from "react";

const COLLAPSE_LENGTH = 140;

interface ComplaintContentProps {
  content: string;
}

export function ComplaintContent({ content }: ComplaintContentProps) {
  const [expanded, setExpanded] = useState(false);
  const isLong = content.length > COLLAPSE_LENGTH;
  const collapsed = isLong && !expanded;

  return (
    <small className="complaints__content">
      <span>
        {collapsed ? `${content.slice(0, COLLAPSE_LENGTH)}…` : content}
      </span>
      {collapsed && (
        <span className="complaints__content-full" hidden aria-hidden="true">
          {content}
        </span>
      )}
      {isLong && (
        <button
          type="button"
          className="complaints__content-toggle"
          aria-expanded={expanded}
          onClick={() => setExpanded((current) => !current)}
        >
          {expanded ? "Thu gọn" : "Xem thêm"}
        </button>
      )}
    </small>
  );
}

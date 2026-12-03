import { AlertTriangle, CheckCircle2, Info, MinusCircle } from 'lucide-react';
import type { Severity } from '../api/types';

const CONFIG: Record<Severity, { className: string; label: string; Icon: typeof Info }> = {
  NONE: { className: 'pill', label: 'NONE', Icon: MinusCircle },
  LOW: { className: 'pill pill-blue', label: 'LOW', Icon: Info },
  MEDIUM: { className: 'pill pill-amber', label: 'MEDIUM', Icon: AlertTriangle },
  HIGH: { className: 'pill pill-red', label: 'HIGH', Icon: AlertTriangle },
};

export function SeverityBadge({ severity }: { severity: Severity | null | undefined }) {
  const key = severity ?? 'NONE';
  const { className, label, Icon } = CONFIG[key];
  return (
    <span className={className} aria-label={`Severity ${label}`}>
      <Icon size={13} aria-hidden="true" />
      <span>{label}</span>
    </span>
  );
}

export function AdvisoryCueLabel() {
  return (
    <span className="pill pill-blue" title="Automated signals are cues for human review only">
      <CheckCircle2 size={13} aria-hidden="true" />
      <span>Review cue — not proof</span>
    </span>
  );
}

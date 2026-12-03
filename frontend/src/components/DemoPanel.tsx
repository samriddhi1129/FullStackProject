import { useState } from 'react';
import { Beaker, RotateCcw } from 'lucide-react';
import type { CollectorStats, ExamCollector } from '../collector/ExamCollector';

interface DemoPanelProps {
  collector: ExamCollector | null;
  examRoot: HTMLElement | null;
  stats: CollectorStats;
}

export function DemoPanel({ collector, examRoot, stats }: DemoPanelProps) {
  const [lastAction, setLastAction] = useState<string | null>(null);
  const [toastMessage, setToastMessage] = useState<string | null>(null);

  const injectSyntheticOverlay = () => {
    if (!examRoot) return;
    const div = document.createElement('div');
    div.id = `demo-overlay-${Date.now()}`;
    div.setAttribute('data-demo-injected', 'true');
    div.style.position = 'fixed';
    div.style.top = '0';
    div.style.left = '0';
    div.style.width = '100vw';
    div.style.height = '100vh';
    div.style.zIndex = '2147483647';
    div.style.opacity = '0.01';
    div.style.pointerEvents = 'none';
    div.style.background = '#ef4444';
    examRoot.appendChild(div);
    setLastAction('Injected synthetic fixed overlay (expected: HIGH flag R1_OVERLAY).');
    window.setTimeout(() => {
      void collector?.flush();
    }, 100);
  };

  const triggerBenignToast = () => {
    if (!examRoot) return;
    const toast = document.createElement('div');
    toast.setAttribute('data-exam-ui', 'toast');
    toast.setAttribute('data-demo-injected', 'true');
    toast.className = 'pill pill-green';
    toast.style.position = 'fixed';
    toast.style.bottom = '16px';
    toast.style.right = '16px';
    toast.style.zIndex = '50';
    toast.textContent = 'Saved locally';
    examRoot.appendChild(toast);
    setToastMessage('Allowlisted toast displayed inside exam root (score 0, no flag).');
    setLastAction('Triggered benign DOM change with data-exam-ui="toast" (expected: score 0, no flag).');
    window.setTimeout(() => {
      toast.remove();
      setToastMessage(null);
    }, 2500);
    window.setTimeout(() => {
      void collector?.flush();
    }, 100);
  };

  const injectIframeOverlay = () => {
    if (!examRoot) return;
    const iframe = document.createElement('iframe');
    iframe.src = 'about:blank';
    iframe.setAttribute('data-demo-injected', 'true');
    iframe.style.position = 'fixed';
    iframe.style.top = '5vh';
    iframe.style.left = '5vw';
    iframe.style.width = '90vw';
    iframe.style.height = '90vh';
    iframe.style.zIndex = '2000';
    iframe.style.opacity = '0.08';
    iframe.style.pointerEvents = 'none';
    iframe.style.border = '2px dashed #b45309';
    examRoot.appendChild(iframe);
    setLastAction('Injected about:blank iframe covering 90% viewport (expected: R2_IFRAME flag).');
    window.setTimeout(() => {
      void collector?.flush();
    }, 100);
  };

  const tamperProtectedElement = () => {
    if (!examRoot) return;
    const protectedEl = examRoot.querySelector<HTMLElement>('[data-exam-protected]');
    if (!protectedEl) return;
    protectedEl.style.display = 'none';
    setLastAction('Set style.display="none" on [data-exam-protected] (expected: R3_TAMPER flag).');
    window.setTimeout(() => {
      void collector?.flush();
    }, 100);
  };

  const simulateTabHidden8s = () => {
    if (!collector) return;
    collector.emit('VISIBILITY_HIDDEN', { visibilityState: 'hidden' });
    collector.emit('VISIBILITY_VISIBLE', { visibilityState: 'visible', hiddenForMs: 8000 });
    void collector.flush();
    setLastAction('Emitted VISIBILITY_HIDDEN + VISIBILITY_VISIBLE (hiddenForMs: 8000, expected: R4_VIS_LONG flag).');
  };

  const restoreExamDom = () => {
    if (!examRoot) return;
    examRoot.querySelectorAll('[data-demo-injected="true"]').forEach((el) => el.remove());
    const protectedEl = examRoot.querySelector<HTMLElement>('[data-exam-protected]');
    if (protectedEl) {
      protectedEl.style.display = '';
    }
    setLastAction('Restored exam container DOM.');
  };

  return (
    <aside
      className="card"
      data-exam-ui="demo-panel"
      aria-label="Demo integrity triggers"
      style={{ marginTop: '1.25rem', borderStyle: 'dashed', borderColor: '#2563eb' }}
    >
      <div style={{ display: 'flex', flexWrap: 'wrap', justifyContent: 'space-between', alignItems: 'center', gap: '0.75rem', marginBottom: '0.75rem' }}>
        <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem' }}>
          <Beaker size={18} color="#1d4ed8" aria-hidden="true" />
          <h2 style={{ margin: 0, fontSize: '1rem' }}>Demo Triggers Panel</h2>
        </div>
        <div style={{ fontSize: '0.8rem', color: 'var(--text-muted)' }}>
          Queued: <strong>{stats.queuedCount}</strong> · Sent: <strong>{stats.sentCount}</strong>
          {stats.lastError && <span style={{ color: 'var(--danger)', marginLeft: '0.5rem' }}>({stats.lastError})</span>}
        </div>
      </div>

      <div style={{ display: 'flex', flexWrap: 'wrap', gap: '0.5rem' }}>
        <button type="button" className="btn btn-sm btn-danger" onClick={injectSyntheticOverlay}>
          Inject synthetic overlay
        </button>
        <button type="button" className="btn btn-sm" onClick={triggerBenignToast}>
          Benign DOM change
        </button>
        <button type="button" className="btn btn-sm" onClick={injectIframeOverlay}>
          Inject iframe overlay
        </button>
        <button type="button" className="btn btn-sm" onClick={tamperProtectedElement}>
          Tamper protected element
        </button>
        <button type="button" className="btn btn-sm" onClick={simulateTabHidden8s}>
          Simulate tab hidden 8s
        </button>
        <button type="button" className="btn btn-sm" onClick={restoreExamDom}>
          <RotateCcw size={13} aria-hidden="true" />
          <span>Restore view</span>
        </button>
      </div>

      {lastAction && (
        <p style={{ margin: '0.65rem 0 0', fontSize: '0.82rem', color: 'var(--text-muted)' }}>
          {lastAction}
        </p>
      )}
      {toastMessage && (
        <div className="alert alert-success" style={{ marginTop: '0.65rem', marginBottom: 0 }}>
          {toastMessage}
        </div>
      )}
    </aside>
  );
}

import { Check, Copy, X } from 'lucide-react';
import { useMemo, useState } from 'react';
import {
  type AnimationState,
  generateGeckoLibAnimationJson,
} from '../animation/wingKinematics';

interface KeyframeModalProps {
  open: boolean;
  initialState: AnimationState;
  onClose: () => void;
}

const TABS: { id: AnimationState; label: string }[] = [
  { id: 'idle', label: 'Idle' },
  { id: 'move', label: 'Déplacement' },
  { id: 'air', label: 'Dans les airs' },
];

export function KeyframeModal({ open, initialState, onClose }: KeyframeModalProps) {
  const [selectedTab, setSelectedTab] = useState<AnimationState>(initialState);
  const [copied, setCopied] = useState(false);

  const jsonText = useMemo(
    () => generateGeckoLibAnimationJson(selectedTab),
    [selectedTab],
  );

  if (!open) return null;

  const handleCopy = async () => {
    try {
      await navigator.clipboard.writeText(jsonText);
      setCopied(true);
      window.setTimeout(() => setCopied(false), 1800);
    } catch {
      setCopied(false);
    }
  };

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-labelledby="keyframe-modal-title"
      className="fixed inset-0 z-40 flex items-center justify-center bg-black/70 p-4"
    >
      <div className="w-full max-w-2xl rounded-xl bg-slate-950 border border-white/15 shadow-2xl overflow-hidden flex flex-col max-h-[82vh]">
        <div className="flex items-center justify-between px-5 py-3.5 border-b border-white/10">
          <div>
            <h2 id="keyframe-modal-title" className="font-display text-base font-semibold text-white">
              Courbes d’animation Eagle (GeckoLib / Blockbench JSON)
            </h2>
            <p className="text-xs text-slate-400 mt-0.5">
              Rotations échantillonnées des 3 articulations d’ailes (épaule, coude, poignet) pour JJKCRAFT
            </p>
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="Fermer la fenêtre des keyframes"
            className="p-1.5 rounded-lg text-slate-400 hover:text-white hover:bg-white/10 transition-colors cursor-pointer"
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        <div className="flex items-center justify-between gap-3 px-5 py-2.5 bg-slate-900/70 border-b border-white/10">
          <div className="flex items-center gap-1">
            {TABS.map((t) => (
              <button
                key={t.id}
                type="button"
                onClick={() => setSelectedTab(t.id)}
                className={`px-3 py-1.5 rounded-md text-xs font-medium transition-colors cursor-pointer whitespace-nowrap ${
                  selectedTab === t.id
                    ? 'bg-amber-500 text-slate-950 font-semibold'
                    : 'text-slate-300 hover:text-white hover:bg-white/5'
                }`}
              >
                {t.label}
              </button>
            ))}
          </div>

          <button
            type="button"
            onClick={handleCopy}
            className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-md text-xs font-medium bg-slate-800 hover:bg-slate-700 text-slate-100 transition-colors cursor-pointer whitespace-nowrap"
          >
            {copied ? (
              <>
                <Check className="w-3.5 h-3.5 text-emerald-400" aria-hidden="true" />
                <span>Copié</span>
              </>
            ) : (
              <>
                <Copy className="w-3.5 h-3.5 text-amber-400" aria-hidden="true" />
                <span>Copier JSON</span>
              </>
            )}
          </button>
        </div>

        <pre className="p-4 overflow-auto text-xs leading-relaxed text-amber-100/90 font-mono-tabular bg-slate-950 flex-1">
          {jsonText}
        </pre>
      </div>
    </div>
  );
}

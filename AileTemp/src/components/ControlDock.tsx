import {
  ChevronDown,
  ChevronUp,
  Code2,
  Feather,
  Gamepad2,
  Layers,
  Pause,
  Play,
  Video,
} from 'lucide-react';
import type { AnimationState, CameraPreset, ControlMode } from '../animation/wingKinematics';
import type { WingTextureVariant } from '../scene/minecraftWingsBuilder';

interface ControlDockProps {
  animationState: AnimationState;
  liveSandboxState: AnimationState;
  wingVariant: WingTextureVariant;
  controlMode: ControlMode;
  isPlaying: boolean;
  speedMultiplier: number;
  cameraPreset: CameraPreset;
  collapsed: boolean;
  onSelectAnimation: (state: AnimationState) => void;
  onSelectVariant: (variant: WingTextureVariant) => void;
  onSelectSandbox: () => void;
  onTogglePlay: () => void;
  onSelectSpeed: (speed: number) => void;
  onSelectCamera: (preset: CameraPreset) => void;
  onToggleCollapse: () => void;
  onOpenKeyframes: () => void;
}

const ANIM_BUTTONS: { id: AnimationState; label: string }[] = [
  { id: 'idle', label: 'Idle' },
  { id: 'move', label: 'Déplacement' },
  { id: 'air', label: 'Dans les airs' },
];

const CAMERA_BUTTONS: { id: CameraPreset; label: string }[] = [
  { id: 'back', label: 'Dos' },
  { id: 'front', label: 'Face' },
  { id: 'threeQuarter', label: '3/4' },
  { id: 'side', label: 'Profil' },
];

const SPEEDS = [0.5, 1, 1.5];

export function ControlDock({
  animationState,
  liveSandboxState,
  wingVariant,
  controlMode,
  isPlaying,
  speedMultiplier,
  cameraPreset,
  collapsed,
  onSelectAnimation,
  onSelectVariant,
  onSelectSandbox,
  onTogglePlay,
  onSelectSpeed,
  onSelectCamera,
  onToggleCollapse,
  onOpenKeyframes,
}: ControlDockProps) {
  const activeAnimLabel =
    controlMode === 'sandbox'
      ? liveSandboxState === 'air'
        ? 'Vol aérien'
        : liveSandboxState === 'move'
          ? 'Course'
          : 'Idle'
      : ANIM_BUTTONS.find((b) => b.id === animationState)?.label ?? 'Idle';

  return (
    <div
      className="fixed bottom-4 left-1/2 -translate-x-1/2 z-20 flex flex-col items-center pointer-events-none"
      style={{ maxWidth: 'min(1200px, 96vw)' }}
    >
      {/* Collapse / Expand toggle tab */}
      <button
        type="button"
        onClick={onToggleCollapse}
        aria-expanded={!collapsed}
        aria-label={collapsed ? 'Afficher les contrôles' : 'Masquer les contrôles'}
        className="pointer-events-auto mb-1.5 inline-flex items-center gap-1.5 px-3 py-1 rounded-t-lg text-xs font-medium text-slate-200 bg-slate-950/90 border border-white/15 hover:bg-slate-900 transition-colors cursor-pointer whitespace-nowrap shrink-0 focus-visible:outline-2 focus-visible:outline-amber-400"
      >
        {collapsed ? (
          <>
            <ChevronUp className="w-3.5 h-3.5 text-amber-400" aria-hidden="true" />
            <span>Afficher les contrôles (H)</span>
          </>
        ) : (
          <>
            <ChevronDown className="w-3.5 h-3.5 text-amber-400" aria-hidden="true" />
            <span>Masquer (H)</span>
          </>
        )}
      </button>

      {/* Main Dock Bar (no backdrop-filter over WebGL canvas) */}
      <div
        className={`pointer-events-auto w-full rounded-xl bg-slate-950/92 border border-white/15 shadow-2xl transition-transform duration-200 ease-out ${
          collapsed ? 'translate-y-[140%] opacity-0 pointer-events-none h-0 overflow-hidden' : 'translate-y-0 opacity-100 px-3 py-2'
        }`}
      >
        <div className="flex flex-wrap xl:flex-nowrap items-center justify-between gap-2">
          {/* Animation Mode Segmented Group */}
          <div className="flex items-center gap-1 bg-slate-900 p-1 rounded-lg border border-white/10">
            <Feather className="w-3.5 h-3.5 text-red-400 ml-1.5 mr-1 shrink-0" aria-hidden="true" />
            {ANIM_BUTTONS.map((btn) => {
              const active = controlMode === 'showcase' && animationState === btn.id;
              return (
                <button
                  key={btn.id}
                  type="button"
                  onClick={() => onSelectAnimation(btn.id)}
                  aria-pressed={active}
                  className={`px-2.5 py-1.5 rounded-md text-xs font-semibold transition-colors cursor-pointer whitespace-nowrap shrink-0 focus-visible:outline-2 focus-visible:outline-red-400 ${
                    active
                      ? 'bg-red-600 text-white'
                      : 'text-slate-300 hover:text-white hover:bg-white/5'
                  }`}
                >
                  {btn.label}
                </button>
              );
            })}
            <button
              type="button"
              onClick={onSelectSandbox}
              aria-pressed={controlMode === 'sandbox'}
              className={`inline-flex items-center gap-1.5 px-2.5 py-1.5 rounded-md text-xs font-semibold transition-colors cursor-pointer whitespace-nowrap shrink-0 focus-visible:outline-2 focus-visible:outline-red-400 ${
                controlMode === 'sandbox'
                  ? 'bg-red-600 text-white'
                  : 'text-slate-300 hover:text-white hover:bg-white/5'
              }`}
            >
              <Gamepad2 className="w-3.5 h-3.5" aria-hidden="true" />
              <span>Libre (ZQSD)</span>
            </button>
          </div>

          {/* Wing Texture Variant Switcher (User's 2 attached PNGs) */}
          <div className="flex items-center gap-1 bg-slate-900 p-1 rounded-lg border border-white/10">
            <Layers className="w-3.5 h-3.5 text-slate-400 ml-1.5 mr-0.5 shrink-0" aria-hidden="true" />
            <button
              type="button"
              onClick={() => onSelectVariant('v2')}
              aria-pressed={wingVariant === 'v2'}
              className={`px-2.5 py-1 rounded-md text-xs font-medium transition-colors cursor-pointer whitespace-nowrap shrink-0 ${
                wingVariant === 'v2'
                  ? 'bg-slate-700 text-white'
                  : 'text-slate-400 hover:text-slate-200'
              }`}
            >
              Texture 2
            </button>
            <button
              type="button"
              onClick={() => onSelectVariant('v1')}
              aria-pressed={wingVariant === 'v1'}
              className={`px-2.5 py-1 rounded-md text-xs font-medium transition-colors cursor-pointer whitespace-nowrap shrink-0 ${
                wingVariant === 'v1'
                  ? 'bg-slate-700 text-white'
                  : 'text-slate-400 hover:text-slate-200'
              }`}
            >
              Texture 1
            </button>
          </div>

          {/* Playback Speed & Play/Pause */}
          <div className="flex items-center gap-1 bg-slate-900 p-1 rounded-lg border border-white/10">
            <button
              type="button"
              onClick={onTogglePlay}
              aria-label={isPlaying ? 'Mettre en pause' : 'Lire'}
              className="inline-flex items-center justify-center w-7 h-7 rounded-md bg-slate-800 hover:bg-slate-700 text-slate-100 transition-colors cursor-pointer shrink-0"
            >
              {isPlaying ? <Pause className="w-3.5 h-3.5" /> : <Play className="w-3.5 h-3.5" />}
            </button>
            {SPEEDS.map((sp) => (
              <button
                key={sp}
                type="button"
                onClick={() => onSelectSpeed(sp)}
                aria-pressed={speedMultiplier === sp}
                className={`px-2 py-1 rounded-md text-xs font-mono-tabular font-medium transition-colors cursor-pointer whitespace-nowrap shrink-0 ${
                  speedMultiplier === sp
                    ? 'bg-slate-700 text-red-300'
                    : 'text-slate-400 hover:text-slate-200'
                }`}
              >
                {sp}×
              </button>
            ))}
          </div>

          {/* Camera Angles */}
          <div className="flex items-center gap-1 bg-slate-900 p-1 rounded-lg border border-white/10">
            <Video className="w-3.5 h-3.5 text-slate-400 ml-1.5 mr-0.5 shrink-0" aria-hidden="true" />
            {CAMERA_BUTTONS.map((cam) => {
              const active = cameraPreset === cam.id;
              return (
                <button
                  key={cam.id}
                  type="button"
                  onClick={() => onSelectCamera(cam.id)}
                  className={`px-2 py-1 rounded-md text-xs font-medium transition-colors cursor-pointer whitespace-nowrap shrink-0 ${
                    active
                      ? 'bg-slate-700 text-white'
                      : 'text-slate-300 hover:text-white hover:bg-white/5'
                  }`}
                >
                  {cam.label}
                </button>
              );
            })}
          </div>

          {/* Keyframes / JJKCRAFT Export */}
          <button
            type="button"
            onClick={onOpenKeyframes}
            className="inline-flex items-center gap-1.5 px-2.5 py-1.5 rounded-lg text-xs font-medium text-slate-200 bg-slate-900 border border-white/15 hover:bg-slate-800 transition-colors cursor-pointer whitespace-nowrap shrink-0"
          >
            <Code2 className="w-3.5 h-3.5 text-red-400" aria-hidden="true" />
            <span>Keyframes JSON</span>
          </button>
        </div>

        {/* Contextual 1-line Sandbox Control Guide */}
        {controlMode === 'sandbox' && (
          <div className="mt-2 pt-2 border-t border-white/10 flex items-center justify-between gap-4 text-xs text-slate-300">
            <span>ZQSD / WASD / Flèches : Se déplacer · Espace : Sauter / Voler · Souris : Tourner la caméra</span>
            <span className="font-medium text-red-300 whitespace-nowrap shrink-0">
              État actuel : {activeAnimLabel}
            </span>
          </div>
        )}
      </div>
    </div>
  );
}

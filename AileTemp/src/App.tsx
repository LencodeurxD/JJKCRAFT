import { useEffect, useState } from 'react';
import type {
  AnimationState,
  CameraPreset,
  ControlMode,
} from './animation/wingKinematics';
import { ControlDock } from './components/ControlDock';
import { EagleViewport } from './components/EagleViewport';
import { KeyframeModal } from './components/KeyframeModal';
import type { WingTextureVariant } from './scene/minecraftWingsBuilder';

const STATE_DISPLAY_NAME: Record<AnimationState, string> = {
  idle: 'Idle (Repos)',
  move: 'Déplacement (Course)',
  air: 'Dans les airs (Vol)',
};

export default function App() {
  const [animationState, setAnimationState] = useState<AnimationState>('idle');
  const [liveSandboxState, setLiveSandboxState] = useState<AnimationState>('idle');
  const [wingVariant, setWingVariant] = useState<WingTextureVariant>('v2');
  const [controlMode, setControlMode] = useState<ControlMode>('showcase');
  const [isPlaying, setIsPlaying] = useState(true);
  const [speedMultiplier, setSpeedMultiplier] = useState(1);
  const [cameraPreset, setCameraPreset] = useState<CameraPreset>('back');
  const [cameraPresetTrigger, setCameraPresetTrigger] = useState(0);
  const [dockCollapsed, setDockCollapsed] = useState(false);
  const [keyframeModalOpen, setKeyframeModalOpen] = useState(false);

  const effectiveState = controlMode === 'sandbox' ? liveSandboxState : animationState;

  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'h' || e.key === 'H') {
        if (
          document.activeElement?.tagName !== 'INPUT' &&
          document.activeElement?.tagName !== 'TEXTAREA'
        ) {
          setDockCollapsed((prev) => !prev);
        }
      } else if (e.key === 'Escape' && keyframeModalOpen) {
        setKeyframeModalOpen(false);
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [keyframeModalOpen]);

  const handleSelectAnimation = (next: AnimationState) => {
    setControlMode('showcase');
    setAnimationState(next);
    if (next === 'idle' || next === 'move' || next === 'air') {
      setCameraPreset('back');
      setCameraPresetTrigger((n) => n + 1);
    }
  };

  const handleSelectCamera = (preset: CameraPreset) => {
    setCameraPreset(preset);
    setCameraPresetTrigger((n) => n + 1);
  };

  return (
    <main
      className="relative w-full h-full overflow-hidden bg-slate-950"
      data-anim-state={effectiveState}
      data-wing-variant={wingVariant}
      data-control-mode={controlMode}
      data-playing={isPlaying ? 'true' : 'false'}
    >
      {/* Full-bleed unobstructed 3D WebGL viewport */}
      <EagleViewport
        animationState={animationState}
        wingVariant={wingVariant}
        controlMode={controlMode}
        isPlaying={isPlaying}
        speedMultiplier={speedMultiplier}
        cameraPreset={cameraPreset}
        cameraPresetTrigger={cameraPresetTrigger}
        onLiveStateChange={setLiveSandboxState}
      />

      {/* Minimal Top-Left Header Badge */}
      <header className="pointer-events-none fixed top-4 left-5 z-10 flex flex-col gap-0.5 bg-slate-950/85 border border-white/10 rounded-xl px-4 py-2.5">
        <h1 className="font-display text-lg font-semibold tracking-tight text-white leading-tight">
          Eagle · Red Feathered Wings
        </h1>
        <p className="text-xs text-slate-300 flex items-center gap-1.5">
          <span>{wingVariant === 'v2' ? 'red_feathered_wings_2.png' : 'red_feathered_wings.png'}</span>
          <span aria-hidden="true">·</span>
          <span data-testid="active-state-label" className="text-red-300 font-medium">
            {STATE_DISPLAY_NAME[effectiveState]}
          </span>
        </p>
      </header>

      {/* Unified Collapsible Bottom Control Dock */}
      <ControlDock
        animationState={animationState}
        liveSandboxState={liveSandboxState}
        wingVariant={wingVariant}
        controlMode={controlMode}
        isPlaying={isPlaying}
        speedMultiplier={speedMultiplier}
        cameraPreset={cameraPreset}
        collapsed={dockCollapsed}
        onSelectAnimation={handleSelectAnimation}
        onSelectVariant={setWingVariant}
        onSelectSandbox={() => {
          setControlMode('sandbox');
          setCameraPreset('threeQuarter');
          setCameraPresetTrigger((n) => n + 1);
        }}
        onTogglePlay={() => setIsPlaying((p) => !p)}
        onSelectSpeed={setSpeedMultiplier}
        onSelectCamera={handleSelectCamera}
        onToggleCollapse={() => setDockCollapsed((c) => !c)}
        onOpenKeyframes={() => setKeyframeModalOpen(true)}
      />

      {/* Keyframes / JJKCRAFT Export Modal */}
      <KeyframeModal
        open={keyframeModalOpen}
        initialState={effectiveState}
        onClose={() => setKeyframeModalOpen(false)}
      />
    </main>
  );
}

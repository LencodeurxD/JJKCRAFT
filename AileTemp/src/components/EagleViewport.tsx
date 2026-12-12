import { useEffect, useRef, useState } from 'react';
import * as THREE from 'three';
import { OrbitControls } from 'three/addons/controls/OrbitControls.js';
import { RoomEnvironment } from 'three/addons/environments/RoomEnvironment.js';
import {
  type AnimationState,
  type CameraPreset,
  type ControlMode,
  computeStateWeights,
  evaluateBlendedPose,
} from '../animation/wingKinematics';
import { buildEagleCharacter, type EagleCharacterRig } from '../scene/characterBuilder';
import { buildStylizedEnvironment } from '../scene/environmentBuilder';
import { createEagleParticles } from '../scene/featherParticles';
import type { WingTextureVariant } from '../scene/minecraftWingsBuilder';
import { createProceduralTextures } from '../scene/proceduralTextures';

export interface EagleViewportProps {
  animationState: AnimationState;
  wingVariant: WingTextureVariant;
  controlMode: ControlMode;
  isPlaying: boolean;
  speedMultiplier: number;
  cameraPreset: CameraPreset;
  cameraPresetTrigger: number;
  onLiveStateChange?: (liveState: AnimationState) => void;
}

const CAMERA_PRESETS: Record<CameraPreset, { pos: [number, number, number]; target: [number, number, number] }> = {
  back: { pos: [0, 2.05, -4.85], target: [0, 1.32, 0] },
  front: { pos: [0, 2.05, 4.95], target: [0, 1.38, 0] },
  threeQuarter: { pos: [3.2, 2.75, -3.75], target: [0, 1.38, 0] },
  side: { pos: [4.8, 1.95, 0.25], target: [0, 1.32, 0] },
};

// Reusable scratch vectors (zero allocations inside render loop)
const _camGoalPos = new THREE.Vector3();
const _camGoalTarget = new THREE.Vector3();
const _camDelta = new THREE.Vector3();
const _moveDir = new THREE.Vector3();
const _forward = new THREE.Vector3();
const _right = new THREE.Vector3();
const _charPos = new THREE.Vector3();

function detectSoftwareWebGL(): boolean {
  try {
    const canvas = document.createElement('canvas');
    const gl = canvas.getContext('webgl2');
    if (!gl) return true;
    const ext = gl.getExtension('WEBGL_debug_renderer_info');
    const param = ext ? ext.UNMASKED_RENDERER_WEBGL : gl.RENDERER;
    const gpu = String(gl.getParameter(param));
    gl.getExtension('WEBGL_lose_context')?.loseContext();
    return /SwiftShader|llvmpipe|softpipe|Software|Basic Render/i.test(gpu);
  } catch {
    return true;
  }
}

export function EagleViewport({
  animationState,
  wingVariant,
  controlMode,
  isPlaying,
  speedMultiplier,
  cameraPreset,
  cameraPresetTrigger,
  onLiveStateChange,
}: EagleViewportProps) {
  const mountRef = useRef<HTMLDivElement>(null);
  const [contextLost, setContextLost] = useState(false);

  // Store reactive React props in refs so WebGL mount runs strictly once
  const propsRef = useRef({
    animationState,
    wingVariant,
    controlMode,
    isPlaying,
    speedMultiplier,
    onLiveStateChange,
  });
  propsRef.current = {
    animationState,
    wingVariant,
    controlMode,
    isPlaying,
    speedMultiplier,
    onLiveStateChange,
  };

  const characterRef = useRef<EagleCharacterRig | null>(null);

  useEffect(() => {
    characterRef.current?.wings.setVariant(wingVariant);
  }, [wingVariant]);

  const presetGoalRef = useRef<{
    active: boolean;
    preset: CameraPreset;
  }>({
    active: true,
    preset: cameraPreset,
  });

  useEffect(() => {
    presetGoalRef.current = { active: true, preset: cameraPreset };
  }, [cameraPreset, cameraPresetTrigger]);

  useEffect(() => {
    const container = mountRef.current;
    if (!container) return;

    const isSoftwareGl = detectSoftwareWebGL();

    const renderer = new THREE.WebGLRenderer({
      antialias: !isSoftwareGl,
      powerPreference: 'high-performance',
    });
    renderer.outputColorSpace = THREE.SRGBColorSpace;
    renderer.toneMapping = THREE.ACESFilmicToneMapping;
    renderer.toneMappingExposure = 1.08;
    renderer.setPixelRatio(isSoftwareGl ? 1 : Math.min(window.devicePixelRatio, 2));
    renderer.shadowMap.enabled = !isSoftwareGl;
    renderer.shadowMap.type = THREE.PCFSoftShadowMap;
    renderer.setSize(container.clientWidth || window.innerWidth, container.clientHeight || window.innerHeight);

    container.appendChild(renderer.domElement);

    const handleContextLost = (e: Event) => {
      e.preventDefault();
      setContextLost(true);
    };
    const handleContextRestored = () => {
      setContextLost(false);
    };
    renderer.domElement.addEventListener('webglcontextlost', handleContextLost);
    renderer.domElement.addEventListener('webglcontextrestored', handleContextRestored);

    const scene = new THREE.Scene();
    const camera = new THREE.PerspectiveCamera(
      46,
      (container.clientWidth || window.innerWidth) / (container.clientHeight || window.innerHeight),
      0.1,
      450,
    );

    const initialPreset = CAMERA_PRESETS[cameraPreset];
    camera.position.set(...initialPreset.pos);

    const controls = new OrbitControls(camera, renderer.domElement);
    controls.target.set(...initialPreset.target);
    controls.enableDamping = !isSoftwareGl;
    controls.dampingFactor = 0.08;
    controls.minDistance = 2.0;
    controls.maxDistance = 12.0;
    controls.maxPolarAngle = Math.PI * 0.52;
    controls.minPolarAngle = 0.15;
    controls.enablePan = false;

    controls.addEventListener('start', () => {
      presetGoalRef.current.active = false;
    });

    // Studio IBL reflections via RoomEnvironment
    const pmremGenerator = new THREE.PMREMGenerator(renderer);
    const roomEnv = new RoomEnvironment();
    const envTarget = pmremGenerator.fromScene(roomEnv, 0.04);
    scene.environment = envTarget.texture;
    roomEnv.dispose();
    pmremGenerator.dispose();

    const maxAnisotropy = renderer.capabilities.getMaxAnisotropy();
    const textures = createProceduralTextures(maxAnisotropy);
    const env = buildStylizedEnvironment(scene, textures, isSoftwareGl);
    const particles = createEagleParticles();
    scene.add(particles.group);

    // Keyboard input for Sandbox (ZQSD / WASD / Arrows / Space)
    const keys: Record<string, boolean> = {};
    const onKeyDown = (e: KeyboardEvent) => {
      if (['ArrowUp', 'ArrowDown', 'ArrowLeft', 'ArrowRight', 'Space'].includes(e.code)) {
        if (propsRef.current.controlMode === 'sandbox') {
          e.preventDefault();
        }
      }
      keys[e.code] = true;
    };
    const onKeyUp = (e: KeyboardEvent) => {
      keys[e.code] = false;
    };
    window.addEventListener('keydown', onKeyDown);
    window.addEventListener('keyup', onKeyUp);

    const onResize = () => {
      if (!container) return;
      const w = container.clientWidth || window.innerWidth;
      const h = container.clientHeight || window.innerHeight;
      camera.aspect = w / h;
      camera.updateProjectionMatrix();
      renderer.setSize(w, h);
    };
    window.addEventListener('resize', onResize);

    let frameId = 0;
    let disposed = false;
    let lastNow = performance.now();
    let animClock = 0;
    let weights: Record<AnimationState, number> = { idle: 1, move: 0, air: 0 };
    let lastReportedSandboxState: AnimationState = 'idle';

    let playerX = 0;
    let playerZ = 0;
    let playerYaw = 0;
    let playerAirY = 0;
    let playerVelY = 0;

    function afterDraw(cb: () => void) {
      if (disposed) return;
      const gl = renderer.getContext() as WebGL2RenderingContext;
      const sync = gl.fenceSync(gl.SYNC_GPU_COMMANDS_COMPLETE, 0);
      gl.flush();
      const poll = () => {
        if (disposed) {
          if (sync) gl.deleteSync(sync);
          return;
        }
        const state = sync && gl.getSyncParameter(sync, gl.SYNC_STATUS);
        if (state === gl.UNSIGNALED) {
          frameId = window.setTimeout(poll, 5);
        } else {
          if (sync) gl.deleteSync(sync);
          frameId = window.setTimeout(cb, 80);
        }
      };
      frameId = window.setTimeout(poll, 5);
    }

    function startLoop(character: EagleCharacterRig) {
      function tick() {
        if (disposed) return;
        const now = performance.now();
        const rawDt = Math.min((now - lastNow) / 1000, 0.08);
        lastNow = now;

        const {
          animationState: targetShowcaseState,
          controlMode: mode,
          isPlaying: playing,
          speedMultiplier: speed,
          onLiveStateChange: reportLiveState,
        } = propsRef.current;

        const effectiveDt = playing ? rawDt * speed : 0;
        animClock += effectiveDt;

        let activeTargetState: AnimationState = targetShowcaseState;

        if (mode === 'sandbox') {
          const forwardInput =
            (keys['KeyW'] || keys['KeyZ'] || keys['ArrowUp'] ? 1 : 0) -
            (keys['KeyS'] || keys['ArrowDown'] ? 1 : 0);
          const strafeInput =
            (keys['KeyD'] || keys['ArrowRight'] ? 1 : 0) -
            (keys['KeyA'] || keys['KeyQ'] || keys['ArrowLeft'] ? 1 : 0);

          const isFlyPressed = Boolean(keys['Space']);

          camera.getWorldDirection(_forward);
          _forward.y = 0;
          if (_forward.lengthSq() > 0.0001) _forward.normalize();
          else _forward.set(0, 0, 1);

          _right.crossVectors(_forward, THREE.Object3D.DEFAULT_UP).normalize();

          _moveDir.set(0, 0, 0);
          _moveDir.addScaledVector(_forward, forwardInput);
          _moveDir.addScaledVector(_right, strafeInput);

          const isMoving = _moveDir.lengthSq() > 0.01;
          if (isMoving) {
            _moveDir.normalize();
            const moveSpeed = isFlyPressed || playerAirY > 0.15 ? 7.2 : 4.8;
            playerX += _moveDir.x * moveSpeed * rawDt;
            playerZ += _moveDir.z * moveSpeed * rawDt;

            const dist = Math.hypot(playerX, playerZ);
            if (dist > env.islandRadius) {
              const clampScale = env.islandRadius / dist;
              playerX *= clampScale;
              playerZ *= clampScale;
            }

            const targetYaw = Math.atan2(_moveDir.x, _moveDir.z);
            let diff = targetYaw - playerYaw;
            while (diff > Math.PI) diff -= Math.PI * 2;
            while (diff < -Math.PI) diff += Math.PI * 2;
            playerYaw += diff * (1 - Math.exp(-12 * rawDt));

            _camDelta.set(
              playerX - character.root.position.x,
              0,
              playerZ - character.root.position.z,
            );
            camera.position.add(_camDelta);
            controls.target.add(_camDelta);
          }

          if (isFlyPressed) {
            playerVelY += (4.8 - playerVelY) * (1 - Math.exp(-6 * rawDt));
            playerAirY = Math.min(playerAirY + playerVelY * rawDt, 4.5);
          } else {
            playerVelY -= 12.0 * rawDt;
            playerAirY = Math.max(0, playerAirY + playerVelY * rawDt);
            if (playerAirY <= 0.001) {
              playerAirY = 0;
              playerVelY = 0;
            }
          }

          character.root.position.set(playerX, playerAirY, playerZ);
          character.root.rotation.y = playerYaw;

          if (isFlyPressed || playerAirY > 0.15) {
            activeTargetState = 'air';
          } else if (isMoving) {
            activeTargetState = 'move';
          } else {
            activeTargetState = 'idle';
          }

          if (activeTargetState !== lastReportedSandboxState) {
            lastReportedSandboxState = activeTargetState;
            reportLiveState?.(activeTargetState);
          }
        } else {
          const returnAlpha = 1 - Math.exp(-8 * rawDt);
          playerX = THREE.MathUtils.lerp(playerX, 0, returnAlpha);
          playerZ = THREE.MathUtils.lerp(playerZ, 0, returnAlpha);
          playerAirY = THREE.MathUtils.lerp(playerAirY, 0, returnAlpha);
          playerYaw = THREE.MathUtils.lerp(playerYaw, 0, returnAlpha);
          character.root.position.set(playerX, playerAirY, playerZ);
          character.root.rotation.y = playerYaw;
          lastReportedSandboxState = targetShowcaseState;
        }

        weights = computeStateWeights(weights, activeTargetState, rawDt, 9.0);
        const pose = evaluateBlendedPose(weights, animClock);
        character.applyPose(pose);

        _charPos.set(
          character.root.position.x,
          character.root.position.y + pose.bodyBobY,
          character.root.position.z,
        );
        particles.update(effectiveDt || rawDt * 0.25, _charPos, pose.airVfxIntensity);

        if (presetGoalRef.current.active) {
          const cfg = CAMERA_PRESETS[presetGoalRef.current.preset];
          const liftY = activeTargetState === 'air' ? 0.55 : 0;
          _camGoalPos.set(
            character.root.position.x + cfg.pos[0],
            character.root.position.y + cfg.pos[1] + liftY,
            character.root.position.z + cfg.pos[2],
          );
          _camGoalTarget.set(
            character.root.position.x + cfg.target[0],
            character.root.position.y + cfg.target[1] + liftY,
            character.root.position.z + cfg.target[2],
          );
          const camAlpha = 1 - Math.exp(-6.5 * rawDt);
          camera.position.lerp(_camGoalPos, camAlpha);
          controls.target.lerp(_camGoalTarget, camAlpha);
          if (camera.position.distanceTo(_camGoalPos) < 0.015) {
            presetGoalRef.current.active = false;
          }
        }

        controls.update();
        renderer.render(scene, camera);

        if (isSoftwareGl) {
          afterDraw(tick);
        } else {
          frameId = requestAnimationFrame(tick);
        }
      }

      tick();
    }

    buildEagleCharacter(textures).then((character) => {
      if (disposed) {
        character.dispose();
        return;
      }
      characterRef.current = character;
      character.wings.setVariant(propsRef.current.wingVariant);
      scene.add(character.root);
      if (!isSoftwareGl) {
        renderer.compile(scene, camera);
      }
      lastNow = performance.now();
      startLoop(character);
    });

    return () => {
      disposed = true;
      cancelAnimationFrame(frameId);
      clearTimeout(frameId);
      window.removeEventListener('keydown', onKeyDown);
      window.removeEventListener('keyup', onKeyUp);
      window.removeEventListener('resize', onResize);
      renderer.domElement.removeEventListener('webglcontextlost', handleContextLost);
      renderer.domElement.removeEventListener('webglcontextrestored', handleContextRestored);
      controls.dispose();
      characterRef.current?.dispose();
      characterRef.current = null;
      particles.dispose();
      env.dispose();
      textures.dispose();
      envTarget.dispose();
      renderer.dispose();
      if (renderer.domElement.parentNode === container) {
        container.removeChild(renderer.domElement);
      }
    };
  }, []);

  if (contextLost) {
    return (
      <div className="w-full h-full flex items-center justify-center bg-slate-950 text-slate-200">
        <div className="text-center space-y-2 p-6">
          <p className="font-display text-lg font-semibold">Contexte WebGL interrompu</p>
          <p className="text-sm text-slate-400">Rechargement du moteur 3D en cours…</p>
        </div>
      </div>
    );
  }

  return (
    <div
      ref={mountRef}
      data-testid="eagle-canvas-container"
      className="w-full h-full relative"
    />
  );
}

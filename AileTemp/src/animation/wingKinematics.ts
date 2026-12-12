export type AnimationState = 'idle' | 'move' | 'air';

export type ControlMode = 'showcase' | 'sandbox';

export type CameraPreset = 'back' | 'front' | 'threeQuarter' | 'side';

export interface EulerAngles {
  rx: number;
  ry: number;
  rz: number;
}

export interface WingPose {
  /** Shoulder / root joint attached to upper back */
  shoulder: EulerAngles;
  /** Elbow / mid-wing arch joint */
  elbow: EulerAngles;
  /** Wrist / outer primary feather fan pivot */
  wrist: EulerAngles;
  /** Feather fan spread ratio (0 = tightly folded, 1 = full eagle spread) */
  featherFan: number;
  /** Subtle aerodynamic upward tip curl in radians */
  tipCurl: number;
}

export interface CharacterPose {
  bodyBobY: number;
  torsoPitchX: number;
  torsoYawY: number;
  torsoRollZ: number;
  headPitchX: number;
  headYawY: number;
  leftArm: EulerAngles;
  rightArm: EulerAngles;
  leftLeg: EulerAngles;
  rightLeg: EulerAngles;
  /** Canonical right-side wing angles (mirrored automatically for left side) */
  wing: WingPose;
  /** Particle intensity 0..1 for golden eagle feathers & embers */
  airVfxIntensity: number;
}

const TAU = Math.PI * 2;

export function lerp(a: number, b: number, t: number): number {
  return a + (b - a) * t;
}

export function clamp(v: number, min: number, max: number): number {
  return Math.max(min, Math.min(max, v));
}

export function lerpEuler(a: EulerAngles, b: EulerAngles, t: number): EulerAngles {
  return {
    rx: lerp(a.rx, b.rx, t),
    ry: lerp(a.ry, b.ry, t),
    rz: lerp(a.rz, b.rz, t),
  };
}

export function blendWingPoses(a: WingPose, b: WingPose, t: number): WingPose {
  return {
    shoulder: lerpEuler(a.shoulder, b.shoulder, t),
    elbow: lerpEuler(a.elbow, b.elbow, t),
    wrist: lerpEuler(a.wrist, b.wrist, t),
    featherFan: lerp(a.featherFan, b.featherFan, t),
    tipCurl: lerp(a.tipCurl, b.tipCurl, t),
  };
}

export function blendCharacterPoses(
  a: CharacterPose,
  b: CharacterPose,
  t: number,
): CharacterPose {
  const k = clamp(t, 0, 1);
  return {
    bodyBobY: lerp(a.bodyBobY, b.bodyBobY, k),
    torsoPitchX: lerp(a.torsoPitchX, b.torsoPitchX, k),
    torsoYawY: lerp(a.torsoYawY, b.torsoYawY, k),
    torsoRollZ: lerp(a.torsoRollZ, b.torsoRollZ, k),
    headPitchX: lerp(a.headPitchX, b.headPitchX, k),
    headYawY: lerp(a.headYawY, b.headYawY, k),
    leftArm: lerpEuler(a.leftArm, b.leftArm, k),
    rightArm: lerpEuler(a.rightArm, b.rightArm, k),
    leftLeg: lerpEuler(a.leftLeg, b.leftLeg, k),
    rightLeg: lerpEuler(a.rightLeg, b.rightLeg, k),
    wing: blendWingPoses(a.wing, b.wing, k),
    airVfxIntensity: lerp(a.airVfxIntensity, b.airVfxIntensity, k),
  };
}

interface WingKeyframe {
  u: number; // normalized cycle position 0..1
  shoulder: EulerAngles;
  elbow: EulerAngles;
  wrist: EulerAngles;
  featherFan: number;
  tipCurl: number;
  bobOffset?: number;
}

/** Duree d'un battement complet en vol (mesuree dans la video : ~1,3 s entre deux battements). */
export const AIR_LOOP_DURATION = 1.3;

/**
 * Interpolation cubique "monotone" et periodique (PCHIP) : passe exactement par chaque pose cle,
 * sans arret a chaque pose et sans depasser les valeurs (pas de rebond parasite).
 */
function periodicPchip(xs: number[], ys: number[], u: number): number {
  const n = xs.length;
  const dx = (i: number) => (i === n - 1 ? 1 - xs[n - 1] + xs[0] : xs[i + 1] - xs[i]);
  const slope = (i: number) => (ys[(i + 1) % n] - ys[i]) / dx(i);
  const tangent = (i: number) => {
    const iPrev = (i - 1 + n) % n;
    const sPrev = slope(iPrev);
    const sNext = slope(i);
    if (sPrev * sNext <= 0) return 0;
    const dPrev = dx(iPrev);
    const dNext = dx(i);
    const w1 = 2 * dNext + dPrev;
    const w2 = dNext + 2 * dPrev;
    return (w1 + w2) / (w1 / sPrev + w2 / sNext);
  };

  let seg = n - 1;
  for (let i = 0; i < n - 1; i++) {
    if (u >= xs[i] && u < xs[i + 1]) {
      seg = i;
      break;
    }
  }
  const x0 = xs[seg];
  const uu = seg === n - 1 && u < x0 ? u + 1 : u;
  const d = dx(seg);
  const t = (uu - x0) / d;
  const t2 = t * t;
  const t3 = t2 * t;
  const y0 = ys[seg];
  const y1 = ys[(seg + 1) % n];
  const m0 = tangent(seg) * d;
  const m1 = tangent((seg + 1) % n) * d;
  return (
    (2 * t3 - 3 * t2 + 1) * y0 +
    (t3 - 2 * t2 + t) * m0 +
    (-2 * t3 + 3 * t2) * y1 +
    (t3 - t2) * m1
  );
}

function sampleWingCycle(keyframes: WingKeyframe[], uRaw: number): { wing: WingPose; bobOffset: number } {
  const u = ((uRaw % 1) + 1) % 1;
  const xs = keyframes.map((k) => k.u);
  const ch = (pick: (k: WingKeyframe) => number) =>
    periodicPchip(xs, keyframes.map(pick), u);
  return {
    wing: {
      shoulder: {
        rx: ch((k) => k.shoulder.rx),
        ry: ch((k) => k.shoulder.ry),
        rz: ch((k) => k.shoulder.rz),
      },
      elbow: {
        rx: ch((k) => k.elbow.rx),
        ry: ch((k) => k.elbow.ry),
        rz: ch((k) => k.elbow.rz),
      },
      wrist: {
        rx: ch((k) => k.wrist.rx),
        ry: ch((k) => k.wrist.ry),
        rz: ch((k) => k.wrist.rz),
      },
      featherFan: clamp(ch((k) => k.featherFan), 0, 1),
      tipCurl: ch((k) => k.tipCurl),
    },
    bobOffset: ch((k) => k.bobOffset ?? 0),
  };
}

const E = (rx: number, ry: number, rz: number): EulerAngles => ({ rx, ry, rz });

// Battement de vol Roblox Eagle, releve image par image sur la video (vue de dos, 22,5 s a 23,9 s).
// 10 poses reparties a intervalles de 10 % du cycle ; la 1re pose (u = 0) est le haut du battement.
// Chaque aile est decrite cote droit ; la gauche est le miroir (voir applySingle).
// shoulder.rx = orientation de la "feuille" de l'aile autour de son axe : elle reste presque constante (~0,9 a 1,3)
// sur tout le battement, pour que l'aile ne se retourne jamais. Le battement est donne par shoulder.rz,
// et la courbure de l'aile (vers le haut ou le bas) par elbow.ry / wrist.ry.
const AIR_FLIGHT_KEYFRAMES: WingKeyframe[] = [
  // 0.0 — haut du battement : ailes en V etroit (la feuille est vue par la tranche), plumes serrees
  { u: 0.0, shoulder: E(1.30, 0.00, 0.82), elbow: E(0.00, 0.35, 0.00), wrist: E(0.00, 0.20, 0.00), featherFan: 0.30, tipCurl: 0.02, bobOffset: 0.00 },
  // 0.1 — encore en haut, un peu plus ouvertes
  { u: 0.1, shoulder: E(1.30, 0.00, 0.78), elbow: E(0.00, 0.30, 0.00), wrist: E(0.00, 0.20, 0.00), featherFan: 0.30, tipCurl: 0.02, bobOffset: 0.02 },
  // 0.2 — descente : ailes a ~25 degres au-dessus de l'horizontale
  { u: 0.2, shoulder: E(1.25, 0.05, 0.32), elbow: E(0.00, 0.25, 0.00), wrist: E(0.00, 0.20, 0.00), featherFan: 0.45, tipCurl: 0.02, bobOffset: 0.05 },
  // 0.3 — ailes a plat a l'horizontale, plumes grand ouvertes
  { u: 0.3, shoulder: E(0.95, 0.10, 0.00), elbow: E(0.00, -0.08, 0.00), wrist: E(0.00, -0.10, 0.00), featherFan: 0.95, tipCurl: 0.02, bobOffset: 0.07 },
  // 0.4 — ailes a ~45 degres sous l'horizontale
  { u: 0.4, shoulder: E(1.00, 0.15, -0.55), elbow: E(0.00, -0.15, 0.00), wrist: E(0.00, -0.15, 0.00), featherFan: 0.60, tipCurl: 0.01, bobOffset: 0.06 },
  // 0.5 — bas du battement : ailes pendantes de chaque cote du corps, plumes refermees
  { u: 0.5, shoulder: E(1.15, 0.20, -0.95), elbow: E(0.00, -0.20, 0.00), wrist: E(0.00, -0.15, 0.00), featherFan: 0.15, tipCurl: 0.01, bobOffset: 0.02 },
  // 0.6 — toujours pendantes, tres legerement plus ouvertes
  { u: 0.6, shoulder: E(1.15, 0.20, -0.95), elbow: E(0.00, -0.20, 0.00), wrist: E(0.00, -0.15, 0.00), featherFan: 0.20, tipCurl: 0.01, bobOffset: -0.03 },
  // 0.7 — remontee : ailes semi-ouvertes, plumes qui se deploient
  { u: 0.7, shoulder: E(1.05, 0.15, -0.60), elbow: E(0.00, -0.17, 0.00), wrist: E(0.00, -0.13, 0.00), featherFan: 0.70, tipCurl: 0.02, bobOffset: -0.06 },
  // 0.8 — ailes a plat a l'horizontale, grand ouvertes
  { u: 0.8, shoulder: E(0.90, 0.10, 0.05), elbow: E(0.00, -0.03, 0.00), wrist: E(0.00, -0.05, 0.00), featherFan: 1.00, tipCurl: 0.02, bobOffset: -0.04 },
  // 0.9 — ailes larges en V, plumes a plat, juste avant le haut du battement
  { u: 0.9, shoulder: E(1.10, 0.10, 0.40), elbow: E(0.00, 0.10, 0.00), wrist: E(0.00, 0.08, 0.00), featherFan: 1.00, tipCurl: 0.02, bobOffset: -0.01 },
];

/**
 * Evaluates the procedural animation pose for a given Eagle state and elapsed time (seconds).
 *
 * Coordinate convention (ZYX Euler order) for the LEFT wing (+X) mirrored to RIGHT (-X):
 * - shoulder.rx > 0 pitches the trailing feathers backward / horizontal.
 * - shoulder.ry > 0 sweeps the wing backward (-Z) behind the torso.
 * - shoulder.rz > 0 lifts the wing upward (+Y), < 0 folds downward (-Y).
 */
export function evaluateEaglePose(state: AnimationState, timeSec: number): CharacterPose {
  if (state === 'idle') {
    // Slow breathing cloak matching sheet_idle.png (00:00-00:11)
    const breath = Math.sin(timeSec * 1.9);
    const sway = Math.sin(timeSec * 1.1);

    return {
      bodyBobY: breath * 0.01,
      torsoPitchX: 0.02 + breath * 0.01,
      torsoYawY: 0,
      torsoRollZ: 0,
      headPitchX: -0.02 + breath * 0.015,
      headYawY: Math.sin(timeSec * 0.5) * 0.03,
      leftArm: {
        rx: 0.03 + sway * 0.015,
        ry: 0,
        rz: 0.06 + breath * 0.012,
      },
      rightArm: {
        rx: 0.03 - sway * 0.015,
        ry: 0,
        rz: -0.06 - breath * 0.012,
      },
      leftLeg: { rx: 0, ry: 0, rz: 0.02 },
      rightLeg: { rx: 0, ry: 0, rz: -0.02 },
      wing: {
        // Steep folded mantle hanging closely behind back and along legs (sheet_idle R2C1-C6, R4C3-C4)
        shoulder: {
          rx: 0.04 + breath * 0.012,
          ry: 0.14 + sway * 0.015,
          rz: 0.24 + breath * 0.045,
        },
        elbow: {
          rx: -0.02,
          ry: 0.04,
          rz: -1.16 + breath * 0.035,
        },
        wrist: {
          rx: 0.02,
          ry: -0.02,
          rz: 0.08 + breath * 0.02,
        },
        featherFan: 0.12 + (breath + 1) * 0.025,
        tipCurl: 0.01,
      },
      airVfxIntensity: 0,
    };
  }

  if (state === 'move') {
    // Athletic running stride & arched trailing wings matching sheet_move.png (00:12-00:15)
    const strideFreq = 7.4;
    const phase = timeSec * strideFreq;
    const swing = Math.sin(phase);
    const doubleBounce = Math.abs(Math.sin(phase));
    const wingBob = Math.sin(phase - 0.35);
    const wingLag = Math.sin(phase - 0.85);

    return {
      bodyBobY: doubleBounce * 0.075,
      torsoPitchX: 0.16 + doubleBounce * 0.025,
      torsoYawY: swing * 0.07,
      torsoRollZ: Math.cos(phase) * 0.025,
      headPitchX: -0.09,
      headYawY: -swing * 0.03,
      leftArm: {
        rx: -swing * 0.64,
        ry: 0,
        rz: 0.12,
      },
      rightArm: {
        rx: swing * 0.64,
        ry: 0,
        rz: -0.12,
      },
      leftLeg: {
        rx: swing * 0.7,
        ry: 0,
        rz: 0.02,
      },
      rightLeg: {
        rx: -swing * 0.7,
        ry: 0,
        rz: -0.02,
      },
      wing: {
        // Wings trail backward & lift in an arched canopy (outer tips angle downward-outward, never horizontal)
        shoulder: {
          rx: 0.24 + wingBob * 0.035,
          ry: 0.34 + Math.cos(phase) * 0.025,
          rz: 0.42 + wingBob * 0.09,
        },
        elbow: {
          rx: -0.04,
          ry: 0.06,
          rz: -0.76 + wingLag * 0.06,
        },
        wrist: {
          rx: 0.0,
          ry: 0.02,
          rz: -0.08 + wingLag * 0.08,
        },
        featherFan: 0.68 + doubleBounce * 0.04,
        tipCurl: 0.02,
      },
      airVfxIntensity: 0,
    };
  }

  // 'air' — battement de vol Roblox Eagle (10 poses relevees sur la video)
  const loopDuration = AIR_LOOP_DURATION;
  const u = (timeSec % loopDuration) / loopDuration;
  const sampled = sampleWingCycle(AIR_FLIGHT_KEYFRAMES, u);

  return {
    bodyBobY: 0.72 + sampled.bobOffset,
    torsoPitchX: 0.08 + sampled.bobOffset * 0.2,
    torsoYawY: Math.sin(timeSec * 1.1) * 0.02,
    torsoRollZ: Math.cos(timeSec * 1.1) * 0.02,
    headPitchX: -0.06,
    headYawY: Math.sin(timeSec * 0.7) * 0.03,
    // Arms hang naturally at sides during flight (matching sheet_air1 R3C2-C6)
    leftArm: {
      rx: 0.08,
      ry: 0,
      rz: 0.09,
    },
    rightArm: {
      rx: 0.08,
      ry: 0,
      rz: -0.09,
    },
    // Legs hang almost straight with slight relaxed hover stagger (matching sheet_air1 R3C2-C6)
    leftLeg: {
      rx: 0.08 + sampled.bobOffset * 0.3,
      ry: 0,
      rz: 0.03,
    },
    rightLeg: {
      rx: -0.06 - sampled.bobOffset * 0.3,
      ry: 0,
      rz: -0.03,
    },
    wing: sampled.wing,
    airVfxIntensity: 0,
  };
}

/**
 * Computes damped transition progress toward target state and evaluates blended pose.
 */
export function computeStateWeights(
  current: Record<AnimationState, number>,
  target: AnimationState,
  dt: number,
  blendSpeed = 8.5,
): Record<AnimationState, number> {
  const alpha = 1 - Math.exp(-blendSpeed * Math.max(0, dt));
  const next: Record<AnimationState, number> = {
    idle: lerp(current.idle, target === 'idle' ? 1 : 0, alpha),
    move: lerp(current.move, target === 'move' ? 1 : 0, alpha),
    air: lerp(current.air, target === 'air' ? 1 : 0, alpha),
  };
  const sum = next.idle + next.move + next.air;
  if (sum > 0.0001) {
    next.idle /= sum;
    next.move /= sum;
    next.air /= sum;
  } else {
    next[target] = 1;
  }
  return next;
}

export function evaluateBlendedPose(
  weights: Record<AnimationState, number>,
  timeSec: number,
): CharacterPose {
  const pIdle = evaluateEaglePose('idle', timeSec);
  const pMove = evaluateEaglePose('move', timeSec);
  const pAir = evaluateEaglePose('air', timeSec);

  const wIdleMove = weights.idle + weights.move;
  const idleMovePose =
    wIdleMove > 0.0001
      ? blendCharacterPoses(pIdle, pMove, weights.move / wIdleMove)
      : pIdle;

  return blendCharacterPoses(idleMovePose, pAir, weights.air);
}

/**
 * Generates a GeckoLib / Blockbench-compatible JSON keyframe export for JJKCRAFT
 * by sampling our exact procedural animation curves over one clean loop cycle.
 */
export function generateGeckoLibAnimationJson(state: AnimationState): string {
  const durations: Record<AnimationState, number> = {
    idle: 3.3,
    move: 0.88,
    air: AIR_LOOP_DURATION,
  };
  const duration = durations[state];
  // Le battement de vol est plus detaille que les autres animations : on l'echantillonne plus finement.
  const steps = state === 'air' ? 20 : 8;
  const radToDeg = (r: number) => Number(((r * 180) / Math.PI).toFixed(1));

  const wingRightShoulder: Record<string, [number, number, number]> = {};
  const wingLeftShoulder: Record<string, [number, number, number]> = {};
  const wingRightElbow: Record<string, [number, number, number]> = {};
  const wingLeftElbow: Record<string, [number, number, number]> = {};
  const wingRightWrist: Record<string, [number, number, number]> = {};
  const wingLeftWrist: Record<string, [number, number, number]> = {};

  for (let i = 0; i <= steps; i++) {
    const t = Number(((i / steps) * duration).toFixed(2));
    const key = t.toFixed(2);
    const pose = evaluateEaglePose(state, t);
    const { shoulder, elbow, wrist } = pose.wing;

    wingRightShoulder[key] = [radToDeg(shoulder.rx), radToDeg(shoulder.ry), radToDeg(shoulder.rz)];
    wingLeftShoulder[key] = [radToDeg(shoulder.rx), radToDeg(-shoulder.ry), radToDeg(-shoulder.rz)];

    wingRightElbow[key] = [radToDeg(elbow.rx), radToDeg(elbow.ry), radToDeg(elbow.rz)];
    wingLeftElbow[key] = [radToDeg(elbow.rx), radToDeg(-elbow.ry), radToDeg(-elbow.rz)];

    wingRightWrist[key] = [radToDeg(wrist.rx), radToDeg(wrist.ry), radToDeg(wrist.rz)];
    wingLeftWrist[key] = [radToDeg(wrist.rx), radToDeg(-wrist.ry), radToDeg(-wrist.rz)];
  }

  const payload = {
    format_version: '1.8.0',
    animations: {
      [`animation.jjkcraft.eagle_${state}`]: {
        loop: true,
        animation_length: duration,
        bones: {
          wing_right_shoulder: { rotation: wingRightShoulder },
          wing_left_shoulder: { rotation: wingLeftShoulder },
          wing_right_elbow: { rotation: wingRightElbow },
          wing_left_elbow: { rotation: wingLeftElbow },
          wing_right_wrist: { rotation: wingRightWrist },
          wing_left_wrist: { rotation: wingLeftWrist },
        },
      },
    },
  };

  return JSON.stringify(payload, null, 2);
}

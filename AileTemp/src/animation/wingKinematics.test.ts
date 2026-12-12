import assert from 'node:assert/strict';
import test from 'node:test';
import {
  computeStateWeights,
  evaluateBlendedPose,
  evaluateEaglePose,
  generateGeckoLibAnimationJson,
} from './wingKinematics';

test('idle pose keeps wings folded behind back and character grounded', () => {
  const pose = evaluateEaglePose('idle', 0.4);
  assert.ok(Math.abs(pose.bodyBobY) < 0.05, 'idle bodyBobY stays near ground');
  assert.ok(pose.wing.elbow.rz < -0.9, 'idle elbow folds sharply downward');
  assert.ok(pose.wing.featherFan < 0.35, 'idle feathers remain folded');
  assert.ok(pose.airVfxIntensity < 0.2, 'idle particle intensity stays minimal');
});

test('move pose flares wings outward and alternates limbs in stride', () => {
  // Sample near peak stride (phase = pi/2 => time = (pi/2) / 7.2 ≈ 0.218s)
  const pose = evaluateEaglePose('move', Math.PI / (2 * 7.2));
  assert.ok(pose.torsoPitchX > 0.1, 'running torso leans forward');
  assert.ok(pose.wing.featherFan > 0.65, 'move fans feathers wide');
  assert.ok(pose.wing.elbow.rz > -0.8, 'move lifts elbow outward compared to idle');
  assert.ok(pose.leftLeg.rx * pose.rightLeg.rx < 0, 'legs swing in opposite directions');
  assert.ok(pose.leftArm.rx * pose.rightArm.rx < 0, 'arms swing in opposite directions');
});

test('air pose elevates character and drives full wingbeat arc', () => {
  let minShoulderZ = Infinity;
  let maxShoulderZ = -Infinity;
  for (let i = 0; i < 40; i++) {
    const t = i * 0.05;
    const pose = evaluateEaglePose('air', t);
    assert.ok(pose.bodyBobY > 0.5, 'airborne pose hovers above ground');
    assert.ok(pose.wing.featherFan >= 0.1, 'airborne feathers never fully collapse');
    assert.equal(pose.airVfxIntensity, 0);
    minShoulderZ = Math.min(minShoulderZ, pose.wing.shoulder.rz);
    maxShoulderZ = Math.max(maxShoulderZ, pose.wing.shoulder.rz);
  }
  assert.ok(maxShoulderZ - minShoulderZ > 0.6, 'air wingbeat spans a full dynamic flap range');
});

test('computeStateWeights normalizes to 1 and converges toward target state', () => {
  let weights = { idle: 1, move: 0, air: 0 };
  for (let i = 0; i < 20; i++) {
    weights = computeStateWeights(weights, 'air', 0.05);
  }
  const sum = weights.idle + weights.move + weights.air;
  assert.ok(Math.abs(sum - 1) < 1e-6, 'weights remain normalized');
  assert.ok(weights.air > 0.99, 'converges cleanly to air state');

  const blended = evaluateBlendedPose(weights, 0.5);
  assert.ok(blended.bodyBobY > 0.5);
});

test('generateGeckoLibAnimationJson emits valid mirrored wing keyframes', () => {
  const raw = generateGeckoLibAnimationJson('move');
  const parsed = JSON.parse(raw);
  const anim = parsed.animations['animation.jjkcraft.eagle_move'];
  assert.ok(anim, 'animation entry exists');
  assert.equal(anim.loop, true);
  assert.ok(anim.bones.wing_right_shoulder.rotation['0.00']);
  assert.ok(anim.bones.wing_left_shoulder.rotation['0.00']);
  const rightZ = anim.bones.wing_right_shoulder.rotation['0.00'][2];
  const leftZ = anim.bones.wing_left_shoulder.rotation['0.00'][2];
  assert.equal(leftZ, -rightZ, 'left and right shoulder Z rotations mirror symmetrically');
});

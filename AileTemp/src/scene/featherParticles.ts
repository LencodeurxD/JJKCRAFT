import * as THREE from 'three';

export interface EagleParticleSystem {
  group: THREE.Group;
  update: (dt: number, origin: THREE.Vector3, intensity: number) => void;
  dispose: () => void;
}

interface ParticleSlot {
  active: boolean;
  pos: THREE.Vector3;
  vel: THREE.Vector3;
  rot: THREE.Euler;
  rotVel: THREE.Vector3;
  age: number;
  life: number;
  scale: number;
}

const FEATHER_COUNT = 26;
const EMBER_COUNT = 28;
const _dummy = new THREE.Object3D();

export function createEagleParticles(): EagleParticleSystem {
  const group = new THREE.Group();

  // Stylized drifting orange/gold eagle feather shard
  const featherShape = new THREE.Shape();
  featherShape.moveTo(0, 0.14);
  featherShape.quadraticCurveTo(0.05, 0.04, 0.035, -0.08);
  featherShape.lineTo(0, -0.15);
  featherShape.lineTo(-0.035, -0.08);
  featherShape.quadraticCurveTo(-0.05, 0.04, 0, 0.14);
  const featherGeo = new THREE.ShapeGeometry(featherShape);
  const featherMat = new THREE.MeshBasicMaterial({
    color: 0xa1241b,
    side: THREE.DoubleSide,
    transparent: true,
    opacity: 0.94,
  });

  const featherInst = new THREE.InstancedMesh(featherGeo, featherMat, FEATHER_COUNT);
  featherInst.frustumCulled = false;
  group.add(featherInst);

  // Subtle crimson-gold wind motes matching Eagle airborne power
  const emberGeo = new THREE.SphereGeometry(0.085, 10, 10);
  const emberMat = new THREE.MeshBasicMaterial({
    color: 0xfca5a5,
    transparent: true,
    opacity: 0.78,
  });
  const emberInst = new THREE.InstancedMesh(emberGeo, emberMat, EMBER_COUNT);
  emberInst.frustumCulled = false;
  group.add(emberInst);

  const feathers: ParticleSlot[] = Array.from({ length: FEATHER_COUNT }, () => ({
    active: false,
    pos: new THREE.Vector3(),
    vel: new THREE.Vector3(),
    rot: new THREE.Euler(),
    rotVel: new THREE.Vector3(),
    age: 0,
    life: 1,
    scale: 1,
  }));

  const embers: ParticleSlot[] = Array.from({ length: EMBER_COUNT }, () => ({
    active: false,
    pos: new THREE.Vector3(),
    vel: new THREE.Vector3(),
    rot: new THREE.Euler(),
    rotVel: new THREE.Vector3(),
    age: 0,
    life: 1,
    scale: 1,
  }));

  let spawnTimer = 0;

  // Hide all initially
  _dummy.scale.setScalar(0);
  _dummy.updateMatrix();
  for (let i = 0; i < FEATHER_COUNT; i++) featherInst.setMatrixAt(i, _dummy.matrix);
  for (let i = 0; i < EMBER_COUNT; i++) emberInst.setMatrixAt(i, _dummy.matrix);
  featherInst.instanceMatrix.needsUpdate = true;
  emberInst.instanceMatrix.needsUpdate = true;

  function spawnInPool(
    pool: ParticleSlot[],
    origin: THREE.Vector3,
    isFeather: boolean,
  ) {
    const slot = pool.find((p) => !p.active);
    if (!slot) return;
    slot.active = true;
    slot.age = 0;
    slot.life = isFeather ? 1.5 + Math.random() * 1.1 : 1.1 + Math.random() * 0.9;
    slot.scale = isFeather ? 0.95 + Math.random() * 0.75 : 0.65 + Math.random() * 0.95;
    slot.pos.set(
      origin.x + (Math.random() - 0.5) * 3.0,
      origin.y + 0.5 + Math.random() * 1.9,
      origin.z + (Math.random() - 0.5) * 1.6 - 0.1,
    );
    slot.vel.set(
      (Math.random() - 0.5) * 0.9,
      isFeather ? -0.3 - Math.random() * 0.5 : 0.35 + Math.random() * 0.55,
      (Math.random() - 0.5) * 0.8,
    );
    slot.rot.set(Math.random() * 3, Math.random() * 3, Math.random() * 3);
    slot.rotVel.set(
      (Math.random() - 0.5) * 3.5,
      (Math.random() - 0.5) * 3.5,
      (Math.random() - 0.5) * 3.5,
    );
  }

  return {
    group,
    update: (dt: number, origin: THREE.Vector3, intensity: number) => {
      const clampedDt = Math.min(dt, 0.08);
      spawnTimer += clampedDt * intensity;
      if (spawnTimer > 0.045 && intensity > 0.15) {
        spawnTimer = 0;
        spawnInPool(feathers, origin, true);
        if (intensity > 0.5) {
          spawnInPool(embers, origin, false);
          spawnInPool(embers, origin, false);
        }
      }

      for (let i = 0; i < FEATHER_COUNT; i++) {
        const p = feathers[i];
        if (p.active) {
          p.age += clampedDt;
          if (p.age >= p.life) {
            p.active = false;
            _dummy.scale.setScalar(0);
          } else {
            const t = p.age / p.life;
            p.pos.addScaledVector(p.vel, clampedDt);
            p.pos.x += Math.sin(p.age * 5.0 + i) * 0.35 * clampedDt;
            p.rot.x += p.rotVel.x * clampedDt;
            p.rot.y += p.rotVel.y * clampedDt;
            p.rot.z += p.rotVel.z * clampedDt;
            const fade = Math.sin(t * Math.PI);
            _dummy.position.copy(p.pos);
            _dummy.rotation.copy(p.rot);
            _dummy.scale.setScalar(p.scale * fade);
          }
        } else {
          _dummy.scale.setScalar(0);
        }
        _dummy.updateMatrix();
        featherInst.setMatrixAt(i, _dummy.matrix);
      }
      featherInst.instanceMatrix.needsUpdate = true;

      for (let i = 0; i < EMBER_COUNT; i++) {
        const p = embers[i];
        if (p.active) {
          p.age += clampedDt;
          if (p.age >= p.life) {
            p.active = false;
            _dummy.scale.setScalar(0);
          } else {
            const t = p.age / p.life;
            p.pos.addScaledVector(p.vel, clampedDt);
            const fade = Math.sin(t * Math.PI);
            _dummy.position.copy(p.pos);
            _dummy.rotation.set(0, 0, 0);
            _dummy.scale.setScalar(p.scale * fade);
          }
        } else {
          _dummy.scale.setScalar(0);
        }
        _dummy.updateMatrix();
        emberInst.setMatrixAt(i, _dummy.matrix);
      }
      emberInst.instanceMatrix.needsUpdate = true;
    },
    dispose: () => {
      featherGeo.dispose();
      featherMat.dispose();
      emberGeo.dispose();
      emberMat.dispose();
    },
  };
}

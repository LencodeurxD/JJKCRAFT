import * as THREE from 'three';
import { Sky } from 'three/addons/objects/Sky.js';
import type { ProceduralTextureSet } from './proceduralTextures';

export interface EnvironmentScene {
  group: THREE.Group;
  islandRadius: number;
  dispose: () => void;
}

export function buildStylizedEnvironment(
  scene: THREE.Scene,
  textures: ProceduralTextureSet,
  isSoftwareGl: boolean,
): EnvironmentScene {
  const group = new THREE.Group();
  const geometries: THREE.BufferGeometry[] = [];
  const materials: THREE.Material[] = [];

  const islandRadius = 15;

  // Sky & horizon fog matching bright daytime Roblox island vibe
  const horizonColor = new THREE.Color(0x9bd4f8);
  scene.background = horizonColor;
  scene.fog = new THREE.FogExp2(0x9bd4f8, 0.0085);

  const sky = new Sky();
  sky.scale.setScalar(400);
  const skyUniforms = sky.material.uniforms;
  skyUniforms['turbidity'].value = 2.2;
  skyUniforms['rayleigh'].value = 1.1;
  skyUniforms['mieCoefficient'].value = 0.004;
  skyUniforms['mieDirectionalG'].value = 0.78;

  const sunVec = new THREE.Vector3();
  sunVec.setFromSphericalCoords(1, THREE.MathUtils.degToRad(56), THREE.MathUtils.degToRad(142));
  skyUniforms['sunPosition'].value.copy(sunVec);
  group.add(sky);

  // Main grassy island plateau (top flush at y = 0)
  const grassGeo = new THREE.CylinderGeometry(islandRadius, islandRadius * 1.04, 0.6, 24);
  geometries.push(grassGeo);
  const grassMat = new THREE.MeshStandardMaterial({
    color: 0xffffff,
    map: textures.grassMap,
    roughness: 0.9,
    metalness: 0.02,
  });
  materials.push(grassMat);

  const grassTop = new THREE.Mesh(grassGeo, grassMat);
  grassTop.position.y = -0.3;
  grassTop.receiveShadow = true;
  group.add(grassTop);

  // Subtle dark-stone arena ring in center (y = 0.02 above grass so zero Z-fighting)
  const daisRingGeo = new THREE.RingGeometry(2.6, 2.75, 48);
  geometries.push(daisRingGeo);
  const daisRingMat = new THREE.MeshStandardMaterial({
    color: 0xf59e0b,
    roughness: 0.55,
    metalness: 0.25,
    transparent: true,
    opacity: 0.35,
  });
  materials.push(daisRingMat);
  const daisRing = new THREE.Mesh(daisRingGeo, daisRingMat);
  daisRing.rotation.x = -Math.PI / 2;
  daisRing.position.y = 0.02;
  group.add(daisRing);

  // Tapered cliff underbelly below the grass shelf
  const cliffGeo = new THREE.CylinderGeometry(islandRadius * 1.01, islandRadius * 0.58, 5.4, 16);
  geometries.push(cliffGeo);
  const cliffMat = new THREE.MeshStandardMaterial({
    color: 0xffffff,
    map: textures.rockMap,
    roughness: 0.85,
    metalness: 0.05,
  });
  materials.push(cliffMat);

  const cliffMesh = new THREE.Mesh(cliffGeo, cliffMat);
  cliffMesh.position.y = -3.3;
  group.add(cliffMesh);

  // Surrounding bright turquoise ocean plane
  const seaGeo = new THREE.PlaneGeometry(360, 360);
  geometries.push(seaGeo);
  const seaMat = new THREE.MeshStandardMaterial({
    color: 0x0b7ec8,
    roughness: 0.22,
    metalness: 0.18,
  });
  materials.push(seaMat);
  const seaMesh = new THREE.Mesh(seaGeo, seaMat);
  seaMesh.rotation.x = -Math.PI / 2;
  seaMesh.position.y = -4.2;
  group.add(seaMesh);

  // Perimeter blocky stylized trees & cliff rocks (kept at r = 10..13.5 so center arena >= 9.5m is clear)
  const trunkGeo = new THREE.BoxGeometry(0.65, 2.8, 0.65);
  const canopyGeo = new THREE.BoxGeometry(2.3, 1.9, 2.3);
  const rockClusterGeo = new THREE.DodecahedronGeometry(0.85, 0);
  geometries.push(trunkGeo, canopyGeo, rockClusterGeo);

  const trunkMat = new THREE.MeshStandardMaterial({ color: 0x5c3a21, roughness: 0.9 });
  const canopyMat = new THREE.MeshStandardMaterial({ color: 0x2c6e3b, roughness: 0.82 });
  const rockMat = new THREE.MeshStandardMaterial({ color: 0x4b5563, roughness: 0.85 });
  materials.push(trunkMat, canopyMat, rockMat);

  const treePositions = [
    { x: -10.5, z: -7.5, s: 1.15 },
    { x: -12.2, z: 2.2, s: 0.95 },
    { x: 10.8, z: -6.8, s: 1.2 },
    { x: 11.8, z: 3.4, s: 1.0 },
    { x: -5.2, z: -11.4, s: 1.3 },
    { x: 5.8, z: -11.0, s: 1.05 },
    { x: 0.4, z: -12.6, s: 1.35 },
  ];

  const trunkInst = new THREE.InstancedMesh(trunkGeo, trunkMat, treePositions.length);
  const canopyInst = new THREE.InstancedMesh(canopyGeo, canopyMat, treePositions.length);
  trunkInst.castShadow = !isSoftwareGl;
  canopyInst.castShadow = !isSoftwareGl;
  canopyInst.receiveShadow = true;

  const dummy = new THREE.Object3D();
  const tint = new THREE.Color();

  treePositions.forEach((tp, i) => {
    dummy.position.set(tp.x, 1.4 * tp.s, tp.z);
    dummy.rotation.set(0, i * 0.8, 0);
    dummy.scale.setScalar(tp.s);
    dummy.updateMatrix();
    trunkInst.setMatrixAt(i, dummy.matrix);

    dummy.position.set(tp.x, 3.4 * tp.s, tp.z);
    dummy.rotation.set(0, i * 0.55, 0);
    dummy.scale.set(tp.s, tp.s * 0.95, tp.s);
    dummy.updateMatrix();
    canopyInst.setMatrixAt(i, dummy.matrix);

    tint.setHSL(0.36 + (i % 3) * 0.018, 0.44, 0.30 + (i % 2) * 0.05);
    canopyInst.setColorAt(i, tint);
  });
  trunkInst.instanceMatrix.needsUpdate = true;
  canopyInst.instanceMatrix.needsUpdate = true;
  if (canopyInst.instanceColor) canopyInst.instanceColor.needsUpdate = true;
  trunkInst.computeBoundingSphere();
  canopyInst.computeBoundingSphere();
  group.add(trunkInst, canopyInst);

  // Perimeter boulders & distant sea stacks
  const rockCoords = [
    { x: -9.2, y: 0.45, z: -9.8, s: 1.1 },
    { x: 8.6, y: 0.4, z: -9.2, s: 0.95 },
    { x: -11.5, y: 0.35, z: 6.5, s: 0.85 },
    { x: 10.4, y: 0.4, z: 7.4, s: 0.9 },
    // Distant sea rock pillars (echoing Roblox backdrop)
    { x: -34, y: -1.5, z: -48, s: 6.5 },
    { x: 38, y: -1.0, z: -54, s: 7.5 },
    { x: 0, y: -2.0, z: -64, s: 5.5 },
  ];
  const rockInst = new THREE.InstancedMesh(rockClusterGeo, rockMat, rockCoords.length);
  rockInst.castShadow = !isSoftwareGl;
  rockInst.receiveShadow = true;

  rockCoords.forEach((rc, i) => {
    dummy.position.set(rc.x, rc.y, rc.z);
    dummy.rotation.set(i * 0.4, i * 1.1, 0);
    dummy.scale.set(rc.s, rc.s * (i >= 4 ? 2.2 : 0.85), rc.s);
    dummy.updateMatrix();
    rockInst.setMatrixAt(i, dummy.matrix);
    tint.setHex(i >= 4 ? 0x3b4d63 : 0x4b5563);
    rockInst.setColorAt(i, tint);
  });
  rockInst.instanceMatrix.needsUpdate = true;
  if (rockInst.instanceColor) rockInst.instanceColor.needsUpdate = true;
  rockInst.computeBoundingSphere();
  group.add(rockInst);

  // Balanced 3-point lighting rig (1 shadow caster + Hemisphere fill + Rim backlight)
  const keyLight = new THREE.DirectionalLight(0xfff1d6, 2.1);
  keyLight.position.set(7, 13, 8);
  keyLight.castShadow = !isSoftwareGl;
  if (!isSoftwareGl) {
    keyLight.shadow.mapSize.set(1024, 1024);
    keyLight.shadow.camera.near = 2;
    keyLight.shadow.camera.far = 34;
    const d = 8.5;
    keyLight.shadow.camera.left = -d;
    keyLight.shadow.camera.right = d;
    keyLight.shadow.camera.top = d;
    keyLight.shadow.camera.bottom = -d;
    keyLight.shadow.bias = -0.0005;
    keyLight.shadow.normalBias = 0.02;
  }
  group.add(keyLight);

  const hemiFill = new THREE.HemisphereLight(0x8fd3ff, 0x265c2b, 0.85);
  group.add(hemiFill);

  const rimLight = new THREE.DirectionalLight(0xfde68a, 0.9);
  rimLight.position.set(-7, 6, -9);
  group.add(rimLight);

  scene.add(group);

  return {
    group,
    islandRadius: islandRadius - 1.5,
    dispose: () => {
      scene.remove(group);
      geometries.forEach((g) => g.dispose());
      materials.forEach((m) => m.dispose());
    },
  };
}

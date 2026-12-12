import * as THREE from 'three';
import type { CharacterPose } from '../animation/wingKinematics';
import {
  buildMinecraftRedFeatheredWings,
  type MinecraftWingsRig,
} from './minecraftWingsBuilder';
import type { ProceduralTextureSet } from './proceduralTextures';

export interface EagleCharacterRig {
  root: THREE.Group;
  bodyGroup: THREE.Group;
  torsoPivot: THREE.Group;
  headPivot: THREE.Group;
  leftArmPivot: THREE.Group;
  rightArmPivot: THREE.Group;
  leftLegPivot: THREE.Group;
  rightLegPivot: THREE.Group;
  wings: MinecraftWingsRig;
  contactShadow: THREE.Mesh;
  applyPose: (pose: CharacterPose) => void;
  dispose: () => void;
}

export async function buildEagleCharacter(
  textures: ProceduralTextureSet,
): Promise<EagleCharacterRig> {
  const root = new THREE.Group();
  root.name = 'EagleCharacterRoot';

  const geometries: THREE.BufferGeometry[] = [];
  const materials: THREE.Material[] = [];

  // Shared materials with varied roughness/metalness for crisp silhouette separation
  const skinMat = new THREE.MeshStandardMaterial({
    color: 0xf5cba7,
    roughness: 0.72,
    metalness: 0.02,
  });
  const hairMat = new THREE.MeshStandardMaterial({
    color: 0xea580c,
    roughness: 0.65,
    metalness: 0.05,
  });
  const tunicMat = new THREE.MeshStandardMaterial({
    color: 0x22a33a,
    roughness: 0.78,
    metalness: 0.04,
  });
  const faceMat = new THREE.MeshStandardMaterial({
    color: 0xffffff,
    map: textures.skinMaps.face,
    roughness: 0.68,
    metalness: 0.02,
  });
  const torsoFrontMat = new THREE.MeshStandardMaterial({
    color: 0xffffff,
    map: textures.skinMaps.torsoFront,
    roughness: 0.76,
    metalness: 0.04,
  });
  const torsoBackMat = new THREE.MeshStandardMaterial({
    color: 0xffffff,
    map: textures.skinMaps.torsoBack,
    roughness: 0.76,
    metalness: 0.04,
  });
  const limbMat = new THREE.MeshStandardMaterial({
    color: 0xffffff,
    map: textures.skinMaps.limb,
    roughness: 0.6,
    metalness: 0.08,
  });
  const bootMat = new THREE.MeshStandardMaterial({
    color: 0xffffff,
    map: textures.skinMaps.boot,
    roughness: 0.52,
    metalness: 0.12,
  });
  const beltBuckleMat = new THREE.MeshStandardMaterial({
    color: 0xf59e0b,
    roughness: 0.25,
    metalness: 0.85,
  });
  const beltMat = new THREE.MeshStandardMaterial({
    color: 0x111827,
    roughness: 0.48,
    metalness: 0.15,
  });
  const shadowMat = new THREE.MeshBasicMaterial({
    map: textures.contactShadowMap,
    transparent: true,
    depthWrite: false,
    opacity: 0.55,
  });

  materials.push(
    skinMat,
    hairMat,
    tunicMat,
    faceMat,
    torsoFrontMat,
    torsoBackMat,
    limbMat,
    bootMat,
    beltBuckleMat,
    beltMat,
    shadowMat,
  );

  // Contact shadow disc grounded at y = 0.015
  const shadowGeo = new THREE.CircleGeometry(0.85, 24);
  geometries.push(shadowGeo);
  const contactShadow = new THREE.Mesh(shadowGeo, shadowMat);
  contactShadow.rotation.x = -Math.PI / 2;
  contactShadow.position.y = 0.015;
  root.add(contactShadow);

  // Body container (moves vertically with bodyBobY)
  const bodyGroup = new THREE.Group();
  root.add(bodyGroup);

  // Torso pivot at pelvis (y = 0.72)
  const torsoPivot = new THREE.Group();
  torsoPivot.position.set(0, 0.72, 0);
  bodyGroup.add(torsoPivot);

  const torsoGeo = new THREE.BoxGeometry(0.52, 0.72, 0.28);
  geometries.push(torsoGeo);
  const torsoMesh = new THREE.Mesh(torsoGeo, [
    tunicMat, // +X
    tunicMat, // -X
    tunicMat, // +Y
    tunicMat, // -Y
    torsoFrontMat, // +Z (front)
    torsoBackMat, // -Z (back)
  ]);
  torsoMesh.position.y = 0.36;
  torsoMesh.castShadow = true;
  torsoMesh.receiveShadow = true;
  torsoPivot.add(torsoMesh);

  // Waist belt accent (3D wrap + gold buckle for layered silhouette)
  const beltGeo = new THREE.BoxGeometry(0.55, 0.1, 0.31);
  geometries.push(beltGeo);
  const beltMesh = new THREE.Mesh(beltGeo, beltMat);
  beltMesh.position.set(0, 0.08, 0);
  beltMesh.castShadow = true;
  torsoPivot.add(beltMesh);

  const buckleGeo = new THREE.BoxGeometry(0.12, 0.11, 0.04);
  geometries.push(buckleGeo);
  const buckleMesh = new THREE.Mesh(buckleGeo, beltBuckleMat);
  buckleMesh.position.set(0, 0.08, 0.155);
  torsoPivot.add(buckleMesh);

  // Head pivot at neck (y = 0.72 above pelvis)
  const headPivot = new THREE.Group();
  headPivot.position.set(0, 0.72, 0);
  torsoPivot.add(headPivot);

  const headGeo = new THREE.BoxGeometry(0.46, 0.46, 0.46);
  geometries.push(headGeo);
  const headMesh = new THREE.Mesh(headGeo, [
    hairMat,
    hairMat,
    hairMat,
    skinMat,
    faceMat, // +Z front
    hairMat, // -Z back
  ]);
  headMesh.position.y = 0.23;
  headMesh.castShadow = true;
  headPivot.add(headMesh);

  // Layered spiky hair cap + tufts around crown & back (silhouette detail)
  const hairCapGeo = new THREE.BoxGeometry(0.50, 0.24, 0.50);
  geometries.push(hairCapGeo);
  const hairCap = new THREE.Mesh(hairCapGeo, hairMat);
  hairCap.position.set(0, 0.37, -0.035);
  hairCap.castShadow = true;
  headPivot.add(hairCap);

  const tuftGeo = new THREE.ConeGeometry(0.11, 0.24, 4);
  geometries.push(tuftGeo);
  const tuftOffsets = [
    { x: 0, y: 0.52, z: 0.04, rx: -0.25, rz: 0 },
    { x: -0.17, y: 0.49, z: -0.02, rx: -0.15, rz: 0.50 },
    { x: 0.17, y: 0.49, z: -0.02, rx: -0.15, rz: -0.50 },
    { x: -0.14, y: 0.36, z: -0.26, rx: -1.35, rz: 0.28 },
    { x: 0.14, y: 0.36, z: -0.26, rx: -1.35, rz: -0.28 },
    { x: 0, y: 0.26, z: -0.28, rx: -1.55, rz: 0 },
  ];
  for (const t of tuftOffsets) {
    const tuft = new THREE.Mesh(tuftGeo, hairMat);
    tuft.position.set(t.x, t.y, t.z);
    tuft.rotation.set(t.rx, 0, t.rz);
    tuft.castShadow = true;
    headPivot.add(tuft);
  }

  // Arms pivoted at shoulders (y = 0.66 above pelvis)
  const armGeo = new THREE.BoxGeometry(0.22, 0.68, 0.24);
  geometries.push(armGeo);

  const leftArmPivot = new THREE.Group();
  leftArmPivot.position.set(0.39, 0.66, 0);
  torsoPivot.add(leftArmPivot);
  const leftArmMesh = new THREE.Mesh(armGeo, limbMat);
  leftArmMesh.position.y = -0.31;
  leftArmMesh.castShadow = true;
  leftArmPivot.add(leftArmMesh);

  const rightArmPivot = new THREE.Group();
  rightArmPivot.position.set(-0.39, 0.66, 0);
  torsoPivot.add(rightArmPivot);
  const rightArmMesh = new THREE.Mesh(armGeo, limbMat);
  rightArmMesh.position.y = -0.31;
  rightArmMesh.castShadow = true;
  rightArmPivot.add(rightArmMesh);

  // Legs pivoted at hips (y = 0.72 inside bodyGroup)
  const legGeo = new THREE.BoxGeometry(0.24, 0.72, 0.26);
  geometries.push(legGeo);

  const leftLegPivot = new THREE.Group();
  leftLegPivot.position.set(0.135, 0.72, 0);
  bodyGroup.add(leftLegPivot);
  const leftLegMesh = new THREE.Mesh(legGeo, bootMat);
  leftLegMesh.position.y = -0.36;
  leftLegMesh.castShadow = true;
  leftLegPivot.add(leftLegMesh);

  const rightLegPivot = new THREE.Group();
  rightLegPivot.position.set(-0.135, 0.72, 0);
  bodyGroup.add(rightLegPivot);
  const rightLegMesh = new THREE.Mesh(legGeo, bootMat);
  rightLegMesh.position.y = -0.36;
  rightLegMesh.castShadow = true;
  rightLegPivot.add(rightLegMesh);

  // Attach Minecraft Red Feathered Wings to upper back of torso
  const wings = await buildMinecraftRedFeatheredWings();
  wings.root.position.set(0, 0.56, -0.15);
  torsoPivot.add(wings.root);

  return {
    root,
    bodyGroup,
    torsoPivot,
    headPivot,
    leftArmPivot,
    rightArmPivot,
    leftLegPivot,
    rightLegPivot,
    wings,
    contactShadow,
    applyPose: (pose: CharacterPose) => {
      bodyGroup.position.y = pose.bodyBobY;

      torsoPivot.rotation.set(pose.torsoPitchX, pose.torsoYawY, pose.torsoRollZ);
      headPivot.rotation.set(pose.headPitchX, pose.headYawY, 0);

      leftArmPivot.rotation.set(pose.leftArm.rx, pose.leftArm.ry, pose.leftArm.rz);
      rightArmPivot.rotation.set(pose.rightArm.rx, pose.rightArm.ry, pose.rightArm.rz);

      leftLegPivot.rotation.set(pose.leftLeg.rx, pose.leftLeg.ry, pose.leftLeg.rz);
      rightLegPivot.rotation.set(pose.rightLeg.rx, pose.rightLeg.ry, pose.rightLeg.rz);

      wings.applyPose(pose.wing);

      // Contact shadow gently softens and shrinks as the character climbs into the air
      const airScale = THREE.MathUtils.clamp(1 - pose.bodyBobY * 0.25, 0.55, 1.05);
      contactShadow.scale.set(airScale, airScale, 1);
      shadowMat.opacity = THREE.MathUtils.clamp(0.55 - pose.bodyBobY * 0.22, 0.22, 0.55);
    },
    dispose: () => {
      wings.dispose();
      geometries.forEach((g) => g.dispose());
      materials.forEach((m) => m.dispose());
    },
  };
}

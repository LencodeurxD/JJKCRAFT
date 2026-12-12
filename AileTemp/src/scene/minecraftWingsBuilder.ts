import * as THREE from 'three';
import type { WingPose } from '../animation/wingKinematics';

export type WingTextureVariant = 'v2' | 'v1';

export interface SingleMinecraftWingRig {
  side: 1 | -1;
  shoulderPivot: THREE.Group;
  elbowPivot: THREE.Group;
  wristPivot: THREE.Group;
  fanFlaps: {
    pivot: THREE.Group;
    foldedZ: number;
    spreadZ: number;
    foldedY: number;
    spreadY: number;
  }[];
}

export interface MinecraftWingsRig {
  root: THREE.Group;
  leftWing: SingleMinecraftWingRig;
  rightWing: SingleMinecraftWingRig;
  applyPose: (pose: WingPose) => void;
  setVariant: (variant: WingTextureVariant) => void;
  dispose: () => void;
}

// 1 Minecraft texture pixel in Three.js world units (matches ~1.90u character height)
const PX = 0.048;

interface LoadedSheet {
  texture: THREE.CanvasTexture;
  data: Uint8ClampedArray;
  width: number;
  height: number;
}

function loadPngSheet(url: string): Promise<LoadedSheet> {
  return new Promise((resolve, reject) => {
    const img = new Image();
    img.crossOrigin = 'anonymous';
    img.onload = () => {
      const canvas = document.createElement('canvas');
      canvas.width = img.width;
      canvas.height = img.height;
      const ctx = canvas.getContext('2d')!;
      ctx.imageSmoothingEnabled = false;
      ctx.drawImage(img, 0, 0);
      const imgData = ctx.getImageData(0, 0, img.width, img.height);

      const tex = new THREE.CanvasTexture(canvas);
      tex.colorSpace = THREE.SRGBColorSpace;
      tex.magFilter = THREE.NearestFilter;
      tex.minFilter = THREE.NearestFilter;
      tex.generateMipmaps = false;
      tex.needsUpdate = true;

      resolve({
        texture: tex,
        data: imgData.data,
        width: img.width,
        height: img.height,
      });
    };
    img.onerror = (err) => reject(err);
    img.src = url;
  });
}

function isOpaque(sheet: LoadedSheet, x: number, y: number): boolean {
  if (x < 0 || y < 0 || x >= sheet.width || y >= sheet.height) return false;
  return sheet.data[(y * sheet.width + x) * 4 + 3] > 20;
}

/**
 * Generates a crisp 1-pixel-thick Minecraft voxel-extruded mesh from an opaque sprite region
 * in the loaded PNG texture. Each opaque pixel is extruded along Z with center-texel UVs
 * so there is zero color bleeding and genuine 3D thickness on every feather notch.
 */
function createVoxelSpriteGeometry(
  sheet: LoadedSheet,
  rx: number,
  ry: number,
  rw: number,
  rh: number,
  anchorX: number,
  anchorY: number,
  thicknessPx = 0.8,
  flipX = false,
): THREE.BufferGeometry {
  const positions: number[] = [];
  const normals: number[] = [];
  const uvs: number[] = [];
  const indices: number[] = [];

  const halfZ = thicknessPx * PX * 0.5;
  let vertCount = 0;

  const pushQuad = (
    p0: [number, number, number],
    p1: [number, number, number],
    p2: [number, number, number],
    p3: [number, number, number],
    n: [number, number, number],
    u: number,
    v: number,
  ) => {
    positions.push(...p0, ...p1, ...p2, ...p3);
    normals.push(...n, ...n, ...n, ...n);
    uvs.push(u, v, u, v, u, v, u, v);
    indices.push(vertCount, vertCount + 1, vertCount + 2, vertCount, vertCount + 2, vertCount + 3);
    vertCount += 4;
  };

  for (let ly = 0; ly < rh; ly++) {
    for (let lx = 0; lx < rw; lx++) {
      const px = rx + lx;
      const py = ry + ly;
      if (!isOpaque(sheet, px, py)) continue;

      const u = (px + 0.5) / sheet.width;
      const v = 1 - (py + 0.5) / sheet.height;

      const gx = flipX ? rw - 1 - lx : lx;
      const x0 = (gx - anchorX) * PX;
      const x1 = (gx + 1 - anchorX) * PX;
      const y1 = (anchorY - ly) * PX;
      const y0 = (anchorY - (ly + 1)) * PX;

      pushQuad([x0, y0, halfZ], [x1, y0, halfZ], [x1, y1, halfZ], [x0, y1, halfZ], [0, 0, 1], u, v);
      pushQuad([x1, y0, -halfZ], [x0, y0, -halfZ], [x0, y1, -halfZ], [x1, y1, -halfZ], [0, 0, -1], u, v);

      const leftEmpty = !isOpaque(sheet, px + (flipX ? 1 : -1), py);
      const rightEmpty = !isOpaque(sheet, px + (flipX ? -1 : 1), py);
      const topEmpty = !isOpaque(sheet, px, py - 1);
      const bottomEmpty = !isOpaque(sheet, px, py + 1);

      if (leftEmpty) {
        pushQuad([x0, y0, -halfZ], [x0, y0, halfZ], [x0, y1, halfZ], [x0, y1, -halfZ], [-1, 0, 0], u, v);
      }
      if (rightEmpty) {
        pushQuad([x1, y0, halfZ], [x1, y0, -halfZ], [x1, y1, -halfZ], [x1, y1, halfZ], [1, 0, 0], u, v);
      }
      if (topEmpty) {
        pushQuad([x0, y1, halfZ], [x1, y1, halfZ], [x1, y1, -halfZ], [x0, y1, -halfZ], [0, 1, 0], u, v);
      }
      if (bottomEmpty) {
        pushQuad([x0, y0, -halfZ], [x1, y0, -halfZ], [x1, y0, halfZ], [x0, y0, halfZ], [0, -1, 0], u, v);
      }
    }
  }

  const geo = new THREE.BufferGeometry();
  geo.setAttribute('position', new THREE.Float32BufferAttribute(positions, 3));
  geo.setAttribute('normal', new THREE.Float32BufferAttribute(normals, 3));
  geo.setAttribute('uv', new THREE.Float32BufferAttribute(uvs, 2));
  geo.setIndex(indices);
  geo.computeBoundingSphere();
  return geo;
}

/**
 * Builds a cuboid wing bone strut whose 6 faces all sample strictly inside a guaranteed-opaque
 * pixel rectangle of the PNG sheet, avoiding transparent BoxUV backfaces that turn black.
 */
function createOpaqueStrutBoxGeometry(
  wPx: number,
  hPx: number,
  dPx: number,
  sampleX: number,
  sampleY: number,
  sampleW: number,
  sampleH: number,
  texW: number,
  texH: number,
): THREE.BufferGeometry {
  const geo = new THREE.BoxGeometry(wPx * PX, hPx * PX, dPx * PX);
  const uvAttr = geo.attributes.uv;

  const u0 = (sampleX + 0.15) / texW;
  const u1 = (sampleX + sampleW - 0.15) / texW;
  const v1 = 1 - (sampleY + 0.15) / texH;
  const v0 = 1 - (sampleY + sampleH - 0.15) / texH;

  for (let f = 0; f < 6; f++) {
    const base = f * 4;
    uvAttr.setXY(base + 0, u0, v1);
    uvAttr.setXY(base + 1, u1, v1);
    uvAttr.setXY(base + 2, u0, v0);
    uvAttr.setXY(base + 3, u1, v0);
  }
  uvAttr.needsUpdate = true;
  return geo;
}

export async function buildMinecraftRedFeatheredWings(): Promise<MinecraftWingsRig> {
  const root = new THREE.Group();
  root.name = 'MinecraftRedFeatheredWings';

  const [sheetV2, sheetV1] = await Promise.all([
    loadPngSheet('/assets/aistudio/red_feathered_wings_2_47539102.png'),
    loadPngSheet('/assets/aistudio/red_feathered_wings_2577ad8e.png'),
  ]);

  const geometries: THREE.BufferGeometry[] = [];
  const materials: THREE.Material[] = [];

  const matV2 = new THREE.MeshStandardMaterial({
    color: 0xffffff,
    map: sheetV2.texture,
    roughness: 0.72,
    metalness: 0.06,
    side: THREE.DoubleSide,
  });
  const matV1 = new THREE.MeshStandardMaterial({
    color: 0xffffff,
    map: sheetV1.texture,
    roughness: 0.72,
    metalness: 0.06,
    side: THREE.DoubleSide,
  });
  materials.push(matV2, matV1);

  const v2Group = new THREE.Group();
  const v1Group = new THREE.Group();
  root.add(v2Group);
  root.add(v1Group);
  v1Group.visible = false;

  // --- Geometry for V2 (red_feathered_wings_2_47539102.png) ---
  // All struts sample opaque regions (no transparent/black faces)
  const v2StrutInnerGeo = createOpaqueStrutBoxGeometry(8, 2.5, 2, 0, 6, 7, 4, sheetV2.width, sheetV2.height);
  const v2StrutOuterGeo = createOpaqueStrutBoxGeometry(10, 2, 2, 39, 8, 18, 2, sheetV2.width, sheetV2.height);
  // Inner feathered wing blade (17x10: shorter at spine, longer toward elbow)
  const v2InnerBladeGeo = createVoxelSpriteGeometry(sheetV2, 17, 16, 17, 10, 0, 0, 0.85, false);
  // Mid sweeping feather curtain (13x20: flipped so 14px starts at elbow & grows to 20px toward wrist)
  const v2MidCurtainGeo = createVoxelSpriteGeometry(sheetV2, 0, 26, 13, 20, 0, 0, 0.85, true);
  // Outer rounded primary fan with 5 pointed feather tips (16x14: flipped so rounded base sits at wrist & tips point out)
  const v2OuterFanGeo = createVoxelSpriteGeometry(sheetV2, 41, 40, 16, 14, 0, 1, 0.85, true);
  // Vertical leading-edge bone accent (4x14)
  const v2StrutVertGeo = createVoxelSpriteGeometry(sheetV2, 33, 26, 4, 14, 2, 0, 1.0, false);
  // Harness strap bar across upper spine (9x2)
  const v2HarnessGeo = createVoxelSpriteGeometry(sheetV2, 0, 55, 9, 2, 4.5, 1, 1.2, false);

  geometries.push(
    v2StrutInnerGeo,
    v2StrutOuterGeo,
    v2InnerBladeGeo,
    v2MidCurtainGeo,
    v2OuterFanGeo,
    v2StrutVertGeo,
    v2HarnessGeo,
  );

  // --- Geometry for V1 (red_feathered_wings_2577ad8e.png) ---
  const v1StrutGeo = createOpaqueStrutBoxGeometry(10, 2.5, 2, 7, 6, 8, 4, sheetV1.width, sheetV1.height);
  // Inner feathered blade (17x10: flipped so narrow edge sits at spine & full feathers grow toward elbow)
  const v1InnerBladeGeo = createVoxelSpriteGeometry(sheetV1, 0, 16, 17, 10, 0, 0, 0.85, true);
  // Outer rounded wing tip with 5 feather spikes (11x13: solid base at x=0, tips point outward)
  const v1OuterTipGeo = createVoxelSpriteGeometry(sheetV1, 26, 40, 11, 13, 0, 1, 0.85, false);
  // Harness strap bar across spine (7x2)
  const v1HarnessGeo = createVoxelSpriteGeometry(sheetV1, 9, 55, 7, 2, 3.5, 1, 1.2, false);

  geometries.push(v1StrutGeo, v1InnerBladeGeo, v1OuterTipGeo, v1HarnessGeo);

  // Back harness straps connecting wings to torso
  const harnessV2 = new THREE.Mesh(v2HarnessGeo, matV2);
  harnessV2.position.set(0, 0.03, 0.02);
  harnessV2.castShadow = true;
  v2Group.add(harnessV2);

  const harnessV1 = new THREE.Mesh(v1HarnessGeo, matV1);
  harnessV1.position.set(0, 0.03, 0.02);
  harnessV1.castShadow = true;
  v1Group.add(harnessV1);

  function assembleWing(
    parentGroup: THREE.Group,
    mat: THREE.Material,
    side: 1 | -1,
    isV2: boolean,
  ): SingleMinecraftWingRig {
    const shoulderPivot = new THREE.Group();
    shoulderPivot.rotation.order = 'ZYX';
    shoulderPivot.position.set(side * 0.09, 0.04, -0.02);
    parentGroup.add(shoulderPivot);

    const elbowPivot = new THREE.Group();
    elbowPivot.rotation.order = 'ZYX';
    elbowPivot.position.set(side * (8 * PX), 0.01, 0);
    shoulderPivot.add(elbowPivot);

    const wristPivot = new THREE.Group();
    wristPivot.rotation.order = 'ZYX';
    wristPivot.position.set(side * (10 * PX), -0.01, 0);
    elbowPivot.add(wristPivot);

    const fanFlaps: SingleMinecraftWingRig['fanFlaps'] = [];

    if (isV2) {
      // Shoulder bone strut along +X/-X
      const strutInner = new THREE.Mesh(v2StrutInnerGeo, mat);
      strutInner.position.set(side * (4 * PX), 0.02, 0);
      strutInner.castShadow = true;
      shoulderPivot.add(strutInner);

      // Inner feathered blade (17x10)
      const innerBlade = new THREE.Mesh(v2InnerBladeGeo, mat);
      innerBlade.scale.x = side;
      innerBlade.position.set(side * (-0.5 * PX), 0.03, -0.015);
      innerBlade.castShadow = true;
      shoulderPivot.add(innerBlade);

      // Elbow upper wing arm bone along +X/-X
      const strutOuter = new THREE.Mesh(v2StrutOuterGeo, mat);
      strutOuter.position.set(side * (5 * PX), 0.02, 0);
      strutOuter.castShadow = true;
      elbowPivot.add(strutOuter);

      // Mid cascading feather curtain (13x20)
      const midPivot = new THREE.Group();
      midPivot.rotation.order = 'ZYX';
      midPivot.position.set(side * (-0.5 * PX), 0.01, -0.02);
      const midCurtain = new THREE.Mesh(v2MidCurtainGeo, mat);
      midCurtain.scale.x = side;
      midCurtain.castShadow = true;
      midPivot.add(midCurtain);
      elbowPivot.add(midPivot);
      fanFlaps.push({
        pivot: midPivot,
        foldedZ: 0.54,
        spreadZ: -0.02,
        foldedY: 0.03,
        spreadY: 0.0,
      });

      // Vertical bone brace at elbow/wrist junction
      const strutVert = new THREE.Mesh(v2StrutVertGeo, mat);
      strutVert.scale.set(side * 0.85, 0.75, 1);
      strutVert.rotation.z = side * 0.25;
      strutVert.position.set(side * 0.0, 0.02, 0.012);
      wristPivot.add(strutVert);

      // Outer rounded primary feather fan (16x14) extending cleanly from wrist
      const tipPivot = new THREE.Group();
      tipPivot.rotation.order = 'ZYX';
      tipPivot.position.set(side * (-1.5 * PX), 0.02, -0.01);
      const outerFan = new THREE.Mesh(v2OuterFanGeo, mat);
      outerFan.scale.set(side * 1.15, 1.15, 1);
      outerFan.castShadow = true;
      tipPivot.add(outerFan);
      wristPivot.add(tipPivot);
      fanFlaps.push({
        pivot: tipPivot,
        foldedZ: -0.32,
        spreadZ: 0.08,
        foldedY: 0.04,
        spreadY: -0.02,
      });
    } else {
      // Classic V1 (red_feathered_wings_2577ad8e.png)
      const strut = new THREE.Mesh(v1StrutGeo, mat);
      strut.position.set(side * (5 * PX), 0.02, 0);
      strut.castShadow = true;
      shoulderPivot.add(strut);

      const innerBlade = new THREE.Mesh(v1InnerBladeGeo, mat);
      innerBlade.scale.set(side * 1.05, 1.15, 1);
      innerBlade.position.set(side * (-0.5 * PX), 0.03, -0.015);
      innerBlade.castShadow = true;
      shoulderPivot.add(innerBlade);

      const tipPivot = new THREE.Group();
      tipPivot.rotation.order = 'ZYX';
      tipPivot.position.set(side * (-1.5 * PX), 0.02, -0.01);
      const outerTip = new THREE.Mesh(v1OuterTipGeo, mat);
      outerTip.scale.set(side * 1.32, 1.32, 1);
      outerTip.castShadow = true;
      tipPivot.add(outerTip);
      elbowPivot.add(tipPivot);
      fanFlaps.push({
        pivot: tipPivot,
        foldedZ: -0.14,
        spreadZ: 0.24,
        foldedY: 0.04,
        spreadY: -0.02,
      });
    }

    return { side, shoulderPivot, elbowPivot, wristPivot, fanFlaps };
  }

  const leftV2 = assembleWing(v2Group, matV2, 1, true);
  const rightV2 = assembleWing(v2Group, matV2, -1, true);
  const leftV1 = assembleWing(v1Group, matV1, 1, false);
  const rightV1 = assembleWing(v1Group, matV1, -1, false);

  function applySingle(wing: SingleMinecraftWingRig, pose: WingPose) {
    const s = wing.side;
    const fan = THREE.MathUtils.clamp(pose.featherFan, 0, 1);

    wing.shoulderPivot.rotation.set(
      pose.shoulder.rx,
      s * pose.shoulder.ry,
      s * pose.shoulder.rz,
    );
    wing.elbowPivot.rotation.set(pose.elbow.rx, s * pose.elbow.ry, s * pose.elbow.rz);
    wing.wristPivot.rotation.set(pose.wrist.rx, s * pose.wrist.ry, s * pose.wrist.rz);

    for (let i = 0; i < wing.fanFlaps.length; i++) {
      const f = wing.fanFlaps[i];
      f.pivot.rotation.z = s * THREE.MathUtils.lerp(f.foldedZ, f.spreadZ, fan);
      f.pivot.rotation.y = s * THREE.MathUtils.lerp(f.foldedY, f.spreadY, fan);
      f.pivot.rotation.x = pose.tipCurl * 0.2;
    }
  }

  return {
    root,
    leftWing: leftV2,
    rightWing: rightV2,
    applyPose: (pose: WingPose) => {
      applySingle(leftV2, pose);
      applySingle(rightV2, pose);
      applySingle(leftV1, pose);
      applySingle(rightV1, pose);
    },
    setVariant: (variant: WingTextureVariant) => {
      v2Group.visible = variant === 'v2';
      v1Group.visible = variant === 'v1';
    },
    dispose: () => {
      geometries.forEach((g) => g.dispose());
      materials.forEach((m) => m.dispose());
      sheetV2.texture.dispose();
      sheetV1.texture.dispose();
    },
  };
}

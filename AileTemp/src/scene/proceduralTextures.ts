import * as THREE from 'three';

export interface ProceduralTextureSet {
  featherMap: THREE.CanvasTexture;
  featherEmissiveMap: THREE.CanvasTexture;
  whiteCovertMap: THREE.CanvasTexture;
  grassMap: THREE.CanvasTexture;
  rockMap: THREE.CanvasTexture;
  contactShadowMap: THREE.CanvasTexture;
  skinMaps: {
    face: THREE.CanvasTexture;
    torsoFront: THREE.CanvasTexture;
    torsoBack: THREE.CanvasTexture;
    limb: THREE.CanvasTexture;
    boot: THREE.CanvasTexture;
  };
  dispose: () => void;
}

function makeCanvas(width: number, height: number): [HTMLCanvasElement, CanvasRenderingContext2D] {
  const canvas = document.createElement('canvas');
  canvas.width = width;
  canvas.height = height;
  const ctx = canvas.getContext('2d')!;
  return [canvas, ctx];
}

function finalizeColorTexture(
  canvas: HTMLCanvasElement,
  anisotropy: number,
  repeatX = 1,
  repeatY = 1,
): THREE.CanvasTexture {
  const tex = new THREE.CanvasTexture(canvas);
  tex.colorSpace = THREE.SRGBColorSpace;
  tex.anisotropy = anisotropy;
  if (repeatX !== 1 || repeatY !== 1) {
    tex.wrapS = THREE.RepeatWrapping;
    tex.wrapT = THREE.RepeatWrapping;
    tex.repeat.set(repeatX, repeatY);
  }
  tex.needsUpdate = true;
  return tex;
}

function buildFeatherMaps(anisotropy: number): {
  featherMap: THREE.CanvasTexture;
  featherEmissiveMap: THREE.CanvasTexture;
} {
  const w = 256;
  const h = 512;
  const [canvas, ctx] = makeCanvas(w, h);
  const [emCanvas, emCtx] = makeCanvas(w, h);

  // Base dark mahogany gradient (top root -> mid blade -> fiery gold tip at bottom, v=0..1)
  // Note: Canvas y=0 is top (root of feather), y=h is bottom (pointed tip)
  const baseGrad = ctx.createLinearGradient(0, 0, 0, h);
  baseGrad.addColorStop(0.0, '#2a0904');
  baseGrad.addColorStop(0.35, '#4c1409');
  baseGrad.addColorStop(0.68, '#5f1a0c');
  baseGrad.addColorStop(0.8, '#3d0d06');
  baseGrad.addColorStop(1.0, '#2c0803');
  ctx.fillStyle = baseGrad;
  ctx.fillRect(0, 0, w, h);

  // Feather barbs (subtle angled chevron striations)
  ctx.strokeStyle = 'rgba(130, 42, 18, 0.35)';
  ctx.lineWidth = 3;
  for (let y = 16; y < h - 40; y += 12) {
    ctx.beginPath();
    ctx.moveTo(w * 0.5, y);
    ctx.lineTo(0, y + 26);
    ctx.moveTo(w * 0.5, y);
    ctx.lineTo(w, y + 26);
    ctx.stroke();
  }

  // Dark horizontal barring bands across the blade (matching Roblox Eagle wing pattern)
  const bands = [0.22, 0.38, 0.54, 0.68];
  for (const b of bands) {
    const bandY = b * h;
    const bandGrad = ctx.createLinearGradient(0, bandY - 22, 0, bandY + 22);
    bandGrad.addColorStop(0, 'rgba(18, 3, 2, 0)');
    bandGrad.addColorStop(0.5, 'rgba(16, 3, 2, 0.85)');
    bandGrad.addColorStop(1, 'rgba(18, 3, 2, 0)');
    ctx.fillStyle = bandGrad;
    ctx.fillRect(0, bandY - 22, w, 44);
  }

  // Flame-shaped golden-amber tip (y = 0.77*h .. h)
  emCtx.fillStyle = '#000000';
  emCtx.fillRect(0, 0, w, h);

  const drawTip = (targetCtx: CanvasRenderingContext2D, isEmissive: boolean) => {
    const tipGrad = targetCtx.createLinearGradient(0, h * 0.74, 0, h);
    if (isEmissive) {
      tipGrad.addColorStop(0.0, '#000000');
      tipGrad.addColorStop(0.25, '#8a3800');
      tipGrad.addColorStop(0.6, '#f59e0b');
      tipGrad.addColorStop(1.0, '#fde047');
    } else {
      tipGrad.addColorStop(0.0, '#b45309');
      tipGrad.addColorStop(0.35, '#f59e0b');
      tipGrad.addColorStop(0.75, '#fbbf24');
      tipGrad.addColorStop(1.0, '#fef08a');
    }

    targetCtx.fillStyle = tipGrad;
    targetCtx.beginPath();
    targetCtx.moveTo(0, h * 0.84);
    targetCtx.quadraticCurveTo(w * 0.18, h * 0.72, w * 0.34, h * 0.82);
    targetCtx.quadraticCurveTo(w * 0.5, h * 0.68, w * 0.66, h * 0.82);
    targetCtx.quadraticCurveTo(w * 0.82, h * 0.72, w, h * 0.84);
    targetCtx.lineTo(w, h);
    targetCtx.lineTo(0, h);
    targetCtx.closePath();
    targetCtx.fill();

    // Small golden droplet spots above the flame border
    const spots = [
      { x: w * 0.34, y: h * 0.74, r: 9 },
      { x: w * 0.65, y: h * 0.75, r: 8 },
      { x: w * 0.5, y: h * 0.67, r: 6 },
    ];
    for (const s of spots) {
      targetCtx.fillStyle = isEmissive ? '#f59e0b' : '#fbbf24';
      targetCtx.beginPath();
      targetCtx.ellipse(s.x, s.y, s.r * 0.85, s.r * 1.25, 0, 0, Math.PI * 2);
      targetCtx.fill();
    }
  };

  drawTip(ctx, false);
  drawTip(emCtx, true);

  // Subtle central rachis shaft
  ctx.fillStyle = 'rgba(28, 7, 4, 0.7)';
  ctx.fillRect(w * 0.5 - 3, 0, 6, h * 0.82);

  return {
    featherMap: finalizeColorTexture(canvas, anisotropy),
    featherEmissiveMap: finalizeColorTexture(emCanvas, anisotropy),
  };
}

function buildWhiteCovertMap(anisotropy: number): THREE.CanvasTexture {
  const w = 256;
  const h = 256;
  const [canvas, ctx] = makeCanvas(w, h);

  const grad = ctx.createLinearGradient(0, 0, 0, h);
  grad.addColorStop(0.0, '#cbd5e1');
  grad.addColorStop(0.35, '#e2e8f0');
  grad.addColorStop(0.75, '#f8fafc');
  grad.addColorStop(1.0, '#ffffff');
  ctx.fillStyle = grad;
  ctx.fillRect(0, 0, w, h);

  // Feather barb grooves
  ctx.strokeStyle = 'rgba(148, 163, 184, 0.32)';
  ctx.lineWidth = 2.5;
  for (let y = 12; y < h; y += 14) {
    ctx.beginPath();
    ctx.moveTo(w * 0.5, y);
    ctx.lineTo(0, y + 18);
    ctx.moveTo(w * 0.5, y);
    ctx.lineTo(w, y + 18);
    ctx.stroke();
  }

  return finalizeColorTexture(canvas, anisotropy);
}

function buildGrassMap(anisotropy: number): THREE.CanvasTexture {
  const size = 256;
  const [canvas, ctx] = makeCanvas(size, size);
  ctx.fillStyle = '#1e7b2e';
  ctx.fillRect(0, 0, size, size);

  // Crisp Minecraft/Roblox stylized pixel turf pattern (deterministic pseudo-random)
  const cell = 8;
  const palette = ['#196d27', '#1f7f30', '#258c36', '#165e21', '#2b963c'];
  let seed = 42;
  const rand = () => {
    seed = (seed * 1664525 + 1013904223) >>> 0;
    return seed / 0xffffffff;
  };

  for (let y = 0; y < size; y += cell) {
    for (let x = 0; x < size; x += cell) {
      const idx = Math.floor(rand() * palette.length);
      ctx.fillStyle = palette[idx];
      ctx.fillRect(x, y, cell, cell);
    }
  }

  return finalizeColorTexture(canvas, anisotropy, 12, 12);
}

function buildRockMap(anisotropy: number): THREE.CanvasTexture {
  const size = 256;
  const [canvas, ctx] = makeCanvas(size, size);
  ctx.fillStyle = '#4b5563';
  ctx.fillRect(0, 0, size, size);

  const cell = 16;
  const palette = ['#3f4956', '#4b5563', '#576272', '#374151'];
  let seed = 91;
  const rand = () => {
    seed = (seed * 1664525 + 1013904223) >>> 0;
    return seed / 0xffffffff;
  };

  for (let y = 0; y < size; y += cell) {
    for (let x = 0; x < size; x += cell) {
      ctx.fillStyle = palette[Math.floor(rand() * palette.length)];
      ctx.fillRect(x, y, cell, cell);
    }
  }

  return finalizeColorTexture(canvas, anisotropy, 3, 3);
}

function buildContactShadowMap(anisotropy: number): THREE.CanvasTexture {
  const size = 128;
  const [canvas, ctx] = makeCanvas(size, size);
  const grad = ctx.createRadialGradient(
    size / 2,
    size / 2,
    size * 0.08,
    size / 2,
    size / 2,
    size * 0.5,
  );
  grad.addColorStop(0, 'rgba(6, 18, 12, 0.72)');
  grad.addColorStop(0.55, 'rgba(6, 18, 12, 0.34)');
  grad.addColorStop(1, 'rgba(6, 18, 12, 0)');
  ctx.fillStyle = grad;
  ctx.fillRect(0, 0, size, size);

  const tex = new THREE.CanvasTexture(canvas);
  tex.anisotropy = anisotropy;
  tex.needsUpdate = true;
  return tex;
}

function buildCharacterSkinMaps(anisotropy: number) {
  // Face (front face of blocky head)
  const [fCan, fCtx] = makeCanvas(128, 128);
  fCtx.fillStyle = '#f5cba7';
  fCtx.fillRect(0, 0, 128, 128);
  // Hair bangs
  fCtx.fillStyle = '#ea580c';
  fCtx.fillRect(0, 0, 128, 32);
  fCtx.fillRect(10, 32, 22, 16);
  fCtx.fillRect(52, 32, 24, 18);
  fCtx.fillRect(96, 32, 22, 14);
  // Eyes
  fCtx.fillStyle = '#ffffff';
  fCtx.fillRect(22, 58, 26, 18);
  fCtx.fillRect(80, 58, 26, 18);
  fCtx.fillStyle = '#1e293b';
  fCtx.fillRect(28, 60, 16, 16);
  fCtx.fillRect(84, 60, 16, 16);
  fCtx.fillStyle = '#f59e0b';
  fCtx.fillRect(32, 64, 8, 8);
  fCtx.fillRect(88, 64, 8, 8);
  // Brows & calm mouth
  fCtx.fillStyle = '#7c2d12';
  fCtx.fillRect(20, 52, 28, 5);
  fCtx.fillRect(80, 52, 28, 5);
  fCtx.fillStyle = '#9a5b40';
  fCtx.fillRect(50, 96, 28, 5);

  // Torso front (vibrant tunic + white crest + crimson/black belt matching reference silhouette)
  const [tfCan, tfCtx] = makeCanvas(128, 192);
  tfCtx.fillStyle = '#22a33a';
  tfCtx.fillRect(0, 0, 128, 192);
  // Collar V
  tfCtx.fillStyle = '#f5cba7';
  tfCtx.beginPath();
  tfCtx.moveTo(46, 0);
  tfCtx.lineTo(82, 0);
  tfCtx.lineTo(64, 24);
  tfCtx.closePath();
  tfCtx.fill();
  // Chest white oval/panel
  tfCtx.fillStyle = '#f8fafc';
  tfCtx.fillRect(24, 48, 80, 102);
  // Flame black & crimson belt
  tfCtx.fillStyle = '#111827';
  tfCtx.fillRect(0, 154, 128, 26);
  tfCtx.fillStyle = '#dc2626';
  tfCtx.fillRect(10, 160, 22, 12);
  tfCtx.fillRect(96, 160, 22, 12);
  tfCtx.fillStyle = '#f59e0b';
  tfCtx.fillRect(54, 158, 20, 18);

  // Torso back (matching the red/white emblem behind the wings in Roblox reference #1 & #2)
  const [tbCan, tbCtx] = makeCanvas(128, 192);
  tbCtx.fillStyle = '#22a33a';
  tbCtx.fillRect(0, 0, 128, 192);
  tbCtx.fillStyle = '#f8fafc';
  tbCtx.beginPath();
  tbCtx.ellipse(64, 92, 34, 48, 0, 0, Math.PI * 2);
  tbCtx.fill();
  tbCtx.fillStyle = '#dc2626';
  tbCtx.beginPath();
  tbCtx.ellipse(64, 92, 27, 40, 0, 0, Math.PI * 2);
  tbCtx.fill();
  tbCtx.fillStyle = '#111827';
  tbCtx.fillRect(0, 154, 128, 26);

  // Limb (arm sleeve + brown leather gauntlet)
  const [lCan, lCtx] = makeCanvas(64, 192);
  lCtx.fillStyle = '#22a33a';
  lCtx.fillRect(0, 0, 64, 104);
  lCtx.fillStyle = '#5c240c';
  lCtx.fillRect(0, 104, 64, 88);
  lCtx.fillStyle = '#3b1506';
  lCtx.fillRect(0, 104, 64, 10);
  lCtx.fillRect(0, 146, 64, 8);

  // Boot/leg (tunic top + cream wraps + dark brown boots)
  const [bCan, bCtx] = makeCanvas(64, 192);
  bCtx.fillStyle = '#22a33a';
  bCtx.fillRect(0, 0, 64, 60);
  bCtx.fillStyle = '#fef3c7';
  bCtx.fillRect(0, 60, 64, 48);
  bCtx.fillStyle = '#5c240c';
  bCtx.fillRect(0, 108, 64, 84);
  bCtx.fillStyle = '#3b1506';
  bCtx.fillRect(0, 108, 64, 10);
  bCtx.fillRect(0, 174, 64, 18);

  return {
    face: finalizeColorTexture(fCan, anisotropy),
    torsoFront: finalizeColorTexture(tfCan, anisotropy),
    torsoBack: finalizeColorTexture(tbCan, anisotropy),
    limb: finalizeColorTexture(lCan, anisotropy),
    boot: finalizeColorTexture(bCan, anisotropy),
  };
}

export function createProceduralTextures(maxAnisotropy: number): ProceduralTextureSet {
  const anisotropy = Math.max(1, maxAnisotropy);
  const { featherMap, featherEmissiveMap } = buildFeatherMaps(anisotropy);
  const whiteCovertMap = buildWhiteCovertMap(anisotropy);
  const grassMap = buildGrassMap(anisotropy);
  const rockMap = buildRockMap(anisotropy);
  const contactShadowMap = buildContactShadowMap(anisotropy);
  const skinMaps = buildCharacterSkinMaps(anisotropy);

  return {
    featherMap,
    featherEmissiveMap,
    whiteCovertMap,
    grassMap,
    rockMap,
    contactShadowMap,
    skinMaps,
    dispose: () => {
      featherMap.dispose();
      featherEmissiveMap.dispose();
      whiteCovertMap.dispose();
      grassMap.dispose();
      rockMap.dispose();
      contactShadowMap.dispose();
      skinMaps.face.dispose();
      skinMaps.torsoFront.dispose();
      skinMaps.torsoBack.dispose();
      skinMaps.limb.dispose();
      skinMaps.boot.dispose();
    },
  };
}

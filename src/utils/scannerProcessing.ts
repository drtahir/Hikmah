import jsQR from 'jsqr';

export type WebFilterPreset =
  | 'ORIGINAL'
  | 'MAGIC'
  | 'BW'
  | 'GRAYSCALE'
  | 'TEST_PAPER'
  | 'WHITEBOARD'
  | 'DE_MOIRE';

export type WatermarkStyle = 'diagonal' | 'tiled' | 'footer';

export interface WatermarkOptions {
  enabled: boolean;
  text: string;
  style: WatermarkStyle;
  opacity: number; // 0.08 .. 0.45
  color: string;
  showPageNumber: boolean;
}

export const DEFAULT_WATERMARK: WatermarkOptions = {
  enabled: false,
  text: 'CONFIDENTIAL',
  style: 'diagonal',
  opacity: 0.22,
  color: '#DC2626',
  showPageNumber: false,
};

export type IdCollageTemplate = 'CNIC' | 'PASSPORT' | 'LICENSE' | 'COLLAGE_2' | 'COLLAGE_4';

function loadImg(src: string): Promise<HTMLImageElement> {
  return new Promise((resolve, reject) => {
    const img = new Image();
    img.crossOrigin = 'anonymous';
    img.onload = () => resolve(img);
    img.onerror = (e) => reject(e);
    img.src = src;
  });
}

function buildBlockBackgroundGrid(
  data: Uint8ClampedArray,
  w: number,
  h: number,
  gridW = 24,
  gridH = 32
): Float32Array {
  const cellW = Math.max(1, Math.floor(w / gridW));
  const cellH = Math.max(1, Math.floor(h / gridH));
  const grid = new Float32Array(gridW * gridH);
  let maxCell = 175;

  for (let gy = 0; gy < gridH; gy++) {
    const y0 = gy * cellH;
    const y1 = Math.min(h, (gy + 1) * cellH);
    const yStep = Math.max(1, Math.floor((y1 - y0) / 6));
    for (let gx = 0; gx < gridW; gx++) {
      const x0 = gx * cellW;
      const x1 = Math.min(w, (gx + 1) * cellW);
      const xStep = Math.max(1, Math.floor((x1 - x0) / 6));
      let t1 = 0, t2 = 0, t3 = 0;
      for (let y = y0; y < y1; y += yStep) {
        const row = y * w;
        for (let x = x0; x < x1; x += xStep) {
          const i = (row + x) * 4;
          const lum = 0.299 * data[i] + 0.587 * data[i + 1] + 0.114 * data[i + 2];
          if (lum > t1) {
            t3 = t2; t2 = t1; t1 = lum;
          } else if (lum > t2) {
            t3 = t2; t2 = lum;
          } else if (lum > t3) {
            t3 = lum;
          }
        }
      }
      const avg = t1 > 0 ? (t1 + t2 + t3) / 3 : 185;
      grid[gy * gridW + gx] = avg;
      if (avg > maxCell) maxCell = avg;
    }
  }

  const floor = Math.max(105, Math.min(180, maxCell * 0.52));
  for (let i = 0; i < grid.length; i++) {
    if (grid[i] < floor) grid[i] = floor;
  }

  // Smooth 3x3
  const smooth = new Float32Array(gridW * gridH);
  for (let gy = 0; gy < gridH; gy++) {
    const ym = Math.max(0, gy - 1);
    const yp = Math.min(gridH - 1, gy + 1);
    for (let gx = 0; gx < gridW; gx++) {
      const xm = Math.max(0, gx - 1);
      const xp = Math.min(gridW - 1, gx + 1);
      smooth[gy * gridW + gx] =
        (grid[ym * gridW + xm] + grid[ym * gridW + gx] * 2 + grid[ym * gridW + xp] +
          grid[gy * gridW + xm] * 2 + grid[gy * gridW + gx] * 4 + grid[gy * gridW + xp] * 2 +
          grid[yp * gridW + xm] + grid[yp * gridW + gx] * 2 + grid[yp * gridW + xp]) /
        16;
    }
  }
  return smooth;
}

function sampleBg(grid: Float32Array, gridW: number, gridH: number, x: number, y: number, w: number, h: number): number {
  const gxPos = (x / Math.max(1, w - 1)) * (gridW - 1);
  const gyPos = (y / Math.max(1, h - 1)) * (gridH - 1);
  const gx = Math.min(gridW - 2, Math.max(0, Math.floor(gxPos)));
  const gy = Math.min(gridH - 2, Math.max(0, Math.floor(gyPos)));
  const fx = gxPos - gx;
  const fy = gyPos - gy;
  const top = grid[gy * gridW + gx] * (1 - fx) + grid[gy * gridW + gx + 1] * fx;
  const bot = grid[(gy + 1) * gridW + gx] * (1 - fx) + grid[(gy + 1) * gridW + gx + 1] * fx;
  return top * (1 - fy) + bot * fy;
}

/**
 * Pixel-level enhancements for Tier 1 filters:
 * - TEST_PAPER: strips blue/red/purple pen & faint pencil handwriting while preserving black printed questions.
 * - WHITEBOARD: eliminates fluorescent overhead glare spots & saturates marker strokes vividly.
 * - DE_MOIRE: smooths rainbow screen-pixel moiré interference while keeping text crisp.
 */
export function applyTier1CanvasFilter(
  ctx: CanvasRenderingContext2D,
  w: number,
  h: number,
  filter: WebFilterPreset
) {
  if (filter !== 'TEST_PAPER' && filter !== 'WHITEBOARD' && filter !== 'DE_MOIRE') {
    return;
  }

  const imgData = ctx.getImageData(0, 0, w, h);
  const data = imgData.data;

  if (filter === 'TEST_PAPER') {
    const gridW = 24;
    const gridH = 32;
    const bgGrid = buildBlockBackgroundGrid(data, w, h, gridW, gridH);

    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const i = (y * w + x) * 4;
        const localBg = sampleBg(bgGrid, gridW, gridH, x, y, w, h);
        const gain = Math.min(3.4, Math.max(1.0, 250 / localBg));

        const r = Math.min(255, data[i] * gain);
        const g = Math.min(255, data[i + 1] * gain);
        const b = Math.min(255, data[i + 2] * gain);

        const lum = 0.299 * r + 0.587 * g + 0.114 * b;
        const chroma = Math.max(r, g, b) - Math.min(r, g, b);

        // Colored handwriting ink (blue, red, purple, green, highlighter) OR faint pencil -> bleach to pure white
        if (chroma > 22 || lum >= 132) {
          data[i] = 255;
          data[i + 1] = 255;
          data[i + 2] = 255;
        } else {
          // Neutral dark printed text -> deepen cleanly
          const ink = lum < 85 ? Math.max(0, lum * 0.35) : Math.max(0, (lum - 85) * 1.45);
          const v = Math.min(255, Math.max(0, Math.round(ink)));
          data[i] = v;
          data[i + 1] = v;
          data[i + 2] = v;
        }
      }
    }
    ctx.putImageData(imgData, 0, 0);
    return;
  }

  if (filter === 'WHITEBOARD') {
    const gridW = 24;
    const gridH = 32;
    const bgGrid = buildBlockBackgroundGrid(data, w, h, gridW, gridH);

    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const i = (y * w + x) * 4;
        const localBg = sampleBg(bgGrid, gridW, gridH, x, y, w, h);
        const gain = Math.min(3.2, Math.max(0.85, 252 / localBg));

        let r = Math.min(255, data[i] * gain);
        let g = Math.min(255, data[i + 1] * gain);
        let b = Math.min(255, data[i + 2] * gain);
        const lum = 0.299 * r + 0.587 * g + 0.114 * b;
        const chroma = Math.max(r, g, b) - Math.min(r, g, b);

        if (lum > 205 && chroma < 24) {
          // Pure glare-free matte whiteboard surface
          r = 252; g = 253; b = 255;
        } else if (chroma >= 24) {
          // Vivid dry-erase markers (blue, red, green, orange)
          const mean = (r + g + b) / 3;
          const boost = 1.65;
          r = Math.min(255, Math.max(0, mean + (r - mean) * boost));
          g = Math.min(255, Math.max(0, mean + (g - mean) * boost));
          b = Math.min(255, Math.max(0, mean + (b - mean) * boost));
        } else {
          // Black / grey markers -> deepen
          const darkFactor = 0.55;
          r *= darkFactor;
          g *= darkFactor;
          b *= darkFactor;
        }

        data[i] = Math.round(r);
        data[i + 1] = Math.round(g);
        data[i + 2] = Math.round(b);
      }
    }
    ctx.putImageData(imgData, 0, 0);
    return;
  }

  if (filter === 'DE_MOIRE') {
    // Pass 1: Smooth rainbow chrominance bands across a 5x5 neighborhood + gentle luminance smoothing
    const srcCopy = new Uint8ClampedArray(data);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        let sumCb = 0;
        let sumCr = 0;
        let sumY = 0;
        let count = 0;
        for (let dy = -2; dy <= 2; dy++) {
          const yy = Math.min(h - 1, Math.max(0, y + dy));
          for (let dx = -2; dx <= 2; dx++) {
            const xx = Math.min(w - 1, Math.max(0, x + dx));
            const idx = (yy * w + xx) * 4;
            const rr = srcCopy[idx];
            const gg = srcCopy[idx + 1];
            const bb = srcCopy[idx + 2];
            sumY += 0.299 * rr + 0.587 * gg + 0.114 * bb;
            sumCb += bb - gg;
            sumCr += rr - gg;
            count++;
          }
        }
        const i = (y * w + x) * 4;
        const r = srcCopy[i];
        const g = srcCopy[i + 1];
        const b = srcCopy[i + 2];
        const centerY = 0.299 * r + 0.587 * g + 0.114 * b;
        const avgY = sumY / count;
        // Damped high-frequency ripple suppression + crisp text contrast
        const smoothY = centerY * 0.65 + avgY * 0.35;
        const finalY = smoothY > 195 ? Math.min(255, smoothY * 1.12) : smoothY < 110 ? smoothY * 0.72 : smoothY;

        const avgCb = (sumCb / count) * 0.75;
        const avgCr = (sumCr / count) * 0.75;

        const nr = Math.min(255, Math.max(0, finalY + avgCr * 0.58));
        const ng = Math.min(255, Math.max(0, finalY - avgCr * 0.28 - avgCb * 0.18));
        const nb = Math.min(255, Math.max(0, finalY + avgCb * 0.58));

        data[i] = Math.round(nr);
        data[i + 1] = Math.round(ng);
        data[i + 2] = Math.round(nb);
      }
    }
    ctx.putImageData(imgData, 0, 0);
  }
}

/**
 * True Book Spread Dewarping & Spine Center-Shadow Removal:
 * 1. Brightens dark gutter shadow smoothly around x = width / 2.
 * 2. Compensates curved spine bow distortion before splitting Left & Right pages.
 */
export async function splitBookSpreadDewarped(srcUrl: string, quality = 0.92): Promise<[string, string]> {
  const img = await loadImg(srcUrl);
  const w = img.naturalWidth || img.width || 1200;
  const h = img.naturalHeight || img.height || 1600;

  const fullCanvas = document.createElement('canvas');
  fullCanvas.width = w;
  fullCanvas.height = h;
  const fullCtx = fullCanvas.getContext('2d');
  if (!fullCtx) return [srcUrl, srcUrl];
  fullCtx.drawImage(img, 0, 0, w, h);

  const srcData = fullCtx.getImageData(0, 0, w, h);
  const s = srcData.data;
  const outImg = fullCtx.createImageData(w, h);
  const d = outImg.data;

  const mid = w / 2;
  const spineHalfWidth = w * 0.17;
  const curveAmp = Math.max(4, h * 0.028);

  // Measure average white reference from outer left/right safe zones vs column background inside spine zone
  let outerRefSum = 0;
  let outerSamples = 0;
  for (let y = Math.floor(h * 0.15); y < Math.floor(h * 0.85); y += 8) {
    for (const xFrac of [0.15, 0.25, 0.75, 0.85]) {
      const x = Math.floor(w * xFrac);
      const i = (y * w + x) * 4;
      const lum = 0.299 * s[i] + 0.587 * s[i + 1] + 0.114 * s[i + 2];
      if (lum > 150) {
        outerRefSum += lum;
        outerSamples++;
      }
    }
  }
  const outerPaperLuma = outerSamples > 0 ? Math.min(252, Math.max(200, outerRefSum / outerSamples)) : 235;

  // Compute smoothed column white level near spine
  const colGain = new Float32Array(w);
  for (let x = 0; x < w; x++) {
    const dist = Math.abs(x - mid);
    if (dist > spineHalfWidth) {
      colGain[x] = 1.0;
    } else {
      let maxBandLuma = 0;
      let count = 0;
      let sumTop = 0;
      for (let y = Math.floor(h * 0.1); y < Math.floor(h * 0.9); y += 6) {
        const i = (y * w + x) * 4;
        const lum = 0.299 * s[i] + 0.587 * s[i + 1] + 0.114 * s[i + 2];
        if (lum > 90) {
          sumTop += lum;
          count++;
          if (lum > maxBandLuma) maxBandLuma = lum;
        }
      }
      const colWhite = count > 0 ? (sumTop / count) * 0.5 + maxBandLuma * 0.5 : maxBandLuma || 180;
      const proximity = Math.cos((dist / spineHalfWidth) * (Math.PI / 2));
      const rawGain = colWhite > 50 ? outerPaperLuma / colWhite : 1.0;
      colGain[x] = Math.min(2.15, Math.max(1.0, 1.0 + (rawGain - 1.0) * proximity));
    }
  }

  // Apply gentle dewarping (flattening spine curve toward center seam) + spine shadow removal
  for (let x = 0; x < w; x++) {
    const dist = Math.abs(x - mid);
    const spineFactor = dist < spineHalfWidth ? Math.pow(1 - dist / spineHalfWidth, 1.6) : 0;
    const gain = colGain[x];

    for (let y = 0; y < h; y++) {
      // Shift source y inward from page top/bottom curvature near binding
      const vNorm = y / Math.max(1, h - 1); // 0 top .. 1 bottom
      const bow = curveAmp * spineFactor * Math.sin(vNorm * Math.PI);
      const sy = Math.min(h - 1, Math.max(0, Math.round(y - (vNorm < 0.5 ? -bow * 0.45 : bow * 0.45))));

      const srcIdx = (sy * w + x) * 4;
      const dstIdx = (y * w + x) * 4;

      const r = Math.min(255, Math.round(s[srcIdx] * gain));
      const g = Math.min(255, Math.round(s[srcIdx + 1] * gain));
      const b = Math.min(255, Math.round(s[srcIdx + 2] * gain));
      d[dstIdx] = r;
      d[dstIdx + 1] = g;
      d[dstIdx + 2] = b;
      d[dstIdx + 3] = 255;
    }
  }

  fullCtx.putImageData(outImg, 0, 0);

  const midPx = Math.max(10, Math.floor(w / 2));
  const trimCrease = Math.min(6, Math.floor(w * 0.004));

  const renderHalf = (sx: number, sw: number) => {
    const c = document.createElement('canvas');
    c.width = sw;
    c.height = h;
    const ctx = c.getContext('2d');
    if (!ctx) return srcUrl;
    ctx.drawImage(fullCanvas, sx, 0, sw, h, 0, 0, sw, h);
    return c.toDataURL('image/jpeg', quality);
  };

  return [
    renderHalf(0, Math.max(10, midPx - trimCrease)),
    renderHalf(midPx + trimCrease, Math.max(10, w - midPx - trimCrease)),
  ];
}

/**
 * Applies a security watermark (diagonal / tiled / footer) and/or "Page X of Y" stamp onto a page image.
 */
export async function applySecurityWatermarkAndPageNum(
  srcUrl: string,
  watermark: WatermarkOptions,
  pageIndex = 0,
  totalPages = 1,
  quality = 0.9
): Promise<string> {
  if (!watermark.enabled && !watermark.showPageNumber) {
    return srcUrl;
  }
  const img = await loadImg(srcUrl);
  const w = img.naturalWidth || img.width || 1200;
  const h = img.naturalHeight || img.height || 1600;
  const canvas = document.createElement('canvas');
  canvas.width = w;
  canvas.height = h;
  const ctx = canvas.getContext('2d');
  if (!ctx) return srcUrl;

  ctx.drawImage(img, 0, 0, w, h);

  if (watermark.enabled && watermark.text.trim()) {
    const label = watermark.text.trim();
    ctx.save();
    ctx.globalAlpha = Math.min(0.65, Math.max(0.06, watermark.opacity || 0.22));
    ctx.fillStyle = watermark.color || '#DC2626';
    ctx.textAlign = 'center';
    ctx.textBaseline = 'middle';

    if (watermark.style === 'diagonal') {
      const fontSize = Math.max(28, Math.round(w * 0.085));
      ctx.font = `700 ${fontSize}px Inter, system-ui, sans-serif`;
      ctx.translate(w / 2, h / 2);
      ctx.rotate((-32 * Math.PI) / 180);
      ctx.fillText(label, 0, 0, w * 1.15);
    } else if (watermark.style === 'tiled') {
      const fontSize = Math.max(18, Math.round(w * 0.042));
      ctx.font = `700 ${fontSize}px Inter, system-ui, sans-serif`;
      const stepX = Math.max(180, w * 0.42);
      const stepY = Math.max(140, h * 0.24);
      for (let y = stepY * 0.45; y < h; y += stepY) {
        for (let x = stepX * 0.35; x < w + stepX * 0.4; x += stepX) {
          ctx.save();
          ctx.translate(x, y);
          ctx.rotate((-28 * Math.PI) / 180);
          ctx.fillText(label, 0, 0);
          ctx.restore();
        }
      }
    } else {
      // Footer strip
      const fontSize = Math.max(16, Math.round(w * 0.026));
      ctx.font = `700 ${fontSize}px Inter, system-ui, sans-serif`;
      ctx.textAlign = 'left';
      ctx.fillText(label, Math.round(w * 0.045), h - Math.round(h * 0.032));
    }
    ctx.restore();
  }

  if (watermark.showPageNumber) {
    ctx.save();
    const badgeFontSize = Math.max(15, Math.round(w * 0.022));
    ctx.font = `600 ${badgeFontSize}px Inter, system-ui, sans-serif`;
    const pageText = `Page ${pageIndex + 1} of ${Math.max(1, totalPages)}`;
    const padX = Math.round(badgeFontSize * 0.75);
    const boxH = Math.round(badgeFontSize * 1.65);
    const textW = ctx.measureText(pageText).width;
    const boxW = textW + padX * 2;
    const bx = w - boxW - Math.round(w * 0.035);
    const by = h - boxH - Math.round(h * 0.022);
    ctx.fillStyle = 'rgba(15, 23, 42, 0.72)';
    ctx.beginPath();
    ctx.roundRect(bx, by, boxW, boxH, 8);
    ctx.fill();
    ctx.fillStyle = '#FFFFFF';
    ctx.textAlign = 'center';
    ctx.textBaseline = 'middle';
    ctx.fillText(pageText, bx + boxW / 2, by + boxH / 2 + 1);
    ctx.restore();
  }

  return canvas.toDataURL('image/jpeg', quality);
}

/**
 * Composites 1 to 4 scanned images onto a print-ready A4 (1240x1754) sheet for:
 * - CNIC (Front + Back with ISO CR-80 framing & dashed cut guides)
 * - PASSPORT (Double-page Passport Bio + Visa spread framing)
 * - LICENSE (Driving License Front + Back card frame)
 * - COLLAGE_2 (2-up vertical A4 page collage)
 * - COLLAGE_4 (4-up 2x2 A4 jigsaw grid collage)
 */
export async function compositeMultiTemplateA4(
  urls: string[],
  template: IdCollageTemplate,
  quality = 0.92
): Promise<string> {
  const validUrls = urls.filter(Boolean);
  if (validUrls.length === 0) return '';

  const a4W = 1240;
  const a4H = 1754;
  const canvas = document.createElement('canvas');
  canvas.width = a4W;
  canvas.height = a4H;
  const ctx = canvas.getContext('2d');
  if (!ctx) return validUrls[0];

  ctx.fillStyle = '#FFFFFF';
  ctx.fillRect(0, 0, a4W, a4H);

  const loaded = await Promise.all(validUrls.slice(0, 4).map((u) => loadImg(u)));

  const drawContained = (
    img: HTMLImageElement,
    rx: number,
    ry: number,
    rw: number,
    rh: number,
    label?: string
  ) => {
    const iw = img.naturalWidth || img.width || 1;
    const ih = img.naturalHeight || img.height || 1;
    const scale = Math.min(rw / iw, rh / ih);
    const dw = iw * scale;
    const dh = ih * scale;
    const dx = rx + (rw - dw) / 2;
    const dy = ry + (rh - dh) / 2;
    ctx.drawImage(img, dx, dy, dw, dh);

    ctx.save();
    ctx.strokeStyle = '#94A3B8';
    ctx.lineWidth = 2;
    ctx.setLineDash([10, 8]);
    ctx.strokeRect(rx, ry, rw, rh);
    ctx.restore();

    if (label) {
      ctx.save();
      ctx.fillStyle = '#475569';
      ctx.font = '600 20px Inter, system-ui, sans-serif';
      ctx.textAlign = 'center';
      ctx.fillText(label, rx + rw / 2, ry - 14);
      ctx.restore();
    }
  };

  if (template === 'COLLAGE_4') {
    const padX = 56;
    const padY = 68;
    const gap = 36;
    const cellW = (a4W - padX * 2 - gap) / 2;
    const cellH = (a4H - padY * 2 - gap) / 2;
    const slots = [
      { x: padX, y: padY },
      { x: padX + cellW + gap, y: padY },
      { x: padX, y: padY + cellH + gap },
      { x: padX + cellW + gap, y: padY + cellH + gap },
    ];
    loaded.forEach((img, idx) => {
      const s = slots[idx];
      if (s) drawContained(img, s.x, s.y, cellW, cellH, `Item ${idx + 1}`);
    });
  } else if (template === 'PASSPORT') {
    const slotW = a4W - 140;
    const slotH = 660;
    drawContained(loaded[0], 70, 145, slotW, slotH, 'PASSPORT BIO / PHOTO PAGE');
    if (loaded[1]) {
      drawContained(loaded[1], 70, 915, slotW, slotH, 'PASSPORT VISA / ENDORSEMENT PAGE');
    }
  } else if (template === 'COLLAGE_2') {
    const slotW = a4W - 120;
    const slotH = 740;
    drawContained(loaded[0], 60, 96, slotW, slotH, 'SCAN 1');
    if (loaded[1]) {
      drawContained(loaded[1], 60, 916, slotW, slotH, 'SCAN 2');
    }
  } else {
    // CNIC or LICENSE: ISO CR-80 ratio (85.6mm x 54mm ~ 1.585:1)
    const cardW = 860;
    const cardH = Math.round(cardW / 1.585);
    const leftX = (a4W - cardW) / 2;
    const prefix = template === 'LICENSE' ? 'DRIVING LICENSE' : 'NATIONAL ID / CNIC';
    drawContained(loaded[0], leftX, 230, cardW, cardH, `${prefix} — FRONT SIDE`);
    if (loaded[1]) {
      drawContained(loaded[1], leftX, 940, cardW, cardH, `${prefix} — BACK SIDE`);
    }
  }

  return canvas.toDataURL('image/jpeg', quality);
}

/**
 * Stitches multiple document pages vertically into a continuous seamless Long Image (.jpg).
 */
export async function stitchLongImage(urls: string[], quality = 0.88): Promise<string> {
  const validUrls = urls.filter(Boolean);
  if (validUrls.length === 0) return '';
  if (validUrls.length === 1) return validUrls[0];

  const imgs = await Promise.all(validUrls.map((u) => loadImg(u)));
  const targetWidth = 1080;
  const dividerH = 14;
  // Cap total height below browser canvas limit (e.g. 14000px) cleanly
  const scaledHeights = imgs.map((im) => {
    const iw = im.naturalWidth || im.width || targetWidth;
    const ih = im.naturalHeight || im.height || 1400;
    return Math.round((ih / iw) * targetWidth);
  });
  let totalH = scaledHeights.reduce((acc, v) => acc + v, 0) + dividerH * (imgs.length - 1);
  const scaleDown = totalH > 13500 ? 13500 / totalH : 1;
  const finalW = Math.round(targetWidth * scaleDown);
  const finalDivH = Math.max(4, Math.round(dividerH * scaleDown));
  totalH = scaledHeights.reduce((acc, v) => acc + Math.round(v * scaleDown), 0) + finalDivH * (imgs.length - 1);

  const canvas = document.createElement('canvas');
  canvas.width = finalW;
  canvas.height = Math.max(100, totalH);
  const ctx = canvas.getContext('2d');
  if (!ctx) return validUrls[0];

  ctx.fillStyle = '#E2E8F0';
  ctx.fillRect(0, 0, canvas.width, canvas.height);

  let yCursor = 0;
  imgs.forEach((im, idx) => {
    const h = Math.round(scaledHeights[idx] * scaleDown);
    ctx.drawImage(im, 0, yCursor, finalW, h);
    yCursor += h + finalDivH;
  });

  return canvas.toDataURL('image/jpeg', quality);
}

export interface QrDecodeOutput {
  rawValue: string;
  format: string;
  isUrl: boolean;
}

/**
 * Decodes QR codes & barcodes using native BarcodeDetector when available, with jsQR canvas fallback.
 */
export async function decodeQrFromImageUrl(srcUrl: string): Promise<QrDecodeOutput | null> {
  const img = await loadImg(srcUrl);
  const w = img.naturalWidth || img.width || 640;
  const h = img.naturalHeight || img.height || 480;

  // 1. Try native Chromium BarcodeDetector (supports QR, EAN, Code128, PDF417, DataMatrix)
  const BD = (window as unknown as {
    BarcodeDetector?: new (opts?: { formats?: string[] }) => {
      detect: (source: HTMLImageElement | HTMLCanvasElement) => Promise<Array<{ rawValue: string; format: string }>>;
    };
  }).BarcodeDetector;

  if (BD) {
    try {
      const detector = new BD();
      const hits = await detector.detect(img);
      if (hits && hits.length > 0 && hits[0].rawValue) {
        const val = hits[0].rawValue.trim();
        return {
          rawValue: val,
          format: hits[0].format || 'barcode',
          isUrl: /^https?:\/\//i.test(val),
        };
      }
    } catch {
      // Fallback to jsQR
    }
  }

  // 2. Universal jsQR pass across original & upscaled canvas
  const maxDim = 1100;
  const scale = Math.min(1, maxDim / Math.max(w, h));
  const cw = Math.max(64, Math.round(w * scale));
  const ch = Math.max(64, Math.round(h * scale));
  const canvas = document.createElement('canvas');
  canvas.width = cw;
  canvas.height = ch;
  const ctx = canvas.getContext('2d');
  if (!ctx) return null;

  ctx.drawImage(img, 0, 0, cw, ch);
  const imageData = ctx.getImageData(0, 0, cw, ch);
  const qrHit = jsQR(imageData.data, cw, ch, { inversionAttempts: 'attemptBoth' });
  if (qrHit && qrHit.data) {
    const val = qrHit.data.trim();
    return {
      rawValue: val,
      format: 'qr_code',
      isUrl: /^https?:\/\//i.test(val),
    };
  }

  return null;
}

import React, { useEffect, useRef, useState } from 'react';
import { Check, Crop, RotateCcw, Sparkles, X } from 'lucide-react';

export interface NormalizedCropRect {
  x: number;
  y: number;
  w: number;
  h: number;
}

export type CropModalTarget =
  | {
      kind: 'IMAGE_ELEMENT';
      elementId: string;
      imageUrl: string;
    }
  | {
      kind: 'STROKES_ELEMENT';
      elementId: string;
      strokes: { x: number; y: number }[][];
      color: string;
      aspectRatio: number;
    }
  | {
      kind: 'IMAGE_PAGE';
      slotId: string;
      imageUrl: string;
    };

interface ImageCropModalProps {
  target: CropModalTarget;
  onClose: () => void;
  onApplyImageCrop: (crop: NormalizedCropRect, croppedDataUrl: string) => void;
  onApplyStrokesCrop: (crop: NormalizedCropRect, croppedStrokes: { x: number; y: number }[][]) => void;
  showToast: (msg: string) => void;
}

type HandleDir = 'nw' | 'n' | 'ne' | 'e' | 'se' | 's' | 'sw' | 'w';
type AspectPreset = 'FREE' | '1:1' | '4:3' | '16:9';

const MIN_CROP = 0.04;

const clamp = (v: number, minV: number, maxV: number) => Math.max(minV, Math.min(maxV, v));

function clipSegmentToRect(
  p0: { x: number; y: number },
  p1: { x: number; y: number },
  xmin: number,
  ymin: number,
  xmax: number,
  ymax: number
): [{ x: number; y: number }, { x: number; y: number }] | null {
  const dx = p1.x - p0.x;
  const dy = p1.y - p0.y;
  let t0 = 0;
  let t1 = 1;
  const p = [-dx, dx, -dy, dy];
  const q = [p0.x - xmin, xmax - p0.x, p0.y - ymin, ymax - p0.y];

  for (let i = 0; i < 4; i++) {
    if (Math.abs(p[i]) < 1e-9) {
      if (q[i] < 0) return null;
    } else {
      const r = q[i] / p[i];
      if (p[i] < 0) {
        if (r > t1) return null;
        if (r > t0) t0 = r;
      } else {
        if (r < t0) return null;
        if (r < t1) t1 = r;
      }
    }
  }
  if (t0 > t1) return null;
  return [
    { x: p0.x + t0 * dx, y: p0.y + t0 * dy },
    { x: p0.x + t1 * dx, y: p0.y + t1 * dy },
  ];
}

function clipStrokesToCrop(
  strokes: { x: number; y: number }[][],
  crop: NormalizedCropRect
): { x: number; y: number }[][] {
  const xmin = crop.x;
  const ymin = crop.y;
  const xmax = crop.x + crop.w;
  const ymax = crop.y + crop.h;
  const cw = Math.max(0.01, crop.w);
  const ch = Math.max(0.01, crop.h);

  const out: { x: number; y: number }[][] = [];
  for (const stroke of strokes) {
    if (stroke.length < 2) continue;
    let current: { x: number; y: number }[] = [];
    for (let i = 0; i < stroke.length - 1; i++) {
      const clipped = clipSegmentToRect(stroke[i], stroke[i + 1], xmin, ymin, xmax, ymax);
      if (clipped) {
        const a = {
          x: clamp((clipped[0].x - xmin) / cw, 0, 1),
          y: clamp((clipped[0].y - ymin) / ch, 0, 1),
        };
        const b = {
          x: clamp((clipped[1].x - xmin) / cw, 0, 1),
          y: clamp((clipped[1].y - ymin) / ch, 0, 1),
        };
        if (current.length === 0) {
          current.push(a, b);
        } else {
          const last = current[current.length - 1];
          if (Math.hypot(last.x - a.x, last.y - a.y) < 1e-4) {
            current.push(b);
          } else {
            if (current.length >= 2) out.push(current);
            current = [a, b];
          }
        }
      } else if (current.length > 0) {
        if (current.length >= 2) out.push(current);
        current = [];
      }
    }
    if (current.length >= 2) out.push(current);
  }
  return out;
}

export const ImageCropModal: React.FC<ImageCropModalProps> = ({
  target,
  onClose,
  onApplyImageCrop,
  onApplyStrokesCrop,
  showToast,
}) => {
  const containerRef = useRef<HTMLDivElement>(null);
  const stageRef = useRef<HTMLDivElement>(null);
  const loadedImgRef = useRef<HTMLImageElement | null>(null);

  const [natSize, setNatSize] = useState<{ w: number; h: number }>(() =>
    target.kind === 'STROKES_ELEMENT'
      ? { w: Math.max(200, Math.round(400 * target.aspectRatio)), h: 400 }
      : { w: 400, h: 300 }
  );
  const [stageSize, setStageSize] = useState<{ w: number; h: number }>({ w: 320, h: 240 });
  const [imageReady, setImageReady] = useState(target.kind === 'STROKES_ELEMENT');

  const [crop, setCrop] = useState<NormalizedCropRect>({ x: 0.06, y: 0.06, w: 0.88, h: 0.88 });
  const [aspectPreset, setAspectPreset] = useState<AspectPreset>('FREE');

  const dragRef = useRef<{
    mode: 'MOVE' | 'HANDLE' | 'NEW' | null;
    handle?: HandleDir;
    startX: number;
    startY: number;
    startCrop: NormalizedCropRect;
  }>({
    mode: null,
    startX: 0,
    startY: 0,
    startCrop: { x: 0.06, y: 0.06, w: 0.88, h: 0.88 },
  });

  // Load raster image natural dimensions
  useEffect(() => {
    if (target.kind === 'STROKES_ELEMENT') {
      loadedImgRef.current = null;
      setNatSize({ w: Math.max(200, Math.round(400 * target.aspectRatio)), h: 400 });
      setImageReady(true);
      return;
    }
    let cancelled = false;
    setImageReady(false);
    const img = new Image();
    img.onload = () => {
      if (cancelled) return;
      loadedImgRef.current = img;
      setNatSize({ w: Math.max(1, img.naturalWidth), h: Math.max(1, img.naturalHeight) });
      setImageReady(true);
    };
    img.onerror = () => {
      if (cancelled) return;
      showToast('Could not load image for cropping');
      onClose();
    };
    img.src = target.imageUrl;
    return () => {
      cancelled = true;
    };
  }, [target]);

  // Fit stage pixel dimensions cleanly inside modal preview container
  useEffect(() => {
    const el = containerRef.current;
    if (!el) return;
    const recompute = () => {
      const availW = Math.max(180, el.clientWidth - 16);
      const availH = Math.max(160, el.clientHeight - 16);
      const aspect = natSize.w / Math.max(1, natSize.h);
      let w = availW;
      let h = w / aspect;
      if (h > availH) {
        h = availH;
        w = h * aspect;
      }
      setStageSize({ w: Math.max(100, Math.round(w)), h: Math.max(80, Math.round(h)) });
    };
    recompute();
    const ro = new ResizeObserver(recompute);
    ro.observe(el);
    return () => ro.disconnect();
  }, [natSize.w, natSize.h]);

  const getPresetRatio = (preset: AspectPreset): number | null => {
    if (preset === '1:1') return 1;
    if (preset === '4:3') return 4 / 3;
    if (preset === '16:9') return 16 / 9;
    return null;
  };

  const applyAspectPreset = (preset: AspectPreset) => {
    setAspectPreset(preset);
    const targetPxRatio = getPresetRatio(preset);
    if (!targetPxRatio) return;

    const stageAspect = stageSize.w / Math.max(1, stageSize.h);
    // In normalized coords: (w * stageW) / (h * stageH) = targetPxRatio => w / h = targetPxRatio / stageAspect
    const normRatio = targetPxRatio / stageAspect;
    const cx = crop.x + crop.w * 0.5;
    const cy = crop.y + crop.h * 0.5;
    let nw = crop.w;
    let nh = nw / normRatio;
    if (nh > 0.94) {
      nh = 0.94;
      nw = nh * normRatio;
    }
    if (nw > 0.94) {
      nw = 0.94;
      nh = nw / normRatio;
    }
    nw = clamp(nw, MIN_CROP, 1);
    nh = clamp(nh, MIN_CROP, 1);
    const nx = clamp(cx - nw * 0.5, 0, 1 - nw);
    const ny = clamp(cy - nh * 0.5, 0, 1 - nh);
    setCrop({ x: nx, y: ny, w: nw, h: nh });
  };

  const handleAutoTrim = () => {
    setAspectPreset('FREE');
    if (target.kind === 'STROKES_ELEMENT') {
      const pts = target.strokes.flat();
      if (pts.length === 0) return;
      const minX = Math.min(...pts.map((p) => p.x));
      const maxX = Math.max(...pts.map((p) => p.x));
      const minY = Math.min(...pts.map((p) => p.y));
      const maxY = Math.max(...pts.map((p) => p.y));
      const pad = 0.04;
      const x = clamp(minX - pad, 0, 1 - MIN_CROP);
      const y = clamp(minY - pad, 0, 1 - MIN_CROP);
      const r = clamp(maxX + pad, x + MIN_CROP, 1);
      const b = clamp(maxY + pad, y + MIN_CROP, 1);
      setCrop({ x, y, w: r - x, h: b - y });
      showToast('Auto-trimmed surrounding empty margin');
      return;
    }

    const img = loadedImgRef.current;
    if (!img) return;
    const sampleMax = 256;
    const scale = Math.min(1, sampleMax / Math.max(img.naturalWidth, img.naturalHeight, 1));
    const sw = Math.max(8, Math.round(img.naturalWidth * scale));
    const sh = Math.max(8, Math.round(img.naturalHeight * scale));
    const c = document.createElement('canvas');
    c.width = sw;
    c.height = sh;
    const ctx = c.getContext('2d');
    if (!ctx) return;
    ctx.drawImage(img, 0, 0, sw, sh);
    const data = ctx.getImageData(0, 0, sw, sh).data;

    // Sample corners to estimate background color if opaque
    const cornerIdx = [0, (sw - 1) * 4, (sh - 1) * sw * 4, ((sh - 1) * sw + (sw - 1)) * 4];
    const hasAlphaBg = cornerIdx.some((idx) => data[idx + 3] < 240);
    let bgR = 255, bgG = 255, bgB = 255;
    if (!hasAlphaBg) {
      bgR = Math.round(cornerIdx.reduce((s, idx) => s + data[idx], 0) / 4);
      bgG = Math.round(cornerIdx.reduce((s, idx) => s + data[idx + 1], 0) / 4);
      bgB = Math.round(cornerIdx.reduce((s, idx) => s + data[idx + 2], 0) / 4);
    }

    let minPx = sw, maxPx = -1, minPy = sh, maxPy = -1;
    for (let py = 0; py < sh; py++) {
      for (let px = 0; px < sw; px++) {
        const i = (py * sw + px) * 4;
        const a = data[i + 3];
        const isFg = hasAlphaBg
          ? a > 18
          : Math.abs(data[i] - bgR) + Math.abs(data[i + 1] - bgG) + Math.abs(data[i + 2] - bgB) > 42;
        if (isFg) {
          if (px < minPx) minPx = px;
          if (px > maxPx) maxPx = px;
          if (py < minPy) minPy = py;
          if (py > maxPy) maxPy = py;
        }
      }
    }

    if (maxPx <= minPx || maxPy <= minPy) {
      showToast('No distinct margin detected — drag handles to select area');
      return;
    }

    const padX = 0.025;
    const padY = 0.025;
    const x = clamp(minPx / sw - padX, 0, 1 - MIN_CROP);
    const y = clamp(minPy / sh - padY, 0, 1 - MIN_CROP);
    const r = clamp((maxPx + 1) / sw + padX, x + MIN_CROP, 1);
    const b = clamp((maxPy + 1) / sh + padY, y + MIN_CROP, 1);
    setCrop({ x, y, w: r - x, h: b - y });
    showToast('Auto-trimmed surrounding margin');
  };

  const toStageNorm = (clientX: number, clientY: number) => {
    const r = stageRef.current?.getBoundingClientRect();
    if (!r || r.width <= 0 || r.height <= 0) return { x: 0.5, y: 0.5 };
    return {
      x: clamp((clientX - r.left) / r.width, 0, 1),
      y: clamp((clientY - r.top) / r.height, 0, 1),
    };
  };

  const beginHandleDrag = (e: React.PointerEvent, handle: HandleDir) => {
    e.stopPropagation();
    const pt = toStageNorm(e.clientX, e.clientY);
    dragRef.current = {
      mode: 'HANDLE',
      handle,
      startX: pt.x,
      startY: pt.y,
      startCrop: { ...crop },
    };
    stageRef.current?.setPointerCapture(e.pointerId);
  };

  const handleStagePointerDown = (e: React.PointerEvent<HTMLDivElement>) => {
    const pt = toStageNorm(e.clientX, e.clientY);
    const inside =
      pt.x >= crop.x &&
      pt.x <= crop.x + crop.w &&
      pt.y >= crop.y &&
      pt.y <= crop.y + crop.h;

    if (inside) {
      dragRef.current = {
        mode: 'MOVE',
        startX: pt.x,
        startY: pt.y,
        startCrop: { ...crop },
      };
    } else {
      dragRef.current = {
        mode: 'NEW',
        startX: pt.x,
        startY: pt.y,
        startCrop: { x: pt.x, y: pt.y, w: MIN_CROP, h: MIN_CROP },
      };
    }
    e.currentTarget.setPointerCapture(e.pointerId);
  };

  const handleStagePointerMove = (e: React.PointerEvent<HTMLDivElement>) => {
    const { mode, handle, startX, startY, startCrop } = dragRef.current;
    if (!mode) return;
    const pt = toStageNorm(e.clientX, e.clientY);

    const targetPxRatio = getPresetRatio(aspectPreset);
    const stageAspect = stageSize.w / Math.max(1, stageSize.h);
    const normRatio = targetPxRatio ? targetPxRatio / stageAspect : null;

    if (mode === 'MOVE') {
      const dx = pt.x - startX;
      const dy = pt.y - startY;
      setCrop({
        x: clamp(startCrop.x + dx, 0, 1 - startCrop.w),
        y: clamp(startCrop.y + dy, 0, 1 - startCrop.h),
        w: startCrop.w,
        h: startCrop.h,
      });
      return;
    }

    if (mode === 'NEW') {
      let x = Math.min(startX, pt.x);
      let y = Math.min(startY, pt.y);
      let w = Math.max(MIN_CROP, Math.abs(pt.x - startX));
      let h = Math.max(MIN_CROP, Math.abs(pt.y - startY));
      if (normRatio) {
        h = w / normRatio;
        if (y + h > 1) {
          h = 1 - y;
          w = h * normRatio;
        }
        if (x + w > 1) {
          w = 1 - x;
          h = w / normRatio;
        }
      }
      setCrop({
        x: clamp(x, 0, 1 - MIN_CROP),
        y: clamp(y, 0, 1 - MIN_CROP),
        w: clamp(w, MIN_CROP, 1 - x),
        h: clamp(h, MIN_CROP, 1 - y),
      });
      return;
    }

    if (mode === 'HANDLE' && handle) {
      let left = startCrop.x;
      let top = startCrop.y;
      let right = startCrop.x + startCrop.w;
      let bottom = startCrop.y + startCrop.h;

      if (handle.includes('w')) left = clamp(pt.x, 0, right - MIN_CROP);
      if (handle.includes('e')) right = clamp(pt.x, left + MIN_CROP, 1);
      if (handle.includes('n')) top = clamp(pt.y, 0, bottom - MIN_CROP);
      if (handle.includes('s')) bottom = clamp(pt.y, top + MIN_CROP, 1);

      if (normRatio) {
        let w = right - left;
        let h = bottom - top;
        if (handle === 'n' || handle === 's') {
          w = clamp(h * normRatio, MIN_CROP, 1);
          const cx = (left + right) * 0.5;
          left = clamp(cx - w * 0.5, 0, 1 - w);
          right = left + w;
          h = w / normRatio;
          if (handle === 'n') top = bottom - h;
          else bottom = top + h;
        } else {
          h = w / normRatio;
          if (handle.includes('n')) {
            if (bottom - h < 0) {
              h = bottom;
              w = h * normRatio;
              if (handle.includes('w')) left = right - w;
              else right = left + w;
            }
            top = bottom - h;
          } else {
            if (top + h > 1) {
              h = 1 - top;
              w = h * normRatio;
              if (handle.includes('w')) left = right - w;
              else right = left + w;
            }
            bottom = top + h;
          }
        }
      }

      setCrop({
        x: left,
        y: top,
        w: Math.max(MIN_CROP, right - left),
        h: Math.max(MIN_CROP, bottom - top),
      });
    }
  };

  const handleStagePointerUp = (e: React.PointerEvent<HTMLDivElement>) => {
    if (!dragRef.current.mode) return;
    dragRef.current.mode = null;
    if (e.currentTarget.hasPointerCapture(e.pointerId)) {
      e.currentTarget.releasePointerCapture(e.pointerId);
    }
  };

  const handleApply = () => {
    if (target.kind === 'STROKES_ELEMENT') {
      const clipped = clipStrokesToCrop(target.strokes, crop);
      if (clipped.length === 0) {
        showToast('No signature strokes inside the selected region');
        return;
      }
      onApplyStrokesCrop(crop, clipped);
      return;
    }

    const img = loadedImgRef.current;
    if (!img) return;
    const sx = Math.max(0, Math.round(crop.x * img.naturalWidth));
    const sy = Math.max(0, Math.round(crop.y * img.naturalHeight));
    const sw = Math.max(1, Math.min(img.naturalWidth - sx, Math.round(crop.w * img.naturalWidth)));
    const sh = Math.max(1, Math.min(img.naturalHeight - sy, Math.round(crop.h * img.naturalHeight)));

    const out = document.createElement('canvas');
    out.width = sw;
    out.height = sh;
    const ctx = out.getContext('2d');
    if (!ctx) return;
    ctx.drawImage(img, sx, sy, sw, sh, 0, 0, sw, sh);
    onApplyImageCrop(crop, out.toDataURL('image/png'));
  };

  const pixelReadout =
    target.kind === 'STROKES_ELEMENT'
      ? `${Math.round(crop.w * 100)}% × ${Math.round(crop.h * 100)}%`
      : `${Math.max(1, Math.round(crop.w * natSize.w))} × ${Math.max(1, Math.round(crop.h * natSize.h))} px`;

  return (
    <div
      className="fixed inset-0 z-50 bg-slate-950/75 backdrop-blur-xs flex items-center justify-center p-3 sm:p-4"
      onClick={onClose}
    >
      <div
        onClick={(e) => e.stopPropagation()}
        className="bg-white dark:bg-slate-900 rounded-2xl border border-slate-200 dark:border-slate-700 shadow-2xl max-w-lg w-full flex flex-col overflow-hidden"
      >
        {/* Header */}
        <div className="px-4 py-3 border-b border-slate-200 dark:border-slate-800 flex items-center justify-between">
          <div className="flex items-center gap-2">
            <div className="w-7 h-7 rounded-lg bg-teal-600/15 text-teal-600 flex items-center justify-center">
              <Crop className="w-4 h-4" />
            </div>
            <div>
              <h4 className="font-bold text-sm text-slate-900 dark:text-white">
                {target.kind === 'STROKES_ELEMENT' ? 'Crop Signature' : 'Crop Image'}
              </h4>
              <p className="text-[11px] text-slate-500">
                Drag corners to trim • Shaded outer area will be removed
              </p>
            </div>
          </div>
          <button
            type="button"
            onClick={onClose}
            className="p-1.5 rounded-lg hover:bg-slate-100 dark:hover:bg-slate-800 text-slate-500"
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        {/* Preset & Auto-Trim Bar */}
        <div className="px-4 py-2 bg-slate-50 dark:bg-slate-950/60 border-b border-slate-200 dark:border-slate-800 flex flex-wrap items-center justify-between gap-2 text-xs">
          <div className="flex items-center gap-1">
            {(['FREE', '1:1', '4:3', '16:9'] as AspectPreset[]).map((p) => (
              <button
                key={p}
                type="button"
                onClick={() => applyAspectPreset(p)}
                className={`px-2 py-1 rounded-lg font-bold transition ${
                  aspectPreset === p
                    ? 'bg-teal-600 text-white'
                    : 'bg-white dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-slate-700 dark:text-slate-300'
                }`}
              >
                {p}
              </button>
            ))}
          </div>
          <div className="flex items-center gap-1.5">
            <button
              type="button"
              onClick={handleAutoTrim}
              className="px-2.5 py-1 rounded-lg bg-amber-50 dark:bg-amber-950/40 text-amber-700 dark:text-amber-300 border border-amber-200 dark:border-amber-800 font-bold inline-flex items-center gap-1"
            >
              <Sparkles className="w-3 h-3" /> Auto-Trim
            </button>
            <button
              type="button"
              onClick={() => {
                setAspectPreset('FREE');
                setCrop({ x: 0, y: 0, w: 1, h: 1 });
              }}
              className="px-2 py-1 rounded-lg bg-slate-200/80 dark:bg-slate-800 text-slate-700 dark:text-slate-300 font-bold inline-flex items-center gap-1"
            >
              <RotateCcw className="w-3 h-3" /> Full
            </button>
          </div>
        </div>

        {/* Interactive Crop Stage */}
        <div
          ref={containerRef}
          className="h-[46vh] min-h-[240px] max-h-[420px] bg-slate-900 flex items-center justify-center p-2 select-none overflow-hidden"
        >
          {imageReady ? (
            <div
              ref={stageRef}
              onPointerDown={handleStagePointerDown}
              onPointerMove={handleStagePointerMove}
              onPointerUp={handleStagePointerUp}
              onPointerCancel={handleStagePointerUp}
              style={{ width: `${stageSize.w}px`, height: `${stageSize.h}px` }}
              className="relative shadow-2xl border border-slate-700 touch-none overflow-visible"
            >
              {/* Checkerboard transparency grid */}
              <svg className="absolute inset-0 w-full h-full pointer-events-none">
                <defs>
                  <pattern id="cropChecker" width="16" height="16" patternUnits="userSpaceOnUse">
                    <rect width="8" height="8" fill="#e2e8f0" />
                    <rect x="8" width="8" height="8" fill="#cbd5e1" />
                    <rect y="8" width="8" height="8" fill="#cbd5e1" />
                    <rect x="8" y="8" width="8" height="8" fill="#e2e8f0" />
                  </pattern>
                </defs>
                <rect width="100%" height="100%" fill="url(#cropChecker)" />
              </svg>

              {/* Target Image or Signature */}
              {target.kind === 'STROKES_ELEMENT' ? (
                <svg
                  viewBox="0 0 1000 1000"
                  preserveAspectRatio="none"
                  className="absolute inset-0 w-full h-full pointer-events-none"
                >
                  <g stroke={target.color} strokeWidth={4} fill="none" strokeLinecap="round" strokeLinejoin="round">
                    {target.strokes.map((st, si) => (
                      <path
                        key={si}
                        vectorEffect="non-scaling-stroke"
                        d={st.map((p, pi) => `${pi === 0 ? 'M' : 'L'} ${p.x * 1000} ${p.y * 1000}`).join(' ')}
                      />
                    ))}
                  </g>
                </svg>
              ) : (
                <img
                  src={target.imageUrl}
                  alt="Crop target"
                  className="absolute inset-0 w-full h-full object-fill pointer-events-none"
                />
              )}

              {/* Dark scrim masking surrounding areas to be removed */}
              <div
                style={{ left: 0, top: 0, right: 0, height: `${crop.y * 100}%` }}
                className="absolute bg-slate-950/65 pointer-events-none"
              />
              <div
                style={{ left: 0, top: `${(crop.y + crop.h) * 100}%`, right: 0, bottom: 0 }}
                className="absolute bg-slate-950/65 pointer-events-none"
              />
              <div
                style={{ left: 0, top: `${crop.y * 100}%`, width: `${crop.x * 100}%`, height: `${crop.h * 100}%` }}
                className="absolute bg-slate-950/65 pointer-events-none"
              />
              <div
                style={{
                  left: `${(crop.x + crop.w) * 100}%`,
                  top: `${crop.y * 100}%`,
                  right: 0,
                  height: `${crop.h * 100}%`,
                }}
                className="absolute bg-slate-950/65 pointer-events-none"
              />

              {/* Active Crop Box + Rule of Thirds + 8 Resize Handles */}
              <div
                style={{
                  left: `${crop.x * 100}%`,
                  top: `${crop.y * 100}%`,
                  width: `${crop.w * 100}%`,
                  height: `${crop.h * 100}%`,
                }}
                className="absolute border-2 border-teal-400 shadow-[0_0_0_1px_rgba(255,255,255,0.6)] cursor-move"
              >
                {/* Rule of thirds lines */}
                <div className="absolute inset-y-0 left-1/3 w-px bg-white/35 pointer-events-none" />
                <div className="absolute inset-y-0 left-2/3 w-px bg-white/35 pointer-events-none" />
                <div className="absolute inset-x-0 top-1/3 h-px bg-white/35 pointer-events-none" />
                <div className="absolute inset-x-0 top-2/3 h-px bg-white/35 pointer-events-none" />

                {/* Corner handles */}
                <button
                  type="button"
                  aria-label="Resize top-left"
                  onPointerDown={(e) => beginHandleDrag(e, 'nw')}
                  className="absolute -top-2.5 -left-2.5 w-5 h-5 rounded-full bg-teal-500 border-2 border-white shadow cursor-nwse-resize touch-none"
                />
                <button
                  type="button"
                  aria-label="Resize top-right"
                  onPointerDown={(e) => beginHandleDrag(e, 'ne')}
                  className="absolute -top-2.5 -right-2.5 w-5 h-5 rounded-full bg-teal-500 border-2 border-white shadow cursor-nesw-resize touch-none"
                />
                <button
                  type="button"
                  aria-label="Resize bottom-left"
                  onPointerDown={(e) => beginHandleDrag(e, 'sw')}
                  className="absolute -bottom-2.5 -left-2.5 w-5 h-5 rounded-full bg-teal-500 border-2 border-white shadow cursor-nesw-resize touch-none"
                />
                <button
                  type="button"
                  aria-label="Resize bottom-right"
                  onPointerDown={(e) => beginHandleDrag(e, 'se')}
                  className="absolute -bottom-2.5 -right-2.5 w-5 h-5 rounded-full bg-teal-500 border-2 border-white shadow cursor-nwse-resize touch-none"
                />

                {/* Edge handles */}
                <button
                  type="button"
                  aria-label="Resize top edge"
                  onPointerDown={(e) => beginHandleDrag(e, 'n')}
                  className="absolute -top-1.5 left-1/2 -translate-x-1/2 w-7 h-3 rounded-full bg-white border border-teal-600 shadow cursor-ns-resize touch-none"
                />
                <button
                  type="button"
                  aria-label="Resize bottom edge"
                  onPointerDown={(e) => beginHandleDrag(e, 's')}
                  className="absolute -bottom-1.5 left-1/2 -translate-x-1/2 w-7 h-3 rounded-full bg-white border border-teal-600 shadow cursor-ns-resize touch-none"
                />
                <button
                  type="button"
                  aria-label="Resize left edge"
                  onPointerDown={(e) => beginHandleDrag(e, 'w')}
                  className="absolute top-1/2 -left-1.5 -translate-y-1/2 w-3 h-7 rounded-full bg-white border border-teal-600 shadow cursor-ew-resize touch-none"
                />
                <button
                  type="button"
                  aria-label="Resize right edge"
                  onPointerDown={(e) => beginHandleDrag(e, 'e')}
                  className="absolute top-1/2 -right-1.5 -translate-y-1/2 w-3 h-7 rounded-full bg-white border border-teal-600 shadow cursor-ew-resize touch-none"
                />
              </div>
            </div>
          ) : (
            <span className="text-xs text-slate-400">Loading preview...</span>
          )}
        </div>

        {/* Footer */}
        <div className="px-4 py-3 border-t border-slate-200 dark:border-slate-800 flex items-center justify-between gap-2">
          <span className="text-[11px] font-mono font-bold text-slate-500 dark:text-slate-400">
            Crop: {pixelReadout}
          </span>
          <div className="flex items-center gap-2">
            <button
              type="button"
              onClick={onClose}
              className="px-3 py-1.5 rounded-xl text-xs font-bold text-slate-500 hover:bg-slate-100 dark:hover:bg-slate-800"
            >
              Cancel
            </button>
            <button
              type="button"
              disabled={!imageReady}
              onClick={handleApply}
              className="px-4 py-1.5 rounded-xl bg-teal-600 hover:bg-teal-700 text-white text-xs font-bold inline-flex items-center gap-1.5 disabled:opacity-40"
            >
              <Check className="w-3.5 h-3.5" /> Apply Crop
            </button>
          </div>
        </div>
      </div>
    </div>
  );
};

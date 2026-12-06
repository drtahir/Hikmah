import React, { useEffect, useRef, useState } from 'react';
import * as pdfjsLib from 'pdfjs-dist';
import { jsPDF } from 'jspdf';
import {
  FolderOpen, PlusSquare, Undo2, Redo2, Search, Layers, Download,
  ChevronLeft, ChevronRight, ZoomIn, ZoomOut, RotateCw, Copy, Trash2,
  X, Check, FileText, PenTool, Highlighter, Underline, Strikethrough,
  Square, Circle, Minus, ArrowRight, EyeOff, Type, Eraser, Hand,
  MousePointer, Image as ImageIcon, FilePlus2, Sparkles, Maximize2, PanelLeft, Crop
} from 'lucide-react';
import { ImageCropModal, CropModalTarget, NormalizedCropRect } from '../components/ImageCropModal';

pdfjsLib.GlobalWorkerOptions.workerSrc = new URL(
  'pdfjs-dist/build/pdf.worker.min.mjs',
  import.meta.url
).toString();

interface PdfEditorViewProps {
  showToast: (msg: string) => void;
  onOpenPdfToWord?: () => void;
}

type ToolMode =
  | 'VIEW_PAN'
  | 'TEXT_SELECT'
  | 'ADD_TEXT'
  | 'WHITE_OUT'
  | 'HIGHLIGHT'
  | 'UNDERLINE'
  | 'STRIKEOUT'
  | 'PEN_INK'
  | 'RECT'
  | 'CIRCLE'
  | 'LINE'
  | 'ARROW'
  | 'CHECK'
  | 'CROSS'
  | 'SIGNATURE'
  | 'IMAGE_STAMP'
  | 'REDACT';

type BlankStyle = 'BLANK' | 'RULED' | 'GRID';

interface PageSlot {
  id: string;
  sourceType: 'PDF_PAGE' | 'BLANK_PAGE' | 'IMAGE_PAGE';
  pdfBytes?: ArrayBuffer;
  sourcePageIdx?: number;
  rotationDeg: number;
  blankStyle?: BlankStyle;
  imageUrl?: string;
  label: string;
}

interface WordBox {
  text: string;
  xNorm: number;
  yNorm: number;
  wNorm: number;
  hNorm: number;
}

type EditorElement =
  | {
      id: string;
      kind: 'TEXT';
      pageIdx: number;
      xNorm: number;
      yNorm: number;
      wNorm: number;
      text: string;
      fontSizePt: number;
      color: string;
      bold: boolean;
      bgColor?: string;
    }
  | {
      id: string;
      kind: 'MARK';
      pageIdx: number;
      style: 'HIGHLIGHT' | 'UNDERLINE' | 'STRIKEOUT' | 'WHITE_OUT' | 'REDACT';
      xNorm: number;
      yNorm: number;
      wNorm: number;
      hNorm: number;
      color: string;
    }
  | {
      id: string;
      kind: 'SHAPE';
      pageIdx: number;
      shape: 'RECT' | 'CIRCLE' | 'LINE' | 'ARROW' | 'CHECK' | 'CROSS';
      xNorm: number;
      yNorm: number;
      wNorm: number;
      hNorm: number;
      color: string;
      strokePt: number;
    }
  | {
      id: string;
      kind: 'INK';
      pageIdx: number;
      points: { x: number; y: number }[];
      color: string;
      strokePt: number;
    }
  | {
      id: string;
      kind: 'SIG_OR_IMG';
      pageIdx: number;
      xNorm: number;
      yNorm: number;
      wNorm: number;
      hNorm: number;
      rotationDeg?: number;
      imageUrl?: string;
      strokes?: { x: number; y: number }[][];
      color: string;
    };

const PALETTE = [
  { name: 'Ink Black', hex: '#0F172A' },
  { name: 'Royal Navy', hex: '#1D4ED8' },
  { name: 'Crimson', hex: '#DC2626' },
  { name: 'Emerald', hex: '#059669' },
  { name: 'Gold', hex: '#FACC15' },
  { name: 'Cyan', hex: '#06B6D4' },
  { name: 'White', hex: '#FFFFFF' },
];

const TOOLS: { id: ToolMode; label: string; Icon: React.FC<{ className?: string }> }[] = [
  { id: 'VIEW_PAN', label: 'Move/Select', Icon: Hand },
  { id: 'TEXT_SELECT', label: 'Select Text', Icon: MousePointer },
  { id: 'ADD_TEXT', label: 'Text Box', Icon: Type },
  { id: 'WHITE_OUT', label: 'White-Out', Icon: Eraser },
  { id: 'HIGHLIGHT', label: 'Highlight', Icon: Highlighter },
  { id: 'UNDERLINE', label: 'Underline', Icon: Underline },
  { id: 'STRIKEOUT', label: 'Strikeout', Icon: Strikethrough },
  { id: 'PEN_INK', label: 'Pen Ink', Icon: PenTool },
  { id: 'RECT', label: 'Rectangle', Icon: Square },
  { id: 'CIRCLE', label: 'Circle', Icon: Circle },
  { id: 'LINE', label: 'Line', Icon: Minus },
  { id: 'ARROW', label: 'Arrow', Icon: ArrowRight },
  { id: 'CHECK', label: 'Check', Icon: Check },
  { id: 'CROSS', label: 'Cross', Icon: X },
  { id: 'SIGNATURE', label: 'Signature', Icon: FileText },
  { id: 'IMAGE_STAMP', label: 'Image', Icon: ImageIcon },
  { id: 'REDACT', label: 'Redact', Icon: EyeOff },
];

const uid = () => Math.random().toString(36).slice(2, 10) + Date.now().toString(36).slice(-4);

function renderBlankDataUrl(style: BlankStyle, rotDeg: number): string {
  const baseW = 794;
  const baseH = 1123;
  const c = document.createElement('canvas');
  c.width = baseW;
  c.height = baseH;
  const ctx = c.getContext('2d')!;
  ctx.fillStyle = '#FFFFFF';
  ctx.fillRect(0, 0, baseW, baseH);

  if (style === 'RULED') {
    ctx.strokeStyle = '#CBD5E1';
    ctx.lineWidth = 1.5;
    for (let y = 84; y < baseH - 48; y += 34) {
      ctx.beginPath();
      ctx.moveTo(64, y);
      ctx.lineTo(baseW - 64, y);
      ctx.stroke();
    }
    ctx.strokeStyle = '#FCA5A5';
    ctx.beginPath();
    ctx.moveTo(96, 0);
    ctx.lineTo(96, baseH);
    ctx.stroke();
  } else if (style === 'GRID') {
    ctx.strokeStyle = '#E2E8F0';
    ctx.lineWidth = 1;
    for (let x = 28; x < baseW; x += 28) {
      ctx.beginPath();
      ctx.moveTo(x, 0);
      ctx.lineTo(x, baseH);
      ctx.stroke();
    }
    for (let y = 28; y < baseH; y += 28) {
      ctx.beginPath();
      ctx.moveTo(0, y);
      ctx.lineTo(baseW, y);
      ctx.stroke();
    }
  }

  return rotateDataUrl(c, rotDeg);
}

function rotateDataUrl(srcCanvas: HTMLCanvasElement, rotDeg: number): string {
  const norm = ((rotDeg % 360) + 360) % 360;
  if (norm === 0) return srcCanvas.toDataURL('image/png');
  const swap = norm === 90 || norm === 270;
  const out = document.createElement('canvas');
  out.width = swap ? srcCanvas.height : srcCanvas.width;
  out.height = swap ? srcCanvas.width : srcCanvas.height;
  const ctx = out.getContext('2d')!;
  ctx.translate(out.width / 2, out.height / 2);
  ctx.rotate((norm * Math.PI) / 180);
  ctx.drawImage(srcCanvas, -srcCanvas.width / 2, -srcCanvas.height / 2);
  return out.toDataURL('image/png');
}

export const PdfEditorView: React.FC<PdfEditorViewProps> = ({ showToast, onOpenPdfToWord }) => {
  const [docName, setDocName] = useState('Untitled_Document.pdf');
  const [pageSlots, setPageSlots] = useState<PageSlot[]>([]);
  const [currentSlotIdx, setCurrentSlotIdx] = useState(0);
  const [pagePreviewUrl, setPagePreviewUrl] = useState<string | null>(null);
  const [pageAspect, setPageAspect] = useState(0.707);

  const [tool, setTool] = useState<ToolMode>('VIEW_PAN');
  const [activeColor, setActiveColor] = useState('#1D4ED8');
  const [strokePt, setStrokePt] = useState(2.8);
  const [fontSizePt, setFontSizePt] = useState(14);
  const [fontBold, setFontBold] = useState(false);
  const [zoomPct, setZoomPct] = useState(100);

  interface EditorSnapshot {
    elements: EditorElement[];
    pageSlots: PageSlot[];
    currentSlotIdx: number;
  }

  const [elements, setElements] = useState<EditorElement[]>([]);
  const [undoStack, setUndoStack] = useState<EditorSnapshot[]>([]);
  const [redoStack, setRedoStack] = useState<EditorSnapshot[]>([]);
  const [selectedId, setSelectedId] = useState<string | null>(null);

  const [wordCache, setWordCache] = useState<Record<string, WordBox[]>>({});
  const [selectedWord, setSelectedWord] = useState<WordBox | null>(null);
  const [showThumbnails, setShowThumbnails] = useState(true);
  const [thumbFilter, setThumbFilter] = useState('');
  const [pageTextCache, setPageTextCache] = useState<Record<string, string>>({});
  const [thumbCache, setThumbCache] = useState<Record<string, { url: string; aspect: number; key: string }>>({});
  const thumbItemRefs = useRef<Record<string, HTMLButtonElement | null>>({});

  // Interactive drawing & multi-touch pinch-to-zoom / two-finger rotation
  const scrollContainerRef = useRef<HTMLDivElement>(null);
  const stageRef = useRef<HTMLDivElement>(null);
  const elementsRef = useRef<EditorElement[]>(elements);
  elementsRef.current = elements;
  const pageSlotsRef = useRef<PageSlot[]>(pageSlots);
  pageSlotsRef.current = pageSlots;
  const currentSlotIdxRef = useRef<number>(currentSlotIdx);
  currentSlotIdxRef.current = currentSlotIdx;
  const undoStackRef = useRef<EditorSnapshot[]>(undoStack);
  undoStackRef.current = undoStack;
  const redoStackRef = useRef<EditorSnapshot[]>(redoStack);
  redoStackRef.current = redoStack;
  const sliderPreSnapshotRef = useRef<EditorSnapshot | null>(null);

  const [liveInk, setLiveInk] = useState<{ x: number; y: number }[]>([]);
  const [liveBox, setLiveBox] = useState<{ x1: number; y1: number; x2: number; y2: number } | null>(null);
  const dragMeta = useRef<{
    mode: 'DRAW' | 'MOVE' | 'RESIZE_CORNER' | 'ROTATE' | null;
    sx: number;
    sy: number;
    lx: number;
    ly: number;
    targetId: string | null;
    preSnapshot: EditorElement[] | null;
  }>({
    mode: null, sx: 0, sy: 0, lx: 0, ly: 0, targetId: null, preSnapshot: null
  });

  const activePointersRef = useRef<Map<number, { x: number; y: number }>>(new Map());
  const pinchMetaRef = useRef<{
    active: boolean;
    lastDist: number;
    lastAngleDeg: number;
    lastMidClientX: number;
    lastMidClientY: number;
    lastMidNormX: number;
    lastMidNormY: number;
    targetId: string | null;
    preSnapshot: EditorElement[] | null;
  }>({
    active: false,
    lastDist: 0,
    lastAngleDeg: 0,
    lastMidClientX: 0,
    lastMidClientY: 0,
    lastMidNormX: 0,
    lastMidNormY: 0,
    targetId: null,
    preSnapshot: null,
  });

  // Modals
  const [textModal, setTextModal] = useState<{ xNorm: number; yNorm: number; whiteOut: boolean; editId?: string } | null>(null);
  const [textDraft, setTextDraft] = useState('');
  const [showSigPad, setShowSigPad] = useState(false);
  const [savedSigStrokes, setSavedSigStrokes] = useState<{ x: number; y: number }[][]>([]);
  const [pendingSigPt, setPendingSigPt] = useState<{ xNorm: number; yNorm: number } | null>(null);
  const [showSearchModal, setShowSearchModal] = useState(false);
  const [searchQuery, setSearchQuery] = useState('');
  const [searchResults, setSearchResults] = useState<{ slotIdx: number; snippet: string }[]>([]);
  const [showOrganizer, setShowOrganizer] = useState(false);
  const [isExporting, setIsExporting] = useState(false);
  const [cropTarget, setCropTarget] = useState<CropModalTarget | null>(null);

  const imageInputRef = useRef<HTMLInputElement>(null);
  const imagePageInputRef = useRef<HTMLInputElement>(null);
  const mergePdfInputRef = useRef<HTMLInputElement>(null);

  const sigCanvasRef = useRef<HTMLCanvasElement>(null);
  const sigDrawingRef = useRef(false);
  const sigDraftStrokesRef = useRef<{ x: number; y: number }[][]>([]);
  const sigCurrentStrokeRef = useRef<{ x: number; y: number }[]>([]);

  const makeSnapshot = (
    els = elementsRef.current,
    slots = pageSlotsRef.current,
    slotIdx = currentSlotIdxRef.current
  ): EditorSnapshot => ({
    elements: els,
    pageSlots: slots,
    currentSlotIdx: slotIdx,
  });

  const pushUndoSnapshot = (prevSnap: EditorSnapshot) => {
    setUndoStack((u) => [...u.slice(-49), prevSnap]);
    setRedoStack([]);
  };

  const pushElements = (next: EditorElement[], customPrevElements?: EditorElement[]) => {
    pushUndoSnapshot(
      makeSnapshot(customPrevElements ?? elementsRef.current, pageSlotsRef.current, currentSlotIdxRef.current)
    );
    setElements(next);
  };

  const pushDocumentState = (
    nextSlots: PageSlot[],
    nextElements: EditorElement[],
    nextSlotIdx: number
  ) => {
    pushUndoSnapshot(makeSnapshot());
    setPageSlots(nextSlots);
    setElements(nextElements);
    setCurrentSlotIdx(Math.max(0, Math.min(Math.max(0, nextSlots.length - 1), nextSlotIdx)));
  };

  const handleUndo = () => {
    const stack = undoStackRef.current;
    if (stack.length === 0) return;
    const prev = stack[stack.length - 1];
    const currentSnap = makeSnapshot();
    setUndoStack(stack.slice(0, -1));
    setRedoStack([...redoStackRef.current.slice(-49), currentSnap]);
    setElements(prev.elements);
    setPageSlots(prev.pageSlots);
    setCurrentSlotIdx(Math.max(0, Math.min(Math.max(0, prev.pageSlots.length - 1), prev.currentSlotIdx)));
    setSelectedId(null);
    setSelectedWord(null);
  };

  const handleRedo = () => {
    const stack = redoStackRef.current;
    if (stack.length === 0) return;
    const next = stack[stack.length - 1];
    const currentSnap = makeSnapshot();
    setRedoStack(stack.slice(0, -1));
    setUndoStack([...undoStackRef.current.slice(-49), currentSnap]);
    setElements(next.elements);
    setPageSlots(next.pageSlots);
    setCurrentSlotIdx(Math.max(0, Math.min(Math.max(0, next.pageSlots.length - 1), next.currentSlotIdx)));
    setSelectedId(null);
    setSelectedWord(null);
  };

  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if (pageSlotsRef.current.length === 0) return;
      const tag = (e.target as HTMLElement | null)?.tagName;
      if (tag === 'INPUT' || tag === 'TEXTAREA' || textModal || showSigPad || showSearchModal || cropTarget) {
        return;
      }
      const mod = e.ctrlKey || e.metaKey;
      if (!mod) return;
      const key = e.key.toLowerCase();
      if (key === 'z' && !e.shiftKey) {
        if (undoStackRef.current.length > 0) {
          e.preventDefault();
          handleUndo();
          showToast('Undid last action');
        }
      } else if (key === 'y' || (key === 'z' && e.shiftKey)) {
        if (redoStackRef.current.length > 0) {
          e.preventDefault();
          handleRedo();
          showToast('Redid action');
        }
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [textModal, showSigPad, showSearchModal, cropTarget]);

  const loadPdfBuffer = async (buf: ArrayBuffer, name: string, append = false) => {
    try {
      const doc = await pdfjsLib.getDocument({ data: buf.slice(0) }).promise;
      const newSlots: PageSlot[] = Array.from({ length: doc.numPages }, (_, idx) => ({
        id: uid(),
        sourceType: 'PDF_PAGE',
        pdfBytes: buf,
        sourcePageIdx: idx,
        rotationDeg: 0,
        label: `Page ${idx + 1}`,
      }));

      if (append) {
        pushDocumentState([...pageSlotsRef.current, ...newSlots], elementsRef.current, currentSlotIdxRef.current);
        showToast(`Appended ${newSlots.length} PDF page(s)`);
      } else {
        setPageSlots(newSlots);
        setDocName(name);
        setCurrentSlotIdx(0);
        setElements([]);
        setUndoStack([]);
        setRedoStack([]);
        setSelectedId(null);
        setWordCache({});
        setPageTextCache({});
        setThumbCache({});
        setThumbFilter('');
        setSelectedWord(null);
        showToast(`Loaded ${name} (${doc.numPages} page${doc.numPages > 1 ? 's' : ''})`);
      }
    } catch {
      showToast('Could not open PDF file (if password-locked, decrypt first).');
    }
  };

  const handleOpenFile = async (e: React.ChangeEvent<HTMLInputElement>, append = false) => {
    const f = e.target.files?.[0];
    if (!f) return;
    const buf = await f.arrayBuffer();
    await loadPdfBuffer(buf, f.name, append);
    e.target.value = '';
  };

  const handleCreateSamplePdf = async () => {
    const doc = new jsPDF({ unit: 'pt', format: 'a4' });
    doc.setFont('helvetica', 'bold');
    doc.setFontSize(18);
    doc.setTextColor(15, 23, 42);
    doc.text('HIKMAH PDF EDITOR PRO — INTERACTIVE SAMPLE', 45, 70);
    doc.setFont('helvetica', 'normal');
    doc.setFontSize(11);
    doc.text('Applicant Name: Muhammad Ali', 45, 118);
    doc.text('Department: Clinical & Academic Documentation', 45, 144);
    doc.text('Reference ID: STU-2026-08412', 45, 170);
    doc.text('Instructions: Use Select Text to copy/highlight/replace any word above,', 45, 215);
    doc.text('or draw ink, place checkmarks, signatures & redact lines, then Export PDF.', 45, 235);
    doc.line(45, 310, 550, 310);
    doc.text('Authorized Signature:', 45, 345);
    doc.rect(180, 322, 220, 44);

    doc.addPage();
    doc.setFont('helvetica', 'bold');
    doc.setFontSize(15);
    doc.text('Page 2 — Page Organizer & Vector Annotations Test', 45, 70);
    doc.setFont('helvetica', 'normal');
    doc.setFontSize(11);
    doc.text('Try reordering, rotating, duplicating, or inserting Lined/Grid notes pages.', 45, 110);

    const arr = doc.output('arraybuffer');
    await loadPdfBuffer(arr, 'Sample_Editable_Document.pdf', false);
  };

  const handleCreateBlank = () => {
    setPageSlots([
      { id: uid(), sourceType: 'BLANK_PAGE', blankStyle: 'BLANK', rotationDeg: 0, label: 'Blank Page 1' }
    ]);
    setDocName('New_Blank_Document.pdf');
    setCurrentSlotIdx(0);
    setElements([]);
    setUndoStack([]);
    setRedoStack([]);
    setSelectedId(null);
    setWordCache({});
    setPageTextCache({});
    setThumbCache({});
    setThumbFilter('');
  };

  const switchToPage = (idx: number) => {
    const clampedIdx = Math.max(0, Math.min(pageSlots.length - 1, idx));
    setCurrentSlotIdx(clampedIdx);
    setSelectedId(null);
    setSelectedWord(null);
  };

  const currentSlot = pageSlots[currentSlotIdx];

  // Render active slot + extract selectable words
  useEffect(() => {
    if (!currentSlot) {
      setPagePreviewUrl(null);
      return;
    }
    let cancelled = false;
    (async () => {
      if (currentSlot.sourceType === 'BLANK_PAGE') {
        const url = renderBlankDataUrl(currentSlot.blankStyle || 'BLANK', currentSlot.rotationDeg);
        if (!cancelled) {
          const swap = currentSlot.rotationDeg % 180 !== 0;
          setPageAspect(swap ? 1123 / 794 : 794 / 1123);
          setPagePreviewUrl(url);
        }
      } else if (currentSlot.sourceType === 'IMAGE_PAGE' && currentSlot.imageUrl) {
        const img = new Image();
        img.onload = () => {
          if (cancelled) return;
          const c = document.createElement('canvas');
          c.width = img.width;
          c.height = img.height;
          c.getContext('2d')!.drawImage(img, 0, 0);
          const url = rotateDataUrl(c, currentSlot.rotationDeg);
          const swap = currentSlot.rotationDeg % 180 !== 0;
          setPageAspect(swap ? img.height / Math.max(1, img.width) : img.width / Math.max(1, img.height));
          setPagePreviewUrl(url);
        };
        img.src = currentSlot.imageUrl;
      } else if (currentSlot.sourceType === 'PDF_PAGE' && currentSlot.pdfBytes) {
        const doc = await pdfjsLib.getDocument({ data: currentSlot.pdfBytes.slice(0) }).promise;
        const page = await doc.getPage((currentSlot.sourcePageIdx ?? 0) + 1);
        const vp = page.getViewport({ scale: 1.8, rotation: (page.rotate + currentSlot.rotationDeg) % 360 });
        const canvas = document.createElement('canvas');
        canvas.width = vp.width;
        canvas.height = vp.height;
        const ctx = canvas.getContext('2d')!;
        await page.render({ canvasContext: ctx, viewport: vp, canvas }).promise;
        if (cancelled) return;
        setPageAspect(vp.width / Math.max(1, vp.height));
        setPagePreviewUrl(canvas.toDataURL('image/png'));

        if (!wordCache[currentSlot.id]) {
          const textContent = await page.getTextContent();
          const boxes: WordBox[] = [];
          textContent.items.forEach((item: any) => {
            const str = String(item.str || '').trim();
            if (!str) return;
            const tx = pdfjsLib.Util.transform(vp.transform, item.transform);
            const fontH = Math.hypot(tx[2], tx[3]) || 12;
            const totalW = (item.width || 20) * vp.scale;
            const x = tx[4];
            const yTop = tx[5] - fontH * 0.85;
            const words = str.split(/\s+/).filter(Boolean);
            let cursorX = x;
            const totalChars = Math.max(1, str.length);
            words.forEach((w) => {
              const wRatio = w.length / totalChars;
              const ww = Math.max(8, totalW * wRatio);
              boxes.push({
                text: w,
                xNorm: Math.max(0, Math.min(0.98, cursorX / vp.width)),
                yNorm: Math.max(0, Math.min(0.98, yTop / vp.height)),
                wNorm: Math.max(0.015, Math.min(1, ww / vp.width)),
                hNorm: Math.max(0.015, Math.min(0.2, (fontH * 1.15) / vp.height)),
              });
              cursorX += ww + (totalW / totalChars) * 0.8;
            });
          });
          if (!cancelled) {
            setWordCache((prev) => ({ ...prev, [currentSlot.id]: boxes }));
          }
        }
      }
    })();
    return () => { cancelled = true; };
  }, [currentSlot?.id, currentSlot?.rotationDeg, currentSlot?.blankStyle, currentSlot?.imageUrl]);

  // Render fast page thumbnails for the page-switcher sidebar
  useEffect(() => {
    if (pageSlots.length === 0) return;
    let cancelled = false;
    (async () => {
      const pdfDocPool = new Map<ArrayBuffer, pdfjsLib.PDFDocumentProxy>();
      for (const slot of pageSlots) {
        if (cancelled) return;
        const imgSig = slot.imageUrl ? `${slot.imageUrl.length}_${slot.imageUrl.slice(-12)}` : '';
        const key = `${slot.id}_${slot.rotationDeg}_${slot.blankStyle || ''}_${imgSig}`;
        const needsThumb = thumbCache[slot.id]?.key !== key;
        const needsText = slot.sourceType === 'PDF_PAGE' && Boolean(slot.pdfBytes) && pageTextCache[slot.id] === undefined;
        if (!needsThumb && !needsText) continue;

        try {
          if (slot.sourceType === 'BLANK_PAGE') {
            const fullUrl = renderBlankDataUrl(slot.blankStyle || 'BLANK', slot.rotationDeg);
            const swap = slot.rotationDeg % 180 !== 0;
            const aspect = swap ? 1123 / 794 : 794 / 1123;
            if (!cancelled) {
              setThumbCache((prev) => ({ ...prev, [slot.id]: { url: fullUrl, aspect, key } }));
            }
          } else if (slot.sourceType === 'IMAGE_PAGE' && slot.imageUrl) {
            const img = await new Promise<HTMLImageElement>((res, rej) => {
              const i = new Image();
              i.onload = () => res(i);
              i.onerror = rej;
              i.src = slot.imageUrl!;
            });
            const maxDim = 160;
            const scale = Math.min(1, maxDim / Math.max(img.width, img.height, 1));
            const c = document.createElement('canvas');
            c.width = Math.max(1, Math.round(img.width * scale));
            c.height = Math.max(1, Math.round(img.height * scale));
            c.getContext('2d')!.drawImage(img, 0, 0, c.width, c.height);
            const url = rotateDataUrl(c, slot.rotationDeg);
            const swap = slot.rotationDeg % 180 !== 0;
            const aspect = swap ? img.height / Math.max(1, img.width) : img.width / Math.max(1, img.height);
            if (!cancelled) {
              setThumbCache((prev) => ({ ...prev, [slot.id]: { url, aspect, key } }));
            }
          } else if (slot.sourceType === 'PDF_PAGE' && slot.pdfBytes) {
            let doc = pdfDocPool.get(slot.pdfBytes);
            if (!doc) {
              doc = await pdfjsLib.getDocument({ data: slot.pdfBytes.slice(0) }).promise;
              pdfDocPool.set(slot.pdfBytes, doc);
            }
            const page = await doc.getPage((slot.sourcePageIdx ?? 0) + 1);
            if (needsThumb) {
              const vpBase = page.getViewport({ scale: 1, rotation: (page.rotate + slot.rotationDeg) % 360 });
              const scale = Math.min(0.45, 160 / Math.max(vpBase.width, vpBase.height, 1));
              const vp = page.getViewport({ scale, rotation: (page.rotate + slot.rotationDeg) % 360 });
              const canvas = document.createElement('canvas');
              canvas.width = Math.max(1, Math.round(vp.width));
              canvas.height = Math.max(1, Math.round(vp.height));
              const ctx = canvas.getContext('2d')!;
              await page.render({ canvasContext: ctx, viewport: vp, canvas }).promise;
              const url = canvas.toDataURL('image/jpeg', 0.82);
              const aspect = vp.width / Math.max(1, vp.height);
              if (!cancelled) {
                setThumbCache((prev) => ({ ...prev, [slot.id]: { url, aspect, key } }));
              }
            }
            if (needsText) {
              const tc = await page.getTextContent();
              const fullText = tc.items.map((it: any) => String(it.str || '')).join(' ').replace(/\s+/g, ' ').trim();
              if (!cancelled) {
                setPageTextCache((prev) => ({ ...prev, [slot.id]: fullText }));
              }
            }
          }
        } catch {
          // Skip failed thumbnail gracefully
        }
      }
    })();
    return () => { cancelled = true; };
  }, [pageSlots]);

  // Keep active thumbnail visible in sidebar when switching pages
  useEffect(() => {
    const slot = pageSlots[currentSlotIdx];
    if (!slot || !showThumbnails) return;
    thumbItemRefs.current[slot.id]?.scrollIntoView({ block: 'nearest', behavior: 'smooth' });
  }, [currentSlotIdx, showThumbnails, pageSlots]);

  const toNorm = (clientX: number, clientY: number) => {
    const r = stageRef.current?.getBoundingClientRect();
    if (!r || r.width <= 0 || r.height <= 0) return { x: 0.5, y: 0.5 };
    return {
      x: Math.max(0, Math.min(1, (clientX - r.left) / r.width)),
      y: Math.max(0, Math.min(1, (clientY - r.top) / r.height)),
    };
  };

  const clamp = (v: number, minV: number, maxV: number) => Math.max(minV, Math.min(maxV, v));

  const normalizeAngleDeg = (deg: number) => {
    let a = ((deg + 180) % 360 + 360) % 360 - 180;
    if (a <= -180) a += 360;
    return a;
  };

  const elementBounds = (el: EditorElement) => {
    if (el.kind === 'TEXT') {
      const lines = el.text.split('\n').length;
      return { x: el.xNorm, y: el.yNorm, w: Math.max(0.1, el.wNorm), h: Math.min(0.45, Math.max(0.03, (el.fontSizePt * 1.35 * lines) / 842)) };
    }
    if (el.kind === 'INK') {
      const xs = el.points.map((p) => p.x);
      const ys = el.points.map((p) => p.y);
      const minX = Math.min(...xs), maxX = Math.max(...xs);
      const minY = Math.min(...ys), maxY = Math.max(...ys);
      return { x: minX, y: minY, w: Math.max(0.03, maxX - minX), h: Math.max(0.03, maxY - minY) };
    }
    return { x: el.xNorm, y: el.yNorm, w: el.wNorm, h: el.hNorm };
  };

  const moveElementBy = (el: EditorElement, dx: number, dy: number): EditorElement => {
    if (el.kind === 'INK') {
      return {
        ...el,
        points: el.points.map((p) => ({ x: clamp(p.x + dx, 0, 1), y: clamp(p.y + dy, 0, 1) })),
      };
    }
    const b = elementBounds(el);
    return {
      ...el,
      xNorm: clamp(el.xNorm + dx, 0, Math.max(0, 1 - b.w)),
      yNorm: clamp(el.yNorm + dy, 0, Math.max(0, 1 - b.h)),
    };
  };

  const scaleAndRotateElementCentered = (
    el: EditorElement,
    factor: number,
    deltaDeg: number,
    panDx: number,
    panDy: number
  ): EditorElement => {
    if (el.kind === 'TEXT') {
      const nw = clamp(el.wNorm * factor, 0.08, 0.96);
      const cx = el.xNorm + el.wNorm * 0.5 + panDx;
      const cy = el.yNorm + panDy;
      return {
        ...el,
        fontSizePt: clamp(el.fontSizePt * factor, 6, 64),
        wNorm: nw,
        xNorm: clamp(cx - nw * 0.5, 0, Math.max(0, 1 - nw)),
        yNorm: clamp(cy, 0, 0.96),
      };
    }
    if (el.kind === 'INK') {
      const xs = el.points.map((p) => p.x);
      const ys = el.points.map((p) => p.y);
      const cx = (Math.min(...xs) + Math.max(...xs)) * 0.5;
      const cy = (Math.min(...ys) + Math.max(...ys)) * 0.5;
      return {
        ...el,
        points: el.points.map((p) => ({
          x: clamp(cx + (p.x - cx) * factor + panDx, 0, 1),
          y: clamp(cy + (p.y - cy) * factor + panDy, 0, 1),
        })),
        strokePt: clamp(el.strokePt * factor, 1, 16),
      };
    }
    if (el.kind === 'SIG_OR_IMG') {
      const safeW = Math.max(0.01, el.wNorm);
      const safeH = Math.max(0.01, el.hNorm);
      const maxF = Math.min(0.98 / safeW, 0.98 / safeH);
      const minF = Math.max(0.03 / safeW, 0.02 / safeH);
      const applied = clamp(factor, minF, maxF);
      const nw = clamp(safeW * applied, 0.03, 0.98);
      const nh = clamp(safeH * applied, 0.02, 0.98);
      const cx = el.xNorm + el.wNorm * 0.5 + panDx;
      const cy = el.yNorm + el.hNorm * 0.5 + panDy;
      return {
        ...el,
        xNorm: clamp(cx - nw * 0.5, 0, Math.max(0, 1 - nw)),
        yNorm: clamp(cy - nh * 0.5, 0, Math.max(0, 1 - nh)),
        wNorm: nw,
        hNorm: nh,
        rotationDeg: normalizeAngleDeg((el.rotationDeg || 0) + deltaDeg),
      };
    }
    const nw = clamp(el.wNorm * factor, 0.02, 0.98);
    const nh = clamp(el.hNorm * factor, el.kind === 'MARK' ? 0.015 : 0.02, 0.98);
    const cx = el.xNorm + el.wNorm * 0.5 + panDx;
    const cy = el.yNorm + el.hNorm * 0.5 + panDy;
    return {
      ...el,
      xNorm: clamp(cx - nw * 0.5, 0, Math.max(0, 1 - nw)),
      yNorm: clamp(cy - nh * 0.5, 0, Math.max(0, 1 - nh)),
      wNorm: nw,
      hNorm: nh,
    };
  };

  const scaleElementCentered = (el: EditorElement, factor: number, panDx: number, panDy: number): EditorElement =>
    scaleAndRotateElementCentered(el, factor, 0, panDx, panDy);

  const resizeElementByCorner = (el: EditorElement, cornerX: number, cornerY: number, dx: number, dy: number): EditorElement => {
    if (el.kind === 'SIG_OR_IMG') {
      const rotDeg = el.rotationDeg || 0;
      if (Math.abs(rotDeg) > 0.5) {
        const cx = el.xNorm + el.wNorm * 0.5;
        const cy = el.yNorm + el.hNorm * 0.5;
        const vx = (cornerX - cx) * pageAspect;
        const vy = cornerY - cy;
        const rad = (-rotDeg * Math.PI) / 180;
        const lx = (vx * Math.cos(rad) - vy * Math.sin(rad)) / Math.max(0.2, pageAspect);
        const ly = vx * Math.sin(rad) + vy * Math.cos(rad);
        const nw = clamp(lx * 2, 0.03, 0.98);
        const nh = clamp(ly * 2, 0.02, 0.98);
        return {
          ...el,
          xNorm: clamp(cx - nw * 0.5, 0, Math.max(0, 1 - nw)),
          yNorm: clamp(cy - nh * 0.5, 0, Math.max(0, 1 - nh)),
          wNorm: nw,
          hNorm: nh,
        };
      }
      return {
        ...el,
        wNorm: clamp(cornerX - el.xNorm, 0.03, Math.max(0.03, 1 - el.xNorm)),
        hNorm: clamp(cornerY - el.yNorm, 0.02, Math.max(0.02, 1 - el.yNorm)),
      };
    }
    if (el.kind === 'SHAPE' || el.kind === 'MARK') {
      const minW = 0.02;
      const minH = el.kind === 'MARK' ? 0.015 : 0.02;
      return {
        ...el,
        wNorm: clamp(cornerX - el.xNorm, minW, Math.max(minW, 1 - el.xNorm)),
        hNorm: clamp(cornerY - el.yNorm, minH, Math.max(minH, 1 - el.yNorm)),
      };
    }
    if (el.kind === 'TEXT') {
      const nw = clamp(cornerX - el.xNorm, 0.08, Math.max(0.08, 1 - el.xNorm));
      const factor = clamp(nw / Math.max(0.08, el.wNorm), 0.85, 1.18);
      return {
        ...el,
        wNorm: nw,
        fontSizePt: clamp(el.fontSizePt * factor, 6, 64),
      };
    }
    const factor = clamp(1 + (dx + dy) * 0.9, 0.85, 1.18);
    return scaleElementCentered(el, factor, 0, 0);
  };

  const setElementSizeFraction = (el: EditorElement, frac: number): EditorElement => {
    const f = clamp(frac, 0, 1);
    if (el.kind === 'TEXT') {
      const newPt = 6 + f * 58;
      const nw = clamp(0.10 + f * 0.84, 0.08, Math.max(0.08, 1 - el.xNorm));
      return { ...el, fontSizePt: newPt, wNorm: nw };
    }
    if (el.kind === 'INK') {
      const b = elementBounds(el);
      const targetW = 0.03 + f * 0.92;
      const factor = clamp(targetW / Math.max(0.03, b.w), 0.25, 4);
      return scaleElementCentered(el, factor, 0, 0);
    }
    const ratio = el.hNorm / Math.max(0.01, el.wNorm);
    const minW = el.kind === 'SIG_OR_IMG' ? 0.03 : 0.02;
    const minH = el.kind === 'MARK' ? 0.015 : 0.02;
    const nw = clamp(0.03 + f * 0.92, minW, Math.max(minW, 1 - el.xNorm));
    const nh = clamp(nw * ratio, minH, Math.max(minH, 1 - el.yNorm));
    return { ...el, wNorm: nw, hNorm: nh };
  };

  const isPointInElement = (el: EditorElement, x: number, y: number, pad = 0.025) => {
    if (el.kind === 'SIG_OR_IMG' && Math.abs(el.rotationDeg || 0) > 0.5) {
      const cx = el.xNorm + el.wNorm * 0.5;
      const cy = el.yNorm + el.hNorm * 0.5;
      const vx = (x - cx) * pageAspect;
      const vy = y - cy;
      const rad = (-(el.rotationDeg || 0) * Math.PI) / 180;
      const lx = (vx * Math.cos(rad) - vy * Math.sin(rad)) / Math.max(0.2, pageAspect);
      const ly = vx * Math.sin(rad) + vy * Math.cos(rad);
      return Math.abs(lx) <= el.wNorm * 0.5 + pad && Math.abs(ly) <= el.hNorm * 0.5 + pad;
    }
    const b = elementBounds(el);
    return x >= b.x - pad && x <= b.x + b.w + pad && y >= b.y - pad && y <= b.y + b.h + pad;
  };

  const findHitElement = (x: number, y: number, pad = 0.025) => {
    const pageEls = elementsRef.current.filter((el) => el.pageIdx === currentSlotIdx);
    return [...pageEls].reverse().find((el) => isPointInElement(el, x, y, pad));
  };

  const getTwoFingerMetrics = (pts: { x: number; y: number }[]) => {
    const dx = pts[1].x - pts[0].x;
    const dy = pts[1].y - pts[0].y;
    const dist = Math.max(12, Math.hypot(dx, dy));
    const angleDeg = (Math.atan2(dy, dx) * 180) / Math.PI;
    const midClientX = (pts[0].x + pts[1].x) * 0.5;
    const midClientY = (pts[0].y + pts[1].y) * 0.5;
    return { dist, angleDeg, midClientX, midClientY };
  };

  const handleCornerResizePointerDown = (e: React.PointerEvent<HTMLButtonElement>) => {
    e.stopPropagation();
    activePointersRef.current.set(e.pointerId, { x: e.clientX, y: e.clientY });
    if (activePointersRef.current.size >= 2) {
      handleStagePointerDown(e as unknown as React.PointerEvent<HTMLDivElement>);
      return;
    }
    if (!selectedId) return;
    const { x, y } = toNorm(e.clientX, e.clientY);
    dragMeta.current = {
      mode: 'RESIZE_CORNER',
      sx: x,
      sy: y,
      lx: x,
      ly: y,
      targetId: selectedId,
      preSnapshot: elementsRef.current,
    };
    e.currentTarget.setPointerCapture(e.pointerId);
  };

  const handleCornerResizePointerMove = (e: React.PointerEvent<HTMLButtonElement>) => {
    if (pinchMetaRef.current.active) {
      handleStagePointerMove(e as unknown as React.PointerEvent<HTMLDivElement>);
      return;
    }
    if (dragMeta.current.mode !== 'RESIZE_CORNER' || !dragMeta.current.targetId) return;
    e.stopPropagation();
    const { x, y } = toNorm(e.clientX, e.clientY);
    const dx = x - dragMeta.current.lx;
    const dy = y - dragMeta.current.ly;
    dragMeta.current.lx = x;
    dragMeta.current.ly = y;
    const tid = dragMeta.current.targetId;
    setElements((prev) => prev.map((el) => (el.id === tid ? resizeElementByCorner(el, x, y, dx, dy) : el)));
  };

  const handleCornerResizePointerUp = (e: React.PointerEvent<HTMLButtonElement>) => {
    activePointersRef.current.delete(e.pointerId);
    if (pinchMetaRef.current.active) {
      finishStagePointer(e.pointerId);
      return;
    }
    if (dragMeta.current.mode !== 'RESIZE_CORNER') return;
    e.stopPropagation();
    const snap = dragMeta.current.preSnapshot;
    dragMeta.current.mode = null;
    dragMeta.current.targetId = null;
    dragMeta.current.preSnapshot = null;
    if (snap && snap !== elementsRef.current) {
      pushUndoSnapshot(makeSnapshot(snap, pageSlotsRef.current, currentSlotIdxRef.current));
    }
  };

  const handleRotatePointerDown = (e: React.PointerEvent<HTMLButtonElement>) => {
    e.stopPropagation();
    if (!selectedId) return;
    const { x, y } = toNorm(e.clientX, e.clientY);
    dragMeta.current = {
      mode: 'ROTATE',
      sx: x,
      sy: y,
      lx: x,
      ly: y,
      targetId: selectedId,
      preSnapshot: elementsRef.current,
    };
    e.currentTarget.setPointerCapture(e.pointerId);
  };

  const handleRotatePointerMove = (e: React.PointerEvent<HTMLButtonElement>) => {
    if (dragMeta.current.mode !== 'ROTATE' || !dragMeta.current.targetId) return;
    e.stopPropagation();
    const r = stageRef.current?.getBoundingClientRect();
    if (!r) return;
    const tid = dragMeta.current.targetId;
    setElements((prev) =>
      prev.map((el) => {
        if (el.id !== tid || el.kind !== 'SIG_OR_IMG') return el;
        const cxPx = r.left + (el.xNorm + el.wNorm * 0.5) * r.width;
        const cyPx = r.top + (el.yNorm + el.hNorm * 0.5) * r.height;
        let deg = normalizeAngleDeg((Math.atan2(e.clientY - cyPx, e.clientX - cxPx) * 180) / Math.PI + 90);
        for (const cardinal of [0, 90, -90, 180]) {
          if (Math.abs(deg - cardinal) < 2.2) {
            deg = cardinal;
            break;
          }
        }
        return { ...el, rotationDeg: deg };
      })
    );
  };

  const handleRotatePointerUp = (e: React.PointerEvent<HTMLButtonElement>) => {
    if (dragMeta.current.mode !== 'ROTATE') return;
    e.stopPropagation();
    const snap = dragMeta.current.preSnapshot;
    dragMeta.current.mode = null;
    dragMeta.current.targetId = null;
    dragMeta.current.preSnapshot = null;
    if (snap && snap !== elementsRef.current) {
      pushUndoSnapshot(makeSnapshot(snap, pageSlotsRef.current, currentSlotIdxRef.current));
    }
  };

  const handleStagePointerDown = (e: React.PointerEvent<HTMLDivElement>) => {
    if (!currentSlot) return;
    if (e.pointerType === 'mouse') {
      activePointersRef.current.clear();
    }
    const { x, y } = toNorm(e.clientX, e.clientY);
    activePointersRef.current.set(e.pointerId, { x: e.clientX, y: e.clientY });

    // Multi-touch 2-finger pinch-to-zoom & rotation gesture
    if (activePointersRef.current.size === 2) {
      const pts = Array.from(activePointersRef.current.values());
      const { dist, angleDeg, midClientX, midClientY } = getTwoFingerMetrics(pts);
      const midNorm = toNorm(midClientX, midClientY);
      const p0Norm = toNorm(pts[0].x, pts[0].y);
      const p1Norm = toNorm(pts[1].x, pts[1].y);

      const currentSel = selectedId ? elementsRef.current.find((el) => el.id === selectedId && el.pageIdx === currentSlotIdx) : undefined;
      const hitAtPinch =
        currentSel?.id ||
        findHitElement(midNorm.x, midNorm.y, 0.06)?.id ||
        findHitElement(p0Norm.x, p0Norm.y, 0.04)?.id ||
        findHitElement(p1Norm.x, p1Norm.y, 0.04)?.id ||
        null;
      if (hitAtPinch && !selectedId) setSelectedId(hitAtPinch);

      const carriedPreSnapshot = dragMeta.current.preSnapshot ?? elementsRef.current;
      dragMeta.current = { mode: null, sx: 0, sy: 0, lx: 0, ly: 0, targetId: null, preSnapshot: null };
      setLiveInk([]);
      setLiveBox(null);
      pinchMetaRef.current = {
        active: true,
        lastDist: dist,
        lastAngleDeg: angleDeg,
        lastMidClientX: midClientX,
        lastMidClientY: midClientY,
        lastMidNormX: midNorm.x,
        lastMidNormY: midNorm.y,
        targetId: hitAtPinch,
        preSnapshot: hitAtPinch ? carriedPreSnapshot : null,
      };
      return;
    }

    if (tool === 'TEXT_SELECT') {
      const words = wordCache[currentSlot.id] || [];
      const hit = words.find((w) => x >= w.xNorm - 0.01 && x <= w.xNorm + w.wNorm + 0.01 && y >= w.yNorm - 0.01 && y <= w.yNorm + w.hNorm + 0.01);
      setSelectedWord(hit || null);
      if (!hit) showToast('Tap directly on a text word to select');
      return;
    }

    if (tool === 'ADD_TEXT' || tool === 'WHITE_OUT') {
      setTextDraft('');
      setTextModal({ xNorm: x, yNorm: y, whiteOut: tool === 'WHITE_OUT' });
      return;
    }

    if (tool === 'CHECK' || tool === 'CROSS') {
      const el: EditorElement = {
        id: uid(),
        kind: 'SHAPE',
        pageIdx: currentSlotIdx,
        shape: tool,
        xNorm: Math.max(0, Math.min(0.94, x - 0.025)),
        yNorm: Math.max(0, Math.min(0.94, y - 0.025)),
        wNorm: 0.05,
        hNorm: 0.05,
        color: activeColor === '#FFFFFF' ? '#059669' : activeColor,
        strokePt,
      };
      pushElements([...elements, el]);
      setSelectedId(el.id);
      setTool('VIEW_PAN');
      return;
    }

    if (tool === 'SIGNATURE') {
      if (savedSigStrokes.length === 0) {
        setPendingSigPt({ xNorm: x, yNorm: y });
        setShowSigPad(true);
      } else {
        const el: EditorElement = {
          id: uid(),
          kind: 'SIG_OR_IMG',
          pageIdx: currentSlotIdx,
          xNorm: Math.max(0.02, Math.min(0.7, x - 0.14)),
          yNorm: Math.max(0.02, Math.min(0.85, y - 0.05)),
          wNorm: 0.28,
          hNorm: 0.11,
          rotationDeg: 0,
          strokes: savedSigStrokes,
          color: activeColor === '#FFFFFF' ? '#0F172A' : activeColor,
        };
        pushElements([...elements, el]);
        setSelectedId(el.id);
        setTool('VIEW_PAN');
        showToast('Signature placed — drag to move, pinch 2 fingers to zoom & rotate');
      }
      return;
    }

    if (tool === 'IMAGE_STAMP') {
      imageInputRef.current?.click();
      return;
    }

    if (tool === 'VIEW_PAN') {
      // Check if user grabbed near unrotated selected bottom-right corner handle directly
      const currentSel = selectedId ? elementsRef.current.find((el) => el.id === selectedId) : undefined;
      if (currentSel && (currentSel.kind !== 'SIG_OR_IMG' || Math.abs(currentSel.rotationDeg || 0) < 0.5)) {
        const b = elementBounds(currentSel);
        if (Math.abs(x - (b.x + b.w)) <= 0.045 && Math.abs(y - (b.y + b.h)) <= 0.045) {
          dragMeta.current = {
            mode: 'RESIZE_CORNER',
            sx: x, sy: y, lx: x, ly: y,
            targetId: currentSel.id,
            preSnapshot: elementsRef.current,
          };
          e.currentTarget.setPointerCapture(e.pointerId);
          return;
        }
      }

      const hit = findHitElement(x, y, 0.02);
      setSelectedId(hit ? hit.id : null);
      if (hit) {
        dragMeta.current = {
          mode: 'MOVE',
          sx: x, sy: y, lx: x, ly: y,
          targetId: hit.id,
          preSnapshot: elementsRef.current,
        };
        e.currentTarget.setPointerCapture(e.pointerId);
      }
      return;
    }

    // Drag-drawing tools
    dragMeta.current = { mode: 'DRAW', sx: x, sy: y, lx: x, ly: y, targetId: null, preSnapshot: null };
    e.currentTarget.setPointerCapture(e.pointerId);
    if (tool === 'PEN_INK') {
      setLiveInk([{ x, y }]);
    } else {
      setLiveBox({ x1: x, y1: y, x2: x, y2: y });
    }
  };

  const handleStagePointerMove = (e: React.PointerEvent<HTMLDivElement>) => {
    if (activePointersRef.current.has(e.pointerId)) {
      activePointersRef.current.set(e.pointerId, { x: e.clientX, y: e.clientY });
    }

    if (pinchMetaRef.current.active && activePointersRef.current.size >= 2) {
      const pts = Array.from(activePointersRef.current.values());
      const { dist, angleDeg, midClientX, midClientY } = getTwoFingerMetrics(pts);
      const factor = clamp(dist / Math.max(12, pinchMetaRef.current.lastDist), 0.72, 1.38);

      let dAngle = angleDeg - pinchMetaRef.current.lastAngleDeg;
      if (dAngle > 180) dAngle -= 360;
      if (dAngle < -180) dAngle += 360;

      const midNorm = toNorm(midClientX, midClientY);
      const panDx = midNorm.x - pinchMetaRef.current.lastMidNormX;
      const panDy = midNorm.y - pinchMetaRef.current.lastMidNormY;
      const clientPanX = midClientX - pinchMetaRef.current.lastMidClientX;
      const clientPanY = midClientY - pinchMetaRef.current.lastMidClientY;

      pinchMetaRef.current.lastDist = dist;
      pinchMetaRef.current.lastAngleDeg = angleDeg;
      pinchMetaRef.current.lastMidClientX = midClientX;
      pinchMetaRef.current.lastMidClientY = midClientY;
      pinchMetaRef.current.lastMidNormX = midNorm.x;
      pinchMetaRef.current.lastMidNormY = midNorm.y;

      const tid = pinchMetaRef.current.targetId;
      if (tid) {
        setElements((prev) =>
          prev.map((el) => (el.id === tid ? scaleAndRotateElementCentered(el, factor, dAngle, panDx, panDy) : el))
        );
      } else {
        setZoomPct((z) => clamp(Math.round(z * factor * 10) / 10, 50, 300));
        if (scrollContainerRef.current) {
          scrollContainerRef.current.scrollLeft -= clientPanX;
          scrollContainerRef.current.scrollTop -= clientPanY;
        }
      }
      return;
    }

    if (!dragMeta.current.mode) return;
    const { x, y } = toNorm(e.clientX, e.clientY);
    const dx = x - dragMeta.current.lx;
    const dy = y - dragMeta.current.ly;
    dragMeta.current.lx = x;
    dragMeta.current.ly = y;

    if (dragMeta.current.mode === 'RESIZE_CORNER' && dragMeta.current.targetId) {
      const tid = dragMeta.current.targetId;
      setElements((prev) => prev.map((el) => (el.id === tid ? resizeElementByCorner(el, x, y, dx, dy) : el)));
      return;
    }

    if (dragMeta.current.mode === 'MOVE' && dragMeta.current.targetId) {
      const tid = dragMeta.current.targetId;
      setElements((prev) => prev.map((el) => (el.id === tid ? moveElementBy(el, dx, dy) : el)));
      return;
    }

    if (tool === 'PEN_INK') {
      setLiveInk((prev) => [...prev, { x, y }]);
    } else {
      setLiveBox({ x1: dragMeta.current.sx, y1: dragMeta.current.sy, x2: x, y2: y });
    }
  };

  const finishStagePointer = (pointerId: number) => {
    activePointersRef.current.delete(pointerId);

    if (pinchMetaRef.current.active && activePointersRef.current.size < 2) {
      const snap = pinchMetaRef.current.preSnapshot;
      const hadTarget = Boolean(pinchMetaRef.current.targetId);
      pinchMetaRef.current = {
        active: false,
        lastDist: 0,
        lastAngleDeg: 0,
        lastMidClientX: 0,
        lastMidClientY: 0,
        lastMidNormX: 0,
        lastMidNormY: 0,
        targetId: null,
        preSnapshot: null,
      };
      if (hadTarget && snap && snap !== elementsRef.current) {
        pushUndoSnapshot(makeSnapshot(snap, pageSlotsRef.current, currentSlotIdxRef.current));
      }
      return;
    }

    if (!dragMeta.current.mode) return;
    const { mode, sx, sy, lx, ly, preSnapshot } = dragMeta.current;
    dragMeta.current = { mode: null, sx: 0, sy: 0, lx: 0, ly: 0, targetId: null, preSnapshot: null };

    if (mode === 'MOVE' || mode === 'RESIZE_CORNER' || mode === 'ROTATE') {
      if (preSnapshot && preSnapshot !== elementsRef.current) {
        pushUndoSnapshot(makeSnapshot(preSnapshot, pageSlotsRef.current, currentSlotIdxRef.current));
      }
      return;
    }

    if (tool === 'PEN_INK' && liveInk.length >= 2) {
      const el: EditorElement = {
        id: uid(),
        kind: 'INK',
        pageIdx: currentSlotIdx,
        points: liveInk,
        color: activeColor,
        strokePt,
      };
      pushElements([...elements, el]);
      setSelectedId(el.id);
    } else if (liveBox) {
      const nx = Math.min(sx, lx);
      const ny = Math.min(sy, ly);
      const nw = Math.max(0.03, Math.abs(lx - sx));
      const nh = Math.max(0.025, Math.abs(ly - sy));
      let newEl: EditorElement | null = null;
      if (tool === 'HIGHLIGHT' || tool === 'UNDERLINE' || tool === 'STRIKEOUT' || tool === 'REDACT') {
        newEl = {
          id: uid(),
          kind: 'MARK',
          pageIdx: currentSlotIdx,
          style: tool,
          xNorm: nx, yNorm: ny, wNorm: nw, hNorm: nh,
          color: tool === 'REDACT' ? '#000000' : activeColor,
        };
      } else if (tool === 'RECT' || tool === 'CIRCLE' || tool === 'LINE' || tool === 'ARROW') {
        newEl = {
          id: uid(),
          kind: 'SHAPE',
          pageIdx: currentSlotIdx,
          shape: tool,
          xNorm: nx, yNorm: ny, wNorm: nw, hNorm: nh,
          color: activeColor,
          strokePt,
        };
      }
      if (newEl) {
        pushElements([...elements, newEl]);
        setSelectedId(newEl.id);
      }
    }
    setLiveInk([]);
    setLiveBox(null);
  };

  const handleStageWheel = (e: React.WheelEvent<HTMLDivElement>) => {
    if (e.ctrlKey || e.metaKey) {
      e.preventDefault();
      const factor = e.deltaY < 0 ? 1.08 : 0.92;
      if (selectedId) {
        pushElements(
          elements.map((el) => (el.id === selectedId ? scaleElementCentered(el, factor, 0, 0) : el))
        );
      } else {
        setZoomPct((z) => clamp(Math.round(z * factor), 50, 300));
      }
      return;
    }
    if (e.shiftKey && selectedId) {
      const sel = elements.find((el) => el.id === selectedId);
      if (sel?.kind === 'SIG_OR_IMG') {
        e.preventDefault();
        const deltaDeg = e.deltaY < 0 ? -5 : 5;
        pushElements(
          elements.map((el) => (el.id === selectedId ? scaleAndRotateElementCentered(el, 1, deltaDeg, 0, 0) : el))
        );
      }
    }
  };

  const handleRunSearch = async () => {
    const q = searchQuery.trim().toLowerCase();
    if (!q || pageSlots.length === 0) return;
    const hits: { slotIdx: number; snippet: string }[] = [];
    for (let i = 0; i < pageSlots.length; i++) {
      const s = pageSlots[i];
      if (s.sourceType === 'PDF_PAGE' && s.pdfBytes) {
        let words = wordCache[s.id];
        if (!words) {
          const doc = await pdfjsLib.getDocument({ data: s.pdfBytes.slice(0) }).promise;
          const page = await doc.getPage((s.sourcePageIdx ?? 0) + 1);
          const tc = await page.getTextContent();
          const joined = tc.items.map((it: any) => it.str || '').join(' ');
          if (joined.toLowerCase().includes(q)) {
            const idx = joined.toLowerCase().indexOf(q);
            hits.push({ slotIdx: i, snippet: joined.slice(Math.max(0, idx - 25), idx + q.length + 45) });
          }
        } else {
          const joined = words.map((w) => w.text).join(' ');
          if (joined.toLowerCase().includes(q)) {
            const idx = joined.toLowerCase().indexOf(q);
            hits.push({ slotIdx: i, snippet: joined.slice(Math.max(0, idx - 25), idx + q.length + 45) });
          }
        }
      }
    }
    setSearchResults(hits);
    if (hits.length === 0) showToast(`No matches found for "${searchQuery}"`);
  };

  const handleExportPdf = async () => {
    if (pageSlots.length === 0) return;
    setIsExporting(true);
    try {
      let outPdf: jsPDF | null = null;
      for (let idx = 0; idx < pageSlots.length; idx++) {
        const slot = pageSlots[idx];
        const canvas = document.createElement('canvas');

        if (slot.sourceType === 'BLANK_PAGE') {
          const url = renderBlankDataUrl(slot.blankStyle || 'BLANK', slot.rotationDeg);
          const img = await new Promise<HTMLImageElement>((res) => {
            const i = new Image();
            i.onload = () => res(i);
            i.src = url;
          });
          canvas.width = img.width;
          canvas.height = img.height;
          canvas.getContext('2d')!.drawImage(img, 0, 0);
        } else if (slot.sourceType === 'IMAGE_PAGE' && slot.imageUrl) {
          const img = await new Promise<HTMLImageElement>((res) => {
            const i = new Image();
            i.onload = () => res(i);
            i.src = slot.imageUrl!;
          });
          const tmp = document.createElement('canvas');
          tmp.width = img.width;
          tmp.height = img.height;
          tmp.getContext('2d')!.drawImage(img, 0, 0);
          const rotUrl = rotateDataUrl(tmp, slot.rotationDeg);
          const rotImg = await new Promise<HTMLImageElement>((res) => {
            const i = new Image();
            i.onload = () => res(i);
            i.src = rotUrl;
          });
          canvas.width = rotImg.width;
          canvas.height = rotImg.height;
          canvas.getContext('2d')!.drawImage(rotImg, 0, 0);
        } else if (slot.sourceType === 'PDF_PAGE' && slot.pdfBytes) {
          const doc = await pdfjsLib.getDocument({ data: slot.pdfBytes.slice(0) }).promise;
          const page = await doc.getPage((slot.sourcePageIdx ?? 0) + 1);
          const vp = page.getViewport({ scale: 2.0, rotation: (page.rotate + slot.rotationDeg) % 360 });
          canvas.width = vp.width;
          canvas.height = vp.height;
          await page.render({ canvasContext: canvas.getContext('2d')!, viewport: vp, canvas }).promise;
        }

        const ctx = canvas.getContext('2d')!;
        const w = canvas.width;
        const h = canvas.height;

        // Draw overlays onto page
        const pageEls = elements.filter((el) => el.pageIdx === idx);
        for (const el of pageEls) {
          if (el.kind === 'MARK') {
            const rx = el.xNorm * w, ry = el.yNorm * h, rw = el.wNorm * w, rh = el.hNorm * h;
            ctx.save();
            if (el.style === 'HIGHLIGHT') {
              ctx.globalAlpha = 0.35;
              ctx.fillStyle = el.color;
              ctx.fillRect(rx, ry, rw, rh);
            } else if (el.style === 'WHITE_OUT') {
              ctx.fillStyle = '#FFFFFF';
              ctx.fillRect(rx, ry, rw, rh);
            } else if (el.style === 'REDACT') {
              ctx.fillStyle = '#000000';
              ctx.fillRect(rx, ry, rw, rh);
            } else if (el.style === 'UNDERLINE') {
              ctx.strokeStyle = el.color;
              ctx.lineWidth = Math.max(2, w * 0.003);
              ctx.beginPath();
              ctx.moveTo(rx, ry + rh);
              ctx.lineTo(rx + rw, ry + rh);
              ctx.stroke();
            } else if (el.style === 'STRIKEOUT') {
              ctx.strokeStyle = el.color;
              ctx.lineWidth = Math.max(2, w * 0.003);
              ctx.beginPath();
              ctx.moveTo(rx, ry + rh * 0.5);
              ctx.lineTo(rx + rw, ry + rh * 0.5);
              ctx.stroke();
            }
            ctx.restore();
          } else if (el.kind === 'INK' && el.points.length >= 2) {
            ctx.save();
            ctx.strokeStyle = el.color;
            ctx.lineWidth = el.strokePt * (w / 595);
            ctx.lineCap = 'round';
            ctx.lineJoin = 'round';
            ctx.beginPath();
            ctx.moveTo(el.points[0].x * w, el.points[0].y * h);
            for (let k = 1; k < el.points.length; k++) ctx.lineTo(el.points[k].x * w, el.points[k].y * h);
            ctx.stroke();
            ctx.restore();
          } else if (el.kind === 'SHAPE') {
            const rx = el.xNorm * w, ry = el.yNorm * h, rw = el.wNorm * w, rh = el.hNorm * h;
            ctx.save();
            ctx.strokeStyle = el.color;
            ctx.lineWidth = el.strokePt * (w / 595);
            ctx.lineCap = 'round';
            ctx.lineJoin = 'round';
            if (el.shape === 'RECT') ctx.strokeRect(rx, ry, rw, rh);
            else if (el.shape === 'CIRCLE') {
              ctx.beginPath();
              ctx.ellipse(rx + rw / 2, ry + rh / 2, rw / 2, rh / 2, 0, 0, Math.PI * 2);
              ctx.stroke();
            } else if (el.shape === 'LINE') {
              ctx.beginPath();
              ctx.moveTo(rx, ry);
              ctx.lineTo(rx + rw, ry + rh);
              ctx.stroke();
            } else if (el.shape === 'ARROW') {
              const p1x = rx, p1y = ry + rh / 2, p2x = rx + rw, p2y = ry + rh / 2;
              const head = Math.min(26, Math.max(12, rw * 0.22));
              ctx.beginPath();
              ctx.moveTo(p1x, p1y);
              ctx.lineTo(p2x, p2y);
              ctx.moveTo(p2x, p2y);
              ctx.lineTo(p2x - head * 0.85, p2y - head * 0.5);
              ctx.moveTo(p2x, p2y);
              ctx.lineTo(p2x - head * 0.85, p2y + head * 0.5);
              ctx.stroke();
            } else if (el.shape === 'CHECK') {
              ctx.beginPath();
              ctx.moveTo(rx + rw * 0.15, ry + rh * 0.55);
              ctx.lineTo(rx + rw * 0.42, ry + rh * 0.82);
              ctx.lineTo(rx + rw * 0.88, ry + rh * 0.15);
              ctx.stroke();
            } else if (el.shape === 'CROSS') {
              ctx.beginPath();
              ctx.moveTo(rx + rw * 0.18, ry + rh * 0.18);
              ctx.lineTo(rx + rw * 0.82, ry + rh * 0.82);
              ctx.moveTo(rx + rw * 0.18, ry + rh * 0.82);
              ctx.lineTo(rx + rw * 0.82, ry + rh * 0.18);
              ctx.stroke();
            }
            ctx.restore();
          } else if (el.kind === 'TEXT') {
            const px = el.xNorm * w;
            const py = el.yNorm * h;
            const fontPx = el.fontSizePt * (w / 595);
            const lines = el.text.split('\n');
            if (el.bgColor) {
              ctx.fillStyle = el.bgColor;
              ctx.fillRect(px - 4, py - 2, Math.max(w * el.wNorm, w * 0.2), lines.length * fontPx * 1.25 + 6);
            }
            ctx.fillStyle = el.color;
            ctx.font = `${el.bold ? 'bold ' : ''}${fontPx}px sans-serif`;
            lines.forEach((ln, li) => {
              ctx.fillText(ln, px, py + fontPx + li * fontPx * 1.25);
            });
          } else if (el.kind === 'SIG_OR_IMG') {
            const rx = el.xNorm * w, ry = el.yNorm * h, rw = el.wNorm * w, rh = el.hNorm * h;
            const rotRad = ((el.rotationDeg || 0) * Math.PI) / 180;
            const rcx = rx + rw / 2;
            const rcy = ry + rh / 2;
            if (el.imageUrl) {
              const sImg = await new Promise<HTMLImageElement>((res) => {
                const i = new Image();
                i.onload = () => res(i);
                i.src = el.imageUrl!;
              });
              ctx.save();
              ctx.translate(rcx, rcy);
              if (rotRad !== 0) ctx.rotate(rotRad);
              ctx.drawImage(sImg, -rw / 2, -rh / 2, rw, rh);
              ctx.restore();
            } else if (el.strokes) {
              ctx.save();
              ctx.translate(rcx, rcy);
              if (rotRad !== 0) ctx.rotate(rotRad);
              ctx.strokeStyle = el.color;
              ctx.lineWidth = Math.max(2.5, w * 0.004);
              ctx.lineCap = 'round';
              ctx.lineJoin = 'round';
              el.strokes.forEach((st) => {
                if (st.length < 2) return;
                ctx.beginPath();
                ctx.moveTo(-rw / 2 + st[0].x * rw, -rh / 2 + st[0].y * rh);
                for (let k = 1; k < st.length; k++) ctx.lineTo(-rw / 2 + st[k].x * rw, -rh / 2 + st[k].y * rh);
                ctx.stroke();
              });
              ctx.restore();
            }
          }
        }

        const imgData = canvas.toDataURL('image/jpeg', 0.93);
        const ptW = w * 0.5;
        const ptH = h * 0.5;
        if (!outPdf) {
          outPdf = new jsPDF({ orientation: w > h ? 'l' : 'p', unit: 'pt', format: [ptW, ptH] });
        } else {
          outPdf.addPage([ptW, ptH], w > h ? 'l' : 'p');
        }
        outPdf.addImage(imgData, 'JPEG', 0, 0, ptW, ptH);
      }
      if (outPdf) {
        outPdf.save(`Edited_${docName.replace(/\.pdf$/i, '')}.pdf`);
        showToast('Exported edited PDF successfully!');
      }
    } finally {
      setIsExporting(false);
    }
  };

  // Page organizer mutations with element page remapping & Undo/Redo history
  const moveSlot = (fromIdx: number, toIdx: number) => {
    if (toIdx < 0 || toIdx >= pageSlots.length || fromIdx === toIdx) return;
    const copy = [...pageSlots];
    const [moved] = copy.splice(fromIdx, 1);
    copy.splice(toIdx, 0, moved);
    const nextElements = elements.map((el) => {
      if (el.pageIdx === fromIdx) return { ...el, pageIdx: toIdx };
      if (fromIdx < toIdx && el.pageIdx > fromIdx && el.pageIdx <= toIdx) return { ...el, pageIdx: el.pageIdx - 1 };
      if (fromIdx > toIdx && el.pageIdx >= toIdx && el.pageIdx < fromIdx) return { ...el, pageIdx: el.pageIdx + 1 };
      return el;
    });
    pushDocumentState(copy, nextElements, toIdx);
  };

  const selectedElement = elements.find((el) => el.id === selectedId);
  const pageElements = elements.filter((el) => el.pageIdx === currentSlotIdx);
  const pageWords = currentSlot ? wordCache[currentSlot.id] || [] : [];

  const openCropForSigOrImg = (el: Extract<EditorElement, { kind: 'SIG_OR_IMG' }>) => {
    if (el.imageUrl) {
      setCropTarget({ kind: 'IMAGE_ELEMENT', elementId: el.id, imageUrl: el.imageUrl });
    } else if (el.strokes && el.strokes.length > 0) {
      const aspectRatio = (el.wNorm * pageAspect) / Math.max(0.01, el.hNorm);
      setCropTarget({
        kind: 'STROKES_ELEMENT',
        elementId: el.id,
        strokes: el.strokes,
        color: el.color,
        aspectRatio,
      });
    }
  };

  const handleToolbarCropClick = () => {
    if (selectedElement?.kind === 'SIG_OR_IMG') {
      openCropForSigOrImg(selectedElement);
      return;
    }
    const pageSigOrImg = [...elementsRef.current]
      .reverse()
      .find(
        (el): el is Extract<EditorElement, { kind: 'SIG_OR_IMG' }> =>
          el.pageIdx === currentSlotIdx && el.kind === 'SIG_OR_IMG'
      );
    if (pageSigOrImg) {
      setSelectedId(pageSigOrImg.id);
      setTool('VIEW_PAN');
      openCropForSigOrImg(pageSigOrImg);
      return;
    }
    if (currentSlot?.sourceType === 'IMAGE_PAGE' && currentSlot.imageUrl) {
      setCropTarget({
        kind: 'IMAGE_PAGE',
        slotId: currentSlot.id,
        imageUrl: currentSlot.rotationDeg !== 0 && pagePreviewUrl ? pagePreviewUrl : currentSlot.imageUrl,
      });
      return;
    }
    showToast('Place or select an image or signature first to crop');
  };

  const computeCroppedOverlayGeometry = (
    el: Extract<EditorElement, { kind: 'SIG_OR_IMG' }>,
    crop: NormalizedCropRect
  ) => {
    const nw = clamp(el.wNorm * crop.w, 0.03, 0.98);
    const nh = clamp(el.hNorm * crop.h, 0.02, 0.98);
    const cx = el.xNorm + el.wNorm * 0.5;
    const cy = el.yNorm + el.hNorm * 0.5;
    const localOffX = (crop.x + crop.w * 0.5 - 0.5) * el.wNorm;
    const localOffY = (crop.y + crop.h * 0.5 - 0.5) * el.hNorm;
    const rotDeg = el.rotationDeg || 0;
    let dx = localOffX;
    let dy = localOffY;
    if (Math.abs(rotDeg) > 0.01) {
      const rad = (rotDeg * Math.PI) / 180;
      const vx = localOffX * pageAspect;
      const vy = localOffY;
      dx = (vx * Math.cos(rad) - vy * Math.sin(rad)) / Math.max(0.2, pageAspect);
      dy = vx * Math.sin(rad) + vy * Math.cos(rad);
    }
    return {
      xNorm: clamp(cx + dx - nw * 0.5, 0, Math.max(0, 1 - nw)),
      yNorm: clamp(cy + dy - nh * 0.5, 0, Math.max(0, 1 - nh)),
      wNorm: nw,
      hNorm: nh,
    };
  };

  return (
    <div className="space-y-3 pb-4">
      {/* Hidden file inputs */}
      <input
        ref={imageInputRef}
        type="file"
        accept="image/*"
        className="hidden"
        onChange={(e) => {
          const f = e.target.files?.[0];
          if (!f) return;
          const r = new FileReader();
          r.onload = () => {
            if (typeof r.result === 'string') {
              const dataUrl = r.result;
              const img = new Image();
              img.onload = () => {
                const ratio = img.height / Math.max(1, img.width);
                const nw = 0.30;
                const nh = clamp(nw * ratio * pageAspect, 0.05, 0.55);
                const el: EditorElement = {
                  id: uid(), kind: 'SIG_OR_IMG', pageIdx: currentSlotIdx,
                  xNorm: 0.32, yNorm: 0.35, wNorm: nw, hNorm: nh,
                  rotationDeg: 0,
                  imageUrl: dataUrl, color: activeColor,
                };
                pushElements([...elementsRef.current, el]);
                setSelectedId(el.id);
                setTool('VIEW_PAN');
                showToast('Picture placed — drag to move, pinch 2 fingers to zoom & rotate');
              };
              img.src = dataUrl;
            }
          };
          r.readAsDataURL(f);
          e.target.value = '';
        }}
      />
      <input
        ref={imagePageInputRef}
        type="file"
        accept="image/*"
        className="hidden"
        onChange={(e) => {
          const f = e.target.files?.[0];
          if (!f) return;
          const r = new FileReader();
          r.onload = () => {
            if (typeof r.result === 'string') {
              const nextSlots = [
                ...pageSlotsRef.current,
                { id: uid(), sourceType: 'IMAGE_PAGE' as const, imageUrl: r.result as string, rotationDeg: 0, label: f.name },
              ];
              pushDocumentState(nextSlots, elementsRef.current, currentSlotIdxRef.current);
              showToast('Added image page');
            }
          };
          r.readAsDataURL(f);
          e.target.value = '';
        }}
      />
      <input ref={mergePdfInputRef} type="file" accept="application/pdf" className="hidden" onChange={(e) => handleOpenFile(e, true)} />

      {/* Top Studio Bar */}
      <div className="bg-white dark:bg-slate-900 rounded-2xl border border-slate-200 dark:border-slate-800 p-3 space-y-2 shadow-xs">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div className="flex items-center gap-2 flex-wrap">
            <label className="px-3 py-1.5 rounded-xl bg-teal-700 hover:bg-teal-800 text-white text-xs font-bold cursor-pointer inline-flex items-center gap-1.5 transition">
              <FolderOpen className="w-3.5 h-3.5" /> Open PDF
              <input type="file" accept="application/pdf" onChange={(e) => handleOpenFile(e, false)} className="hidden" />
            </label>
            <button
              onClick={handleCreateBlank}
              className="px-2.5 py-1.5 rounded-xl bg-slate-100 dark:bg-slate-800 text-slate-800 dark:text-slate-200 text-xs font-bold inline-flex items-center gap-1 hover:bg-slate-200 dark:hover:bg-slate-700"
            >
              <PlusSquare className="w-3.5 h-3.5" /> Blank
            </button>
            <button
              onClick={handleCreateSamplePdf}
              className="px-2.5 py-1.5 rounded-xl bg-emerald-50 dark:bg-emerald-950/50 text-emerald-700 dark:text-emerald-300 border border-emerald-200 dark:border-emerald-800 text-xs font-bold inline-flex items-center gap-1"
            >
              <Sparkles className="w-3.5 h-3.5" /> Sample PDF
            </button>
          </div>

          <div className="flex items-center gap-1">
            <button
              onClick={handleUndo}
              disabled={undoStack.length === 0}
              className="px-2 py-1.5 rounded-lg hover:bg-slate-100 dark:hover:bg-slate-800 disabled:opacity-35 inline-flex items-center gap-1 text-xs font-bold transition"
              title="Undo (Ctrl+Z)"
            >
              <Undo2 className="w-3.5 h-3.5" />
              <span className="hidden sm:inline">Undo</span>
              {undoStack.length > 0 && <span className="text-[10px] text-teal-600 dark:text-teal-400 tabular-nums">({undoStack.length})</span>}
            </button>
            <button
              onClick={handleRedo}
              disabled={redoStack.length === 0}
              className="px-2 py-1.5 rounded-lg hover:bg-slate-100 dark:hover:bg-slate-800 disabled:opacity-35 inline-flex items-center gap-1 text-xs font-bold transition"
              title="Redo (Ctrl+Y)"
            >
              <Redo2 className="w-3.5 h-3.5" />
              <span className="hidden sm:inline">Redo</span>
              {redoStack.length > 0 && <span className="text-[10px] text-indigo-600 dark:text-indigo-400 tabular-nums">({redoStack.length})</span>}
            </button>
            {pageSlots.length > 0 && (
              <>
                <button
                  onClick={() => setShowThumbnails((s) => !s)}
                  className={`p-2 rounded-lg transition ${showThumbnails ? 'bg-teal-50 dark:bg-teal-950/60 text-teal-700 dark:text-teal-300' : 'hover:bg-slate-100 dark:hover:bg-slate-800'}`}
                  title={showThumbnails ? 'Hide Page Thumbnails' : 'Show Page Thumbnails'}
                >
                  <PanelLeft className="w-4 h-4" />
                </button>
                <button onClick={() => setShowSearchModal(true)} className="p-2 rounded-lg hover:bg-slate-100 dark:hover:bg-slate-800" title="Search PDF Text">
                  <Search className="w-4 h-4" />
                </button>
                <button onClick={() => setShowOrganizer(true)} className="p-2 rounded-lg hover:bg-slate-100 dark:hover:bg-slate-800" title="Organize Pages">
                  <Layers className="w-4 h-4" />
                </button>
                <button
                  onClick={handleExportPdf}
                  disabled={isExporting}
                  className="px-3 py-1.5 rounded-xl bg-teal-600 hover:bg-teal-700 text-white text-xs font-bold inline-flex items-center gap-1.5 disabled:opacity-50"
                >
                  <Download className="w-3.5 h-3.5" /> {isExporting ? 'Saving...' : 'Export'}
                </button>
              </>
            )}
          </div>
        </div>

        {pageSlots.length > 0 && (
          <div className="flex flex-wrap items-center justify-between gap-2 pt-1 border-t border-slate-100 dark:border-slate-800 text-xs">
            <div className="flex items-center gap-1.5">
              <button
                onClick={() => switchToPage(currentSlotIdx - 1)}
                disabled={currentSlotIdx <= 0}
                className="p-1 rounded-md border border-slate-200 dark:border-slate-700 disabled:opacity-35"
              >
                <ChevronLeft className="w-3.5 h-3.5" />
              </button>
              <span className="font-bold tabular-nums">Page {currentSlotIdx + 1} / {pageSlots.length}</span>
              <button
                onClick={() => switchToPage(currentSlotIdx + 1)}
                disabled={currentSlotIdx >= pageSlots.length - 1}
                className="p-1 rounded-md border border-slate-200 dark:border-slate-700 disabled:opacity-35"
              >
                <ChevronRight className="w-3.5 h-3.5" />
              </button>
              <span className="text-slate-400 truncate max-w-[140px] ml-1">{docName}</span>
            </div>
            <div className="flex items-center gap-1.5">
              <button onClick={() => setZoomPct((z) => Math.max(50, Math.round(z) - 25))} className="p-1 rounded border border-slate-200 dark:border-slate-700"><ZoomOut className="w-3.5 h-3.5" /></button>
              <span className="font-mono font-bold text-[11px] w-11 text-center">{Math.round(zoomPct)}%</span>
              <button onClick={() => setZoomPct((z) => Math.min(300, Math.round(z) + 25))} className="p-1 rounded border border-slate-200 dark:border-slate-700"><ZoomIn className="w-3.5 h-3.5" /></button>
              {onOpenPdfToWord && (
                <button onClick={onOpenPdfToWord} className="px-2 py-1 rounded-lg bg-blue-50 dark:bg-blue-950/40 text-blue-700 dark:text-blue-300 font-bold text-[11px]">
                  PDF→Word
                </button>
              )}
            </div>
          </div>
        )}
      </div>

      {/* Main Editor Canvas Area + Thumbnail Sidebar */}
      <div className="bg-slate-200 dark:bg-slate-900 rounded-2xl border border-slate-300 dark:border-slate-800 flex min-h-[420px] max-h-[65vh] overflow-hidden">
        {pageSlots.length > 0 && showThumbnails && (() => {
          const filterNeedle = thumbFilter.trim().toLowerCase();
          const isNumericNeedle = /^\d+$/.test(filterNeedle);
          const filteredThumbs = pageSlots
            .map((slot, idx) => {
              const pageNumStr = String(idx + 1);
              if (!filterNeedle) {
                return { slot, idx, snippet: '' };
              }
              const metaText = `${slot.label} ${slot.blankStyle || ''} page ${pageNumStr} #${pageNumStr}`.toLowerCase();
              const rawPdfText = pageTextCache[slot.id] || '';
              const pdfTextLower = rawPdfText.toLowerCase();
              const rawAnnText = elements
                .filter((el) => el.pageIdx === idx && el.kind === 'TEXT')
                .map((el) => (el.kind === 'TEXT' ? el.text : ''))
                .join(' ');
              const annTextLower = rawAnnText.toLowerCase();

              const matchedMeta = isNumericNeedle
                ? pageNumStr.includes(filterNeedle)
                : metaText.includes(filterNeedle);
              const pdfMatchIdx = pdfTextLower.indexOf(filterNeedle);
              const annMatchIdx = annTextLower.indexOf(filterNeedle);

              if (!matchedMeta && pdfMatchIdx === -1 && annMatchIdx === -1) {
                return null;
              }
              let snippet = '';
              if (pdfMatchIdx !== -1) {
                snippet = rawPdfText.slice(Math.max(0, pdfMatchIdx - 8), pdfMatchIdx + filterNeedle.length + 20).trim();
              } else if (annMatchIdx !== -1) {
                snippet = rawAnnText.slice(Math.max(0, annMatchIdx - 8), annMatchIdx + filterNeedle.length + 20).trim();
              }
              return { slot, idx, snippet };
            })
            .filter((entry): entry is { slot: PageSlot; idx: number; snippet: string } => entry !== null);

          return (
          <aside className="w-28 sm:w-36 shrink-0 border-r border-slate-300 dark:border-slate-800 bg-slate-100/95 dark:bg-slate-950/80 flex flex-col select-none">
            <div className="px-2 py-1.5 border-b border-slate-200 dark:border-slate-800 flex items-center justify-between text-[11px] font-bold text-slate-600 dark:text-slate-300 shrink-0">
              <span>Pages ({pageSlots.length})</span>
              <button
                type="button"
                onClick={() => setShowThumbnails(false)}
                title="Collapse thumbnails"
                className="p-0.5 rounded hover:bg-slate-200 dark:hover:bg-slate-800"
              >
                <X className="w-3 h-3" />
              </button>
            </div>

            {/* Thumbnail Sidebar Search / Filter Bar */}
            <div className="p-1.5 border-b border-slate-200 dark:border-slate-800 shrink-0 space-y-1">
              <div className="relative flex items-center">
                <Search className="w-3 h-3 text-slate-400 absolute left-2 pointer-events-none" />
                <input
                  type="text"
                  value={thumbFilter}
                  onChange={(e) => setThumbFilter(e.target.value)}
                  onKeyDown={(e) => {
                    if (e.key === 'Enter' && filteredThumbs.length > 0) {
                      if (isNumericNeedle) {
                        const exactIdx = Number(filterNeedle) - 1;
                        if (exactIdx >= 0 && exactIdx < pageSlots.length) {
                          switchToPage(exactIdx);
                          return;
                        }
                      }
                      switchToPage(filteredThumbs[0].idx);
                    } else if (e.key === 'Escape' && thumbFilter) {
                      setThumbFilter('');
                    }
                  }}
                  placeholder="Page # or text..."
                  aria-label="Filter page thumbnails"
                  className="w-full pl-6 pr-5 py-1 rounded-lg bg-white dark:bg-slate-900 border border-slate-300 dark:border-slate-700 text-[11px] text-slate-800 dark:text-slate-100 placeholder:text-slate-400 focus:outline-none focus:border-teal-500"
                />
                {thumbFilter && (
                  <button
                    type="button"
                    onClick={() => setThumbFilter('')}
                    title="Clear page filter"
                    className="absolute right-1 p-0.5 rounded text-slate-400 hover:text-slate-700 dark:hover:text-slate-200"
                  >
                    <X className="w-3 h-3" />
                  </button>
                )}
              </div>
              {filterNeedle && (
                <div className="text-[10px] font-semibold text-teal-700 dark:text-teal-400 px-0.5 flex items-center justify-between">
                  <span>{filteredThumbs.length} match{filteredThumbs.length === 1 ? '' : 'es'}</span>
                </div>
              )}
            </div>

            <div className="flex-1 overflow-y-auto p-1.5 space-y-2">
              {filteredThumbs.length === 0 ? (
                <div className="py-6 px-2 text-center space-y-2">
                  <p className="text-[11px] text-slate-500 dark:text-slate-400">No matching pages</p>
                  <button
                    type="button"
                    onClick={() => setThumbFilter('')}
                    className="px-2 py-1 rounded-lg bg-slate-200 dark:bg-slate-800 text-[10px] font-bold text-slate-700 dark:text-slate-200 hover:bg-teal-600 hover:text-white transition"
                  >
                    Show All
                  </button>
                </div>
              ) : (
                filteredThumbs.map(({ slot, idx, snippet }) => {
                  const isActive = idx === currentSlotIdx;
                  const thumb = thumbCache[slot.id];
                  const annCount = elements.filter((el) => el.pageIdx === idx).length;
                  return (
                    <button
                      key={slot.id}
                      ref={(node) => { thumbItemRefs.current[slot.id] = node; }}
                      type="button"
                      onClick={() => switchToPage(idx)}
                      className={`w-full p-1 rounded-xl border transition text-center flex flex-col items-center gap-1 ${
                        isActive
                          ? 'border-teal-600 ring-2 ring-teal-500/30 bg-teal-50/70 dark:bg-teal-950/40 shadow-xs'
                          : 'border-slate-300 dark:border-slate-800 bg-white/70 dark:bg-slate-900/60 hover:border-teal-400'
                      }`}
                    >
                      <div
                        style={{ aspectRatio: String(thumb?.aspect || 0.707) }}
                        className="w-full max-h-28 bg-white rounded-md overflow-hidden border border-slate-200 dark:border-slate-700 relative flex items-center justify-center shadow-2xs"
                      >
                        {thumb?.url ? (
                          <img src={thumb.url} alt={`Page ${idx + 1}`} className="w-full h-full object-contain pointer-events-none" />
                        ) : (
                          <span className="text-[10px] font-bold text-slate-400">{idx + 1}</span>
                        )}
                        {annCount > 0 && (
                          <span className="absolute top-1 right-1 px-1 min-w-[14px] h-3.5 rounded-full bg-blue-600 text-white text-[9px] font-bold flex items-center justify-center">
                            {annCount}
                          </span>
                        )}
                      </div>
                      <span className={`text-[10px] font-bold tabular-nums leading-none ${isActive ? 'text-teal-700 dark:text-teal-300' : 'text-slate-500 dark:text-slate-400'}`}>
                        Page {idx + 1}
                      </span>
                      {snippet && (
                        <span className="w-full text-[9px] text-slate-500 dark:text-slate-400 truncate px-0.5 leading-tight">
                          {snippet}
                        </span>
                      )}
                    </button>
                  );
                })
              )}
            </div>
            <div className="p-1.5 border-t border-slate-200 dark:border-slate-800 shrink-0">
              <button
                type="button"
                onClick={() => {
                  const insertAt = currentSlotIdx + 1;
                  const nextSlots = [...pageSlots];
                  nextSlots.splice(insertAt, 0, { id: uid(), sourceType: 'BLANK_PAGE', blankStyle: 'BLANK', rotationDeg: 0, label: `Page ${pageSlots.length + 1}` });
                  const nextElements = elements.map((el) => (el.pageIdx >= insertAt ? { ...el, pageIdx: el.pageIdx + 1 } : el));
                  pushDocumentState(nextSlots, nextElements, insertAt);
                  setSelectedId(null);
                  showToast('Inserted blank page');
                }}
                className="w-full py-1 rounded-lg bg-slate-200/80 dark:bg-slate-800 hover:bg-teal-600 hover:text-white text-[10px] font-bold transition"
              >
                + Add Page
              </button>
            </div>
          </aside>
          );
        })()}

        <div className="relative flex-1 min-w-0 flex">
        <div
          ref={scrollContainerRef}
          className="flex-1 overflow-auto flex p-6 sm:p-8"
        >
        {pageSlots.length === 0 ? (
          <div className="bg-white dark:bg-slate-950 rounded-3xl p-6 max-w-md w-full m-auto text-center space-y-4 shadow-md border border-slate-200 dark:border-slate-800">
            <div className="w-14 h-14 mx-auto rounded-2xl bg-teal-600/15 text-teal-600 flex items-center justify-center">
              <FilePlus2 className="w-7 h-7" />
            </div>
            <div>
              <h3 className="font-extrabold text-base text-slate-900 dark:text-white">PDF Editor Pro Studio</h3>
              <p className="text-xs text-slate-500 mt-1">
                Select & copy text, highlight, add text boxes, white-out replace, freehand ink, shapes, sign, redact & organize pages cleanly.
              </p>
            </div>
            <div className="flex flex-wrap gap-2 justify-center">
              <label className="px-4 py-2 rounded-xl bg-teal-600 hover:bg-teal-700 text-white text-xs font-bold cursor-pointer inline-flex items-center gap-1.5">
                <FolderOpen className="w-4 h-4" /> Open PDF File
                <input type="file" accept="application/pdf" onChange={(e) => handleOpenFile(e, false)} className="hidden" />
              </label>
              <button onClick={handleCreateSamplePdf} className="px-4 py-2 rounded-xl bg-emerald-600 hover:bg-emerald-700 text-white text-xs font-bold">
                Try Sample PDF
              </button>
              <button onClick={handleCreateBlank} className="px-4 py-2 rounded-xl border border-slate-300 dark:border-slate-700 text-xs font-bold">
                Create Blank
              </button>
            </div>
          </div>
        ) : pagePreviewUrl ? (
          <div
            ref={stageRef}
            onPointerDown={handleStagePointerDown}
            onPointerMove={handleStagePointerMove}
            onPointerUp={(e) => finishStagePointer(e.pointerId)}
            onPointerCancel={(e) => finishStagePointer(e.pointerId)}
            onWheel={handleStageWheel}
            style={{ width: `${zoomPct}%`, maxWidth: `${zoomPct * 7}px`, aspectRatio: String(pageAspect) }}
            className="relative bg-white shadow-xl border border-slate-400 select-none touch-none overflow-visible m-auto shrink-0"
          >
            <img src={pagePreviewUrl} alt="PDF Page" className="w-full h-full object-fill pointer-events-none" />

            {/* SVG Overlay Layer (marks, shapes, ink, word highlights) */}
            <svg viewBox="0 0 1000 1000" preserveAspectRatio="none" className="absolute inset-0 w-full h-full pointer-events-none">
              {tool === 'TEXT_SELECT' &&
                pageWords.map((w, i) => (
                  <rect
                    key={i}
                    x={w.xNorm * 1000}
                    y={w.yNorm * 1000}
                    width={w.wNorm * 1000}
                    height={w.hNorm * 1000}
                    fill={selectedWord === w ? 'rgba(37, 99, 235, 0.35)' : 'rgba(37, 99, 235, 0.1)'}
                  />
                ))}

              {pageElements.map((el) => {
                if (el.kind === 'MARK') {
                  const rx = el.xNorm * 1000, ry = el.yNorm * 1000, rw = el.wNorm * 1000, rh = el.hNorm * 1000;
                  if (el.style === 'HIGHLIGHT') return <rect key={el.id} x={rx} y={ry} width={rw} height={rh} fill={el.color} fillOpacity={0.35} />;
                  if (el.style === 'WHITE_OUT') return <rect key={el.id} x={rx} y={ry} width={rw} height={rh} fill="#FFFFFF" />;
                  if (el.style === 'REDACT') return <rect key={el.id} x={rx} y={ry} width={rw} height={rh} fill="#000000" />;
                  if (el.style === 'UNDERLINE') return <line key={el.id} x1={rx} y1={ry + rh} x2={rx + rw} y2={ry + rh} stroke={el.color} strokeWidth={4} />;
                  if (el.style === 'STRIKEOUT') return <line key={el.id} x1={rx} y1={ry + rh / 2} x2={rx + rw} y2={ry + rh / 2} stroke={el.color} strokeWidth={4} />;
                }
                if (el.kind === 'SHAPE') {
                  const rx = el.xNorm * 1000, ry = el.yNorm * 1000, rw = el.wNorm * 1000, rh = el.hNorm * 1000;
                  const sw = el.strokePt * 2;
                  if (el.shape === 'RECT') return <rect key={el.id} x={rx} y={ry} width={rw} height={rh} fill="none" stroke={el.color} strokeWidth={sw} />;
                  if (el.shape === 'CIRCLE') return <ellipse key={el.id} cx={rx + rw / 2} cy={ry + rh / 2} rx={rw / 2} ry={rh / 2} fill="none" stroke={el.color} strokeWidth={sw} />;
                  if (el.shape === 'LINE') return <line key={el.id} x1={rx} y1={ry} x2={rx + rw} y2={ry + rh} stroke={el.color} strokeWidth={sw} strokeLinecap="round" />;
                  if (el.shape === 'ARROW') {
                    const cy = ry + rh / 2;
                    return (
                      <g key={el.id} stroke={el.color} strokeWidth={sw} strokeLinecap="round" fill="none">
                        <line x1={rx} y1={cy} x2={rx + rw} y2={cy} />
                        <polyline points={`${rx + rw - 18},${cy - 12} ${rx + rw},${cy} ${rx + rw - 18},${cy + 12}`} />
                      </g>
                    );
                  }
                  if (el.shape === 'CHECK') {
                    return <polyline key={el.id} points={`${rx + rw * 0.15},${ry + rh * 0.55} ${rx + rw * 0.42},${ry + rh * 0.82} ${rx + rw * 0.88},${ry + rh * 0.15}`} fill="none" stroke={el.color} strokeWidth={sw + 2} strokeLinecap="round" strokeLinejoin="round" />;
                  }
                  if (el.shape === 'CROSS') {
                    return (
                      <g key={el.id} stroke={el.color} strokeWidth={sw + 2} strokeLinecap="round">
                        <line x1={rx + rw * 0.18} y1={ry + rh * 0.18} x2={rx + rw * 0.82} y2={ry + rh * 0.82} />
                        <line x1={rx + rw * 0.18} y1={ry + rh * 0.82} x2={rx + rw * 0.82} y2={ry + rh * 0.18} />
                      </g>
                    );
                  }
                }
                if (el.kind === 'INK' && el.points.length >= 2) {
                  const d = el.points.map((p, i) => `${i === 0 ? 'M' : 'L'} ${p.x * 1000} ${p.y * 1000}`).join(' ');
                  return <path key={el.id} d={d} fill="none" stroke={el.color} strokeWidth={el.strokePt * 2} strokeLinecap="round" strokeLinejoin="round" />;
                }
                return null;
              })}

              {liveInk.length >= 2 && (
                <path
                  d={liveInk.map((p, i) => `${i === 0 ? 'M' : 'L'} ${p.x * 1000} ${p.y * 1000}`).join(' ')}
                  fill="none"
                  stroke={activeColor}
                  strokeWidth={strokePt * 2}
                  strokeLinecap="round"
                />
              )}

              {liveBox && (
                <rect
                  x={Math.min(liveBox.x1, liveBox.x2) * 1000}
                  y={Math.min(liveBox.y1, liveBox.y2) * 1000}
                  width={Math.abs(liveBox.x2 - liveBox.x1) * 1000}
                  height={Math.abs(liveBox.y2 - liveBox.y1) * 1000}
                  fill={activeColor}
                  fillOpacity={0.22}
                  stroke={activeColor}
                  strokeWidth={2}
                />
              )}

              {selectedElement && selectedElement.kind !== 'SIG_OR_IMG' && (() => {
                const b = elementBounds(selectedElement);
                const left = Math.max(0, b.x * 1000 - 4);
                const top = Math.max(0, b.y * 1000 - 4);
                const right = Math.min(1000, (b.x + b.w) * 1000 + 4);
                const bottom = Math.min(1000, (b.y + b.h) * 1000 + 4);
                return (
                  <g>
                    <rect
                      x={left}
                      y={top}
                      width={Math.max(8, right - left)}
                      height={Math.max(8, bottom - top)}
                      fill="none"
                      stroke="#2563EB"
                      strokeWidth={3}
                      strokeDasharray="6 4"
                    />
                    <circle cx={left} cy={top} r={6} fill="#FFFFFF" stroke="#2563EB" strokeWidth={2.5} />
                    <circle cx={right} cy={top} r={6} fill="#FFFFFF" stroke="#2563EB" strokeWidth={2.5} />
                    <circle cx={left} cy={bottom} r={6} fill="#FFFFFF" stroke="#2563EB" strokeWidth={2.5} />
                  </g>
                );
              })()}
            </svg>

            {/* Rotatable Uploaded Image & Signature Overlays (pixel-accurate rotation with zero shear) */}
            {pageElements
              .filter((e): e is Extract<EditorElement, { kind: 'SIG_OR_IMG' }> => e.kind === 'SIG_OR_IMG')
              .map((sigEl) => {
                const isSelected = sigEl.id === selectedId;
                const rotDeg = sigEl.rotationDeg || 0;
                return (
                  <div
                    key={sigEl.id}
                    style={{
                      left: `${sigEl.xNorm * 100}%`,
                      top: `${sigEl.yNorm * 100}%`,
                      width: `${sigEl.wNorm * 100}%`,
                      height: `${sigEl.hNorm * 100}%`,
                      transform: rotDeg ? `rotate(${rotDeg}deg)` : undefined,
                      transformOrigin: 'center center',
                    }}
                    className={`absolute pointer-events-none select-none ${isSelected ? 'z-10' : ''}`}
                  >
                    {sigEl.imageUrl ? (
                      <img src={sigEl.imageUrl} alt="Overlay" className="w-full h-full object-fill pointer-events-none" />
                    ) : sigEl.strokes ? (
                      <svg viewBox="0 0 1000 1000" preserveAspectRatio="none" className="w-full h-full pointer-events-none overflow-visible">
                        <g stroke={sigEl.color} strokeWidth={2.8} fill="none" strokeLinecap="round" strokeLinejoin="round">
                          {sigEl.strokes.map((st, si) => (
                            <path
                              key={si}
                              vectorEffect="non-scaling-stroke"
                              d={st.map((p, pi) => `${pi === 0 ? 'M' : 'L'} ${p.x * 1000} ${p.y * 1000}`).join(' ')}
                            />
                          ))}
                        </g>
                      </svg>
                    ) : null}

                    {isSelected && (
                      <>
                        <div className="absolute -inset-1 border-2 border-dashed border-blue-600 rounded-xs pointer-events-none" />
                        <span className="absolute -top-2 -left-2 w-2.5 h-2.5 rounded-full bg-white border-2 border-blue-600 pointer-events-none" />
                        <span className="absolute -top-2 -right-2 w-2.5 h-2.5 rounded-full bg-white border-2 border-blue-600 pointer-events-none" />
                        <span className="absolute -bottom-2 -left-2 w-2.5 h-2.5 rounded-full bg-white border-2 border-blue-600 pointer-events-none" />
                        {/* Top-Center Rotation Knob */}
                        <div className="absolute -top-7 left-1/2 -translate-x-1/2 w-0.5 h-6 bg-blue-600 pointer-events-none" />
                        <button
                          type="button"
                          title="Drag to rotate"
                          onPointerDown={handleRotatePointerDown}
                          onPointerMove={handleRotatePointerMove}
                          onPointerUp={handleRotatePointerUp}
                          onPointerCancel={handleRotatePointerUp}
                          className="absolute -top-10 left-1/2 -translate-x-1/2 w-6 h-6 rounded-full bg-blue-600 border-2 border-white shadow-md flex items-center justify-center text-white cursor-grab active:cursor-grabbing pointer-events-auto touch-none"
                        >
                          <RotateCw className="w-3 h-3" />
                        </button>
                        {/* Bottom-Right Corner Resize Handle */}
                        <button
                          type="button"
                          title="Drag to resize"
                          onPointerDown={handleCornerResizePointerDown}
                          onPointerMove={handleCornerResizePointerMove}
                          onPointerUp={handleCornerResizePointerUp}
                          onPointerCancel={handleCornerResizePointerUp}
                          className="absolute -bottom-3 -right-3 w-6 h-6 rounded-full bg-blue-600 border-2 border-white shadow-md flex items-center justify-center text-white cursor-nwse-resize pointer-events-auto touch-none"
                        >
                          <Maximize2 className="w-3 h-3 rotate-90" />
                        </button>
                      </>
                    )}
                  </div>
                );
              })}

            {pageElements
              .filter((e): e is Extract<EditorElement, { kind: 'TEXT' }> => e.kind === 'TEXT')
              .map((tEl) => (
                <div
                  key={tEl.id}
                  style={{
                    left: `${tEl.xNorm * 100}%`,
                    top: `${tEl.yNorm * 100}%`,
                    width: `${tEl.wNorm * 100}%`,
                    color: tEl.color,
                    backgroundColor: tEl.bgColor || 'transparent',
                    fontSize: `${Math.max(8, tEl.fontSizePt * 0.9)}px`,
                    fontWeight: tEl.bold ? 700 : 400,
                  }}
                  className="absolute whitespace-pre-wrap px-1 rounded pointer-events-none leading-tight"
                >
                  {tEl.text}
                </div>
              ))}

            {/* Interactive Bottom-Right Corner Resize Handle for non-SIG_OR_IMG overlays */}
            {selectedElement && selectedElement.kind !== 'SIG_OR_IMG' && (() => {
              const b = elementBounds(selectedElement);
              return (
                <button
                  type="button"
                  title="Drag to resize"
                  onPointerDown={handleCornerResizePointerDown}
                  onPointerMove={handleCornerResizePointerMove}
                  onPointerUp={handleCornerResizePointerUp}
                  onPointerCancel={handleCornerResizePointerUp}
                  style={{
                    left: `${Math.min(98.5, (b.x + b.w) * 100)}%`,
                    top: `${Math.min(98.5, (b.y + b.h) * 100)}%`,
                  }}
                  className="absolute -translate-x-1/2 -translate-y-1/2 w-6 h-6 rounded-full bg-blue-600 border-2 border-white shadow-md flex items-center justify-center text-white cursor-nwse-resize touch-none z-10"
                >
                  <Maximize2 className="w-3 h-3 rotate-90" />
                </button>
              );
            })()}
          </div>
        ) : null}
        </div>

        {/* Floating Word Selection Action Bar */}
        {selectedWord && tool === 'TEXT_SELECT' && (
          <div className="absolute top-3 left-1/2 -translate-x-1/2 z-20 bg-white dark:bg-slate-950 border border-slate-200 dark:border-slate-700 rounded-2xl shadow-xl px-3 py-1.5 flex items-center gap-2 text-xs">
            <span className="font-bold max-w-[110px] truncate">"{selectedWord.text}"</span>
            <button onClick={() => { navigator.clipboard?.writeText(selectedWord.text); showToast(`Copied: ${selectedWord.text}`); }} className="font-bold text-blue-600">Copy</button>
            <button onClick={() => { pushElements([...elements, { id: uid(), kind: 'MARK', pageIdx: currentSlotIdx, style: 'HIGHLIGHT', xNorm: selectedWord.xNorm, yNorm: selectedWord.yNorm, wNorm: selectedWord.wNorm, hNorm: selectedWord.hNorm, color: '#FACC15' }]); setSelectedWord(null); }} className="font-bold text-amber-600">Highlight</button>
            <button onClick={() => {
              pushElements([...elements, { id: uid(), kind: 'MARK', pageIdx: currentSlotIdx, style: 'WHITE_OUT', xNorm: selectedWord.xNorm, yNorm: selectedWord.yNorm, wNorm: selectedWord.wNorm, hNorm: selectedWord.hNorm, color: '#FFFFFF' }]);
              setTextDraft(selectedWord.text);
              setTextModal({ xNorm: selectedWord.xNorm, yNorm: selectedWord.yNorm, whiteOut: false });
              setSelectedWord(null);
            }} className="font-bold text-emerald-600">Replace</button>
            <button onClick={() => { pushElements([...elements, { id: uid(), kind: 'MARK', pageIdx: currentSlotIdx, style: 'REDACT', xNorm: selectedWord.xNorm, yNorm: selectedWord.yNorm, wNorm: selectedWord.wNorm, hNorm: selectedWord.hNorm, color: '#000000' }]); setSelectedWord(null); }} className="font-bold text-rose-600">Redact</button>
          </div>
        )}

        {/* Floating Selected Overlay Inspector Bar (2-finger Pinch & Rotate / Corner Drag / Size & Angle Sliders / Fix / Delete) */}
        {selectedElement && (() => {
          const b = elementBounds(selectedElement);
          const sliderFrac = selectedElement.kind === 'TEXT'
            ? clamp((selectedElement.fontSizePt - 6) / 58, 0, 1)
            : clamp((b.w - 0.03) / 0.92, 0, 1);
          const rotDeg = selectedElement.kind === 'SIG_OR_IMG' ? (selectedElement.rotationDeg || 0) : 0;
          return (
            <div className="absolute bottom-3 left-1/2 -translate-x-1/2 z-20 bg-white/95 dark:bg-slate-950/95 backdrop-blur-md border border-slate-200 dark:border-slate-700 rounded-2xl shadow-xl px-3 py-2 flex flex-col gap-1.5 text-xs max-w-[94%]">
              <div className="flex items-center gap-2 flex-wrap">
                <span className="font-bold text-blue-600 dark:text-blue-400">Size</span>
                <input
                  type="range"
                  min={0}
                  max={1000}
                  value={Math.round(sliderFrac * 1000)}
                  onPointerDown={() => { sliderPreSnapshotRef.current = makeSnapshot(); }}
                  onKeyDown={() => { if (!sliderPreSnapshotRef.current) sliderPreSnapshotRef.current = makeSnapshot(); }}
                  onChange={(e) => {
                    const f = Number(e.target.value) / 1000;
                    setElements((prev) =>
                      prev.map((el) => (el.id === selectedElement.id ? setElementSizeFraction(el, f) : el))
                    );
                  }}
                  onPointerUp={() => {
                    const snap = sliderPreSnapshotRef.current;
                    sliderPreSnapshotRef.current = null;
                    if (snap && snap.elements !== elementsRef.current) pushUndoSnapshot(snap);
                  }}
                  onKeyUp={() => {
                    const snap = sliderPreSnapshotRef.current;
                    sliderPreSnapshotRef.current = null;
                    if (snap && snap.elements !== elementsRef.current) pushUndoSnapshot(snap);
                  }}
                  className="w-24 sm:w-28 accent-blue-600"
                />
                <span className="font-mono font-bold w-9 text-right">{Math.round(b.w * 100)}%</span>
                <span className="text-[10px] text-slate-500 hidden sm:inline">Pinch 2 fingers to zoom & rotate</span>
              </div>
              {selectedElement.kind === 'SIG_OR_IMG' && (
                <div className="flex items-center gap-1.5 flex-wrap">
                  <span className="font-bold text-indigo-600 dark:text-indigo-400">Angle</span>
                  <input
                    type="range"
                    min={-180}
                    max={180}
                    value={Math.round(rotDeg)}
                    onPointerDown={() => { sliderPreSnapshotRef.current = makeSnapshot(); }}
                    onKeyDown={() => { if (!sliderPreSnapshotRef.current) sliderPreSnapshotRef.current = makeSnapshot(); }}
                    onChange={(e) => {
                      const deg = Number(e.target.value);
                      setElements((prev) =>
                        prev.map((el) => (el.id === selectedElement.id && el.kind === 'SIG_OR_IMG' ? { ...el, rotationDeg: deg } : el))
                      );
                    }}
                    onPointerUp={() => {
                      const snap = sliderPreSnapshotRef.current;
                      sliderPreSnapshotRef.current = null;
                      if (snap && snap.elements !== elementsRef.current) pushUndoSnapshot(snap);
                    }}
                    onKeyUp={() => {
                      const snap = sliderPreSnapshotRef.current;
                      sliderPreSnapshotRef.current = null;
                      if (snap && snap.elements !== elementsRef.current) pushUndoSnapshot(snap);
                    }}
                    className="w-24 sm:w-28 accent-indigo-600"
                  />
                  <span className="font-mono font-bold w-10 text-right">{Math.round(rotDeg)}°</span>
                  <button
                    onClick={() => pushElements(elements.map((el) => (el.id === selectedElement.id ? scaleAndRotateElementCentered(el, 1, -15, 0, 0) : el)))}
                    className="px-1.5 py-0.5 rounded bg-slate-100 dark:bg-slate-800 font-bold text-[11px]"
                  >
                    -15°
                  </button>
                  <button
                    onClick={() => pushElements(elements.map((el) => (el.id === selectedElement.id && el.kind === 'SIG_OR_IMG' ? { ...el, rotationDeg: 0 } : el)))}
                    className="px-1.5 py-0.5 rounded bg-slate-100 dark:bg-slate-800 font-bold text-[11px]"
                  >
                    0°
                  </button>
                  <button
                    onClick={() => pushElements(elements.map((el) => (el.id === selectedElement.id ? scaleAndRotateElementCentered(el, 1, 15, 0, 0) : el)))}
                    className="px-1.5 py-0.5 rounded bg-slate-100 dark:bg-slate-800 font-bold text-[11px]"
                  >
                    +15°
                  </button>
                </div>
              )}
              <div className="flex items-center justify-between gap-2 flex-wrap">
                <div className="flex items-center gap-1.5">
                  <button
                    onClick={() => pushElements(elements.map((el) => (el.id === selectedElement.id ? scaleElementCentered(el, 0.84, 0, 0) : el)))}
                    className="px-2 py-1 rounded-lg bg-slate-100 dark:bg-slate-800 font-bold hover:bg-slate-200 dark:hover:bg-slate-700"
                  >
                    - Size
                  </button>
                  <button
                    onClick={() => pushElements(elements.map((el) => (el.id === selectedElement.id ? scaleElementCentered(el, 1.18, 0, 0) : el)))}
                    className="px-2 py-1 rounded-lg bg-slate-100 dark:bg-slate-800 font-bold hover:bg-slate-200 dark:hover:bg-slate-700"
                  >
                    + Size
                  </button>
                  {selectedElement.kind === 'SIG_OR_IMG' && (
                    <button
                      onClick={() => openCropForSigOrImg(selectedElement)}
                      className="px-2 py-1 rounded-lg bg-teal-50 dark:bg-teal-950/50 font-bold text-teal-700 dark:text-teal-300 inline-flex items-center gap-1 hover:bg-teal-100 dark:hover:bg-teal-900/60"
                    >
                      <Crop className="w-3 h-3" /> Crop
                    </button>
                  )}
                  {selectedElement.kind === 'TEXT' && (
                    <button
                      onClick={() => { setTextDraft(selectedElement.text); setTextModal({ xNorm: selectedElement.xNorm, yNorm: selectedElement.yNorm, whiteOut: false, editId: selectedElement.id }); }}
                      className="px-2 py-1 rounded-lg bg-blue-50 dark:bg-blue-950/40 font-bold text-blue-600 dark:text-blue-300"
                    >
                      Edit
                    </button>
                  )}
                </div>
                <div className="flex items-center gap-1.5">
                  <button
                    onClick={() => {
                      setSelectedId(null);
                      showToast('Object fixed in place (tap anytime to move, zoom or rotate)');
                    }}
                    className="px-2.5 py-1 rounded-lg bg-emerald-600 hover:bg-emerald-700 text-white font-bold inline-flex items-center gap-1"
                  >
                    <Check className="w-3 h-3" /> Fix
                  </button>
                  <button
                    onClick={() => { pushElements(elements.filter((e) => e.id !== selectedElement.id)); setSelectedId(null); }}
                    className="px-2 py-1 rounded-lg bg-rose-50 dark:bg-rose-950/40 font-bold text-rose-600"
                  >
                    Delete
                  </button>
                </div>
              </div>
            </div>
          );
        })()}
        </div>
      </div>

      {/* Bottom Palette & Tool Dock */}
      {pageSlots.length > 0 && (
        <div className="bg-white dark:bg-slate-900 rounded-2xl border border-slate-200 dark:border-slate-800 p-3 space-y-2.5 shadow-xs">
          <div className="flex items-center justify-between gap-2 overflow-x-auto scrollbar-none">
            <div className="flex items-center gap-2 shrink-0">
              {PALETTE.map((c) => (
                <button
                  key={c.hex}
                  onClick={() => setActiveColor(c.hex)}
                  style={{ backgroundColor: c.hex }}
                  title={c.name}
                  className={`w-6 h-6 rounded-full border-2 transition ${activeColor === c.hex ? 'border-teal-600 scale-110' : 'border-slate-300'}`}
                />
              ))}
            </div>
            <div className="flex items-center gap-2 shrink-0 text-xs">
              <button
                onClick={handleUndo}
                disabled={undoStack.length === 0}
                className="px-2 py-1 rounded-lg bg-slate-100 dark:bg-slate-800 text-slate-700 dark:text-slate-200 font-bold inline-flex items-center gap-1 disabled:opacity-35 hover:bg-slate-200 dark:hover:bg-slate-700"
                title="Undo (Ctrl+Z)"
              >
                <Undo2 className="w-3.5 h-3.5" /> Undo
              </button>
              <button
                onClick={handleRedo}
                disabled={redoStack.length === 0}
                className="px-2 py-1 rounded-lg bg-slate-100 dark:bg-slate-800 text-slate-700 dark:text-slate-200 font-bold inline-flex items-center gap-1 disabled:opacity-35 hover:bg-slate-200 dark:hover:bg-slate-700"
                title="Redo (Ctrl+Y)"
              >
                <Redo2 className="w-3.5 h-3.5" /> Redo
              </button>
              <button
                onClick={handleToolbarCropClick}
                className="px-2 py-1 rounded-lg bg-teal-50 dark:bg-teal-950/50 text-teal-700 dark:text-teal-300 font-bold inline-flex items-center gap-1 hover:bg-teal-100 dark:hover:bg-teal-900/60"
                title="Crop selected image or signature"
              >
                <Crop className="w-3.5 h-3.5" /> Crop
              </button>
              {savedSigStrokes.length > 0 && (
                <button onClick={() => setShowSigPad(true)} className="px-2 py-1 rounded-lg bg-indigo-50 dark:bg-indigo-950/50 text-indigo-700 dark:text-indigo-300 font-bold">
                  New Sig
                </button>
              )}
              <button onClick={() => setStrokePt((s) => (s >= 7 ? 2 : s + 1.5))} className="px-2 py-1 rounded-lg bg-slate-100 dark:bg-slate-800 font-bold">
                Stroke {strokePt.toFixed(0)}pt
              </button>
              <button onClick={() => setShowOrganizer(true)} className="px-2.5 py-1 rounded-lg bg-teal-50 dark:bg-teal-950/50 text-teal-700 dark:text-teal-300 font-bold">
                Organize Pages
              </button>
            </div>
          </div>

          <div className="flex items-center gap-1.5 overflow-x-auto scrollbar-none pb-0.5">
            {TOOLS.map((t) => {
              const Icon = t.Icon;
              const active = tool === t.id;
              return (
                <button
                  key={t.id}
                  onClick={() => {
                    setTool(t.id);
                    if (t.id !== 'VIEW_PAN') setSelectedId(null);
                    if (t.id === 'SIGNATURE' && savedSigStrokes.length === 0) setShowSigPad(true);
                    else if (t.id === 'IMAGE_STAMP') imageInputRef.current?.click();
                  }}
                  className={`px-2.5 py-1.5 rounded-xl text-xs font-semibold inline-flex items-center gap-1.5 whitespace-nowrap shrink-0 transition ${
                    active
                      ? 'bg-teal-600 text-white shadow-xs'
                      : 'bg-slate-100 dark:bg-slate-800 text-slate-700 dark:text-slate-300 hover:bg-slate-200 dark:hover:bg-slate-700'
                  }`}
                >
                  <Icon className="w-3.5 h-3.5" /> {t.label}
                </button>
              );
            })}
          </div>
        </div>
      )}

      {/* Text Dialog */}
      {textModal && (
        <div className="fixed inset-0 z-50 bg-slate-950/60 flex items-center justify-center p-4" onClick={() => setTextModal(null)}>
          <div onClick={(e) => e.stopPropagation()} className="bg-white dark:bg-slate-900 rounded-2xl p-4 max-w-sm w-full space-y-3 border border-slate-200 dark:border-slate-700 shadow-2xl">
            <h4 className="font-bold text-sm">{textModal.editId ? 'Edit Text Box' : textModal.whiteOut ? 'White-Out & Replace Text' : 'Add Text Box'}</h4>
            <textarea
              rows={3}
              value={textDraft}
              onChange={(e) => setTextDraft(e.target.value)}
              placeholder="Enter text..."
              className="w-full p-2.5 rounded-xl border border-slate-300 dark:border-slate-700 bg-transparent text-sm"
            />
            <div className="flex items-center justify-between text-xs">
              <label className="inline-flex items-center gap-1.5 font-bold">
                <input type="checkbox" checked={fontBold} onChange={(e) => setFontBold(e.target.checked)} /> Bold
              </label>
              <span>Size: {fontSizePt}pt</span>
              <input type="range" min={10} max={32} value={fontSizePt} onChange={(e) => setFontSizePt(Number(e.target.value))} className="w-28" />
            </div>
            <div className="flex justify-end gap-2">
              <button onClick={() => setTextModal(null)} className="px-3 py-1.5 rounded-xl text-xs font-bold text-slate-500">Cancel</button>
              <button
                disabled={!textDraft.trim()}
                onClick={() => {
                  if (textModal.editId) {
                    pushElements(elements.map((el) => el.id === textModal.editId && el.kind === 'TEXT' ? { ...el, text: textDraft, fontSizePt, bold: fontBold, color: activeColor } : el));
                  } else {
                    const el: EditorElement = {
                      id: uid(), kind: 'TEXT', pageIdx: currentSlotIdx,
                      xNorm: textModal.xNorm, yNorm: textModal.yNorm, wNorm: 0.35,
                      text: textDraft, fontSizePt, bold: fontBold,
                      color: activeColor === '#FFFFFF' ? '#0F172A' : activeColor,
                      bgColor: textModal.whiteOut ? '#FFFFFF' : undefined,
                    };
                    pushElements([...elements, el]);
                    setSelectedId(el.id);
                  }
                  setTextModal(null);
                }}
                className="px-4 py-1.5 rounded-xl bg-teal-600 text-white text-xs font-bold disabled:opacity-40"
              >
                Apply
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Signature Pad Modal */}
      {showSigPad && (
        <div className="fixed inset-0 z-50 bg-slate-950/60 flex items-center justify-center p-4" onClick={() => setShowSigPad(false)}>
          <div onClick={(e) => e.stopPropagation()} className="bg-white dark:bg-slate-900 rounded-2xl p-4 max-w-md w-full space-y-3 border border-slate-200 dark:border-slate-700 shadow-2xl">
            <h4 className="font-bold text-sm">Draw Signature</h4>
            <canvas
              ref={sigCanvasRef}
              width={400}
              height={180}
              onPointerDown={(e) => {
                const r = sigCanvasRef.current!.getBoundingClientRect();
                sigDrawingRef.current = true;
                sigCurrentStrokeRef.current = [{ x: (e.clientX - r.left) / r.width, y: (e.clientY - r.top) / r.height }];
              }}
              onPointerMove={(e) => {
                if (!sigDrawingRef.current) return;
                const c = sigCanvasRef.current!;
                const r = c.getBoundingClientRect();
                const pt = { x: (e.clientX - r.left) / r.width, y: (e.clientY - r.top) / r.height };
                sigCurrentStrokeRef.current.push(pt);
                const ctx = c.getContext('2d')!;
                ctx.strokeStyle = activeColor === '#FFFFFF' ? '#0F172A' : activeColor;
                ctx.lineWidth = 3;
                ctx.lineCap = 'round';
                const pts = sigCurrentStrokeRef.current;
                if (pts.length >= 2) {
                  ctx.beginPath();
                  ctx.moveTo(pts[pts.length - 2].x * c.width, pts[pts.length - 2].y * c.height);
                  ctx.lineTo(pt.x * c.width, pt.y * c.height);
                  ctx.stroke();
                }
              }}
              onPointerUp={() => {
                if (!sigDrawingRef.current) return;
                sigDrawingRef.current = false;
                if (sigCurrentStrokeRef.current.length >= 2) sigDraftStrokesRef.current.push(sigCurrentStrokeRef.current);
                sigCurrentStrokeRef.current = [];
              }}
              className="w-full h-44 bg-white border border-slate-300 rounded-xl touch-none"
            />
            <div className="flex justify-between">
              <button
                onClick={() => {
                  sigDraftStrokesRef.current = [];
                  sigCanvasRef.current?.getContext('2d')?.clearRect(0, 0, 400, 180);
                }}
                className="text-xs font-bold text-slate-500"
              >
                Clear
              </button>
              <div className="flex gap-2">
                <button onClick={() => setShowSigPad(false)} className="px-3 py-1.5 text-xs font-bold text-slate-500">Cancel</button>
                <button
                  onClick={() => {
                    if (sigDraftStrokesRef.current.length === 0) return;
                    const strokes = [...sigDraftStrokesRef.current];
                    setSavedSigStrokes(strokes);
                    const pt = pendingSigPt || { xNorm: 0.35, yNorm: 0.72 };
                    const el: EditorElement = {
                      id: uid(), kind: 'SIG_OR_IMG', pageIdx: currentSlotIdx,
                      xNorm: Math.max(0.05, Math.min(0.7, pt.xNorm)),
                      yNorm: Math.max(0.05, Math.min(0.85, pt.yNorm)),
                      wNorm: 0.28, hNorm: 0.11, rotationDeg: 0, strokes,
                      color: activeColor === '#FFFFFF' ? '#0F172A' : activeColor,
                    };
                    pushElements([...elements, el]);
                    setSelectedId(el.id);
                    setTool('VIEW_PAN');
                    setPendingSigPt(null);
                    setShowSigPad(false);
                    sigDraftStrokesRef.current = [];
                    showToast('Signature placed — drag to move, pinch 2 fingers to zoom & rotate');
                  }}
                  className="px-4 py-1.5 rounded-xl bg-teal-600 text-white text-xs font-bold"
                >
                  Place Signature
                </button>
              </div>
            </div>
          </div>
        </div>
      )}

      {/* Search Modal */}
      {showSearchModal && (
        <div className="fixed inset-0 z-50 bg-slate-950/60 flex items-center justify-center p-4" onClick={() => setShowSearchModal(false)}>
          <div onClick={(e) => e.stopPropagation()} className="bg-white dark:bg-slate-900 rounded-2xl p-4 max-w-md w-full space-y-3 border border-slate-200 dark:border-slate-700 shadow-2xl">
            <div className="flex items-center justify-between">
              <h4 className="font-bold text-sm">Search PDF Text</h4>
              <button onClick={() => setShowSearchModal(false)}><X className="w-4 h-4" /></button>
            </div>
            <div className="flex gap-2">
              <input value={searchQuery} onChange={(e) => setSearchQuery(e.target.value)} placeholder="Type word or phrase..." className="flex-1 px-3 py-2 rounded-xl border border-slate-300 dark:border-slate-700 bg-transparent text-xs" />
              <button onClick={handleRunSearch} className="px-4 py-2 rounded-xl bg-teal-600 text-white text-xs font-bold">Find</button>
            </div>
            <div className="max-h-60 overflow-y-auto space-y-2">
              {searchResults.map((hit, i) => (
                <button
                  key={i}
                  onClick={() => { switchToPage(hit.slotIdx); setShowSearchModal(false); }}
                  className="w-full text-left p-2.5 rounded-xl border border-slate-200 dark:border-slate-800 hover:border-teal-500 text-xs"
                >
                  <div className="font-bold text-teal-600">Page {hit.slotIdx + 1}</div>
                  <div className="text-slate-600 dark:text-slate-300 truncate">{hit.snippet}</div>
                </button>
              ))}
            </div>
          </div>
        </div>
      )}

      {/* Page Organizer Modal */}
      {showOrganizer && (
        <div className="fixed inset-0 z-50 bg-slate-950/60 flex items-center justify-center p-4" onClick={() => setShowOrganizer(false)}>
          <div onClick={(e) => e.stopPropagation()} className="bg-white dark:bg-slate-900 rounded-2xl p-4 max-w-lg w-full max-h-[85vh] flex flex-col gap-3 border border-slate-200 dark:border-slate-700 shadow-2xl">
            <div className="flex items-center justify-between">
              <h4 className="font-bold text-sm">Page Organizer ({pageSlots.length} Pages)</h4>
              <button onClick={() => setShowOrganizer(false)}><X className="w-4 h-4" /></button>
            </div>
            <div className="flex gap-1.5 overflow-x-auto scrollbar-none pb-1 text-xs shrink-0">
              {(['BLANK', 'RULED', 'GRID'] as BlankStyle[]).map((st) => (
                <button
                  key={st}
                  onClick={() => {
                    const insertAt = currentSlotIdx + 1;
                    const nextSlots = [...pageSlots];
                    nextSlots.splice(insertAt, 0, { id: uid(), sourceType: 'BLANK_PAGE', blankStyle: st, rotationDeg: 0, label: `${st} Page` });
                    const nextElements = elements.map((el) => (el.pageIdx >= insertAt ? { ...el, pageIdx: el.pageIdx + 1 } : el));
                    pushDocumentState(nextSlots, nextElements, insertAt);
                  }}
                  className="px-2.5 py-1.5 rounded-lg bg-slate-100 dark:bg-slate-800 font-bold whitespace-nowrap"
                >
                  + {st} Page
                </button>
              ))}
              <button onClick={() => imagePageInputRef.current?.click()} className="px-2.5 py-1.5 rounded-lg bg-slate-100 dark:bg-slate-800 font-bold whitespace-nowrap">+ Image Page</button>
              <button onClick={() => mergePdfInputRef.current?.click()} className="px-2.5 py-1.5 rounded-lg bg-slate-100 dark:bg-slate-800 font-bold whitespace-nowrap">+ Merge PDF</button>
            </div>
            <div className="grid grid-cols-2 gap-2.5 overflow-y-auto flex-1">
              {pageSlots.map((slot, idx) => (
                <div
                  key={slot.id}
                  onClick={() => { switchToPage(idx); setShowOrganizer(false); }}
                  className={`p-2.5 rounded-xl border cursor-pointer space-y-2 ${idx === currentSlotIdx ? 'border-teal-600 bg-teal-50/40 dark:bg-teal-950/20' : 'border-slate-200 dark:border-slate-800'}`}
                >
                  <div className="flex items-center justify-between text-xs font-bold">
                    <span>#{idx + 1}</span>
                    <span className="truncate max-w-[110px] text-slate-500 font-normal">{slot.label}</span>
                  </div>
                  <div className="flex items-center justify-between text-xs" onClick={(e) => e.stopPropagation()}>
                    <button onClick={() => moveSlot(idx, idx - 1)} disabled={idx === 0} className="p-1 rounded hover:bg-slate-200 dark:hover:bg-slate-800 disabled:opacity-30"><ChevronLeft className="w-3.5 h-3.5" /></button>
                    <button onClick={() => pushDocumentState(pageSlots.map((p, i) => i === idx ? { ...p, rotationDeg: (p.rotationDeg + 90) % 360 } : p), elements, currentSlotIdx)} className="p-1 rounded hover:bg-slate-200 dark:hover:bg-slate-800"><RotateCw className="w-3.5 h-3.5" /></button>
                    <button onClick={() => {
                      const nextSlots = [...pageSlots];
                      nextSlots.splice(idx + 1, 0, { ...slot, id: uid(), label: `${slot.label} (Copy)` });
                      const nextElements = elements.map((el) => el.pageIdx > idx ? { ...el, pageIdx: el.pageIdx + 1 } : el);
                      pushDocumentState(nextSlots, nextElements, currentSlotIdx);
                    }} className="p-1 rounded hover:bg-slate-200 dark:hover:bg-slate-800"><Copy className="w-3.5 h-3.5" /></button>
                    <button
                      disabled={pageSlots.length <= 1}
                      onClick={() => {
                        const nextSlots = pageSlots.filter((_, i) => i !== idx);
                        const nextElements = elements.filter((el) => el.pageIdx !== idx).map((el) => el.pageIdx > idx ? { ...el, pageIdx: el.pageIdx - 1 } : el);
                        const nextIdx = Math.min(currentSlotIdx, Math.max(0, nextSlots.length - 1));
                        pushDocumentState(nextSlots, nextElements, nextIdx);
                      }}
                      className="p-1 rounded hover:bg-rose-100 text-rose-600 disabled:opacity-30"
                    >
                      <Trash2 className="w-3.5 h-3.5" />
                    </button>
                    <button onClick={() => moveSlot(idx, idx + 1)} disabled={idx === pageSlots.length - 1} className="p-1 rounded hover:bg-slate-200 dark:hover:bg-slate-800 disabled:opacity-30"><ChevronRight className="w-3.5 h-3.5" /></button>
                  </div>
                </div>
              ))}
            </div>
          </div>
        </div>
      )}

      {/* Image & Signature Cropping Modal */}
      {cropTarget && (
        <ImageCropModal
          target={cropTarget}
          onClose={() => setCropTarget(null)}
          showToast={showToast}
          onApplyImageCrop={(crop, croppedDataUrl) => {
            if (cropTarget.kind === 'IMAGE_ELEMENT') {
              pushElements(
                elements.map((el) => {
                  if (el.id !== cropTarget.elementId || el.kind !== 'SIG_OR_IMG') return el;
                  const geom = computeCroppedOverlayGeometry(el, crop);
                  return { ...el, ...geom, imageUrl: croppedDataUrl };
                })
              );
              showToast('Cropped image successfully');
            } else if (cropTarget.kind === 'IMAGE_PAGE') {
              const nextSlots = pageSlots.map((s) =>
                s.id === cropTarget.slotId ? { ...s, imageUrl: croppedDataUrl, rotationDeg: 0 } : s
              );
              pushDocumentState(nextSlots, elements, currentSlotIdx);
              showToast('Cropped image page successfully');
            }
            setCropTarget(null);
          }}
          onApplyStrokesCrop={(crop, croppedStrokes) => {
            if (cropTarget.kind === 'STROKES_ELEMENT') {
              pushElements(
                elements.map((el) => {
                  if (el.id !== cropTarget.elementId || el.kind !== 'SIG_OR_IMG') return el;
                  const geom = computeCroppedOverlayGeometry(el, crop);
                  return { ...el, ...geom, strokes: croppedStrokes };
                })
              );
              showToast('Cropped signature successfully');
            }
            setCropTarget(null);
          }}
        />
      )}
    </div>
  );
};

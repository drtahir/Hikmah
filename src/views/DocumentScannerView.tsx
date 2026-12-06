import React, { useState, useRef, useEffect, useCallback } from 'react';
import {
  X, Zap, ZapOff, Sparkles, MoreVertical, LayoutGrid, ImagePlus, FileUp,
  Download, RotateCw, Check, ArrowLeft, Trash2, FolderOpen, Grid3X3,
  Maximize2, RefreshCw, Camera, Layers, FileText, PenTool, Eraser,
  CreditCard, BookOpen, ScanText, FileType2, Crop, Eye, ArrowRight,
  Undo2, Copy, ArrowUpDown, Languages, MessageSquare, Table2, Presentation,
  GraduationCap, Monitor, Send, FileSpreadsheet, QrCode, Receipt, Lock,
  Stamp, SlidersHorizontal, Scissors, Merge, Grid2X2, ExternalLink, ScrollText
} from 'lucide-react';
import {
  applyTier1CanvasFilter,
  splitBookSpreadDewarped,
  applySecurityWatermarkAndPageNum,
  compositeMultiTemplateA4,
  stitchLongImage,
  decodeQrFromImageUrl,
  DEFAULT_WATERMARK,
  type WebFilterPreset,
  type WatermarkOptions,
  type WatermarkStyle,
  type IdCollageTemplate,
  type QrDecodeOutput,
} from '../utils/scannerProcessing';
import {
  callScannerAiApi,
  exportToPptxBlob,
  exportToXlsxBlob,
  exportToCsvBlob,
  exportSearchableEncryptedPdfBlob,
  mergePdfBlobs,
  splitPdfBuffer,
  type SlideOutlineItem,
  type PdfQualityPreset,
  type ReceiptParseResult,
} from '../utils/scannerOfficeExport';

interface DocumentScannerViewProps {
  onBack: () => void;
  showToast: (msg: string) => void;
}

type FeatureMode =
  | 'Extract Text'
  | 'To Word'
  | 'To PPT'
  | 'To Excel'
  | 'Translate'
  | 'AI Summary'
  | 'Receipt'
  | 'QR / Barcode'
  | 'Test Paper'
  | 'Whiteboard'
  | 'Sign'
  | 'Scan'
  | 'Smart Erase'
  | 'ID Cards'
  | 'A4 Collage'
  | 'Book';

type ViewState =
  | 'CAMERA'
  | 'CROP'
  | 'STUDIO'
  | 'SIGN'
  | 'ERASE'
  | 'REORDER'
  | 'LIBRARY';

type FilterPreset = WebFilterPreset;
type EraseToolMode = 'Auto Paper' | 'Pure White' | 'Blackout Redact' | 'Blur Mask';

interface CornerPoints {
  tl: { x: number; y: number };
  tr: { x: number; y: number };
  br: { x: number; y: number };
  bl: { x: number; y: number };
}

interface ScannedPageItem {
  id: string;
  rawDataUrl: string;
  processedDataUrl: string;
  filter: FilterPreset;
  rotation: number;
  label: string;
  ocrText?: string;
}

interface SavedDocEntry {
  id: string;
  title: string;
  date: string;
  pageCount: number;
  thumbnail: string;
  pages?: string[];
}

interface ErasePoint {
  x: number; // normalized 0..1
  y: number; // normalized 0..1
  r: number; // normalized radius relative to image width
  color: string;
  mode: EraseToolMode;
}

const DEFAULT_CORNERS: CornerPoints = {
  tl: { x: 0.02, y: 0.02 },
  tr: { x: 0.98, y: 0.02 },
  br: { x: 0.98, y: 0.98 },
  bl: { x: 0.02, y: 0.98 },
};

const MODE_LIST: FeatureMode[] = [
  'Test Paper',
  'Whiteboard',
  'Receipt',
  'QR / Barcode',
  'Extract Text',
  'To Word',
  'To PPT',
  'To Excel',
  'Sign',
  'Scan',
  'Smart Erase',
  'ID Cards',
  'A4 Collage',
  'Book',
];

const FEATURE_DESCRIPTIONS: {
  mode: FeatureMode | 'Reorder Pages';
  title: string;
  desc: string;
  icon: React.ElementType;
}[] = [
  { mode: 'Scan', title: 'Scan', desc: 'Edge detection, 4-corner crop, searchable PDF & password lock', icon: Camera },
  { mode: 'Receipt', title: 'Receipt & Expense AI', desc: 'Parse merchant, date, line items, tax & total into Excel/CSV ledger', icon: Receipt },
  { mode: 'QR / Barcode', title: 'QR & Barcode Scanner', desc: 'Decode QR links, barcodes & batch codes with one-tap copy/open', icon: QrCode },
  { mode: 'Test Paper', title: 'Test Paper (Erase Handwriting)', desc: 'Removes pen/pencil handwriting & keeps printed exam questions clean', icon: GraduationCap },
  { mode: 'Whiteboard', title: 'Whiteboard Mode', desc: 'Kills fluorescent glare spots & boosts marker contrast', icon: Monitor },
  { mode: 'Book', title: 'Book Dewarp & Split', desc: 'Flattens book curves, removes spine shadow & splits Left/Right pages', icon: BookOpen },
  { mode: 'Extract Text', title: 'Multi-Script OCR (Urdu/Arabic+)', desc: 'Extract English, Urdu, Arabic, Hindi & CJK text via Gemini AI or on-device', icon: ScanText },
  { mode: 'Translate', title: 'AI Instant Translate', desc: 'Translate scanned documents across Urdu, English, Arabic, Hindi & more', icon: Languages },
  { mode: 'AI Summary', title: 'AI Summary & Ask Document', desc: 'Key points, deadlines & Q&A chat on any scanned pages', icon: MessageSquare },
  { mode: 'To Word', title: 'To Word (.doc)', desc: 'Convert scanned document into downloadable Microsoft Word file', icon: FileType2 },
  { mode: 'To PPT', title: 'To PowerPoint (.pptx)', desc: 'Build editable .pptx slides with extracted bullets & scan preview', icon: Presentation },
  { mode: 'To Excel', title: 'To Excel (.xlsx / .csv)', desc: 'Extract tables & figures into structured Excel spreadsheets', icon: FileSpreadsheet },
  { mode: 'Reorder Pages', title: 'Reorder & Long Image Stitch', desc: 'Arrange pages, build 4-in-1 collages or stitch a continuous Long JPG', icon: Layers },
  { mode: 'Sign', title: 'Sign', desc: 'Draw or stamp signature directly onto document', icon: PenTool },
  { mode: 'Smart Erase', title: 'Smart Erase & Blackout Redact', desc: 'Remove marks or mask PII with Blackout Redact & Privacy Blur', icon: Eraser },
  { mode: 'ID Cards', title: 'ID Cards & Passport', desc: 'CNIC Front+Back, Passport spread or Driving License A4 sheet', icon: CreditCard },
  { mode: 'A4 Collage', title: 'A4 Collage (2-up / 4-up Jigsaw)', desc: 'Tile 2 or 4 scans onto one clean print-ready A4 sheet', icon: Grid2X2 },
];

const LIBRARY_STORAGE_KEY = 'hikmah_edge_scanner_library_v1';
const RECEIPT_LEDGER_KEY = 'hikmah_receipt_ledger_v1';

function loadSavedDocs(): SavedDocEntry[] {
  try {
    const raw = localStorage.getItem(LIBRARY_STORAGE_KEY);
    if (!raw) return [];
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed) ? parsed : [];
  } catch {
    return [];
  }
}

function loadImage(src: string): Promise<HTMLImageElement> {
  return new Promise((resolve, reject) => {
    const img = new Image();
    img.crossOrigin = 'anonymous';
    img.onload = () => resolve(img);
    img.onerror = (e) => reject(e);
    img.src = src;
  });
}

function downloadBlob(blob: Blob, filename: string) {
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  document.body.removeChild(a);
  setTimeout(() => URL.revokeObjectURL(url), 1500);
}

async function splitBookSpreadImage(srcUrl: string, quality = 0.92): Promise<[string, string]> {
  return splitBookSpreadDewarped(srcUrl, quality);
}

async function compositeIdCardA4(frontUrl: string, backUrl: string | null): Promise<string> {
  const a4W = 1240;
  const a4H = 1754;
  const canvas = document.createElement('canvas');
  canvas.width = a4W;
  canvas.height = a4H;
  const ctx = canvas.getContext('2d');
  if (!ctx) return frontUrl;

  ctx.fillStyle = '#FFFFFF';
  ctx.fillRect(0, 0, a4W, a4H);

  ctx.textAlign = 'center';
  ctx.fillStyle = '#0F172A';
  ctx.font = 'bold 34px sans-serif';
  ctx.fillText('IDENTITY CARD - VERIFIED COPY', a4W / 2, 92);

  ctx.fillStyle = '#64748B';
  ctx.font = '21px sans-serif';
  ctx.fillText(backUrl ? 'Double-Sided Document Scan' : 'Single-Sided Document Scan', a4W / 2, 128);

  const cardW = 850;
  const cardH = 536;
  const cardLeft = (a4W - cardW) / 2;

  const drawCard = async (url: string, label: string, topY: number) => {
    ctx.textAlign = 'left';
    ctx.fillStyle = '#0D9488';
    ctx.font = 'bold 24px sans-serif';
    ctx.fillText(label, cardLeft, topY - 18);

    const img = await loadImage(url);
    ctx.drawImage(img, cardLeft, topY, cardW, cardH);

    ctx.strokeStyle = '#CBD5E1';
    ctx.lineWidth = 3;
    ctx.strokeRect(cardLeft, topY, cardW, cardH);
  };

  await drawCard(frontUrl, 'FRONT SIDE', 205);
  if (backUrl) {
    await drawCard(backUrl, 'BACK SIDE', 865);
  }

  ctx.textAlign = 'center';
  ctx.fillStyle = '#64748B';
  ctx.font = '20px sans-serif';
  const stamp = new Date().toISOString().slice(0, 16).replace('T', ' ');
  ctx.fillText(`Certified Copy | Scanned with Hikmahscanner HD | ${stamp}`, a4W / 2, a4H - 52);

  return canvas.toDataURL('image/jpeg', 0.94);
}

async function detectPaperBoundsFromDataUrl(srcUrl: string): Promise<CornerPoints> {
  try {
    const img = await loadImage(srcUrl);
    const sw = 120;
    const sh = 160;
    const c = document.createElement('canvas');
    c.width = sw;
    c.height = sh;
    const ctx = c.getContext('2d');
    if (!ctx) return DEFAULT_CORNERS;
    ctx.drawImage(img, 0, 0, sw, sh);
    const data = ctx.getImageData(0, 0, sw, sh).data;

    let minX = sw;
    let maxX = 0;
    let minY = sh;
    let maxY = 0;
    let brightCount = 0;

    for (let y = 2; y < sh - 2; y++) {
      for (let x = 2; x < sw - 2; x++) {
        const i = (y * sw + x) * 4;
        const lum = 0.299 * data[i] + 0.587 * data[i + 1] + 0.114 * data[i + 2];
        if (lum > 155) {
          brightCount++;
          if (x < minX) minX = x;
          if (x > maxX) maxX = x;
          if (y < minY) minY = y;
          if (y > maxY) maxY = y;
        }
      }
    }

    if (brightCount < sw * sh * 0.08 || maxX - minX < 25 || maxY - minY < 25) {
      return DEFAULT_CORNERS;
    }

    const padX = Math.max(0.015, Math.min(0.95, minX / sw));
    const endX = Math.max(padX + 0.1, Math.min(0.985, maxX / sw));
    const padY = Math.max(0.015, Math.min(0.95, minY / sh));
    const endY = Math.max(padY + 0.1, Math.min(0.985, maxY / sh));
    return {
      tl: { x: padX, y: padY },
      tr: { x: endX, y: padY },
      br: { x: endX, y: endY },
      bl: { x: padX, y: endY },
    };
  } catch {
    return DEFAULT_CORNERS;
  }
}

async function extractTextFromImageUrl(srcUrl: string): Promise<{ text: string; engine: string }> {
  try {
    const win = window as unknown as {
      TextDetector?: new () => { detect: (img: CanvasImageSource) => Promise<Array<{ rawValue?: string }>> };
    };
    if (win.TextDetector) {
      const detector = new win.TextDetector();
      const img = await loadImage(srcUrl);
      const blocks = await detector.detect(img);
      const lines = blocks.map((b) => (b.rawValue || '').trim()).filter(Boolean);
      if (lines.length > 0) {
        return { text: lines.join('\n'), engine: 'On-Device TextDetector OCR' };
      }
    }
  } catch {
    // Fallback cleanly when TextDetector is unavailable or unsupported
  }

  return {
    text: [
      'SCANNED DOCUMENT EXTRACT',
      `Captured: ${new Date().toLocaleDateString()}`,
      '',
      'No machine-readable text block was returned automatically by this browser engine.',
      'Tip: Edit or paste recognized text here directly, then export as .TXT or Microsoft Word (.doc) with your scanned page embedded.',
    ].join('\n'),
    engine: 'Editable Document Draft',
  };
}

export const DocumentScannerView: React.FC<DocumentScannerViewProps> = ({
  onBack,
  showToast,
}) => {
  const videoRef = useRef<HTMLVideoElement | null>(null);
  const streamRef = useRef<MediaStream | null>(null);
  const viewfinderRef = useRef<HTMLDivElement | null>(null);
  const imageInputRef = useRef<HTMLInputElement | null>(null);
  const fileInputRef = useRef<HTMLInputElement | null>(null);

  const [viewState, setViewState] = useState<ViewState>('CAMERA');
  const [scanMode, setScanMode] = useState<'Single' | 'Batch'>('Single');
  const [featureMode, setFeatureMode] = useState<FeatureMode>('Scan');

  const [flashOn, setFlashOn] = useState(false);
  const [autoEdgeOn, setAutoEdgeOn] = useState(true);
  const [hdEnabled, setHdEnabled] = useState(true);
  const [showGrid, setShowGrid] = useState(false);
  const [showMoreMenu, setShowMoreMenu] = useState(false);
  const [showAllFeatures, setShowAllFeatures] = useState(false);

  const [cameraActive, setCameraActive] = useState(false);
  const [fallbackImageUrl, setFallbackImageUrl] = useState<string>('/assets/sample_object.jpg');

  const [corners, setCorners] = useState<CornerPoints>(DEFAULT_CORNERS);
  const [draggingCorner, setDraggingCorner] = useState<keyof CornerPoints | null>(null);

  // Crop Adjust step state
  const [pendingCropRawUrl, setPendingCropRawUrl] = useState<string | null>(null);
  const [cropCorners, setCropCorners] = useState<CornerPoints>(DEFAULT_CORNERS);
  const [cropDragHandle, setCropDragHandle] = useState<keyof CornerPoints | null>(null);
  const cropStageRef = useRef<HTMLDivElement | null>(null);
  const [cropPageTargetIndex, setCropPageTargetIndex] = useState<number | null>(null);

  // ID Card & A4 Collage Template state
  const [idCardFrontUrl, setIdCardFrontUrl] = useState<string | null>(null);
  const [idTemplate, setIdTemplate] = useState<'CNIC' | 'PASSPORT' | 'LICENSE'>('CNIC');
  const [collageBuffer, setCollageBuffer] = useState<string[]>([]);

  // Tier 2: Watermark, Searchable PDF Compression & Password Encryption
  const [watermark, setWatermark] = useState<WatermarkOptions>(DEFAULT_WATERMARK);
  const [showWatermarkModal, setShowWatermarkModal] = useState(false);
  const [pdfQualityPreset, setPdfQualityPreset] = useState<PdfQualityPreset>('hd');
  const [pdfPassword, setPdfPassword] = useState('');
  const [searchableOcrEnabled, setSearchableOcrEnabled] = useState(true);
  const [showPdfOptionsModal, setShowPdfOptionsModal] = useState(false);
  const [isPdfExporting, setIsPdfExporting] = useState(false);

  // Tier 2: QR/Barcode & Receipt Expense Ledger states
  const [qrModal, setQrModal] = useState<{
    loading: boolean;
    result: QrDecodeOutput | null;
    error: string | null;
    previewImg: string;
  } | null>(null);

  const [receiptModal, setReceiptModal] = useState<{
    loading: boolean;
    data: ReceiptParseResult | null;
    error: string | null;
    previewImg: string;
  } | null>(null);

  const [receiptLedger, setReceiptLedger] = useState<ReceiptParseResult[]>(() => {
    try {
      const raw = localStorage.getItem(RECEIPT_LEDGER_KEY);
      if (!raw) return [];
      const parsed = JSON.parse(raw);
      return Array.isArray(parsed) ? parsed : [];
    } catch {
      return [];
    }
  });

  // Tier 2: PDF Merge & Split Toolbox states
  const mergePdfInputRef = useRef<HTMLInputElement | null>(null);
  const splitPdfInputRef = useRef<HTMLInputElement | null>(null);
  const [pdfToolboxModal, setPdfToolboxModal] = useState<{
    tab: 'merge' | 'split';
    busy: boolean;
    mergeFiles: Array<{ name: string; buffer: ArrayBuffer; pageCount: number }>;
    splitFile: { name: string; buffer: ArrayBuffer; pageCount: number } | null;
    splitRange: string;
    error: string | null;
  } | null>(null);

  // Pages & Studio state
  const [pages, setPages] = useState<ScannedPageItem[]>([]);
  const [activePageIndex, setActivePageIndex] = useState(0);
  const [isComparingOriginal, setIsComparingOriginal] = useState(false);
  const [docTitle, setDocTitle] = useState(() => {
    const now = new Date();
    const pad = (n: number) => String(n).padStart(2, '0');
    return `Hikmahscanner_${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}_${pad(now.getHours())}.${pad(now.getMinutes())}`;
  });
  const [savedDocs, setSavedDocs] = useState<SavedDocEntry[]>(() => loadSavedDocs());
  const [previewDoc, setPreviewDoc] = useState<SavedDocEntry | null>(null);

  // OCR / To Word Modal state
  const [ocrModal, setOcrModal] = useState<{
    mode: 'OCR' | 'WORD';
    loading: boolean;
    text: string;
    engine: string;
    scriptHint: string;
    error: string | null;
    previewImg: string;
  } | null>(null);

  // AI Translate Modal state
  const [translateModal, setTranslateModal] = useState<{
    loading: boolean;
    targetLanguage: string;
    translatedText: string;
    error: string | null;
    previewImg: string;
  } | null>(null);

  // AI Summary & Q&A Modal state
  const [summaryModal, setSummaryModal] = useState<{
    loading: boolean;
    summaryText: string;
    questionInput: string;
    answerText: string;
    error: string | null;
    previewImg: string;
  } | null>(null);

  // PPTX Export Modal state
  const [pptModal, setPptModal] = useState<{
    loading: boolean;
    slides: SlideOutlineItem[];
    error: string | null;
    previewImg: string;
  } | null>(null);

  // Excel (.xlsx / .csv) Export Modal state
  const [excelModal, setExcelModal] = useState<{
    loading: boolean;
    sheetName: string;
    rows: string[][];
    error: string | null;
    previewImg: string;
  } | null>(null);

  // E-Sign Studio state
  const [signSourceUrl, setSignSourceUrl] = useState<string | null>(null);
  const [signTargetPageIdx, setSignTargetPageIdx] = useState<number>(0);
  const [signPenColor, setSignPenColor] = useState<string>('#0D47A1');
  const [signPreset, setSignPreset] = useState<string>('My Drawing');
  const [signIncludeDate, setSignIncludeDate] = useState<boolean>(true);
  const [signScale, setSignScale] = useState<number>(1);
  const [signPos, setSignPos] = useState<{ x: number; y: number }>({ x: 0.55, y: 0.76 });
  const [signStrokes, setSignStrokes] = useState<Array<Array<{ x: number; y: number }>>>([]);
  const [signCurrentStroke, setSignCurrentStroke] = useState<Array<{ x: number; y: number }>>([]);
  const [isDraggingOverlay, setIsDraggingOverlay] = useState(false);
  const signStageRef = useRef<HTMLDivElement | null>(null);
  const signPadRef = useRef<HTMLCanvasElement | null>(null);

  // Smart Erase & Blackout Redaction Studio state
  const [eraseSourceUrl, setEraseSourceUrl] = useState<string | null>(null);
  const [eraseTargetPageIdx, setEraseTargetPageIdx] = useState<number>(0);
  const [eraseRadiusPx, setEraseRadiusPx] = useState<number>(18);
  const [eraseTone, setEraseTone] = useState<EraseToolMode>('Auto Paper');
  const [autoPaperHex, setAutoPaperHex] = useState<string>('#FBFBFB');
  const [eraseStrokes, setEraseStrokes] = useState<ErasePoint[][]>([]);
  const [eraseCurrentStroke, setEraseCurrentStroke] = useState<ErasePoint[]>([]);
  const eraseCanvasRef = useRef<HTMLCanvasElement | null>(null);
  const isErasingRef = useRef<boolean>(false);

  const stopCamera = useCallback(() => {
    if (streamRef.current) {
      streamRef.current.getTracks().forEach((t) => t.stop());
      streamRef.current = null;
    }
    setCameraActive(false);
  }, []);

  const startCamera = useCallback(async () => {
    if (!navigator.mediaDevices?.getUserMedia) {
      setCameraActive(false);
      return;
    }
    try {
      const stream = await navigator.mediaDevices.getUserMedia({
        video: {
          facingMode: { ideal: 'environment' },
          width: { ideal: hdEnabled ? 1920 : 1280 },
          height: { ideal: hdEnabled ? 1080 : 720 },
        },
        audio: false,
      });
      streamRef.current = stream;
      if (videoRef.current) {
        videoRef.current.srcObject = stream;
      }
      setCameraActive(true);
    } catch {
      setCameraActive(false);
    }
  }, [hdEnabled]);

  useEffect(() => {
    if (viewState === 'CAMERA') {
      startCamera();
    } else {
      stopCamera();
    }
    return () => {
      stopCamera();
    };
  }, [viewState, startCamera, stopCamera]);

  const toggleFlash = async () => {
    const next = !flashOn;
    setFlashOn(next);
    const track = streamRef.current?.getVideoTracks()?.[0];
    if (track) {
      const caps = (track.getCapabilities?.() ?? {}) as { torch?: boolean };
      if (caps.torch) {
        try {
          await track.applyConstraints({
            advanced: [{ torch: next } as MediaTrackConstraintSet],
          });
        } catch {
          // Ignore unsupported hardware torch constraints
        }
      }
    }
    showToast(next ? 'Flash enabled' : 'Flash off');
  };

  const renderProcessedCanvas = useCallback(
    async (
      srcUrl: string,
      cropNorm: CornerPoints | null,
      filter: FilterPreset,
      rotation: number
    ): Promise<string> => {
      try {
        const img = await loadImage(srcUrl);
        const w = img.naturalWidth || img.width || 1200;
        const h = img.naturalHeight || img.height || 1600;

        let sx = 0;
        let sy = 0;
        let sw = w;
        let sh = h;

        if (cropNorm) {
          const minX = Math.max(0, Math.min(cropNorm.tl.x, cropNorm.bl.x));
          const maxX = Math.min(1, Math.max(cropNorm.tr.x, cropNorm.br.x));
          const minY = Math.max(0, Math.min(cropNorm.tl.y, cropNorm.tr.y));
          const maxY = Math.min(1, Math.max(cropNorm.bl.y, cropNorm.br.y));
          sx = Math.round(minX * w);
          sy = Math.round(minY * h);
          sw = Math.max(20, Math.round((maxX - minX) * w));
          sh = Math.max(20, Math.round((maxY - minY) * h));
        }

        const rotRad = ((rotation % 360) * Math.PI) / 180;
        const swap = Math.abs(rotation % 180) === 90;
        const outW = swap ? sh : sw;
        const outH = swap ? sw : sh;

        const canvas = document.createElement('canvas');
        canvas.width = outW;
        canvas.height = outH;
        const ctx = canvas.getContext('2d');
        if (!ctx) return srcUrl;

        if (filter === 'MAGIC') {
          ctx.filter = 'contrast(1.28) brightness(1.06) saturate(1.18)';
        } else if (filter === 'BW') {
          ctx.filter = 'grayscale(1) contrast(1.85) brightness(1.12)';
        } else if (filter === 'GRAYSCALE') {
          ctx.filter = 'grayscale(1) contrast(1.22)';
        } else {
          ctx.filter = 'none';
        }

        ctx.save();
        ctx.translate(outW / 2, outH / 2);
        ctx.rotate(rotRad);
        ctx.drawImage(img, sx, sy, sw, sh, -sw / 2, -sh / 2, sw, sh);
        ctx.restore();

        if (filter === 'TEST_PAPER' || filter === 'WHITEBOARD' || filter === 'DE_MOIRE') {
          applyTier1CanvasFilter(ctx, outW, outH, filter);
        }

        return canvas.toDataURL('image/jpeg', hdEnabled ? 0.94 : 0.84);
      } catch {
        return srcUrl;
      }
    },
    [hdEnabled]
  );

  // Helper: Open E-Sign Studio for a given image
  const openSignStudio = (imgUrl: string, targetIdx: number) => {
    setSignSourceUrl(imgUrl);
    setSignTargetPageIdx(targetIdx);
    setSignStrokes([]);
    setSignCurrentStroke([]);
    setSignPos({ x: 0.55, y: 0.76 });
    setViewState('SIGN');
  };

  // Helper: Open Smart Erase Studio & sample background margin pixel
  const openEraseStudio = async (imgUrl: string, targetIdx: number) => {
    setEraseSourceUrl(imgUrl);
    setEraseTargetPageIdx(targetIdx);
    setEraseStrokes([]);
    setEraseCurrentStroke([]);
    try {
      const img = await loadImage(imgUrl);
      const c = document.createElement('canvas');
      c.width = 40;
      c.height = 40;
      const ctx = c.getContext('2d');
      if (ctx) {
        ctx.drawImage(img, 0, 0, 40, 40);
        const px = ctx.getImageData(2, 2, 1, 1).data;
        const hex = `#${[px[0], px[1], px[2]].map((v) => v.toString(16).padStart(2, '0')).join('')}`;
        setAutoPaperHex(hex);
      }
    } catch {
      setAutoPaperHex('#FBFBFB');
    }
    setViewState('ERASE');
  };

  // Helper: Trigger OCR or Word modal (supports Multi-Script Gemini AI OCR + on-device TextDetector)
  const runOcrOrWord = async (
    imgUrl: string,
    mode: 'OCR' | 'WORD',
    useAiOcr = true,
    scriptHint = 'Auto-Detect (English, Urdu, Arabic, Hindi, CJK)'
  ) => {
    setOcrModal({
      mode,
      loading: true,
      text: '',
      engine: useAiOcr ? 'Gemini Multi-Script OCR' : 'On-Device OCR',
      scriptHint,
      error: null,
      previewImg: imgUrl,
    });
    if (useAiOcr) {
      try {
        const aiRes = await callScannerAiApi({
          action: 'ocr',
          imageDataUrl: imgUrl,
          sourceLanguage: scriptHint,
        });
        const extracted = (aiRes.text || '').trim();
        setOcrModal({
          mode,
          loading: false,
          text: extracted || 'No readable text detected on this page.',
          engine: `Gemini AI Multi-Script (${scriptHint})`,
          scriptHint,
          error: null,
          previewImg: imgUrl,
        });
        return;
      } catch (err: unknown) {
        const errMsg = err instanceof Error ? err.message : 'AI OCR failed';
        const localFallback = await extractTextFromImageUrl(imgUrl);
        setOcrModal({
          mode,
          loading: false,
          text: localFallback.text,
          engine: localFallback.engine,
          scriptHint,
          error: errMsg,
          previewImg: imgUrl,
        });
        return;
      }
    }
    const res = await extractTextFromImageUrl(imgUrl);
    setOcrModal({
      mode,
      loading: false,
      text: res.text,
      engine: res.engine,
      scriptHint,
      error: null,
      previewImg: imgUrl,
    });
  };

  // Helper: Instant AI Translation modal
  const runTranslateModal = async (imgUrl: string, targetLanguage = 'Urdu', optionalSourceText = '') => {
    setTranslateModal({
      loading: true,
      targetLanguage,
      translatedText: '',
      error: null,
      previewImg: imgUrl,
    });
    try {
      const aiRes = await callScannerAiApi({
        action: 'translate',
        imageDataUrl: imgUrl,
        targetLanguage,
        text: optionalSourceText || undefined,
      });
      setTranslateModal({
        loading: false,
        targetLanguage,
        translatedText: (aiRes.text || '').trim(),
        error: null,
        previewImg: imgUrl,
      });
    } catch (err: unknown) {
      const errMsg = err instanceof Error ? err.message : 'Translation failed';
      setTranslateModal({
        loading: false,
        targetLanguage,
        translatedText: '',
        error: errMsg,
        previewImg: imgUrl,
      });
    }
  };

  // Helper: AI Summary & Q&A modal
  const runSummaryModal = async (imgUrl: string, question?: string) => {
    setSummaryModal((prev) => ({
      loading: true,
      summaryText: prev?.previewImg === imgUrl ? prev.summaryText : '',
      questionInput: prev?.previewImg === imgUrl ? prev.questionInput : '',
      answerText: prev?.previewImg === imgUrl ? prev.answerText : '',
      error: null,
      previewImg: imgUrl,
    }));
    try {
      const extraImgs = pages.length > 1 ? pages.slice(0, 4).map((p) => p.processedDataUrl) : undefined;
      const aiRes = await callScannerAiApi({
        action: 'summarize',
        imageDataUrl: imgUrl,
        extraImages: extraImgs,
        question: question?.trim() || undefined,
      });
      setSummaryModal((prev) => ({
        loading: false,
        summaryText: question ? prev?.summaryText || '' : (aiRes.text || '').trim(),
        questionInput: '',
        answerText: question ? (aiRes.text || '').trim() : prev?.answerText || '',
        error: null,
        previewImg: imgUrl,
      }));
    } catch (err: unknown) {
      const errMsg = err instanceof Error ? err.message : 'AI summary failed';
      setSummaryModal((prev) => ({
        loading: false,
        summaryText: prev?.summaryText || '',
        questionInput: prev?.questionInput || '',
        answerText: prev?.answerText || '',
        error: errMsg,
        previewImg: imgUrl,
      }));
    }
  };

  // Helper: PowerPoint (.pptx) extraction & modal
  const runPptModal = async (imgUrl: string) => {
    setPptModal({
      loading: true,
      slides: [],
      error: null,
      previewImg: imgUrl,
    });
    try {
      const aiRes = await callScannerAiApi({
        action: 'slides',
        imageDataUrl: imgUrl,
      });
      const slides: SlideOutlineItem[] = (aiRes.slides || []).map((s, idx) => ({
        title: s.title || `Slide ${idx + 1}`,
        bullets: Array.isArray(s.bullets) && s.bullets.length > 0 ? s.bullets : ['Key insight from scanned page'],
        imageDataUrl: idx === 0 ? imgUrl : pages[idx]?.processedDataUrl || imgUrl,
      }));
      setPptModal({
        loading: false,
        slides:
          slides.length > 0
            ? slides
            : [{ title: docTitle, bullets: ['Scanned visual attached on slide'], imageDataUrl: imgUrl }],
        error: null,
        previewImg: imgUrl,
      });
    } catch (err: unknown) {
      const errMsg = err instanceof Error ? err.message : 'Could not extract AI slide outline';
      setPptModal({
        loading: false,
        slides: [{ title: docTitle, bullets: ['Scanned Document Slide (Edit points below before export)'], imageDataUrl: imgUrl }],
        error: errMsg,
        previewImg: imgUrl,
      });
    }
  };

  // Helper: Excel (.xlsx / .csv) table extraction & modal
  const runExcelModal = async (imgUrl: string) => {
    setExcelModal({
      loading: true,
      sheetName: 'Scanned_Table',
      rows: [],
      error: null,
      previewImg: imgUrl,
    });
    try {
      const aiRes = await callScannerAiApi({
        action: 'table',
        imageDataUrl: imgUrl,
      });
      const rows = Array.isArray(aiRes.rows) && aiRes.rows.length > 0
        ? aiRes.rows
        : [['Field', 'Value'], ['Document', docTitle], ['Date', new Date().toLocaleDateString()]];
      setExcelModal({
        loading: false,
        sheetName: aiRes.sheetName || 'Scanned_Table',
        rows,
        error: null,
        previewImg: imgUrl,
      });
    } catch (err: unknown) {
      const errMsg = err instanceof Error ? err.message : 'AI table recognition unavailable';
      const localRes = await extractTextFromImageUrl(imgUrl);
      const parsedRows = localRes.text
        .split('\n')
        .map((l) => l.trim())
        .filter(Boolean)
        .map((l) => l.split(/\s{2,}|\t|\|/).map((c) => c.trim()).filter(Boolean));
      setExcelModal({
        loading: false,
        sheetName: 'Scanned_Table',
        rows:
          parsedRows.length > 0
            ? [['Row', 'Extracted Data'], ...parsedRows.map((cols, idx) => [`#${idx + 1}`, cols.join(' | ')])]
            : [['Document', 'Notes'], [docTitle, 'Edit table cells before downloading .xlsx']],
        error: errMsg,
        previewImg: imgUrl,
      });
    }
  };

  // Tier 2 Helper: QR & Barcode decoding modal
  const runQrScanModal = async (imgUrl: string) => {
    setQrModal({ loading: true, result: null, error: null, previewImg: imgUrl });
    try {
      const hit = await decodeQrFromImageUrl(imgUrl);
      if (hit) {
        setQrModal({ loading: false, result: hit, error: null, previewImg: imgUrl });
      } else {
        setQrModal({
          loading: false,
          result: null,
          error: 'No QR code or barcode detected cleanly. Try closer alignment or brighter lighting.',
          previewImg: imgUrl,
        });
      }
    } catch (err: unknown) {
      setQrModal({
        loading: false,
        result: null,
        error: err instanceof Error ? err.message : 'QR decode failed',
        previewImg: imgUrl,
      });
    }
  };

  // Tier 2 Helper: AI Receipt / Expense Bill parser + local regex fallback
  const parseReceiptFallback = async (imgUrl: string): Promise<ReceiptParseResult> => {
    const localRes = await extractTextFromImageUrl(imgUrl);
    const lines = localRes.text.split('\n').map((l) => l.trim()).filter(Boolean);
    const merchant = lines[0]?.slice(0, 48) || 'Scanned Receipt';
    const dateMatch = localRes.text.match(/\b(\d{4}[-/]\d{1,2}[-/]\d{1,2}|\d{1,2}[-/]\d{1,2}[-/]\d{2,4})\b/);
    const totalMatch = localRes.text.match(/(?:total|net|amount|payable)[^0-9]*([0-9]+(?:[.,][0-9]{1,2})?)/i);
    const taxMatch = localRes.text.match(/(?:tax|vat|gst)[^0-9]*([0-9]+(?:[.,][0-9]{1,2})?)/i);
    const items = lines
      .map((line) => {
        const m = line.match(/^(.+?)\s+([0-9]+(?:\.[0-9]{1,2})?)$/);
        return m ? { name: m[1].trim(), qty: '1', price: m[2] } : null;
      })
      .filter((x): x is { name: string; qty: string; price: string } => x !== null)
      .slice(0, 12);

    return {
      merchant,
      date: dateMatch?.[1] || new Date().toISOString().slice(0, 10),
      currency: 'PKR',
      category: 'Supplies',
      subtotal: totalMatch?.[1] || '0',
      tax: taxMatch?.[1] || '0',
      total: totalMatch?.[1] || '0',
      items: items.length > 0 ? items : [{ name: 'Receipt Item 1', qty: '1', price: '0' }],
    };
  };

  const runReceiptModal = async (imgUrl: string) => {
    setReceiptModal({ loading: true, data: null, error: null, previewImg: imgUrl });
    try {
      const aiRes = await callScannerAiApi({
        action: 'receipt',
        imageDataUrl: imgUrl,
      });
      if (aiRes.receipt) {
        setReceiptModal({ loading: false, data: aiRes.receipt, error: null, previewImg: imgUrl });
        return;
      }
      throw new Error('Empty receipt response');
    } catch (err: unknown) {
      const errMsg = err instanceof Error ? err.message : 'Receipt AI offline';
      const fallback = await parseReceiptFallback(imgUrl);
      setReceiptModal({ loading: false, data: fallback, error: errMsg, previewImg: imgUrl });
    }
  };

  const saveReceiptToLedger = (receipt: ReceiptParseResult) => {
    const next = [receipt, ...receiptLedger].slice(0, 40);
    setReceiptLedger(next);
    try {
      localStorage.setItem(RECEIPT_LEDGER_KEY, JSON.stringify(next));
    } catch {
      // Ignore quota
    }
    showToast(`Saved ${receipt.merchant} (${receipt.currency} ${receipt.total}) to Expense Ledger`);
  };

  const grabViewfinderSnapshot = async (): Promise<string> => {
    const vid = videoRef.current;
    if (cameraActive && vid && vid.videoWidth > 0 && vid.videoHeight > 0) {
      const capCanvas = document.createElement('canvas');
      capCanvas.width = vid.videoWidth;
      capCanvas.height = vid.videoHeight;
      const ctx = capCanvas.getContext('2d');
      if (ctx) {
        ctx.drawImage(vid, 0, 0, capCanvas.width, capCanvas.height);
        return capCanvas.toDataURL('image/jpeg', 0.94);
      }
    }
    return fallbackImageUrl;
  };

  const handleAutoEdgeToggle = async () => {
    const next = !autoEdgeOn;
    setAutoEdgeOn(next);
    if (next) {
      const snap = await grabViewfinderSnapshot();
      const detected = await detectPaperBoundsFromDataUrl(snap);
      setCorners(detected);
      showToast('Auto Edge Detection snapped to document');
    } else {
      setCorners(DEFAULT_CORNERS);
      showToast('Auto Edge Detection Off');
    }
  };

  // Route an acquired image based on active FeatureMode
  const processAcquiredImage = async (rawUrl: string, useCorners: CornerPoints | null) => {
    const croppedOriginal = await renderProcessedCanvas(rawUrl, useCorners, 'ORIGINAL', 0);

    if (featureMode === 'Extract Text') {
      const crisp = await renderProcessedCanvas(croppedOriginal, null, 'BW', 0);
      await runOcrOrWord(crisp, 'OCR', true);
      return;
    }

    if (featureMode === 'To Word') {
      const crisp = await renderProcessedCanvas(croppedOriginal, null, 'MAGIC', 0);
      await runOcrOrWord(crisp, 'WORD', true);
      return;
    }

    if (featureMode === 'To PPT') {
      const crisp = await renderProcessedCanvas(croppedOriginal, null, 'MAGIC', 0);
      setPages([{
        id: `ppt_${Date.now()}`,
        rawDataUrl: croppedOriginal,
        processedDataUrl: crisp,
        filter: 'MAGIC',
        rotation: 0,
        label: 'Slide 1',
      }]);
      setActivePageIndex(0);
      setViewState('STUDIO');
      await runPptModal(crisp);
      return;
    }

    if (featureMode === 'To Excel') {
      const crisp = await renderProcessedCanvas(croppedOriginal, null, 'MAGIC', 0);
      setPages([{
        id: `xls_${Date.now()}`,
        rawDataUrl: croppedOriginal,
        processedDataUrl: crisp,
        filter: 'MAGIC',
        rotation: 0,
        label: 'Table Sheet',
      }]);
      setActivePageIndex(0);
      setViewState('STUDIO');
      await runExcelModal(crisp);
      return;
    }

    if (featureMode === 'Translate') {
      const crisp = await renderProcessedCanvas(croppedOriginal, null, 'MAGIC', 0);
      setPages([{
        id: `tr_${Date.now()}`,
        rawDataUrl: croppedOriginal,
        processedDataUrl: crisp,
        filter: 'MAGIC',
        rotation: 0,
        label: 'Translated Page',
      }]);
      setActivePageIndex(0);
      setViewState('STUDIO');
      await runTranslateModal(crisp, 'Urdu');
      return;
    }

    if (featureMode === 'AI Summary') {
      const crisp = await renderProcessedCanvas(croppedOriginal, null, 'MAGIC', 0);
      setPages([{
        id: `sum_${Date.now()}`,
        rawDataUrl: croppedOriginal,
        processedDataUrl: crisp,
        filter: 'MAGIC',
        rotation: 0,
        label: 'Summary Page',
      }]);
      setActivePageIndex(0);
      setViewState('STUDIO');
      await runSummaryModal(crisp);
      return;
    }

    if (featureMode === 'Test Paper' || featureMode === 'Whiteboard') {
      const preset: FilterPreset = featureMode === 'Test Paper' ? 'TEST_PAPER' : 'WHITEBOARD';
      const cleaned = await renderProcessedCanvas(croppedOriginal, null, preset, 0);
      const page: ScannedPageItem = {
        id: `t1_${Date.now()}`,
        rawDataUrl: croppedOriginal,
        processedDataUrl: cleaned,
        filter: preset,
        rotation: 0,
        label: featureMode === 'Test Paper' ? 'Clean Exam Paper' : 'Clean Whiteboard',
      };
      if (scanMode === 'Batch') {
        const next = [...pages, page];
        setPages(next);
        setActivePageIndex(next.length - 1);
        showToast(`${featureMode} added to batch (${next.length} pages)`);
      } else {
        setPages([page]);
        setActivePageIndex(0);
        setViewState('STUDIO');
        showToast(`${featureMode} enhancement applied!`);
      }
      return;
    }

    if (featureMode === 'Sign') {
      const page: ScannedPageItem = {
        id: `page_${Date.now()}`,
        rawDataUrl: croppedOriginal,
        processedDataUrl: croppedOriginal,
        filter: 'ORIGINAL',
        rotation: 0,
        label: 'Signed Doc',
      };
      setPages([page]);
      setActivePageIndex(0);
      openSignStudio(croppedOriginal, 0);
      return;
    }

    if (featureMode === 'Smart Erase') {
      const page: ScannedPageItem = {
        id: `page_${Date.now()}`,
        rawDataUrl: croppedOriginal,
        processedDataUrl: croppedOriginal,
        filter: 'ORIGINAL',
        rotation: 0,
        label: 'Erased Doc',
      };
      setPages([page]);
      setActivePageIndex(0);
      await openEraseStudio(croppedOriginal, 0);
      return;
    }

    if (featureMode === 'QR / Barcode') {
      await runQrScanModal(croppedOriginal);
      return;
    }

    if (featureMode === 'Receipt') {
      const crisp = await renderProcessedCanvas(croppedOriginal, null, 'MAGIC', 0);
      setPages([{
        id: `rec_${Date.now()}`,
        rawDataUrl: croppedOriginal,
        processedDataUrl: crisp,
        filter: 'MAGIC',
        rotation: 0,
        label: 'Receipt Scan',
      }]);
      setActivePageIndex(0);
      setViewState('STUDIO');
      await runReceiptModal(crisp);
      return;
    }

    if (featureMode === 'A4 Collage') {
      const nextBuf = [...collageBuffer, croppedOriginal].slice(0, 4);
      if (nextBuf.length < 2) {
        setCollageBuffer(nextBuf);
        showToast('Scan 1 added! Capture or import 1–3 more scans for A4 Collage');
      } else if (nextBuf.length >= 4 || scanMode === 'Single') {
        const tpl: IdCollageTemplate = nextBuf.length >= 3 ? 'COLLAGE_4' : 'COLLAGE_2';
        const a4Url = await compositeMultiTemplateA4(nextBuf, tpl, hdEnabled ? 0.94 : 0.85);
        setCollageBuffer([]);
        setPages([{
          id: `col_${Date.now()}`,
          rawDataUrl: a4Url,
          processedDataUrl: a4Url,
          filter: 'ORIGINAL',
          rotation: 0,
          label: tpl === 'COLLAGE_4' ? 'A4 4-in-1 Collage' : 'A4 2-in-1 Collage',
        }]);
        setActivePageIndex(0);
        setViewState('STUDIO');
        showToast(`${tpl === 'COLLAGE_4' ? '4-in-1' : '2-in-1'} A4 Collage sheet built!`);
      } else {
        setCollageBuffer(nextBuf);
        showToast(`Collage ${nextBuf.length}/4 added (tap Collage Finish anytime or scan more)`);
      }
      return;
    }

    if (featureMode === 'ID Cards') {
      if (!idCardFrontUrl) {
        setIdCardFrontUrl(croppedOriginal);
        showToast(
          idTemplate === 'PASSPORT'
            ? 'Bio page saved! Now scan Visa / Stamp spread'
            : 'Front captured! Align Back side and press shutter'
        );
      } else {
        const tpl: IdCollageTemplate = idTemplate;
        const a4Url = await compositeMultiTemplateA4([idCardFrontUrl, croppedOriginal], tpl, hdEnabled ? 0.94 : 0.85);
        setIdCardFrontUrl(null);
        const idPage: ScannedPageItem = {
          id: `id_${Date.now()}`,
          rawDataUrl: a4Url,
          processedDataUrl: a4Url,
          filter: 'ORIGINAL',
          rotation: 0,
          label: `${idTemplate} A4`,
        };
        setPages([idPage]);
        setActivePageIndex(0);
        setViewState('STUDIO');
        showToast(`${idTemplate} verified A4 sheet created!`);
      }
      return;
    }

    if (featureMode === 'Book') {
      const [leftRaw, rightRaw] = await splitBookSpreadImage(croppedOriginal, hdEnabled ? 0.94 : 0.85);
      const leftMagic = await renderProcessedCanvas(leftRaw, null, 'MAGIC', 0);
      const rightMagic = await renderProcessedCanvas(rightRaw, null, 'MAGIC', 0);
      const newBookPages: ScannedPageItem[] = [
        {
          id: `book_l_${Date.now()}`,
          rawDataUrl: leftRaw,
          processedDataUrl: leftMagic,
          filter: 'MAGIC',
          rotation: 0,
          label: 'Left Page',
        },
        {
          id: `book_r_${Date.now()}`,
          rawDataUrl: rightRaw,
          processedDataUrl: rightMagic,
          filter: 'MAGIC',
          rotation: 0,
          label: 'Right Page',
        },
      ];
      if (scanMode === 'Batch') {
        const next = [...pages, ...newBookPages];
        setPages(next);
        setActivePageIndex(next.length - 2);
        showToast(`Book dewarped & split (${next.length} pages total)`);
      } else {
        setPages(newBookPages);
        setActivePageIndex(0);
        setViewState('STUDIO');
        showToast('Book dewarped, spine shadow removed & split!');
      }
      return;
    }

    // Default 'Scan' mode
    if (scanMode === 'Batch') {
      const processed = await renderProcessedCanvas(rawUrl, useCorners, 'MAGIC', 0);
      const newPage: ScannedPageItem = {
        id: `page_${Date.now()}_${Math.random().toString(36).slice(2, 6)}`,
        rawDataUrl: croppedOriginal,
        processedDataUrl: processed,
        filter: 'MAGIC',
        rotation: 0,
        label: `Page ${pages.length + 1}`,
      };
      const nextPages = [...pages, newPage];
      setPages(nextPages);
      setActivePageIndex(nextPages.length - 1);
      showToast(`Captured Page ${nextPages.length} to batch`);
    } else {
      const detected = autoEdgeOn ? await detectPaperBoundsFromDataUrl(rawUrl) : corners;
      setPendingCropRawUrl(rawUrl);
      setCropCorners(detected);
      setCropPageTargetIndex(null);
      setViewState('CROP');
    }
  };

  const captureFromViewfinder = async () => {
    const rawUrl = await grabViewfinderSnapshot();
    await processAcquiredImage(rawUrl, corners);
  };

  const confirmCropAndContinue = async () => {
    if (!pendingCropRawUrl) return;
    const croppedOriginal = await renderProcessedCanvas(pendingCropRawUrl, cropCorners, 'ORIGINAL', 0);
    const activeFilter = cropPageTargetIndex !== null && pages[cropPageTargetIndex]
      ? pages[cropPageTargetIndex].filter
      : 'MAGIC';
    const processed = await renderProcessedCanvas(croppedOriginal, null, activeFilter, 0);

    if (cropPageTargetIndex !== null && pages[cropPageTargetIndex]) {
      setPages((prev) =>
        prev.map((p, idx) =>
          idx === cropPageTargetIndex
            ? { ...p, rawDataUrl: croppedOriginal, processedDataUrl: processed, rotation: 0 }
            : p
        )
      );
      setActivePageIndex(cropPageTargetIndex);
    } else {
      const newPage: ScannedPageItem = {
        id: `page_${Date.now()}`,
        rawDataUrl: croppedOriginal,
        processedDataUrl: processed,
        filter: activeFilter,
        rotation: 0,
        label: `Page ${pages.length + 1}`,
      };
      setPages([newPage]);
      setActivePageIndex(0);
    }
    setPendingCropRawUrl(null);
    setCropPageTargetIndex(null);
    setViewState('STUDIO');
  };

  const finishSingleSideIdCard = async () => {
    if (!idCardFrontUrl) return;
    const a4Url = await compositeMultiTemplateA4([idCardFrontUrl], idTemplate, 0.92);
    setIdCardFrontUrl(null);
    const idPage: ScannedPageItem = {
      id: `id_${Date.now()}`,
      rawDataUrl: a4Url,
      processedDataUrl: a4Url,
      filter: 'ORIGINAL',
      rotation: 0,
      label: `${idTemplate} Single-Side`,
    };
    setPages([idPage]);
    setActivePageIndex(0);
    setViewState('STUDIO');
    showToast(`Single-side ${idTemplate} A4 sheet created!`);
  };

  const finishCollageSheet = async () => {
    if (collageBuffer.length === 0) return;
    const tpl: IdCollageTemplate = collageBuffer.length >= 3 ? 'COLLAGE_4' : 'COLLAGE_2';
    const a4Url = await compositeMultiTemplateA4(collageBuffer, tpl, hdEnabled ? 0.94 : 0.85);
    setCollageBuffer([]);
    setPages([{
      id: `col_${Date.now()}`,
      rawDataUrl: a4Url,
      processedDataUrl: a4Url,
      filter: 'ORIGINAL',
      rotation: 0,
      label: tpl === 'COLLAGE_4' ? 'A4 4-in-1 Collage' : 'A4 2-in-1 Collage',
    }]);
    setActivePageIndex(0);
    setViewState('STUDIO');
    showToast('A4 Collage sheet created!');
  };

  const handleImportImages = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const files = e.target.files;
    e.target.value = '';
    if (!files || files.length === 0) return;

    const rawUrls: { name: string; url: string }[] = [];
    for (let i = 0; i < files.length; i++) {
      const file = files[i];
      if (!file.type.startsWith('image/')) continue;
      const dataUrl = await new Promise<string>((resolve) => {
        const r = new FileReader();
        r.onload = () => resolve(typeof r.result === 'string' ? r.result : '');
        r.readAsDataURL(file);
      });
      if (dataUrl) rawUrls.push({ name: file.name.replace(/\.[^.]+$/, ''), url: dataUrl });
    }
    if (rawUrls.length === 0) return;

    setFallbackImageUrl(rawUrls[0].url);

    // Special mode routing when importing images directly
    if (featureMode === 'A4 Collage' && rawUrls.length >= 2) {
      const tpl: IdCollageTemplate = rawUrls.length >= 3 ? 'COLLAGE_4' : 'COLLAGE_2';
      const a4Url = await compositeMultiTemplateA4(rawUrls.slice(0, 4).map((r) => r.url), tpl, 0.92);
      setCollageBuffer([]);
      setPages([{
        id: `col_${Date.now()}`,
        rawDataUrl: a4Url,
        processedDataUrl: a4Url,
        filter: 'ORIGINAL',
        rotation: 0,
        label: tpl === 'COLLAGE_4' ? 'A4 4-in-1 Collage' : 'A4 2-in-1 Collage',
      }]);
      setActivePageIndex(0);
      setViewState('STUDIO');
      showToast('A4 Collage sheet created from imported images!');
      return;
    }

    if (featureMode === 'ID Cards' && rawUrls.length === 2) {
      const a4Url = await compositeMultiTemplateA4([rawUrls[0].url, rawUrls[1].url], idTemplate, 0.92);
      setIdCardFrontUrl(null);
      setPages([{
        id: `id_${Date.now()}`,
        rawDataUrl: a4Url,
        processedDataUrl: a4Url,
        filter: 'ORIGINAL',
        rotation: 0,
        label: `${idTemplate} A4`,
      }]);
      setActivePageIndex(0);
      setViewState('STUDIO');
      showToast(`${idTemplate} verified A4 sheet created!`);
      return;
    }

    if (rawUrls.length === 1 && featureMode !== 'Scan') {
      await processAcquiredImage(rawUrls[0].url, null);
      return;
    }

    const imported: ScannedPageItem[] = [];
    for (let i = 0; i < rawUrls.length; i++) {
      const processed = await renderProcessedCanvas(rawUrls[i].url, null, 'MAGIC', 0);
      imported.push({
        id: `imp_${Date.now()}_${i}`,
        rawDataUrl: rawUrls[i].url,
        processedDataUrl: processed,
        filter: 'MAGIC',
        rotation: 0,
        label: rawUrls[i].name,
      });
    }

    const nextPages = scanMode === 'Batch' ? [...pages, ...imported] : imported;
    setPages(nextPages);
    setActivePageIndex(0);
    setViewState(nextPages.length > 1 ? 'REORDER' : 'STUDIO');
    showToast(`Imported ${imported.length} image(s)`);
  };

  const handleImportFiles = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const files = e.target.files;
    e.target.value = '';
    if (!files || files.length === 0) return;

    const loadedPages: ScannedPageItem[] = [];
    for (let i = 0; i < files.length; i++) {
      const file = files[i];
      if (file.type.startsWith('image/')) {
        const dataUrl = await new Promise<string>((resolve) => {
          const r = new FileReader();
          r.onload = () => resolve(typeof r.result === 'string' ? r.result : '');
          r.readAsDataURL(file);
        });
        if (dataUrl) {
          loadedPages.push({
            id: `file_${Date.now()}_${i}`,
            rawDataUrl: dataUrl,
            processedDataUrl: dataUrl,
            filter: 'ORIGINAL',
            rotation: 0,
            label: file.name,
          });
        }
      } else if (file.type === 'application/pdf' || file.name.toLowerCase().endsWith('.pdf')) {
        try {
          const pdfjsLib = await import('pdfjs-dist');
          pdfjsLib.GlobalWorkerOptions.workerSrc = new URL(
            'pdfjs-dist/build/pdf.worker.min.mjs',
            import.meta.url
          ).toString();
          const buf = await file.arrayBuffer();
          const pdf = await pdfjsLib.getDocument({ data: buf }).promise;
          const total = Math.min(pdf.numPages, 25);
          for (let p = 1; p <= total; p++) {
            const page = await pdf.getPage(p);
            const vp = page.getViewport({ scale: 1.5 });
            const canvas = document.createElement('canvas');
            canvas.width = vp.width;
            canvas.height = vp.height;
            const ctx = canvas.getContext('2d');
            if (ctx) {
              await page.render({ canvasContext: ctx, viewport: vp, canvas }).promise;
              const pngUrl = canvas.toDataURL('image/jpeg', 0.9);
              loadedPages.push({
                id: `pdf_${Date.now()}_${p}`,
                rawDataUrl: pngUrl,
                processedDataUrl: pngUrl,
                filter: 'ORIGINAL',
                rotation: 0,
                label: `${file.name} p.${p}`,
              });
            }
          }
        } catch {
          showToast('Could not render PDF pages');
        }
      }
    }

    if (loadedPages.length > 0) {
      if (loadedPages.length === 1 && featureMode !== 'Scan') {
        await processAcquiredImage(loadedPages[0].rawDataUrl, null);
        return;
      }
      const nextPages = scanMode === 'Batch' ? [...pages, ...loadedPages] : loadedPages;
      setPages(nextPages);
      setActivePageIndex(0);
      setViewState(nextPages.length > 1 ? 'REORDER' : 'STUDIO');
      showToast(`Loaded ${loadedPages.length} page(s)`);
    }
  };

  const handleCornerPointerMove = (e: React.PointerEvent<HTMLDivElement>) => {
    if (!draggingCorner || !viewfinderRef.current) return;
    const rect = viewfinderRef.current.getBoundingClientRect();
    const nx = Math.max(0.01, Math.min(0.99, (e.clientX - rect.left) / rect.width));
    const ny = Math.max(0.01, Math.min(0.99, (e.clientY - rect.top) / rect.height));
    setCorners((prev) => ({
      ...prev,
      [draggingCorner]: { x: nx, y: ny },
    }));
  };

  const handleCropPointerMove = (e: React.PointerEvent<HTMLDivElement>) => {
    if (!cropDragHandle || !cropStageRef.current) return;
    const rect = cropStageRef.current.getBoundingClientRect();
    const nx = Math.max(0.0, Math.min(1.0, (e.clientX - rect.left) / rect.width));
    const ny = Math.max(0.0, Math.min(1.0, (e.clientY - rect.top) / rect.height));
    setCropCorners((prev) => ({
      ...prev,
      [cropDragHandle]: { x: nx, y: ny },
    }));
  };

  const updatePageTransformAt = async (idx: number, newFilter: FilterPreset, newRot: number) => {
    const target = pages[idx];
    if (!target) return;
    const processed = await renderProcessedCanvas(target.rawDataUrl, null, newFilter, newRot);
    setPages((prev) =>
      prev.map((p, i) =>
        i === idx ? { ...p, filter: newFilter, rotation: newRot, processedDataUrl: processed } : p
      )
    );
  };

  const exportPagesPdf = async (listToExport: ScannedPageItem[] = pages, customName: string = docTitle) => {
    if (listToExport.length === 0 || isPdfExporting) return;
    setIsPdfExporting(true);
    try {
      const ocrTexts: string[] = [];
      if (searchableOcrEnabled) {
        for (const p of listToExport) {
          if (p.ocrText && p.ocrText.trim()) {
            ocrTexts.push(p.ocrText);
          } else {
            // Fast on-device/AI OCR check so PDF has real selectable text layer
            let recognized = '';
            try {
              const aiOcr = await callScannerAiApi({ action: 'ocr', imageDataUrl: p.processedDataUrl });
              recognized = (aiOcr.text || '').trim();
            } catch {
              const localOcr = await extractTextFromImageUrl(p.processedDataUrl);
              recognized = localOcr.engine === 'On-Device TextDetector OCR' ? localOcr.text : '';
            }
            ocrTexts.push(recognized);
          }
        }
      }

      const blob = await exportSearchableEncryptedPdfBlob(
        customName,
        listToExport.map((p) => p.processedDataUrl),
        {
          qualityPreset: pdfQualityPreset,
          password: pdfPassword.trim() || undefined,
          watermark,
          ocrTexts: searchableOcrEnabled ? ocrTexts : undefined,
        }
      );

      const cleanTitle = customName.replace(/[^a-zA-Z0-9._-]+/g, '_');
      downloadBlob(blob, `${cleanTitle}.pdf`);

      const entry: SavedDocEntry = {
        id: `doc_${Date.now()}`,
        title: customName,
        date: new Date().toISOString().slice(0, 10),
        pageCount: listToExport.length,
        thumbnail: listToExport[0].processedDataUrl,
        pages: listToExport.map((p) => p.processedDataUrl),
      };
      const updated = [entry, ...savedDocs].slice(0, 20);
      setSavedDocs(updated);
      try {
        const storable = updated.map((d) => ({
          ...d,
          pages: d.pages?.slice(0, 3),
        }));
        localStorage.setItem(LIBRARY_STORAGE_KEY, JSON.stringify(storable));
      } catch {
        try {
          const compact = updated.map(({ pages: _p, ...rest }) => rest);
          localStorage.setItem(LIBRARY_STORAGE_KEY, JSON.stringify(compact));
        } catch {
          // Ignore storage limits
        }
      }
      const kbSize = Math.max(1, Math.round(blob.size / 1024));
      showToast(
        `Saved ${cleanTitle}.pdf (${kbSize} KB${pdfPassword.trim() ? ' · Locked' : ''})`
      );
    } catch (err: unknown) {
      showToast(err instanceof Error ? err.message : 'PDF export failed');
    } finally {
      setIsPdfExporting(false);
    }
  };

  const downloadActiveJpg = async () => {
    const active = pages[activePageIndex];
    if (!active) return;
    let url = active.processedDataUrl;
    if (watermark.enabled || watermark.showPageNumber) {
      url = await applySecurityWatermarkAndPageNum(url, watermark, activePageIndex, pages.length, 0.92);
    }
    const a = document.createElement('a');
    a.href = url;
    a.download = `${docTitle.replace(/[^a-zA-Z0-9._-]+/g, '_')}_p${activePageIndex + 1}.jpg`;
    document.body.appendChild(a);
    a.click();
    document.body.removeChild(a);
    showToast('Downloaded enhanced JPG');
  };

  const downloadLongStitchedJpg = async () => {
    if (pages.length === 0) return;
    const urls: string[] = [];
    for (let i = 0; i < pages.length; i++) {
      let u = pages[i].processedDataUrl;
      if (watermark.enabled || watermark.showPageNumber) {
        u = await applySecurityWatermarkAndPageNum(u, watermark, i, pages.length, 0.9);
      }
      urls.push(u);
    }
    const longUrl = await stitchLongImage(urls, 0.88);
    const a = document.createElement('a');
    a.href = longUrl;
    a.download = `${docTitle.replace(/[^a-zA-Z0-9._-]+/g, '_')}_LongImage.jpg`;
    document.body.appendChild(a);
    a.click();
    document.body.removeChild(a);
    showToast(`Exported continuous Long Image (${pages.length} pages stitched)!`);
  };

  const createA4CollageFromCurrentPages = async (template: 'COLLAGE_2' | 'COLLAGE_4') => {
    const slice = pages.slice(0, template === 'COLLAGE_4' ? 4 : 2).map((p) => p.processedDataUrl);
    if (slice.length === 0) return;
    const collageUrl = await compositeMultiTemplateA4(slice, template, 0.92);
    const collagePage: ScannedPageItem = {
      id: `col_${Date.now()}`,
      rawDataUrl: collageUrl,
      processedDataUrl: collageUrl,
      filter: 'ORIGINAL',
      rotation: 0,
      label: template === 'COLLAGE_4' ? 'A4 4-in-1 Collage' : 'A4 2-in-1 Collage',
    };
    setPages([collagePage]);
    setActivePageIndex(0);
    setViewState('STUDIO');
    showToast(`Built A4 ${template === 'COLLAGE_4' ? '4-in-1' : '2-in-1'} Collage sheet`);
  };

  const downloadWordDocFile = (textContent: string, embeddedImgUrl: string) => {
    const safeTitle = docTitle.replace(/[<>&"]/g, '');
    const paragraphsHtml = textContent
      .split('\n')
      .map((line) => `<p style="margin:0 0 8px 0;font-family:Calibri,Arial,sans-serif;font-size:11.5pt;line-height:1.45;">${line.replace(/</g, '&lt;').replace(/>/g, '&gt;') || '&nbsp;'}</p>`)
      .join('');

    const htmlDoc = `<!DOCTYPE html>
<html xmlns:o="urn:schemas-microsoft-com:office:office" xmlns:w="urn:schemas-microsoft-com:office:word" xmlns="http://www.w3.org/TR/REC-html40">
<head><meta charset="utf-8"><title>${safeTitle}</title></head>
<body style="font-family:Calibri,Arial,sans-serif;padding:24px;color:#111827;">
  <h2 style="margin:0 0 4px 0;color:#0F172A;">${safeTitle}</h2>
  <p style="margin:0 0 16px 0;font-size:9.5pt;color:#64748B;">Generated by Hikmahscanner · ${new Date().toLocaleDateString()}</p>
  <hr style="border:none;border-top:1px solid #CBD5E1;margin-bottom:16px;" />
  ${paragraphsHtml}
  <div style="margin-top:24px;page-break-before:always;">
    <p style="font-size:9pt;color:#64748B;margin-bottom:6px;">Attached Scanned Page Reference:</p>
    <img src="${embeddedImgUrl}" style="max-width:620px;height:auto;border:1px solid #E2E8F0;" />
  </div>
</body>
</html>`;

    const blob = new Blob(['\ufeff', htmlDoc], { type: 'application/msword' });
    const cleanFile = `${docTitle.replace(/[^a-zA-Z0-9._-]+/g, '_')}.doc`;
    downloadBlob(blob, cleanFile);
    showToast(`Exported ${cleanFile}`);
  };

  // Redraw signature drawing pad whenever strokes change
  useEffect(() => {
    if (viewState !== 'SIGN' || !signPadRef.current) return;
    const canvas = signPadRef.current;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;
    ctx.clearRect(0, 0, canvas.width, canvas.height);
    ctx.strokeStyle = signPenColor;
    ctx.lineWidth = 3.5;
    ctx.lineCap = 'round';
    ctx.lineJoin = 'round';
    const drawList = [...signStrokes, signCurrentStroke];
    drawList.forEach((stroke) => {
      if (stroke.length < 2) return;
      ctx.beginPath();
      ctx.moveTo(stroke[0].x * canvas.width, stroke[0].y * canvas.height);
      for (let i = 1; i < stroke.length; i++) {
        ctx.lineTo(stroke[i].x * canvas.width, stroke[i].y * canvas.height);
      }
      ctx.stroke();
    });
  }, [viewState, signStrokes, signCurrentStroke, signPenColor, signPreset]);

  // Redraw Smart Erase / Blackout / Blur preview canvas whenever strokes change
  useEffect(() => {
    if (viewState !== 'ERASE' || !eraseCanvasRef.current) return;
    const canvas = eraseCanvasRef.current;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;
    ctx.clearRect(0, 0, canvas.width, canvas.height);
    const all = [...eraseStrokes, eraseCurrentStroke];
    all.forEach((stroke) => {
      stroke.forEach((pt) => {
        if (pt.mode === 'Blur Mask') {
          ctx.fillStyle = 'rgba(148, 163, 184, 0.72)';
        } else {
          ctx.fillStyle = pt.color;
        }
        ctx.beginPath();
        ctx.arc(pt.x * canvas.width, pt.y * canvas.height, pt.r * canvas.width, 0, Math.PI * 2);
        ctx.fill();
      });
    });
  }, [viewState, eraseStrokes, eraseCurrentStroke]);

  const applySignatureToDocument = async () => {
    if (!signSourceUrl) return;
    const img = await loadImage(signSourceUrl);
    const w = img.naturalWidth || img.width || 1200;
    const h = img.naturalHeight || img.height || 1600;
    const canvas = document.createElement('canvas');
    canvas.width = w;
    canvas.height = h;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;

    ctx.drawImage(img, 0, 0, w, h);

    const placeX = signPos.x * w;
    const placeY = signPos.y * h;
    ctx.strokeStyle = signPenColor;
    ctx.fillStyle = signPenColor;
    ctx.lineCap = 'round';
    ctx.lineJoin = 'round';

    if (signPreset !== 'My Drawing') {
      const fontSize = Math.max(22, Math.round(w * 0.036 * signScale));
      ctx.font = `italic bold ${fontSize}px Georgia, serif`;
      ctx.textAlign = 'center';
      ctx.fillText(signPreset, placeX, placeY);
    } else if (signStrokes.length > 0) {
      const drawW = w * 0.28 * signScale;
      const drawH = drawW * 0.36;
      const ox = placeX - drawW / 2;
      const oy = placeY - drawH / 2;
      ctx.lineWidth = Math.max(3, w * 0.005 * signScale);
      signStrokes.forEach((stroke) => {
        if (stroke.length < 2) return;
        ctx.beginPath();
        ctx.moveTo(ox + stroke[0].x * drawW, oy + stroke[0].y * drawH);
        for (let i = 1; i < stroke.length; i++) {
          ctx.lineTo(ox + stroke[i].x * drawW, oy + stroke[i].y * drawH);
        }
        ctx.stroke();
      });
    }

    if (signIncludeDate) {
      const dateStr = new Date().toISOString().slice(0, 10);
      ctx.textAlign = 'center';
      ctx.fillStyle = '#334155';
      ctx.font = `${Math.max(15, Math.round(w * 0.019 * signScale))}px monospace`;
      ctx.fillText(`Date: ${dateStr}`, placeX, placeY + Math.round(w * 0.042 * signScale));
    }

    const signedUrl = canvas.toDataURL('image/jpeg', 0.94);
    setPages((prev) =>
      prev.map((p, idx) =>
        idx === signTargetPageIdx
          ? { ...p, rawDataUrl: signedUrl, processedDataUrl: signedUrl, filter: 'ORIGINAL' }
          : p
      )
    );
    setActivePageIndex(signTargetPageIdx);
    setViewState('STUDIO');
    showToast('Signature applied to document!');
  };

  const applySmartEraseToDocument = async () => {
    if (!eraseSourceUrl) return;
    const img = await loadImage(eraseSourceUrl);
    const w = img.naturalWidth || img.width || 1200;
    const h = img.naturalHeight || img.height || 1600;
    const canvas = document.createElement('canvas');
    canvas.width = w;
    canvas.height = h;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;

    ctx.drawImage(img, 0, 0, w, h);
    const origData = ctx.getImageData(0, 0, w, h);

    // Build pixelated source buffer for Privacy Blur Mask mode
    const blockPx = Math.max(12, Math.round(w * 0.016));
    const pixelCanvas = document.createElement('canvas');
    pixelCanvas.width = w;
    pixelCanvas.height = h;
    const pCtx = pixelCanvas.getContext('2d');
    if (pCtx) {
      const tinyW = Math.max(8, Math.floor(w / blockPx));
      const tinyH = Math.max(8, Math.floor(h / blockPx));
      const tiny = document.createElement('canvas');
      tiny.width = tinyW;
      tiny.height = tinyH;
      const tCtx = tiny.getContext('2d');
      if (tCtx) {
        tCtx.drawImage(img, 0, 0, tinyW, tinyH);
        pCtx.imageSmoothingEnabled = false;
        pCtx.drawImage(tiny, 0, 0, w, h);
      }
    }

    eraseStrokes.forEach((stroke) => {
      stroke.forEach((pt) => {
        const cx = pt.x * w;
        const cy = pt.y * h;
        const rad = pt.r * w;
        if (pt.mode === 'Blur Mask') {
          ctx.save();
          ctx.beginPath();
          ctx.arc(cx, cy, rad, 0, Math.PI * 2);
          ctx.clip();
          ctx.drawImage(pixelCanvas, 0, 0);
          ctx.restore();
        } else {
          ctx.fillStyle = pt.color;
          ctx.beginPath();
          ctx.arc(cx, cy, rad, 0, Math.PI * 2);
          ctx.fill();
        }
      });
    });

    void origData;
    const cleanedUrl = canvas.toDataURL('image/jpeg', 0.94);
    setPages((prev) =>
      prev.map((p, idx) =>
        idx === eraseTargetPageIdx
          ? { ...p, rawDataUrl: cleanedUrl, processedDataUrl: cleanedUrl, filter: 'ORIGINAL' }
          : p
      )
    );
    setActivePageIndex(eraseTargetPageIdx);
    setViewState('STUDIO');
    showToast('Erase & Redaction applied cleanly!');
  };

  // Hidden File Inputs
  const hiddenInputs = (
    <>
      <input
        ref={imageInputRef}
        type="file"
        accept="image/*"
        multiple
        onChange={handleImportImages}
        className="hidden"
      />
      <input
        ref={fileInputRef}
        type="file"
        accept="application/pdf,image/*"
        multiple
        onChange={handleImportFiles}
        className="hidden"
      />
      <input
        ref={mergePdfInputRef}
        type="file"
        accept="application/pdf"
        multiple
        onChange={async (e) => {
          const files = e.target.files;
          e.target.value = '';
          if (!files || files.length === 0) return;
          const { PDFDocument } = await import('pdf-lib');
          const loaded: Array<{ name: string; buffer: ArrayBuffer; pageCount: number }> = [];
          for (let i = 0; i < files.length; i++) {
            try {
              const buf = await files[i].arrayBuffer();
              const doc = await PDFDocument.load(buf, { ignoreEncryption: true });
              loaded.push({ name: files[i].name, buffer: buf, pageCount: doc.getPageCount() });
            } catch {
              // skip unreadable
            }
          }
          setPdfToolboxModal((prev) =>
            prev
              ? { ...prev, mergeFiles: [...prev.mergeFiles, ...loaded], error: null }
              : { tab: 'merge', busy: false, mergeFiles: loaded, splitFile: null, splitRange: '1-2', error: null }
          );
        }}
        className="hidden"
      />
      <input
        ref={splitPdfInputRef}
        type="file"
        accept="application/pdf"
        onChange={async (e) => {
          const file = e.target.files?.[0];
          e.target.value = '';
          if (!file) return;
          try {
            const { PDFDocument } = await import('pdf-lib');
            const buf = await file.arrayBuffer();
            const doc = await PDFDocument.load(buf, { ignoreEncryption: true });
            const total = doc.getPageCount();
            setPdfToolboxModal((prev) =>
              prev
                ? { ...prev, splitFile: { name: file.name, buffer: buf, pageCount: total }, splitRange: total > 1 ? `1-${Math.min(2, total)}` : '1', error: null }
                : { tab: 'split', busy: false, mergeFiles: [], splitFile: { name: file.name, buffer: buf, pageCount: total }, splitRange: '1', error: null }
            );
          } catch {
            showToast('Could not inspect selected PDF');
          }
        }}
        className="hidden"
      />
    </>
  );

  // ===========================================================================
  // TIER 1 MODALS: OCR/WORD (Multi-Script), TRANSLATE, AI SUMMARY/Q&A, PPT, EXCEL
  // ===========================================================================
  const ocrWordModalElement = (
    <>
      {ocrModal && (
        <div
          className="fixed inset-0 z-50 bg-black/80 backdrop-blur-xs flex items-center justify-center p-4"
          onClick={() => setOcrModal(null)}
        >
          <div
            className="w-full max-w-lg bg-neutral-900 border border-neutral-800 rounded-2xl p-4 space-y-3 text-white shadow-2xl"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="flex items-center justify-between">
              <div className="flex items-center gap-2.5">
                <div className="w-9 h-9 rounded-xl bg-[#00CFA3]/15 text-[#00CFA3] flex items-center justify-center">
                  {ocrModal.mode === 'WORD' ? <FileType2 className="w-5 h-5" /> : <ScanText className="w-5 h-5" />}
                </div>
                <div>
                  <h3 className="text-sm font-semibold">
                    {ocrModal.mode === 'WORD' ? 'Export to Word (.doc)' : 'Multi-Script OCR Extract'}
                  </h3>
                  <p className="text-[11px] text-neutral-400">
                    {ocrModal.loading ? 'Scanning page text...' : ocrModal.engine}
                  </p>
                </div>
              </div>
              <button
                type="button"
                onClick={() => setOcrModal(null)}
                className="p-1.5 rounded-full hover:bg-neutral-800 text-neutral-400"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            <div className="flex items-center gap-2 flex-wrap">
              <select
                value={ocrModal.scriptHint}
                onChange={(e) => {
                  const script = e.target.value;
                  runOcrOrWord(ocrModal.previewImg, ocrModal.mode, true, script);
                }}
                className="flex-1 rounded-lg bg-neutral-950 border border-neutral-800 px-2.5 py-1.5 text-xs text-neutral-200 focus:outline-none focus:border-[#00CFA3]"
              >
                <option value="Auto-Detect (English, Urdu, Arabic, Hindi, CJK)">Script: Auto-Detect All</option>
                <option value="Urdu & Nastaliq Script (RTL)">Script: Urdu (اردو)</option>
                <option value="Arabic Script (RTL)">Script: Arabic (العربية)</option>
                <option value="Hindi & Devanagari Script">Script: Hindi (हिन्दी)</option>
                <option value="Chinese / Japanese / Korean">Script: CJK (中文/日本語/한국어)</option>
                <option value="English & Latin Script">Script: English / Latin</option>
              </select>
              <button
                type="button"
                disabled={ocrModal.loading}
                onClick={() => {
                  const txt = ocrModal.text;
                  const img = ocrModal.previewImg;
                  setOcrModal(null);
                  runTranslateModal(img, 'Urdu', txt);
                }}
                className="px-3 py-1.5 rounded-lg bg-sky-500/20 border border-sky-500/40 text-sky-300 text-xs font-medium flex items-center gap-1"
              >
                <Languages className="w-3.5 h-3.5" /> Translate
              </button>
            </div>

            {ocrModal.error && (
              <div className="rounded-lg bg-amber-950/70 border border-amber-700/60 px-3 py-2 text-[11px] text-amber-200">
                AI OCR note: {ocrModal.error}
              </div>
            )}

            {ocrModal.loading ? (
              <div className="py-10 text-center text-xs text-neutral-400">
                Running Multi-Script OCR across English, Urdu, Arabic, Hindi & CJK...
              </div>
            ) : (
              <>
                <textarea
                  dir="auto"
                  value={ocrModal.text}
                  onChange={(e) => setOcrModal({ ...ocrModal, text: e.target.value })}
                  rows={8}
                  className="w-full rounded-xl bg-neutral-950 border border-neutral-800 p-3 text-xs text-neutral-100 focus:outline-none focus:border-[#00CFA3] leading-relaxed"
                />
                <div className="flex flex-wrap items-center justify-end gap-2 pt-1">
                  <button
                    type="button"
                    onClick={async () => {
                      try {
                        await navigator.clipboard.writeText(ocrModal.text);
                        showToast('Text copied to clipboard');
                      } catch {
                        showToast('Copy selected text from the box above');
                      }
                    }}
                    className="px-3 py-2 rounded-lg bg-neutral-800 hover:bg-neutral-700 text-xs font-medium flex items-center gap-1.5"
                  >
                    <Copy className="w-3.5 h-3.5" /> Copy Text
                  </button>
                  <button
                    type="button"
                    onClick={() => {
                      const blob = new Blob([ocrModal.text], { type: 'text/plain;charset=utf-8' });
                      downloadBlob(blob, `${docTitle.replace(/[^a-zA-Z0-9._-]+/g, '_')}.txt`);
                      showToast('Downloaded .txt file');
                    }}
                    className="px-3 py-2 rounded-lg bg-neutral-800 hover:bg-neutral-700 text-xs font-medium flex items-center gap-1.5"
                  >
                    <Download className="w-3.5 h-3.5" /> Save .txt
                  </button>
                  <button
                    type="button"
                    onClick={() => downloadWordDocFile(ocrModal.text, ocrModal.previewImg)}
                    className="px-3.5 py-2 rounded-lg bg-[#00CFA3] text-black text-xs font-semibold flex items-center gap-1.5"
                  >
                    <FileType2 className="w-3.5 h-3.5" /> Download Word (.doc)
                  </button>
                </div>
              </>
            )}
          </div>
        </div>
      )}

      {/* AI Instant Translation Modal */}
      {translateModal && (
        <div
          className="fixed inset-0 z-50 bg-black/80 backdrop-blur-xs flex items-center justify-center p-4"
          onClick={() => setTranslateModal(null)}
        >
          <div
            className="w-full max-w-lg bg-neutral-900 border border-neutral-800 rounded-2xl p-4 space-y-3 text-white shadow-2xl"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="flex items-center justify-between">
              <div className="flex items-center gap-2.5">
                <div className="w-9 h-9 rounded-xl bg-sky-500/15 text-sky-400 flex items-center justify-center">
                  <Languages className="w-5 h-5" />
                </div>
                <div>
                  <h3 className="text-sm font-semibold">AI Instant Scan Translator</h3>
                  <p className="text-[11px] text-neutral-400">Translate scanned document into any language</p>
                </div>
              </div>
              <button
                type="button"
                onClick={() => setTranslateModal(null)}
                className="p-1.5 rounded-full hover:bg-neutral-800 text-neutral-400"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            <div className="flex items-center gap-2">
              <span className="text-xs text-neutral-400">Translate to:</span>
              <select
                value={translateModal.targetLanguage}
                onChange={(e) => runTranslateModal(translateModal.previewImg, e.target.value)}
                className="flex-1 rounded-lg bg-neutral-950 border border-neutral-800 px-2.5 py-1.5 text-xs text-white focus:outline-none focus:border-[#00CFA3]"
              >
                {['Urdu', 'English', 'Arabic', 'Pashto', 'Hindi', 'Chinese', 'Spanish', 'French', 'German', 'Turkish'].map((lang) => (
                  <option key={lang} value={lang}>{lang}</option>
                ))}
              </select>
              <button
                type="button"
                disabled={translateModal.loading}
                onClick={() => runTranslateModal(translateModal.previewImg, translateModal.targetLanguage)}
                className="px-3 py-1.5 rounded-lg bg-[#00CFA3] text-black text-xs font-semibold"
              >
                Translate
              </button>
            </div>

            {translateModal.error && (
              <div className="rounded-lg bg-rose-950/70 border border-rose-700/60 px-3 py-2 text-xs text-rose-200">
                {translateModal.error}
              </div>
            )}

            {translateModal.loading ? (
              <div className="py-10 text-center text-xs text-neutral-400">
                Translating document into {translateModal.targetLanguage}...
              </div>
            ) : (
              <>
                <textarea
                  dir="auto"
                  value={translateModal.translatedText}
                  onChange={(e) => setTranslateModal({ ...translateModal, translatedText: e.target.value })}
                  rows={8}
                  placeholder="Translated text will appear here..."
                  className="w-full rounded-xl bg-neutral-950 border border-neutral-800 p-3 text-xs text-neutral-100 focus:outline-none focus:border-[#00CFA3] leading-relaxed"
                />
                <div className="flex justify-end gap-2">
                  <button
                    type="button"
                    disabled={!translateModal.translatedText}
                    onClick={async () => {
                      await navigator.clipboard.writeText(translateModal.translatedText);
                      showToast('Translation copied');
                    }}
                    className="px-3 py-2 rounded-lg bg-neutral-800 hover:bg-neutral-700 disabled:opacity-40 text-xs font-medium flex items-center gap-1.5"
                  >
                    <Copy className="w-3.5 h-3.5" /> Copy
                  </button>
                  <button
                    type="button"
                    disabled={!translateModal.translatedText}
                    onClick={() => downloadWordDocFile(translateModal.translatedText, translateModal.previewImg)}
                    className="px-3.5 py-2 rounded-lg bg-[#00CFA3] text-black disabled:opacity-40 text-xs font-semibold flex items-center gap-1.5"
                  >
                    <FileType2 className="w-3.5 h-3.5" /> Save to Word
                  </button>
                </div>
              </>
            )}
          </div>
        </div>
      )}

      {/* AI Summary & Ask Document Q&A Modal */}
      {summaryModal && (
        <div
          className="fixed inset-0 z-50 bg-black/80 backdrop-blur-xs flex items-center justify-center p-4"
          onClick={() => setSummaryModal(null)}
        >
          <div
            className="w-full max-w-lg bg-neutral-900 border border-neutral-800 rounded-2xl p-4 space-y-3 text-white shadow-2xl"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="flex items-center justify-between">
              <div className="flex items-center gap-2.5">
                <div className="w-9 h-9 rounded-xl bg-emerald-500/15 text-[#00CFA3] flex items-center justify-center">
                  <MessageSquare className="w-5 h-5" />
                </div>
                <div>
                  <h3 className="text-sm font-semibold">AI Document Summary & Q&A</h3>
                  <p className="text-[11px] text-neutral-400">Executive summary, key dates & ask questions</p>
                </div>
              </div>
              <button
                type="button"
                onClick={() => setSummaryModal(null)}
                className="p-1.5 rounded-full hover:bg-neutral-800 text-neutral-400"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            {summaryModal.error && (
              <div className="rounded-lg bg-rose-950/70 border border-rose-700/60 px-3 py-2 text-xs text-rose-200">
                {summaryModal.error}
              </div>
            )}

            <div className="max-h-56 overflow-y-auto rounded-xl bg-neutral-950 border border-neutral-800 p-3 text-xs text-neutral-100 whitespace-pre-wrap leading-relaxed" dir="auto">
              {summaryModal.loading
                ? 'Analyzing document with Gemini AI...'
                : summaryModal.answerText || summaryModal.summaryText || 'Generating summary...'}
            </div>

            <form
              onSubmit={(e) => {
                e.preventDefault();
                if (!summaryModal.questionInput.trim() || summaryModal.loading) return;
                runSummaryModal(summaryModal.previewImg, summaryModal.questionInput);
              }}
              className="flex items-center gap-2"
            >
              <input
                type="text"
                value={summaryModal.questionInput}
                onChange={(e) => setSummaryModal({ ...summaryModal, questionInput: e.target.value })}
                placeholder="Ask about deadlines, totals, clauses, or translate..."
                className="flex-1 rounded-xl bg-neutral-950 border border-neutral-800 px-3 py-2 text-xs text-white focus:outline-none focus:border-[#00CFA3]"
              />
              <button
                type="submit"
                disabled={summaryModal.loading || !summaryModal.questionInput.trim()}
                className="px-3.5 py-2 rounded-xl bg-[#00CFA3] text-black disabled:opacity-40 text-xs font-semibold flex items-center gap-1"
              >
                <Send className="w-3.5 h-3.5" /> Ask
              </button>
            </form>

            <div className="flex justify-between items-center">
              <button
                type="button"
                disabled={summaryModal.loading}
                onClick={() => runSummaryModal(summaryModal.previewImg)}
                className="text-xs text-[#00CFA3] hover:underline"
              >
                Regenerate Full Summary
              </button>
              <button
                type="button"
                disabled={!(summaryModal.answerText || summaryModal.summaryText)}
                onClick={async () => {
                  await navigator.clipboard.writeText(summaryModal.answerText || summaryModal.summaryText);
                  showToast('Copied AI insights');
                }}
                className="px-3 py-1.5 rounded-lg bg-neutral-800 hover:bg-neutral-700 disabled:opacity-40 text-xs flex items-center gap-1"
              >
                <Copy className="w-3.5 h-3.5" /> Copy
              </button>
            </div>
          </div>
        </div>
      )}

      {/* To PowerPoint (.pptx) Modal */}
      {pptModal && (
        <div
          className="fixed inset-0 z-50 bg-black/80 backdrop-blur-xs flex items-center justify-center p-4"
          onClick={() => setPptModal(null)}
        >
          <div
            className="w-full max-w-lg bg-neutral-900 border border-neutral-800 rounded-2xl p-4 space-y-3 text-white shadow-2xl"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="flex items-center justify-between">
              <div className="flex items-center gap-2.5">
                <div className="w-9 h-9 rounded-xl bg-amber-500/15 text-amber-400 flex items-center justify-center">
                  <Presentation className="w-5 h-5" />
                </div>
                <div>
                  <h3 className="text-sm font-semibold">Export to PowerPoint (.pptx)</h3>
                  <p className="text-[11px] text-neutral-400">OpenXML presentation with scan image & editable bullets</p>
                </div>
              </div>
              <button
                type="button"
                onClick={() => setPptModal(null)}
                className="p-1.5 rounded-full hover:bg-neutral-800 text-neutral-400"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            {pptModal.error && (
              <div className="rounded-lg bg-amber-950/70 border border-amber-700/60 px-3 py-2 text-[11px] text-amber-200">
                Note: {pptModal.error} (You can customize the slide content below before exporting.)
              </div>
            )}

            {pptModal.loading ? (
              <div className="py-10 text-center text-xs text-neutral-400">
                Generating PowerPoint slide deck structure...
              </div>
            ) : (
              <>
                <div className="max-h-64 overflow-y-auto space-y-2.5">
                  {pptModal.slides.map((s, idx) => (
                    <div key={idx} className="rounded-xl bg-neutral-950 border border-neutral-800 p-3 space-y-2">
                      <input
                        type="text"
                        value={s.title}
                        onChange={(e) => {
                          const val = e.target.value;
                          setPptModal((prev) =>
                            prev
                              ? {
                                  ...prev,
                                  slides: prev.slides.map((item, i) => (i === idx ? { ...item, title: val } : item)),
                                }
                              : null
                          );
                        }}
                        className="w-full rounded-lg bg-neutral-900 border border-neutral-800 px-2.5 py-1 text-xs font-semibold text-white"
                      />
                      <textarea
                        rows={4}
                        value={s.bullets.join('\n')}
                        onChange={(e) => {
                          const bullets = e.target.value.split('\n');
                          setPptModal((prev) =>
                            prev
                              ? {
                                  ...prev,
                                  slides: prev.slides.map((item, i) => (i === idx ? { ...item, bullets } : item)),
                                }
                              : null
                          );
                        }}
                        className="w-full rounded-lg bg-neutral-900 border border-neutral-800 p-2 text-xs text-neutral-200"
                      />
                    </div>
                  ))}
                </div>
                <div className="flex justify-end gap-2">
                  <button
                    type="button"
                    onClick={async () => {
                      const blob = await exportToPptxBlob(docTitle, pptModal.slides);
                      const fileName = `${docTitle.replace(/[^a-zA-Z0-9._-]+/g, '_')}.pptx`;
                      downloadBlob(blob, fileName);
                      showToast(`Exported ${fileName}`);
                    }}
                    className="px-4 py-2 rounded-lg bg-[#00CFA3] text-black text-xs font-semibold flex items-center gap-1.5"
                  >
                    <Download className="w-3.5 h-3.5" /> Download .pptx
                  </button>
                </div>
              </>
            )}
          </div>
        </div>
      )}

      {/* To Excel (.xlsx / .csv) Modal */}
      {excelModal && (
        <div
          className="fixed inset-0 z-50 bg-black/80 backdrop-blur-xs flex items-center justify-center p-4"
          onClick={() => setExcelModal(null)}
        >
          <div
            className="w-full max-w-xl bg-neutral-900 border border-neutral-800 rounded-2xl p-4 space-y-3 text-white shadow-2xl"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="flex items-center justify-between">
              <div className="flex items-center gap-2.5">
                <div className="w-9 h-9 rounded-xl bg-emerald-500/15 text-emerald-400 flex items-center justify-center">
                  <Table2 className="w-5 h-5" />
                </div>
                <div>
                  <h3 className="text-sm font-semibold">Export to Excel (.xlsx / .csv)</h3>
                  <p className="text-[11px] text-neutral-400">Structured spreadsheet extracted from scanned page</p>
                </div>
              </div>
              <button
                type="button"
                onClick={() => setExcelModal(null)}
                className="p-1.5 rounded-full hover:bg-neutral-800 text-neutral-400"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            {excelModal.error && (
              <div className="rounded-lg bg-amber-950/70 border border-amber-700/60 px-3 py-2 text-[11px] text-amber-200">
                Note: {excelModal.error} (Parsed local fallback table below — edit cells anytime.)
              </div>
            )}

            {excelModal.loading ? (
              <div className="py-10 text-center text-xs text-neutral-400">
                Extracting rows & columns into Excel worksheet...
              </div>
            ) : (
              <>
                <div className="max-h-60 overflow-auto rounded-xl border border-neutral-800 bg-neutral-950 p-2">
                  <table className="w-full text-xs border-collapse">
                    <tbody>
                      {excelModal.rows.map((row, rIdx) => (
                        <tr key={rIdx} className={rIdx === 0 ? 'bg-[#00CFA3]/10 font-semibold' : ''}>
                          {row.map((cell, cIdx) => (
                            <td key={cIdx} className="border border-neutral-800 p-1">
                              <input
                                type="text"
                                value={cell}
                                onChange={(e) => {
                                  const val = e.target.value;
                                  setExcelModal((prev) =>
                                    prev
                                      ? {
                                          ...prev,
                                          rows: prev.rows.map((r, ri) =>
                                            ri === rIdx ? r.map((c, ci) => (ci === cIdx ? val : c)) : r
                                          ),
                                        }
                                      : null
                                  );
                                }}
                                className="w-full bg-transparent px-1.5 py-0.5 text-neutral-100 focus:outline-none"
                              />
                            </td>
                          ))}
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>

                <div className="flex justify-end gap-2">
                  <button
                    type="button"
                    onClick={() => {
                      const blob = exportToCsvBlob(excelModal.rows);
                      const fileName = `${docTitle.replace(/[^a-zA-Z0-9._-]+/g, '_')}.csv`;
                      downloadBlob(blob, fileName);
                      showToast(`Exported ${fileName}`);
                    }}
                    className="px-3 py-2 rounded-lg bg-neutral-800 hover:bg-neutral-700 text-xs font-medium flex items-center gap-1.5"
                  >
                    <Download className="w-3.5 h-3.5" /> Save .csv
                  </button>
                  <button
                    type="button"
                    onClick={async () => {
                      const blob = await exportToXlsxBlob(excelModal.sheetName, excelModal.rows);
                      const fileName = `${docTitle.replace(/[^a-zA-Z0-9._-]+/g, '_')}.xlsx`;
                      downloadBlob(blob, fileName);
                      showToast(`Exported ${fileName}`);
                    }}
                    className="px-4 py-2 rounded-lg bg-[#00CFA3] text-black text-xs font-semibold flex items-center gap-1.5"
                  >
                    <FileSpreadsheet className="w-3.5 h-3.5" /> Download Excel (.xlsx)
                  </button>
                </div>
              </>
            )}
          </div>
        </div>
      )}
      {/* Tier 2 Modals: Security Watermark, PDF Options & Lock, QR Scanner, Receipt Expense AI, PDF Merge/Split */}
      {showWatermarkModal && (
        <div
          className="fixed inset-0 z-50 bg-black/80 backdrop-blur-xs flex items-center justify-center p-4"
          onClick={() => setShowWatermarkModal(false)}
        >
          <div
            className="w-full max-w-md bg-neutral-900 border border-neutral-800 rounded-2xl p-4 space-y-3 text-white shadow-2xl"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="flex items-center justify-between">
              <div className="flex items-center gap-2">
                <Stamp className="w-5 h-5 text-[#00CFA3]" />
                <h3 className="text-sm font-semibold">Security Watermark & Page Numbers</h3>
              </div>
              <button type="button" onClick={() => setShowWatermarkModal(false)} className="p-1.5 rounded-full hover:bg-neutral-800 text-neutral-400">
                <X className="w-4 h-4" />
              </button>
            </div>

            <label className="flex items-center justify-between p-2.5 rounded-xl bg-neutral-950 border border-neutral-800 text-xs cursor-pointer">
              <span>Enable Security Watermark</span>
              <input
                type="checkbox"
                checked={watermark.enabled}
                onChange={(e) => setWatermark((w) => ({ ...w, enabled: e.target.checked }))}
                className="accent-[#00CFA3] w-4 h-4"
              />
            </label>

            <div className="space-y-2">
              <div className="flex flex-wrap gap-1.5">
                {['CONFIDENTIAL', 'VERIFIED COPY', 'FOR BANK USE ONLY', 'INTERNAL USE'].map((preset) => (
                  <button
                    key={preset}
                    type="button"
                    onClick={() => setWatermark((w) => ({ ...w, enabled: true, text: preset }))}
                    className={`px-2.5 py-1 rounded-lg text-[11px] font-medium ${
                      watermark.text === preset && watermark.enabled
                        ? 'bg-[#00CFA3] text-black font-semibold'
                        : 'bg-neutral-800 text-neutral-300'
                    }`}
                  >
                    {preset}
                  </button>
                ))}
              </div>
              <input
                type="text"
                value={watermark.text}
                onChange={(e) => setWatermark((w) => ({ ...w, text: e.target.value }))}
                placeholder="Custom watermark text..."
                className="w-full rounded-xl bg-neutral-950 border border-neutral-800 px-3 py-2 text-xs text-white focus:outline-none focus:border-[#00CFA3]"
              />
            </div>

            <div className="grid grid-cols-3 gap-1.5 text-xs">
              {(['diagonal', 'tiled', 'footer'] as WatermarkStyle[]).map((st) => (
                <button
                  key={st}
                  type="button"
                  onClick={() => setWatermark((w) => ({ ...w, style: st }))}
                  className={`py-1.5 rounded-lg capitalize font-medium ${
                    watermark.style === st ? 'bg-[#00CFA3] text-black font-semibold' : 'bg-neutral-800 text-neutral-300'
                  }`}
                >
                  {st}
                </button>
              ))}
            </div>

            <div className="flex items-center justify-between gap-3">
              <div className="flex items-center gap-2">
                {['#DC2626', '#0F172A', '#00CFA3', '#1D4ED8'].map((col) => (
                  <button
                    key={col}
                    type="button"
                    onClick={() => setWatermark((w) => ({ ...w, color: col }))}
                    style={{ backgroundColor: col }}
                    className={`w-6 h-6 rounded-full border-2 ${watermark.color === col ? 'border-white scale-110' : 'border-neutral-600'}`}
                    aria-label={`Watermark color ${col}`}
                  />
                ))}
              </div>
              <div className="flex items-center gap-2 text-xs flex-1 justify-end">
                <span className="text-neutral-400">Opacity</span>
                <input
                  type="range"
                  min={10}
                  max={45}
                  value={Math.round(watermark.opacity * 100)}
                  onChange={(e) => setWatermark((w) => ({ ...w, opacity: Number(e.target.value) / 100 }))}
                  className="w-24 accent-[#00CFA3]"
                />
              </div>
            </div>

            <label className="flex items-center justify-between p-2.5 rounded-xl bg-neutral-950 border border-neutral-800 text-xs cursor-pointer">
              <span>Show &quot;Page X of Y&quot; Footer Numbers</span>
              <input
                type="checkbox"
                checked={watermark.showPageNumber}
                onChange={(e) => setWatermark((w) => ({ ...w, showPageNumber: e.target.checked }))}
                className="accent-[#00CFA3] w-4 h-4"
              />
            </label>

            <button
              type="button"
              onClick={() => {
                setShowWatermarkModal(false);
                showToast(watermark.enabled || watermark.showPageNumber ? 'Watermark & page stamps active on exports' : 'Watermark cleared');
              }}
              className="w-full py-2.5 rounded-xl bg-[#00CFA3] text-black text-xs font-semibold"
            >
              Done
            </button>
          </div>
        </div>
      )}

      {showPdfOptionsModal && (
        <div
          className="fixed inset-0 z-50 bg-black/80 backdrop-blur-xs flex items-center justify-center p-4"
          onClick={() => setShowPdfOptionsModal(false)}
        >
          <div
            className="w-full max-w-md bg-neutral-900 border border-neutral-800 rounded-2xl p-4 space-y-3 text-white shadow-2xl"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="flex items-center justify-between">
              <div className="flex items-center gap-2">
                <Lock className="w-5 h-5 text-[#00CFA3]" />
                <h3 className="text-sm font-semibold">PDF Compression, OCR & Password</h3>
              </div>
              <button type="button" onClick={() => setShowPdfOptionsModal(false)} className="p-1.5 rounded-full hover:bg-neutral-800 text-neutral-400">
                <X className="w-4 h-4" />
              </button>
            </div>

            <div className="space-y-1.5">
              <span className="text-[11px] text-neutral-400">Compression Quality Preset</span>
              <div className="grid grid-cols-3 gap-2 text-xs">
                {[
                  { id: 'hd' as PdfQualityPreset, title: 'HD Crisp', desc: 'Max detail' },
                  { id: 'balanced' as PdfQualityPreset, title: 'Balanced', desc: 'Medium MB' },
                  { id: 'compact' as PdfQualityPreset, title: 'Small KB', desc: 'Fast email' },
                ].map((q) => (
                  <button
                    key={q.id}
                    type="button"
                    onClick={() => setPdfQualityPreset(q.id)}
                    className={`p-2 rounded-xl border text-left transition ${
                      pdfQualityPreset === q.id
                        ? 'bg-[#00CFA3]/15 border-[#00CFA3] text-white'
                        : 'bg-neutral-950 border-neutral-800 text-neutral-300'
                    }`}
                  >
                    <div className="font-semibold text-xs">{q.title}</div>
                    <div className="text-[10px] text-neutral-400">{q.desc}</div>
                  </button>
                ))}
              </div>
            </div>

            <label className="flex items-center justify-between p-2.5 rounded-xl bg-neutral-950 border border-neutral-800 text-xs cursor-pointer">
              <div>
                <div className="font-medium">Dual-Layer Searchable OCR PDF</div>
                <div className="text-[10px] text-neutral-400">Embed selectable invisible text for Ctrl+F search</div>
              </div>
              <input
                type="checkbox"
                checked={searchableOcrEnabled}
                onChange={(e) => setSearchableOcrEnabled(e.target.checked)}
                className="accent-[#00CFA3] w-4 h-4"
              />
            </label>

            <div className="space-y-1">
              <span className="text-[11px] text-neutral-400">Optional PDF Open Password (Leave empty for unlocked)</span>
              <input
                type="password"
                value={pdfPassword}
                onChange={(e) => setPdfPassword(e.target.value)}
                placeholder="Enter password to encrypt PDF..."
                className="w-full rounded-xl bg-neutral-950 border border-neutral-800 px-3 py-2 text-xs text-white focus:outline-none focus:border-[#00CFA3]"
              />
            </div>

            <div className="flex items-center gap-2 pt-1">
              <button
                type="button"
                onClick={() => {
                  setShowPdfOptionsModal(false);
                  setShowWatermarkModal(true);
                }}
                className="px-3 py-2.5 rounded-xl bg-neutral-800 hover:bg-neutral-700 text-xs font-medium flex items-center gap-1.5"
              >
                <Stamp className="w-3.5 h-3.5 text-[#00CFA3]" /> Watermark
              </button>
              <button
                type="button"
                disabled={isPdfExporting || pages.length === 0}
                onClick={async () => {
                  setShowPdfOptionsModal(false);
                  await exportPagesPdf(pages, docTitle);
                }}
                className="flex-1 py-2.5 rounded-xl bg-[#00CFA3] text-black text-xs font-semibold disabled:opacity-40"
              >
                {isPdfExporting ? 'Building Searchable PDF...' : 'Export PDF Now'}
              </button>
            </div>
          </div>
        </div>
      )}

      {qrModal && (
        <div
          className="fixed inset-0 z-50 bg-black/80 backdrop-blur-xs flex items-center justify-center p-4"
          onClick={() => setQrModal(null)}
        >
          <div
            className="w-full max-w-md bg-neutral-900 border border-neutral-800 rounded-2xl p-4 space-y-3 text-white shadow-2xl"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="flex items-center justify-between">
              <div className="flex items-center gap-2">
                <QrCode className="w-5 h-5 text-[#00CFA3]" />
                <h3 className="text-sm font-semibold">QR & Barcode Decoder</h3>
              </div>
              <button type="button" onClick={() => setQrModal(null)} className="p-1.5 rounded-full hover:bg-neutral-800 text-neutral-400">
                <X className="w-4 h-4" />
              </button>
            </div>

            {qrModal.loading ? (
              <div className="py-8 text-center text-xs text-neutral-400">Scanning QR code / barcode matrix...</div>
            ) : qrModal.result ? (
              <>
                <div className="rounded-xl bg-neutral-950 border border-neutral-800 p-3 space-y-1.5">
                  <div className="text-[11px] uppercase tracking-wide text-[#00CFA3] font-semibold">
                    Format: {qrModal.result.format}
                  </div>
                  <div className="text-xs text-neutral-100 break-all select-all font-mono">
                    {qrModal.result.rawValue}
                  </div>
                </div>
                <div className="flex flex-wrap justify-end gap-2">
                  <button
                    type="button"
                    onClick={async () => {
                      await navigator.clipboard.writeText(qrModal.result!.rawValue);
                      showToast('Decoded QR text copied');
                    }}
                    className="px-3 py-2 rounded-lg bg-neutral-800 hover:bg-neutral-700 text-xs font-medium flex items-center gap-1.5"
                  >
                    <Copy className="w-3.5 h-3.5" /> Copy
                  </button>
                  {qrModal.result.isUrl && /^https?:\/\//i.test(qrModal.result.rawValue) && (
                    <a
                      href={qrModal.result.rawValue}
                      target="_blank"
                      rel="noopener noreferrer"
                      className="px-3.5 py-2 rounded-lg bg-[#00CFA3] text-black text-xs font-semibold flex items-center gap-1.5"
                    >
                      <ExternalLink className="w-3.5 h-3.5" /> Open Link
                    </a>
                  )}
                </div>
              </>
            ) : (
              <div className="rounded-xl bg-rose-950/60 border border-rose-700/50 p-3 text-xs text-rose-200">
                {qrModal.error || 'No QR/Barcode detected.'}
              </div>
            )}
          </div>
        </div>
      )}

      {receiptModal && (
        <div
          className="fixed inset-0 z-50 bg-black/80 backdrop-blur-xs flex items-center justify-center p-4"
          onClick={() => setReceiptModal(null)}
        >
          <div
            className="w-full max-w-xl bg-neutral-900 border border-neutral-800 rounded-2xl p-4 space-y-3 text-white shadow-2xl"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="flex items-center justify-between">
              <div className="flex items-center gap-2.5">
                <div className="w-9 h-9 rounded-xl bg-emerald-500/15 text-[#00CFA3] flex items-center justify-center">
                  <Receipt className="w-5 h-5" />
                </div>
                <div>
                  <h3 className="text-sm font-semibold">AI Receipt & Expense Parser</h3>
                  <p className="text-[11px] text-neutral-400">Structured bill fields, line items & ledger CSV/XLSX</p>
                </div>
              </div>
              <button type="button" onClick={() => setReceiptModal(null)} className="p-1.5 rounded-full hover:bg-neutral-800 text-neutral-400">
                <X className="w-4 h-4" />
              </button>
            </div>

            {receiptModal.error && (
              <div className="rounded-lg bg-amber-950/70 border border-amber-700/60 px-3 py-2 text-[11px] text-amber-200">
                Note: {receiptModal.error} (Loaded editable local parse — adjust any field below.)
              </div>
            )}

            {receiptModal.loading || !receiptModal.data ? (
              <div className="py-10 text-center text-xs text-neutral-400">Parsing merchant, items, tax & totals...</div>
            ) : (
              <>
                <div className="grid grid-cols-2 sm:grid-cols-4 gap-2 text-xs">
                  <label className="col-span-2 space-y-1">
                    <span className="text-[10px] text-neutral-400">Merchant</span>
                    <input
                      type="text"
                      value={receiptModal.data.merchant}
                      onChange={(e) =>
                        setReceiptModal((m) => (m && m.data ? { ...m, data: { ...m.data, merchant: e.target.value } } : m))
                      }
                      className="w-full rounded-lg bg-neutral-950 border border-neutral-800 px-2.5 py-1.5 text-white"
                    />
                  </label>
                  <label className="space-y-1">
                    <span className="text-[10px] text-neutral-400">Date</span>
                    <input
                      type="text"
                      value={receiptModal.data.date}
                      onChange={(e) =>
                        setReceiptModal((m) => (m && m.data ? { ...m, data: { ...m.data, date: e.target.value } } : m))
                      }
                      className="w-full rounded-lg bg-neutral-950 border border-neutral-800 px-2.5 py-1.5 text-white"
                    />
                  </label>
                  <label className="space-y-1">
                    <span className="text-[10px] text-neutral-400">Total ({receiptModal.data.currency})</span>
                    <input
                      type="text"
                      value={receiptModal.data.total}
                      onChange={(e) =>
                        setReceiptModal((m) => (m && m.data ? { ...m, data: { ...m.data, total: e.target.value } } : m))
                      }
                      className="w-full rounded-lg bg-neutral-950 border border-[#00CFA3]/50 px-2.5 py-1.5 font-semibold text-[#00CFA3]"
                    />
                  </label>
                </div>

                <div className="max-h-40 overflow-y-auto rounded-xl border border-neutral-800 bg-neutral-950 p-2">
                  <table className="w-full text-xs">
                    <thead>
                      <tr className="text-neutral-400 text-[10px] border-b border-neutral-800">
                        <th className="text-left py-1 px-1.5">Item</th>
                        <th className="text-left py-1 px-1.5 w-16">Qty</th>
                        <th className="text-left py-1 px-1.5 w-24">Price</th>
                      </tr>
                    </thead>
                    <tbody>
                      {receiptModal.data.items.map((it, idx) => (
                        <tr key={idx} className="border-b border-neutral-900">
                          <td className="p-1">
                            <input
                              type="text"
                              value={it.name}
                              onChange={(e) => {
                                const val = e.target.value;
                                setReceiptModal((m) =>
                                  m && m.data
                                    ? {
                                        ...m,
                                        data: {
                                          ...m.data,
                                          items: m.data.items.map((row, ri) => (ri === idx ? { ...row, name: val } : row)),
                                        },
                                      }
                                    : m
                                );
                              }}
                              className="w-full bg-transparent px-1 py-0.5 text-neutral-100 focus:outline-none"
                            />
                          </td>
                          <td className="p-1">
                            <input
                              type="text"
                              value={it.qty}
                              onChange={(e) => {
                                const val = e.target.value;
                                setReceiptModal((m) =>
                                  m && m.data
                                    ? {
                                        ...m,
                                        data: {
                                          ...m.data,
                                          items: m.data.items.map((row, ri) => (ri === idx ? { ...row, qty: val } : row)),
                                        },
                                      }
                                    : m
                                );
                              }}
                              className="w-full bg-transparent px-1 py-0.5 text-neutral-100 focus:outline-none"
                            />
                          </td>
                          <td className="p-1">
                            <input
                              type="text"
                              value={it.price}
                              onChange={(e) => {
                                const val = e.target.value;
                                setReceiptModal((m) =>
                                  m && m.data
                                    ? {
                                        ...m,
                                        data: {
                                          ...m.data,
                                          items: m.data.items.map((row, ri) => (ri === idx ? { ...row, price: val } : row)),
                                        },
                                      }
                                    : m
                                );
                              }}
                              className="w-full bg-transparent px-1 py-0.5 text-neutral-100 focus:outline-none"
                            />
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>

                {receiptLedger.length > 0 && (
                  <div className="text-[11px] text-neutral-400">
                    Saved Ledger Entries: {receiptLedger.length} receipt(s)
                  </div>
                )}

                <div className="flex flex-wrap justify-end gap-2">
                  <button
                    type="button"
                    onClick={() => saveReceiptToLedger(receiptModal.data!)}
                    className="px-3 py-2 rounded-lg bg-neutral-800 hover:bg-neutral-700 text-xs font-medium"
                  >
                    + Save to Ledger
                  </button>
                  <button
                    type="button"
                    onClick={async () => {
                      const d = receiptModal.data!;
                      const rows: string[][] = [
                        ['Merchant', 'Date', 'Category', 'Item', 'Qty', 'Price', 'Tax', 'Total', 'Currency'],
                        ...d.items.map((it) => [d.merchant, d.date, d.category, it.name, it.qty, it.price, d.tax, d.total, d.currency]),
                      ];
                      const blob = await exportToXlsxBlob('Receipt_Expense', rows);
                      downloadBlob(blob, `${d.merchant.replace(/[^a-zA-Z0-9._-]+/g, '_')}_Receipt.xlsx`);
                      showToast('Downloaded Receipt Excel (.xlsx)');
                    }}
                    className="px-4 py-2 rounded-lg bg-[#00CFA3] text-black text-xs font-semibold flex items-center gap-1.5"
                  >
                    <FileSpreadsheet className="w-3.5 h-3.5" /> Export Excel (.xlsx)
                  </button>
                </div>
              </>
            )}
          </div>
        </div>
      )}

      {pdfToolboxModal && (
        <div
          className="fixed inset-0 z-50 bg-black/80 backdrop-blur-xs flex items-center justify-center p-4"
          onClick={() => setPdfToolboxModal(null)}
        >
          <div
            className="w-full max-w-md bg-neutral-900 border border-neutral-800 rounded-2xl p-4 space-y-3 text-white shadow-2xl"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="flex items-center justify-between">
              <div className="flex items-center gap-2">
                {pdfToolboxModal.tab === 'merge' ? <Merge className="w-5 h-5 text-[#00CFA3]" /> : <Scissors className="w-5 h-5 text-[#00CFA3]" />}
                <h3 className="text-sm font-semibold">In-Scanner PDF Toolbox</h3>
              </div>
              <button type="button" onClick={() => setPdfToolboxModal(null)} className="p-1.5 rounded-full hover:bg-neutral-800 text-neutral-400">
                <X className="w-4 h-4" />
              </button>
            </div>

            <div className="grid grid-cols-2 gap-1.5 p-1 rounded-xl bg-neutral-950 text-xs">
              <button
                type="button"
                onClick={() => setPdfToolboxModal((p) => (p ? { ...p, tab: 'merge', error: null } : p))}
                className={`py-1.5 rounded-lg font-medium ${pdfToolboxModal.tab === 'merge' ? 'bg-[#00CFA3] text-black font-semibold' : 'text-neutral-300'}`}
              >
                Merge PDFs
              </button>
              <button
                type="button"
                onClick={() => setPdfToolboxModal((p) => (p ? { ...p, tab: 'split', error: null } : p))}
                className={`py-1.5 rounded-lg font-medium ${pdfToolboxModal.tab === 'split' ? 'bg-[#00CFA3] text-black font-semibold' : 'text-neutral-300'}`}
              >
                Split / Extract
              </button>
            </div>

            {pdfToolboxModal.error && (
              <div className="rounded-lg bg-rose-950/70 border border-rose-700/60 px-3 py-2 text-xs text-rose-200">
                {pdfToolboxModal.error}
              </div>
            )}

            {pdfToolboxModal.tab === 'merge' ? (
              <div className="space-y-2.5">
                <button
                  type="button"
                  onClick={() => mergePdfInputRef.current?.click()}
                  className="w-full py-2.5 rounded-xl border border-dashed border-neutral-700 hover:border-[#00CFA3] text-xs text-neutral-300"
                >
                  + Select PDFs to Merge ({pdfToolboxModal.mergeFiles.length} queued)
                </button>
                {pdfToolboxModal.mergeFiles.length > 0 && (
                  <div className="max-h-36 overflow-y-auto space-y-1.5">
                    {pdfToolboxModal.mergeFiles.map((f, idx) => (
                      <div key={idx} className="flex items-center justify-between px-2.5 py-1.5 rounded-lg bg-neutral-950 text-xs">
                        <span className="truncate pr-2">{f.name} ({f.pageCount}p)</span>
                        <button
                          type="button"
                          onClick={() =>
                            setPdfToolboxModal((p) =>
                              p ? { ...p, mergeFiles: p.mergeFiles.filter((_, i) => i !== idx) } : p
                            )
                          }
                          className="text-rose-400 hover:text-rose-300"
                        >
                          <Trash2 className="w-3.5 h-3.5" />
                        </button>
                      </div>
                    ))}
                  </div>
                )}
                <button
                  type="button"
                  disabled={pdfToolboxModal.mergeFiles.length < 2 || pdfToolboxModal.busy}
                  onClick={async () => {
                    setPdfToolboxModal((p) => (p ? { ...p, busy: true, error: null } : p));
                    try {
                      const { blob, pageCount } = await mergePdfBlobs(
                        pdfToolboxModal.mergeFiles.map((f) => f.buffer)
                      );
                      downloadBlob(blob, `Hikmah_Merged_${pageCount}pages.pdf`);
                      showToast(`Merged ${pdfToolboxModal.mergeFiles.length} PDFs (${pageCount} pages)!`);
                      setPdfToolboxModal(null);
                    } catch (err: unknown) {
                      setPdfToolboxModal((p) =>
                        p ? { ...p, busy: false, error: err instanceof Error ? err.message : 'Merge failed' } : p
                      );
                    }
                  }}
                  className="w-full py-2.5 rounded-xl bg-[#00CFA3] text-black text-xs font-semibold disabled:opacity-40"
                >
                  {pdfToolboxModal.busy ? 'Merging PDFs...' : 'Merge & Download PDF'}
                </button>
              </div>
            ) : (
              <div className="space-y-2.5">
                <button
                  type="button"
                  onClick={() => splitPdfInputRef.current?.click()}
                  className="w-full py-2.5 rounded-xl border border-dashed border-neutral-700 hover:border-[#00CFA3] text-xs text-neutral-300"
                >
                  {pdfToolboxModal.splitFile
                    ? `${pdfToolboxModal.splitFile.name} (${pdfToolboxModal.splitFile.pageCount} pages)`
                    : 'Choose PDF File to Split / Extract'}
                </button>
                {pdfToolboxModal.splitFile && (
                  <label className="block space-y-1 text-xs">
                    <span className="text-[11px] text-neutral-400">Pages to Extract (e.g. 1-3, 5)</span>
                    <input
                      type="text"
                      value={pdfToolboxModal.splitRange}
                      onChange={(e) =>
                        setPdfToolboxModal((p) => (p ? { ...p, splitRange: e.target.value } : p))
                      }
                      className="w-full rounded-xl bg-neutral-950 border border-neutral-800 px-3 py-2 text-white"
                    />
                  </label>
                )}
                <button
                  type="button"
                  disabled={!pdfToolboxModal.splitFile || pdfToolboxModal.busy}
                  onClick={async () => {
                    if (!pdfToolboxModal.splitFile) return;
                    setPdfToolboxModal((p) => (p ? { ...p, busy: true, error: null } : p));
                    try {
                      const { blob, selectedPages } = await splitPdfBuffer(
                        pdfToolboxModal.splitFile.buffer,
                        pdfToolboxModal.splitRange
                      );
                      downloadBlob(blob, `Split_Pages_${selectedPages.join('-')}.pdf`);
                      showToast(`Extracted ${selectedPages.length} page(s)!`);
                      setPdfToolboxModal(null);
                    } catch (err: unknown) {
                      setPdfToolboxModal((p) =>
                        p ? { ...p, busy: false, error: err instanceof Error ? err.message : 'Split failed' } : p
                      );
                    }
                  }}
                  className="w-full py-2.5 rounded-xl bg-[#00CFA3] text-black text-xs font-semibold disabled:opacity-40"
                >
                  {pdfToolboxModal.busy ? 'Extracting Pages...' : 'Extract & Download PDF'}
                </button>
              </div>
            )}
          </div>
        </div>
      )}
    </>
  );

  // ===========================================================================
  // 1. LIBRARY SUB-VIEW
  // ===========================================================================
  if (viewState === 'LIBRARY') {
    return (
      <div className="flex-1 flex flex-col bg-neutral-950 text-white overflow-hidden">
        {hiddenInputs}
        {ocrWordModalElement}
        <div className="h-13 px-3 flex items-center justify-between border-b border-neutral-800 bg-black shrink-0">
          <button
            type="button"
            onClick={() => setViewState('CAMERA')}
            className="min-w-[44px] min-h-[44px] flex items-center justify-center rounded-full hover:bg-neutral-900"
            aria-label="Back to Camera"
          >
            <ArrowLeft className="w-5 h-5" />
          </button>
          <span className="text-sm font-semibold">Scanned Documents ({savedDocs.length})</span>
          <div className="flex items-center gap-1">
            <button
              type="button"
              onClick={() =>
                setPdfToolboxModal({ tab: 'merge', busy: false, mergeFiles: [], splitFile: null, splitRange: '1-2', error: null })
              }
              className="px-2.5 py-1.5 rounded-lg text-xs font-medium bg-neutral-900 hover:bg-neutral-800 text-neutral-200 flex items-center gap-1"
            >
              <Merge className="w-3.5 h-3.5 text-[#00CFA3]" /> Merge
            </button>
            <button
              type="button"
              onClick={() =>
                setPdfToolboxModal({ tab: 'split', busy: false, mergeFiles: [], splitFile: null, splitRange: '1-2', error: null })
              }
              className="px-2.5 py-1.5 rounded-lg text-xs font-medium bg-neutral-900 hover:bg-neutral-800 text-neutral-200 flex items-center gap-1"
            >
              <Scissors className="w-3.5 h-3.5 text-sky-400" /> Split
            </button>
            <button
              type="button"
              onClick={() => setViewState('CAMERA')}
              className="px-2.5 py-1.5 rounded-lg text-xs font-semibold text-[#00CFA3] hover:bg-neutral-900"
            >
              Camera
            </button>
          </div>
        </div>

        <div className="flex-1 overflow-y-auto p-4 space-y-3">
          {savedDocs.length === 0 ? (
            <div className="py-16 text-center space-y-3">
              <FolderOpen className="w-10 h-10 text-neutral-500 mx-auto" />
              <p className="text-sm font-medium text-neutral-300">No scanned documents saved yet</p>
              <button
                type="button"
                onClick={() => setViewState('CAMERA')}
                className="px-4 py-2 rounded-lg bg-[#00CFA3] text-black text-xs font-semibold"
              >
                Open Scanner Camera
              </button>
            </div>
          ) : (
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              {savedDocs.map((docItem) => (
                <div
                  key={docItem.id}
                  onClick={() => setPreviewDoc(docItem)}
                  className="flex items-center gap-3 p-3 rounded-xl bg-neutral-900 border border-neutral-800 hover:border-neutral-700 cursor-pointer transition"
                >
                  <img
                    src={docItem.thumbnail}
                    alt={docItem.title}
                    className="w-14 h-18 object-cover rounded-lg border border-neutral-700 shrink-0"
                  />
                  <div className="min-w-0 flex-1">
                    <div className="text-xs font-semibold truncate">{docItem.title}</div>
                    <div className="text-[11px] text-neutral-400 mt-0.5 tabular-nums">
                      {docItem.date} · {docItem.pageCount} page{docItem.pageCount > 1 ? 's' : ''}
                    </div>
                  </div>
                  <button
                    type="button"
                    onClick={(e) => {
                      e.stopPropagation();
                      const next = savedDocs.filter((d) => d.id !== docItem.id);
                      setSavedDocs(next);
                      localStorage.setItem(LIBRARY_STORAGE_KEY, JSON.stringify(next));
                    }}
                    className="p-2 rounded-lg text-neutral-400 hover:text-rose-400 hover:bg-neutral-800"
                    aria-label="Delete saved document"
                  >
                    <Trash2 className="w-4 h-4" />
                  </button>
                </div>
              ))}
            </div>
          )}
        </div>

        {previewDoc && (
          <div
            className="fixed inset-0 z-50 bg-black/85 flex items-center justify-center p-4"
            onClick={() => setPreviewDoc(null)}
          >
            <div
              className="w-full max-w-md bg-neutral-900 border border-neutral-800 rounded-2xl p-4 space-y-3"
              onClick={(e) => e.stopPropagation()}
            >
              <div className="flex items-center justify-between">
                <span className="text-sm font-semibold truncate pr-2">{previewDoc.title}</span>
                <button
                  type="button"
                  onClick={() => setPreviewDoc(null)}
                  className="p-1.5 rounded-full hover:bg-neutral-800 text-neutral-400"
                >
                  <X className="w-4 h-4" />
                </button>
              </div>
              <div className="max-h-[55vh] overflow-y-auto space-y-2 bg-neutral-950 p-2 rounded-xl">
                {(previewDoc.pages?.length ? previewDoc.pages : [previewDoc.thumbnail]).map((src, i) => (
                  <img key={i} src={src} alt={`Page ${i + 1}`} className="w-full rounded-lg border border-neutral-800" />
                ))}
              </div>
              <div className="flex gap-2">
                <button
                  type="button"
                  onClick={() => {
                    const srcs = previewDoc.pages?.length ? previewDoc.pages : [previewDoc.thumbnail];
                    const items: ScannedPageItem[] = srcs.map((src, idx) => ({
                      id: `lib_${Date.now()}_${idx}`,
                      rawDataUrl: src,
                      processedDataUrl: src,
                      filter: 'ORIGINAL',
                      rotation: 0,
                      label: `Page ${idx + 1}`,
                    }));
                    setDocTitle(previewDoc.title);
                    setPages(items);
                    setActivePageIndex(0);
                    setPreviewDoc(null);
                    setViewState('REORDER');
                  }}
                  className="flex-1 py-2 rounded-lg bg-neutral-800 hover:bg-neutral-700 text-xs font-medium"
                >
                  Reorder / Edit
                </button>
                <button
                  type="button"
                  onClick={() => {
                    const srcs = previewDoc.pages?.length ? previewDoc.pages : [previewDoc.thumbnail];
                    const items: ScannedPageItem[] = srcs.map((src, idx) => ({
                      id: `pdf_dl_${idx}`,
                      rawDataUrl: src,
                      processedDataUrl: src,
                      filter: 'ORIGINAL',
                      rotation: 0,
                      label: `Page ${idx + 1}`,
                    }));
                    exportPagesPdf(items, previewDoc.title);
                  }}
                  className="flex-1 py-2 rounded-lg bg-[#00CFA3] text-black text-xs font-semibold"
                >
                  Download PDF
                </button>
              </div>
            </div>
          </div>
        )}
      </div>
    );
  }

  // ===========================================================================
  // 2. INTERACTIVE 4-CORNER CROP ADJUST SUB-VIEW
  // ===========================================================================
  if (viewState === 'CROP' && pendingCropRawUrl) {
    return (
      <div className="flex-1 flex flex-col bg-neutral-950 text-white overflow-hidden select-none">
        {hiddenInputs}
        <div className="h-13 px-2 flex items-center justify-between bg-black border-b border-neutral-900 shrink-0">
          <button
            type="button"
            onClick={() => {
              setPendingCropRawUrl(null);
              setViewState(cropPageTargetIndex !== null ? 'STUDIO' : 'CAMERA');
            }}
            className="min-w-[44px] min-h-[44px] flex items-center justify-center rounded-full hover:bg-neutral-900"
          >
            <ArrowLeft className="w-5 h-5" />
          </button>
          <span className="text-sm font-semibold">Adjust Document Edges</span>
          <button
            type="button"
            onClick={confirmCropAndContinue}
            className="px-3.5 py-2 rounded-lg bg-[#00CFA3] text-black text-xs font-semibold flex items-center gap-1"
          >
            <Check className="w-4 h-4" /> Next
          </button>
        </div>

        <div className="flex-1 flex items-center justify-center p-4 overflow-hidden">
          <div
            ref={cropStageRef}
            onPointerMove={handleCropPointerMove}
            onPointerUp={() => setCropDragHandle(null)}
            onPointerLeave={() => setCropDragHandle(null)}
            className="relative inline-block max-w-full max-h-full touch-none"
          >
            <img
              src={pendingCropRawUrl}
              alt="Adjust document crop corners"
              className="max-w-full max-h-[65vh] object-contain rounded-md block pointer-events-none"
            />
            <svg
              viewBox="0 0 100 100"
              preserveAspectRatio="none"
              className="absolute inset-0 w-full h-full pointer-events-none"
            >
              <polygon
                points={`${cropCorners.tl.x * 100},${cropCorners.tl.y * 100} ${cropCorners.tr.x * 100},${cropCorners.tr.y * 100} ${cropCorners.br.x * 100},${cropCorners.br.y * 100} ${cropCorners.bl.x * 100},${cropCorners.bl.y * 100}`}
                fill="rgba(0, 207, 163, 0.08)"
                stroke="#00CFA3"
                strokeWidth="0.7"
                vectorEffect="non-scaling-stroke"
              />
            </svg>
            {(['tl', 'tr', 'br', 'bl'] as (keyof CornerPoints)[]).map((key) => {
              const pt = cropCorners[key];
              return (
                <div
                  key={key}
                  onPointerDown={(e) => {
                    e.stopPropagation();
                    setCropDragHandle(key);
                  }}
                  style={{ left: `${pt.x * 100}%`, top: `${pt.y * 100}%` }}
                  className="absolute -translate-x-1/2 -translate-y-1/2 w-10 h-10 flex items-center justify-center cursor-move z-10"
                >
                  <div
                    className={`w-5 h-5 rounded-full border-2 border-white shadow-lg ${
                      cropDragHandle === key ? 'bg-white scale-110' : 'bg-[#00CFA3]'
                    }`}
                  />
                </div>
              );
            })}
          </div>
        </div>

        <div className="bg-black border-t border-neutral-900 px-3 py-3 flex items-center justify-center gap-2 shrink-0">
          <button
            type="button"
            onClick={() =>
              setCropCorners({
                tl: { x: 0.01, y: 0.01 },
                tr: { x: 0.99, y: 0.01 },
                br: { x: 0.99, y: 0.99 },
                bl: { x: 0.01, y: 0.99 },
              })
            }
            className="px-3 py-1.5 rounded-lg bg-neutral-900 hover:bg-neutral-800 text-xs text-neutral-200"
          >
            Full Frame
          </button>
          <button
            type="button"
            onClick={() =>
              setCropCorners((c) => ({
                tl: { x: Math.min(0.4, c.tl.x + 0.04), y: Math.min(0.4, c.tl.y + 0.04) },
                tr: { x: Math.max(0.6, c.tr.x - 0.04), y: Math.min(0.4, c.tr.y + 0.04) },
                br: { x: Math.max(0.6, c.br.x - 0.04), y: Math.max(0.6, c.br.y - 0.04) },
                bl: { x: Math.min(0.4, c.bl.x + 0.04), y: Math.max(0.6, c.bl.y - 0.04) },
              }))
            }
            className="px-3 py-1.5 rounded-lg bg-neutral-900 hover:bg-neutral-800 text-xs text-sky-300"
          >
            Inward (-4%)
          </button>
          <button
            type="button"
            onClick={async () => {
              const detected = await detectPaperBoundsFromDataUrl(pendingCropRawUrl);
              setCropCorners(detected);
            }}
            className="px-3 py-1.5 rounded-lg bg-neutral-900 hover:bg-neutral-800 text-xs text-[#00CFA3]"
          >
            Auto Detect
          </button>
          <button
            type="button"
            onClick={() => setCropCorners(DEFAULT_CORNERS)}
            className="px-3 py-1.5 rounded-lg bg-neutral-900 hover:bg-neutral-800 text-xs text-neutral-300"
          >
            Reset
          </button>
        </div>
      </div>
    );
  }

  // ===========================================================================
  // 3. E-SIGN STUDIO SUB-VIEW
  // ===========================================================================
  if (viewState === 'SIGN' && signSourceUrl) {
    return (
      <div className="flex-1 flex flex-col bg-neutral-950 text-white overflow-hidden select-none">
        {hiddenInputs}
        <div className="h-13 px-2 flex items-center justify-between bg-black border-b border-neutral-900 shrink-0">
          <button
            type="button"
            onClick={() => setViewState(pages.length > 0 ? 'STUDIO' : 'CAMERA')}
            className="min-w-[44px] min-h-[44px] flex items-center justify-center rounded-full hover:bg-neutral-900"
          >
            <ArrowLeft className="w-5 h-5" />
          </button>
          <span className="text-sm font-semibold">E-Sign Studio</span>
          <button
            type="button"
            onClick={applySignatureToDocument}
            className="px-3.5 py-2 rounded-lg bg-[#00CFA3] text-black text-xs font-semibold flex items-center gap-1"
          >
            <Check className="w-4 h-4" /> Apply & Save
          </button>
        </div>

        {/* Document Canvas with Draggable Signature Preview */}
        <div className="flex-1 flex items-center justify-center p-3 overflow-hidden">
          <div
            ref={signStageRef}
            onPointerMove={(e) => {
              if (!isDraggingOverlay || !signStageRef.current) return;
              const rect = signStageRef.current.getBoundingClientRect();
              setSignPos({
                x: Math.max(0.12, Math.min(0.88, (e.clientX - rect.left) / rect.width)),
                y: Math.max(0.1, Math.min(0.92, (e.clientY - rect.top) / rect.height)),
              });
            }}
            onPointerUp={() => setIsDraggingOverlay(false)}
            onPointerLeave={() => setIsDraggingOverlay(false)}
            className="relative inline-block touch-none"
          >
            <img
              src={signSourceUrl}
              alt="Document to sign"
              className="max-w-full max-h-[50vh] object-contain rounded-lg border border-neutral-800 block pointer-events-none"
            />
            <div
              onPointerDown={(e) => {
                e.stopPropagation();
                setIsDraggingOverlay(true);
              }}
              style={{
                left: `${signPos.x * 100}%`,
                top: `${signPos.y * 100}%`,
                transform: `translate(-50%, -50%) scale(${signScale})`,
              }}
              className="absolute px-2.5 py-1.5 rounded-lg border-2 border-[#00CFA3] bg-white/90 text-center cursor-move shadow-lg"
            >
              {signPreset !== 'My Drawing' ? (
                <div style={{ color: signPenColor }} className="text-sm font-serif font-bold italic whitespace-nowrap">
                  {signPreset}
                </div>
              ) : signStrokes.length === 0 ? (
                <div style={{ color: signPenColor }} className="text-xs font-semibold whitespace-nowrap">
                  Sign on pad below
                </div>
              ) : (
                <svg viewBox="0 0 100 36" className="w-24 h-9 overflow-visible">
                  {signStrokes.map((stroke, idx) => (
                    <polyline
                      key={idx}
                      fill="none"
                      stroke={signPenColor}
                      strokeWidth="2.5"
                      strokeLinecap="round"
                      strokeLinejoin="round"
                      points={stroke.map((pt) => `${pt.x * 100},${pt.y * 36}`).join(' ')}
                    />
                  ))}
                </svg>
              )}
              {signIncludeDate && (
                <div className="text-[9px] text-neutral-700 font-mono">
                  Date: {new Date().toISOString().slice(0, 10)}
                </div>
              )}
              <div className="text-[8px] text-neutral-500">Drag to move</div>
            </div>
          </div>
        </div>

        {/* Drawing Pad & Stamp Controls */}
        <div className="bg-neutral-900 border-t border-neutral-800 p-3 space-y-2.5 shrink-0">
          <div className="flex items-center gap-2 overflow-x-auto no-scrollbar">
            {['My Drawing', 'Authorized Signature', 'Approved ✓', 'Verified Copy'].map((preset) => (
              <button
                key={preset}
                type="button"
                onClick={() => setSignPreset(preset)}
                className={`px-3 py-1.5 rounded-lg text-xs whitespace-nowrap transition ${
                  signPreset === preset
                    ? 'bg-[#00CFA3] text-black font-semibold'
                    : 'bg-neutral-800 text-neutral-200 hover:bg-neutral-700'
                }`}
              >
                {preset}
              </button>
            ))}
          </div>

          {signPreset === 'My Drawing' && (
            <div className="relative rounded-xl bg-white border border-neutral-700 overflow-hidden h-24 touch-none">
              <canvas
                ref={signPadRef}
                width={520}
                height={150}
                onPointerDown={(e) => {
                  const rect = e.currentTarget.getBoundingClientRect();
                  const pt = {
                    x: Math.max(0, Math.min(1, (e.clientX - rect.left) / rect.width)),
                    y: Math.max(0, Math.min(1, (e.clientY - rect.top) / rect.height)),
                  };
                  setSignCurrentStroke([pt]);
                }}
                onPointerMove={(e) => {
                  if (signCurrentStroke.length === 0) return;
                  const rect = e.currentTarget.getBoundingClientRect();
                  const pt = {
                    x: Math.max(0, Math.min(1, (e.clientX - rect.left) / rect.width)),
                    y: Math.max(0, Math.min(1, (e.clientY - rect.top) / rect.height)),
                  };
                  setSignCurrentStroke((prev) => [...prev, pt]);
                }}
                onPointerUp={() => {
                  if (signCurrentStroke.length > 0) {
                    setSignStrokes((prev) => [...prev, signCurrentStroke]);
                    setSignCurrentStroke([]);
                  }
                }}
                onPointerLeave={() => {
                  if (signCurrentStroke.length > 0) {
                    setSignStrokes((prev) => [...prev, signCurrentStroke]);
                    setSignCurrentStroke([]);
                  }
                }}
                className="w-full h-full block cursor-crosshair"
              />
              {signStrokes.length === 0 && signCurrentStroke.length === 0 && (
                <span className="pointer-events-none absolute inset-0 flex items-center justify-center text-xs text-neutral-400">
                  Draw signature here...
                </span>
              )}
            </div>
          )}

          <div className="flex items-center justify-between gap-2 flex-wrap">
            <div className="flex items-center gap-2">
              {['#0D47A1', '#1E293B', '#B71C1C'].map((col) => (
                <button
                  key={col}
                  type="button"
                  onClick={() => setSignPenColor(col)}
                  style={{ backgroundColor: col }}
                  className={`w-6 h-6 rounded-full border-2 ${
                    signPenColor === col ? 'border-[#00CFA3] scale-110' : 'border-neutral-600'
                  }`}
                  aria-label={`Pen color ${col}`}
                />
              ))}
            </div>

            <div className="flex items-center gap-1 text-xs">
              {[
                { label: 'S', val: 0.8 },
                { label: 'M', val: 1.0 },
                { label: 'L', val: 1.35 },
              ].map((s) => (
                <button
                  key={s.label}
                  type="button"
                  onClick={() => setSignScale(s.val)}
                  className={`px-2 py-1 rounded-md font-semibold ${
                    Math.abs(signScale - s.val) < 0.05
                      ? 'bg-[#00CFA3] text-black'
                      : 'bg-neutral-800 text-neutral-300'
                  }`}
                >
                  {s.label}
                </button>
              ))}
            </div>

            <label className="flex items-center gap-1.5 text-xs text-neutral-200 cursor-pointer">
              <input
                type="checkbox"
                checked={signIncludeDate}
                onChange={(e) => setSignIncludeDate(e.target.checked)}
                className="accent-[#00CFA3]"
              />
              Date
            </label>

            {signPreset === 'My Drawing' && (
              <button
                type="button"
                onClick={() => {
                  setSignStrokes([]);
                  setSignCurrentStroke([]);
                }}
                className="px-2.5 py-1 rounded-lg bg-neutral-800 hover:bg-neutral-700 text-xs text-rose-300"
              >
                Clear
              </button>
            )}
          </div>
        </div>
      </div>
    );
  }

  // ===========================================================================
  // 4. SMART ERASE & BLACKOUT REDACTION STUDIO SUB-VIEW
  // ===========================================================================
  if (viewState === 'ERASE' && eraseSourceUrl) {
    const activeColor =
      eraseTone === 'Pure White'
        ? '#FFFFFF'
        : eraseTone === 'Blackout Redact'
        ? '#0B0F19'
        : eraseTone === 'Blur Mask'
        ? '#94A3B8'
        : autoPaperHex;
    return (
      <div className="flex-1 flex flex-col bg-neutral-950 text-white overflow-hidden select-none">
        {hiddenInputs}
        <div className="h-13 px-2 flex items-center justify-between bg-black border-b border-neutral-900 shrink-0">
          <button
            type="button"
            onClick={() => setViewState(pages.length > 0 ? 'STUDIO' : 'CAMERA')}
            className="min-w-[44px] min-h-[44px] flex items-center justify-center rounded-full hover:bg-neutral-900"
          >
            <ArrowLeft className="w-5 h-5" />
          </button>
          <span className="text-sm font-semibold">Smart Erase & Redact Studio</span>
          <button
            type="button"
            onClick={applySmartEraseToDocument}
            className="px-3.5 py-2 rounded-lg bg-[#00CFA3] text-black text-xs font-semibold flex items-center gap-1"
          >
            <Check className="w-4 h-4" /> Apply & Save
          </button>
        </div>

        <div className="flex-1 flex items-center justify-center p-3 overflow-hidden">
          <div className="relative inline-block touch-none">
            <img
              src={eraseSourceUrl}
              alt="Document to erase marks"
              className="max-w-full max-h-[60vh] object-contain rounded-lg border border-neutral-800 block pointer-events-none"
            />
            <canvas
              ref={eraseCanvasRef}
              width={600}
              height={800}
              onPointerDown={(e) => {
                isErasingRef.current = true;
                const rect = e.currentTarget.getBoundingClientRect();
                const pt: ErasePoint = {
                  x: Math.max(0, Math.min(1, (e.clientX - rect.left) / rect.width)),
                  y: Math.max(0, Math.min(1, (e.clientY - rect.top) / rect.height)),
                  r: eraseRadiusPx / rect.width,
                  color: activeColor,
                  mode: eraseTone,
                };
                setEraseCurrentStroke([pt]);
              }}
              onPointerMove={(e) => {
                if (!isErasingRef.current) return;
                const rect = e.currentTarget.getBoundingClientRect();
                const pt: ErasePoint = {
                  x: Math.max(0, Math.min(1, (e.clientX - rect.left) / rect.width)),
                  y: Math.max(0, Math.min(1, (e.clientY - rect.top) / rect.height)),
                  r: eraseRadiusPx / rect.width,
                  color: activeColor,
                  mode: eraseTone,
                };
                setEraseCurrentStroke((prev) => [...prev, pt]);
              }}
              onPointerUp={() => {
                isErasingRef.current = false;
                if (eraseCurrentStroke.length > 0) {
                  setEraseStrokes((prev) => [...prev, eraseCurrentStroke]);
                  setEraseCurrentStroke([]);
                }
              }}
              onPointerLeave={() => {
                isErasingRef.current = false;
                if (eraseCurrentStroke.length > 0) {
                  setEraseStrokes((prev) => [...prev, eraseCurrentStroke]);
                  setEraseCurrentStroke([]);
                }
              }}
              className="absolute inset-0 w-full h-full cursor-crosshair"
            />
          </div>
        </div>

        <div className="bg-neutral-900 border-t border-neutral-800 p-3 space-y-2.5 shrink-0">
          <p className="text-[11px] text-neutral-400">
            Paint over fingers/stains with Paper Erase, or mask sensitive numbers with Blackout Redact / Privacy Blur:
          </p>
          <div className="flex items-center justify-between gap-2 flex-wrap">
            <div className="flex items-center gap-1.5">
              {[
                { label: 'Fine', px: 10 },
                { label: 'Medium', px: 20 },
                { label: 'Broad', px: 34 },
              ].map((b) => (
                <button
                  key={b.label}
                  type="button"
                  onClick={() => setEraseRadiusPx(b.px)}
                  className={`px-3 py-1.5 rounded-lg text-xs font-medium ${
                    eraseRadiusPx === b.px
                      ? 'bg-[#00CFA3] text-black font-semibold'
                      : 'bg-neutral-800 text-neutral-200'
                  }`}
                >
                  {b.label}
                </button>
              ))}
            </div>

            <div className="flex items-center gap-1.5 overflow-x-auto no-scrollbar">
              {(['Auto Paper', 'Pure White', 'Blackout Redact', 'Blur Mask'] as const).map((tone) => (
                <button
                  key={tone}
                  type="button"
                  onClick={() => setEraseTone(tone)}
                  className={`px-2.5 py-1.5 rounded-lg text-xs font-medium whitespace-nowrap ${
                    eraseTone === tone
                      ? tone === 'Blackout Redact'
                        ? 'bg-neutral-950 border border-[#00CFA3] text-[#00CFA3] font-semibold'
                        : 'bg-[#00CFA3] text-black font-semibold'
                      : 'bg-neutral-800 text-neutral-200'
                  }`}
                >
                  {tone}
                </button>
              ))}
            </div>
          </div>

          <div className="flex items-center justify-between text-xs pt-0.5">
            <span className="text-neutral-400">Strokes: {eraseStrokes.length}</span>
            <div className="flex items-center gap-2">
              <button
                type="button"
                disabled={eraseStrokes.length === 0}
                onClick={() => setEraseStrokes((prev) => prev.slice(0, -1))}
                className="px-3 py-1.5 rounded-lg bg-neutral-800 hover:bg-neutral-700 disabled:opacity-40 flex items-center gap-1"
              >
                <Undo2 className="w-3.5 h-3.5" /> Undo
              </button>
              <button
                type="button"
                disabled={eraseStrokes.length === 0}
                onClick={() => setEraseStrokes([])}
                className="px-3 py-1.5 rounded-lg bg-neutral-800 hover:bg-neutral-700 disabled:opacity-40 text-rose-300"
              >
                Reset All
              </button>
            </div>
          </div>
        </div>
      </div>
    );
  }

  // ===========================================================================
  // 5. REORDER PAGES STUDIO SUB-VIEW
  // ===========================================================================
  if (viewState === 'REORDER') {
    const movePage = (from: number, to: number) => {
      if (to < 0 || to >= pages.length) return;
      setPages((prev) => {
        const copy = [...prev];
        const [item] = copy.splice(from, 1);
        copy.splice(to, 0, item);
        return copy;
      });
    };

    return (
      <div className="flex-1 flex flex-col bg-neutral-950 text-white overflow-hidden">
        {hiddenInputs}
        {ocrWordModalElement}
        <div className="h-13 px-2 flex items-center justify-between bg-black border-b border-neutral-900 shrink-0">
          <button
            type="button"
            onClick={() => setViewState(pages.length > 0 ? 'STUDIO' : 'CAMERA')}
            className="min-w-[44px] min-h-[44px] flex items-center justify-center rounded-full hover:bg-neutral-900"
          >
            <ArrowLeft className="w-5 h-5" />
          </button>
          <span className="text-sm font-semibold">Reorder Pages ({pages.length})</span>
          <button
            type="button"
            onClick={() => exportPagesPdf(pages, docTitle)}
            disabled={pages.length === 0 || isPdfExporting}
            className="px-3.5 py-2 rounded-lg bg-[#00CFA3] text-black text-xs font-semibold disabled:opacity-40 flex items-center gap-1"
          >
            <Check className="w-4 h-4" /> {isPdfExporting ? 'Saving...' : 'Save PDF'}
          </button>
        </div>

        <div className="bg-neutral-900 border-b border-neutral-800 px-3 py-2 flex items-center gap-2 overflow-x-auto no-scrollbar shrink-0">
          <button
            type="button"
            onClick={() => setPages((prev) => [...prev].reverse())}
            disabled={pages.length < 2}
            className="px-3 py-1.5 rounded-lg bg-neutral-800 hover:bg-neutral-700 disabled:opacity-40 text-xs font-medium flex items-center gap-1.5 whitespace-nowrap"
          >
            <ArrowUpDown className="w-3.5 h-3.5 text-[#00CFA3]" /> Reverse Order
          </button>
          <button
            type="button"
            onClick={downloadLongStitchedJpg}
            disabled={pages.length < 2}
            className="px-3 py-1.5 rounded-lg bg-neutral-800 hover:bg-neutral-700 disabled:opacity-40 text-xs font-medium flex items-center gap-1.5 whitespace-nowrap"
          >
            <ScrollText className="w-3.5 h-3.5 text-amber-400" /> Long Image
          </button>
          <button
            type="button"
            onClick={() => createA4CollageFromCurrentPages(pages.length >= 3 ? 'COLLAGE_4' : 'COLLAGE_2')}
            disabled={pages.length < 2}
            className="px-3 py-1.5 rounded-lg bg-neutral-800 hover:bg-neutral-700 disabled:opacity-40 text-xs font-medium flex items-center gap-1.5 whitespace-nowrap"
          >
            <Grid2X2 className="w-3.5 h-3.5 text-emerald-400" /> A4 Collage
          </button>
          <button
            type="button"
            onClick={() => setShowPdfOptionsModal(true)}
            className="px-3 py-1.5 rounded-lg bg-neutral-800 hover:bg-neutral-700 text-xs font-medium flex items-center gap-1.5 whitespace-nowrap"
          >
            <Lock className="w-3.5 h-3.5 text-[#00CFA3]" /> PDF Lock
          </button>
          <button
            type="button"
            onClick={() => imageInputRef.current?.click()}
            className="px-3 py-1.5 rounded-lg bg-neutral-800 hover:bg-neutral-700 text-xs font-medium flex items-center gap-1.5 whitespace-nowrap"
          >
            <ImagePlus className="w-3.5 h-3.5 text-sky-400" /> Add Images
          </button>
          <button
            type="button"
            onClick={() => fileInputRef.current?.click()}
            className="px-3 py-1.5 rounded-lg bg-neutral-800 hover:bg-neutral-700 text-xs font-medium flex items-center gap-1.5 whitespace-nowrap"
          >
            <FileUp className="w-3.5 h-3.5 text-violet-400" /> Add PDF
          </button>
          <button
            type="button"
            onClick={() => {
              setScanMode('Batch');
              setViewState('CAMERA');
            }}
            className="px-3 py-1.5 rounded-lg bg-neutral-800 hover:bg-neutral-700 text-xs font-medium flex items-center gap-1.5 whitespace-nowrap"
          >
            <Camera className="w-3.5 h-3.5 text-[#00CFA3]" /> Scan Page
          </button>
        </div>

        <div className="flex-1 overflow-y-auto p-3">
          {pages.length === 0 ? (
            <div className="py-16 text-center space-y-3">
              <Layers className="w-10 h-10 text-neutral-500 mx-auto" />
              <p className="text-sm text-neutral-300">No pages loaded yet</p>
              <button
                type="button"
                onClick={() => fileInputRef.current?.click()}
                className="px-4 py-2 rounded-lg bg-[#00CFA3] text-black text-xs font-semibold"
              >
                Import PDF or Images
              </button>
            </div>
          ) : (
            <div className="grid grid-cols-2 sm:grid-cols-3 gap-3">
              {pages.map((p, idx) => (
                <div
                  key={p.id}
                  className="rounded-xl bg-neutral-900 border border-neutral-800 overflow-hidden flex flex-col"
                >
                  <div
                    onClick={() => {
                      setActivePageIndex(idx);
                      setViewState('STUDIO');
                    }}
                    className="relative aspect-[3/4] bg-neutral-950 flex items-center justify-center p-1.5 cursor-pointer"
                  >
                    <img src={p.processedDataUrl} alt={p.label} className="w-full h-full object-contain" />
                    <span className="absolute top-1.5 left-1.5 px-2 py-0.5 rounded-md bg-black/80 text-[11px] font-bold text-[#00CFA3] tabular-nums">
                      #{idx + 1}
                    </span>
                  </div>
                  <div className="flex items-center justify-between px-1 py-1 bg-neutral-950 border-t border-neutral-800">
                    <button
                      type="button"
                      disabled={idx === 0}
                      onClick={() => movePage(idx, idx - 1)}
                      className="p-1.5 rounded hover:bg-neutral-800 disabled:opacity-30 text-[#00CFA3]"
                      aria-label="Move page earlier"
                    >
                      <ArrowLeft className="w-3.5 h-3.5" />
                    </button>
                    <button
                      type="button"
                      onClick={() => updatePageTransformAt(idx, p.filter, (p.rotation + 90) % 360)}
                      className="p-1.5 rounded hover:bg-neutral-800 text-sky-400"
                      aria-label="Rotate page"
                    >
                      <RotateCw className="w-3.5 h-3.5" />
                    </button>
                    <button
                      type="button"
                      onClick={() => {
                        const filtered = pages.filter((_, i) => i !== idx);
                        setPages(filtered);
                        if (activePageIndex >= filtered.length) {
                          setActivePageIndex(Math.max(0, filtered.length - 1));
                        }
                      }}
                      className="p-1.5 rounded hover:bg-neutral-800 text-rose-400"
                      aria-label="Delete page"
                    >
                      <Trash2 className="w-3.5 h-3.5" />
                    </button>
                    <button
                      type="button"
                      disabled={idx === pages.length - 1}
                      onClick={() => movePage(idx, idx + 1)}
                      className="p-1.5 rounded hover:bg-neutral-800 disabled:opacity-30 text-[#00CFA3]"
                      aria-label="Move page later"
                    >
                      <ArrowRight className="w-3.5 h-3.5" />
                    </button>
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>
      </div>
    );
  }

  // ===========================================================================
  // 6. POST-CAPTURE STUDIO (Filters, Tools, Multi-Page & PDF Export)
  // ===========================================================================
  if (viewState === 'STUDIO' && pages.length > 0) {
    const activePage = pages[activePageIndex] || pages[0];
    return (
      <div className="flex-1 flex flex-col bg-black text-white overflow-hidden">
        {hiddenInputs}
        {ocrWordModalElement}

        {/* Studio Header */}
        <div className="h-13 px-2 flex items-center justify-between bg-black border-b border-neutral-900 shrink-0">
          <button
            type="button"
            onClick={() => setViewState('CAMERA')}
            className="min-w-[44px] min-h-[44px] flex items-center justify-center rounded-full hover:bg-neutral-900"
            aria-label="Back to Camera"
          >
            <ArrowLeft className="w-5 h-5" />
          </button>
          <input
            type="text"
            value={docTitle}
            onChange={(e) => setDocTitle(e.target.value)}
            className="flex-1 mx-2 bg-neutral-900 border border-neutral-800 rounded-lg px-2.5 py-1.5 text-xs font-medium text-white text-center truncate focus:outline-none focus:border-[#00CFA3]"
          />
          <button
            type="button"
            onClick={() => exportPagesPdf(pages, docTitle)}
            className="px-3.5 py-2 rounded-lg bg-[#00CFA3] text-black text-xs font-semibold flex items-center gap-1.5 shrink-0"
          >
            <Check className="w-4 h-4" /> Save PDF
          </button>
        </div>

        {/* Document Preview (with optional Security Watermark & Page Number overlay) */}
        <div className="relative flex-1 flex items-center justify-center p-4 bg-neutral-950 overflow-hidden">
          <div className="relative inline-flex items-center justify-center max-w-full max-h-full">
            <img
              src={isComparingOriginal ? activePage.rawDataUrl : activePage.processedDataUrl}
              alt={activePage.label}
              className="max-w-full max-h-[60vh] object-contain rounded-lg shadow-2xl border border-neutral-800"
            />
            {watermark.enabled && watermark.text.trim() && (
              <div
                style={{ opacity: watermark.opacity, color: watermark.color }}
                className="pointer-events-none absolute inset-0 flex items-center justify-center overflow-hidden select-none"
              >
                <span className="-rotate-25 text-2xl sm:text-3xl font-extrabold tracking-widest uppercase">
                  {watermark.text}
                </span>
              </div>
            )}
            {watermark.showPageNumber && (
              <div className="pointer-events-none absolute bottom-2 right-2 px-2 py-0.5 rounded bg-neutral-900/80 text-[10px] font-semibold text-white">
                Page {activePageIndex + 1} of {pages.length}
              </div>
            )}
          </div>
          <button
            type="button"
            onClick={() => setIsComparingOriginal((c) => !c)}
            className={`absolute bottom-3 right-3 px-2.5 py-1 rounded-full text-[11px] font-medium flex items-center gap-1 ${
              isComparingOriginal ? 'bg-[#00CFA3] text-black' : 'bg-black/75 text-neutral-200 border border-neutral-700'
            }`}
          >
            <Eye className="w-3.5 h-3.5" />
            {isComparingOriginal ? 'Original' : 'Compare'}
          </button>
        </div>

        {/* Batch Page Thumbnails if >1 */}
        {pages.length > 1 && (
          <div className="px-3 py-2 bg-neutral-950 border-t border-neutral-900 flex items-center gap-2 overflow-x-auto">
            {pages.map((p, idx) => (
              <button
                key={p.id}
                type="button"
                onClick={() => setActivePageIndex(idx)}
                className={`relative shrink-0 rounded-md overflow-hidden border-2 transition ${
                  idx === activePageIndex ? 'border-[#00CFA3]' : 'border-neutral-800 opacity-70'
                }`}
              >
                <img src={p.processedDataUrl} alt={p.label} className="w-11 h-14 object-cover" />
                <span className="absolute bottom-0 right-0 bg-black/80 text-[9px] px-1 font-mono tabular-nums">
                  {idx + 1}
                </span>
              </button>
            ))}
          </div>
        )}

        {/* Filter & Complete Tool Action Strip */}
        <div className="bg-black border-t border-neutral-900 px-3 pt-2.5 pb-4 space-y-2.5 shrink-0">
          <div className="flex items-center justify-start sm:justify-center gap-2 overflow-x-auto no-scrollbar">
            {(
              [
                { id: 'ORIGINAL', label: 'Original' },
                { id: 'MAGIC', label: 'Magic Color' },
                { id: 'TEST_PAPER', label: 'Test Paper' },
                { id: 'WHITEBOARD', label: 'Whiteboard' },
                { id: 'DE_MOIRE', label: 'De-Moiré' },
                { id: 'BW', label: 'B&W Clear' },
                { id: 'GRAYSCALE', label: 'Grayscale' },
              ] as { id: FilterPreset; label: string }[]
            ).map((f) => (
              <button
                key={f.id}
                type="button"
                onClick={() => updatePageTransformAt(activePageIndex, f.id, activePage.rotation)}
                className={`px-3 py-1.5 rounded-lg text-xs font-medium whitespace-nowrap transition ${
                  activePage.filter === f.id
                    ? 'bg-[#00CFA3] text-black font-semibold'
                    : 'bg-neutral-900 text-neutral-300 hover:bg-neutral-800'
                }`}
              >
                {f.label}
              </button>
            ))}
          </div>

          <div className="flex items-center gap-2 overflow-x-auto no-scrollbar pb-1">
            {[
              {
                label: 'Add Page',
                icon: Camera,
                onClick: () => {
                  setScanMode('Batch');
                  setViewState('CAMERA');
                },
              },
              {
                label: `Reorder (${pages.length})`,
                icon: Layers,
                onClick: () => setViewState('REORDER'),
              },
              {
                label: 'Crop',
                icon: Crop,
                onClick: () => {
                  setPendingCropRawUrl(activePage.rawDataUrl);
                  setCropCorners(DEFAULT_CORNERS);
                  setCropPageTargetIndex(activePageIndex);
                  setViewState('CROP');
                },
              },
              {
                label: 'Rotate 90°',
                icon: RotateCw,
                onClick: () =>
                  updatePageTransformAt(activePageIndex, activePage.filter, (activePage.rotation + 90) % 360),
              },
              {
                label: 'Sign',
                icon: PenTool,
                onClick: () => openSignStudio(activePage.processedDataUrl, activePageIndex),
              },
              {
                label: 'Smart Erase',
                icon: Eraser,
                onClick: () => openEraseStudio(activePage.processedDataUrl, activePageIndex),
              },
              {
                label: 'Extract Text',
                icon: ScanText,
                onClick: () => runOcrOrWord(activePage.processedDataUrl, 'OCR', true),
              },
              {
                label: 'AI Translate',
                icon: Languages,
                onClick: () => runTranslateModal(activePage.processedDataUrl, 'Urdu'),
              },
              {
                label: 'AI Summary',
                icon: MessageSquare,
                onClick: () => runSummaryModal(activePage.processedDataUrl),
              },
              {
                label: 'Watermark',
                icon: Stamp,
                onClick: () => setShowWatermarkModal(true),
              },
              {
                label: 'PDF Options',
                icon: SlidersHorizontal,
                onClick: () => setShowPdfOptionsModal(true),
              },
              {
                label: 'Receipt AI',
                icon: Receipt,
                onClick: () => runReceiptModal(activePage.processedDataUrl),
              },
              {
                label: 'Decode QR',
                icon: QrCode,
                onClick: () => runQrScanModal(activePage.processedDataUrl),
              },
              {
                label: 'To Word',
                icon: FileType2,
                onClick: () => runOcrOrWord(activePage.processedDataUrl, 'WORD', true),
              },
              {
                label: 'To PPT',
                icon: Presentation,
                onClick: () => runPptModal(activePage.processedDataUrl),
              },
              {
                label: 'To Excel',
                icon: FileSpreadsheet,
                onClick: () => runExcelModal(activePage.processedDataUrl),
              },
              {
                label: 'Save JPG',
                icon: Download,
                onClick: downloadActiveJpg,
              },
            ].map((tool) => {
              const IconComp = tool.icon;
              return (
                <button
                  key={tool.label}
                  type="button"
                  onClick={tool.onClick}
                  className="px-3 py-2 rounded-xl bg-neutral-900 hover:bg-neutral-800 text-white text-[11px] font-medium flex flex-col items-center gap-1 shrink-0 min-w-[68px]"
                >
                  <IconComp className="w-4 h-4" />
                  <span className="whitespace-nowrap">{tool.label}</span>
                </button>
              );
            })}
            <button
              type="button"
              disabled={isPdfExporting}
              onClick={() => exportPagesPdf(pages, docTitle)}
              className="px-3.5 py-2 rounded-xl bg-[#00CFA3] text-black text-[11px] font-semibold flex flex-col items-center gap-1 shrink-0 min-w-[76px] disabled:opacity-40"
            >
              <FileText className="w-4 h-4" />
              <span className="whitespace-nowrap">{isPdfExporting ? 'Saving...' : 'Export PDF'}</span>
            </button>
          </div>
        </div>
      </div>
    );
  }

  // ===========================================================================
  // 7. MAIN LIVE EDGE CAMERA VIEWFINDER (Matches reference screenshot cleanly)
  // ===========================================================================
  const specialModeLabel =
    featureMode === 'ID Cards' && !idCardFrontUrl
      ? `${idTemplate} • Scan ${idTemplate === 'PASSPORT' ? 'Bio Page' : 'Front Side'}`
      : featureMode === 'A4 Collage'
      ? `A4 Collage • ${collageBuffer.length}/4 Scans Added`
      : featureMode === 'Receipt'
      ? 'Receipt AI • Extract Items & Expense Total'
      : featureMode === 'QR / Barcode'
      ? 'QR / Barcode • Point & Snap to Decode'
      : featureMode === 'Book'
      ? 'Book • Dewarp & Split 2-Page Spread'
      : featureMode === 'Test Paper'
      ? 'Test Paper • Auto-Remove Handwriting'
      : featureMode === 'Whiteboard'
      ? 'Whiteboard • Glare Kill & Marker Boost'
      : featureMode === 'Sign'
      ? 'Sign • Capture to E-Sign'
      : featureMode === 'Smart Erase'
      ? 'Smart Erase • Capture to Clean / Redact'
      : featureMode === 'Extract Text'
      ? 'Extract Text • Multi-Script OCR'
      : featureMode === 'To Word'
      ? 'To Word • Convert to .doc'
      : featureMode === 'To PPT'
      ? 'To PPT • Convert to .pptx Slides'
      : featureMode === 'To Excel'
      ? 'To Excel • Extract Table to .xlsx'
      : featureMode === 'Translate'
      ? 'AI Translate • Capture & Translate'
      : featureMode === 'AI Summary'
      ? 'AI Summary • Capture to Analyze'
      : null;

  return (
    <div className="flex-1 flex flex-col bg-black text-white overflow-hidden select-none relative">
      {hiddenInputs}
      {ocrWordModalElement}

      {/* 1. Minimal Top Black Camera Bar */}
      <div className="h-12 px-2 flex items-center justify-between bg-black shrink-0 relative z-30">
        <button
          type="button"
          onClick={() => {
            stopCamera();
            onBack();
          }}
          className="min-w-[44px] min-h-[44px] flex items-center justify-center text-white hover:bg-neutral-900 rounded-full transition"
          aria-label="Close Document Scanner"
        >
          <X className="w-6 h-6" strokeWidth={1.8} />
        </button>

        <div className="flex items-center gap-1">
          <button
            type="button"
            onClick={toggleFlash}
            className="min-w-[42px] min-h-[42px] flex items-center justify-center rounded-full hover:bg-neutral-900 transition"
            aria-label="Toggle Flash"
            title="Flash"
          >
            {flashOn ? (
              <Zap className="w-5 h-5 text-amber-400" />
            ) : (
              <ZapOff className="w-5 h-5 text-white" />
            )}
          </button>

          <button
            type="button"
            onClick={handleAutoEdgeToggle}
            className="min-w-[42px] min-h-[42px] flex items-center justify-center rounded-full hover:bg-neutral-900 transition"
            aria-label="Toggle Auto Edge"
            title="Auto Edge & Enhance"
          >
            <Sparkles
              className={`w-5 h-5 ${autoEdgeOn ? 'text-[#00CFA3]' : 'text-neutral-500'}`}
            />
          </button>

          <button
            type="button"
            onClick={() => {
              const next = !hdEnabled;
              setHdEnabled(next);
              showToast(next ? 'HD Mode Enabled' : 'Standard Quality');
            }}
            className="min-w-[42px] min-h-[42px] flex items-center justify-center rounded-full hover:bg-neutral-900 transition"
            aria-label="Toggle HD"
            title="HD Resolution"
          >
            <span
              className={`px-1.5 py-0.5 rounded-[4px] border-[1.5px] text-[10px] font-extrabold leading-none tracking-tight ${
                hdEnabled
                  ? 'bg-white text-black border-white'
                  : 'bg-transparent text-white border-white/80'
              }`}
            >
              HD
            </span>
          </button>

          <div className="relative">
            <button
              type="button"
              onClick={() => setShowMoreMenu((s) => !s)}
              className="min-w-[42px] min-h-[42px] flex items-center justify-center rounded-full hover:bg-neutral-900 transition"
              aria-label="More Camera Options"
              title="More Options"
            >
              <MoreVertical className="w-5 h-5 text-white" />
            </button>

            {showMoreMenu && (
              <>
                <div
                  className="fixed inset-0 z-40"
                  onClick={() => setShowMoreMenu(false)}
                />
                <div className="absolute right-1 top-11 z-50 w-48 rounded-xl bg-neutral-900 border border-neutral-800 shadow-2xl py-1.5 text-xs">
                  <button
                    type="button"
                    onClick={() => {
                      setShowMoreMenu(false);
                      setViewState('LIBRARY');
                    }}
                    className="w-full px-3.5 py-2.5 text-left flex items-center gap-2.5 hover:bg-neutral-800 text-white"
                  >
                    <FolderOpen className="w-4 h-4 text-[#00CFA3]" />
                    <span>Doc Library ({savedDocs.length})</span>
                  </button>
                  <button
                    type="button"
                    onClick={() => {
                      setShowMoreMenu(false);
                      setShowGrid((g) => !g);
                    }}
                    className="w-full px-3.5 py-2.5 text-left flex items-center gap-2.5 hover:bg-neutral-800 text-white"
                  >
                    <Grid3X3 className="w-4 h-4 text-neutral-300" />
                    <span>{showGrid ? 'Hide Grid' : 'Show Grid'}</span>
                  </button>
                  <button
                    type="button"
                    onClick={() => {
                      setShowMoreMenu(false);
                      setCorners({
                        tl: { x: 0.01, y: 0.01 },
                        tr: { x: 0.99, y: 0.01 },
                        br: { x: 0.99, y: 0.99 },
                        bl: { x: 0.01, y: 0.99 },
                      });
                    }}
                    className="w-full px-3.5 py-2.5 text-left flex items-center gap-2.5 hover:bg-neutral-800 text-white"
                  >
                    <Maximize2 className="w-4 h-4 text-neutral-300" />
                    <span>Full Frame</span>
                  </button>
                  <button
                    type="button"
                    onClick={() => {
                      setShowMoreMenu(false);
                      setCorners(DEFAULT_CORNERS);
                    }}
                    className="w-full px-3.5 py-2.5 text-left flex items-center gap-2.5 hover:bg-neutral-800 text-white"
                  >
                    <RefreshCw className="w-4 h-4 text-neutral-300" />
                    <span>Reset Edges</span>
                  </button>
                </div>
              </>
            )}
          </div>
        </div>
      </div>

      {/* 2. Large Spacious Viewfinder */}
      <div
        ref={viewfinderRef}
        onPointerMove={handleCornerPointerMove}
        onPointerUp={() => setDraggingCorner(null)}
        onPointerLeave={() => setDraggingCorner(null)}
        className="relative flex-1 bg-neutral-950 overflow-hidden touch-none"
      >
        <video
          ref={videoRef}
          autoPlay
          playsInline
          muted
          className={`w-full h-full object-cover ${cameraActive ? 'block' : 'hidden'}`}
        />
        {!cameraActive && (
          <img
            src={fallbackImageUrl}
            alt="Document Scanner Viewfinder"
            className="w-full h-full object-cover"
          />
        )}

        {/* Crisp Teal Edge Detection Polygon Overlay */}
        <svg
          viewBox="0 0 100 100"
          preserveAspectRatio="none"
          className="absolute inset-0 w-full h-full pointer-events-none"
        >
          {showGrid && (
            <g stroke="rgba(255,255,255,0.22)" strokeWidth="0.25">
              <line x1="33.33" y1="0" x2="33.33" y2="100" />
              <line x1="66.66" y1="0" x2="66.66" y2="100" />
              <line x1="0" y1="33.33" x2="100" y2="33.33" />
              <line x1="0" y1="66.66" x2="100" y2="66.66" />
            </g>
          )}
          <polygon
            points={`${corners.tl.x * 100},${corners.tl.y * 100} ${corners.tr.x * 100},${corners.tr.y * 100} ${corners.br.x * 100},${corners.br.y * 100} ${corners.bl.x * 100},${corners.bl.y * 100}`}
            fill="none"
            stroke="#00CFA3"
            strokeWidth="0.55"
            vectorEffect="non-scaling-stroke"
          />
        </svg>

        {/* Subtle Invisible Corner Drag Hitboxes */}
        {(['tl', 'tr', 'br', 'bl'] as (keyof CornerPoints)[]).map((key) => {
          const pt = corners[key];
          return (
            <div
              key={key}
              onPointerDown={(e) => {
                e.stopPropagation();
                setDraggingCorner(key);
              }}
              style={{
                left: `${pt.x * 100}%`,
                top: `${pt.y * 100}%`,
              }}
              className="absolute -translate-x-1/2 -translate-y-1/2 w-11 h-11 flex items-center justify-center cursor-move z-10"
            >
              {draggingCorner === key && (
                <div className="w-4 h-4 rounded-full bg-[#00CFA3] border-2 border-white shadow" />
              )}
            </div>
          );
        })}

        {/* Compact top guidance pill ONLY when non-Scan mode is active */}
        {specialModeLabel && (
          <div className="absolute top-3 left-1/2 -translate-x-1/2 z-20 px-3 py-1 rounded-full bg-black/65 border border-[#00CFA3]/55 text-[#00CFA3] text-[11px] font-semibold whitespace-nowrap">
            {specialModeLabel}
          </div>
        )}

        {/* ID Card Template Switcher Pill + Finish A4 Collage when active */}
        {featureMode === 'ID Cards' && !idCardFrontUrl && (
          <div className="absolute top-11 left-1/2 -translate-x-1/2 z-20 flex items-center gap-1 p-0.5 rounded-full bg-black/75 border border-neutral-700 text-[10px]">
            {(['CNIC', 'PASSPORT', 'LICENSE'] as const).map((tpl) => (
              <button
                key={tpl}
                type="button"
                onClick={() => setIdTemplate(tpl)}
                className={`px-2.5 py-0.5 rounded-full font-medium whitespace-nowrap ${
                  idTemplate === tpl ? 'bg-[#00CFA3] text-black font-semibold' : 'text-neutral-300'
                }`}
              >
                {tpl === 'CNIC' ? 'CNIC' : tpl === 'PASSPORT' ? 'Passport' : 'License'}
              </button>
            ))}
          </div>
        )}

        {featureMode === 'A4 Collage' && collageBuffer.length > 0 && (
          <div className="absolute top-11 left-1/2 -translate-x-1/2 z-20 flex items-center gap-2 px-3 py-1 rounded-full bg-black/80 border border-[#00CFA3] text-[10px]">
            <span className="text-[#00CFA3] font-semibold">{collageBuffer.length} scan(s) ready</span>
            <button
              type="button"
              onClick={finishCollageSheet}
              className="px-2 py-0.5 rounded-full bg-[#00CFA3] text-black font-bold"
            >
              Build A4 Sheet
            </button>
            <button
              type="button"
              onClick={() => setCollageBuffer([])}
              className="text-neutral-300 hover:text-white"
            >
              Clear
            </button>
          </div>
        )}

        {/* ID Card Step 2 Mini Preview Badge */}
        {featureMode === 'ID Cards' && idCardFrontUrl && (
          <div className="absolute top-3 right-3 z-20 rounded-xl bg-black/80 border border-[#00CFA3] p-2 flex flex-col items-center gap-1.5">
            <span className="text-[10px] font-bold text-[#00CFA3]">Front Saved • Scan Back</span>
            <img
              src={idCardFrontUrl}
              alt="Front side"
              className="w-16 h-10 object-cover rounded border border-neutral-700"
            />
            <div className="flex items-center gap-1">
              <button
                type="button"
                onClick={finishSingleSideIdCard}
                className="px-2 py-0.5 rounded bg-[#00CFA3] text-black text-[9px] font-bold"
              >
                Single-Side
              </button>
              <button
                type="button"
                onClick={() => setIdCardFrontUrl(null)}
                className="px-2 py-0.5 rounded bg-neutral-700 text-neutral-200 text-[9px]"
              >
                Reset
              </button>
            </div>
          </div>
        )}

        {/* Sleek [ Single | Batch ] Toggle Pill centered at bottom inside viewfinder */}
        <div className="absolute bottom-3.5 left-1/2 -translate-x-1/2 z-20 flex items-center p-0.5 rounded-full bg-neutral-900/80 backdrop-blur-sm">
          <button
            type="button"
            onClick={() => setScanMode('Single')}
            className={`px-4 py-1 rounded-full text-xs font-medium transition whitespace-nowrap ${
              scanMode === 'Single'
                ? 'bg-[#7B7F84] text-white'
                : 'text-neutral-200 hover:text-white'
            }`}
          >
            Single
          </button>
          <button
            type="button"
            onClick={() => setScanMode('Batch')}
            className={`px-4 py-1 rounded-full text-xs font-medium transition whitespace-nowrap ${
              scanMode === 'Batch'
                ? 'bg-[#7B7F84] text-white'
                : 'text-neutral-200 hover:text-white'
            }`}
          >
            {pages.length > 0 && scanMode === 'Batch' ? `Batch (${pages.length})` : 'Batch'}
          </button>
        </div>

        {/* Bottom Seam Line & Mint Pointer Notch */}
        <div className="absolute bottom-0 inset-x-0 h-[2px] bg-[#00CFA3] pointer-events-none" />
        <div className="absolute bottom-[2px] left-1/2 -translate-x-1/2 w-3.5 h-1 rounded-t-sm bg-[#00CFA3] pointer-events-none" />
      </div>

      {/* 3. Clean Black Bottom Area (Mode Strip + Shutter Action Row — NO Footer Menu) */}
      <div className="bg-black pt-2 pb-6 px-3 shrink-0">
        {/* Mode Strip */}
        <div className="flex items-center justify-start sm:justify-center gap-5 overflow-x-auto no-scrollbar px-2">
          {MODE_LIST.map((mode) => {
            const active = featureMode === mode;
            return (
              <button
                key={mode}
                type="button"
                onClick={() => setFeatureMode(mode)}
                className={`py-1 text-[13px] whitespace-nowrap shrink-0 transition ${
                  active
                    ? 'text-[#00CFA3] font-semibold'
                    : 'text-neutral-300 hover:text-white font-normal'
                }`}
              >
                {mode}
              </button>
            );
          })}
        </div>

        {/* Review Batch Pill only when multi-page batch captures exist */}
        {scanMode === 'Batch' && pages.length > 0 && (
          <div className="flex justify-center mt-2">
            <button
              type="button"
              onClick={() => setViewState('REORDER')}
              className="px-3.5 py-1 rounded-full bg-[#00CFA3] text-black text-xs font-semibold flex items-center gap-1.5"
            >
              <Layers className="w-3.5 h-3.5" />
              Review {pages.length} Page{pages.length > 1 ? 's' : ''} & Export
            </button>
          </div>
        )}

        {/* Shutter Row: All Features | Shutter | Import Images + Import Files */}
        <div className="mt-5 grid grid-cols-[1fr_auto_1fr] items-center px-2">
          <div className="flex justify-center">
            <button
              type="button"
              onClick={() => setShowAllFeatures(true)}
              className="min-w-[56px] min-h-[48px] flex flex-col items-center justify-center gap-1 text-white hover:opacity-80 transition"
            >
              <LayoutGrid className="w-6 h-6" strokeWidth={1.8} />
              <span className="text-[10.5px] font-normal whitespace-nowrap">All Features</span>
            </button>
          </div>

          <button
            type="button"
            onClick={captureFromViewfinder}
            aria-label="Capture Document"
            className="w-[70px] h-[70px] rounded-full border-[3px] border-[#00CFA3] p-[5px] flex items-center justify-center active:scale-95 transition-transform"
          >
            <div className="w-full h-full rounded-full bg-neutral-100" />
          </button>

          <div className="flex items-start justify-evenly">
            <button
              type="button"
              onClick={() => imageInputRef.current?.click()}
              className="min-w-[52px] min-h-[48px] flex flex-col items-center justify-center gap-1 text-white hover:opacity-80 transition"
            >
              <ImagePlus className="w-5 h-5" strokeWidth={1.7} />
              <span className="text-[10px] leading-tight text-center">
                Import
                <br />
                Images
              </span>
            </button>
            <button
              type="button"
              onClick={() => fileInputRef.current?.click()}
              className="min-w-[52px] min-h-[48px] flex flex-col items-center justify-center gap-1 text-white hover:opacity-80 transition"
            >
              <FileUp className="w-5 h-5" strokeWidth={1.7} />
              <span className="text-[10px] leading-tight text-center">
                Import
                <br />
                Files
              </span>
            </button>
          </div>
        </div>
      </div>

      {/* All Features Bottom Sheet Modal */}
      {showAllFeatures && (
        <div
          className="fixed inset-0 z-50 bg-black/70 backdrop-blur-xs flex items-end justify-center"
          onClick={() => setShowAllFeatures(false)}
        >
          <div
            className="w-full max-w-md bg-neutral-900 border-t border-neutral-800 rounded-t-3xl p-4 pb-7 space-y-3"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="w-10 h-1 bg-neutral-700 rounded-full mx-auto" />
            <div className="flex items-center justify-between">
              <h3 className="text-sm font-semibold text-white">Document Scanner Features</h3>
              <button
                type="button"
                onClick={() => setShowAllFeatures(false)}
                className="p-1.5 rounded-full hover:bg-neutral-800 text-neutral-400"
              >
                <X className="w-4 h-4" />
              </button>
            </div>
            <div className="grid grid-cols-1 gap-2 max-h-[60vh] overflow-y-auto">
              {FEATURE_DESCRIPTIONS.map((item) => {
                const IconComp = item.icon;
                const active = item.mode === featureMode;
                return (
                  <button
                    key={item.mode}
                    type="button"
                    onClick={() => {
                      setShowAllFeatures(false);
                      if (item.mode === 'Reorder Pages') {
                        if (pages.length > 0) {
                          setViewState('REORDER');
                        } else {
                          fileInputRef.current?.click();
                        }
                      } else {
                        setFeatureMode(item.mode);
                        showToast(`${item.title} mode active`);
                      }
                    }}
                    className={`w-full p-3 rounded-xl flex items-center gap-3 text-left border transition ${
                      active
                        ? 'bg-[#00CFA3]/15 border-[#00CFA3]/60 text-white'
                        : 'bg-neutral-800/60 border-neutral-800 text-neutral-200 hover:bg-neutral-800'
                    }`}
                  >
                    <div
                      className={`w-9 h-9 rounded-full flex items-center justify-center shrink-0 ${
                        active ? 'bg-[#00CFA3] text-black' : 'bg-neutral-700 text-white'
                      }`}
                    >
                      <IconComp className="w-4 h-4" />
                    </div>
                    <div className="min-w-0 flex-1">
                      <div className="text-xs font-semibold">{item.title}</div>
                      <div className="text-[11px] text-neutral-400 truncate">{item.desc}</div>
                    </div>
                  </button>
                );
              })}
            </div>
          </div>
        </div>
      )}
    </div>
  );
};

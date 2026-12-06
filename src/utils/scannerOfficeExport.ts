import JSZip from 'jszip';
import { jsPDF } from 'jspdf';
import { PDFDocument } from 'pdf-lib';
import {
  applySecurityWatermarkAndPageNum,
  type WatermarkOptions,
} from './scannerProcessing';

export interface SlideOutlineItem {
  title: string;
  bullets: string[];
  imageDataUrl?: string;
}

export interface ReceiptLineItem {
  name: string;
  qty: string;
  price: string;
}

export interface ReceiptParseResult {
  merchant: string;
  date: string;
  currency: string;
  category: string;
  subtotal: string;
  tax: string;
  total: string;
  items: ReceiptLineItem[];
}

export interface ScannerAiResponse {
  text?: string;
  sheetName?: string;
  rows?: string[][];
  slides?: Array<{ title: string; bullets: string[] }>;
  receipt?: ReceiptParseResult;
  error?: string;
}

function escapeXml(str: string): string {
  return str
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&apos;');
}

export async function callScannerAiApi(payload: {
  action: 'ocr' | 'translate' | 'summarize' | 'table' | 'slides' | 'receipt';
  imageDataUrl?: string;
  extraImages?: string[];
  text?: string;
  sourceLanguage?: string;
  targetLanguage?: string;
  question?: string;
}): Promise<ScannerAiResponse> {
  const res = await fetch('/api/scanner/ai', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload),
  });
  const data = (await res.json().catch(() => ({}))) as ScannerAiResponse;
  if (!res.ok) {
    throw new Error(data.error || `AI request failed (${res.status})`);
  }
  return data;
}

function dataUrlToUint8Array(dataUrl: string): Uint8Array | null {
  const match = dataUrl.match(/^data:image\/[^;]+;base64,(.+)$/s);
  if (!match) return null;
  const binary = atob(match[1]);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) {
    bytes[i] = binary.charCodeAt(i);
  }
  return bytes;
}

/**
 * Generates an authentic OpenXML PowerPoint (.pptx) presentation embedding
 * extracted slide headings, bullet points, and the scanned page image(s).
 */
export async function exportToPptxBlob(
  docTitle: string,
  slides: SlideOutlineItem[]
): Promise<Blob> {
  const safeSlides =
    slides.length > 0
      ? slides
      : [{ title: docTitle || 'Scanned Presentation', bullets: ['Captured with Hikmahscanner HD'] }];

  const zip = new JSZip();

  const slideOverrideTags = safeSlides
    .map(
      (_, i) =>
        `  <Override PartName="/ppt/slides/slide${i + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slide+xml"/>`
    )
    .join('\n');

  zip.file(
    '[Content_Types].xml',
    `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/contenttypes">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Default Extension="jpg" ContentType="image/jpeg"/>
  <Default Extension="jpeg" ContentType="image/jpeg"/>
  <Override PartName="/ppt/presentation.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.presentation.main+xml"/>
  <Override PartName="/ppt/slideMasters/slideMaster1.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slideMaster+xml"/>
  <Override PartName="/ppt/slideLayouts/slideLayout1.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slideLayout+xml"/>
  <Override PartName="/ppt/theme/theme1.xml" ContentType="application/vnd.openxmlformats-officedocument.theme+xml"/>
${slideOverrideTags}
</Types>`
  );

  zip.file(
    '_rels/.rels',
    `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="ppt/presentation.xml"/>
</Relationships>`
  );

  const presRels = safeSlides
    .map(
      (_, i) =>
        `  <Relationship Id="rIdSlide${i + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slide" Target="slides/slide${i + 1}.xml"/>`
    )
    .join('\n');

  zip.file(
    'ppt/_rels/presentation.xml.rels',
    `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rIdMaster1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideMaster" Target="slideMasters/slideMaster1.xml"/>
  <Relationship Id="rIdTheme1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/theme" Target="theme/theme1.xml"/>
${presRels}
</Relationships>`
  );

  const sldIdEntries = safeSlides
    .map((_, i) => `    <p:sldId id="${256 + i}" r:id="rIdSlide${i + 1}"/>`)
    .join('\n');

  zip.file(
    'ppt/presentation.xml',
    `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<p:presentation xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
  <p:sldMasterIdLst><p:sldMasterId id="2147483648" r:id="rIdMaster1"/></p:sldMasterIdLst>
  <p:sldIdLst>
${sldIdEntries}
  </p:sldIdLst>
  <p:sldSz cx="12192000" cy="6858000"/>
  <p:notesSz cx="6858000" cy="9144000"/>
</p:presentation>`
  );

  zip.file(
    'ppt/theme/theme1.xml',
    `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<a:theme xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" name="HikmahscannerTheme">
  <a:themeElements>
    <a:clrScheme name="Default">
      <a:dk1><a:srgbClr val="0F172A"/></a:dk1>
      <a:lt1><a:srgbClr val="FFFFFF"/></a:lt1>
      <a:dk2><a:srgbClr val="1E293B"/></a:dk2>
      <a:lt2><a:srgbClr val="F8FAFC"/></a:lt2>
      <a:accent1><a:srgbClr val="00CFA3"/></a:accent1>
      <a:accent2><a:srgbClr val="0284C7"/></a:accent2>
      <a:accent3><a:srgbClr val="10B981"/></a:accent3>
      <a:accent4><a:srgbClr val="F59E0B"/></a:accent4>
      <a:accent5><a:srgbClr val="6366F1"/></a:accent5>
      <a:accent6><a:srgbClr val="EC4899"/></a:accent6>
      <a:hlink><a:srgbClr val="0284C7"/></a:hlink>
      <a:folHlink><a:srgbClr val="6366F1"/></a:folHlink>
    </a:clrScheme>
    <a:fontScheme name="Default">
      <a:majorFont><a:latin typeface="Calibri"/><a:ea typeface=""/><a:cs typeface=""/></a:majorFont>
      <a:minorFont><a:latin typeface="Calibri"/><a:ea typeface=""/><a:cs typeface=""/></a:minorFont>
    </a:fontScheme>
    <a:fmtScheme name="Default">
      <a:fillStyleLst><a:solidFill><a:schemeClr val="phClr"/></a:solidFill><a:solidFill><a:schemeClr val="phClr"/></a:solidFill><a:solidFill><a:schemeClr val="phClr"/></a:solidFill></a:fillStyleLst>
      <a:lnStyleLst><a:ln w="9525"><a:solidFill><a:schemeClr val="phClr"/></a:solidFill></a:ln><a:ln w="9525"><a:solidFill><a:schemeClr val="phClr"/></a:solidFill></a:ln><a:ln w="9525"><a:solidFill><a:schemeClr val="phClr"/></a:solidFill></a:ln></a:lnStyleLst>
      <a:effectStyleLst><a:effectStyle><a:effectLst/></a:effectStyle><a:effectStyle><a:effectLst/></a:effectStyle><a:effectStyle><a:effectLst/></a:effectStyle></a:effectStyleLst>
      <a:bgFillStyleLst><a:solidFill><a:schemeClr val="phClr"/></a:solidFill><a:solidFill><a:schemeClr val="phClr"/></a:solidFill><a:solidFill><a:schemeClr val="phClr"/></a:solidFill></a:bgFillStyleLst>
    </a:fmtScheme>
  </a:themeElements>
</a:theme>`
  );

  zip.file(
    'ppt/slideMasters/slideMaster1.xml',
    `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<p:sldMaster xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
  <p:cSld><p:spTree><p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr><a:xfrm><a:off x="0" y="0"/><a:ext cx="0" cy="0"/><a:chOff x="0" y="0"/><a:chExt cx="0" cy="0"/></a:xfrm></p:grpSpPr></p:spTree></p:cSld>
  <p:clrMap bg1="lt1" tx1="dk1" bg2="lt2" tx2="dk2" accent1="accent1" accent2="accent2" accent3="accent3" accent4="accent4" accent5="accent5" accent6="accent6" hlink="hlink" folHlink="folHlink"/>
  <p:sldLayoutIdLst><p:sldLayoutId id="2147483649" r:id="rId1"/></p:sldLayoutIdLst>
</p:sldMaster>`
  );

  zip.file(
    'ppt/slideMasters/_rels/slideMaster1.xml.rels',
    `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout" Target="../slideLayouts/slideLayout1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/theme" Target="../theme/theme1.xml"/>
</Relationships>`
  );

  zip.file(
    'ppt/slideLayouts/slideLayout1.xml',
    `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<p:sldLayout xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main" type="blank" preserve="1">
  <p:cSld name="Blank"><p:spTree><p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr><a:xfrm><a:off x="0" y="0"/><a:ext cx="0" cy="0"/><a:chOff x="0" y="0"/><a:chExt cx="0" cy="0"/></a:xfrm></p:grpSpPr></p:spTree></p:cSld>
</p:sldLayout>`
  );

  zip.file(
    'ppt/slideLayouts/_rels/slideLayout1.xml.rels',
    `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideMaster" Target="../slideMasters/slideMaster1.xml"/>
</Relationships>`
  );

  for (let i = 0; i < safeSlides.length; i++) {
    const slide = safeSlides[i];
    const slideNum = i + 1;
    const imgBytes = slide.imageDataUrl ? dataUrlToUint8Array(slide.imageDataUrl) : null;
    if (imgBytes) {
      zip.file(`ppt/media/image${slideNum}.jpg`, imgBytes);
    }

    const slideRelExtra = imgBytes
      ? `\n  <Relationship Id="rIdImg" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="../media/image${slideNum}.jpg"/>`
      : '';

    zip.file(
      `ppt/slides/_rels/slide${slideNum}.xml.rels`,
      `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rIdLayout" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout" Target="../slideLayouts/slideLayout1.xml"/>${slideRelExtra}
</Relationships>`
    );

    const bulletsParagraphs = (slide.bullets.length > 0 ? slide.bullets : ['Scanned Document Content'])
      .map(
        (b) => `        <a:p>
          <a:pPr marL="228600" indent="-228600"><a:buChar char="•"/></a:pPr>
          <a:r><a:rPr lang="en-US" sz="1800"><a:solidFill><a:srgbClr val="1E293B"/></a:solidFill></a:rPr><a:t>${escapeXml(b)}</a:t></a:r>
        </a:p>`
      )
      .join('\n');

    const textWidthCx = imgBytes ? 6400000 : 10900000;
    const imageXml = imgBytes
      ? `      <p:pic>
        <p:nvPicPr><p:cNvPr id="4" name="ScanPreview"/><p:cNvPicPr><a:picLocks noChangeAspect="1"/></p:cNvPicPr><p:nvPr/></p:nvPicPr>
        <p:blipFill><a:blip r:embed="rIdImg"/><a:stretch><a:fillRect/></a:stretch></p:blipFill>
        <p:spPr>
          <a:xfrm><a:off x="7300000" y="1350000"/><a:ext cx="4200000" cy="4950000"/></a:xfrm>
          <a:prstGeom prst="rect"><a:avLst/></a:prstGeom>
        </p:spPr>
      </p:pic>`
      : '';

    zip.file(
      `ppt/slides/slide${slideNum}.xml`,
      `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<p:sld xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
  <p:cSld>
    <p:spTree>
      <p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr>
      <p:grpSpPr><a:xfrm><a:off x="0" y="0"/><a:ext cx="0" cy="0"/><a:chOff x="0" y="0"/><a:chExt cx="0" cy="0"/></a:xfrm></p:grpSpPr>
      <p:sp>
        <p:nvSpPr><p:cNvPr id="2" name="SlideTitle"/><p:cNvSpPr><a:spLocks noGrp="1"/></p:cNvSpPr><p:nvPr/></p:nvSpPr>
        <p:spPr><a:xfrm><a:off x="600000" y="420000"/><a:ext cx="10900000" cy="760000"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom></p:spPr>
        <p:txBody>
          <a:bodyPr/><a:lstStyle/>
          <a:p><a:r><a:rPr lang="en-US" sz="2800" b="1"><a:solidFill><a:srgbClr val="0F172A"/></a:solidFill></a:rPr><a:t>${escapeXml(slide.title)}</a:t></a:r></a:p>
        </p:txBody>
      </p:sp>
      <p:sp>
        <p:nvSpPr><p:cNvPr id="3" name="SlideBullets"/><p:cNvSpPr><a:spLocks noGrp="1"/></p:cNvSpPr><p:nvPr/></p:nvSpPr>
        <p:spPr><a:xfrm><a:off x="600000" y="1350000"/><a:ext cx="${textWidthCx}" cy="4950000"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom></p:spPr>
        <p:txBody>
          <a:bodyPr wrap="square"/><a:lstStyle/>
${bulletsParagraphs}
        </p:txBody>
      </p:sp>
${imageXml}
    </p:spTree>
  </p:cSld>
</p:sld>`
    );
  }

  return await zip.generateAsync({
    type: 'blob',
    mimeType: 'application/vnd.openxmlformats-officedocument.presentationml.presentation',
  });
}

function colLetter(colIdx: number): string {
  let letter = '';
  let n = colIdx + 1;
  while (n > 0) {
    const rem = (n - 1) % 26;
    letter = String.fromCharCode(65 + rem) + letter;
    n = Math.floor((n - 1) / 26);
  }
  return letter;
}

/**
 * Generates an authentic OpenXML Excel (.xlsx) spreadsheet with inline strings and clean styling.
 */
export async function exportToXlsxBlob(sheetTitle: string, rows: string[][]): Promise<Blob> {
  const safeSheet = (sheetTitle || 'Scanned_Data').replace(/[\\/?*[\]:]/g, '_').slice(0, 31) || 'Sheet1';
  const safeRows = rows.length > 0 ? rows : [['Document', 'Value'], ['Scanned', new Date().toLocaleDateString()]];

  const zip = new JSZip();

  zip.file(
    '[Content_Types].xml',
    `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/contenttypes">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
</Types>`
  );

  zip.file(
    '_rels/.rels',
    `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>`
  );

  zip.file(
    'xl/_rels/workbook.xml.rels',
    `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>`
  );

  zip.file(
    'xl/workbook.xml',
    `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets><sheet name="${escapeXml(safeSheet)}" sheetId="1" r:id="rId1"/></sheets>
</workbook>`
  );

  zip.file(
    'xl/styles.xml',
    `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="2">
    <font><sz val="11"/><name val="Calibri"/></font>
    <font><b/><sz val="11"/><name val="Calibri"/></font>
  </fonts>
  <fills count="2">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFE6F7F3"/></patternFill></fill>
  </fills>
  <borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>
  <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
  <cellXfs count="2">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
    <xf numFmtId="0" fontId="1" fillId="1" borderId="0" xfId="0" applyFont="1" applyFill="1"/>
  </cellXfs>
</styleSheet>`
  );

  const rowXml = safeRows
    .map((row, rIdx) => {
      const cellsXml = row
        .map((val, cIdx) => {
          const ref = `${colLetter(cIdx)}${rIdx + 1}`;
          const styleAttr = rIdx === 0 ? ' s="1"' : ' s="0"';
          const trimmed = String(val ?? '').trim();
          const numVal = trimmed !== '' && /^-?\d+(\.\d+)?$/.test(trimmed) ? Number(trimmed) : null;
          if (numVal !== null && Number.isFinite(numVal)) {
            return `<c r="${ref}"${styleAttr}><v>${numVal}</v></c>`;
          }
          return `<c r="${ref}"${styleAttr} t="inlineStr"><is><t>${escapeXml(trimmed)}</t></is></c>`;
        })
        .join('');
      return `    <row r="${rIdx + 1}">${cellsXml}</row>`;
    })
    .join('\n');

  zip.file(
    'xl/worksheets/sheet1.xml',
    `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <sheetData>
${rowXml}
  </sheetData>
</worksheet>`
  );

  return await zip.generateAsync({
    type: 'blob',
    mimeType: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
  });
}

export function exportToCsvBlob(rows: string[][]): Blob {
  const csv = rows
    .map((row) =>
      row
        .map((cell) => {
          const s = String(cell ?? '');
          return /[",\n\r]/.test(s) ? `"${s.replace(/"/g, '""')}"` : s;
        })
        .join(',')
    )
    .join('\n');
  return new Blob(['\ufeff', csv], { type: 'text/csv;charset=utf-8' });
}

export type PdfQualityPreset = 'hd' | 'balanced' | 'compact';

export interface SearchablePdfOptions {
  qualityPreset: PdfQualityPreset;
  password?: string;
  watermark?: WatermarkOptions;
  ocrTexts?: string[];
}

async function compressUrlForPdf(
  srcUrl: string,
  preset: PdfQualityPreset
): Promise<{ dataUrl: string; width: number; height: number }> {
  const maxWidth = preset === 'hd' ? 2000 : preset === 'balanced' ? 1400 : 960;
  const jpegQuality = preset === 'hd' ? 0.94 : preset === 'balanced' ? 0.72 : 0.46;

  return await new Promise((resolve, reject) => {
    const img = new Image();
    img.crossOrigin = 'anonymous';
    img.onload = () => {
      const iw = img.naturalWidth || img.width || 1200;
      const ih = img.naturalHeight || img.height || 1600;
      const scale = Math.min(1, maxWidth / Math.max(iw, ih));
      const w = Math.max(10, Math.round(iw * scale));
      const h = Math.max(10, Math.round(ih * scale));
      const c = document.createElement('canvas');
      c.width = w;
      c.height = h;
      const ctx = c.getContext('2d');
      if (!ctx) {
        resolve({ dataUrl: srcUrl, width: iw, height: ih });
        return;
      }
      ctx.fillStyle = '#FFFFFF';
      ctx.fillRect(0, 0, w, h);
      ctx.drawImage(img, 0, 0, w, h);
      resolve({ dataUrl: c.toDataURL('image/jpeg', jpegQuality), width: w, height: h });
    };
    img.onerror = (err) => reject(err);
    img.src = srcUrl;
  });
}

/**
 * Exports a Dual-Layer Searchable PDF (invisible selectable text layer + compressed page image),
 * optional Security Watermark & Page Numbers, Compression Presets, and Password Encryption.
 */
export async function exportSearchableEncryptedPdfBlob(
  docTitle: string,
  pageUrls: string[],
  options: SearchablePdfOptions
): Promise<Blob> {
  const validPages = pageUrls.filter(Boolean);
  const pwd = options.password?.trim() || '';

  const pdf = new jsPDF({
    orientation: 'p',
    unit: 'mm',
    format: 'a4',
    compress: true,
    ...(pwd
      ? {
          encryption: {
            userPassword: pwd,
            ownerPassword: pwd,
            userPermissions: ['print', 'copy', 'annot-forms'],
          },
        }
      : {}),
  });

  pdf.setProperties({
    title: docTitle || 'Hikmahscanner Document',
    creator: 'Hikmahscanner Document Suite',
  });

  const a4W = 210;
  const a4H = 297;

  for (let i = 0; i < validPages.length; i++) {
    if (i > 0) pdf.addPage();

    let stampedUrl = validPages[i];
    if (options.watermark && (options.watermark.enabled || options.watermark.showPageNumber)) {
      stampedUrl = await applySecurityWatermarkAndPageNum(
        stampedUrl,
        options.watermark,
        i,
        validPages.length
      );
    }

    const { dataUrl, width, height } = await compressUrlForPdf(
      stampedUrl,
      options.qualityPreset
    );

    const ocrText = options.ocrTexts?.[i]?.trim() || '';
    if (ocrText) {
      // Embed invisible dual-layer OCR text beneath the image so PDF readers can Ctrl+F / select text
      const lines = ocrText
        .replace(/[^\x20-\x7E\n]/g, ' ')
        .split('\n')
        .map((l) => l.trim())
        .filter(Boolean)
        .slice(0, 55);
      pdf.setFont('helvetica', 'normal');
      pdf.setFontSize(10);
      let yMm = 14;
      for (const line of lines) {
        if (yMm > a4H - 10) break;
        pdf.text(line.slice(0, 110), 10, yMm, { renderingMode: 'invisible' });
        yMm += 5;
      }
    }

    const ratio = Math.min(a4W / Math.max(1, width), a4H / Math.max(1, height));
    const drawW = width * ratio;
    const drawH = height * ratio;
    pdf.addImage(
      dataUrl,
      'JPEG',
      (a4W - drawW) / 2,
      (a4H - drawH) / 2,
      drawW,
      drawH
    );
  }

  return pdf.output('blob');
}

/**
 * Merges multiple PDF ArrayBuffers cleanly at vector fidelity using pdf-lib.
 */
export async function mergePdfBlobs(buffers: ArrayBuffer[]): Promise<{ blob: Blob; pageCount: number }> {
  const mergedPdf = await PDFDocument.create();
  for (const buf of buffers) {
    const src = await PDFDocument.load(buf, { ignoreEncryption: true });
    const copiedPages = await mergedPdf.copyPages(src, src.getPageIndices());
    copiedPages.forEach((p) => mergedPdf.addPage(p));
  }
  const bytes = await mergedPdf.save();
  const ab = bytes.buffer.slice(bytes.byteOffset, bytes.byteOffset + bytes.byteLength) as ArrayBuffer;
  return {
    blob: new Blob([ab], { type: 'application/pdf' }),
    pageCount: mergedPdf.getPageCount(),
  };
}

/**
 * Extracts a 1-indexed page range (e.g. "1-3, 5") from a PDF ArrayBuffer using pdf-lib.
 */
export async function splitPdfBuffer(
  buffer: ArrayBuffer,
  rangeSpec: string
): Promise<{ blob: Blob; selectedPages: number[]; totalSourcePages: number }> {
  const src = await PDFDocument.load(buffer, { ignoreEncryption: true });
  const total = src.getPageCount();
  const picked = new Set<number>();

  const tokens = rangeSpec
    .split(',')
    .map((t) => t.trim())
    .filter(Boolean);

  for (const tok of tokens) {
    const rangeMatch = tok.match(/^(\d+)\s*-\s*(\d+)$/);
    if (rangeMatch) {
      const start = Math.max(1, Math.min(total, Number(rangeMatch[1])));
      const end = Math.max(1, Math.min(total, Number(rangeMatch[2])));
      const lo = Math.min(start, end);
      const hi = Math.max(start, end);
      for (let p = lo; p <= hi; p++) picked.add(p - 1);
    } else if (/^\d+$/.test(tok)) {
      const p = Number(tok);
      if (p >= 1 && p <= total) picked.add(p - 1);
    }
  }

  const indices = Array.from(picked).sort((a, b) => a - b);
  if (indices.length === 0) {
    throw new Error(`Enter valid page numbers between 1 and ${total} (e.g. "1-2, 4").`);
  }

  const outPdf = await PDFDocument.create();
  const copied = await outPdf.copyPages(src, indices);
  copied.forEach((p) => outPdf.addPage(p));
  const bytes = await outPdf.save();
  const ab = bytes.buffer.slice(bytes.byteOffset, bytes.byteOffset + bytes.byteLength) as ArrayBuffer;

  return {
    blob: new Blob([ab], { type: 'application/pdf' }),
    selectedPages: indices.map((idx) => idx + 1),
    totalSourcePages: total,
  };
}

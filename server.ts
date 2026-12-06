import express from 'express';
import type { Request, Response } from 'express';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { GoogleGenAI, Type } from '@google/genai';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

type ScannerAiAction = 'ocr' | 'translate' | 'summarize' | 'table' | 'slides' | 'receipt';

interface ScannerAiRequestBody {
  action?: ScannerAiAction;
  imageDataUrl?: string;
  extraImages?: string[];
  text?: string;
  sourceLanguage?: string;
  targetLanguage?: string;
  question?: string;
}

function parseDataUrl(dataUrl: string): { mimeType: string; data: string } | null {
  const match = dataUrl.match(/^data:([^;]+);base64,(.+)$/s);
  if (!match) return null;
  return {
    mimeType: match[1] || 'image/jpeg',
    data: match[2],
  };
}

function getAiClient(): GoogleGenAI {
  const apiKey = process.env.GEMINI_API_KEY;
  if (!apiKey || apiKey === 'MY_GEMINI_API_KEY') {
    throw new Error(
      'GEMINI_API_KEY is not configured. Please add or select an API key in Settings > Secrets.'
    );
  }
  return new GoogleGenAI({
    apiKey,
    httpOptions: {
      headers: {
        'User-Agent': 'aistudio-build',
      },
    },
  });
}

async function startServer() {
  const app = express();
  const port = Number(process.env.PORT) || 3000;

  app.use(express.json({ limit: '25mb' }));

  app.post('/api/scanner/ai', async (req: Request, res: Response) => {
    try {
      const body = (req.body || {}) as ScannerAiRequestBody;
      const action = body.action;

      if (!action || !['ocr', 'translate', 'summarize', 'table', 'slides', 'receipt'].includes(action)) {
        res.status(400).json({ error: 'Invalid scanner AI action.' });
        return;
      }

      const ai = getAiClient();
      const parts: Array<{ inlineData?: { mimeType: string; data: string }; text?: string }> = [];

      if (body.imageDataUrl) {
        const parsed = parseDataUrl(body.imageDataUrl);
        if (parsed) {
          parts.push({ inlineData: parsed });
        }
      }
      if (Array.isArray(body.extraImages)) {
        for (const imgUrl of body.extraImages.slice(0, 4)) {
          const parsed = parseDataUrl(imgUrl);
          if (parsed) {
            parts.push({ inlineData: parsed });
          }
        }
      }

      if (action === 'ocr') {
        const langHint = body.sourceLanguage || 'Auto-Detect (English, Urdu, Arabic, Hindi, CJK & European scripts)';
        parts.push({
          text: [
            `Perform high-accuracy multi-script OCR on the attached document image(s).`,
            `Script/Language focus: ${langHint}.`,
            `Preserve paragraph breaks, Urdu/Arabic right-to-left lines, lists, tables, and headings faithfully.`,
            `Return ONLY the extracted text without any preamble or markdown code fences.`,
          ].join('\n'),
        });

        const response = await ai.models.generateContent({
          model: 'gemini-4-hydrogen',
          contents: { parts },
        });
        res.json({ text: (response.text || '').trim() });
        return;
      }

      if (action === 'translate') {
        const targetLang = body.targetLanguage || 'Urdu';
        const srcTextBlock = body.text?.trim()
          ? `\nReference extracted text:\n${body.text.trim()}\n`
          : '';
        parts.push({
          text: [
            `Translate this scanned document accurately and naturally into ${targetLang}.`,
            `Preserve headings, numbers, medical/legal/academic terms, and formatting structure.`,
            srcTextBlock,
            `Return ONLY the translated document text in ${targetLang}.`,
          ].join('\n'),
        });

        const response = await ai.models.generateContent({
          model: 'gemini-4-hydrogen',
          contents: { parts },
        });
        res.json({ text: (response.text || '').trim() });
        return;
      }

      if (action === 'summarize') {
        const q = body.question?.trim();
        const refText = body.text?.trim() ? `\nExtracted text context:\n${body.text.trim()}\n` : '';
        parts.push({
          text: q
            ? [
                `Answer the user's question based accurately on the scanned document page(s).`,
                refText,
                `Question: ${q}`,
                `Provide a clear, concise, well-structured answer referencing specific values or clauses from the document.`,
              ].join('\n')
            : [
                `Analyze the scanned document and produce a crisp structured executive summary:`,
                `1. Document Type & Subject`,
                `2. Key Takeaways (bullet points)`,
                `3. Important Dates, Names, Amounts, or Deadlines`,
                `4. Recommended Next Actions`,
                refText,
              ].join('\n'),
        });

        const response = await ai.models.generateContent({
          model: 'gemini-4-hydrogen',
          contents: { parts },
        });
        res.json({ text: (response.text || '').trim() });
        return;
      }

      if (action === 'table') {
        const refText = body.text?.trim() ? `\nOptional OCR text:\n${body.text.trim()}\n` : '';
        parts.push({
          text: [
            `Extract every tabular structure, receipt line item, schedule, or structured list from this scanned document into a clean 2D table.`,
            `The first row should be column headers. Keep numbers clean and aligned.`,
            refText,
          ].join('\n'),
        });

        const response = await ai.models.generateContent({
          model: 'gemini-4-hydrogen',
          contents: { parts },
          config: {
            responseMimeType: 'application/json',
            responseSchema: {
              type: Type.OBJECT,
              properties: {
                sheetName: { type: Type.STRING, description: 'Short Excel worksheet name' },
                rows: {
                  type: Type.ARRAY,
                  items: {
                    type: Type.ARRAY,
                    items: { type: Type.STRING },
                  },
                  description: '2D table rows, row 0 being header columns',
                },
              },
            },
          },
        });
        const parsedJson = JSON.parse((response.text || '{}').trim() || '{}');
        res.json({
          sheetName: typeof parsedJson.sheetName === 'string' ? parsedJson.sheetName : 'Scanned_Table',
          rows: Array.isArray(parsedJson.rows) ? parsedJson.rows : [],
        });
        return;
      }

      if (action === 'slides') {
        const refText = body.text?.trim() ? `\nOptional text:\n${body.text.trim()}\n` : '';
        parts.push({
          text: [
            `Distill this scanned document into a clean presentation outline suitable for PowerPoint slides (1 to 3 slides maximum).`,
            `Each slide needs a concise title and 3 to 5 crisp bullet points.`,
            refText,
          ].join('\n'),
        });

        const response = await ai.models.generateContent({
          model: 'gemini-4-hydrogen',
          contents: { parts },
          config: {
            responseMimeType: 'application/json',
            responseSchema: {
              type: Type.OBJECT,
              properties: {
                slides: {
                  type: Type.ARRAY,
                  items: {
                    type: Type.OBJECT,
                    properties: {
                      title: { type: Type.STRING },
                      bullets: {
                        type: Type.ARRAY,
                        items: { type: Type.STRING },
                      },
                    },
                  },
                },
              },
            },
          },
        });
        const parsedJson = JSON.parse((response.text || '{}').trim() || '{}');
        res.json({
          slides: Array.isArray(parsedJson.slides) ? parsedJson.slides : [],
        });
        return;
      }

      if (action === 'receipt') {
        const refText = body.text?.trim() ? `\nOptional OCR text:\n${body.text.trim()}\n` : '';
        parts.push({
          text: [
            `Parse this scanned receipt, invoice, pharmacy bill, or expense slip accurately into structured expense data.`,
            `Identify merchant/store name, invoice date, currency symbol or code (e.g. PKR, USD, EUR), expense category (e.g. Medical, Supplies, Food, Transport, Utilities, Office), subtotal, tax, total, and each itemized line item (name, qty, price).`,
            refText,
          ].join('\n'),
        });

        const response = await ai.models.generateContent({
          model: 'gemini-4-hydrogen',
          contents: { parts },
          config: {
            responseMimeType: 'application/json',
            responseSchema: {
              type: Type.OBJECT,
              properties: {
                merchant: { type: Type.STRING },
                date: { type: Type.STRING },
                currency: { type: Type.STRING },
                category: { type: Type.STRING },
                subtotal: { type: Type.STRING },
                tax: { type: Type.STRING },
                total: { type: Type.STRING },
                items: {
                  type: Type.ARRAY,
                  items: {
                    type: Type.OBJECT,
                    properties: {
                      name: { type: Type.STRING },
                      qty: { type: Type.STRING },
                      price: { type: Type.STRING },
                    },
                  },
                },
              },
            },
          },
        });
        const parsedJson = JSON.parse((response.text || '{}').trim() || '{}');
        res.json({
          receipt: {
            merchant: typeof parsedJson.merchant === 'string' ? parsedJson.merchant : 'Scanned Receipt',
            date: typeof parsedJson.date === 'string' ? parsedJson.date : new Date().toISOString().slice(0, 10),
            currency: typeof parsedJson.currency === 'string' ? parsedJson.currency : 'PKR',
            category: typeof parsedJson.category === 'string' ? parsedJson.category : 'General Expense',
            subtotal: typeof parsedJson.subtotal === 'string' ? parsedJson.subtotal : '',
            tax: typeof parsedJson.tax === 'string' ? parsedJson.tax : '0',
            total: typeof parsedJson.total === 'string' ? parsedJson.total : '0',
            items: Array.isArray(parsedJson.items) ? parsedJson.items : [],
          },
        });
        return;
      }
    } catch (err: unknown) {
      const msg = err instanceof Error ? err.message : 'Failed to process Gemini scanner request.';
      const status =
        msg.includes('not configured') || msg.includes('API_KEY') || msg.includes('403')
          ? 400
          : 500;
      res.status(status).json({ error: msg });
    }
  });

  if (process.env.NODE_ENV !== 'production') {
    const { createServer: createViteServer } = await import('vite');
    const vite = await createViteServer({
      server: { middlewareMode: true },
      appType: 'spa',
    });
    app.use(vite.middlewares);
  } else {
    const distPath = path.resolve(__dirname, 'dist');
    app.use(express.static(distPath));
    app.get('/{*path}', (_req, res) => {
      res.sendFile(path.join(distPath, 'index.html'));
    });
  }

  app.listen(port, '0.0.0.0', () => {
    console.log(`Server running on http://0.0.0.0:${port}`);
  });
}

startServer();

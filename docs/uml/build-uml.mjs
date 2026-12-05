// Render semua diagram Mermaid dari docs/uml/*.md menjadi SVG,
// lalu menggabungkannya menjadi satu PDF siap lihat.
//
// Jalankan dari root proyek:
//   node docs/uml/build-uml.mjs
//
// Butuh dependensi lokal di docs/uml/.tools (lihat docs/uml/.tools/package.json):
//   cd docs/uml/.tools && npm install
//
// Rendering memakai browser Chromium yang sudah terpasang di komputer
// (Microsoft Edge atau Google Chrome) melalui Chrome DevTools Protocol.

import fs from 'node:fs/promises';
import { existsSync } from 'node:fs';
import path from 'node:path';
import net from 'node:net';
import os from 'node:os';
import { spawn, execFile } from 'node:child_process';
import { fileURLToPath, pathToFileURL } from 'node:url';
import { createRequire } from 'node:module';

const UML_DIR = path.dirname(fileURLToPath(import.meta.url));
const TOOLS_DIR = path.join(UML_DIR, '.tools');
const SVG_DIR = path.join(UML_DIR, 'svg');
const PDF_OUT = path.join(UML_DIR, 'FireGuard-IoT-UML.pdf');
const MERMAID_JS = path.join(TOOLS_DIR, 'node_modules', 'mermaid', 'dist', 'mermaid.min.js');

const SOURCES = [
  '01-use-case.md',
  '02-activity-diagrams.md',
  '03-class-diagram.md',
  '04-sequence-diagrams.md',
  'README.md',
];

const BROWSER_CANDIDATES = [
  'C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe',
  'C:\\Program Files\\Microsoft\\Edge\\Application\\msedge.exe',
  'C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe',
  'C:\\Program Files (x86)\\Google\\Chrome\\Application\\chrome.exe',
];

const PROJECT_TITLE = 'Dokumentasi UML — FireGuard IoT';
const PROJECT_META = 'Aplikasi Android native com.fireguard.iot · v1.4 (versionCode 5)';

// Batas kotak gambar (96 dpi) untuk halaman landscape dan portrait.
const LIMITS = {
  landscape: { w: 1010, h: 560 },
  portrait: { w: 690, h: 900 },
  big: { w: 1470, h: 1000 },
};

function slugify(text) {
  return text
    .normalize('NFKD')
    .replace(/[\u0300-\u036f]/g, '')
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, '-')
    .replace(/^-+|-+$/g, '')
    .slice(0, 70)
    .replace(/-+$/g, '');
}

function escapeHtml(text) {
  return String(text).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');
}

/** Ambil semua blok ```mermaid beserta judul bab dan judul bagiannya. */
function extractBlocks(markdown, file) {
  const lines = markdown.split(/\r?\n/);
  const blocks = [];
  let docTitle = path.basename(file, '.md');
  let heading = docTitle;
  let inBlock = false;
  let buffer = [];

  for (const line of lines) {
    const fence = line.match(/^\s*```\s*mermaid\s*$/i);
    const headingMatch = line.match(/^(#{1,2})\s+(.*)$/);

    if (!inBlock && headingMatch) {
      if (headingMatch[1].length === 1) docTitle = headingMatch[2].trim();
      heading = headingMatch[2].trim();
      continue;
    }

    if (fence) {
      inBlock = true;
      buffer = [];
      continue;
    }

    if (inBlock && /^\s*```\s*$/.test(line)) {
      blocks.push({ file, docTitle, heading, code: buffer.join('\n').trim() });
      inBlock = false;
      continue;
    }

    if (inBlock) buffer.push(line);
  }

  return { docTitle, blocks };
}

/** Ukuran intrinsik SVG dari viewBox atau atribut width/height. */
function svgSize(svg) {
  const openTag = svg.match(/<svg\b[^>]*>/);
  if (!openTag) return { tag: null, width: 0, height: 0, viewBox: null };

  const tag = openTag[0];
  const viewBox = (tag.match(/viewBox="([\d.\s-]+)"/) || [])[1];
  const box = viewBox ? viewBox.trim().split(/\s+/).map(Number) : null;
  const width = Number((tag.match(/\swidth="([\d.]+)(?:px)?"/) || [])[1]) || (box ? box[2] : 0);
  const height = Number((tag.match(/\sheight="([\d.]+)(?:px)?"/) || [])[1]) || (box ? box[3] : 0);
  return { tag, width, height, viewBox };
}

function resizeSvg(svg, limit) {
  const { tag, width, height, viewBox } = svgSize(svg);
  if (!tag || !width || !height) return svg;

  const scale = Math.min(limit.w / width, limit.h / height);
  const w = Math.round(width * scale);
  const h = Math.round(height * scale);

  let newTag = tag.replace(/\s(width|height)="[^"]*"/g, '').replace(/\sstyle="[^"]*"/, '');
  newTag = newTag.replace(/\sviewBox="[^"]*"/, ` viewBox="${viewBox ? viewBox.trim() : `0 0 ${width} ${height}`}" width="${w}" height="${h}"`);

  return svg.replace(tag, newTag);
}

function inlineSvg(svg) {
  return svg
    .replace(/<\?xml[^>]*\?>/g, '')
    .replace(/<!DOCTYPE[^>]*>/gi, '')
    .replace(/<!--[\s\S]*?-->/g, '')
    .trim();
}

function findBrowser() {
  if (process.env.UML_BROWSER_PATH) return process.env.UML_BROWSER_PATH;
  return BROWSER_CANDIDATES.find((candidate) => existsSync(candidate));
}

function freePort() {
  return new Promise((resolve, reject) => {
    const server = net.createServer();
    server.unref();
    server.on('error', reject);
    server.listen(0, '127.0.0.1', () => {
      const { port } = server.address();
      server.close(() => resolve(port));
    });
  });
}

const sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms));

async function launchBrowser(edgePath) {
  const port = await freePort();
  const profileDir = path.join(os.tmpdir(), `fireguard-uml-browser-${Date.now()}`);
  const child = spawn(
    edgePath,
    [
      '--headless=new',
      '--disable-gpu',
      '--no-sandbox',
      '--hide-scrollbars',
      '--mute-audio',
      '--no-first-run',
      '--no-default-browser-check',
      `--user-data-dir=${profileDir}`,
      `--remote-debugging-port=${port}`,
      'about:blank',
    ],
    { stdio: 'ignore' },
  );

  const deadline = Date.now() + 40_000;
  while (Date.now() < deadline) {
    try {
      const response = await fetch(`http://127.0.0.1:${port}/json/version`);
      if (response.ok) {
        await response.json();
        return { child, port, profileDir };
      }
    } catch {
      /* browser belum siap */
    }
    await sleep(400);
  }
  child.kill();
  throw new Error('Browser headless tidak merespons pada port ' + port);
}

async function stopBrowser({ child, profileDir }) {
  if (child && !child.killed) child.kill();
  await new Promise((resolve) => {
    execFile('taskkill', ['/PID', String(child.pid), '/T', '/F'], () => resolve());
  });
  await fs.rm(profileDir, { recursive: true, force: true }).catch(() => {});
}

const css = `
  @page { size: A4 landscape; margin: 14mm 12mm 14mm 12mm; }
  @page tall { size: A4 portrait; margin: 14mm 12mm 14mm 12mm; }
  @page big { size: A3 landscape; margin: 14mm 12mm 14mm 12mm; }
  .page.portrait { page: tall; height: 269mm; }
  .page.big { page: big; height: 269mm; }
  * { box-sizing: border-box; }
  html, body { margin: 0; padding: 0; }
  body {
    font-family: "Segoe UI", "Trebuchet MS", Arial, sans-serif;
    color: #0f172a;
    -webkit-print-color-adjust: exact;
    print-color-adjust: exact;
  }
  section.page { page-break-after: always; break-after: page; height: 178mm; overflow: hidden; }
  section.page:last-child { page-break-after: auto; break-after: auto; }

  .cover { display: flex; flex-direction: column; justify-content: center; }
  .cover .eyebrow {
    font-size: 10pt; letter-spacing: .22em; text-transform: uppercase;
    color: #b91c1c; font-weight: 700; margin-bottom: 6mm;
  }
  .cover h1 { font-size: 34pt; line-height: 1.15; margin: 0 0 5mm; }
  .cover h1 span { color: #b91c1c; }
  .cover .meta { font-size: 11pt; color: #475569; margin: 0 0 2mm; }
  .cover .rule { height: 1.2mm; width: 46mm; background: #b91c1c; margin: 7mm 0; }
  .cover .note { font-size: 9.5pt; color: #64748b; max-width: 190mm; line-height: 1.5; }

  .toc h2, .chapter h2 { font-size: 20pt; margin: 0 0 6mm; }
  .toc table { width: 100%; border-collapse: collapse; font-size: 10pt; }
  .toc th, .toc td { text-align: left; padding: 1.5mm 3mm; border-bottom: .3mm solid #e2e8f0; vertical-align: top; }
  .toc th { color: #64748b; font-size: 8.5pt; letter-spacing: .1em; text-transform: uppercase; }
  .toc td.no { width: 12mm; color: #b91c1c; font-weight: 700; }
  .toc td.src { width: 62mm; color: #64748b; font-size: 9pt; }

  .chapter { display: flex; flex-direction: column; justify-content: center; }
  .chapter .label { font-size: 10pt; letter-spacing: .2em; text-transform: uppercase; color: #b91c1c; font-weight: 700; margin-bottom: 4mm; }
  .chapter h2 { font-size: 26pt; margin: 0 0 4mm; }
  .chapter p { font-size: 10.5pt; color: #475569; margin: 0; }

  .diagram h3 { font-size: 14pt; margin: 0 0 1.5mm; }
  .diagram .src { font-size: 8.5pt; color: #64748b; margin: 0 0 3mm; }
  .diagram .fig { height: 148mm; display: flex; align-items: center; justify-content: center; }
  .diagram.portrait .fig { height: 232mm; }
  .diagram.big .fig { height: 232mm; }
  .diagram .fig svg { max-width: 100%; max-height: 100%; height: auto; }
`;

async function main() {
  await fs.access(MERMAID_JS).catch(() => {
    throw new Error('mermaid tidak ditemukan. Jalankan: cd docs/uml/.tools && npm install');
  });

  const edgePath = findBrowser();
  if (!edgePath) {
    throw new Error('Tidak menemukan Microsoft Edge atau Google Chrome. Set UML_BROWSER_PATH ke path browser.');
  }

  const requireTools = createRequire(path.join(TOOLS_DIR, 'index.cjs'));
  const puppeteer = (await import(pathToFileURL(requireTools.resolve('puppeteer')).href)).default;

  // 1. Kumpulkan diagram dari markdown
  const chapters = [];
  const codes = [];
  let counter = 0;

  for (const [chapterIndex, file] of SOURCES.entries()) {
    const markdown = await fs.readFile(path.join(UML_DIR, file), 'utf8');
    const { docTitle, blocks } = extractBlocks(markdown, file);
    if (!blocks.length) continue;

    const prefix = /^\d+/.test(file) ? file.split('-')[0] : String(chapterIndex + 1).padStart(2, '0');
    const numbered = /^\d/.test(docTitle);
    const chapterTitle = numbered
      ? docTitle.replace(/^\d+\s*[—-]\s*/, '')
      : file === 'README.md'
        ? 'Ringkasan Arsitektur'
        : docTitle;
    const chapterLabel = numbered ? docTitle.split('—')[0].trim() : 'Ikhtisar';
    const chapter = { file, docTitle, chapterTitle, chapterLabel, diagrams: [] };
    let local = 0;
    for (const block of blocks) {
      counter += 1;
      local += 1;
      const title = /^diagram$/i.test(block.heading)
        ? block.docTitle.replace(/^\d+\s*[—-]\s*/, '')
        : block.heading;
      const base = `${prefix}-${String(local).padStart(2, '0')}-${slugify(title) || 'diagram'}`;

      chapter.diagrams.push({ no: counter, title, base, index: codes.length });
      codes.push(block.code);
    }
    chapters.push(chapter);
  }

  await fs.rm(SVG_DIR, { recursive: true, force: true });
  await fs.mkdir(SVG_DIR, { recursive: true });

  // 2. Render semua diagram sekali jalan di browser headless
  const browserHandle = await launchBrowser(edgePath);
  let browser;
  try {
    browser = await puppeteer.connect({
      browserURL: `http://127.0.0.1:${browserHandle.port}`,
      defaultViewport: { width: 1600, height: 1200 },
    });
    const page = await browser.newPage();
    await page.setContent('<!doctype html><html><body><div id="host"></div></body></html>', { waitUntil: 'load' });
    await page.addScriptTag({ path: MERMAID_JS });

    const svgs = await page.evaluate(async (diagrams) => {
      mermaid.initialize({
        startOnLoad: false,
        securityLevel: 'loose',
        theme: 'default',
        fontFamily: '"Segoe UI", "Trebuchet MS", Arial, sans-serif',
        flowchart: { htmlLabels: true, useMaxWidth: false },
        class: { useMaxWidth: false },
        sequence: { useMaxWidth: false },
      });
      const results = [];
      for (let i = 0; i < diagrams.length; i += 1) {
        const { svg } = await mermaid.render(`uml-diagram-${i}`, diagrams[i]);
        results.push(svg);
      }
      return results;
    }, codes);

    for (const chapter of chapters) {
      for (const diagram of chapter.diagrams) {
        const raw = inlineSvg(svgs[diagram.index]);
        await fs.writeFile(path.join(SVG_DIR, `${diagram.base}.svg`), `${raw}\n`, 'utf8');
        await fs.writeFile(
          path.join(SVG_DIR, `${diagram.base}.mmd`),
          `${codes[diagram.index]}\n`,
          'utf8',
        );
        const size = svgSize(raw);
        const aspect = size.width / size.height;
        const huge = size.width > 2500 || size.height > 2500;
        diagram.orientation = huge && aspect >= 0.85 && aspect <= 1.6
          ? 'big'
          : aspect < 1.05
            ? 'portrait'
            : 'landscape';
        diagram.svg = resizeSvg(raw, LIMITS[diagram.orientation]);
        console.log(`  ok  ${diagram.base}.svg`);
      }
    }

    // 3. Susun dokumen dan cetak PDF
    const total = counter;
    const now = new Date().toLocaleDateString('id-ID', { day: '2-digit', month: 'long', year: 'numeric' });
    const parts = [];

    parts.push(`
      <section class="page cover">
        <div class="eyebrow">Dokumentasi Teknis</div>
        <h1>UML Diagram<br/><span>FireGuard IoT</span></h1>
        <div class="rule"></div>
        <p class="meta">${escapeHtml(PROJECT_META)}</p>
        <p class="meta">${total} diagram · Use Case · Activity · Class · Sequence</p>
        <p class="note">
          Seluruh diagram dibuat dari pembacaan langsung kode sumber Java pada
          <code>app/src/main/java/com/fireguard/iot/</code>. Nama kelas, metode,
          konstanta, field Firebase, dan urutan pemanggilan mengikuti kode aktual.
          Disusun ${now}.
        </p>
      </section>
    `);

    const tocRows = chapters
      .flatMap((chapter) => chapter.diagrams)
      .map(
        (d) =>
          `<tr><td class="no">${String(d.no).padStart(2, '0')}</td><td>${escapeHtml(d.title)}</td><td class="src">${escapeHtml(chapterOf(chapters, d).file)}</td></tr>`,
      )
      .join('');

    parts.push(`
      <section class="page toc">
        <h2>Daftar Diagram</h2>
        <table>
          <thead><tr><th>No</th><th>Judul diagram</th><th>Sumber</th></tr></thead>
          <tbody>${tocRows}</tbody>
        </table>
      </section>
    `);

    for (const chapter of chapters) {
      parts.push(`
        <section class="page chapter">
          <div class="label">${escapeHtml(chapter.chapterLabel)}</div>
          <h2>${escapeHtml(chapter.chapterTitle)}</h2>
          <p>${chapter.diagrams.length} diagram · sumber <code>${escapeHtml(chapter.file)}</code></p>
        </section>
      `);

      for (const d of chapter.diagrams) {
        parts.push(`
          <section class="page diagram ${d.orientation}">
            <h3>${String(d.no).padStart(2, '0')}. ${escapeHtml(d.title)}</h3>
            <p class="src">${escapeHtml(chapter.file)} · ${escapeHtml(d.base)}.svg</p>
            <div class="fig">${d.svg}</div>
          </section>
        `);
      }
    }

    const html = `<!doctype html>
<html lang="id"><head><meta charset="utf-8"><title>${escapeHtml(PROJECT_TITLE)}</title><style>${css}</style></head>
<body>${parts.join('\n')}</body></html>`;

    await fs.writeFile(path.join(UML_DIR, 'uml-preview.html'), html, 'utf8');

    await page.setContent(html, { waitUntil: 'load' });
    await page.pdf({
      path: PDF_OUT,
      preferCSSPageSize: true,
      printBackground: true,
      margin: { top: '14mm', bottom: '14mm', left: '12mm', right: '12mm' },
      displayHeaderFooter: true,
      headerTemplate: '<div></div>',
      footerTemplate:
        '<div style="width:100%;font-family:Segoe UI,Arial,sans-serif;font-size:7.5pt;color:#94a3b8;padding:0 12mm;display:flex;justify-content:space-between;">' +
        '<span>FireGuard IoT — Dokumentasi UML</span><span class="pageNumber"></span></div>',
    });

    await fs.writeFile(
      path.join(SVG_DIR, 'index.json'),
      `${JSON.stringify(
        chapters.map((c) => ({
          file: c.file,
          title: c.docTitle,
          diagrams: c.diagrams.map((d) => ({ no: d.no, title: d.title, svg: `${d.base}.svg` })),
        })),
        null,
        2,
      )}\n`,
      'utf8',
    );

    console.log(`\nSelesai: ${total} SVG di ${path.relative(process.cwd(), SVG_DIR)}`);
    console.log(`PDF: ${path.relative(process.cwd(), PDF_OUT)}`);
  } finally {
    if (browser) browser.disconnect();
    await stopBrowser(browserHandle);
  }
}

function chapterOf(chapters, diagram) {
  return chapters.find((chapter) => chapter.diagrams.includes(diagram));
}

main().catch((error) => {
  console.error(error);
  process.exit(1);
});

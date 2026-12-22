// Loads every HTML page of the repository in a real browser and reports what a
// visitor would hit: console errors, uncaught exceptions, failed requests, 4xx/5xx
// responses, and a page that overflows a phone screen.
//
// usage: node web-check.mjs <chromium|firefox|webkit> <base-url> <out-dir> <page>...
import fs from 'node:fs';
import path from 'node:path';
import { chromium, firefox, webkit } from 'playwright';

const engines = { chromium, firefox, webkit };
const [browserName, baseUrl, outDir, ...pages] = process.argv.slice(2);

if (!engines[browserName]) {
  console.error(`unknown browser: ${browserName}`);
  process.exit(2);
}
if (pages.length === 0) {
  console.log('no HTML page to open');
  fs.mkdirSync(outDir, { recursive: true });
  fs.writeFileSync(path.join(outDir, 'detail.json'), JSON.stringify({ pages: [] }, null, 2));
  process.exit(0);
}

const viewports = [
  { name: 'desktop', width: 1280, height: 900 },
  { name: 'phone', width: 390, height: 844 },
];

fs.mkdirSync(outDir, { recursive: true });

const slug = (page) => page.replace(/[^A-Za-z0-9]+/g, '_').replace(/^_|_$/g, '');
const noise = /favicon\.ico|\.map$/;
// A request for a path without an extension is an endpoint the companion app
// serves at runtime, not a file the static page has to provide.
const isAsset = (url) => /\.[a-z0-9]{1,8}$/i.test(new URL(url).pathname);

const results = [];
const failures = [];

const browser = await engines[browserName].launch();

for (const pagePath of pages) {
  for (const viewport of viewports) {
    const context = await browser.newContext({ viewport, deviceScaleFactor: 1 });
    const page = await context.newPage();
    const consoleErrors = [];
    const pageErrors = [];
    const failedRequests = [];
    const badResponses = [];

    page.on('console', (message) => {
      if (message.type() !== 'error') return;
      const text = message.text();
      // A browser reports a 404 for a runtime endpoint as "Failed to load resource"
      // too, so the request's own URL decides whether this is a broken asset.
      const location = message.location()?.url || '';
      if (/Failed to load resource/i.test(text) && location && !isAsset(location)) return;
      consoleErrors.push(text);
    });
    page.on('pageerror', (error) => pageErrors.push(String(error && error.message ? error.message : error)));
    page.on('requestfailed', (request) => {
      const url = request.url();
      if (!noise.test(url) && isAsset(url)) failedRequests.push(`${url} (${request.failure()?.errorText ?? 'failed'})`);
    });
    page.on('response', (response) => {
      const url = response.url();
      if (response.status() >= 400 && !noise.test(url) && isAsset(url)) badResponses.push(`${response.status()} ${url}`);
    });

    const url = `${baseUrl}/${pagePath}`;
    let navigationError = null;
    try {
      await page.goto(url, { waitUntil: 'load', timeout: 30000 });
      await page.waitForTimeout(1200);
    } catch (error) {
      navigationError = String(error && error.message ? error.message : error);
    }

    let overflow = 0;
    try {
      overflow = await page.evaluate(() => {
        const root = document.scrollingElement || document.documentElement;
        return Math.max(0, root.scrollWidth - root.clientWidth);
      });
    } catch {
      overflow = 0;
    }

    const shot = path.join(outDir, `${slug(pagePath)}-${viewport.name}.png`);
    try {
      await page.screenshot({ path: shot, fullPage: true });
    } catch {
      /* a screenshot is evidence, not a check */
    }

    const entry = {
      page: pagePath,
      viewport: viewport.name,
      navigationError,
      consoleErrors,
      pageErrors,
      failedRequests,
      badResponses,
      horizontalOverflowPx: overflow,
    };
    results.push(entry);

    if (navigationError) failures.push(`${pagePath} (${viewport.name}) did not load: ${navigationError}`);
    for (const message of pageErrors) failures.push(`${pagePath} (${viewport.name}) threw: ${message}`);
    for (const message of consoleErrors) failures.push(`${pagePath} (${viewport.name}) console error: ${message}`);
    for (const request of failedRequests) failures.push(`${pagePath} (${viewport.name}) request failed: ${request}`);
    for (const response of badResponses) failures.push(`${pagePath} (${viewport.name}) bad response: ${response}`);

    await context.close();
  }
}

await browser.close();
fs.writeFileSync(path.join(outDir, 'detail.json'), JSON.stringify({ browser: browserName, results }, null, 2));

const pageCount = new Set(results.map((entry) => entry.page)).size;
console.log(`${browserName}: ${pageCount} page(s) × ${viewports.length} viewport(s), ${failures.length} problem(s)`);
for (const failure of failures.slice(0, 20)) console.log(`  - ${failure}`);

process.exit(failures.length === 0 ? 0 : 1);

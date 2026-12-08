// node dashboard-shot.cjs <out.png> [en|bn] [1 = wait for charts]  (needs the web dev server on :5173)
const { chromium } = require('playwright');
(async () => {
  const [out, lang = 'en', wait = '0'] = process.argv.slice(2);
  const b = await chromium.launch();
  const p = await b.newPage({ viewport: { width: 1000, height: 1000 }, deviceScaleFactor: 1 });
  await p.goto('http://127.0.0.1:5173/');
  await p.waitForLoadState('networkidle'); await p.waitForSelector('main section, .card', { timeout: 8000 });
  if (lang === 'bn') await p.click('button[lang=bn]');
  if (wait !== '0') await p.waitForSelector('svg rect, table', { timeout: 15000 }).catch(() => {});
  await p.waitForTimeout(800);
  await p.screenshot({ path: out, fullPage: true });
  console.log((await p.textContent('main')).slice(0, 600));
  await b.close();
})();

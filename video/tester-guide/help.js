const { chromium } = require('playwright');
(async () => {
  const b = await chromium.launch();
  const ctx = await b.newContext({ viewport: { width: 1920, height: 1080 }, deviceScaleFactor: 1, recordVideo: { dir: '/tmp/vid/help/rec', size: { width: 1920, height: 1080 } } });
  const p = await ctx.newPage();
  await p.goto('file:///tmp/vid/help/index.html');
  await p.addStyleTag({ content: 'body{font-size:22px !important; max-width:60em !important}' });
  await p.waitForTimeout(1500);
  for (let i = 0; i < 140; i++) { await p.mouse.wheel(0, 14); await p.waitForTimeout(30); }
  await p.waitForTimeout(800);
  await ctx.close(); await b.close();
})();

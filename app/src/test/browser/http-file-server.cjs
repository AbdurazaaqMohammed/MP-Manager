// Optional host probe. Start FileHttpServerBrowserFixture first; see docs/HTTP_FILE_SERVER.md.
const assert = require('node:assert/strict');
const { chromium } = require(process.env.PLAYWRIGHT_CORE_PATH || 'playwright-core');

async function main() {
  const baseUrl = process.argv[2];
  assert.ok(baseUrl && new URL(baseUrl).hostname === '127.0.0.1', 'Pass the host fixture BASE_URL');
  const browser = await chromium.launch({
    headless: true,
    ...(process.env.CHROMIUM_EXECUTABLE_PATH
      ? { executablePath: process.env.CHROMIUM_EXECUTABLE_PATH } : {}),
  });
  try {
    const context = await browser.newContext({ acceptDownloads: true });
    const page = await context.newPage();
    const privilegedRequests = [];
    page.on('request', request => {
      const url = new URL(request.url());
      if (url.searchParams.get('p') === 'secret.txt' || url.pathname === '/browser-leak') {
        privilegedRequests.push(request.url());
      }
    });
    for (const filename of ['malicious.html', 'malicious.svg']) {
      const target = `${baseUrl}/f?p=${filename}&pin=1234`;
      for (const [method, range] of [['GET', false], ['HEAD', false], ['GET', true]]) {
        const response = await context.request.fetch(target, {
          method,
          headers: range ? { Range: 'bytes=0-19' } : {},
        });
        assert.equal(response.status(), range ? 206 : 200);
        const headers = response.headers();
        assert.match(headers['content-disposition'], /^attachment;/);
        assert.match(headers['content-security-policy'], /sandbox;/);
        assert.match(headers['content-security-policy'], /default-src 'none'/);
        assert.doesNotMatch(headers['content-security-policy'], /allow-scripts|allow-same-origin/);
        assert.equal(headers['x-content-type-options'], 'nosniff');
        await response.dispose();
      }
      await page.goto(`${baseUrl}/?pin=1234`);
      const [download] = await Promise.all([
        page.waitForEvent('download', { timeout: 5000 }),
        page.getByRole('link', { name: filename, exact: true }).click(),
      ]);
      assert.equal(download.suggestedFilename(), filename);
      assert.equal(await download.failure(), null);
      await page.waitForLoadState('networkidle');
      assert.equal(await page.evaluate(() => Boolean(globalThis.__mpSharedScriptRan)), false);
      assert.deepEqual(privilegedRequests, [], 'Shared script requested privileged fixture files');
      await download.delete();
      console.log(`${filename}: attachment downloaded, script and privileged requests absent`);
    }
    await context.close();
  } finally {
    await browser.close();
  }
}

main().catch(error => {
  console.error(error);
  process.exitCode = 1;
});

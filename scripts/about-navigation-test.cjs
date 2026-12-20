const { chromium } = require('playwright');
const assert = require('node:assert/strict');
const base = 'http://127.0.0.1:8080';

async function main() {
  const browser = await chromium.launch({channel:'msedge'});
  try {
    for (const width of [390, 1440]) for (const theme of ['light', 'dark']) {
      for (const [username, password] of [
        ['261201','Campus123!'], ['teacher.elena','Teach123!'], ['admin','Admin123!']
      ]) {
        const context = await browser.newContext({viewport:{width,height:900}});
        const page = await context.newPage();
        const errors = [];
        page.on('pageerror', error => errors.push(error.message));
        await page.goto(base);
        await page.locator('#public-header').waitFor();
        await page.selectOption('#themeMode', theme);
        await page.getByRole('link',{name:'Sign In',exact:true}).click();
        assert.equal(await page.evaluate(()=>document.activeElement.id),'username');
        await page.locator('#public-header').getByRole('link',{name:'About Us'}).click();
        await page.waitForURL(base+'/about');
        await page.getByRole('link',{name:'Sign In',exact:true}).click();
        await page.waitForURL(base+'/');
        await page.fill('#username', username);
        await page.fill('#password', password);
        await page.locator('#login-form .login-submit').click();
        await page.locator('#appShell').waitFor();
        assert.equal(await page.locator('#public-header').isVisible(),false);
        const about = width <= 850 ? page.locator('.mobile-about') : page.locator('.sidebar-about');
        await about.click();
        await page.waitForURL(base+'/about');
        const back = page.getByRole('link',{name:'Back to portal'});
        await back.waitFor();
        assert.equal(await page.locator('html').getAttribute('data-theme'),theme);
        await back.click();
        await page.waitForURL(base+'/');
        await page.locator('#appShell').waitFor();
        assert.equal(await page.locator('html').getAttribute('data-theme'),theme);
        assert.deepEqual(errors,[]);
        await context.close();
      }
      console.log('PASS', width, theme, 'anonymous and three role round trips');
    }
  } finally { await browser.close(); }
}
main().catch(error=>{console.error(error);process.exitCode=1});

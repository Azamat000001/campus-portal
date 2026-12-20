const assert = require('node:assert/strict');
const { chromium } = require('playwright');
const phase = process.argv[2];
if (!['before','after'].includes(phase)) throw Error('Expected before or after');
const output = 'target/visual-review/'+phase;
const base = 'http://127.0.0.1:18765';

(async()=>{
  const browser = await chromium.launch({channel:'msedge'});
  const errors = [];
  async function open(width,height) {
    const ctx = await browser.newContext({viewport:{width,height},reducedMotion:'reduce'});
    const page = await ctx.newPage();
    page.on('pageerror', error=>errors.push(error.message));
    return page;
  }
  async function capture(page,name) {
    await page.evaluate(async()=>{
      await document.fonts.ready;
      for (const img of document.querySelectorAll('img')) {
        if(!img.getClientRects().length) continue;
        img.loading='eager';
        await img.decode();
      }
    });
    assert(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth), 'Horizontal overflow: '+name);
    await page.screenshot({path:output+'/'+name+'.png',animations:'disabled',fullPage:!name.startsWith('about')});
  }
  try {
    for(const width of [1440,390]){
      const format=width===1440?'desktop':'mobile';
      const publicPage=await open(width,width===1440?980:844);
      await publicPage.goto(base);
      for(const theme of ['light','dark']){
        await publicPage.selectOption('#themeMode',theme);
        await capture(publicPage,'login-'+format+'-'+theme);
        await publicPage.goto(base+'/about');
        await capture(publicPage,'about-'+format+'-'+theme);
        await publicPage.goto(base);
      }
      await publicPage.context().close();
      for(const [role,username,password] of [
        ['student','261201','Campus123!'],['teacher','teacher.elena','Teach123!'],['admin','admin','Admin123!']
      ]){
        const page=await open(width,width===1440?980:844);
        await page.goto(base);
        await page.fill('#username',username);
        await page.fill('#password',password);
        await page.click('#login-form .login-submit');
        await page.locator('#view .stat').first().waitFor();
        for(const theme of ['light','dark']){
          await page.selectOption('#themeMode',theme);
          assert.equal(await page.locator('html').getAttribute('data-theme'),theme);
          if(width===1440) {
            for(const size of [320,390,768,1024,1440,1920]) {
              await page.setViewportSize({width:size,height:980});
              assert(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth),
                'Horizontal overflow: '+role+' '+theme+' '+size);
            }
            await page.setViewportSize({width,height:980});
          }
          await capture(page,role+'-'+format+'-'+theme);
          if(role==='student'){
            await page.click('#support-fab');
            await capture(page,'campus-ai-'+format+'-'+theme);
            await page.keyboard.press('Escape');
          }
        }
        await page.context().close();
      }
    }
    assert.deepEqual(errors,[]);
    console.log('Screenshots saved to '+output);
  } finally { await browser.close(); }
})().catch(error=>{console.error(error);process.exitCode=1;});

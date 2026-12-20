const {chromium}=require('playwright');
const assert=require('node:assert/strict');
const base='http://127.0.0.1:8080';
const locales={ru:'ru-RU',en:'en-US',ky:'ky-KG'};
async function main(){
 const browser=await chromium.launch({channel:'msedge'});
 try{
  for(const role of [
   ['261201','Campus123!','STUDENT'],['teacher.elena','Teach123!','TEACHER'],['admin','Admin123!','ADMIN']
  ]){
   const context=await browser.newContext();
   const p=await context.newPage();
   const errors=[];
   p.on('pageerror',e=>errors.push(e.message));
   p.setDefaultTimeout(10000);
   await p.goto(base);
   assert.equal(await p.locator('html').getAttribute('lang'),'ru');
   const authMessages=[];
   for(const locale of Object.values(locales)) {
    const response=await p.request.get(base+'/api/auth/me',{headers:{'Accept-Language':locale}});
    assert.equal(response.status(),401);
    authMessages.push((await response.json()).message);
   }
   assert.equal(new Set(authMessages).size,3);
   await p.fill('#username',role[0]);await p.fill('#password',role[1]);
   await p.click('#login-form .login-submit');await p.locator('#appShell').waitFor();
   for(const lang of Object.keys(locales))for(const theme of ['light','dark']){
    await p.locator('.top-actions [data-language-switcher] select').selectOption(lang);
    await p.selectOption('#themeMode',theme);
    await p.locator('#view .stat').first().waitFor();
    assert.equal(await p.locator('html').getAttribute('lang'),lang);
    assert.equal(await p.evaluate(()=>I18n.locale()),locales[lang]);
    for(const width of [390,1440]){
     await p.setViewportSize({width,height:900});
     assert(await p.evaluate(()=>document.documentElement.scrollWidth<=innerWidth),role[2]+' '+lang+' '+width);
     if(role[2]==='STUDENT'&&theme==='light'&&width===1440)
      await p.screenshot({path:'docs/screenshots/i18n-'+lang+'.png',animations:'disabled'});
    }
   }
   await p.setViewportSize({width:1440,height:900});
   const pages=await p.locator('#nav button').evaluateAll(buttons=>buttons
     .filter(b=>getComputedStyle(b).display!=='none').map(b=>b.dataset.page));
   for(const lang of Object.keys(locales)) {
    await p.locator('.top-actions [data-language-switcher] select').selectOption(lang);
    for(const page of pages) {
     await p.locator('#nav button[data-page="'+page+'"]').click();
     await p.waitForFunction(page=>{
      const view=document.querySelector('#view');
      return view.dataset.page===page && !view.querySelector('.placeholder');
     },page);
     assert.equal(await p.locator('#view > section.panel.empty').count(),0,role[2]+' '+lang+' '+page);
    }
   }
   await p.reload();await p.locator('#appShell').waitFor();
   assert.equal(await p.locator('html').getAttribute('lang'),'ky');
   await p.locator('.sidebar-about').click();await p.waitForURL(base+'/about');
   assert.equal(await p.locator('html').getAttribute('lang'),'ky');
   for(const lang of Object.keys(locales)){
    await p.locator('[data-language-switcher] select').selectOption(lang);
    assert.equal(await p.locator('html').getAttribute('lang'),lang);
    assert(await p.locator('.about-disclosure').isVisible());
   }
   await p.locator('[data-portal-return]').first().click();await p.locator('#appShell').waitFor();
   assert.deepEqual(errors,[]);
   console.log('PASS',role[2], 'languages, themes, widths, persistence and About');
   await context.close();
  }
 }finally{await browser.close()}
}
main().catch(e=>{console.error(e);process.exitCode=1});

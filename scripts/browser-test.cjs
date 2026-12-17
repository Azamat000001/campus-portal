const { chromium } = require('playwright');
const assert = require('node:assert/strict');
const base = 'http://127.0.0.1:18765';
// Compare computed sRGB foregrounds against the composite of ancestor backgrounds.
function contrast(el, focus) {
  const rgb = color => color.match(/[\d.]+/g).map(Number);
  const blend = (fg,bg) => fg.slice(0,3).map((v,i)=>bg[i]+(v-bg[i])*(fg[3]??1));
  const light = c => c.map(v=>v/255).map(v=>v<=0.04045?v/12.92:((v+0.055)/1.055)**2.4)
    .reduce((sum,v,i)=>sum+v*[0.2126,0.7152,0.0722][i],0);
  const style=getComputedStyle(el);
  if(focus && (style.outlineStyle==='none'||!parseFloat(style.outlineWidth))) return 0;
  let bg=[255,255,255];
  const layers=[];
  for(let node=focus?el.parentElement:el;node;node=node.parentElement)
    layers.unshift(rgb(getComputedStyle(node).backgroundColor));
  for(const layer of layers) bg=blend(layer,bg);
  const a=light(bg), b=light(blend(rgb(focus?style.outlineColor:style.color),bg));
  return (Math.max(a,b)+0.05)/(Math.min(a,b)+0.05);
}

async function dashboardMatrix(p, role) {
  const mode=p.locator('#themeMode');
  const stat=p.locator('#view .stat').first();
  await mode.selectOption('system');
  for(const colorScheme of ['dark','light']) {
    await p.emulateMedia({colorScheme,reducedMotion:'reduce'});
    await p.waitForSelector('html[data-theme='+colorScheme+']');
  }
  for(const theme of ['light','dark']) {
    await p.emulateMedia({colorScheme:theme==='light'?'dark':'light'});
    await mode.selectOption(theme);
    await p.reload();
    await stat.waitFor();
    assert.equal(await mode.inputValue(),theme);
    assert.equal(await p.locator('html').getAttribute('data-theme'),theme);
    for(const width of [320,390,768,1024,1440,1920]) {
      const label=[role,theme,width].join(' ');
      await p.setViewportSize({width,height:width<768?844:1050});
      await p.evaluate(async()=>{await document.fonts.ready; window.scrollTo(0,0)});
      assert(await stat.isVisible(),label);
      assert(await stat.evaluate(el=>{
        const rect=el.getBoundingClientRect();
        return rect.left>=-1 && rect.right<=innerWidth+1 && rect.top<innerHeight;
      }),label+' first metric outside viewport');
      assert(await p.evaluate(()=>document.documentElement.scrollWidth<=innerWidth),label+' horizontal overflow');
      if(width===1440) {
        await p.screenshot({path:'docs/screenshots/'+role+'-'+theme+'.png',animations:'disabled'});
        const button=p.locator('button[data-page=overview]');
        await button.focus();
        await p.keyboard.press('Tab');
        await p.keyboard.press('Shift+Tab');
        assert(await button.evaluate(el=>el.matches(':focus-visible')),label+' keyboard focus');
        for(const [element,focus,min] of [[button,true,3],[button,false,4.5],[mode,false,4.5]]) {
          const ratio=await element.evaluate(contrast,focus);
          assert(ratio>=min,label+' '+(focus?'focus':'text')+' contrast '+ratio+' required '+min);
        }
      }
    }
    console.log('PASS',role,theme,'six dashboard widths, contrast, keyboard and persistence');
  }
}

async function main() {
  assert.equal(process.env.DB_URL, 'jdbc:postgresql://localhost:5432/campus_portal_test?currentSchema=browserqa');
  const browser = await chromium.launch({channel:'msedge'});
  try {
    const errors = [];
    async function page(width=1366) {
      const p = await browser.newPage({viewport:{width,height:850}});
      p.setDefaultTimeout(5000);
      p.on('pageerror', e=>errors.push(e.message));
      p.on('response', r=>{if(r.status()>=500) errors.push(r.url())});
      await p.goto(base);
      return p;
    }
    async function api(p,path,code=200,data,method='POST') {
      const req=p.request;
      let headers={};
      if(data) {
        const csrf=await (await req.get(base+'/api/auth/csrf')).json();
        headers[csrf.headerName]=csrf.token;
      }
      const res=await req.fetch(base+'/api/'+path,{method:data?method:'GET',data,headers});
      if(code) assert.equal(res.status(),code,path+' returned '+res.status());
      return res;
    }
    async function login(user,password,role,width) {
      const p=await page(width);
      await p.fill('#username',user);
      await p.fill('#password',password);
      await p.click('.login-submit');
      await p.waitForSelector('#appShell:visible');
      const me=await (await api(p,'auth/me')).json();
      assert.equal(me.role,role);
      await p.waitForLoadState('networkidle');
      console.log(role, 'dashboard', await p.locator('#view').innerText().then(t=>t.slice(0,40)));
      assert(await p.locator('#view .stat').first().isVisible());
      assert(await p.locator('#view').evaluate(el=>el.getBoundingClientRect().left<innerWidth));
      assert(await p.evaluate(()=>document.documentElement.scrollWidth<=innerWidth));
      await p.screenshot({path:'target/'+role+'.png'});
      return p;
    }
    const anon=await page();
    await anon.fill('#username','invalid');
    await anon.fill('#password','invalid');
    await anon.press('#password','Enter');
    await anon.waitForSelector('#login-error:not(:empty)');
    assert.equal(await anon.inputValue('#username'),'invalid');
    await api(anon,'students',403);
    const s=await login('261201','Campus123!','STUDENT',390);
    const t=await login('teacher.elena','Teach123!','TEACHER');
    const admin=await login('admin','Admin123!','ADMIN');
    for(const [p,role] of [[s,'STUDENT'],[t,'TEACHER'],[admin,'ADMIN']]) await dashboardMatrix(p,role);
    await s.setViewportSize({width:390,height:844});
    await admin.setViewportSize({width:390,height:844});
    await admin.press('[data-page=people]','Enter');
    await admin.waitForSelector('[data-recovery]');
    assert(await admin.evaluate(()=>document.documentElement.scrollWidth<=innerWidth));
    await s.press('[data-page=grades]','Enter');
    await s.waitForSelector('[data-page=grades][aria-current=page]');
    for(const p of [s,t]) {
      await api(p,'admin/summary',403);
      await api(p,'admin/students',403,{role:'ADMIN'});
    }
    await api(s,'students/2',403);
    assert.equal((await admin.request.post(base+'/api/admin/students',{data:{}})).status(),403);
    await api(admin,'admin/students',400,{});
    const groupId=(await (await api(admin,'admin/groups')).json())[0].id;
    const body={fullName:'QA Synthetic',email:'qa'+Date.now()+'@example.invalid',groupId,contractTotal:100,contractPaid:0};
    const results=await Promise.all([1,2].map(()=>api(admin,'admin/students',0,body)));
    assert.deepEqual(results.map(r=>r.status()).sort(),[201,409]);
    const {id,login:username,temporaryPassword}=await results.find(r=>r.status()===201).json();
    const audit=await (await api(admin,'notifications/audit')).json();
    assert(audit.some(a=>a.action==='STUDENT_CREATED' && a.objectId===id));
    const user=await page();
    await api(user,'auth/login',200,{username,password:temporaryPassword});
    const path='admin/students/'+id;
    for(const enabled of [false,true]) await api(admin,path+'/enabled',200,{enabled},'PATCH');
    await api(user,'auth/me',401);
    const expired=await (await api(admin,path+'/recovery',200,{})).json();
    assert(Number.isSafeInteger(id));
    require('node:child_process').execFileSync('C:/Program Files/PostgreSQL/18/bin/psql.exe',
      ['-X','-w','-h','localhost','-p','5432','-U','postgres','-d','campus_portal_test','-v','ON_ERROR_STOP=1',
        '-c',"UPDATE browserqa.user_accounts SET reset_expires_at=now()-interval '1 second' WHERE student_id="+id]);
    await api(user,'auth/recovery',400,{token:expired.token,password:crypto.randomUUID()});
    const {token}=await (await api(admin,path+'/recovery',200,{})).json();
    const password=crypto.randomUUID();
    await anon.goto(base+'/#reset='+token);
    await anon.reload();
    await anon.fill('#new-password',password);
    await anon.fill('#confirm-password',password);
    const reset=anon.waitForResponse(r=>r.url().endsWith('/auth/recovery'));
    await anon.click('#recovery-form button');
    assert.equal((await reset).status(),204);
    await api(user,'auth/recovery',400,{token,password});
    await api(user,'auth/login',200,{username,password});
    await api(user,'auth/logout',204,{});
    await api(user,'auth/me',401);
    for(let i=0;i<6;i++) await api(user,'auth/login',i<5?401:429,{username:'qa-invalid',password:'bad'});
    assert.deepEqual(errors,[]);
    console.log('PASS role boundaries, CSRF, concurrent creation, audit, block, recovery, logout, throttle');
  } finally { await browser.close(); }
}
main().catch(e=>{console.error(e); process.exitCode=1});

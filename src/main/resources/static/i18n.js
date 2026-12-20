/* Only source-authored strings are translated. API values and user text remain untouched. */
window.I18n = (() => {
  const dictionary = window.CAMPUS_TRANSLATIONS;
  const locales = {ru:'ru-RU', en:'en-US', ky:'ky-KG'};
  const names = {ru:'RU — Русский', en:'EN — English', ky:'KY — Кыргызча'};
  const escape = s => s.replace(/[.*+?^$(){}|\[\]\\]/g, '\\$&');
  const keys = Object.keys(dictionary).filter(k=>k.length>1 || /\p{Script=Cyrillic}/u.test(k)).sort((a,b)=>b.length-a.length);
  const word = /[\p{L}\p{N}]/u;
  const pattern = new RegExp(keys.map(k =>
    (word.test(k[0])?'(?<![\\p{L}\\p{N}])':'') + escape(k) +
    (word.test(k[k.length-1])?'(?![\\p{L}\\p{N}])':'')).join('|'), 'gu');
  let language='ru';
  try { const saved=localStorage.getItem('campus.language'); if(saved in locales) language=saved; } catch {}
  document.documentElement.lang=language;
  const nodes=[], attributes=[];
  const t = key => dictionary[key]?.[language] ?? key;
  const fragment = source => language==='ru'
    ? source.replace(pattern, key=>dictionary[key]?.ru ?? key)
    : source.replace(pattern, key=>dictionary[key]?.[language] ?? key);
  const tpl = (strings,...values) => strings.reduce((out,part,i)=>out+fragment(part)+(i<values.length?String(values[i]):''),'');
  function refreshStatic() {
    for(const [node,original] of nodes) node.nodeValue=t(original.trim())===original.trim()
      ? original : original.replace(original.trim(),t(original.trim()));
    for(const [el,name,original] of attributes) el.setAttribute(name,t(original));
    document.documentElement.lang=language;
    document.querySelectorAll('[data-language-switcher] select').forEach(s=>{
      s.value=language; s.setAttribute('aria-label',t('Язык интерфейса'));
    });
  }
  function setLanguage(next,save=true) {
    if(!(next in locales) || next===language) return;
    language=next;
    if(save) try {localStorage.setItem('campus.language',next)} catch {}
    refreshStatic();
    document.dispatchEvent(new CustomEvent('campus:language',{detail:language}));
  }
  function init() {
    // Capture only the original page, before application scripts insert any user data.
    const walker=document.createTreeWalker(document.documentElement,NodeFilter.SHOW_TEXT);
    while(walker.nextNode()) {
      const node=walker.currentNode;
      if(node.parentElement?.closest('script,style,[data-no-i18n]') || !node.nodeValue.trim()) continue;
      nodes.push([node,node.nodeValue]);
    }
    for(const el of document.querySelectorAll('[placeholder],[title],[aria-label],[alt]')) {
      for(const name of ['placeholder','title','aria-label','alt'])
        if(el.hasAttribute(name)) attributes.push([el,name,el.getAttribute(name)]);
    }
    for(const host of document.querySelectorAll('[data-language-switcher]')) {
      host.innerHTML='<svg aria-hidden="true" width="19" height="19" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7"><circle cx="12" cy="12" r="9"/><ellipse cx="12" cy="12" rx="4" ry="9"/><path d="M3 12h18"/></svg>';
      const select=document.createElement('select');
      for(const [code,name] of Object.entries(names)) select.add(new Option(name,code));
      select.onchange=()=>setLanguage(select.value);
      host.append(select);
    }
    refreshStatic();
  }
  window.addEventListener('storage',e=>{if(e.key==='campus.language') setLanguage(e.newValue in locales?e.newValue:'ru',false)});
  function date(value,options={dateStyle:'medium'}) {
    if (!value) return '—';
    const parsed=new Date(/^\d{4}-\d{2}-\d{2}$/.test(String(value)) ? value+'T12:00:00' : value);
    return Number.isNaN(parsed.getTime()) ? String(value) : new Intl.DateTimeFormat(locales[language],options).format(parsed);
  }
  function time(value) {
    if (!value) return '—';
    const parsed=new Date('2000-01-01T'+String(value).slice(0,8));
    return Number.isNaN(parsed.getTime()) ? String(value) : new Intl.DateTimeFormat(locales[language],{timeStyle:'short'}).format(parsed);
  }
  const number=(value,options={})=>new Intl.NumberFormat(locales[language],options).format(Number(value));
  const status=code=>{
    const labels={CANCELLED:'Отменено',MOVED:'Перенесено',ACTIVE:'Активно',PRESENT:'Присутствовал',
      ABSENT:'Отсутствовал',LATE:'Опоздал',EXCUSED:'Уважительная причина',NEW:'Новое',
      SUBMITTED:'Сдано',GRADED:'Проверено',DRAFT:'Черновик',PUBLISHED:'Опубликовано'};
    return labels[code] ? t(labels[code]) : code;
  };
  return {t,fragment,tpl,init,setLanguage,date,time,number,status,locale:()=>locales[language],language:()=>language};
})();

const fs=require('node:fs'),vm=require('node:vm'),assert=require('node:assert/strict');
const root='src/main/resources/static/';
const ctx={window:{addEventListener(){}},document:{documentElement:{},querySelectorAll(){return []},dispatchEvent(){}},
 localStorage:{getItem(){return null},setItem(){}},CustomEvent:class{}};
vm.createContext(ctx);
for(const name of ['translations.js','i18n.js'])vm.runInContext(fs.readFileSync(root+name,'utf8'),ctx);
const dictionary=ctx.window.CAMPUS_TRANSLATIONS;
for(const [key,value] of Object.entries(dictionary))
 for(const language of ['ru','en','ky'])
  assert.equal(typeof value[language],'string',key+' '+language),assert(value[language].trim(),key+' '+language);
for(const language of ['en','ky']){
 ctx.window.I18n.setLanguage(language);
 for(const file of ['app.js','components.js','offerings.js','payments.js','tasks.js','structure.js','assistant.js','theme.js']){
  const source=fs.readFileSync(root+file,'utf8');
  const pattern=/I18n\.fragment\(('(?:\\.|[^'\\])*'|"(?:\\.|[^"\\])*")\)/gu;
  for(const match of source.matchAll(pattern)){
   const literal=vm.runInNewContext(match[1]);
   if(language==='en') assert(!/\p{Script=Cyrillic}/u.test(ctx.window.I18n.fragment(literal)),file+' untranslated: '+literal);
  }
 }
}
console.log('PASS',Object.keys(dictionary).length,'keys per language and source fragments');

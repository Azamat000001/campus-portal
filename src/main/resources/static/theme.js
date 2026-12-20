(() => {
  const system=matchMedia('(prefers-color-scheme: dark)');
  let mode='system';
  try { mode=localStorage.getItem('campus.theme')||mode; } catch {}
  if(!['dark','light','system'].includes(mode)) mode='system';
  function apply() {
    document.documentElement.dataset.theme=mode==='system'?(system.matches?'dark':'light'):mode;
  }
  apply();
  system.addEventListener('change',apply);
  document.addEventListener('DOMContentLoaded',()=>{
    const select=document.querySelector('#themeMode');
    if (select) select.value=mode;
    if (select) select.onchange=()=>{
      mode=select.value;
      apply();
      try {localStorage.setItem('campus.theme',mode)} catch {}
    };
    const button=document.querySelector('#reveal');
    if (!button) return;
    document.addEventListener('campus:language',()=>{
      button.textContent=I18n.t(document.querySelector('#password').type==='text'?'Скрыть пароль':'Показать пароль');
    });
    button.onclick=()=>{
      const input=document.querySelector('#password');
      const show=input.type==='password';
      input.type=show?'text':'password';
      button.textContent=show?I18n.fragment('Скрыть пароль'):I18n.fragment('Показать пароль');
      button.setAttribute('aria-pressed',show);
    };
  });
})();

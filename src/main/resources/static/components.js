const outlines={
 structure:'M2 9l10-6 10 6H2zM5 12v6M12 12v6M19 12v6M2 21h20',
 offerings:'M3 4h18v16H3zM3 9h18M9 9v11M13 13h4M13 16h4',
 terms:'M3 5h18v16H3zM3 10h18M8 3v4M16 3v4M8 15h8',
 overview:'M3 3h7v7H3zM14 3h7v7h-7zM3 14h7v7H3zM14 14h7v7h-7z',
 schedule:'M3 5h18v16H3zM3 10h18M8 3v4M16 3v4',
 grades:'M4 20V9h4v11zM10 20V4h4v16zM16 20V12h4v8z',
 attendance:'M21 12a9 9 0 1 1-18 0 9 9 0 0 1 18 0M8 12l3 3 5-6',
 assignments:'M5 3h10l4 4v14H5zM9 11h6M9 15h5M14 3v5h5',
 courses:'M12 6Q7 3 2 5v14q5-2 10 1 5-3 10-1V5q-5-2-10 1v14',
 finance:'M3 5h18v14H3zM3 10h18M7 15h4',
 notifications:'M5 16h14l-2-4V9a5 5 0 0 0-10 0v3zM10 20h4',
 people:'M15 8a4 4 0 1 1-8 0 4 4 0 0 1 8 0M3 21a8 7 0 0 1 16 0M17 5q6 3 1 7',
 audit:'M4 4v6h6M4 10a9 9 0 1 1 0 6M12 7v6l4 2',
 logout:'M10 4H4v16h6M9 12h12m-5-5 5 5-5 5'
};
function glyph(name){
  return '<svg aria-hidden="true" width="19" height="19" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round"><path d="'+outlines[name.split('-')[0]]+'"/></svg>';
}
document.querySelectorAll('#nav button').forEach(b=>b.firstElementChild.outerHTML=glyph(b.dataset.page));
document.querySelector('#logoutBtn').innerHTML=glyph('logout');
document.querySelector('.icon-button').firstChild.replaceWith(...new DOMParser().parseFromString(glyph('notifications'),'text/html').body.children);
function campusDate() {
  return new Intl.DateTimeFormat('sv-SE',{timeZone:'Asia/Bishkek'}).format(new Date());
}
function previousLesson(day) {
  const d=new Date(campusDate()+'T12:00:00Z');
  d.setUTCDate(d.getUTCDate()-(d.getUTCDay()+7-day)%7);
  return d.toISOString().slice(0,10);
}
const shortDate=value=>I18n.date(value,{day:'numeric',month:'short'});
function shortcut(page,title) {
  return '<button class="link-btn" data-go="'+page+'">'+title+' →</button>';
}
function entry(title,detail,value=''){
  return '<div class="entry"><div><b>'+escapeHtml(title)+'</b><small>'+escapeHtml(detail)+'</small></div>'+value+'</div>';
}
function list(items,format,empty){
  return items.length?items.map(format).join(''):'<div class="empty">'+empty+'</div>';
}
function lessons(items) {
  return panel(I18n.fragment('Ближайшие занятия'),list(items,x=>
    '<div class="session"><time>'+escapeHtml(I18n.time(x.startsAt))+'<small>'+shortDate(x.date)+'</small></time><div><b>'+escapeHtml(x.course)+'</b><small>'+escapeHtml(x.teacher)+'</small></div><span class="badge">'+escapeHtml(x.room||'—')+'</span></div>',
    I18n.fragment('Нет предстоящих занятий')),shortcut('schedule',I18n.fragment('Календарь')));
}
function inbox(items){
  return panel(I18n.fragment('Уведомления'),list(items.slice(0,3),n=>entry(n.title,n.message),I18n.fragment('Новых уведомлений нет')),shortcut('notifications',I18n.fragment('Все')));
}
function progressBar(value,label){
  return '<progress aria-label="'+label+'" max="100" value="'+Math.max(0,Math.min(100,Number(value)))+'"></progress>';
}
function recentGrades(items){
  return panel(I18n.fragment('Последние оценки'),list(items.slice(0,5),g=>entry(g.student||g.course,g.assessment,'<span class="score">'+Number(g.score)+'</span>'),I18n.fragment('Оценок пока нет')),shortcut('grades',I18n.fragment('Журнал')));
}
function installControls(){

  new MutationObserver(()=>{
    view.querySelectorAll('input, select, textarea').forEach(el=>{
      if(!el.hasAttribute('aria-label')&&!el.labels?.length) {
        const labels={studentId:I18n.fragment('Студент'),courseId:I18n.fragment('Курс'),teacherId:I18n.fragment('Преподаватель'),groupId:I18n.fragment('Группа'),dueAt:I18n.fragment('Срок сдачи'),credits:I18n.fragment('Кредиты'),capacity:I18n.fragment('Количество мест')};
        el.setAttribute('aria-label',el.placeholder||labels[el.name]||el.name||el.id||I18n.fragment('Значение'));
      }
    });
  }).observe(view,{childList:true,subtree:true});
}
async function termsPage(){
  const {years,semesters}=await api('/admin/terms');
  const dates=t=>t.startsOn+' — '+t.endsOn;
  const fields=I18n.tpl`<label>Название<input name="name" maxlength="80" required></label>
    <label>Начало<input type="date" name="startsOn" required></label>
    <label>Окончание<input type="date" name="endsOn" required></label>
    <p role="alert"></p><button class="primary">Добавить</button>`;
  const forms=panel(I18n.fragment('Новый учебный год'),'<form id="years" class="term-form">'+fields+'</form>')+
    panel(I18n.fragment('Новый семестр'),years.length?I18n.tpl`<form id="semesters" class="term-form"><label>Учебный год
      <select name="academicYearId">${years.map(y=>'<option value="'+y.id+'">'+escapeHtml(y.name)+'</option>').join('')}</select></label>${fields}</form>`:I18n.fragment('Сначала добавьте учебный год.'));
  const periods=list(years,y=>'<h3>'+escapeHtml(y.name)+'</h3>'+dates(y)+
    list(semesters.filter(t=>t.academicYearId===y.id),t=>entry(t.name,dates(t)),I18n.fragment('Семестров пока нет')),I18n.fragment('Нет учебных периодов'));
  view.innerHTML='<div class="layout">'+panel(I18n.fragment('Академический календарь'),periods)+'<div>'+forms+'</div></div>';
  for(const form of view.querySelectorAll('.term-form')){
    form.onsubmit=async event=>{
      event.preventDefault();
      const input=Object.fromEntries(new FormData(form));
      if(input.academicYearId)input.academicYearId=Number(input.academicYearId);
      const submit=form.querySelector('button');
      submit.disabled=true;
      try{
        await api('/admin/terms/'+form.id,{method:'POST',body:JSON.stringify(input)});
        toast(I18n.fragment('Период добавлен'));
        navigate('terms');
      }catch(error){
        form.querySelector('[role=alert]').textContent=error.message;
      }finally{submit.disabled=false}
    };
  }
}


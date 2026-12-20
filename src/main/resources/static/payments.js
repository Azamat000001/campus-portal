async function showPayments(target,id) {
  const rows=await api('/students/'+id+'/payments');
  if(!rows.length){target.textContent='Нет данных по контракту';return}
  const {total,paid,opening}=rows[0];
  const status=Number(total)===Number(paid)?'Оплачено':Number(paid)>0?'Частичная оплата':'Ожидает оплаты';
  target.innerHTML=panel('Контракт',entry('Стоимость обучения',status,money(total))+
    entry('Оплачено','',money(paid))+progressBar(Number(total)?100*paid/total:100,'Доля оплаты')+
    entry('Остаток','',money(total-paid)))+
    panel('История платежей',(Number(opening)?entry('Ранее оплачено','Даты и квитанции не указаны',money(opening)):'')+
      list(rows.filter(p=>p.receipt),p=>entry('№ '+p.receipt,p.paidOn,money(p.amount)),'Нет зарегистрированных квитанций'));
}

async function paymentForm() {
  const students=await api('/students');
  if(!students.length)return;
  view.insertAdjacentHTML('afterbegin',panel('Регистрация платежа',`<form id="payment" class="toolbar">
    <label>Студент<select name="studentId">${students.map(s=>'<option value="'+s.id+'">'+escapeHtml(s.fullName)+' · '+s.id+'</option>').join('')}</select></label>
    <label>Квитанция<input name="receipt" maxlength="80" required></label>
    <label>Сумма, сом<input name="amount" type="number" step="0.01" min="0.01" required></label>
    <label>Дата<input name="paidOn" type="date" max="${campusDate()}" required></label>
    <button class="primary">Зарегистрировать</button><span role="alert"></span></form><div id="paymentDetails"></div>`));
  const form=$('#payment'),details=$('#paymentDetails');
  const picker=form.elements.studentId;
  const fail=e=>form.querySelector('[role=alert]').textContent=e.message;
  picker.onchange=()=>{
    const block=document.createElement('div');
    details.replaceChildren(block);
    showPayments(block,picker.value).catch(fail);
  };
  picker.onchange();
  form.onsubmit=async event=>{
    event.preventDefault();
    const {studentId,receipt,amount,paidOn}=Object.fromEntries(new FormData(form));
    if(!confirm('Зарегистрировать '+amount+' сом для '+picker.selectedOptions[0].textContent+'?'))return;
    const button=form.querySelector('button');
    button.disabled=true;
    try {
      await api('/students/'+studentId+'/payments',{method:'POST',body:JSON.stringify({receipt,amount,paidOn})});
      toast('Платёж зарегистрирован');
      navigate('finance-admin');
    }catch(e){fail(e)}finally{button.disabled=false}
  };
}

async function showPayments(target,id) {
  const rows=await api('/students/'+id+'/payments');
  if(!rows.length){target.textContent=I18n.fragment('Нет данных по контракту');return}
  const {total,paid,opening}=rows[0];
  const status=Number(total)===Number(paid)?I18n.fragment('Оплачено'):Number(paid)>0?I18n.fragment('Частичная оплата'):I18n.fragment('Ожидает оплаты');
  target.innerHTML=panel(I18n.fragment('Контракт'),entry(I18n.fragment('Стоимость обучения'),status,money(total))+
    entry(I18n.fragment('Оплачено'),'',money(paid))+progressBar(Number(total)?100*paid/total:100,I18n.fragment('Доля оплаты'))+
    entry(I18n.fragment('Остаток'),'',money(total-paid)))+
    panel(I18n.fragment('История платежей'),(Number(opening)?entry(I18n.fragment('Ранее оплачено'),I18n.fragment('Даты и квитанции не указаны'),money(opening)):'')+
      list(rows.filter(p=>p.receipt),p=>entry('№ '+p.receipt,I18n.date(p.paidOn),money(p.amount)),I18n.fragment('Нет зарегистрированных квитанций')));
}

async function paymentForm() {
  const students=await api('/students');
  if(!students.length)return;
  view.insertAdjacentHTML('afterbegin',panel(I18n.fragment('Регистрация платежа'),I18n.tpl`<form id="payment" class="toolbar">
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
    if(!confirm(I18n.fragment('Зарегистрировать ')+amount+I18n.fragment(' сом для ')+picker.selectedOptions[0].textContent+'?'))return;
    const button=form.querySelector('button');
    button.disabled=true;
    try {
      await api('/students/'+studentId+'/payments',{method:'POST',body:JSON.stringify({receipt,amount,paidOn})});
      toast(I18n.fragment('Платёж зарегистрирован'));
      navigate('finance-admin');
    }catch(e){fail(e)}finally{button.disabled=false}
  };
}

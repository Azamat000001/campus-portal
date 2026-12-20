const chat = $('#support-panel');
const messages = $('#chat-messages');
const chatInput = $('#chat-input');
const chatState = $('#chat-state');
const chatSend = $('#chat-send');
let chatOpener;
let chatBusy = false;

function openChat(event) {
  if (!currentUser) { $('#username').focus(); return; }
  chatOpener = event.currentTarget;
  chat.classList.add('open');
  chatOpener.setAttribute('aria-expanded','true');
  chatInput.focus();
}
function closeChat() {
  chat.classList.remove('open');
  chatOpener?.setAttribute('aria-expanded','false');
  chatOpener?.focus();
}
$('#support-fab').onclick = openChat;
$('#support-open').onclick = openChat;
$('#support-close').onclick = closeChat;
chat.addEventListener('keydown', event => {
  if (event.key === 'Escape') closeChat();
});

// Render a small Markdown subset using text nodes. Links and HTML stay inert.
function inlineMarkdown(target, line) {
  for (const part of line.split(/(\x60[^\x60\n]+\x60|\*\*[^*\n]+\*\*)/g)) {
    const tag = part.startsWith('\x60') && part.endsWith('\x60') && part.length > 1 ? 'code'
      : part.startsWith('**') && part.endsWith('**') && part.length > 4 ? 'strong' : null;
    if (!tag) { target.append(document.createTextNode(part)); continue; }
    const element = document.createElement(tag);
    element.textContent = part.slice(tag === 'code' ? 1 : 2, tag === 'code' ? -1 : -2);
    target.append(element);
  }
}

function renderMarkdown(target, content) {
  let code = null;
  let list = null;
  for (const line of content.split('\n')) {
    if (/^\s*\x60{3}/.test(line)) {
      list = null;
      if (code) { code = null; continue; }
      const pre = document.createElement('pre');
      code = document.createElement('code');
      pre.append(code);
      target.append(pre);
      continue;
    }
    if (code) { code.append(document.createTextNode(line + '\n')); continue; }
    const bullet = line.match(/^\s*[-*]\s+(.+)/);
    if (bullet) {
      if (!list) { list = document.createElement('ul'); target.append(list); }
      const item = document.createElement('li');
      inlineMarkdown(item, bullet[1]);
      list.append(item);
      continue;
    }
    list = null;
    if (!line.trim()) continue;
    const heading = line.match(/^#{1,6}\s+(.+)/);
    const para = document.createElement(heading ? 'strong' : 'p');
    inlineMarkdown(para, heading ? heading[1] : line);
    target.append(para);
  }
}

const fallbackReasons = () => ({
  DISABLED:I18n.fragment('Gemini отключён'), MISSING_KEY:I18n.fragment('API-ключ не настроен'),
  INVALID_MODEL:I18n.fragment('Некорректная модель'), AUTHORIZATION:I18n.fragment('Ошибка авторизации Gemini'),
  MODEL_UNAVAILABLE:I18n.fragment('Модель недоступна'), QUOTA:I18n.fragment('Квота Gemini исчерпана'),
  TIMEOUT:I18n.fragment('Время ожидания истекло'), NETWORK:I18n.fragment('Ошибка сети'),
  EMPTY_RESPONSE:I18n.fragment('Пустой ответ Gemini'), PROVIDER_ERROR:I18n.fragment('Ошибка сервиса Gemini'),
  NO_CONSENT:I18n.fragment('Нет согласия на отправку'), PRIVATE_REQUEST:I18n.fragment('Запрос обработан локально'),
  LOCAL_BUDGET:I18n.fragment('Достигнут дневной лимит')
});

function addChatMessage(text, kind, source, reason) {
  const node = document.createElement('div');
  node.className = 'chat-bubble ' + kind;
  if (kind === 'assistant') {
    if (source) {
      const label = document.createElement('small');
      label.className = 'chat-source';
      label.dataset.source=source;
      if(reason) label.dataset.reason=reason;
      label.textContent = source === 'gemini' ? I18n.t('Gemini AI')
        : source === 'fallback' ? I18n.t('Fallback Mode') : source === 'blocked' ? I18n.fragment('Gemini AI · ограничение')
        : source === 'limit' ? I18n.fragment('Лимит запросов') : source === 'error' ? I18n.fragment('Ошибка соединения') : I18n.t('Local Assistant');
      if (source === 'fallback' && fallbackReasons()[reason]) label.textContent += ' · ' + fallbackReasons()[reason];
      node.append(label);
    }
    if (source === 'gemini') renderMarkdown(node, text);
    else {
      const body = document.createElement('div');
      body.textContent = text;
      node.append(body);
    }
  } else node.textContent = text;
  messages.append(node);
  while (messages.childElementCount > 30) messages.firstElementChild.remove();
  messages.scrollTop = messages.scrollHeight;
}

function setChatBusy(busy, status = '') {
  chatBusy = busy;
  chatSend.disabled = busy;
  $('#chat-clear').disabled = busy;
  chatState.textContent = status;
}

async function askAssistant(text, allowExternal = $('#chat-consent').checked) {
  if (chatBusy || !currentUser || !text.trim() || text.length > 1200) return;
  addChatMessage(text, 'user');
  setChatBusy(true, I18n.fragment('Готовлю ответ…'));
  try {
    const result = await api('/support/chat', {method:'POST', body:JSON.stringify({message:text,allowExternal})});
    addChatMessage(result.reply, 'assistant', result.source, result.reason);
  } catch {
    addChatMessage(I18n.fragment('Не удалось получить ответ. Повторите позже.'), 'assistant', 'error');
  } finally { setChatBusy(false); }
}

$('#chat-form').onsubmit = event => {
  event.preventDefault();
  const text = chatInput.value.trim();
  if (chatBusy || !text) return;
  chatInput.value = '';
  askAssistant(text);
};
document.querySelectorAll('[data-question]').forEach(button => {
  button.onclick = () => askAssistant(I18n.t(button.dataset.question), button.dataset.local ? false : $('#chat-consent').checked);
});
$('#chat-clear').onclick = async () => {
  if (chatBusy) return;
  setChatBusy(true, I18n.fragment('Очищаю диалог…'));
  let status = '';
  try {
    await api('/support/chat', {method:'DELETE'});
    messages.replaceChildren();
    status = I18n.fragment('Диалог очищен');
  } catch { status = I18n.fragment('Не удалось очистить диалог. Повторите позже.'); }
  finally { setChatBusy(false, status); chatInput.focus(); }
};

document.addEventListener('campus:language',()=>{
  for(const label of messages.querySelectorAll('.chat-source')) {
    const source=label.dataset.source, reason=label.dataset.reason;
    label.textContent=source==='gemini'?I18n.t('Gemini AI')
      :source==='fallback'?I18n.t('Fallback Mode')
      :source==='blocked'?I18n.t('Gemini AI · ограничение')
      :source==='limit'?I18n.t('Лимит запросов')
      :source==='error'?I18n.t('Ошибка соединения'):I18n.t('Local Assistant');
    if(source==='fallback' && fallbackReasons()[reason]) label.textContent+=' · '+fallbackReasons()[reason];
  }
});

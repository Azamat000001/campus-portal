// The session remains server-side. Only the return label depends on authentication.
let portalSignedIn=false;
function updateReturnLabels() {
  if (!portalSignedIn) return;
  const labels=['Back to portal','Return to portal'];
  document.querySelectorAll('[data-return-label]').forEach((label,index)=>label.textContent=I18n.t(labels[index]));
}
fetch('/api/auth/me', {credentials:'same-origin', cache:'no-store'})
  .then(response=>{portalSignedIn=response.ok; updateReturnLabels();})
  .catch(()=>{});
document.addEventListener('campus:language',updateReturnLabels);

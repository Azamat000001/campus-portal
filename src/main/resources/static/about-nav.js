// The session remains server-side. Only the return label depends on authentication.
fetch('/api/auth/me', {credentials:'same-origin', cache:'no-store'})
  .then(response => {
    if (!response.ok) return;
    const labels = ['Back to portal', 'Return to portal'];
    document.querySelectorAll('[data-return-label]').forEach((label, index) => {
      label.textContent = labels[index];
    });
  })
  .catch(() => {});

// Tema y vista por parámetro de URL: ?theme=dark&view=desktop
(function () {
  const q = new URLSearchParams(location.search);
  document.documentElement.dataset.theme = q.get('theme') === 'dark' ? 'dark' : 'light';
  document.addEventListener('DOMContentLoaded', function () {
    document.body.dataset.view = q.get('view') === 'desktop' ? 'desktop' : (q.get('view') === 'all' ? 'all' : 'phones');
    // Los iconos son ligaduras de texto («check», «favorite»): que el lector de pantalla no las lea
    document.querySelectorAll('.ms').forEach(function (i) { i.setAttribute('aria-hidden', 'true'); });
  });
})();

/* Scripts próprios da página. O sorteio, único efeito dela, fica em sorteio.js. */
(function () {
  // 1. Marca no menu a seção que está no meio da tela. Só um sinal de onde a pessoa está: nada se move.
  var links = {};
  var meio = new IntersectionObserver(function (vistas) {
    vistas.forEach(function (v) {
      var link = links[v.target.id];
      if (v.isIntersecting) link.setAttribute('aria-current', 'true');
      else link.removeAttribute('aria-current');
    });
  }, { rootMargin: '-50% 0px -50% 0px' });
  document.querySelectorAll('.nav__link[href^="#"]').forEach(function (link) {
    var secao = document.getElementById(link.hash.slice(1));
    if (!secao) return;
    links[secao.id] = link;
    meio.observe(secao);
  });

  // 2. Com a página aberta direto da pasta (dois cliques no index.html), o navegador recusa os módulos
  //    de assets/. Aí as abas dos prêmios e o menu do celular funcionam por aqui, e o sorteio não espera.
  var avisado = false;
  window.addEventListener('error', function (e) {
    if (avisado || !/assets\/system\.js$/.test((e.target && e.target.src) || '')) return;
    avisado = true;
    abas();
    menu();
    document.querySelector('.hero').classList.add('is-entered');
  }, true);

  function abas() {
    var todas = Array.from(document.querySelectorAll('#ranking [role="tab"]'));
    function escolhe(aba) {
      todas.forEach(function (a) {
        var sim = a === aba;
        a.setAttribute('aria-selected', String(sim));
        a.tabIndex = sim ? 0 : -1;
        document.getElementById(a.getAttribute('aria-controls')).hidden = !sim;
      });
    }
    todas.forEach(function (a, i) {
      a.addEventListener('click', function () { escolhe(a); });
      a.addEventListener('keydown', function (e) {
        var passo = e.key === 'ArrowRight' ? 1 : e.key === 'ArrowLeft' ? -1 : 0;
        if (!passo) return;
        e.preventDefault();
        var outra = todas[(i + passo + todas.length) % todas.length];
        escolhe(outra);
        outra.focus();
      });
    });
  }

  function menu() {
    var nav = document.querySelector('.nav');
    var botao = nav.querySelector('.nav__toggle');
    function abre(sim) {
      nav.classList.toggle('is-open', sim);
      document.body.classList.toggle('nav-locked', sim);
      botao.setAttribute('aria-expanded', String(sim));
    }
    botao.addEventListener('click', function () { abre(!nav.classList.contains('is-open')); });
    nav.addEventListener('click', function (e) { if (e.target.closest('a[href]')) abre(false); });
    document.addEventListener('keydown', function (e) { if (e.key === 'Escape') abre(false); });
  }
})();

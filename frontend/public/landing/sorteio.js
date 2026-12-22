/* O único efeito da página: o sorteio dos times, com os mesmos tempos do app
   (frontend/src/components/ui/RevealTeams.tsx e ScrambleText.tsx, este vindo do EaseUI, MIT).
   O HTML já traz os times prontos. Sem este arquivo, ou com "reduzir movimento"
   ligado no sistema, a página mostra o resultado direto. */
(function () {
  var TEAM_MS = 900;     // cada time leva 0,9 s
  var STAGGER_MS = 80;   // um nome começa 80 ms depois do outro
  var SWAP_MS = 45;      // troca das letras sorteadas
  var LETRAS = 'bcdfghjklmnpqrstvwxzBCDFGHJKLMNPQRSTVWXZ';   // sem vogais: nenhuma palavra se forma por acaso

  var card = document.querySelector('[data-sorteio]');
  var calmo = window.matchMedia('(prefers-reduced-motion: reduce)');
  if (!card || calmo.matches) return;

  var hero = card.closest('.hero');
  var linhas = [];
  card.querySelectorAll('[data-time]').forEach(function (time, t) {
    var nomes = time.querySelectorAll('[data-nome]');
    nomes.forEach(function (el, i) {
      linhas.push({
        el: el,
        li: el.closest('li'),
        letras: Array.from(el.textContent),
        inicio: t * TEAM_MS + i * STAGGER_MS,
        duracao: TEAM_MS - STAGGER_MS * (nomes.length - 1),
        atual: null,
        troca: 0,
        pronto: false
      });
    });
  });

  var comecou = false;
  var acabou = false;

  function sorteada() { return LETRAS[Math.floor(Math.random() * LETRAS.length)]; }

  function assenta(l) {
    if (l.pronto) return;
    l.pronto = true;
    l.el.textContent = l.letras.join('');
    l.li.classList.remove('is-waiting');
  }

  function termina() {
    if (acabou) return;
    acabou = true;
    linhas.forEach(assenta);
    card.classList.remove('is-drawing');
  }

  function quadro(agora) {
    if (acabou) return;
    var faltam = 0;
    linhas.forEach(function (l) {
      if (l.pronto) return;
      var p = (agora - quadro.zero - l.inicio) / l.duracao;
      if (p >= 1) { assenta(l); return; }
      faltam += 1;
      if (p < 0) return;
      var certas = Math.floor(l.letras.length * p);
      if (!l.atual || agora - l.troca >= SWAP_MS) {
        l.troca = agora;
        l.atual = l.letras.map(sorteada);
      }
      l.el.textContent = l.letras.map(function (c, i) { return i < certas ? c : l.atual[i]; }).join('');
    });
    if (faltam) requestAnimationFrame(quadro); else termina();
  }

  function sorteia() {
    if (comecou || acabou) return;
    if (document.hidden) {   // aba em segundo plano: espera a pessoa chegar
      document.addEventListener('visibilitychange', sorteia, { once: true });
      return;
    }
    comecou = true;
    requestAnimationFrame(function (agora) { quadro.zero = agora; quadro(agora); });
  }

  // Antes do sorteio: um ponto por letra, sem foto, e "Abrir série" apagado.
  card.classList.add('is-drawing');
  linhas.forEach(function (l) {
    l.li.classList.add('is-waiting');
    l.el.textContent = l.letras.map(function () { return '•'; }).join('');
  });

  calmo.addEventListener('change', function () { if (calmo.matches) termina(); });

  // O sorteio espera a entrada do topo acabar. Se a página já abre parada, mostra os times prontos.
  function olha() {
    if (!hero || hero.classList.contains('is-still')) { termina(); return true; }
    if (hero.classList.contains('is-entered')) { sorteia(); return true; }
    return false;
  }
  if (!olha()) {
    var vigia = new MutationObserver(function () { if (olha()) vigia.disconnect(); });
    vigia.observe(hero, { attributes: true, attributeFilter: ['class'] });
    setTimeout(function () { vigia.disconnect(); if (!acabou) sorteia(); }, 3200);
  }
})();

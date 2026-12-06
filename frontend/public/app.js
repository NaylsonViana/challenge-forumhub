// Vozzo — interface (sem frameworks, sem dependências).
// REGRA DE SEGURANÇA: nenhum texto vindo do servidor é inserido como HTML.
// Tudo passa por h(), que usa createElement/textContent — imune a XSS por construção.

'use strict';

// ============================================================
// Utilitários de DOM
// ============================================================

function h(tag, props, ...children) {
  const el = document.createElement(tag);
  for (const [key, value] of Object.entries(props || {})) {
    if (value === null || value === undefined || value === false) continue;
    if (key === 'class') el.className = value;
    else if (key.startsWith('on') && typeof value === 'function') el.addEventListener(key.slice(2), value);
    else if (key === 'href') el.setAttribute('href', internalHref(value));
    else if (key === 'value') el.value = value;
    else el.setAttribute(key, value === true ? '' : String(value));
  }
  for (const child of children.flat(Infinity)) {
    if (child === null || child === undefined || child === false) continue;
    el.append(child instanceof Node ? child : document.createTextNode(String(child)));
  }
  return el;
}

/** Só permite links internos (#/...). Impede links "javascript:" ou para sites externos. */
function internalHref(value) {
  return typeof value === 'string' && value.startsWith('#/') ? value : '#/';
}

const app = document.getElementById('app');
const accountNav = document.getElementById('account');
const toastEl = document.getElementById('toast');

let toastTimer;
function toast(message, isError = false) {
  toastEl.textContent = message;
  toastEl.classList.toggle('error', isError);
  toastEl.hidden = false;
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => { toastEl.hidden = true; }, 3500);
}

const rtf = new Intl.RelativeTimeFormat('pt-BR', { numeric: 'auto' });
const dtf = new Intl.DateTimeFormat('pt-BR', { dateStyle: 'medium', timeStyle: 'short' });

function ago(iso) {
  if (!iso) return '';
  const seconds = (new Date(iso).getTime() - Date.now()) / 1000;
  const units = [['year', 31536000], ['month', 2592000], ['week', 604800], ['day', 86400], ['hour', 3600], ['minute', 60]];
  for (const [unit, size] of units) {
    if (Math.abs(seconds) >= size) return rtf.format(Math.round(seconds / size), unit);
  }
  return 'agora';
}

function time(iso) {
  return h('time', { datetime: iso, title: dtf.format(new Date(iso)) }, ago(iso));
}

function plural(n, one, many) {
  return `${n} ${n === 1 ? one : many}`;
}

// ============================================================
// Comunicação com a API
// ============================================================

class ApiError extends Error {
  constructor(status, message) {
    super(message);
    this.status = status;
  }
}

function readCookie(name) {
  const prefix = name + '=';
  for (const part of document.cookie.split('; ')) {
    if (part.startsWith(prefix)) return part.slice(prefix.length);
  }
  return null;
}

async function ensureCsrfToken(force = false) {
  if (force || !readCookie('XSRF-TOKEN')) {
    await fetch('/api/auth/csrf', { credentials: 'same-origin', cache: 'no-store' });
  }
}

async function api(method, path, { json } = {}, retried = false) {
  const headers = { Accept: 'application/json' };
  const init = { method, headers, credentials: 'same-origin', cache: 'no-store' };

  if (method !== 'GET') {
    await ensureCsrfToken();
    const token = readCookie('XSRF-TOKEN');
    if (token) headers['X-XSRF-TOKEN'] = token;
  }
  if (json !== undefined) {
    headers['Content-Type'] = 'application/json';
    init.body = JSON.stringify(json);
  }

  let res;
  try {
    res = await fetch('/api' + path, init);
  } catch {
    throw new ApiError(0, 'Sem conexão com o servidor. Verifique sua internet.');
  }

  const isJson = (res.headers.get('content-type') || '').includes('application/json');
  const data = isJson ? await res.json().catch(() => null) : null;

  // Token CSRF expirado: busca um novo e tenta mais uma vez.
  if (res.status === 403 && method !== 'GET' && !retried && data && /Recarregue/.test(data.error || '')) {
    await ensureCsrfToken(true);
    return api(method, path, { json }, true);
  }
  if (!res.ok) {
    throw new ApiError(res.status, (data && data.error) || 'Algo deu errado. Tente novamente.');
  }
  return data;
}

// ============================================================
// Sessão
// ============================================================

let me = null;
let categoriesCache = null;

async function loadMe() {
  try {
    const data = await api('GET', '/auth/me');
    me = data && data.usuario ? data.usuario : null;
  } catch {
    me = null;
  }
  renderAccount();
}

async function loadCategories(force = false) {
  if (!categoriesCache || force) categoriesCache = await api('GET', '/categorias');
  return categoriesCache;
}

function renderAccount() {
  accountNav.replaceChildren();
  const add = (...nodes) => accountNav.append(...nodes.filter(Boolean));
  if (me) {
    add(
      h('span', { class: 'who' }, 'Olá, ', h('strong', null, me.nome)),
      me.perfil === 'ADMIN' ? h('a', { class: 'btn small', href: '#/admin' }, 'Moderação') : null,
      h('button', { class: 'btn small', type: 'button', onclick: logout }, 'Sair'),
    );
  } else {
    add(
      h('a', { class: 'btn small', href: '#/entrar' }, 'Entrar'),
      h('a', { class: 'btn small primary', href: '#/cadastro' }, 'Criar conta'),
    );
  }
}

async function logout() {
  try {
    await api('POST', '/auth/logout');
  } catch { /* mesmo com erro, limpa o estado local */ }
  me = null;
  renderAccount();
  toast('Você saiu da sua conta.');
  go('#/');
}

// ============================================================
// Roteamento (hash: #/caminho?parametros)
// ============================================================

const routes = [
  [/^\/$/, viewHome],
  [/^\/c\/([a-z0-9-]{1,40})$/, viewCategory],
  [/^\/t\/(\d{1,15})$/, viewTopic],
  [/^\/novo$/, viewNewTopic],
  [/^\/busca$/, viewSearch],
  [/^\/entrar$/, viewLogin],
  [/^\/cadastro$/, viewRegister],
  [/^\/admin$/, viewAdmin],
];

let renderId = 0;

function go(hash) {
  if (location.hash === hash) render();
  else location.hash = hash;
}

function parseHash() {
  const raw = location.hash.slice(1) || '/';
  const i = raw.indexOf('?');
  const path = i === -1 ? raw : raw.slice(0, i);
  const params = new URLSearchParams(i === -1 ? '' : raw.slice(i + 1));
  return { path, params };
}

function pageParam(params) {
  const n = Number.parseInt(params.get('page') || '0', 10);
  return Number.isFinite(n) && n >= 0 && n <= 10000 ? n : 0;
}

async function render() {
  const id = ++renderId;
  const { path, params } = parseHash();
  const mount = (...nodes) => {
    if (id !== renderId) return false;
    app.replaceChildren(...nodes.flat().filter((n) => n !== null && n !== undefined && n !== false));
    return true;
  };

  app.replaceChildren(h('p', { class: 'loading' }, 'Carregando…'));
  window.scrollTo(0, 0);

  for (const [pattern, view] of routes) {
    const match = path.match(pattern);
    if (!match) continue;
    try {
      await view({ match, params, mount });
    } catch (err) {
      mount(errorView(err));
    }
    return;
  }
  mount(errorView(new ApiError(404, 'Página não encontrada.')));
}

function errorView(err) {
  const status = err instanceof ApiError ? err.status : 0;
  const message = err instanceof ApiError ? err.message : 'Algo deu errado.';
  return h('div', { class: 'card empty' },
    h('p', null, message),
    status === 401 ? h('a', { class: 'btn primary', href: '#/entrar' }, 'Entrar') : h('a', { class: 'btn', href: '#/' }, 'Voltar ao início'),
  );
}

// ============================================================
// Componentes
// ============================================================

function initial(name) {
  return (name || '?').charAt(0).toUpperCase();
}

function authorBadge(author) {
  return author.admin ? h('span', { class: 'badge admin' }, 'admin') : null;
}

function topicList(page, emptyText) {
  if (!page.itens.length) return h('div', { class: 'card empty' }, emptyText);
  return h('ul', { class: 'card topics' },
    page.itens.map((t) => h('li', null,
      h('div', { class: 'topic-main' },
        h('a', { class: 'topic-title', href: `#/t/${t.id}` }, t.titulo),
        h('div', { class: 'topic-meta' },
          h('a', { class: 'badge', href: `#/c/${t.categoria.slug}` }, t.categoria.nome),
          h('span', null, 'por ', h('strong', null, t.autor.nome)),
          authorBadge(t.autor),
          h('span', null, '· ', 'última atividade ', time(t.ultimaAtividade)),
        ),
      ),
      h('div', { class: 'topic-count' }, h('b', null, String(t.totalRespostas)), t.totalRespostas === 1 ? 'resposta' : 'respostas'),
    )),
  );
}

function pager(page, buildHash) {
  if (page.totalPaginas <= 1) return null;
  return h('nav', { class: 'pager', 'aria-label': 'Paginação' },
    page.pagina > 0 ? h('a', { class: 'btn small', href: buildHash(page.pagina - 1) }, '← Anterior') : null,
    h('span', null, `Página ${page.pagina + 1} de ${page.totalPaginas}`),
    page.pagina + 1 < page.totalPaginas ? h('a', { class: 'btn small', href: buildHash(page.pagina + 1) }, 'Próxima →') : null,
  );
}

function withCounter(textarea, max) {
  const counter = h('div', { class: 'counter' }, `0 / ${max}`);
  const update = () => { counter.textContent = `${textarea.value.length} / ${max}`; };
  textarea.addEventListener('input', update);
  update();
  return counter;
}

/** Desativa o botão enquanto envia, mostra o erro do servidor no formulário. */
function submitting(form, handler) {
  const errorBox = h('div', { class: 'form-error', role: 'alert', hidden: true });
  form.prepend(errorBox);
  form.addEventListener('submit', async (event) => {
    event.preventDefault();
    const button = form.querySelector('button[type="submit"]');
    errorBox.hidden = true;
    if (button) button.disabled = true;
    try {
      await handler(new FormData(form));
    } catch (err) {
      errorBox.textContent = err instanceof ApiError ? err.message : 'Algo deu errado.';
      errorBox.hidden = false;
    } finally {
      if (button) button.disabled = false;
    }
  });
  return form;
}

function requireLogin(mount) {
  if (me) return true;
  const next = encodeURIComponent(location.hash);
  mount(h('div', { class: 'card empty' },
    h('p', null, 'Você precisa entrar para fazer isso.'),
    h('a', { class: 'btn primary', href: `#/entrar?next=${next}` }, 'Entrar'),
  ));
  return false;
}

// ============================================================
// Páginas
// ============================================================

async function viewHome({ params, mount }) {
  const page = pageParam(params);
  const [categories, topics] = await Promise.all([loadCategories(true), api('GET', `/topicos?pagina=${page}`)]);
  mount(
    h('div', { class: 'page-head compact' },
      h('h2', { class: 'section' }, 'Categorias'),
      h('a', { class: 'btn primary', href: '#/novo' }, 'Novo tópico'),
    ),
    h('div', { class: 'categories' },
      categories.map((c) => h('a', { class: 'card category', href: `#/c/${c.slug}` },
        h('strong', null, c.nome),
        h('span', null, c.descricao),
        h('small', null, plural(c.totalTopicos, 'tópico', 'tópicos')),
      )),
    ),
    h('h2', { class: 'section' }, 'Tópicos recentes'),
    topicList(topics, 'Nenhum tópico ainda. Que tal começar o primeiro?'),
    pager(topics, (p) => `#/?page=${p}`),
  );
}

async function viewCategory({ match, params, mount }) {
  const slug = match[1];
  const page = pageParam(params);
  const [categories, topics] = await Promise.all([
    loadCategories(),
    api('GET', `/topicos?categoria=${encodeURIComponent(slug)}&pagina=${page}`),
  ]);
  const category = categories.find((c) => c.slug === slug);
  if (!category) throw new ApiError(404, 'Categoria não encontrada.');
  mount(
    h('div', { class: 'crumbs' }, h('a', { href: '#/' }, 'Início'), ' / ', category.nome),
    h('div', { class: 'page-head' },
      h('div', null, h('h1', null, category.nome), h('p', null, category.descricao)),
      h('a', { class: 'btn primary', href: `#/novo?cat=${category.slug}` }, 'Novo tópico'),
    ),
    topicList(topics, 'Nenhum tópico nesta categoria ainda.'),
    pager(topics, (p) => `#/c/${category.slug}?page=${p}`),
  );
}

async function viewSearch({ params, mount }) {
  const q = (params.get('q') || '').trim();
  const page = pageParam(params);
  document.getElementById('search-input').value = q;
  if (q.length < 2) {
    mount(h('div', { class: 'card empty' }, 'Digite pelo menos 2 caracteres para buscar.'));
    return;
  }
  const topics = await api('GET', `/topicos?busca=${encodeURIComponent(q)}&pagina=${page}`);
  mount(
    h('div', { class: 'page-head' },
      h('div', null, h('h1', null, 'Resultados da busca'), h('p', null, `${plural(topics.totalItens, 'tópico encontrado', 'tópicos encontrados')} para “${q}”`)),
    ),
    topicList(topics, 'Nada encontrado. Tente outras palavras.'),
    pager(topics, (p) => `#/busca?q=${encodeURIComponent(q)}&page=${p}`),
  );
}

async function viewTopic({ match, params, mount }) {
  const id = match[1];
  const page = pageParam(params);
  const topic = await api('GET', `/topicos/${id}?pagina=${page}`);
  const replies = topic.respostas;

  const original = postCard({
    author: topic.autor,
    createdAt: topic.criadoEm,
    updatedAt: topic.editadoEm,
    content: topic.mensagem,
    canEdit: topic.podeEditar,
    original: true,
    onEdit: (card) => editTopicForm(card, topic),
    onDelete: async () => {
      if (!confirm('Apagar este tópico e todas as respostas? Isso não pode ser desfeito.')) return;
      await api('DELETE', `/topicos/${topic.id}`);
      toast('Tópico apagado.');
      go(`#/c/${topic.categoria.slug}`);
    },
  });

  const replyCards = replies.itens.map((r) => postCard({
    author: r.autor,
    createdAt: r.criadoEm,
    updatedAt: r.editadoEm,
    content: r.mensagem,
    canEdit: r.podeEditar,
    onEdit: (card) => editReplyForm(card, r),
    onDelete: async () => {
      if (!confirm('Apagar esta resposta?')) return;
      await api('DELETE', `/respostas/${r.id}`);
      toast('Resposta apagada.');
      render();
    },
  }));

  mount(
    h('div', { class: 'crumbs' },
      h('a', { href: '#/' }, 'Início'), ' / ',
      h('a', { href: `#/c/${topic.categoria.slug}` }, topic.categoria.nome),
    ),
    h('div', { class: 'page-head' }, h('h1', null, topic.titulo)),
    page === 0 ? original : h('p', { class: 'hint' }, h('a', { href: `#/t/${topic.id}` }, '↑ Ver a mensagem original')),
    h('h2', { class: 'section' }, plural(topic.totalRespostas, 'resposta', 'respostas')),
    replyCards.length ? replyCards : h('div', { class: 'card empty' }, 'Ninguém respondeu ainda.'),
    pager(replies, (p) => `#/t/${topic.id}?page=${p}`),
    replyForm(topic),
  );
}

function postCard({ author, createdAt, updatedAt, content, canEdit, original, onEdit, onDelete }) {
  const card = h('article', { class: `card post${original ? ' original' : ''}` });
  const body = h('div', { class: 'content' }, content);
  card.append(
    h('div', { class: 'post-head' },
      h('span', { class: 'avatar', 'aria-hidden': 'true' }, initial(author.nome)),
      h('span', { class: 'author' }, author.nome),
      authorBadge(author),
      h('span', { class: 'when' }, time(createdAt), updatedAt ? ' · editado' : ''),
    ),
    body,
    canEdit ? h('div', { class: 'post-actions' },
      h('button', { class: 'btn link', type: 'button', onclick: () => onEdit(card) }, 'Editar'),
      h('button', {
        class: 'btn link danger', type: 'button',
        onclick: () => onDelete().catch((e) => toast(e.message, true)),
      }, 'Apagar'),
    ) : null,
  );
  return card;
}

function editTopicForm(card, topic) {
  const title = h('input', { type: 'text', name: 'title', value: topic.titulo, maxlength: 150, minlength: 5, required: true });
  const content = h('textarea', { name: 'content', maxlength: 10000, required: true });
  content.value = topic.mensagem;
  const form = h('form', null,
    h('div', { class: 'field' }, h('label', null, 'Título'), title),
    h('div', { class: 'field' }, h('label', null, 'Mensagem'), content, withCounter(content, 10000)),
    h('div', { class: 'form-actions' },
      h('button', { class: 'btn primary', type: 'submit' }, 'Salvar'),
      h('button', { class: 'btn', type: 'button', onclick: () => render() }, 'Cancelar'),
    ),
  );
  submitting(form, async (data) => {
    await api('PUT', `/topicos/${topic.id}`, { json: { titulo: data.get('title'), mensagem: data.get('content') } });
    toast('Tópico atualizado.');
    render();
  });
  card.replaceChildren(form);
  title.focus();
}

function editReplyForm(card, reply) {
  const content = h('textarea', { name: 'content', maxlength: 10000, required: true });
  content.value = reply.mensagem;
  const form = h('form', null,
    h('div', { class: 'field' }, content, withCounter(content, 10000)),
    h('div', { class: 'form-actions' },
      h('button', { class: 'btn primary', type: 'submit' }, 'Salvar'),
      h('button', { class: 'btn', type: 'button', onclick: () => render() }, 'Cancelar'),
    ),
  );
  submitting(form, async (data) => {
    await api('PUT', `/respostas/${reply.id}`, { json: { mensagem: data.get('content') } });
    toast('Resposta atualizada.');
    render();
  });
  card.replaceChildren(form);
  content.focus();
}

function replyForm(topic) {
  if (!me) {
    const next = encodeURIComponent(`#/t/${topic.id}`);
    return h('div', { class: 'card notice' }, h('a', { href: `#/entrar?next=${next}` }, 'Entre'), ' ou ',
      h('a', { href: '#/cadastro' }, 'crie uma conta'), ' para responder.');
  }
  const content = h('textarea', { name: 'content', maxlength: 10000, required: true, placeholder: 'Escreva sua resposta…' });
  const form = h('form', { class: 'card panel' },
    h('div', { class: 'field' }, h('label', null, 'Sua resposta'), content, withCounter(content, 10000)),
    h('div', { class: 'form-actions' }, h('button', { class: 'btn primary', type: 'submit' }, 'Responder')),
  );
  return submitting(form, async (data) => {
    const created = await api('POST', `/topicos/${topic.id}/respostas`, { json: { mensagem: data.get('content') } });
    toast('Resposta publicada.');
    go(`#/t/${topic.id}?page=${created.pagina}`);
  });
}

async function viewNewTopic({ params, mount }) {
  if (!requireLogin(mount)) return;
  const categories = await loadCategories();
  const preselected = params.get('cat');
  const select = h('select', { name: 'categoryId', required: true },
    categories.map((c) => h('option', { value: String(c.id), selected: c.slug === preselected }, c.nome)));
  const content = h('textarea', { name: 'content', maxlength: 10000, required: true });
  const form = h('form', { class: 'card panel' },
    h('div', { class: 'field' }, h('label', { for: 'nt-cat' }, 'Categoria'), select),
    h('div', { class: 'field' },
      h('label', { for: 'nt-title' }, 'Título'),
      h('input', { id: 'nt-title', type: 'text', name: 'title', maxlength: 150, minlength: 5, required: true }),
    ),
    h('div', { class: 'field' },
      h('label', { for: 'nt-content' }, 'Mensagem'), content, withCounter(content, 10000),
      h('span', { class: 'hint' }, 'Texto puro. Quebras de linha são mantidas.'),
    ),
    h('div', { class: 'form-actions' }, h('button', { class: 'btn primary', type: 'submit' }, 'Publicar tópico')),
  );
  select.id = 'nt-cat';
  content.id = 'nt-content';
  submitting(form, async (data) => {
    const created = await api('POST', '/topicos', {
      json: { categoriaId: Number(data.get('categoryId')), titulo: data.get('title'), mensagem: data.get('content') },
    });
    toast('Tópico publicado.');
    go(`#/t/${created.id}`);
  });
  mount(h('div', { class: 'page-head' }, h('h1', null, 'Novo tópico')), form);
}

/** Só aceita voltar para páginas internas depois do login. */
function safeNext(params) {
  const next = params.get('next');
  return next && /^#\/[A-Za-z0-9/?=&%_-]*$/.test(next) ? next : '#/';
}

function authHead(title, subtitle) {
  return h('div', { class: 'auth-head' },
    h('img', { class: 'auth-mark', src: '/favicon.svg', alt: '', width: 48, height: 48 }),
    h('h1', null, title),
    h('p', null, subtitle),
  );
}

async function viewLogin({ params, mount }) {
  if (me) { go('#/'); return; }
  const form = h('form', { class: 'card panel narrow' },
    authHead('Entrar no Vozzo', 'Que bom te ver por aqui.'),
    h('div', { class: 'field' },
      h('label', { for: 'li-user' }, 'E-mail'),
      h('input', { id: 'li-user', type: 'email', name: 'email', autocomplete: 'email', maxlength: 254, required: true }),
    ),
    h('div', { class: 'field' },
      h('label', { for: 'li-pass' }, 'Senha'),
      h('input', { id: 'li-pass', type: 'password', name: 'password', autocomplete: 'current-password', maxlength: 64, required: true }),
    ),
    h('div', { class: 'form-actions' },
      h('button', { class: 'btn primary', type: 'submit' }, 'Entrar'),
      h('a', { href: '#/cadastro' }, 'Não tem conta? Crie uma'),
    ),
    h('a', { class: 'explore', href: '#/' }, 'Explorar sem entrar →'),
  );
  submitting(form, async (data) => {
    await api('POST', '/auth/sessao', { json: { email: data.get('email'), senha: data.get('password') } });
    await loadMe();
    toast(`Bem-vindo, ${me ? me.nome : ''}!`);
    go(safeNext(params));
  });
  mount(form);
  form.querySelector('#li-user').focus();
}

async function viewRegister({ mount }) {
  if (me) { go('#/'); return; }
  const form = h('form', { class: 'card panel narrow' },
    authHead('Criar conta', 'Leva menos de um minuto.'),
    h('div', { class: 'field' },
      h('label', { for: 'rg-user' }, 'Nome de usuário'),
      h('input', { id: 'rg-user', type: 'text', name: 'username', autocomplete: 'username', minlength: 3, maxlength: 20, pattern: '[A-Za-z0-9_]{3,20}', required: true }),
      h('span', { class: 'hint' }, 'De 3 a 20 caracteres: letras, números ou _. Ele é público.'),
    ),
    h('div', { class: 'field' },
      h('label', { for: 'rg-email' }, 'E-mail'),
      h('input', { id: 'rg-email', type: 'email', name: 'email', autocomplete: 'email', maxlength: 254, required: true }),
      h('span', { class: 'hint' }, 'Serve só para entrar. Ele nunca aparece no fórum.'),
    ),
    h('div', { class: 'field' },
      h('label', { for: 'rg-pass' }, 'Senha'),
      h('input', { id: 'rg-pass', type: 'password', name: 'password', autocomplete: 'new-password', minlength: 10, maxlength: 64, required: true }),
      h('span', { class: 'hint' }, 'No mínimo 10 caracteres. Uma frase fácil de lembrar é ótima.'),
    ),
    h('div', { class: 'field' },
      h('label', { for: 'rg-pass2' }, 'Repita a senha'),
      h('input', { id: 'rg-pass2', type: 'password', name: 'password2', autocomplete: 'new-password', minlength: 10, maxlength: 64, required: true }),
    ),
    h('div', { class: 'form-actions' },
      h('button', { class: 'btn primary', type: 'submit' }, 'Criar conta'),
      h('a', { href: '#/entrar' }, 'Já tenho conta'),
    ),
  );
  submitting(form, async (data) => {
    if (data.get('password') !== data.get('password2')) throw new ApiError(400, 'As senhas não são iguais.');
    await api('POST', '/usuarios', { json: { nome: data.get('username'), email: data.get('email'), senha: data.get('password') } });
    await api('POST', '/auth/sessao', { json: { email: data.get('email'), senha: data.get('password') } });
    await loadMe();
    toast('Conta criada! Bem-vindo.');
    go('#/');
  });
  mount(form);
  form.querySelector('#rg-user').focus();
}

async function viewAdmin({ params, mount }) {
  if (!requireLogin(mount)) return;
  if (me.perfil !== 'ADMIN') throw new ApiError(403, 'Esta área é só para administradores.');

  const q = (params.get('q') || '').trim();
  const page = pageParam(params);
  const [users, categories] = await Promise.all([
    api('GET', `/admin/usuarios?busca=${encodeURIComponent(q)}&pagina=${page}`),
    loadCategories(true),
  ]);

  const search = h('form', { class: 'row-form' },
    h('input', { type: 'search', name: 'q', value: q, placeholder: 'Buscar usuário…', maxlength: 20, 'aria-label': 'Buscar usuário' }),
    h('button', { class: 'btn', type: 'submit' }, 'Buscar'),
  );
  search.addEventListener('submit', (e) => {
    e.preventDefault();
    go(`#/admin?q=${encodeURIComponent(new FormData(search).get('q'))}`);
  });

  const userRows = users.itens.map((u) => h('tr', null,
    h('td', null, h('strong', null, u.nome)),
    h('td', null, u.perfil === 'ADMIN' ? h('span', { class: 'badge admin' }, 'admin') : 'usuário'),
    h('td', null, time(u.criadoEm)),
    h('td', null, u.banido ? h('span', { class: 'badge banned' }, 'banido') : 'ativo'),
    h('td', null, u.perfil === 'ADMIN' ? null : h('button', {
      class: `btn small${u.banido ? '' : ' danger'}`,
      type: 'button',
      onclick: async () => {
        const action = u.banido ? 'desbanir' : 'banir';
        if (!u.banido && !confirm(`Banir ${u.nome}? A pessoa será desconectada na hora.`)) return;
        try {
          await api('POST', `/admin/usuarios/${u.id}/${action}`);
          toast(u.banido ? 'Usuário desbanido.' : 'Usuário banido.');
          render();
        } catch (e) { toast(e.message, true); }
      },
    }, u.banido ? 'Desbanir' : 'Banir')),
  ));

  const newCategory = h('form', { class: 'row-form' },
    h('input', { type: 'text', name: 'name', placeholder: 'Nome da categoria', maxlength: 60, required: true, 'aria-label': 'Nome da categoria' }),
    h('input', { type: 'text', name: 'description', placeholder: 'Descrição (opcional)', maxlength: 200, 'aria-label': 'Descrição' }),
    h('button', { class: 'btn primary', type: 'submit' }, 'Criar'),
  );
  submitting(newCategory, async (data) => {
    await api('POST', '/admin/categorias', { json: { nome: data.get('name'), descricao: data.get('description') } });
    toast('Categoria criada.');
    render();
  });

  const categoryRows = categories.map((c) => h('tr', null,
    h('td', null, h('strong', null, c.nome)),
    h('td', null, c.descricao),
    h('td', null, String(c.totalTopicos)),
    h('td', null, h('button', {
      class: 'btn small danger', type: 'button',
      onclick: async () => {
        if (!confirm(`Apagar a categoria "${c.nome}"?`)) return;
        try {
          await api('DELETE', `/admin/categorias/${c.id}`);
          toast('Categoria apagada.');
          render();
        } catch (e) { toast(e.message, true); }
      },
    }, 'Apagar')),
  ));

  mount(
    h('div', { class: 'page-head' }, h('div', null, h('h1', null, 'Moderação'), h('p', null, 'Gerencie usuários e categorias. Para apagar posts, use o botão "Apagar" dentro do tópico.'))),
    h('h2', { class: 'section' }, 'Usuários'),
    h('div', { class: 'card' },
      search,
      h('div', { class: 'table-wrap' }, h('table', { class: 'table' },
        h('thead', null, h('tr', null, h('th', null, 'Nome'), h('th', null, 'Papel'), h('th', null, 'Criado'), h('th', null, 'Status'), h('th', null, ''))),
        h('tbody', null, userRows),
      )),
    ),
    pager(users, (p) => `#/admin?q=${encodeURIComponent(q)}&page=${p}`),
    h('h2', { class: 'section' }, 'Categorias'),
    h('div', { class: 'card' },
      newCategory,
      h('div', { class: 'table-wrap' }, h('table', { class: 'table' },
        h('thead', null, h('tr', null, h('th', null, 'Nome'), h('th', null, 'Descrição'), h('th', null, 'Tópicos'), h('th', null, ''))),
        h('tbody', null, categoryRows),
      )),
    ),
  );
}

// ============================================================
// Inicialização
// ============================================================

document.getElementById('search-form').addEventListener('submit', (event) => {
  event.preventDefault();
  const q = document.getElementById('search-input').value.trim();
  if (q) go(`#/busca?q=${encodeURIComponent(q)}`);
});

document.querySelector('.skip').addEventListener('click', (event) => {
  event.preventDefault();
  app.focus();
});

window.addEventListener('hashchange', render);

// ============================================================
// Animação de abertura
// ============================================================

const INTRO_KEY = 'vozzo-intro-visto';

/** Decide se a abertura toca (uma vez por sessão do navegador). Sem rastreio: fica só no sessionStorage. */
function introShouldPlay() {
  try {
    if (sessionStorage.getItem(INTRO_KEY) === '1') return false;
    sessionStorage.setItem(INTRO_KEY, '1');
  } catch { /* navegação privada sem storage: toca normalmente */ }
  return true;
}

function finishIntroInstantly() {
  document.getElementById('intro')?.remove();
  document.body.classList.remove('intro-playing');
}

/**
 * Toca a abertura e só sai dela quando (a) o tempo mínimo passou e (b) a próxima tela já está pronta.
 * Um clique ou qualquer tecla pula a animação.
 */
function playIntro(ready) {
  const el = document.getElementById('intro');
  if (!el) return;
  const reduce = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
  let left = false;

  const leave = () => {
    if (left) return;
    left = true;
    window.removeEventListener('keydown', leave);
    el.classList.add('leaving');
    document.body.classList.remove('intro-playing');
    setTimeout(() => el.remove(), reduce ? 150 : 700);
  };

  el.addEventListener('click', leave);
  window.addEventListener('keydown', leave);
  const minTime = new Promise((resolve) => setTimeout(resolve, reduce ? 900 : 2600));
  Promise.all([minTime, ready]).then(leave, leave);
}

(async function start() {
  if (!location.hash.startsWith('#/')) history.replaceState(null, '', '#/');
  const withIntro = introShouldPlay();
  if (!withIntro) finishIntroInstantly();

  let markReady;
  const ready = new Promise((resolve) => { markReady = resolve; });
  if (withIntro) playIntro(ready);

  await loadMe();

  // Depois da abertura, quem não está logado vai para a tela de login.
  // O destino original (ex.: link de um tópico) é guardado para depois do login.
  if (withIntro && !me) {
    const { path } = parseHash();
    if (path !== '/entrar' && path !== '/cadastro') {
      const next = location.hash === '#/' ? '' : `?next=${encodeURIComponent(location.hash)}`;
      history.replaceState(null, '', `#/entrar${next}`);
    }
  }

  await render();
  markReady();
})();

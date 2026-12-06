// Testes automáticos de segurança, de ponta a ponta (navegador simulado -> proxy -> API Java).
// Uso: suba a API (perfil dev) e o dev-server, depois rode:  node scripts/teste-seguranca.mjs
// Variáveis opcionais: BASE (padrão http://localhost:3000), BACKEND (padrão http://localhost:8080),
// ADMIN_EMAIL / ADMIN_SENHA (padrão: as credenciais locais do perfil dev).

const BASE = process.env.BASE || 'http://localhost:3000';
const BACKEND = process.env.BACKEND || 'http://localhost:8080';
const ADMIN_EMAIL = process.env.ADMIN_EMAIL || 'admin@forumhub.test';
const ADMIN_SENHA = process.env.ADMIN_SENHA || 'senha-local-de-teste-42';
const COOKIE = process.env.TOKEN_COOKIE || 'forumhub_token';

let passed = 0;
let failed = 0;

function check(name, condition, detail = '') {
  if (condition) {
    passed++;
    console.log(`  ✔ ${name}`);
  } else {
    failed++;
    console.log(`  ✘ ${name} ${detail}`);
  }
}

/** Um "navegador" com o próprio pote de cookies. */
class Client {
  constructor() { this.cookies = new Map(); this.raw = []; }

  cookieHeader() { return [...this.cookies].map(([k, v]) => `${k}=${v}`).join('; '); }

  store(res) {
    for (const c of res.headers.getSetCookie()) {
      this.raw.push(c);
      const [pair] = c.split(';');
      const i = pair.indexOf('=');
      const name = pair.slice(0, i).trim();
      const value = pair.slice(i + 1).trim();
      if (/max-age=0/i.test(c) || value === '') this.cookies.delete(name);
      else this.cookies.set(name, value);
    }
  }

  async req(method, path, { json, csrf = true, headers = {}, cookies = true } = {}) {
    const h = { Accept: 'application/json', ...headers };
    if (method !== 'GET' && csrf) {
      if (!this.cookies.has('XSRF-TOKEN')) this.store(await fetch(BASE + '/api/auth/csrf', { headers: { Cookie: this.cookieHeader() } }));
      h['X-XSRF-TOKEN'] = this.cookies.get('XSRF-TOKEN');
    }
    let body;
    if (json !== undefined) { h['Content-Type'] = 'application/json'; body = typeof json === 'string' ? json : JSON.stringify(json); }
    if (cookies && this.cookies.size) h.Cookie = this.cookieHeader();
    const res = await fetch(BASE + '/api' + path, { method, headers: h, body, redirect: 'manual' });
    this.store(res);
    const text = await res.text();
    let data = null;
    try { data = JSON.parse(text); } catch { /* sem JSON */ }
    return { status: res.status, data, text, headers: res.headers };
  }

  /** Login pelo site: o token vai para um cookie HttpOnly. */
  login(email, senha) { return this.req('POST', '/auth/sessao', { json: { email, senha } }); }
}

/** Cliente de API (Insomnia/Postman): token no cabeçalho Authorization, sem cookies. */
async function bearer(method, path, token, json) {
  const headers = { Accept: 'application/json', Authorization: `Bearer ${token}` };
  if (json !== undefined) headers['Content-Type'] = 'application/json';
  const res = await fetch(BASE + '/api' + path, { method, headers, body: json === undefined ? undefined : JSON.stringify(json) });
  const text = await res.text();
  let data = null;
  try { data = JSON.parse(text); } catch { /* sem JSON */ }
  return { status: res.status, data, text };
}

const rand = () => Math.random().toString(36).slice(2, 8);
const STRONG = 'uma frase longa e segura 77';
const b64url = (obj) => Buffer.from(JSON.stringify(obj)).toString('base64url');

console.log('\n1. Acesso direto à API Java (sem passar pela Vercel)');
{
  const res = await fetch(BACKEND + '/topicos');
  check('API recusa requisição sem o segredo do proxy (403)', res.status === 403, `status=${res.status}`);
  const forged = await fetch(BACKEND + '/topicos', { headers: { 'X-Proxy-Secret': 'chute-qualquer' } });
  check('API recusa segredo errado (403)', forged.status === 403);
  const health = await fetch(BACKEND + '/health');
  check('health check continua público (para o Render)', health.status === 200);
}

console.log('\n2. Cadastro e regras de senha');
const alice = new Client();
const bob = new Client();
const aliceNome = 'alice_' + rand();
const bobNome = 'bob_' + rand();
const aliceEmail = `${aliceNome}@exemplo.test`;
const bobEmail = `${bobNome}@exemplo.test`;
{
  const cadastro = (c, dados) => c.req('POST', '/usuarios', { json: dados });
  let r = await cadastro(alice, { nome: aliceNome, email: aliceEmail, senha: '123' });
  check('senha curta é recusada (400)', r.status === 400);
  r = await cadastro(alice, { nome: aliceNome, email: aliceEmail, senha: '1234567890' });
  check('senha comum é recusada (400)', r.status === 400);
  r = await cadastro(alice, { nome: aliceNome, email: aliceEmail, senha: aliceNome + '12345' });
  check('senha contendo o nome é recusada (400)', r.status === 400);
  r = await cadastro(alice, { nome: 'admin', email: 'x' + aliceEmail, senha: STRONG });
  check('nome reservado "admin" é recusado (400)', r.status === 400);
  r = await cadastro(alice, { nome: '<script>', email: 'y' + aliceEmail, senha: STRONG });
  check('nome com caracteres inválidos é recusado (400)', r.status === 400);
  r = await cadastro(alice, { nome: aliceNome, email: 'nao-e-email', senha: STRONG });
  check('e-mail inválido é recusado (400)', r.status === 400);
  r = await cadastro(alice, { nome: aliceNome, email: aliceEmail, senha: STRONG, perfil: 'ADMIN', banido: false });
  check('cadastro válido funciona (201)', r.status === 201, JSON.stringify(r.data));
  check('campo extra "perfil" é ignorado (não vira admin)', r.data && r.data.perfil === 'USUARIO');
  check('resposta não contém e-mail nem hash de senha', !/senha|hash|\$2[aby]\$|@/i.test(r.text), r.text);
  r = await cadastro(alice, { nome: aliceNome.toUpperCase(), email: 'z' + aliceEmail, senha: STRONG });
  check('nome duplicado (maiúsc./minúsc.) é recusado (409)', r.status === 409);
  r = await cadastro(alice, { nome: 'outro_' + rand(), email: aliceEmail.toUpperCase(), senha: STRONG });
  check('e-mail duplicado é recusado (409)', r.status === 409);
  r = await cadastro(bob, { nome: bobNome, email: bobEmail, senha: STRONG });
  check('segundo usuário criado', r.status === 201);
}

console.log('\n3. Rotas antigas do ForumHub que vazavam dados');
{
  const anon = new Client();
  let r = await anon.req('GET', '/usuarios');
  check('GET /usuarios não lista mais usuários (nem e-mails/senhas)', r.status !== 200 && !/@|\$2[aby]\$/.test(r.text), `status=${r.status}`);
  r = await anon.req('POST', '/usuarios/corrigir-senhas');
  check('POST /usuarios/corrigir-senhas não existe mais', r.status !== 200, `status=${r.status}`);
  r = await anon.req('DELETE', '/usuarios/1');
  check('DELETE /usuarios/{id} não está aberto a ninguém', r.status !== 204 && r.status !== 200, `status=${r.status}`);
}

console.log('\n4. CSRF (site, com cookie)');
{
  const r = await alice.req('POST', '/auth/sessao', { json: { email: aliceEmail, senha: STRONG }, csrf: false });
  check('login do site sem token CSRF é recusado (403)', r.status === 403);
  const r3 = await alice.req('POST', '/auth/sessao', { json: { email: aliceEmail, senha: STRONG }, headers: { 'X-XSRF-TOKEN': 'falso' }, csrf: false });
  check('token CSRF falso é recusado (403)', r3.status === 403);
}

console.log('\n5. Login pelo site (cookie HttpOnly)');
{
  let r = await alice.login(aliceEmail, 'senha errada qualquer');
  check('senha errada -> 401 com mensagem genérica', r.status === 401 && /inválidos/.test(r.data?.error || ''));
  r = await alice.login(`naoexiste_${rand()}@exemplo.test`, STRONG);
  check('e-mail inexistente -> mesma mensagem (não revela contas)', r.status === 401 && /inválidos/.test(r.data?.error || ''));
  r = await alice.login(aliceEmail.toUpperCase(), STRONG);
  check('login correto, e-mail sem diferenciar maiúsculas (200)', r.status === 200, JSON.stringify(r.data));
  check('resposta do site NÃO traz o token no corpo', !/token|eyJ/.test(r.text));
  const tokenCookie = alice.raw.filter((c) => c.startsWith(COOKIE + '=')).pop() || '';
  check('cookie do token é HttpOnly', /HttpOnly/i.test(tokenCookie), tokenCookie);
  check('cookie do token é SameSite=Strict', /SameSite=Strict/i.test(tokenCookie));
  r = await alice.req('GET', '/auth/me');
  check('/auth/me devolve o usuário', r.data?.usuario?.nome === aliceNome);
  check('/auth/me não vaza e-mail nem senha', !/@|senha|hash|banido/i.test(r.text));
  r = await bob.login(bobEmail, STRONG);
  check('bob faz login', r.status === 200);
}

console.log('\n6. Login pela API (JWT no cabeçalho, como no Insomnia)');
let bobToken;
{
  const res = await fetch(BASE + '/api/auth/login', {
    method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ email: bobEmail, senha: STRONG }),
  });
  const data = await res.json();
  check('POST /auth/login devolve token Bearer (200)', res.status === 200 && data.tipo === 'Bearer' && /^eyJ/.test(data.token || ''));
  bobToken = data.token;
  const payload = JSON.parse(Buffer.from(bobToken.split('.')[1], 'base64url').toString());
  check('token não carrega e-mail nem dados pessoais', !JSON.stringify(payload).includes('@'), JSON.stringify(payload));
  let r = await bearer('GET', '/auth/me', bobToken);
  check('token Bearer autentica (/auth/me)', r.data?.usuario?.nome === bobNome);
  r = await bearer('POST', '/topicos', bobToken, { categoriaId: 2, titulo: 'Tópico via API ' + rand(), mensagem: 'criado com Bearer' });
  check('cliente de API cria tópico sem CSRF (201, com Location)', r.status === 201, `status=${r.status} ${r.text}`);
  const [h, p] = bobToken.split('.');
  const adulterado = b64url({ ...JSON.parse(Buffer.from(p, 'base64url')), sub: '1' });
  r = await bearer('GET', '/auth/me', `${h}.${adulterado}.${bobToken.split('.')[2]}`);
  check('token adulterado (trocar o usuário) é ignorado', r.data?.usuario === null, r.text);
  const semAssinatura = `${b64url({ alg: 'none', typ: 'JWT' })}.${p}.`;
  r = await bearer('GET', '/auth/me', semAssinatura);
  check('token sem assinatura ("alg: none") é ignorado', r.data?.usuario === null, r.text);
  r = await bearer('POST', '/topicos', 'lixo.lixo.lixo', { categoriaId: 1, titulo: 'Não deveria', mensagem: 'x' });
  check('token inválido não publica (401)', r.status === 401);
}

console.log('\n7. XSS e conteúdo');
let topicId;
{
  const evil = '<img src=x onerror=alert(1)><script>alert(2)</script>';
  const titulo = 'Tópico ' + rand() + evil;
  let r = await alice.req('POST', '/topicos', { json: { categoriaId: 1, titulo, mensagem: evil + '\n‮texto invertido' } });
  check('tópico criado (201)', r.status === 201, JSON.stringify(r.data));
  topicId = r.data?.id;
  r = await alice.req('POST', '/topicos', { json: { categoriaId: 1, titulo, mensagem: evil + '\n‮texto invertido' } });
  check('tópico duplicado (mesmo título e mensagem) é recusado (409)', r.status === 409);
  r = await alice.req('GET', `/topicos/${topicId}`);
  check('conteúdo volta como texto puro, em JSON (o site exibe com textContent)', r.headers.get('content-type').includes('application/json'));
  check('caractere de inversão bidi (U+202E) é removido', !r.data.mensagem.includes('‮'));
  check('resposta da API tem cabeçalho CSP', !!r.headers.get('content-security-policy'));
  check('autor aparece só pelo nome (sem e-mail)', !/@exemplo/.test(r.text));
  r = await alice.req('POST', '/topicos', { json: { categoriaId: 1, titulo: 'abc', mensagem: 'x' } });
  check('título curto demais é recusado (400)', r.status === 400);
  r = await alice.req('POST', '/topicos', { json: { categoriaId: 1, titulo: 'Quarto tópico no mesmo minuto', mensagem: 'x' + rand() } });
  check('limite de 3 tópicos por minuto por pessoa (429)', r.status === 429, `status=${r.status}`);

  // Outra pessoa, para testar as validações sem esbarrar no limite acima.
  const dave = new Client();
  const daveNome = 'dave_' + rand();
  await dave.req('POST', '/usuarios', { json: { nome: daveNome, email: `${daveNome}@exemplo.test`, senha: STRONG } });
  await dave.login(`${daveNome}@exemplo.test`, STRONG);
  r = await dave.req('POST', '/topicos', { json: { categoriaId: 99999, titulo: 'Categoria inexistente', mensagem: 'x' } });
  check('categoria inexistente é recusada (400)', r.status === 400, `status=${r.status}`);
  r = await dave.req('POST', '/topicos', { json: '{"categoriaId": 1, "titulo": ' });
  check('JSON quebrado -> 400 sem detalhes internos', r.status === 400 && !/exception|jackson|at com\./i.test(r.text));
  r = await dave.req('POST', '/topicos', { json: { categoriaId: 1, titulo: 'Tentando forjar autor', mensagem: 'x' + rand(), autor: { id: 1 } } });
  const forjado = await dave.req('GET', `/topicos/${r.data?.id}`);
  check('campo "autor" enviado pelo cliente é ignorado', forjado.data?.autor?.nome === daveNome, `status=${r.status}`);
}

console.log('\n8. Autorização (IDOR): um usuário não mexe no conteúdo do outro');
{
  let r = await bob.req('PUT', `/topicos/${topicId}`, { json: { titulo: 'Hackeado pelo bob', mensagem: 'x' } });
  check('bob NÃO edita o tópico da alice (403)', r.status === 403);
  r = await bob.req('DELETE', `/topicos/${topicId}`);
  check('bob NÃO apaga o tópico da alice (403)', r.status === 403);
  r = await bob.req('POST', `/topicos/${topicId}/respostas`, { json: { mensagem: 'resposta do bob' } });
  check('bob responde (201)', r.status === 201);
  const respostaId = r.data.id;
  r = await alice.req('PUT', `/respostas/${respostaId}`, { json: { mensagem: 'editado pela alice' } });
  check('alice NÃO edita a resposta do bob (403)', r.status === 403);
  r = await bob.req('PUT', `/respostas/${respostaId}`, { json: { mensagem: 'bob editou' } });
  check('bob edita a própria resposta (200)', r.status === 200);
  const anon = new Client();
  r = await anon.req('POST', `/topicos/${topicId}/respostas`, { json: { mensagem: 'anônimo' } });
  check('visitante sem login não posta (401)', r.status === 401);
  r = await anon.req('GET', `/topicos/${topicId}`);
  check('visitante lê tópicos (200)', r.status === 200);
  check('visitante não recebe permissão de edição', r.data.podeEditar === false);
}

console.log('\n9. Área de administração');
const admin = new Client();
{
  let r = await alice.req('GET', '/admin/usuarios');
  check('usuário comum NÃO acessa /admin (403)', r.status === 403);
  r = await alice.req('POST', '/admin/categorias', { json: { nome: 'Invasão', descricao: '' } });
  check('usuário comum NÃO cria categoria (403)', r.status === 403);
  r = await admin.login(ADMIN_EMAIL, ADMIN_SENHA);
  check('admin faz login', r.status === 200);
  r = await admin.req('GET', `/admin/usuarios?busca=${bobNome}`);
  check('admin lista usuários', r.status === 200 && r.data.itens.length === 1);
  check('lista de usuários não vaza e-mail nem hash de senha', !/@|senha|hash|\$2[aby]\$/i.test(r.text));
  const bobId = r.data.itens[0].id;
  r = await admin.req('POST', `/admin/usuarios/${bobId}/banir`);
  check('admin bane o bob (204)', r.status === 204);
  r = await bob.req('GET', '/auth/me');
  check('sessão do bob no site cai na hora', r.data && r.data.usuario === null);
  r = await bearer('GET', '/auth/me', bobToken);
  check('token JWT do bob também para de valer na hora', r.data && r.data.usuario === null);
  r = await bob.req('POST', `/topicos/${topicId}/respostas`, { json: { mensagem: 'ainda estou aqui?' } });
  check('bob banido não posta mais', r.status === 401 || r.status === 403);
  r = await bob.login(bobEmail, STRONG);
  check('bob banido não consegue entrar', r.status === 401);
  r = await admin.req('POST', `/admin/usuarios/${bobId}/desbanir`);
  check('admin desbane o bob', r.status === 204);
  r = await admin.req('DELETE', `/topicos/${topicId}`);
  check('admin apaga tópico de outra pessoa (204)', r.status === 204);
}

console.log('\n10. Logout revoga o token');
{
  const carol = new Client();
  const nome = 'carol_' + rand();
  await carol.req('POST', '/usuarios', { json: { nome, email: `${nome}@exemplo.test`, senha: STRONG } });
  await carol.login(`${nome}@exemplo.test`, STRONG);
  const roubado = carol.cookies.get(COOKIE);
  let r = await carol.req('POST', '/auth/logout');
  check('logout (204)', r.status === 204);
  r = await bearer('GET', '/auth/me', roubado);
  check('token copiado antes do logout não funciona mais', r.data && r.data.usuario === null);
}

console.log('\n11. Injeção de SQL na busca');
{
  for (const q of ["' OR 1=1 --", '%', '_', "'; DROP TABLE usuarios; --", '!%']) {
    const r = await alice.req('GET', `/topicos?busca=${encodeURIComponent(q.length < 2 ? q + q : q)}`);
    check(`busca por ${JSON.stringify(q)} é segura (sem erro 500)`, r.status === 200 || r.status === 400, `status=${r.status}`);
  }
  const r = await alice.req('GET', '/topicos?busca=%25%25');
  check('busca por "%%" não devolve tudo (curingas escapados)', r.status === 200 && r.data.totalItens === 0, JSON.stringify(r.data?.totalItens));
}

console.log('\n12. Limites contra abuso');
{
  const big = 'a'.repeat(70 * 1024);
  let r = await alice.req('POST', '/topicos', { json: { categoriaId: 1, titulo: 'Grande demais', mensagem: big } });
  check('corpo acima de 64 KB é recusado (413)', r.status === 413, `status=${r.status}`);
  const vitima = 'vitima_' + rand();
  const vitimaEmail = `${vitima}@exemplo.test`;
  await new Client().req('POST', '/usuarios', { json: { nome: vitima, email: vitimaEmail, senha: STRONG } });
  const atacante = new Client();
  const codes = [];
  for (let i = 0; i < 7; i++) codes.push((await atacante.login(vitimaEmail, 'tentativa errada ' + i)).status);
  check('força bruta: após 5 erros o login é bloqueado (429)', codes.slice(5).every((c) => c === 429), codes.join(','));
  r = await atacante.login(vitimaEmail, STRONG);
  check('nem a senha certa passa durante o bloqueio', r.status === 429);
}

console.log('\n13. Cabeçalhos de segurança do site');
{
  const res = await fetch(BASE + '/');
  const csp = res.headers.get('content-security-policy') || '';
  check('CSP sem scripts inline nem de terceiros', /script-src 'self'/.test(csp) && !/unsafe-inline/.test(csp));
  check('X-Frame-Options: DENY (anti clickjacking)', res.headers.get('x-frame-options') === 'DENY');
  check('X-Content-Type-Options: nosniff', res.headers.get('x-content-type-options') === 'nosniff');
  check('Referrer-Policy: no-referrer', res.headers.get('referrer-policy') === 'no-referrer');
  const notFound = await alice.req('GET', '/rota/que/nao/existe');
  check('erros não expõem stack trace', !/exception|at org\.|at com\./i.test(notFound.text));
  const traversal = await fetch(BASE + '/api/..%2F..%2Fetc/passwd');
  check('path traversal no proxy é bloqueado', traversal.status === 400 || traversal.status === 404 || traversal.status === 403, `status=${traversal.status}`);
}

console.log(`\nResultado: ${passed} ok, ${failed} falha(s)\n`);
process.exit(failed ? 1 : 0);

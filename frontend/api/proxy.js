// Proxy da Vercel -> API Java do FórumHub.
// Toda chamada para /api/... no site é reescrita (vercel.json) para esta função, que:
//  - repassa a requisição ao backend junto com um SEGREDO que só a Vercel e o backend conhecem;
//  - informa o IP real do visitante (a Vercel sobrescreve x-real-ip, então ele não pode ser forjado);
//  - repassa apenas cabeçalhos necessários (nada de vazar cabeçalhos internos);
//  - limita o tamanho do corpo da requisição.
// Sem dependências externas: menos código de terceiros, menos risco.

const MAX_BODY_BYTES = 64 * 1024;
const PATH_RE = /^[A-Za-z0-9_\-/]{0,200}$/;
// 'authorization' permite usar o token JWT (Insomnia/Postman) também pelo endereço da Vercel.
const REQUEST_HEADERS = ['accept', 'content-type', 'cookie', 'x-xsrf-token', 'authorization'];
const RESPONSE_HEADERS = ['content-type', 'cache-control', 'retry-after'];

function jsonError(status, message) {
  return new Response(JSON.stringify({ error: message }), {
    status,
    headers: { 'content-type': 'application/json; charset=utf-8', 'cache-control': 'no-store' },
  });
}

function clientIp(request) {
  const real = request.headers.get('x-real-ip');
  if (real) return real.trim();
  const fwd = request.headers.get('x-forwarded-for');
  return fwd ? fwd.split(',')[0].trim() : '0.0.0.0';
}

async function readBody(request) {
  if (!request.body) return new Uint8Array(0);
  const reader = request.body.getReader();
  const chunks = [];
  let size = 0;
  for (;;) {
    const { done, value } = await reader.read();
    if (done) break;
    size += value.byteLength;
    if (size > MAX_BODY_BYTES) {
      await reader.cancel();
      return null;
    }
    chunks.push(value);
  }
  const out = new Uint8Array(size);
  let offset = 0;
  for (const c of chunks) {
    out.set(c, offset);
    offset += c.byteLength;
  }
  return out;
}

export async function handle(request) {
  const backend = process.env.BACKEND_URL;
  const secret = process.env.PROXY_SECRET;
  if (!backend || !secret) {
    return jsonError(500, 'Servidor mal configurado.');
  }

  const url = new URL(request.url);
  let path = url.searchParams.get('path');
  if (path === null) path = url.pathname.replace(/^\/api\/?/, '');
  url.searchParams.delete('path');

  const segments = path.split('/');
  if (!PATH_RE.test(path) || segments.some((s) => s === '.' || s === '..')) {
    return jsonError(400, 'Requisição inválida.');
  }

  const base = new URL(backend);
  // O site chama /api/topicos; a API Java responde em /topicos.
  const target = new URL('/' + path, base);
  if (target.origin !== base.origin) {
    return jsonError(400, 'Requisição inválida.');
  }
  target.search = url.searchParams.toString();

  const headers = new Headers();
  for (const name of REQUEST_HEADERS) {
    const value = request.headers.get(name);
    if (value) headers.set(name, value);
  }
  headers.set('x-proxy-secret', secret);
  headers.set('x-client-ip', clientIp(request));
  headers.set('accept-encoding', 'identity');

  let body;
  if (request.method !== 'GET' && request.method !== 'HEAD') {
    body = await readBody(request);
    if (body === null) return jsonError(413, 'Conteúdo grande demais.');
  }

  let upstream;
  try {
    upstream = await fetch(target, {
      method: request.method,
      headers,
      body,
      redirect: 'manual',
      signal: AbortSignal.timeout(55_000),
    });
  } catch {
    return jsonError(502, 'O servidor do Vozzo está iniciando ou indisponível. Tente de novo em instantes.');
  }

  const out = new Headers();
  for (const name of RESPONSE_HEADERS) {
    const value = upstream.headers.get(name);
    if (value) out.set(name, value);
  }
  for (const cookie of upstream.headers.getSetCookie()) {
    out.append('set-cookie', cookie);
  }
  if (!out.has('cache-control')) out.set('cache-control', 'no-store');

  const noBody = upstream.status === 204 || upstream.status === 304 || request.method === 'HEAD';
  return new Response(noBody ? null : upstream.body, { status: upstream.status, headers: out });
}

export const GET = handle;
export const POST = handle;
export const PUT = handle;
export const DELETE = handle;
export const PATCH = handle;

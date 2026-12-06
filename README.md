# FórumHub — Vozzo

API REST de fórum desenvolvida como desafio de back-end, inspirada no fórum da Alura, agora com uma interface web própria: o **Vozzo**. Permite cadastro de usuários, login com JWT, categorias, tópicos, respostas, edição e exclusão dos próprios posts, busca e um painel de moderação.

## Como funciona

A Vercel não executa Java, então o projeto tem duas partes:

```
Navegador ──HTTPS──> Vercel (site Vozzo + proxy /api) ──HTTPS + segredo──> Render (API Java) ──SSL──> MySQL
```

| Pasta        | O que é                                                          | Onde publica               |
|--------------|------------------------------------------------------------------|----------------------------|
| raiz (`src`) | API em Java 21 + Spring Boot 4.2 (Spring Security, JPA, Flyway, JWT) | Render (Docker)        |
| `frontend/`  | Site Vozzo em HTML/CSS/JS puro + função `api/proxy.js`           | Vercel                     |
| banco        | MySQL 8                                                          | Aiven (grátis) ou outro    |

Para o navegador, tudo fica no mesmo domínio da Vercel. Por isso os cookies são "first-party", não há CORS, e a API recusa qualquer acesso que não venha do proxy.

## Tecnologias

- Java 21 e Spring Boot 4.2
- Spring Web MVC, Spring Data JPA e Spring Security
- JWT (jjwt) com HMAC-SHA256
- MySQL 8 e Flyway (migrações versionadas)
- Maven
- Site: HTML, CSS e JavaScript puros, sem nenhum pacote npm

## Endpoints

O site chama tudo com o prefixo `/api` (ex.: `/api/topicos`). O proxy da Vercel remove o prefixo antes de repassar para a API.

### Autenticação

| Método | Rota | Acesso | O que faz |
|---|---|---|---|
| POST | `/auth/login` | público | Login para clientes de API (Insomnia/Postman). Devolve `{ token, tipo: "Bearer", ... }` |
| POST | `/auth/sessao` | público | Login do site. Guarda o token num cookie HttpOnly (o JavaScript não consegue lê-lo) |
| POST | `/auth/logout` | público | Invalida os tokens do usuário em todos os aparelhos |
| GET | `/auth/me` | público | Usuário logado, ou `null` |

### Usuários, categorias, tópicos e respostas

| Método | Rota | Acesso |
|---|---|---|
| POST | `/usuarios` | público (cadastro: `nome`, `email`, `senha`) |
| GET | `/categorias` | público |
| GET | `/topicos?categoria=&busca=&pagina=` | público |
| GET | `/topicos/{id}?pagina=` | público (inclui as respostas) |
| POST | `/topicos` | logado (`categoriaId`, `titulo`, `mensagem`) |
| PUT | `/topicos/{id}` | autor ou admin |
| DELETE | `/topicos/{id}` | autor ou admin |
| POST | `/topicos/{id}/respostas` | logado (`mensagem`) |
| PUT | `/respostas/{id}` | autor ou admin |
| DELETE | `/respostas/{id}` | autor ou admin |

### Moderação (só administradores)

| Método | Rota |
|---|---|
| GET | `/admin/usuarios?busca=&pagina=` |
| POST | `/admin/usuarios/{id}/banir` e `/admin/usuarios/{id}/desbanir` |
| POST | `/admin/categorias` |
| DELETE | `/admin/categorias/{id}` |

**Regras de negócio:** não é permitido criar dois tópicos com o mesmo título e a mesma mensagem (resposta `409`). O autor de um tópico ou resposta é sempre o usuário logado, nunca o que vier no corpo da requisição.

### Exemplo no Insomnia/Postman

```
POST https://SEU-SITE.vercel.app/api/auth/login
Content-Type: application/json

{ "email": "seu@email.com", "senha": "sua senha" }
```

Use o `token` devolvido nas próximas requisições:

```
POST https://SEU-SITE.vercel.app/api/topicos
Authorization: Bearer SEU_TOKEN
Content-Type: application/json

{ "categoriaId": 1, "titulo": "Meu primeiro tópico", "mensagem": "Olá!" }
```

## Segurança

| Risco | Proteção |
|---|---|
| Vazamento de senhas | Senhas guardadas só como hash **BCrypt**. A API só devolve DTOs, então o hash nunca sai do servidor. |
| Vazamento de e-mails | O e-mail serve só para login. Ele não aparece em nenhuma resposta da API, nem no token JWT. |
| Token JWT forjado | Assinatura HMAC-SHA256 com chave de 256 bits vinda de `JWT_SECRET` (nunca do código). Tokens adulterados ou sem assinatura (`alg: none`) são ignorados. |
| Token roubado continuar valendo | Cada token carrega uma "versão" da sessão. Logout e banimento mudam a versão, e os tokens antigos param de valer na hora. |
| Roubo de token por XSS | No site, o token fica num cookie `HttpOnly`, `Secure` e `SameSite=Strict`, com prefixo `__Host-`. |
| XSS | O site **nunca** usa `innerHTML`: todo texto entra como `textContent`. CSP rígida (`script-src 'self'`, sem inline). |
| CSRF | Token CSRF obrigatório para quem usa o cookie (cabeçalho `X-XSRF-TOKEN`). Clientes de API com `Authorization: Bearer` não precisam dele. |
| Injeção de SQL | Só consultas parametrizadas (JPA). Os curingas `%` e `_` da busca são escapados. |
| Força bruta no login | No máximo 5 erros por e-mail+IP a cada 15 min, 30 tentativas por IP e 50 erros por conta/hora. |
| Descobrir quais contas existem | A mensagem de erro do login é sempre a mesma, e o tempo de resposta também. |
| Mexer no post de outra pessoa (IDOR) | Toda edição e exclusão confere no servidor se é o autor ou um admin. |
| Virar admin pelo cadastro | Campos extras (como `perfil`) são ignorados e nomes como "admin" são reservados. |
| Acesso direto à API | A API exige o `PROXY_SECRET` (comparação em tempo constante) e não sobe sem ele nem sem um `JWT_SECRET` forte. |
| Spam e abuso | Limites por usuário e por IP. Corpo da requisição limitado a 64 KB. Textos com tamanho máximo. |
| Vazar detalhes internos em erros | Respostas de erro genéricas, sem stack trace. Os detalhes ficam só no log. |
| Clickjacking e sniffing | `X-Frame-Options: DENY`, `frame-ancestors 'none'`, `nosniff`, HSTS, `Referrer-Policy: no-referrer`. |
| Truques com texto invisível | Caracteres de controle e de inversão de direção (bidi) são removidos. |

**O que mudou em relação à versão original do desafio:** a rota `GET /usuarios` listava todos os usuários com e-mail e hash da senha; `DELETE /usuarios/{id}` e `DELETE /topicos/{id}` deixavam qualquer pessoa logada apagar dados dos outros; `/usuarios/corrigir-senhas` era pública; a chave do JWT estava escrita no código e o token nunca era validado. Tudo isso foi corrigido.

**Testes automáticos:** `frontend/scripts/teste-seguranca.mjs` verifica 84 itens de ponta a ponta: CSRF, XSS, IDOR, JWT adulterado, revogação de token, injeção de SQL, força bruta, banimento, cabeçalhos e vazamento de dados.

### Limitações (leia antes de publicar)
- **Nenhum sistema é 100% invulnerável.** Mantenha as dependências atualizadas (veja "Manutenção").
- **Ainda não há recuperação de senha** (exigiria enviar e-mails).
- "Sair" encerra a sessão em **todos** os aparelhos da pessoa.
- Os limites de tentativas ficam **em memória**, o que funciona para 1 instância (o caso do plano gratuito). Se um dia usar várias instâncias, migre os limites para o banco ou para um Redis.
- No plano gratuito, o Render "dorme" após 15 min sem uso. A primeira visita depois disso pode levar cerca de 1 minuto.

## Rodar no seu computador

Requisitos: Java 21+, Maven (ou o `mvnw` incluso) e Node 20+. O perfil `dev` usa um banco H2 em memória, no modo de compatibilidade com MySQL, e credenciais **só locais**.

```powershell
./mvnw spring-boot:run "-Dspring-boot.run.profiles=dev"
```

Em outro terminal:

```powershell
cd frontend; node dev-server.mjs
```

Depois abra http://localhost:3000. O admin local é `admin@forumhub.test` (a senha está em `src/main/resources/application-dev.yml`).

Para usar o seu MySQL local em vez do H2, copie `application-mysql-local.example.yml` para `application-mysql-local.yml` (o Git ignora esse arquivo), preencha e rode com `"-Dspring-boot.run.profiles=dev,mysql-local"`.

Para rodar os testes de segurança, use um terceiro terminal:

```powershell
cd frontend; node scripts/teste-seguranca.mjs
```

## Publicar (passo a passo)

### 1. Coloque o projeto no GitHub
Envie a pasta do projeto para um repositório. O `.gitignore` já impede o envio de segredos.

### 2. Crie o banco MySQL
**Aiven (tem plano gratuito de MySQL):**
1. Crie um serviço MySQL e abra a aba **Overview**.
2. Monte as variáveis:
   - `DATABASE_URL` = `jdbc:mysql://HOST:PORTA/defaultdb?sslMode=REQUIRED`
   - `DATABASE_USERNAME` = `avnadmin` (ou o usuário mostrado)
   - `DATABASE_PASSWORD` = a senha mostrada

> `sslMode=REQUIRED` é obrigatório: garante que os dados trafeguem criptografados até o banco. As tabelas são criadas sozinhas pelo Flyway na primeira inicialização.

### 3. Publique a API no Render
1. No Render, vá em **New > Blueprint** e escolha o repositório. Ele lê o `render.yaml`.
2. Preencha `DATABASE_URL`, `DATABASE_USERNAME`, `DATABASE_PASSWORD`, `ADMIN_NOME`, `ADMIN_EMAIL` e `ADMIN_SENHA`.
   - A senha do admin precisa ter de 10 a 64 caracteres e não pode conter o nome nem o e-mail.
   - A conta de admin é criada só uma vez, na primeira inicialização. Se já existir uma conta comum com esse nome ou e-mail, ela **não** é promovida, por segurança.
3. `PROXY_SECRET` e `JWT_SECRET` são gerados sozinhos. Abra o serviço, vá em **Environment** e copie o `PROXY_SECRET`.
4. Quando o deploy terminar, anote a URL (ex.: `https://forumhub-api-xxxx.onrender.com`) e teste `.../health`.

### 4. Publique o site na Vercel
1. Na Vercel, vá em **Add New > Project** e importe o repositório.
2. Configure:
   - **Root Directory:** `frontend`
   - **Framework Preset:** `Other` (sem comando de build)
3. Em **Environment Variables**, adicione:
   - `BACKEND_URL` = a URL do Render (sem barra no final)
   - `PROXY_SECRET` = **o mesmo** valor do Render
4. Clique em Deploy, abra o site e entre com a conta de admin.

### 5. Confira a segurança em produção
Rode os testes contra o site publicado. Eles criam alguns usuários e tópicos de teste, então apague-os depois pelo painel de moderação:

```powershell
$env:BASE="https://SEU-SITE.vercel.app"; $env:BACKEND="https://forumhub-api-xxxx.onrender.com"; $env:TOKEN_COOKIE="__Host-forumhub_token"; $env:ADMIN_EMAIL="seu@email.com"; $env:ADMIN_SENHA="sua senha"; node scripts/teste-seguranca.mjs
```

## Manutenção
- **Atualize as dependências** de tempos em tempos: troque a versão do Spring Boot no `pom.xml` e faça um novo deploy. Ative o Dependabot no GitHub para receber avisos.
- **Troque o `PROXY_SECRET`** se suspeitar que vazou: gere um novo no Render e cole na Vercel.
- **Troque o `JWT_SECRET`** se suspeitar que vazou: todos os logins são encerrados na hora.
- **Backups:** confira a política de backup do seu provedor de MySQL.
- **Promover outro admin:** no banco, rode `UPDATE usuarios SET perfil = 'ADMIN', token_versao = token_versao + 1 WHERE nome_chave = 'nome_em_minusculas';`. A pessoa precisa entrar de novo.

---

Desafio realizado por Naylson Viana para a formação Back End da Alura.

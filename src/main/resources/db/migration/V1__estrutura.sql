-- Estrutura do FórumHub (MySQL 8+). Também roda no H2 em modo MySQL, usado nos testes locais.
-- As chaves estrangeiras ficam no fim de cada tabela: o MySQL ignora "REFERENCES" escrito na coluna.

CREATE TABLE usuarios (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    nome         VARCHAR(20)  NOT NULL,
    nome_chave   VARCHAR(20)  NOT NULL,
    email        VARCHAR(254) NOT NULL,
    senha_hash   VARCHAR(100) NOT NULL,
    perfil       VARCHAR(10)  NOT NULL DEFAULT 'USUARIO',
    banido       BOOLEAN      NOT NULL DEFAULT FALSE,
    token_versao INT          NOT NULL DEFAULT 0,
    criado_em    DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_usuarios_nome_chave UNIQUE (nome_chave),
    CONSTRAINT uq_usuarios_email UNIQUE (email),
    CONSTRAINT ck_usuarios_perfil CHECK (perfil IN ('USUARIO', 'ADMIN'))
);

CREATE TABLE categorias (
    id        BIGINT       NOT NULL AUTO_INCREMENT,
    slug      VARCHAR(40)  NOT NULL,
    nome      VARCHAR(60)  NOT NULL,
    descricao VARCHAR(200) NOT NULL DEFAULT '',
    ordem     INT          NOT NULL DEFAULT 0,
    criado_em DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_categorias_slug UNIQUE (slug)
);

CREATE TABLE topicos (
    id               BIGINT         NOT NULL AUTO_INCREMENT,
    categoria_id     BIGINT         NOT NULL,
    autor_id         BIGINT         NOT NULL,
    titulo           VARCHAR(150)   NOT NULL,
    mensagem         VARCHAR(10000) NOT NULL,
    total_respostas  INT            NOT NULL DEFAULT 0,
    criado_em        DATETIME(6)    NOT NULL,
    editado_em       DATETIME(6)    NULL,
    ultima_atividade DATETIME(6)    NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_topicos_categoria FOREIGN KEY (categoria_id) REFERENCES categorias (id),
    CONSTRAINT fk_topicos_autor FOREIGN KEY (autor_id) REFERENCES usuarios (id)
);

CREATE INDEX idx_topicos_atividade ON topicos (ultima_atividade DESC);
CREATE INDEX idx_topicos_categoria_atividade ON topicos (categoria_id, ultima_atividade DESC);
CREATE INDEX idx_topicos_titulo ON topicos (titulo);

CREATE TABLE respostas (
    id         BIGINT         NOT NULL AUTO_INCREMENT,
    topico_id  BIGINT         NOT NULL,
    autor_id   BIGINT         NOT NULL,
    mensagem   VARCHAR(10000) NOT NULL,
    criado_em  DATETIME(6)    NOT NULL,
    editado_em DATETIME(6)    NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_respostas_topico FOREIGN KEY (topico_id) REFERENCES topicos (id) ON DELETE CASCADE,
    CONSTRAINT fk_respostas_autor FOREIGN KEY (autor_id) REFERENCES usuarios (id)
);

CREATE INDEX idx_respostas_topico ON respostas (topico_id, criado_em, id);

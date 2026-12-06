package com.forum.hub.service;

import com.forum.hub.config.AppProperties;
import com.forum.hub.dto.PaginaDTO;
import com.forum.hub.dto.UsuarioDTO;
import com.forum.hub.infra.ApiException;
import com.forum.hub.model.Usuario;
import com.forum.hub.repository.UsuarioRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

@Service
public class UsuarioService {

    private static final Logger log = LoggerFactory.getLogger(UsuarioService.class);

    private final UsuarioRepository repository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final AppProperties props;

    public UsuarioService(UsuarioRepository repository, PasswordEncoder passwordEncoder,
                          AuthenticationManager authenticationManager, AppProperties props) {
        this.repository = repository;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.props = props;
    }

    /** Cadastro público. Campos extras enviados pelo cliente (como "perfil") são ignorados. */
    @Transactional
    public UsuarioDTO.Perfil cadastrar(UsuarioDTO.Cadastro dados) {
        String nome = TextRules.nome(dados.nome());
        String email = TextRules.email(dados.email());
        TextRules.senha(dados.senha(), nome, email);
        if (repository.existsByNomeChave(Usuario.chaveDoNome(nome))) {
            throw ApiException.conflict("Esse nome de usuário já está em uso.");
        }
        if (repository.existsByEmail(email)) {
            throw ApiException.conflict("Não foi possível criar a conta com esse e-mail.");
        }
        try {
            Usuario salvo = repository.saveAndFlush(
                    new Usuario(nome, email, passwordEncoder.encode(dados.senha()), Usuario.Perfil.USUARIO));
            return UsuarioDTO.Perfil.de(salvo);
        } catch (DataIntegrityViolationException e) {
            throw ApiException.conflict("Não foi possível criar a conta com esses dados.");
        }
    }

    /**
     * Confere e-mail e senha. Sempre a mesma mensagem de erro para "e-mail não existe", "senha errada"
     * e "conta suspensa": ninguém descobre quais contas existem.
     */
    @Transactional(readOnly = true)
    public Usuario autenticar(String email, String senha) {
        if (email == null || senha == null || senha.isEmpty()
                || senha.getBytes(StandardCharsets.UTF_8).length > 72 || email.length() > 254) {
            throw ApiException.credenciaisInvalidas();
        }
        try {
            authenticationManager.authenticate(UsernamePasswordAuthenticationToken.unauthenticated(email, senha));
        } catch (AuthenticationException e) {
            throw ApiException.credenciaisInvalidas();
        }
        return repository.findByEmail(email.trim().toLowerCase(Locale.ROOT))
                .filter(u -> !u.isBanido())
                .orElseThrow(ApiException::credenciaisInvalidas);
    }

    /** Logout: invalida todos os tokens do usuário (em todos os aparelhos). */
    @Transactional
    public void encerrarSessoes(long usuarioId) {
        repository.findById(usuarioId).ifPresent(Usuario::encerrarSessoes);
    }

    @Transactional(readOnly = true)
    public PaginaDTO<UsuarioDTO.Admin> listar(String busca, int pagina) {
        String q = TextRules.cleanLine(busca).toLowerCase(Locale.ROOT);
        if (q.length() > 20) {
            q = q.substring(0, 20);
        }
        PageRequest pr = PageRequest.of(pagina, 25, Sort.by(Sort.Direction.DESC, "criadoEm"));
        return PaginaDTO.de(repository.findByNomeChaveContaining(q, pr), UsuarioDTO.Admin::de);
    }

    @Transactional
    public void definirBanimento(Usuario admin, long usuarioId, boolean banido) {
        Usuario alvo = repository.findById(usuarioId)
                .orElseThrow(() -> ApiException.notFound("Usuário não encontrado."));
        if (alvo.getId().equals(admin.getId()) || alvo.isAdmin()) {
            throw ApiException.badRequest("Não é possível banir um administrador.");
        }
        // Banir também invalida, na hora, todos os tokens da pessoa.
        alvo.setBanido(banido);
        log.info("Administrador {} {} o usuário {}", admin.getId(), banido ? "baniu" : "desbaniu", alvo.getId());
    }

    /**
     * Cria a conta de administrador definida em ADMIN_NOME / ADMIN_EMAIL / ADMIN_SENHA, se ainda não existir.
     * Por segurança, NUNCA promove uma conta comum já existente (alguém poderia tê-la registrado antes
     * para ganhar acesso de administrador).
     */
    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void criarAdminInicial() {
        if (props.adminNome().isEmpty() || props.adminEmail().isEmpty()) {
            return;
        }
        String email;
        try {
            if (!props.adminNome().matches("^[A-Za-z0-9_]{3,20}$")) {
                throw ApiException.badRequest("ADMIN_NOME inválido.");
            }
            email = TextRules.email(props.adminEmail());
            TextRules.senha(props.adminSenha(), props.adminNome(), email);
        } catch (ApiException e) {
            log.error("Conta de administrador não criada: {}", e.getMessage());
            return;
        }
        var porEmail = repository.findByEmail(email);
        var porNome = repository.findByNomeChave(Usuario.chaveDoNome(props.adminNome()));
        if (porEmail.isPresent() || porNome.isPresent()) {
            boolean jaAdmin = porEmail.map(Usuario::isAdmin).orElse(false) && porNome.map(Usuario::isAdmin).orElse(false);
            if (!jaAdmin) {
                log.warn("ADMIN_NOME/ADMIN_EMAIL apontam para uma conta comum já existente; ela NÃO foi promovida.");
            }
            return;
        }
        repository.save(new Usuario(props.adminNome(), email, passwordEncoder.encode(props.adminSenha()),
                Usuario.Perfil.ADMIN));
        log.info("Conta de administrador criada.");
    }
}

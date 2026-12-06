package com.forum.hub.repository;

import com.forum.hub.model.Usuario;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface UsuarioRepository extends JpaRepository<Usuario, Long> {

    Optional<Usuario> findByEmail(String email);

    boolean existsByEmail(String email);

    Optional<Usuario> findByNomeChave(String nomeChave);

    boolean existsByNomeChave(String nomeChave);

    /** O Spring Data escapa sozinho os curingas (% e _) em buscas "Containing". */
    Page<Usuario> findByNomeChaveContaining(String trecho, Pageable pageable);
}

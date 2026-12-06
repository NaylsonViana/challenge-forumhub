package com.forum.hub.repository;

import com.forum.hub.model.Resposta;
import com.forum.hub.model.Topico;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface RespostaRepository extends JpaRepository<Resposta, Long> {

    @EntityGraph(attributePaths = {"autor"})
    @Query("select r from Resposta r where r.topico = :topico order by r.criadoEm asc, r.id asc")
    Page<Resposta> doTopico(@Param("topico") Topico topico, Pageable pageable);

    @EntityGraph(attributePaths = {"autor", "topico"})
    @Query("select r from Resposta r where r.id = :id")
    Optional<Resposta> detalhada(@Param("id") Long id);

    @Modifying
    @Query("delete from Resposta r where r.topico = :topico")
    int apagarDoTopico(@Param("topico") Topico topico);
}

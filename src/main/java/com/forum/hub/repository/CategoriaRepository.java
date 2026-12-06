package com.forum.hub.repository;

import com.forum.hub.model.Categoria;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface CategoriaRepository extends JpaRepository<Categoria, Long> {

    List<Categoria> findAllByOrderByOrdemAscNomeAsc();

    Optional<Categoria> findBySlug(String slug);

    boolean existsBySlug(String slug);

    @Query("select coalesce(max(c.ordem), 0) from Categoria c")
    int maiorOrdem();
}

package com.forum.hub.repository;

import com.forum.hub.model.Categoria;
import com.forum.hub.model.Topico;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface TopicoRepository extends JpaRepository<Topico, Long> {

    @EntityGraph(attributePaths = {"categoria", "autor"})
    @Query("select t from Topico t")
    Page<Topico> recentes(Pageable pageable);

    @EntityGraph(attributePaths = {"categoria", "autor"})
    @Query("select t from Topico t where t.categoria = :categoria")
    Page<Topico> daCategoria(@Param("categoria") Categoria categoria, Pageable pageable);

    /** O padrão já chega com %, _ e ! escapados (caractere de escape: !). */
    @EntityGraph(attributePaths = {"categoria", "autor"})
    @Query("select t from Topico t where lower(t.titulo) like :padrao escape '!' "
            + "or lower(t.mensagem) like :padrao escape '!'")
    Page<Topico> buscar(@Param("padrao") String padrao, Pageable pageable);

    @EntityGraph(attributePaths = {"categoria", "autor"})
    @Query("select t from Topico t where t.categoria = :categoria and "
            + "(lower(t.titulo) like :padrao escape '!' or lower(t.mensagem) like :padrao escape '!')")
    Page<Topico> buscarNaCategoria(@Param("categoria") Categoria categoria,
                                   @Param("padrao") String padrao,
                                   Pageable pageable);

    @EntityGraph(attributePaths = {"categoria", "autor"})
    @Query("select t from Topico t where t.id = :id")
    Optional<Topico> detalhado(@Param("id") Long id);

    /** Regra do desafio: não pode haver dois tópicos com o mesmo título e a mesma mensagem. */
    boolean existsByTituloAndMensagem(String titulo, String mensagem);

    @Query("select count(t) > 0 from Topico t where t.titulo = :titulo and t.mensagem = :mensagem and t.id <> :id")
    boolean existeOutroIgual(@Param("titulo") String titulo, @Param("mensagem") String mensagem, @Param("id") Long id);

    boolean existsByCategoria(Categoria categoria);

    @Query("select t.categoria.id, count(t) from Topico t group by t.categoria.id")
    List<Object[]> totalPorCategoria();
}

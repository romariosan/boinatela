package br.com.appcompregado.repository;

import br.com.appcompregado.domain.SiteAccessLog;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SiteAccessLogRepository extends JpaRepository<SiteAccessLog, Long> {

    @Query("""
            SELECT COUNT(a) FROM SiteAccessLog a
            WHERE a.createdAt >= :inicio AND a.createdAt < :fim
            """)
    long countVisualizacoes(@Param("inicio") LocalDateTime inicio, @Param("fim") LocalDateTime fim);

    @Query("""
            SELECT COUNT(DISTINCT a.visitorId) FROM SiteAccessLog a
            WHERE a.createdAt >= :inicio AND a.createdAt < :fim
            """)
    long countVisitantes(@Param("inicio") LocalDateTime inicio, @Param("fim") LocalDateTime fim);

    @Query("""
            SELECT a.path, COUNT(a) FROM SiteAccessLog a
            WHERE a.createdAt >= :inicio AND a.createdAt < :fim
            GROUP BY a.path
            ORDER BY COUNT(a) DESC
            """)
    List<Object[]> paginas(@Param("inicio") LocalDateTime inicio, @Param("fim") LocalDateTime fim);

    @Query("""
            SELECT a.source, COUNT(a) FROM SiteAccessLog a
            WHERE a.createdAt >= :inicio AND a.createdAt < :fim
            GROUP BY a.source
            ORDER BY COUNT(a) DESC
            """)
    List<Object[]> origens(@Param("inicio") LocalDateTime inicio, @Param("fim") LocalDateTime fim);

    @Query("""
            SELECT a.deviceType, COUNT(a) FROM SiteAccessLog a
            WHERE a.createdAt >= :inicio AND a.createdAt < :fim
            GROUP BY a.deviceType
            """)
    List<Object[]> dispositivos(@Param("inicio") LocalDateTime inicio, @Param("fim") LocalDateTime fim);

    @Query("""
            SELECT a.createdAt, a.visitorId FROM SiteAccessLog a
            WHERE a.createdAt >= :inicio AND a.createdAt < :fim
            """)
    List<Object[]> instantes(@Param("inicio") LocalDateTime inicio, @Param("fim") LocalDateTime fim);
}

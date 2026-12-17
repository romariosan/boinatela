package br.com.appcompregado.domain;

import br.com.appcompregado.domain.enums.TipoDispositivo;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

/** Uma abertura de tela no site. O visitante é anônimo (UUID no aparelho). */
@Entity
@Table(
        name = "site_access_log",
        indexes = {
            @Index(name = "idx_site_access_log_created_at", columnList = "created_at"),
            @Index(name = "idx_site_access_log_visitor_id", columnList = "visitor_id")
        })
public class SiteAccessLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "visitor_id", nullable = false, length = 36)
    private String visitorId;

    @Column(nullable = false, length = 500)
    private String path;

    /** origem ou utm_source. Nulo = acesso direto. */
    @Column(length = 80)
    private String source;

    @Column(length = 500)
    private String referrer;

    @Enumerated(EnumType.STRING)
    @Column(name = "device_type", nullable = false, length = 16)
    private TipoDispositivo deviceType;

    /** Horário de Brasília, sem fuso gravado. */
    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    public Long getId() {
        return id;
    }

    public String getVisitorId() {
        return visitorId;
    }

    public void setVisitorId(String visitorId) {
        this.visitorId = visitorId;
    }

    public String getPath() {
        return path;
    }

    public void setPath(String path) {
        this.path = path;
    }

    public String getSource() {
        return source;
    }

    public void setSource(String source) {
        this.source = source;
    }

    public String getReferrer() {
        return referrer;
    }

    public void setReferrer(String referrer) {
        this.referrer = referrer;
    }

    public TipoDispositivo getDeviceType() {
        return deviceType;
    }

    public void setDeviceType(TipoDispositivo deviceType) {
        this.deviceType = deviceType;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}

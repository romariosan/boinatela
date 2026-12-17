package br.com.appcompregado.config;

import br.com.appcompregado.domain.Anuncio;
import br.com.appcompregado.service.VitrineCache;
import java.util.List;
import org.hibernate.boot.Metadata;
import org.hibernate.boot.spi.BootstrapContext;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.hibernate.event.service.spi.EventListenerRegistry;
import org.hibernate.event.spi.EventType;
import org.hibernate.event.spi.PostCommitDeleteEventListener;
import org.hibernate.event.spi.PostCommitInsertEventListener;
import org.hibernate.event.spi.PostCommitUpdateEventListener;
import org.hibernate.event.spi.PostDeleteEvent;
import org.hibernate.event.spi.PostInsertEvent;
import org.hibernate.event.spi.PostUpdateEvent;
import org.hibernate.integrator.spi.Integrator;
import org.hibernate.jpa.boot.spi.IntegratorProvider;
import org.hibernate.persister.entity.EntityPersister;
import org.hibernate.service.spi.SessionFactoryServiceRegistry;
import org.springframework.boot.autoconfigure.orm.jpa.HibernatePropertiesCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Depois do commit de qualquer anúncio, a vitrine pública é relida do banco. */
@Configuration
public class VitrineHibernateConfig {

    @Bean
    HibernatePropertiesCustomizer limpaVitrineNoCommit(VitrineCache cache) {
        return properties -> properties.put(
                "hibernate.integrator_provider", (IntegratorProvider) () -> List.of(new Integrador(cache)));
    }

    private record Integrador(VitrineCache cache) implements Integrator {
        @Override
        public void integrate(
                Metadata metadata, BootstrapContext bootstrapContext, SessionFactoryImplementor sessionFactory) {
            EventListenerRegistry registro =
                    sessionFactory.getServiceRegistry().getService(EventListenerRegistry.class);
            Ouvinte ouvinte = new Ouvinte(cache);
            registro.appendListeners(EventType.POST_COMMIT_INSERT, ouvinte);
            registro.appendListeners(EventType.POST_COMMIT_UPDATE, ouvinte);
            registro.appendListeners(EventType.POST_COMMIT_DELETE, ouvinte);
        }

        @Override
        public void disintegrate(SessionFactoryImplementor sessionFactory, SessionFactoryServiceRegistry registry) {}
    }

    private record Ouvinte(VitrineCache cache)
            implements PostCommitInsertEventListener, PostCommitUpdateEventListener, PostCommitDeleteEventListener {

        @Override
        public void onPostInsert(PostInsertEvent event) {
            limparSeAnuncio(event.getEntity());
        }

        @Override
        public void onPostUpdate(PostUpdateEvent event) {
            limparSeAnuncio(event.getEntity());
        }

        @Override
        public void onPostDelete(PostDeleteEvent event) {
            limparSeAnuncio(event.getEntity());
        }

        @Override
        public boolean requiresPostCommitHandling(EntityPersister persister) {
            return true;
        }

        @Override
        public void onPostInsertCommitFailed(PostInsertEvent event) {}

        @Override
        public void onPostUpdateCommitFailed(PostUpdateEvent event) {}

        @Override
        public void onPostDeleteCommitFailed(PostDeleteEvent event) {}

        private void limparSeAnuncio(Object entidade) {
            if (entidade instanceof Anuncio) {
                cache.limpar();
            }
        }
    }
}

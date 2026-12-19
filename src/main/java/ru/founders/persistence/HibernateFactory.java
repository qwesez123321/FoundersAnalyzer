package ru.founders.persistence;

import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import ru.founders.entity.Founder;
import ru.founders.entity.Individual;
import ru.founders.entity.LegalEntity;

public final class HibernateFactory {

    private HibernateFactory() {
    }

    public static SessionFactory create(
            String databaseUrl,
            String schemaAction
    ) {
        return new Configuration()
                .setProperty("hibernate.connection.driver_class",
                        "org.h2.Driver")
                .setProperty("hibernate.connection.url",
                        databaseUrl)
                .setProperty("hibernate.connection.username",
                        "sa")
                .setProperty("hibernate.connection.password",
                        "")
                .setProperty("hibernate.hbm2ddl.auto",
                        schemaAction)
                .setProperty("hibernate.hbm2ddl.halt_on_error",
                        "true")
                .addAnnotatedClass(LegalEntity.class)
                .addAnnotatedClass(Individual.class)
                .addAnnotatedClass(Founder.class)
                .buildSessionFactory();
    }
}
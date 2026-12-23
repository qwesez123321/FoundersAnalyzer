package ru.founders.service;

import org.hibernate.SessionFactory;
import ru.founders.entity.Founder;
import ru.founders.entity.Individual;
import ru.founders.entity.LegalEntity;

import java.time.LocalDate;
import java.util.List;

public class FounderService {

    private final SessionFactory factory;

    public FounderService(SessionFactory factory) {
        if (factory == null) {
            throw new IllegalArgumentException(
                    "SessionFactory не может быть null"
            );
        }

        this.factory = factory;
    }

    public List<DirectFounder> findDirectFounders(
            long companyId,
            LocalDate date
    ) {

        if (companyId <= 0) {
            throw new IllegalArgumentException(
                    "Некорректный идентификатор юридического лица"
            );
        }

        if (date == null) {
            throw new IllegalArgumentException(
                    "Не указана дата"
            );
        }

        return factory.fromTransaction(session -> {

            if (session.find(LegalEntity.class, companyId) == null) {
                throw new IllegalArgumentException(
                        "Юридическое лицо не найдено"
                );
            }

            return session.createQuery("""
                    SELECT f
                    FROM Founder f
                    LEFT JOIN FETCH f.founderLegalEntity
                    LEFT JOIN FETCH f.founderIndividual
                    WHERE f.company.id = :companyId
                    AND f.startDate <= :date
                    AND (f.endDate IS NULL OR f.endDate >= :date)
                    ORDER BY f.id
                    """, Founder.class)
                    .setParameter("companyId", companyId)
                    .setParameter("date", date)
                    .getResultList()
                    .stream()
                    .map(FounderService::toDirectFounder)
                    .toList();
        });
    }

    private static DirectFounder toDirectFounder(Founder founder) {

        LegalEntity legalEntity = founder.getFounderLegalEntity();

        if (legalEntity != null) {
            return new DirectFounder(
                    DirectFounder.Type.LEGAL_ENTITY,
                    legalEntity.getId(),
                    legalEntity.getName(),
                    founder.getSharePercent()
            );
        }

        Individual individual = founder.getFounderIndividual();

        return new DirectFounder(
                DirectFounder.Type.INDIVIDUAL,
                individual.getId(),
                individual.getFullName(),
                founder.getSharePercent()
        );
    }
}
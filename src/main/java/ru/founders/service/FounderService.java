package ru.founders.service;

import org.hibernate.Session;
import org.hibernate.SessionFactory;
import ru.founders.entity.Founder;
import ru.founders.entity.Individual;
import ru.founders.entity.LegalEntity;

import java.time.LocalDate;
import java.util.*;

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

        validateArguments(companyId, date);

        return factory.fromTransaction(session -> {
            requireCompany(session, companyId);

            return findActiveFounders(
                    session, companyId, date
            );
        });
    }

    public Map<Long, List<DirectFounder>> findOwnershipGraph(
            long companyId,
            LocalDate date
    ) {

        validateArguments(companyId, date);

        return factory.fromTransaction(session -> {

            requireCompany(session, companyId);

            Map<Long, List<DirectFounder>> graph =
                    new LinkedHashMap<>();

            Set<Long> discovered = new HashSet<>();

            Deque<Long> queue = new ArrayDeque<>();

            discovered.add(companyId);
            queue.add(companyId);

            while (!queue.isEmpty()) {

                long currentId = queue.removeFirst();

                List<DirectFounder> founders =
                        findActiveFounders(
                                session, currentId, date
                        );

                graph.put(currentId, founders);

                for (DirectFounder founder : founders) {

                    if (founder.type()
                            == DirectFounder.Type.LEGAL_ENTITY
                            && discovered.add(founder.id())) {

                        queue.addLast(founder.id());
                    }
                }
            }

            return Collections.unmodifiableMap(graph);
        });
    }

    private static void validateArguments(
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
    }

    private static void requireCompany(
            Session session,
            long companyId
    ) {

        if (session.find(LegalEntity.class, companyId) == null) {
            throw new IllegalArgumentException(
                    "Юридическое лицо не найдено"
            );
        }
    }

    private static List<DirectFounder> findActiveFounders(
            Session session,
            long companyId,
            LocalDate date
    ) {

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
    }

    private static DirectFounder toDirectFounder(
            Founder founder
    ) {

        LegalEntity legalEntity =
                founder.getFounderLegalEntity();

        if (legalEntity != null) {
            return new DirectFounder(
                    DirectFounder.Type.LEGAL_ENTITY,
                    legalEntity.getId(),
                    legalEntity.getName(),
                    founder.getSharePercent()
            );
        }

        Individual individual =
                founder.getFounderIndividual();

        return new DirectFounder(
                DirectFounder.Type.INDIVIDUAL,
                individual.getId(),
                individual.getFullName(),
                founder.getSharePercent()
        );
    }
}
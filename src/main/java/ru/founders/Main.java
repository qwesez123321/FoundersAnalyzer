package ru.founders;

import org.hibernate.Session;
import org.hibernate.SessionFactory;
import ru.founders.entity.Founder;
import ru.founders.entity.Individual;
import ru.founders.entity.LegalEntity;
import ru.founders.persistence.HibernateFactory;
import ru.founders.service.FounderService;
import ru.founders.service.UltimateOwnershipCalculator;
import ru.founders.service.UltimateOwnershipResult;

import java.io.PrintStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public final class Main {

    private static final LocalDate DEMO_DATE =
            LocalDate.of(2025, 6, 1);

    private Main() {
    }

    public static void main(String[] args) {
        run(System.out);
    }

    static void run(PrintStream out) {

        try (SessionFactory factory = HibernateFactory.create(
                "jdbc:h2:mem:founders_demo",
                "create-drop"
        )) {

            List<LegalEntity> companies = createDemoData(factory);

            UltimateOwnershipCalculator calculator =
                    new UltimateOwnershipCalculator(
                            new FounderService(factory)
                    );

            out.println("Анализ конечных учредителей");
            out.println("Дата расчёта: " + DEMO_DATE);

            for (LegalEntity company : companies) {

                UltimateOwnershipResult result =
                        calculator.calculate(
                                company.getId(),
                                DEMO_DATE
                        );

                printResult(out, company, result);
            }
        }
    }

    private static List<LegalEntity> createDemoData(
            SessionFactory factory
    ) {

        LegalEntity companyA = new LegalEntity("Компания А");
        LegalEntity companyB = new LegalEntity("Компания Б");

        LegalEntity incomplete =
                new LegalEntity("Компания с неизвестной долей");

        LegalEntity invalid =
                new LegalEntity("Компания с некорректными долями");

        LegalEntity closed =
                new LegalEntity("Компания с замкнутым циклом");

        Individual ivanov =
                new Individual("Иванов Иван Иванович");

        Individual petrov =
                new Individual("Петров Петр Петрович");

        Individual sidorov =
                new Individual("Сидоров Сергей Сергеевич");

        factory.inTransaction(session -> {

            for (LegalEntity company : List.of(
                    companyA, companyB, incomplete, invalid, closed
            )) {
                session.persist(company);
            }

            for (Individual individual : List.of(
                    ivanov, petrov, sidorov
            )) {
                session.persist(individual);
            }

            // Циклическое владение.
            addFounder(session, companyA, companyB, null, "40");
            addFounder(session, companyA, null, ivanov, "60");

            addFounder(session, companyB, companyA, null, "50");
            addFounder(session, companyB, null, petrov, "50");

            // Неизвестная доля.
            addFounder(session, incomplete, null, ivanov, "60");
            addFounder(session, incomplete, null, petrov, null);

            // Некорректная сумма долей.
            addFounder(session, invalid, null, ivanov, "60");
            addFounder(session, invalid, null, petrov, "60");
            addFounder(session, invalid, null, sidorov, null);

            // Полностью замкнутый цикл.
            addFounder(session, closed, closed, null, "100");
        });

        return List.of(
                companyA,
                incomplete,
                invalid,
                closed
        );
    }

    private static void addFounder(
            Session session,
            LegalEntity company,
            LegalEntity founderCompany,
            Individual founderIndividual,
            String share
    ) {

        session.persist(new Founder(
                company,
                founderCompany,
                founderIndividual,
                share == null ? null : new BigDecimal(share),
                DEMO_DATE,
                null
        ));
    }

    private static void printResult(
            PrintStream out,
            LegalEntity company,
            UltimateOwnershipResult result
    ) {

        out.println();
        out.println("Компания: " + company.getName());
        out.println("Статус: " + result.status());

        if (result.status()
                == UltimateOwnershipResult.Status.INVALID) {

            out.println(
                    "Некорректные доли у компаний с ID: "
                            + result.invalidCompanyIds()
            );

            return;
        }

        for (var founder : result.founders()) {

            out.println(
                    founder.fullName()
                            + ": известная доля "
                            + formatPercent(founder.knownSharePercent())
                            + (founder.hasUnknownContribution()
                            ? " (есть неизвестная составляющая)"
                            : "")
            );
        }

        out.println(
                "Сумма известных долей: "
                        + formatPercent(result.knownTotalSharePercent())
        );

        out.println(
                "Нераспределённая доля: "
                        + formatPercent(result.unresolvedSharePercent())
        );
    }

    private static String formatPercent(BigDecimal value) {
        return value.stripTrailingZeros().toPlainString() + "%";
    }
}
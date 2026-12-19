package ru.founders.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.Check;

import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "founders")
@Check(constraints = """
        (
            (founder_legal_entity_id IS NOT NULL
                AND founder_individual_id IS NULL)
            OR
            (founder_legal_entity_id IS NULL
                AND founder_individual_id IS NOT NULL)
        )
        AND
        (share_percent IS NULL
            OR share_percent BETWEEN 0 AND 100)
        AND
        (end_date IS NULL OR end_date >= start_date)
        """)
public class Founder {

    private static final BigDecimal MAX_SHARE =
            new BigDecimal("100");

    private static final int SHARE_SCALE = 18;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "company_id", nullable = false)
    private LegalEntity company;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "founder_legal_entity_id")
    private LegalEntity founderLegalEntity;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "founder_individual_id")
    private Individual founderIndividual;

    @Column(name = "share_percent",
            precision = SHARE_SCALE + 3,
            scale = SHARE_SCALE)
    private BigDecimal sharePercent;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date")
    private LocalDate endDate;

    protected Founder() {
    }

    public Founder(
            LegalEntity company,
            LegalEntity founderLegalEntity,
            Individual founderIndividual,
            BigDecimal sharePercent,
            LocalDate startDate,
            LocalDate endDate
    ) {

        if (company == null) {
            throw new IllegalArgumentException(
                    "Не указано юридическое лицо"
            );
        }

        if ((founderLegalEntity == null
                && founderIndividual == null)
                || (founderLegalEntity != null
                && founderIndividual != null)) {
            throw new IllegalArgumentException(
                    "Необходимо указать ровно одного учредителя"
            );
        }

        if (sharePercent != null) {
            if (sharePercent.signum() < 0
                    || sharePercent.compareTo(MAX_SHARE) > 0) {
                throw new IllegalArgumentException(
                        "Доля должна быть от 0 до 100 процентов"
                );
            }

            if (sharePercent.stripTrailingZeros().scale()
                    > SHARE_SCALE) {
                throw new IllegalArgumentException(
                        "Превышена допустимая точность доли"
                );
            }
        }

        if (startDate == null) {
            throw new IllegalArgumentException(
                    "Не указана дата начала владения"
            );
        }

        if (endDate != null && endDate.isBefore(startDate)) {
            throw new IllegalArgumentException(
                    "Дата окончания раньше даты начала"
            );
        }

        this.company = company;
        this.founderLegalEntity = founderLegalEntity;
        this.founderIndividual = founderIndividual;
        this.sharePercent = sharePercent;
        this.startDate = startDate;
        this.endDate = endDate;
    }

    public Long getId() {
        return id;
    }

    public LegalEntity getCompany() {
        return company;
    }

    public LegalEntity getFounderLegalEntity() {
        return founderLegalEntity;
    }

    public Individual getFounderIndividual() {
        return founderIndividual;
    }

    public BigDecimal getSharePercent() {
        return sharePercent;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public LocalDate getEndDate() {
        return endDate;
    }
}
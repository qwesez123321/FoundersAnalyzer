package ru.founders.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public class ShareValidationService {

    private static final BigDecimal FULL_SHARE =
            BigDecimal.valueOf(100);

    private final FounderService founderService;

    public ShareValidationService(FounderService founderService) {
        if (founderService == null) {
            throw new IllegalArgumentException(
                    "FounderService не может быть null"
            );
        }

        this.founderService = founderService;
    }

    public ShareValidationResult validateDirectShares(
            long companyId,
            LocalDate date
    ) {
        return summarize(
                founderService.findDirectFounders(companyId, date)
        );
    }

    static ShareValidationResult summarize(
            List<DirectFounder> founders
    ) {
        BigDecimal knownSum = BigDecimal.ZERO;
        boolean hasUnknownShares = false;

        for (DirectFounder founder : founders) {
            BigDecimal share = founder.sharePercent();

            if (share == null) {
                hasUnknownShares = true;
            } else {
                knownSum = knownSum.add(share);
            }
        }

        int comparison = knownSum.compareTo(FULL_SHARE);

        ShareValidationResult.Status status;

        if (comparison > 0) {
            status = ShareValidationResult.Status.INVALID;
        } else if (hasUnknownShares) {
            status = ShareValidationResult.Status.INCOMPLETE;
        } else if (comparison == 0) {
            status = ShareValidationResult.Status.VALID;
        } else {
            status = ShareValidationResult.Status.INVALID;
        }

        return new ShareValidationResult(
                status,
                knownSum,
                hasUnknownShares
        );
    }
}
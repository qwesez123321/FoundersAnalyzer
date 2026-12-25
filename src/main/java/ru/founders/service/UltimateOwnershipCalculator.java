package ru.founders.service;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.MathContext;
import java.time.LocalDate;
import java.util.*;

public final class UltimateOwnershipCalculator {

    private final FounderService founderService;

    public UltimateOwnershipCalculator(FounderService founderService) {
        if (founderService == null) {
            throw new IllegalArgumentException(
                    "FounderService не может быть null"
            );
        }

        this.founderService = founderService;
    }

    public UltimateOwnershipResult calculate(
            long companyId,
            LocalDate date
    ) {
        return calculateFromGraph(
                companyId,
                founderService.findOwnershipGraph(companyId, date)
        );
    }

    static UltimateOwnershipResult calculateFromGraph(
            long companyId,
            Map<Long, List<DirectFounder>> graph
    ) {
        Reachability reachable =
                findReachable(companyId, graph);

        List<Long> invalidCompanies = new ArrayList<>();
        boolean incomplete = false;

        for (long id : reachable.companies()) {
            ShareValidationResult validation =
                    ShareValidationService.summarize(graph.get(id));

            switch (validation.status()) {
                case INVALID -> invalidCompanies.add(id);
                case INCOMPLETE -> incomplete = true;
                case VALID -> {
                }
            }
        }

        if (!invalidCompanies.isEmpty()) {
            return new UltimateOwnershipResult(
                    UltimateOwnershipResult.Status.INVALID,
                    List.of(),
                    null,
                    null,
                    invalidCompanies
            );
        }

        Map<Long, Fraction> knownShares =
                calculateKnownShares(
                        companyId,
                        graph,
                        reachable.knownCompanies()
                );

        List<UltimateOwnershipResult.FounderShare> founders =
                new ArrayList<>();

        Fraction total = Fraction.ZERO;

        for (var entry : reachable.individuals().entrySet()) {
            long id = entry.getKey();

            Fraction share =
                    knownShares.getOrDefault(id, Fraction.ZERO);

            total = total.add(share);

            founders.add(
                    new UltimateOwnershipResult.FounderShare(
                            id,
                            entry.getValue(),
                            share.toDecimal(),
                            reachable.uncertainIndividuals().contains(id)
                    )
            );
        }

        Fraction unresolved =
                Fraction.HUNDRED.subtract(total);

        UltimateOwnershipResult.Status status;

        if (incomplete) {
            status = UltimateOwnershipResult.Status.INCOMPLETE;
        } else if (unresolved.isZero()) {
            status = UltimateOwnershipResult.Status.COMPLETE;
        } else {
            status = UltimateOwnershipResult.Status.UNALLOCATED;
        }

        return new UltimateOwnershipResult(
                status,
                founders,
                total.toDecimal(),
                unresolved.toDecimal(),
                List.of()
        );
    }

    private static Reachability findReachable(
            long companyId,
            Map<Long, List<DirectFounder>> graph
    ) {
        Set<Long> companies = new TreeSet<>();
        Set<Long> knownCompanies = new HashSet<>();

        Map<Long, String> individuals = new TreeMap<>();

        Set<Long> uncertainIndividuals = new HashSet<>();
        Set<PathState> visited = new HashSet<>();

        Deque<PathState> queue = new ArrayDeque<>();

        queue.add(new PathState(companyId, false));

        while (!queue.isEmpty()) {
            PathState state = queue.removeFirst();

            if (!visited.add(state)) {
                continue;
            }

            companies.add(state.companyId());

            if (!state.unknown()) {
                knownCompanies.add(state.companyId());
            }

            for (DirectFounder founder : graph.get(state.companyId())) {
                BigDecimal share = founder.sharePercent();

                boolean possible =
                        share == null || share.signum() > 0;

                boolean unknown =
                        state.unknown() || share == null;

                if (founder.type() == DirectFounder.Type.INDIVIDUAL) {

                    individuals.putIfAbsent(
                            founder.id(),
                            founder.name()
                    );

                    if (possible && unknown) {
                        uncertainIndividuals.add(founder.id());
                    }

                } else if (possible) {
                    queue.addLast(
                            new PathState(founder.id(), unknown)
                    );
                }
            }
        }

        return new Reachability(
                companies,
                knownCompanies,
                individuals,
                uncertainIndividuals
        );
    }

    private static Map<Long, Fraction> calculateKnownShares(
            long rootId,
            Map<Long, List<DirectFounder>> graph,
            Set<Long> knownCompanies
    ) {
        Set<Long> useful =
                findCompaniesLeadingToIndividuals(
                        graph,
                        knownCompanies
                );

        if (!useful.contains(rootId)) {
            return Map.of();
        }

        List<Long> ids = new ArrayList<>(useful);
        Collections.sort(ids);

        int n = ids.size();

        Map<Long, Integer> indexes = new HashMap<>();

        for (int i = 0; i < n; i++) {
            indexes.put(ids.get(i), i);
        }

        Fraction[][] matrix = new Fraction[n][n + 1];

        for (int i = 0; i < n; i++) {
            Arrays.fill(matrix[i], Fraction.ZERO);
            matrix[i][i] = Fraction.ONE;
        }

        matrix[indexes.get(rootId)][n] = Fraction.ONE;

        // Система весов владения: w = e + A^T * w.
        for (int source = 0; source < n; source++) {

            for (DirectFounder founder : graph.get(ids.get(source))) {

                if (founder.type() == DirectFounder.Type.LEGAL_ENTITY
                        && isPositiveKnown(founder.sharePercent())
                        && indexes.containsKey(founder.id())) {

                    int target = indexes.get(founder.id());

                    Fraction rate =
                            Fraction.of(founder.sharePercent())
                                    .divide(Fraction.HUNDRED);

                    matrix[target][source] =
                            matrix[target][source].subtract(rate);
                }
            }
        }

        solve(matrix);

        Map<Long, Fraction> shares = new HashMap<>();

        for (int i = 0; i < n; i++) {
            Fraction weight = matrix[i][n];

            for (DirectFounder founder : graph.get(ids.get(i))) {

                if (founder.type() == DirectFounder.Type.INDIVIDUAL
                        && isPositiveKnown(founder.sharePercent())) {

                    Fraction contribution =
                            weight.multiply(
                                    Fraction.of(founder.sharePercent())
                            );

                    shares.merge(
                            founder.id(),
                            contribution,
                            Fraction::add
                    );
                }
            }
        }

        return shares;
    }

    private static Set<Long> findCompaniesLeadingToIndividuals(
            Map<Long, List<DirectFounder>> graph,
            Set<Long> knownCompanies
    ) {
        Map<Long, List<Long>> parents = new HashMap<>();

        Set<Long> useful = new HashSet<>();
        Deque<Long> queue = new ArrayDeque<>();

        for (long id : knownCompanies) {

            for (DirectFounder founder : graph.get(id)) {

                if (!isPositiveKnown(founder.sharePercent())) {
                    continue;
                }

                if (founder.type() == DirectFounder.Type.INDIVIDUAL) {

                    if (useful.add(id)) {
                        queue.addLast(id);
                    }

                } else {

                    parents.computeIfAbsent(
                            founder.id(),
                            key -> new ArrayList<>()
                    ).add(id);
                }
            }
        }

        while (!queue.isEmpty()) {
            long id = queue.removeFirst();

            for (long parent : parents.getOrDefault(id, List.of())) {

                if (useful.add(parent)) {
                    queue.addLast(parent);
                }
            }
        }

        return useful;
    }

    private static boolean isPositiveKnown(BigDecimal share) {
        return share != null && share.signum() > 0;
    }

    // Метод Гаусса — Жордана без промежуточного округления.
    private static void solve(Fraction[][] matrix) {

        int n = matrix.length;

        for (int col = 0; col < n; col++) {

            int pivot = col;

            while (pivot < n && matrix[pivot][col].isZero()) {
                pivot++;
            }

            if (pivot == n) {
                throw new IllegalStateException(
                        "Система долей не имеет единственного решения"
                );
            }

            Fraction[] temp = matrix[col];
            matrix[col] = matrix[pivot];
            matrix[pivot] = temp;

            Fraction divisor = matrix[col][col];

            for (int j = col; j <= n; j++) {
                matrix[col][j] =
                        matrix[col][j].divide(divisor);
            }

            for (int i = 0; i < n; i++) {

                if (i == col || matrix[i][col].isZero()) {
                    continue;
                }

                Fraction factor = matrix[i][col];

                for (int j = col; j <= n; j++) {

                    matrix[i][j] =
                            matrix[i][j].subtract(
                                    factor.multiply(matrix[col][j])
                            );
                }
            }
        }
    }

    private record PathState(
            long companyId,
            boolean unknown
    ) {
    }

    private record Reachability(
            Set<Long> companies,
            Set<Long> knownCompanies,
            Map<Long, String> individuals,
            Set<Long> uncertainIndividuals
    ) {
    }

    // Точная дробь на основе BigInteger.
    private record Fraction(
            BigInteger numerator,
            BigInteger denominator
    ) {

        private static final Fraction ZERO =
                of(BigDecimal.ZERO);

        private static final Fraction ONE =
                of(BigDecimal.ONE);

        private static final Fraction HUNDRED =
                of(BigDecimal.valueOf(100));

        private Fraction {

            if (denominator.signum() == 0) {
                throw new ArithmeticException("Деление на ноль");
            }

            if (denominator.signum() < 0) {
                numerator = numerator.negate();
                denominator = denominator.negate();
            }

            BigInteger gcd = numerator.gcd(denominator);

            numerator = numerator.divide(gcd);
            denominator = denominator.divide(gcd);
        }

        static Fraction of(BigDecimal value) {

            int scale = value.scale();
            BigInteger unscaled = value.unscaledValue();

            if (scale < 0) {
                return new Fraction(
                        unscaled.multiply(BigInteger.TEN.pow(-scale)),
                        BigInteger.ONE
                );
            }

            return new Fraction(
                    unscaled,
                    BigInteger.TEN.pow(scale)
            );
        }

        Fraction add(Fraction other) {
            return new Fraction(
                    numerator.multiply(other.denominator)
                            .add(other.numerator.multiply(denominator)),
                    denominator.multiply(other.denominator)
            );
        }

        Fraction subtract(Fraction other) {
            return new Fraction(
                    numerator.multiply(other.denominator)
                            .subtract(other.numerator.multiply(denominator)),
                    denominator.multiply(other.denominator)
            );
        }

        Fraction multiply(Fraction other) {
            return new Fraction(
                    numerator.multiply(other.numerator),
                    denominator.multiply(other.denominator)
            );
        }

        Fraction divide(Fraction other) {
            return new Fraction(
                    numerator.multiply(other.denominator),
                    denominator.multiply(other.numerator)
            );
        }

        boolean isZero() {
            return numerator.signum() == 0;
        }

        BigDecimal toDecimal() {
            return new BigDecimal(numerator)
                    .divide(
                            new BigDecimal(denominator),
                            MathContext.DECIMAL128
                    );
        }
    }
}
package org.gu.fms.domain.planning;

/**
 * The three scenarios of the Premium planning (ADR SaaS-013). Each one scales the expected collections and the
 * operating costs; salaries and instalments are contractual and stay as they are. The defaults are editable
 * assumptions of the owner (Settings › Planning), not market data.
 */
public enum Scenario {

    /** Collections 85 %, operating costs 110 %. */
    PRUDENT(8_500, 11_000),
    /** Collections and costs as observed. */
    BASE(10_000, 10_000),
    /** Collections 110 %, operating costs 95 %. */
    OPTIMISTIC(11_000, 9_500);

    /** Upper bound of a factor: 300 %. */
    public static final int MAX_BP = 30_000;

    private final int defaultCollectionsBp;
    private final int defaultCostsBp;

    Scenario(int collectionsBp, int costsBp) {
        this.defaultCollectionsBp = collectionsBp;
        this.defaultCostsBp = costsBp;
    }

    public Assumptions defaults() {
        return new Assumptions(this, defaultCollectionsBp, defaultCostsBp);
    }

    /**
     * @param collectionsBp share of the expected collections, basis points (10 000 = as expected)
     * @param costsBp       share of the usual operating costs, basis points (10 000 = as usual)
     */
    public record Assumptions(Scenario scenario, int collectionsBp, int costsBp) {

        public Assumptions {
            if (collectionsBp < 0 || collectionsBp > MAX_BP || costsBp < 0 || costsBp > MAX_BP) {
                throw new IllegalArgumentException("scenario");
            }
        }
    }
}

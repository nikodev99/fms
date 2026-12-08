package org.gu.fms.server.collection.api;

import java.util.List;

/**
 * Collections and credit notes of a period.
 *
 * @param received collections - credit notes of the period
 * @param entries  number of collections (credit notes excluded)
 */
public record CollectionsView(List<CollectionView> rows, long received, int entries, String currency) {
}

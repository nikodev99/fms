package org.gu.fms.server.finance.api;

import java.util.List;

/**
 * Accounts and the consolidated cash position (instructions §4.5: sum of the balances of the accounts included in
 * it). Internal transfers move money between accounts without changing it.
 */
public record AccountsView(List<AccountView> accounts, long consolidated, String currency) {
}

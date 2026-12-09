package org.gu.fms.server.loan.api;

/** Opening entry: the instalments still due up to number {@code upToSeq} were paid before the start date. */
public record SettleRequest(Integer upToSeq) {
}

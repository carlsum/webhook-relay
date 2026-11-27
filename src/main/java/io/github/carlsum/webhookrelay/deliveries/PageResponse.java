package io.github.carlsum.webhookrelay.deliveries;

import java.util.List;

/**
 * One page of results.
 *
 * @param nextCursor pass as {@code before} to get the next page, or null if this is the last one
 */
public record PageResponse<T>(List<T> items, String nextCursor) {}

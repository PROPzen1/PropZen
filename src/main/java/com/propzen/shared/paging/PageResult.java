package com.propzen.shared.paging;

import java.util.List;
import java.util.function.Function;

/**
 * One page of a list, with the totals a dashboard table needs ("page 2 of 3, 57 results").
 *
 * @param page first page is 0
 */
public record PageResult<T>(List<T> items, int page, int size, long totalItems, int totalPages) {

    public <R> PageResult<R> map(Function<T, R> mapper) {
        return new PageResult<>(items.stream().map(mapper).toList(), page, size, totalItems, totalPages);
    }
}

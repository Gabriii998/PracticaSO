package deim.urv.cat.homework2.model;

import java.util.List;

/** One page of the catalog and what is needed to move between pages. */
public class CatalogPageDTO {

    private final List<PromptCardDTO> items;
    private final int currentPage;
    private final int pageSize;
    private final long totalItems;

    public CatalogPageDTO(List<PromptCardDTO> items, int currentPage, int pageSize, long totalItems) {
        this.items = items;
        this.currentPage = currentPage;
        this.pageSize = pageSize;
        this.totalItems = totalItems;
    }

    public List<PromptCardDTO> getItems() {
        return items;
    }

    public int getCurrentPage() {
        return currentPage;
    }

    public int getPageSize() {
        return pageSize;
    }

    public long getTotalItems() {
        return totalItems;
    }

    /** At least 1, so that an empty catalog is "page 1 of 1". */
    public int getTotalPages() {
        return (int) Math.max(1, (totalItems + pageSize - 1) / pageSize);
    }

    public boolean isHasPrevious() {
        return currentPage > 1 && currentPage <= getTotalPages();
    }

    public boolean isHasNext() {
        return currentPage < getTotalPages();
    }
}

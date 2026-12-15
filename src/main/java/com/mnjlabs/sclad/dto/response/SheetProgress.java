package com.mnjlabs.sclad.dto.response;

/** Progress of a container for the history list. An item is completed when the count equals the declared quantity. */
public record SheetProgress(int items, int completedItems, int declared, int actual) {
}

package com.mnjlabs.sclad.dto.response;

/** Progress of a container for the history list. An item is completed when its count equals the declared
 *  quantity and an employee approved it. */
public record SheetProgress(int items, int completedItems, int declared, int actual) {
}

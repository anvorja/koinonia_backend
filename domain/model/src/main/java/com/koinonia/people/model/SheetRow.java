package com.koinonia.people.model;

import java.util.Map;
import java.util.Set;

/**
 * One row as it is in the file, with its cells by header.
 *
 * @param number     as the person sees it in the file
 * @param unreadable headers of the cells whose value cannot be trusted, such as a formula
 */
public record SheetRow(int number, Map<String, String> cells, Set<String> unreadable) {
}

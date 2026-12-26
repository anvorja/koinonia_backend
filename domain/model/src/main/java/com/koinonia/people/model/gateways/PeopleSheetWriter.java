package com.koinonia.people.model.gateways;

import java.util.List;

public interface PeopleSheetWriter {
    /** Everything is written as text, so nothing that a person typed can run as a formula. */
    byte[] write(List<String> headers, List<List<String>> rows);
}

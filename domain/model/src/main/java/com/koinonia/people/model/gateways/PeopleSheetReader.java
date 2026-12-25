package com.koinonia.people.model.gateways;

import com.koinonia.people.model.PeopleSheet;

public interface PeopleSheetReader {
    /** Fails with a message for the person when the content is not a spreadsheet that can be read. */
    PeopleSheet read(byte[] content);
}

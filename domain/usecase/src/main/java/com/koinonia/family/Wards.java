package com.koinonia.family;

import java.util.List;
import java.util.UUID;

/** Public API of the family module: the minors that an adult represents, once the office saw the document. */
public interface Wards {
    /** Without those who are already 18. */
    List<Ward> of(UUID representative);
}

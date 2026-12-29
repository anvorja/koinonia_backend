package com.koinonia.access;

/** Public API of the access module: tells other modules whether someone may see community content. */
public interface CommunityAccess {
    /** @param subject identity of the caller, or {@code null} when nobody has signed in */
    boolean isGranted(String subject);

    /** Also who only watches over the community, without taking part. */
    boolean canRead(String subject);
}

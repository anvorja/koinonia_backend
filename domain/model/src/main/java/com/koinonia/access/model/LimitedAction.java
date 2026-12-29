package com.koinonia.access.model;

/** What a single account may only do so many times in a while. */
public enum LimitedAction {
    INVITATION_USE,
    INVITATION_CREATION,
    PEOPLE_SEARCH,
    SAFETY_REPORT,
    TALENT_SEARCH,
    CONTACT_REQUEST,
    FAMILY_REQUEST,
    NEARBY_SEARCH,
    HOME_CHANGE,
    RECORD_EXPORT,
    PRAYER_REQUEST,
    GROUP_REQUEST,
    VERIFICATION_REQUEST,
    EVENT_SIGN_UP,
    SERVICE_OFFER,
    COMPANY_REQUEST,
    TRIP_REQUEST,
    SHARING_REQUEST,
    ASSISTANT_QUESTION
}

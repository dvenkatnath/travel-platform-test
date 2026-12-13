package com.travelplatform.tenantconfig.domain;

/**
 * Building blocks of the customer home screen. The front end has one component per type in its
 * widget registry; a bank's layout is an ordered list of these. Price, checkout and payment
 * screens are fixed and not widgets.
 */
public enum WidgetType {
    /** Personal greeting with the customer's first name from the bank SSO hand-off. */
    GREET,
    /** Product tabs: flights now, hotels and more later. */
    TABS,
    /** The flight search form. Every layout must have it. */
    SEARCH,
    /** Loyalty points balance and its rupee value. */
    BALANCE,
    /** Bank or airline offer banner. */
    OFFER,
    /** Upcoming and recent trips. */
    TRIPS,
    /** Trust strip: secure payments, 24x7 support, the bank's endorsement. */
    TRUST
}

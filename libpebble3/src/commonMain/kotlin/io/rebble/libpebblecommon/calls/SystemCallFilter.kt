package io.rebble.libpebblecommon.calls

// Public in GravelEx: PhoneControlManager and TransportConnector stay public here until the
// libpebble3 API-surface narrowing is synced, and their constructors take this type.
interface SystemCallFilter {
    /** Whether the phone's Do Not Disturb settings allow a call from [number] to interrupt the user. */
    suspend fun allowsCall(number: String): Boolean
}

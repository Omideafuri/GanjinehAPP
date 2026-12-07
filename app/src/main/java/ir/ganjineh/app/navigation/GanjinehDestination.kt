package ir.ganjineh.app.navigation

import kotlinx.serialization.Serializable

/**
 * Type-safe navigation destinations for Ganjineh.
 * Primary 5-tab destinations are wired in Phase 1; secondary destinations
 * are declared here to keep the navigation architecture extensible for upcoming phases.
 */
sealed interface GanjinehDestination {
    @Serializable
    data object Home : GanjinehDestination

    @Serializable
    data object Map : GanjinehDestination

    @Serializable
    data object Search : GanjinehDestination

    @Serializable
    data object Saved : GanjinehDestination

    @Serializable
    data object Profile : GanjinehDestination

    // Extensible contracts for future Stitch-designed screens (not implemented in Phase 1)
    @Serializable
    data class PropertyDetail(val propertyId: String) : GanjinehDestination

    @Serializable
    data object Notifications : GanjinehDestination

    @Serializable
    data class PropertyComparison(val propertyIds: List<String>) : GanjinehDestination

    @Serializable
    data object AiAssistant : GanjinehDestination
}

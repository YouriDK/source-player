package com.source.player.data.freebox.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * State of the home server's own music player (service `lecteur`, relayed by the gateway
 * under `/lecteur/`; not part of the Freebox API). The queue is in play order: with
 * shuffle on, the server has already shuffled it.
 */
@Serializable
data class DellStateDto(
    val rev: Long,
    @SerialName("file_rev") val queueRev: Long,
    /** Present only when the caller's known queue revision is out of date. */
    @SerialName("file") val queue: List<DellTrackDto>? = null,
    @SerialName("uid") val currentUid: Int? = null,
    @SerialName("lecture") val playWhenReady: Boolean = false,
    @SerialName("etat") val phase: String = PHASE_EMPTY,
    @SerialName("position_ms") val positionMs: Long = 0,
    @SerialName("duree_ms") val durationMs: Long? = null,
    @SerialName("aleatoire") val shuffle: Boolean = false,
    @SerialName("repetition") val repeat: String = REPEAT_OFF,
    @SerialName("volume") val volume: Int? = null,
    /** Address of the speaker the music goes to, null when none is chosen. */
    @SerialName("sortie") val output: String? = null,
    @SerialName("enceintes") val speakers: List<DellSpeakerDto> = emptyList(),
    @SerialName("recherche") val searching: Boolean = false,
    val message: DellMessageDto? = null,
) {
    companion object {
        const val PHASE_EMPTY = "vide"
        const val PHASE_READY = "pret"
        const val PHASE_CONNECTING = "attente"
        const val PHASE_ENDED = "fini"
        const val REPEAT_OFF = "non"
        const val REPEAT_ALL = "tout"
        const val REPEAT_ONE = "un"
    }
}

@Serializable
data class DellTrackDto(
    val uid: Int,
    @SerialName("chemin") val path: String,
    val id: String? = null,
    @SerialName("titre") val title: String? = null,
    @SerialName("artiste") val artist: String? = null,
    @SerialName("album") val album: String? = null,
)

@Serializable
data class DellSpeakerDto(
    @SerialName("adresse") val address: String,
    @SerialName("nom") val name: String,
    @SerialName("associee") val paired: Boolean,
    @SerialName("connectee") val connected: Boolean,
)

/** Something that happened on its own (speaker lost, unreadable track); [n] grows with each one. */
@Serializable
data class DellMessageDto(val n: Int, val code: String, val detail: String = "")

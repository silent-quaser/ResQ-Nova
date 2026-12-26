package com.novaminds.resqnova.data.remote

import com.novaminds.resqnova.relay.RelayEnvelope
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path

interface ResQNovaApi {
    @GET("/health")
    suspend fun health(): Response<HealthResponse>

    @GET("/api/relay/public-key")
    suspend fun getRelayPublicKey(): Response<PublicKeyResponse>

    @POST("/api/incidents")
    suspend fun createIncident(@Body body: IncidentCreateBody): Response<IncidentCreateResponse>

    @PATCH("/api/incidents/{incidentId}/location")
    suspend fun updateIncidentLocation(
        @Path("incidentId") incidentId: String,
        @Body body: IncidentLocationUpdateBody
    ): Response<IncidentDto>

    @POST("/api/relay/upload-envelope")
    suspend fun uploadEncryptedEnvelope(@Body envelope: RelayEnvelope): Response<EnvelopeUploadResponse>

    @GET("/api/relay/status/{packetId}")
    suspend fun getRelayStatus(@Path("packetId") packetId: String): Response<RelayStatusResponse>
}
